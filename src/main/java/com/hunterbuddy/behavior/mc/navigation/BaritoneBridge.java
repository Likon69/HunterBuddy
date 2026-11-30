package com.hunterbuddy.behavior.mc.navigation;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.pathing.goals.Goal;
import baritone.api.process.IBaritoneProcess;
import baritone.api.utils.IInputOverrideHandler;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.BlockPos;

public final class BaritoneBridge {
    private final BaritoneCorridor corridor = new BaritoneCorridor();
    private final BaritoneEvents events = new BaritoneEvents();
    private final BaritoneGatePause gatePause = new BaritoneGatePause();
    private static volatile double lastSentDistance = Double.NaN;
    private IBaritone baritone;
    private boolean resolved;
    private BooleanSupplier inNether = this::playerInNether;
    private BooleanSupplier inOverworld = this::playerInOverworld;

    private IBaritone instance() {
        if (!resolved) {
            resolved = true;
            FabricLoader loader = FabricLoader.getInstance();
            if (loader.isModLoaded("baritone-meteor") || loader.isModLoaded("baritone")) {
                baritone = BaritoneAPI.getProvider().getPrimaryBaritone();
                if (baritone != null) {
                    baritone.getGameEventHandler().registerEventListener(events);
                    baritone.getPathingControlManager().registerProcess(gatePause);
                }
            }
        }
        return baritone;
    }

    public Optional<IInputOverrideHandler> inputs() {
        return Optional.ofNullable(instance()).map(IBaritone::getInputOverrideHandler);
    }

    public BaritoneSnapshot capture() {
        IBaritone current = instance();
        if (current == null) return new BaritoneSnapshot(false, false, false, false, false, false, "none", false, false);
        boolean controlled = List.of(current.getCustomGoalProcess(), current.getFollowProcess(), current.getMineProcess(),
            current.getBuilderProcess(), current.getExploreProcess(), current.getFarmProcess(), current.getGetToBlockProcess(),
            current.getElytraProcess()).stream().anyMatch(IBaritoneProcess::isActive);
        return new BaritoneSnapshot(true, current.getPathingBehavior().isPathing(), current.getPathingBehavior().hasPath(),
            current.getCustomGoalProcess().isActive(), current.getPathingBehavior().getInProgress().isPresent(), controlled,
            events.last(), current.getElytraProcess().isActive(), current.getElytraProcess().currentDestination() != null);
    }

    public Settings settings() {
        requireInstance();
        return BaritoneAPI.getSettings();
    }

    public long failures() {
        return events.failures();
    }

    public boolean belongsTo(Goal goal) {
        IBaritone current = instance();
        if (current == null) return false;
        if (List.of(current.getFollowProcess(), current.getMineProcess(), current.getBuilderProcess(), current.getExploreProcess(),
            current.getFarmProcess(), current.getGetToBlockProcess(), current.getElytraProcess()).stream().anyMatch(IBaritoneProcess::isActive)) return false;
        if (current.getCustomGoalProcess().isActive()) return current.getCustomGoalProcess().getGoal() == goal;
        Goal pathGoal = current.getPathingBehavior().getGoal();
        return pathGoal == null || pathGoal == goal;
    }

    public void start(Goal goal) {
        IBaritone current = requireInstance();
        if (current.getElytraProcess().isActive()) { com.hunterbuddy.behavior.mc.flight.FlightEvents.note("baritone-forceCancel-before-ground-goal"); current.getPathingBehavior().forceCancel(); }
        current.getCustomGoalProcess().setGoalAndPath(goal);
    }

    public void setGoal(Goal goal) { requireInstance().getCustomGoalProcess().setGoal(goal); }
    public Goal goal() {
        IBaritone current = instance();
        if (current == null) return null;
        Goal goal = current.getCustomGoalProcess().getGoal();
        return goal == null ? current.getPathingBehavior().getGoal() : goal;
    }
    public int pathLength() {
        IBaritone current = instance();
        return current == null ? 0 : current.getPathingBehavior().getPath().map(path -> path.length()).orElse(0);
    }

    public boolean retains(Goal goal) {
        IBaritone current = instance();
        return current != null && (current.getCustomGoalProcess().isActive() && current.getCustomGoalProcess().getGoal() == goal
            || current.getPathingBehavior().getGoal() == goal && (current.getPathingBehavior().hasPath() || current.getPathingBehavior().getInProgress().isPresent()));
    }

    public void pause(boolean pause) {
        requireInstance();
        gatePause.pause(pause);
    }

    public boolean elytraAvailable() {
        IBaritone current = instance();
        return current != null && (inNether.getAsBoolean() || inOverworld.getAsBoolean()) && current.getElytraProcess().isLoaded();
    }

    private boolean playerInNether() { return playerIn("minecraft:the_nether"); }

    private boolean playerInOverworld() { return playerIn("minecraft:overworld"); }

    private boolean playerIn(String dimension) {
        IBaritone current = instance();
        return current.getPlayerContext().player() != null
            && current.getPlayerContext().world().getRegistryKey().getValue().toString().equals(dimension);
    }

    public void pathCorridor(long[] cells) {
        IBaritone current = instance();
        if (current != null) corridor.update(current.getElytraProcess(), cells);
    }

    public void clearPathCorridor() { pathCorridor(new long[0]); }

    public void flyTo(BlockPos destination) {
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        lastSentDistance = player == null ? Double.NaN : Math.sqrt(player.getBlockPos().getSquaredDistance(destination));
        com.hunterbuddy.HunterBuddyAddon.LOG.info("HunterBot ELYTRA_GOAL_SENT pos=" + destination.getX() + "," + destination.getY() + "," + destination.getZ()
            + " dist=" + Math.round(lastSentDistance));
        com.hunterbuddy.behavior.mc.flight.FlightEvents.note("elytra-pathTo");
        requireInstance().getElytraProcess().pathTo(destination);
    }

    public static double lastSentDistance() { return lastSentDistance; }

    public boolean elytraActive() {
        IBaritone current = instance();
        return current != null && current.getElytraProcess().isActive();
    }

    public BlockPos elytraDestination() {
        IBaritone current = instance();
        return current == null || !current.getElytraProcess().isActive() ? null : current.getElytraProcess().currentDestination();
    }

    public boolean ownsFlight(BlockPos destination) {
        IBaritone current = instance();
        return current != null && current.getElytraProcess().isActive() && destination.equals(current.getElytraProcess().currentDestination());
    }

    public boolean pauseReady() {
        return gatePause.ready() || !capture().pathing();
    }

    public boolean cancel() {
        com.hunterbuddy.behavior.mc.flight.FlightEvents.note("baritone-cancelEverything");
        return requireInstance().getPathingBehavior().cancelEverything();
    }

    public boolean releaseElytra() {
        boolean active = elytraActive();
        if (active) forceCancel();
        return active;
    }

    public void forceCancel() {
        requireInstance().getPathingBehavior().forceCancel();
    }

    public void clearInputs() {
        requireInstance().getInputOverrideHandler().clearAllKeys();
    }

    private IBaritone requireInstance() {
        return Optional.ofNullable(instance()).orElseThrow(() -> new IllegalStateException("Baritone is unavailable"));
    }
}
