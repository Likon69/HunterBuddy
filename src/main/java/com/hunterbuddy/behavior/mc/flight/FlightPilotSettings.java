package com.hunterbuddy.behavior.mc.flight;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import java.util.function.Consumer;

public final class FlightPilotSettings {
    private EquipmentJournal equipmentJournal = new BlackboardEquipmentJournal("farmer", null);
    private int minimumCruiseY = 96;
    private boolean pilotClaimHeld;
    private int cruiseRounds = 72;
    private boolean launchPillarAllowed = true;
    private Consumer<TickContext> observer = ctx -> {};

    public EquipmentJournal equipmentJournal() { return equipmentJournal; }
    public int minimumCruiseY() { return minimumCruiseY; }
    public boolean pilotClaimHeld() { return pilotClaimHeld; }
    public int cruiseRounds() { return cruiseRounds; }
    public boolean launchPillarAllowed() { return launchPillarAllowed; }
    public void useEquipmentJournal(EquipmentJournal journal) { equipmentJournal = journal; }
    public void cruiseAtLeast(int y) { minimumCruiseY = y; }
    public void retainPilotClaim() { pilotClaimHeld = true; }
    public void forbidLaunchPillar() { launchPillarAllowed = false; }
    public void allowCruiseRounds(int rounds) { cruiseRounds = rounds; }
    public void observeWith(Consumer<TickContext> action) { observer = action; }
    public void observe(TickContext ctx) { observer.accept(ctx); }
}
