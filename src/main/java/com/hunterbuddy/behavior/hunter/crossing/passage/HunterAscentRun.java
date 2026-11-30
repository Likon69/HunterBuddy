package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.util.math.BlockPos;

final class HunterAscentRun {
    private static final int GLIDE_START_BLOCKS_ABOVE_FEET = 3;
    private static final int CLIMB_LOG_TICKS = 20;
    private static final double BLOCK_CENTRE_OFFSET = 0.5;
    private final Consumer<String> log;
    private final IntSupplier handoffHeight;
    private boolean surfaceNoted;
    private int startY;
    private int rockets;
    private int blocks;
    private long lastRocketTick;
    private int boostTicks;
    private int gapTicks;
    private long miningStartTick;
    private long lastClimbLogTick = Long.MIN_VALUE / 2;
    private BlockPos miningBlock;
    private final HunterAscentMined mined;
    private final HunterAscentPinned pinned;
    private final java.util.Set<BlockPos> refused = new java.util.HashSet<>();
    private long breakTicksTotal;
    private int breaksMeasured;
    private boolean miningFailed;
    private BlockPos trackedSolid;
    private long trackedSince;
    private double bestY;
    private final HunterAscentHazard hazards = new HunterAscentHazard();
    private String reason = "";
    private String rocketRefusal = "";

    HunterAscentRun(Consumer<String> log, IntSupplier handoffHeight) {
        this.log = log;
        this.handoffHeight = handoffHeight;
        this.mined = new HunterAscentMined(log);
        this.pinned = new HunterAscentPinned(log);
    }

    void begin(WorldReader world, HunterAscentColumn.Reading column, long tick) {
        startY = world.feet().getY();
        rockets = 0;
        blocks = 0;
        breakTicksTotal = 0;
        breaksMeasured = 0;
        miningBlock = null;
        refused.clear();
        lastRocketTick = Long.MIN_VALUE / 2;
        reason = "";
        rocketRefusal = "";
        miningFailed = false;
        trackedSolid = null;
        hazards.reset();
        surfaceNoted = false;
    }

    void startClimb(double y, long tick) {
        bestY = y;
        pinned.begin(tick);
    }

    boolean observeHeight(double y, long tick) {
        if (y <= bestY + 0.5) return false;
        bestY = y;
        pinned.gain(tick);
        return true;
    }

    boolean pinned(long tick) { return pinned.pinned(tick); }

    void notePinned(long tick, WorldReader world) {
        if (hazards.reading() == null) return;
        BlockPos feet = world.feet();
        pinned.note(tick, hazards.reading().ceiling(), feet.getX(), feet.getY(), feet.getZ());
    }

    void notePush(int boost, int gap) {
        boostTicks = boost;
        gapTicks = gap;
    }

    void noteRocket(long tick) { rockets++; lastRocketTick = tick; }

    void noteMiningStart(BlockPos pos, long tick) {
        if (pos.equals(miningBlock)) return;
        miningBlock = pos;
        miningStartTick = tick;
    }

    void noteBlock(long tick) {
        blocks++;
        if (miningBlock == null) return;
        mined.confirm(miningBlock);
        pinned.gain(tick);
        breakTicksTotal += tick - miningStartTick;
        breaksMeasured++;
        miningBlock = null;
    }

    void fail(String why) { reason = why; }

    void noteRocketRefusal(String value) { rocketRefusal = value; }

    String rocketRefusal() { return rocketRefusal; }

    void noteMiningFailed() { miningFailed = true; }

    boolean miningFailed() { return miningFailed; }

    long solidAge(BlockPos solid, long tick) {
        if (solid == null) {
            trackedSolid = null;
            return 0;
        }
        if (!solid.equals(trackedSolid)) {
            trackedSolid = solid;
            trackedSince = tick;
        }
        return tick - trackedSince;
    }

    long lastRocketTick() { return lastRocketTick; }

    int handoffBlocks() { return handoffHeight.getAsInt(); }

    String reason() { return reason; }

    HunterAscentColumn.Reading reading() { return hazards.reading(); }

    BlockPos target() {
        if (hazards.reading() == null) return null;
        return hazards.reading().ceiling().stream().filter(pos -> !refused.contains(pos)).findFirst().orElse(null);
    }

    void refuse(BlockPos pos) { if (pos != null) refused.add(pos.toImmutable()); }

    boolean solidAbove() { return target() != null; }

    int ticksPerBlock() {
        long measured = breaksMeasured == 0 ? 0 : breakTicksTotal / breaksMeasured;
        return (int) Math.max(HunterAscentCheck.PICKAXE_STONE_BREAK_TICKS, measured);
    }

    boolean surfaced(WorldReader world) {
        return HunterAscentColumn.outOfTheGround(world) && world.feet().getY() >= world.terrainTopY(world.feet()) + GLIDE_START_BLOCKS_ABOVE_FEET;
    }

    boolean handedOff(WorldReader world) {
        return surfaced(world) && world.feet().getY() >= world.terrainTopY(world.feet()) + handoffBlocks();
    }

    void noteSurface(WorldReader world) {
        if (surfaceNoted || !surfaced(world)) return;
        surfaceNoted = true;
        note("surfaced", world.feet().getY(), "");
    }

    void noteHandoff(WorldReader world) { note("handoff", world.feet().getY(), "height=" + (world.feet().getY() - world.terrainTopY(world.feet()))); }

    String hazard(WorldReader world, Outputs outputs, Sensors sensors) {
        String found = hazards.check(this, world, outputs, sensors);
        if (hazards.reading() != null) mined.noteSeen(hazards.reading().ceiling(), world.feet().getY());
        if (found != null) reason = found;
        return found;
    }

    void noteCheck(String fields) { log.accept("ROCKET_ASCENT stage=check result=ok " + fields); }

    void noteClimb(WorldReader world, long tick) {
        if (tick - lastClimbLogTick < CLIMB_LOG_TICKS) return;
        lastClimbLogTick = tick;
        HunterAscentColumn.Reading column = hazards.reading();
        BlockPos solid = column == null ? null : column.solid();
        String reach = solid == null ? "none" : String.format(java.util.Locale.ROOT, "%.1f", solid.getY() + BLOCK_CENTRE_OFFSET - world.eyes().y());
        log.accept("ROCKET_ASCENT stage=climb y=" + world.feet().getY() + " rockets=" + rockets + " mined=" + blocks + " solid=" + (solid == null ? "none" : solid.toShortString())
            + " boostTicks=" + boostTicks + " gapTicks=" + gapTicks + " reach=" + reach + " pitch=" + String.format(java.util.Locale.ROOT, "%.0f", world.client().player.getPitch()) + " water=" + (column != null && column.water()));
    }

    int falling() { return hazards.reading() == null ? 0 : hazards.reading().falling(); }

    void note(String stage, int y, String extra) {
        log.accept("ROCKET_ASCENT stage=" + stage + " rise=" + (y - startY) + " rockets=" + rockets + " boostTicks=" + boostTicks + " gapTicks=" + gapTicks + " blocks=" + blocks + " water=" + (hazards.reading() != null && hazards.reading().water()) + (extra.isEmpty() ? "" : " " + extra));
    }
}
