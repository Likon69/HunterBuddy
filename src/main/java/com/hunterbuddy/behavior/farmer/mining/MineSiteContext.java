package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.knowledge.ChunkObservation;
import com.hunterbuddy.behavior.farmer.knowledge.CoverageState;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneLookup;
import com.hunterbuddy.behavior.farmer.mission.MissionJournal;
import com.hunterbuddy.behavior.farmer.knowledge.WorldKnowledge;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.block.FallingBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.farmer.survey.ZoneCoverage;

public final class MineSiteContext {
    private final MaterialSite site;
    private final FarmerProfile profile;
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final MissionJournal journal;
    private final MineSiteMemory memory;
    private final Supplier<FarmerZone> zoneSource;
    private final Key<BlockPos> targetKey = new Key<>("mine-site-block", BlockPos.class, Scope.OWNER, false);
    private final Key<BlockPos> swimKey = new Key<>("mine-site-swim", BlockPos.class, Scope.OWNER, false);
    private MineSiteFacts facts;
    private FarmerZone zone;
    private FarmerZone recordedZone;
    private WorldKnowledge knowledge;
    private String failure = "";
    private BooleanSupplier retreatRequested = () -> false;

    private final MineBlockWork work = new MineBlockWork();
    private final MineAccessPlan access = new MineAccessPlan();

    public MineSiteContext(MaterialSite site, FarmerProfile profile, Supplier<FarmerZone> zoneSource, WorldReader world,
                           BaritoneBridge baritone, Outputs outputs, MissionJournal journal) {
        this.site = site;
        this.profile = profile;
        this.zoneSource = zoneSource;
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.journal = journal;
        memory = new MineSiteMemory(journal);
    }

    public MaterialSite site() { return site; }
    public FarmerProfile profile() { return profile; }
    public WorldReader world() { return world; }
    public BaritoneBridge baritone() { return baritone; }
    public Outputs outputs() { return outputs; }
    public MissionJournal journal() { return journal; }
    public MineSiteMemory memory() { return memory; }
    public Key<BlockPos> targetKey() { return targetKey; }
    public Key<BlockPos> swimKey() { return swimKey; }
    public MineSiteFacts facts() { return facts; }
    public FarmerZone zone() { return zone; }
    public FarmerZone recordedZone() { return recordedZone; }
    public WorldKnowledge knowledge() { return knowledge; }
    public String failure() { return failure; }

    public MineBlockWork work() { return work; }
    public MineAccessPlan access() { return access; }

    public void beginInitialization() {
        zone = zoneSource.get();
        work.clearRejections();
        failure = "";
    }

    public void refreshZone() { zone = recordedZone == null ? zoneSource.get() : recordedZone; }
    public void resolveCurrentZone() { zone = zoneSource.get(); }
    public void restoreZone(FarmerZone saved) { zone = saved; }
    public void restoreFacts(MineSiteFacts saved) { facts = saved; }
    public void noteFailure(String reason) { failure = reason; }
    public void retreatWhen(BooleanSupplier requested) { retreatRequested = requested; }

    public void refuseInvalidZone(IllegalStateException ex) {
        zone = null;
        failure = "invalid mining zone: " + ex.getMessage();
    }

    public void loadKnowledge(TickContext ctx) {
        knowledge = WorldKnowledge.load(ctx);
        recordedZone = zone;
    }

    public void chooseSurfaceBlock(BlockPos point, BlockPos stand) {
        work.chooseTarget(point);
        access.standAt(stand);
    }

    public boolean inside(BlockPos point) {
        return zone != null && world.inBounds(point)
            && zone.containsWithMargin(point.getX() + 0.5, point.getZ() + 0.5, FarmerZoneLookup.TARGET_MARGIN);
    }

    public boolean material(BlockPos point) {
        return inside(point) && world.loaded(point) && profile.blocks().contains(world.state(point).getBlock());
    }

    public boolean finished() {
        if (facts.pending == null && retreatRequested.getAsBoolean() && facts.outcome.isEmpty()) {
            facts.outcome = "mission retreat requested before another break";
        }
        return facts.mined >= MaterialSite.SHULKER_BLOCKS || !facts.outcome.isEmpty();
    }

    public void protectSupport(BlockPos floor) {
        BlockPos point = floor;
        facts.supports.add(point.asLong());
        while (world.loaded(point) && world.state(point).getBlock() instanceof FallingBlock) {
            point = point.down();
            if (!world.inBounds(point)) break;
            facts.supports.add(point.asLong());
        }
    }

    public void confirmBlock(TickContext ctx, BlockPos point) {
        if (facts.broken) return;
        if (!outputs.mining().confirmed(point)) throw new OperationFailure(FailureCode.NOT_CONFIRMED, "server break receipt is missing");
        facts.broken = true;
        if (facts.material) {
            facts.mined++;
            site.started = true;
        }
        else facts.excavated++;
        work.removeBlock(point);
        for (Direction direction : Direction.values()) {
            BlockPos next = point.offset(direction);
            if (inside(next) && !world.loaded(next)) facts.unexplored = true;
            if (material(next)) work.discoverBlock(next);
        }
        if (material(point)) work.discoverBlock(point);
        String chunk = ZoneCoverage.key(point.getX() >> 4, point.getZ() >> 4);
        knowledge.zone(recordedZone, profile).coverage.put(chunk,
            new ChunkObservation(CoverageState.OBSERVED, System.currentTimeMillis()));
        site.status = "observed";
        site.verifiedAt = 0;
        if (facts.changedChunks.add(chunk)) knowledge.save(ctx);
        save(ctx, "mine-site broken at=" + point.toShortString());
    }

    public void loseBlock(TickContext ctx, String milestone) {
        if (facts.pending != null && facts.broken) facts.lostBlocks.add(facts.pending);
        closeBlock(ctx, milestone);
    }

    public void closeBlock(TickContext ctx, String milestone) {
        if (facts.pending != null) work.changedSurface(BlockPos.fromLong(facts.pending));
        facts.pending = null;
        facts.broken = false;
        facts.before.clear();
        facts.entities.clear();
        facts.drops.clear();
        facts.dropCounts.clear();
        outputs.mining().releaseTool();
        save(ctx, milestone);
    }

    public void save(TickContext ctx, String milestone) {
        facts.blocks = new ArrayList<>(work.blocks().stream().map(BlockPos::asLong).toList());
        memory.save(ctx, facts, milestone);
    }

}
