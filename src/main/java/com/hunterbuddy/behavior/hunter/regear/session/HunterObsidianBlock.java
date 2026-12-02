package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.hunter.regear.session.HunterObsidianOutcome.Facts;
import com.hunterbuddy.behavior.hunter.regear.session.HunterObsidianOutcome.Kind;
import com.hunterbuddy.behavior.hunter.regear.session.HunterObsidianOutcome.Stock;
import com.hunterbuddy.behavior.hunter.regear.session.HunterObsidianOutcome.Verdict;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearNeeds;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.Consumer;

public final class HunterObsidianBlock {
    private String blocker;
    private Stock blockedStock;
    private Stock passStart;
    private boolean obsidianWasNeed;
    private boolean stockRead;
    private boolean stockHoldsEnderChests;
    private String inventoryFull;
    private boolean blockedByInventory;
    private int blockedFree = -1;
    private String again;

    public boolean blocked() { return blocker != null; }
    public String blocker() { return blocker; }

    public boolean continues() { return again != null; }
    public String continueReason() { return again; }

    public void beginPass(Stock start, boolean obsidianNeeded) {
        passStart = start;
        obsidianWasNeed = obsidianNeeded;
        stockRead = false;
        stockHoldsEnderChests = false;
        inventoryFull = null;
    }

    public void stockRead(boolean holdsEnderChests) {
        stockRead = true;
        stockHoldsEnderChests = holdsEnderChests;
    }

    public void inventoryFull(String reason) { inventoryFull = reason; }

    public Verdict conclude(Stock endWithRecoverable, int target, int enderChestFloor, boolean pickaxe, Consumer<String> log) {
        boolean gained = passStart != null && (endWithRecoverable.obsidian() > passStart.obsidian() || endWithRecoverable.enderChests() > passStart.enderChests());
        Verdict verdict = HunterObsidianOutcome.judge(new Facts(endWithRecoverable.obsidian(), target, endWithRecoverable.enderChests(), enderChestFloor, pickaxe,
            stockRead, stockHoldsEnderChests, gained, obsidianWasNeed, inventoryFull));
        if (verdict.kind() == Kind.SKIPPED) return verdict;
        again = verdict.kind() == Kind.AGAIN ? verdict.reason() : null;
        blockedByInventory = verdict.kind() == Kind.BLOCKED && verdict.reason().equals(inventoryFull);
        set(verdict.kind() == Kind.BLOCKED ? verdict.reason() : null, "obsidianWithRecoverable=" + endWithRecoverable.obsidian(), log);
        return verdict;
    }

    public void observe(Stock now, int target, int boxCost, boolean boxKnown, IntSupplier freeSlots, Consumer<String> log) {
        if (now.obsidian() >= target && again != null) {
            again = null;
            log.accept("REGEAR_CONTINUATION ended reason=target-reached obsidian=" + now.obsidian());
        }
        if (blocker == null) return;
        if (now.obsidian() >= target) {
            set(null, "obsidian=" + now.obsidian(), log);
            return;
        }
        if (boxKnown) return;
        if (blockedByInventory) {
            int free = freeSlots.getAsInt();
            if (blockedFree < 0) blockedFree = free;
            else if (free > blockedFree && HunterRegearNeeds.roomLeft(free, now.obsidian())) {
                log.accept("OBSIDIAN_BLOCKER released reason=inventory-room-grew from=" + blockedFree + " to=" + free + " now=" + now);
                set(null, "obsidian=" + now.obsidian(), log);
            }
            return;
        }
        if (blockedStock == null) {
            blockedStock = now;
            return;
        }
        if (HunterObsidianOutcome.releases(blockedStock, now, target, boxCost)) {
            log.accept("OBSIDIAN_BLOCKER released reason=a-new-outcome-is-possible before=" + blockedStock + " now=" + now);
            set(null, "obsidian=" + now.obsidian(), log);
        }
    }

    public void dropContinuation(String reason, Consumer<String> log) {
        if (again == null) return;
        again = null;
        obsidianWasNeed = false;
        log.accept("REGEAR_CONTINUATION ended reason=" + reason);
    }

    public void reset() {
        blocker = null;
        blockedStock = null;
        passStart = null;
        obsidianWasNeed = false;
        stockRead = false;
        stockHoldsEnderChests = false;
        inventoryFull = null;
        blockedByInventory = false;
        blockedFree = -1;
        again = null;
    }

    private void set(String reason, String count, Consumer<String> log) {
        blockedStock = null;
        blockedFree = -1;
        if (Objects.equals(reason, blocker)) return;
        blocker = reason;
        log.accept("OBSIDIAN_EXHAUSTED " + (reason != null ? "set reason=" + reason : "cleared") + " " + count);
    }
}
