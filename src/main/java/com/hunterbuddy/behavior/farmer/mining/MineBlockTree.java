package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.mc.inventory.ItemEquipmentRules;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.nodes.world.BreakBlock;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.world.PickupItem;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import com.hunterbuddy.behavior.trees.inventory.EquipmentTree;
import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import com.hunterbuddy.behavior.nodes.flow.TreeOperations;

public final class MineBlockTree {
    private MineBlockTree() {}

    public static Node build(MineSiteContext mine, BlockPos point, boolean material, BlockPos stand) {
        return new ResolveMiningBlock(mine, point, new Sequence("confirmed-break-and-all-drops",
            new InventoryMilestone("bind-mining-position", ctx -> {
                mine.work().chooseTarget(point);
                ctx.bb().set(ctx.owner(), mine.targetKey(), point);
            }),
            TreeOperations.unless("block already durably broken", () -> mine.facts().pending() != null && mine.facts().broken(),
                breakBlock(mine, point, material, stand)),
            TreeOperations.unless("mining drop origin already loaded", () -> mine.world().loaded(point),
                GroundTravel.build(stand, 0, mine.baritone(), mine.outputs())),
            new InventoryMilestone("restore-drop-receipt", ctx -> mine.work().restoreReceipt(new MineDropReceipt(mine, point))),
            new ObserveMiningDrop(mine), pickup(mine, point),
            new RepeatUntil("collect-all-observed-mining-drops", () -> mine.work().receipt().collected(), 32, pickup(mine, point)),
            new InventoryMilestone("record-confirmed-mining-pickup", ctx -> {
                if (!mine.work().receipt().collected()) throw new IllegalStateException("mining drops are not all confirmed in inventory");
                mine.closeBlock(ctx, "mine-site picked-up at=" + point.toShortString());
            })).resumable());
    }

    private static Node breakBlock(MineSiteContext mine, BlockPos point, boolean material, BlockPos stand) {
        return new Sequence("stand-prepare-guard-break-record",
            GroundTravel.build(stand, 0, mine.baritone(), mine.outputs()),
            new WaitUntil(new Condition("falling blocks settled", sensors -> mine.world().client().level
                .getEntitiesOfClass(FallingBlockEntity.class, new AABB(point).inflate(2), entity -> true).isEmpty()), 60),
            new ValidateMineBlock(mine, point, material), tool(mine, point),
            new InventoryMilestone("record-before-mining", ctx -> {
                BlockPos anchor = BlockPos.of(mine.facts().stairs().getLast());
                if (mine.profile().strategy().equals("surface") && stand.getY() < anchor.getY()) {
                    mine.facts().addStair(stand.asLong());
                    mine.protectSupport(stand.below());
                }
                if (mine.facts().pending() != null && mine.facts().pending() != point.asLong()) {
                    throw new IllegalStateException("previous mining drop must be reconciled first");
                }
                if (mine.facts().pending() == null) {
                    mine.facts().beginBreak(stand, point, material);
                    mine.work().restoreReceipt(new MineDropReceipt(mine, point));
                    mine.work().receipt().begin();
                    mine.save(ctx, "mine-site before-break at=" + point.toShortString());
                }
                mine.outputs().mining().holdTool(point, 0);
            }),
            new RepositionForMining(mine, point, stand,
                new WithLease(Set.of(Resource.MINING, Resource.LOOK, Resource.SLOT), LeasePolicy.WAIT,
                new Guard(new Condition("zone and support still safe", sensors -> mine.inside(point)
                    && mine.inside(mine.world().feet()) && !mine.facts().supports().contains(point.asLong())
                    && !point.equals(mine.world().feet().below()) && !MineGeometry.lavaAdjacent(mine.world(), point)
                    && (mine.world().cleared(point) || !MineGeometry.fallingAbove(mine.world(), point))),
                    new BreakBlock(mine.targetKey(), false, mine.world(), mine.outputs()).limit(1200)))),
            new InventoryMilestone("record-server-confirmed-break", ctx -> mine.confirmBlock(ctx, point))).resumable();
    }

    private static Node tool(MineSiteContext mine, BlockPos point) {
        return new Deferred("prepare-healthy-mining-tool", () -> {
            ItemStack chosen = ItemStack.EMPTY;
            float speed = -1;
            for (int slot = 0; slot < mine.world().client().player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = mine.world().client().player.getInventory().getItem(slot);
                if (!ItemEquipmentRules.anyTool(stack) || !ItemEquipmentRules.healthy(stack)) continue;
                if (mine.profile().blocks().contains(mine.world().state(point).getBlock())
                    && !LogisticsInventory.tool(stack, mine.profile())) continue;
                if (mine.world().state(point).requiresCorrectToolForDrops() && !stack.isCorrectToolForDrops(mine.world().state(point))) continue;
                float candidate = stack.getDestroySpeed(mine.world().state(point));
                if (candidate > speed || candidate == speed && InventoryLayout.silkPickaxe(chosen)
                    && !InventoryLayout.silkPickaxe(stack)) {
                    chosen = stack.copy();
                    speed = candidate;
                }
            }
            if (chosen.isEmpty()) {
                mine.facts().noteOutcome("regear required: no healthy tool suitable for this block");
                return new Fail(FailureCode.MISSING_ITEM, mine.facts().outcome());
            }
            ItemStack expected = chosen;
            return EquipmentTree.prepareHeld(new InventoryLayout(mine.world()), stack -> sameTool(stack, expected),
                0, mine.outputs(), mine.journal());
        }).resumable();
    }

    private static boolean sameTool(ItemStack actual, ItemStack expected) {
        if (!ItemEquipmentRules.healthy(actual) || !actual.is(expected.getItem())) return false;
        ItemStack normalized = actual.copy();
        if (normalized.isDamageableItem()) normalized.setDamageValue(expected.getDamageValue());
        return ItemStack.matches(normalized, expected);
    }

    private static Node pickup(MineSiteContext mine, BlockPos point) {
        return new Deferred("pickup-confirmed-block-drop", () -> {
            int baseline = mine.work().receipt().pickupBaseline();
            return new ConfirmMiningPickup(mine, new PickupItem(point, mine.work().receipt()::accepts, () -> baseline, "mine-" + point.asLong(),
                mine.world(), mine.baritone(), mine.outputs(), mine.journal(), mine.work().receipt()::safePickup, mine.work().receipt()::pickupPoint));
        }).resumable();
    }
}
