package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.ShulkerSignature;
import com.hunterbuddy.behavior.mc.TemporaryEquipment;
import java.util.List;
import net.minecraft.item.ItemStack;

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
            List<HunterSupplyNeed> unmet = regear.needs.unmet();
            int best = -1;
            long bestScore = 0;
            for (int slot = 0; slot < contents.size(); slot++) {
                if (!ShulkerSignature.isShulker(contents.get(slot))) continue;
                long score = HunterRegearNeeds.coverage(unmet, ShulkerSignature.of(contents.get(slot), route.world).contents());
                if (score > bestScore) {
                    best = slot;
                    bestScore = score;
                }
            }
            if (best < 0) {
                if (unmet.stream().allMatch(need -> need.kind() == HunterSupplyKind.OBSIDIAN)) {
                    regear.stored = true;
                    route.runtime.log("REGEAR_OBSIDIAN_UNAVAILABLE");
                    regear.save(ctx, "no-obsidian-supply");
                } else {
                    boolean shulkerPresent = contents.stream().anyMatch(ShulkerSignature::isShulker);
                    regear.shortage = shulkerPresent ? "supplies missing: " + String.join(", ", unmet.stream()
                        .filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN).map(need -> need.kind().label).toList()) : "no supply shulker";
                    regear.save(ctx, shulkerPresent ? "supplies-missing" : "no-supply-shulker");
                }
                return Success.INSTANCE;
            }
            TemporaryEquipment chosen = new TemporaryEquipment("regear-shulker", regear.shulkerPos, false, route.world, route.journal);
            chosen.signature(ShulkerSignature.of(contents.get(best), route.world));
            chosen.milestone(ctx, "expected-before-taking");
            regear.shulker = chosen;
            route.runtime.log("REGEAR_SHULKER slot=" + best + " score=" + bestScore + " unmet=" + unmet.stream().map(need -> need.kind().label).toList());
            regear.save(ctx, "shulker-chosen");
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
