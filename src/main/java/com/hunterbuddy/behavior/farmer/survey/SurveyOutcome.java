package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class SurveyOutcome {
    private MaterialSite selected;
    private BlockPos arrivalStand;
    private String result = "incomplete survey";
    private boolean interrupted;
    private boolean budgetRefused;

    public MaterialSite selected() { return selected; }
    public BlockPos arrivalStand() { return arrivalStand; }
    public String result() { return result; }
    public boolean interrupted() { return interrupted; }
    public boolean budgetRefused() { return budgetRefused; }
    public void chooseSite(MaterialSite site) { selected = site; }
    public void noteArrivalStand(BlockPos point) { arrivalStand = point; }
    public void noteResult(String message) { result = message; }
    void resume() { interrupted = false; }
    void clearBudgetRefusal() { budgetRefused = false; }

    public void interruptForRetreat() {
        interrupted = true;
        selected = null;
        result = "survey interrupted for mission retreat";
    }

    public void selectMeasuredSite(MaterialSite site) {
        selected = site;
        result = "site measured: " + site.quantity() + " blocks, on-site validation required";
    }

    public void completeCoverage(boolean temporarilyUnavailable) {
        interrupted = temporarilyUnavailable;
        result = interrupted ? "survey paused while known sites are temporarily avoided"
            : "zone fully verified; no accessible site with at least 1728 blocks";
    }

    public void yieldToMission(MaterialSite site, BooleanSupplier interruption) {
        selected = site;
        interrupted = interruption.getAsBoolean();
    }

    public void noteFailure(boolean refused, Supplier<String> message) {
        budgetRefused = refused;
        result = message.get();
    }
}
