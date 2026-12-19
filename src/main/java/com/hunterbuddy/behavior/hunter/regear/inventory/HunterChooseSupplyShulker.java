package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HunterChooseSupplyShulker extends Action {
    private final HunterRoute route;

    public HunterChooseSupplyShulker(HunterRoute route) {
        super("choose-supply-shulker");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear();
            if (regear.supply().shulker() != null) return Success.INSTANCE;
            List<ItemStack> contents = route.outputs().inventory().containerContents();
            regear.obsidianBlock().stockRead(stockHoldsEnderChests(contents));
            int free = regear.needs().freeSlots();
            int obsidian = route.world().count(Items.OBSIDIAN);
            if (!HunterRegearNeeds.roomLeft(free, obsidian)) {
                regear.obsidianBlock().inventoryFull(HunterRegearNeeds.inventoryFull(free, obsidian));
                return finishRounds(ctx, contents, free, "inventory reserve reached", HunterRegearNeeds.inventoryFull(free, obsidian));
            }
            if (regear.supply().rounds().rounds() >= route.settings().integer("regear-max-shulkers")) {
                return finishRounds(ctx, contents, free, "maximum shulker rounds reached");
            }
            boolean obsidianFirst = regear.obsidianNeeded();
            if (obsidianFirst && regear.supply().rounds().rounds() >= 1) {
                return finishRounds(ctx, contents, free, "obsidian first: the ender chest round is done, the conversion comes next");
            }
            Map<Integer, ShulkerSignature> shulkers = new LinkedHashMap<>();
            for (int slot = 0; slot < contents.size(); slot++) {
                if (ShulkerSignature.isShulker(contents.get(slot))) shulkers.put(slot, ShulkerSignature.of(contents.get(slot), route.world()));
            }
            HunterSupplyKind kind = null;
            int best = -1;
            for (HunterSupplyNeed need : HunterRegearNeeds.nonRocketTargets(regear.needs().all(true))) {
                if (obsidianFirst && need.kind() != HunterSupplyKind.ENDER_CHESTS) continue;
                best = bestSlot(shulkers, need.kind());
                if (best >= 0) {
                    kind = need.kind();
                    break;
                }
            }
            if (kind == null && !obsidianFirst && regear.supply().rounds().rocketRounds() < route.settings().integer("regear-rocket-shulkers")) {
                best = bestSlot(shulkers, HunterSupplyKind.ROCKETS);
                if (best >= 0) kind = HunterSupplyKind.ROCKETS;
            }
            if (kind == null && obsidianFirst) route.runtime().log("REGEAR_STOCK_EMPTY kind=ENDER_CHESTS stock=" + shulkers.size() + " shulkers read");
            if (kind == null) return finishRounds(ctx, contents, free, "no remaining supply type");
            TemporaryEquipment chosen = new TemporaryEquipment("regear-shulker", regear.supply().position(), false, route.world(), route.journal());
            chosen.signature(shulkers.get(best));
            chosen.milestone(ctx, "expected-before-taking");
            regear.supply().choose(chosen, kind);
            route.runtime().log("REGEAR_ROUND n=" + (regear.supply().rounds().rounds() + 1) + " kind=" + kind + " shulker=slot " + best
                + " reason=" + (regear.supply().rounds().rounds() == 0 ? "first" : "room left and " + kind.label + " still missing")
                + " freeSlots=" + free + " reserve=" + HunterRegearNeeds.reservedSlots(obsidian)
                + " inShulker=" + shulkers.get(best).contents().stream().filter(kind.filter).mapToInt(ItemStack::getCount).sum()
                + " carried=" + route.world().countMatching(kind.filter) + " shulkersLeftForKind=" + shulkersLeftForKind(shulkers, best, kind));
            regear.save(ctx, "shulker-chosen");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private boolean stockHoldsEnderChests(List<ItemStack> contents) {
        return contents.stream().anyMatch(stack -> ShulkerSignature.isShulker(stack)
            && ShulkerSignature.of(stack, route.world()).contents().stream().anyMatch(HunterSupplyKind.ENDER_CHESTS.filter));
    }

    private static long shulkersLeftForKind(Map<Integer, ShulkerSignature> shulkers, int chosen, HunterSupplyKind kind) {
        return shulkers.entrySet().stream().filter(entry -> entry.getKey() != chosen
            && entry.getValue().contents().stream().anyMatch(stack -> kind.filter.test(stack))).count();
    }

    private int bestSlot(Map<Integer, ShulkerSignature> shulkers, HunterSupplyKind kind) {
        int started = kind == HunterSupplyKind.ROCKETS ? mostIn(shulkers, kind, true) : -1;
        return started >= 0 ? started : mostIn(shulkers, kind, false);
    }

    private int mostIn(Map<Integer, ShulkerSignature> shulkers, HunterSupplyKind kind, boolean startedOnly) {
        int best = -1;
        int most = 0;
        for (Map.Entry<Integer, ShulkerSignature> entry : shulkers.entrySet()) {
            if (startedOnly && entry.getValue().contents().stream().noneMatch(ItemStack::isEmpty)) continue;
            int count = entry.getValue().contents().stream().filter(kind.filter).mapToInt(ItemStack::getCount).sum();
            if (count > most) {
                best = entry.getKey();
                most = count;
            }
        }
        return best;
    }

    private NodeResult finishRounds(TickContext ctx, List<ItemStack> contents, int free, String cause) {
        return finishRounds(ctx, contents, free, cause, null);
    }

    private NodeResult finishRounds(TickContext ctx, List<ItemStack> contents, int free, String cause, String blocked) {
        HunterRegear regear = route.regear();
        List<String> missing = regear.needs().unmet().stream().filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN)
            .map(need -> need.kind().label).toList();
        regear.supply().finishRounds(contents, missing, blocked);
        route.runtime().log("REGEAR_ROUNDS_DONE rounds=" + regear.supply().rounds().rounds() + " rocketRounds=" + regear.supply().rounds().rocketRounds()
            + " free=" + free + " cause=" + cause);
        regear.save(ctx, "rounds-done");
        return Success.INSTANCE;
    }
}
