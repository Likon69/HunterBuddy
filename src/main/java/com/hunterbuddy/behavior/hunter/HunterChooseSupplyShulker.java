package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.ShulkerSignature;
import com.hunterbuddy.behavior.mc.TemporaryEquipment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public final class HunterChooseSupplyShulker extends Action {
    private final HunterRoute route;

    public HunterChooseSupplyShulker(HunterRoute route) {
        super("choose-supply-shulker");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegear regear = route.regear;
            if (regear.shulker != null) return Success.INSTANCE;
            List<ItemStack> contents = route.outputs.inventory().containerContents();
            int free = regear.needs.freeSlots();
            int obsidian = route.world.count(Items.OBSIDIAN);
            if (free <= HunterRegearNeeds.reservedSlots(obsidian)) {
                return finishRounds(ctx, contents, free, "inventory reserve reached", HunterRegearNeeds.inventoryFull(free, obsidian));
            }
            if (regear.rounds >= route.settings.integer("regear-max-shulkers")) {
                return finishRounds(ctx, contents, free, "maximum shulker rounds reached");
            }
            Map<Integer, ShulkerSignature> shulkers = new LinkedHashMap<>();
            for (int slot = 0; slot < contents.size(); slot++) {
                if (ShulkerSignature.isShulker(contents.get(slot))) shulkers.put(slot, ShulkerSignature.of(contents.get(slot), route.world));
            }
            HunterSupplyKind kind = null;
            int best = -1;
            for (HunterSupplyNeed need : HunterRegearNeeds.nonRocketTargets(regear.needs.all(true))) {
                best = bestSlot(shulkers, need.kind());
                if (best >= 0) {
                    kind = need.kind();
                    break;
                }
            }
            if (kind == null && regear.rocketRounds < route.settings.integer("regear-rocket-shulkers")) {
                best = bestSlot(shulkers, HunterSupplyKind.ROCKETS);
                if (best >= 0) kind = HunterSupplyKind.ROCKETS;
            }
            if (kind == null) return finishRounds(ctx, contents, free, "no remaining supply type");
            TemporaryEquipment chosen = new TemporaryEquipment("regear-shulker", regear.shulkerPos, false, route.world, route.journal);
            chosen.signature(shulkers.get(best));
            chosen.milestone(ctx, "expected-before-taking");
            regear.shulker = chosen;
            regear.roundKind = kind;
            route.runtime.log("REGEAR_ROUND n=" + (regear.rounds + 1) + " kind=" + kind + " shulker=slot " + best);
            regear.save(ctx, "shulker-chosen");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private int bestSlot(Map<Integer, ShulkerSignature> shulkers, HunterSupplyKind kind) {
        int best = -1;
        int most = 0;
        for (Map.Entry<Integer, ShulkerSignature> entry : shulkers.entrySet()) {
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
        HunterRegear regear = route.regear;
        List<String> missing = regear.needs.unmet().stream().filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN)
            .map(need -> need.kind().label).toList();
        regear.roundKind = null;
        if (missing.isEmpty()) {
            regear.roundsDone = true;
            regear.stored = true;
        } else {
            regear.shortage = blocked != null ? blocked : contents.stream().anyMatch(ShulkerSignature::isShulker)
                ? "supplies missing: " + String.join(", ", missing) : "no supply shulker";
            route.runtime.log("REGEAR_SUPPLIES_MISSING " + missing);
        }
        route.runtime.log("REGEAR_ROUNDS_DONE rounds=" + regear.rounds + " rocketRounds=" + regear.rocketRounds
            + " free=" + free + " cause=" + cause);
        regear.save(ctx, "rounds-done");
        return Success.INSTANCE;
    }
}
