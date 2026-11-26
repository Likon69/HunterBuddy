package com.hunterbuddy.behavior.mc.world;

import com.hunterbuddy.behavior.core.result.Failure;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.LookIntent;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.resource.SlotIntent;
import com.hunterbuddy.modules.regear.util.PlacementUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Box;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import com.hunterbuddy.behavior.mc.runtime.Conditions;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;

public final class PlacementBridge {
    private static final long CONFIRM_WAIT_TICKS = 10;

    private final WorldReader world;
    private final Outputs outputs;
    private final ConsumablePolicy consumables;
    private final Map<WorldIdentity, Map<BlockPos, Long>> clicked = new HashMap<>();
    private long emittedAt = -4;
    private volatile Receipt receipt;
    private volatile Consumer<String> airClicks = text -> {};
    private volatile Consumer<String> airWaits = text -> {};
    private String lastAirWait = "";

    public PlacementBridge(WorldReader world, Outputs outputs, ConsumablePolicy consumables) {
        this.world = Objects.requireNonNull(world);
        this.outputs = Objects.requireNonNull(outputs);
        this.consumables = Objects.requireNonNull(consumables);
    }

    public NodeResult place(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter, boolean strict) {
        return place(ctx, pos, filter, strict, false);
    }

    public NodeResult placeTemporary(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter) {
        return place(ctx, pos, stack -> filter.test(stack) && (stack.isOf(net.minecraft.item.Items.ENDER_CHEST)
            || ShulkerSignature.isShulker(stack)), true, true);
    }

    public NodeResult placeBox(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter, boolean strict) {
        return place(ctx, pos, stack -> filter.test(stack) && stack.isOf(Items.OBSIDIAN), strict, true);
    }

    private NodeResult place(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter, boolean strict, boolean ignoreReserve) {
        for (Resource resource : new Resource[]{Resource.SLOT, Resource.LOOK, Resource.INTERACT}) {
            if (ctx.leases().holder(resource).filter(lease -> lease.state() == LeaseState.GRANTED && lease.owner().equals(ctx.owner())).isEmpty()) {
                throw new IllegalStateException("placement without " + resource + " lease");
            }
        }
        if (!world.inBounds(pos) || !world.loaded(pos)) return new Failure(FailureCode.UNREACHABLE, "placement outside loaded world");
        int slot = world.findSlot(stack -> filter.test(stack) && (ignoreReserve || consumables.placement(stack)));
        if (slot < 0) return new Failure(FailureCode.MISSING_ITEM, "No hotbar block outside reserves; reserve=25 enderChestsMin=2");
        if (!canPlace(pos, strict)) return new Running("waiting for free placement space");
        var hit = PlacementUtils.resolvePlaceHit(pos, PlacementUtils.DEFAULT_REACH);
        if (hit == null || world.client().player.getEyePos().squaredDistanceTo(hit.getPos()) > PlacementUtils.DEFAULT_REACH * PlacementUtils.DEFAULT_REACH) {
            return new Failure(FailureCode.UNREACHABLE, "placement is out of reach");
        }
        float[] angles = PlacementUtils.rotationsForHit(hit);
        LookIntent look = new LookIntent(ctx.sensors().yaw() + Conditions.wrap(angles[0] - ctx.sensors().yaw()), angles[1]);
        outputs.look(ctx.owner(), look);
        outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (!Conditions.facing(ctx.sensors(), look) || ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot
            || !outputs.slotSettled(slot)) return new Running("aligning visible placement look and slot");
        if (outputs.nativeTick() - emittedAt < 4) return new Running("placement cadence=4");
        NodeResult waiting = awaitingConfirmation(pos);
        if (waiting != null) return waiting;
        ItemStack stack = world.client().player.getInventory().getStack(slot);
        if (!filter.test(stack) || !ignoreReserve && !consumables.placement(stack)) return new Failure(FailureCode.MISSING_ITEM, "reserve=25");
        emittedAt = outputs.nativeTick();
        receipt = new Receipt(world.identity(), pos.toImmutable(), ((BlockItem) stack.getItem()).getBlock());
        FindItemResult block = new FindItemResult(slot, stack.getCount());
        if (block.getHand() == null && !InvUtils.swap(block.slot(), false)) return new Running("placement not emitted");
        Hand hand = block.getHand() != null ? block.getHand() : Hand.MAIN_HAND;
        if (!PlacementUtils.placeHit(hit, hand, true)) return new Running("placement not emitted");
        noteClicked(pos);
        return Success.INSTANCE;
    }

    public boolean pillarItem(ItemStack stack) {
        return consumables.pillar(stack);
    }

    public void airClicks(Consumer<String> sink) {
        airClicks = sink == null ? text -> {} : sink;
    }

    public void airWaits(Consumer<String> sink) {
        airWaits = sink == null ? text -> {} : sink;
    }

    private NodeResult airWait(BlockPos pos, NodeResult result) { return airWait(pos, result, () -> ""); }

    private NodeResult airWait(BlockPos pos, NodeResult result, Supplier<String> detail) {
        String reason = result instanceof Running running ? "running: " + running.reason() : result instanceof Failure failure ? failure.code() + ": " + failure.reason() : "";
        String key = text(pos) + " " + reason;
        if (!reason.isEmpty() && !key.equals(lastAirWait)) airWaits.accept("pos=" + text(pos) + " " + reason + detail.get());
        lastAirWait = key;
        return result;
    }

    String blockedBy(BlockPos pos) {
        BlockState state = world.state(pos);
        StringBuilder text = new StringBuilder(" blockedBy[block=").append(Registries.BLOCK.getId(state.getBlock())).append(" replaceable=").append(state.isReplaceable());
        for (Entity entity : world.client().world.getOtherEntities(null, new Box(pos), other -> true)) {
            Box box = entity.getBoundingBox();
            text.append(String.format(java.util.Locale.ROOT, " entity=%s%s box=%.2f,%.2f,%.2f>%.2f,%.2f,%.2f", Registries.ENTITY_TYPE.getId(entity.getType()),
                entity == world.client().player ? "(self)" : "", box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
        }
        return text.append("]").toString();
    }

    public NodeResult placeAgainstAir(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter) {
        return placeAgainstAir(ctx, pos, filter, false);
    }

    public NodeResult placeBoxAgainstAir(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter) {
        return placeAgainstAir(ctx, pos, stack -> filter.test(stack) && stack.isOf(Items.OBSIDIAN), true);
    }

    private NodeResult placeAgainstAir(TickContext ctx, BlockPos pos, Predicate<ItemStack> filter, boolean ignoreReserve) {
        for (Resource resource : new Resource[]{Resource.SLOT, Resource.LOOK, Resource.INTERACT}) {
            if (ctx.leases().holder(resource).filter(lease -> lease.state() == LeaseState.GRANTED && lease.owner().equals(ctx.owner())).isEmpty()) {
                throw new IllegalStateException("placement without " + resource + " lease");
            }
        }
        if (!world.inBounds(pos) || !world.loaded(pos)) return airWait(pos, new Failure(FailureCode.UNREACHABLE, "placement outside loaded world"));
        int slot = world.findSlot(stack -> filter.test(stack) && (ignoreReserve || consumables.placement(stack)));
        if (slot < 0) return airWait(pos, new Failure(FailureCode.MISSING_ITEM, "No hotbar block outside reserves; reserve=25 enderChestsMin=2"));
        if (!canPlace(pos, false)) return airWait(pos, new Running("waiting for free placement space"), () -> blockedBy(pos));
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        if (world.client().player.getEyePos().squaredDistanceTo(hit.getPos()) > PlacementUtils.DEFAULT_REACH * PlacementUtils.DEFAULT_REACH) {
            return airWait(pos, new Failure(FailureCode.UNREACHABLE, "placement is out of reach"));
        }
        float[] angles = PlacementUtils.rotationsForHit(hit);
        LookIntent look = new LookIntent(ctx.sensors().yaw() + Conditions.wrap(angles[0] - ctx.sensors().yaw()), angles[1]);
        outputs.look(ctx.owner(), look);
        outputs.slot(ctx.owner(), new SlotIntent(slot, true));
        if (!Conditions.facing(ctx.sensors(), look) || ctx.sensors().selectedSlot() != slot || ctx.sensors().serverSlot() != slot
            || !outputs.slotSettled(slot)) return airWait(pos, new Running("aligning visible placement look and slot"));
        if (outputs.nativeTick() - emittedAt < 1) return new Running("placement cadence=1");
        NodeResult waiting = awaitingConfirmation(pos);
        if (waiting != null) return airWait(pos, waiting);
        ItemStack stack = world.client().player.getInventory().getStack(slot);
        if (!filter.test(stack) || !ignoreReserve && !consumables.placement(stack)) return airWait(pos, new Failure(FailureCode.MISSING_ITEM, "reserve=25"));
        emittedAt = outputs.nativeTick();
        receipt = new Receipt(world.identity(), pos.toImmutable(), ((BlockItem) stack.getItem()).getBlock());
        noteClicked(pos);
        PlacementUtils.grimPlace(hit);
        airClicks.accept("pos=" + text(pos) + " tick=" + ctx.tick() + " against=" + text(hit.getBlockPos()) + " face=" + hit.getSide());
        return Success.INSTANCE;
    }

    private void noteClicked(BlockPos pos) {
        long tick = outputs.nativeTick();
        clicked.values().forEach(cells -> cells.entrySet().removeIf(entry -> tick - entry.getValue() >= CONFIRM_WAIT_TICKS));
        clicked.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        clicked.computeIfAbsent(world.identity(), ignored -> new HashMap<>()).put(pos.toImmutable(), tick);
    }

    private NodeResult awaitingConfirmation(BlockPos pos) {
        var cells = clicked.get(world.identity());
        Long tick = cells == null ? null : cells.get(pos);
        return tick != null && outputs.nativeTick() - tick < CONFIRM_WAIT_TICKS
            ? new Running("waiting for placement click cooldown") : null;
    }

    private static String text(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private boolean canPlace(BlockPos pos, boolean strict) {
        return world.client().world != null && world.client().player != null && world.state(pos).isReplaceable()
            && world.client().world.canPlace(Blocks.OBSIDIAN.getDefaultState(), pos, ShapeContext.absent())
            && (!strict || PlacementUtils.getPlaceSide(pos) != null);
    }

    public boolean confirmed(BlockPos pos) {
        Receipt current = receipt;
        return current != null && current.world.equals(world.identity()) && current.pos.equals(pos) && current.confirmed.get()
            && world.loaded(pos) && world.state(pos).getBlock() == current.block;
    }

    public void worldLost() {
        receipt = null;
        clicked.clear();
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (event.isCancelled() || world.client().getNetworkHandler() == null
            || event.connection != world.client().getNetworkHandler().getConnection()) return;
        if (event.packet instanceof BlockUpdateS2CPacket update) confirm(update.getPos(), update.getState());
        else if (event.packet instanceof ChunkDeltaUpdateS2CPacket update) update.visitUpdates(this::confirm);
    }

    private void confirm(BlockPos pos, BlockState state) {
        Receipt current = receipt;
        if (current != null && current.pos.equals(pos)) current.confirmed.set(state.getBlock() == current.block);
    }

    private static final class Receipt {
        private final WorldIdentity world;
        private final BlockPos pos;
        private final Block block;
        private final AtomicBoolean confirmed = new AtomicBoolean();

        private Receipt(WorldIdentity world, BlockPos pos, Block block) {
            this.world = world;
            this.pos = pos;
            this.block = block;
        }
    }
}
