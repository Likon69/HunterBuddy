package com.hunterbuddy.behavior.resource;

import baritone.api.Settings;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.Objects;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.HunterBuddyAddon;

public final class ElytraOutput {
    private static final int GRACE_TICKS = 20;
    private final BaritoneBridge bridge;
    private final WorldReader world;
    private Lease lease;
    private BlockPos destination;
    private BlockPos launched;
    private Mode mode = Mode.IDLE;
    private Flight flight = Flight.NONE;
    private int starting;
    private Saved saved;
    private boolean rockets;
    private ElytraTakeoff takeoff = ElytraTakeoff.OURS;
    private Settings.Setting<Boolean> holdSetting;
    private Settings.Setting<Boolean> standingSetting;
    private Settings.Setting<Boolean> aboveLimitSetting;

    public ElytraOutput(BaritoneBridge bridge, WorldReader world) { this.bridge = bridge; this.world = world; }

    public String apply(Lease lease, BlockPos destination, boolean rockets, ElytraTakeoff takeoff) {
        if (this.lease == lease && mode == Mode.ACTIVE) {
            if (!this.destination.equals(destination)) launch(destination);
            return null;
        }
        if (mode != Mode.IDLE) throw new IllegalStateException("elytra output still owns its lease");
        if (!bridge.elytraAvailable() || !world.elytraEquipped()) return "Baritone elytra flight is unavailable";
        boolean flying = flight != Flight.NONE && bridge.elytraActive();
        if (!flying && (bridge.capture().inControl() || bridge.capture().pathing() || bridge.capture().calcInProgress())) {
            return "another Baritone process still owns control";
        }
        boolean adopt = adopts(flying && redirected(), bridge.elytraDestination(), launched, destination);
        this.lease = lease;
        this.rockets = rockets;
        this.takeoff = takeoff;
        saveSettings();
        mode = Mode.ACTIVE;
        if (adopt) this.destination = destination.toImmutable();
        else launch(destination);
        return null;
    }

    private void launch(BlockPos destination) {
        bridge.flyTo(destination);
        this.destination = destination.toImmutable();
        launched = this.destination;
        flight = Flight.STARTING;
        starting = 0;
    }

    static boolean adopts(boolean redirected, BlockPos current, BlockPos launched, BlockPos requested) {
        return redirected && (requested.equals(current) || requested.equals(launched));
    }

    private boolean redirected() {
        return launched != null && bridge.elytraActive() && !bridge.ownsFlight(launched);
    }

    private void cancelFlight() {
        if (flight == Flight.NONE || redirected()) return;
        bridge.forceCancel();
        bridge.clearInputs();
        flight = Flight.NONE;
    }

    private void saveSettings() {
        var settings = bridge.settings();
        holdSetting = booleanSetting("elytraholdfireworks");
        standingSetting = takeoff == ElytraTakeoff.OURS ? booleanSetting("elytrastandingtakeoff") : null;
        aboveLimitSetting = booleanSetting("elytraallowabovebuildlimit");
        saved = new Saved(holdSetting == null ? false : holdSetting.value, settings.elytraAutoJump.value,
            standingSetting == null ? false : standingSetting.value, settings.elytraAutoSwap.value, settings.allowInventory.value,
            aboveLimitSetting == null ? false : aboveLimitSetting.value);
        if (aboveLimitSetting != null) {
            aboveLimitSetting.value = false;
            HunterBuddyAddon.LOG.info("HunterBot ELYTRA_ABOVE_LIMIT set=false user=" + saved.aboveLimit());
        }
        if (holdSetting != null) holdSetting.value = !rockets;
        if (takeoff == ElytraTakeoff.OURS) settings.elytraAutoJump.value = false;
        if (standingSetting != null) standingSetting.value = false;
        settings.elytraAutoSwap.value = false;
        settings.allowInventory.value = false;
    }

    @SuppressWarnings("unchecked")
    private Settings.Setting<Boolean> booleanSetting(String name) {
        Settings.Setting<?> setting = bridge.settings().byLowerName.get(name);
        return setting != null && setting.value instanceof Boolean ? (Settings.Setting<Boolean>) setting : null;
    }

    private void restoreSettings() {
        var settings = bridge.settings();
        if (holdSetting != null && Objects.equals(holdSetting.value, !rockets)) holdSetting.value = saved.hold();
        if (!settings.elytraAutoJump.value) settings.elytraAutoJump.value = saved.jump();
        if (standingSetting != null && !standingSetting.value) standingSetting.value = saved.standing();
        if (!settings.elytraAutoSwap.value) settings.elytraAutoSwap.value = saved.swap();
        if (!settings.allowInventory.value) settings.allowInventory.value = saved.inventory();
        if (aboveLimitSetting != null && !aboveLimitSetting.value) {
            aboveLimitSetting.value = saved.aboveLimit();
            HunterBuddyAddon.LOG.info("HunterBot ELYTRA_ABOVE_LIMIT restored=" + saved.aboveLimit());
        }
    }

    public boolean owns() { return flight != Flight.NONE && mode != Mode.YIELDING; }

    public boolean completed(BlockPos target) {
        return target != null && target.equals(launched) && flight == Flight.NONE && !bridge.elytraActive();
    }

    public boolean launched(BlockPos target) { return target != null && target.equals(launched); }

    public void restart(Lease candidate, BlockPos target) {
        if (lease == candidate && mode == Mode.ACTIVE && destination.equals(target)
            && flight == Flight.NONE && !bridge.capture().inControl()) launch(target);
    }
    public boolean attached() { return mode != Mode.IDLE; }
    public String leaseOwner() { return lease == null ? "none" : lease.owner(); }

    public boolean noRockets() { return owns() && (!rockets || lease == null || lease.state() != LeaseState.GRANTED); }
    public boolean borrowed() { return mode == Mode.YIELDING; }

    public void suspend(boolean borrowed) {
        if (mode == Mode.IDLE) return;
        if (borrowed && mode != Mode.YIELDING) { restoreSettings(); mode = Mode.YIELDING; }
        else if (mode != Mode.YIELDING) mode = Mode.PAUSED;
        bridge.pause(mode != Mode.YIELDING || flight != Flight.NONE);
    }

    public void releaseForUser() {
        boolean elytra = bridge.releaseElytra();
        if (elytra) bridge.clearInputs();
        bridge.clearPathCorridor();
        flight = Flight.NONE;
        HunterBuddyAddon.LOG.info("HunterBot PAUSE_RELEASE elytra=" + elytra + " corridor=true lease=parked");
    }

    public void advance() {
        boolean active = bridge.elytraActive();
        if (flight == Flight.STARTING) {
            if (active) flight = Flight.RUNNING;
            else if (++starting > GRACE_TICKS) flight = Flight.NONE;
        } else if (flight == Flight.RUNNING && !active) flight = Flight.NONE;
        if (mode == Mode.YIELDING && flight == Flight.NONE) bridge.pause(false);
    }

    public boolean resume() {
        if (mode == Mode.IDLE || mode == Mode.ACTIVE) return true;
        if (flight == Flight.NONE && (bridge.capture().inControl() || bridge.capture().pathing() || bridge.capture().calcInProgress())) return false;
        if (mode == Mode.YIELDING) saveSettings();
        bridge.pause(false);
        mode = Mode.ACTIVE;
        return true;
    }

    public boolean stop(Lease lease) {
        if (this.lease != lease || mode == Mode.IDLE) return true;
        bridge.pause(false);
        cancelFlight();
        if (mode != Mode.YIELDING) restoreSettings();
        mode = Mode.IDLE;
        this.lease = null;
        return true;
    }

    public void release() {
        if (lease != null) stop(lease);
        else cancelFlight();
    }

    public String status() { return mode == Mode.IDLE ? null : "ELYTRA " + mode + " " + destination + " rockets=" + rockets; }
    private record Saved(boolean hold, boolean jump, boolean standing, boolean swap, boolean inventory, boolean aboveLimit) { }
    private enum Mode { IDLE, ACTIVE, PAUSED, YIELDING }
    private enum Flight { NONE, STARTING, RUNNING }
}
