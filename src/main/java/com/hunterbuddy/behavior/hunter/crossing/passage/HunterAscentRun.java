package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.util.math.BlockPos;

final class HunterAscentRun {
    private static final int STALL_BASE_TICKS = HunterAscentCheck.ROCKET_SPACING_TICKS * 3;
    private static final int STALL_TICKS_PER_BLOCK = 2;
    private static final int GLIDE_START_BLOCKS_ABOVE_FEET = 3;
    private static final int MAX_REOPENINGS = 1;
    private static final int CLIMB_LOG_TICKS = 20;
    private static final double BLOCK_CENTRE_OFFSET = 0.5;
    private static final long NO_REOPENING = Long.MIN_VALUE / 2;
    private final Consumer<String> log;
    private final IntSupplier handoffHeight;
    private boolean surfaceNoted;
    private int startY;
    private int rockets;
    private int blocks;
    private int reopenings;
    private long reopenStartTick = NO_REOPENING;
    private int stallTicks;
    private long lastRocketTick;
    private long miningStartTick;
    private long lastClimbLogTick = Long.MIN_VALUE / 2;
    private BlockPos miningBlock;
    private long breakTicksTotal;
    private int breaksMeasured;
    private long bestTick;
    private boolean miningFailed;
    private BlockPos trackedSolid;
    private long trackedSince;
    private double bestY;
    private final HunterAscentHazard hazards = new HunterAscentHazard();
    private String reason = "";

    HunterAscentRun(Consumer<String> log, IntSupplier handoffHeight) { this.log = log; this.handoffHeight = handoffHeight; }

    void begin(WorldReader world, HunterAscentColumn.Reading column, long tick) {
        startY = world.feet().getY();
        rockets = 0;
        blocks = 0;
        reopenings = 0;
        reopenStartTick = NO_REOPENING;
        breakTicksTotal = 0;
        breaksMeasured = 0;
        miningBlock = null;
        lastRocketTick = Long.MIN_VALUE / 2;
        stallTicks = STALL_BASE_TICKS + column.skyBlocks() * STALL_TICKS_PER_BLOCK;
        reason = "";
        miningFailed = false;
        trackedSolid = null;
        hazards.reset();
        surfaceNoted = false;
    }

    void startClimb(double y, long tick) {
        bestY = y;
        bestTick = tick;
    }

    boolean observeHeight(double y, long tick) {
        if (y <= bestY + 0.5) return false;
        bestY = y;
        bestTick = tick;
        return true;
    }

    void noteRocket(long tick) { rockets++; lastRocketTick = tick; }

    void noteMiningStart(BlockPos pos, long tick) {
        if (pos.equals(miningBlock)) return;
        miningBlock = pos;
        miningStartTick = tick;
    }

    void noteBlock(long tick) {
        blocks++;
        bestTick = tick;
        if (miningBlock == null) return;
        breakTicksTotal += tick - miningStartTick;
        breaksMeasured++;
        miningBlock = null;
    }

    void noteReopenStart(long tick) { reopenStartTick = tick; }

    void noteReopening() {
        reopenings++;
        reopenStartTick = NO_REOPENING;
    }

    void fail(String why) { reason = why; }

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

    boolean blockedAbove(WorldReader world) { return solidAbove() && HunterAscentColumn.touchesHead(world.feet().getY(), hazards.reading().solid().getY()); }

    boolean canReopen() { return reopenings < MAX_REOPENINGS; }

    long lastRocketTick() { return lastRocketTick; }

    int handoffBlocks() { return handoffHeight.getAsInt(); }

    String reason() { return reason; }

    HunterAscentColumn.Reading reading() { return hazards.reading(); }

    boolean solidAbove() { return hazards.reading() != null && hazards.reading().solid() != null; }

    int ticksPerBlock() {
        long measured = breaksMeasured == 0 ? 0 : breakTicksTotal / breaksMeasured;
        return (int) Math.max(HunterAscentCheck.PICKAXE_STONE_BREAK_TICKS, measured);
    }

    boolean surfaced(WorldReader world) {
        HunterAscentColumn.Reading column = HunterAscentColumn.read(world);
        return column.clear() && column.skyBlocks() != HunterAscentColumn.UNKNOWN_BLOCKS
            && world.feet().getY() >= world.terrainTopY(world.feet()) + GLIDE_START_BLOCKS_ABOVE_FEET;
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
        if (found != null) reason = found;
        return found;
    }

    long reopenStartTick() { return reopenStartTick; }

    long bestTick() { return bestTick; }

    int stallTicks() { return stallTicks; }

    void noteCheck(String fields) { log.accept("ROCKET_ASCENT stage=check result=ok " + fields); }

    void noteClimb(WorldReader world, long tick) {
        if (tick - lastClimbLogTick < CLIMB_LOG_TICKS) return;
        lastClimbLogTick = tick;
        HunterAscentColumn.Reading column = hazards.reading();
        BlockPos solid = column == null ? null : column.solid();
        String reach = solid == null ? "none" : String.format(java.util.Locale.ROOT, "%.1f", solid.getY() + BLOCK_CENTRE_OFFSET - world.eyes().y());
        log.accept("ROCKET_ASCENT stage=climb y=" + world.feet().getY() + " rockets=" + rockets + " mined=" + blocks + " solid=" + (solid == null ? "none" : solid.toShortString())
            + " reach=" + reach + " look=silent water=" + (column != null && column.water()));
    }

    int falling() { return hazards.reading() == null ? 0 : hazards.reading().falling(); }

    void note(String stage, int y, String extra) {
        log.accept("ROCKET_ASCENT stage=" + stage + " rise=" + (y - startY) + " rockets=" + rockets + " blocks=" + blocks + " water=" + (hazards.reading() != null && hazards.reading().water()) + (extra.isEmpty() ? "" : " " + extra));
    }
}
