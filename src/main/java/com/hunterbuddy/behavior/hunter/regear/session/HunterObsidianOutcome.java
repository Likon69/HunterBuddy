package com.hunterbuddy.behavior.hunter.regear.session;

public final class HunterObsidianOutcome {
    public enum Kind { REACHED, SKIPPED, AGAIN, BLOCKED }

    public record Verdict(Kind kind, String reason) {}

    public record Stock(int obsidian, int enderChests, int shulkers) {}

    public record Facts(int obsidian, int target, int enderChests, int enderChestFloor, boolean pickaxe, boolean stockRead, boolean stockHoldsEnderChests, boolean passGained, boolean obsidianWasNeed, String inventoryFull) {}

    public static final String NOT_THE_NEED = "obsidian was not the need of this pass";
    public static final String STOCK_HOLDS_MORE = "the supply stock still holds ender chests";

    private HunterObsidianOutcome() {}

    public static Verdict judge(Facts facts) {
        if (facts.obsidian() >= facts.target()) return new Verdict(Kind.REACHED, null);
        if (!facts.obsidianWasNeed()) return new Verdict(Kind.SKIPPED, NOT_THE_NEED);
        boolean convertible = facts.enderChests() > facts.enderChestFloor() + 1;
        if (convertible && facts.pickaxe()) return new Verdict(Kind.BLOCKED, "a conversion was still possible but its step is closed: " + facts.enderChests() + " ender chests, reserve " + facts.enderChestFloor());
        if (facts.inventoryFull() != null) return new Verdict(Kind.BLOCKED, facts.inventoryFull());
        if (facts.stockHoldsEnderChests()) {
            return facts.passGained() ? new Verdict(Kind.AGAIN, STOCK_HOLDS_MORE)
                : new Verdict(Kind.BLOCKED, STOCK_HOLDS_MORE + " but this pass gained nothing: obsidian " + facts.obsidian() + "/" + facts.target());
        }
        if (convertible) return new Verdict(Kind.BLOCKED, "no pickaxe without silk touch to convert " + facts.enderChests() + " ender chests");
        String stock = facts.stockRead() ? "the supply stock holds none" : "the supply stock was not read";
        return new Verdict(Kind.BLOCKED, "obsidian " + facts.obsidian() + "/" + facts.target() + ": no ender chest above the reserve (" + facts.enderChests() + ", reserve " + facts.enderChestFloor() + ") and " + stock);
    }

    public static int triggerMinimum(int settingMinimum, int target, boolean continuing) {
        return continuing ? target : Math.min(settingMinimum, target);
    }

    public static boolean raiseLowBox(int obsidian, int target, int fullBoxMissing) {
        return obsidian < target && obsidian >= fullBoxMissing;
    }

    public static boolean releases(Stock blocked, Stock now, int target, int boxCost) {
        return now.obsidian() >= target || now.enderChests() > blocked.enderChests() || now.shulkers() > blocked.shulkers()
            || blocked.obsidian() < boxCost && now.obsidian() >= boxCost;
    }
}
