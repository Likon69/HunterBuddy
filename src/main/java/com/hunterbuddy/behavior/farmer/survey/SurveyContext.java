package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.farmer.mission.MissionJournal;
import com.hunterbuddy.behavior.farmer.profile.FarmerSettings;
import com.hunterbuddy.behavior.farmer.knowledge.CoverageState;
import com.hunterbuddy.behavior.farmer.knowledge.ChunkObservation;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.profile.FarmerCatalog;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.behavior.farmer.profile.FarmerStepConfig;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneLookup;
import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import com.hunterbuddy.behavior.farmer.knowledge.WorldKnowledge;
import com.hunterbuddy.behavior.farmer.knowledge.ZoneKnowledge;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.math.BlockPos;

import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class SurveyContext {
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final FarmerCatalog catalog;
    private final FarmerZoneLookup lookup;
    private final List<FarmerStepConfig> steps;
    private final CompletableFuture<Map<Key<?>, Object>> mission;
    private final BlockPos home;
    private final String worldKey;
    private final Key<BlockPos> verifiedSite = new Key<>("survey-verified-site", BlockPos.class, Scope.OWNER, false);
    private FarmerStepConfig step;
    private FarmerProfile profile;
    private FarmerZone zone;
    private BlockPos siteHint;
    private WorldKnowledge knowledge;
    private ZoneKnowledge memory;
    private ZoneCoverage coverage;
    private SurveyScanner scanner;
    private SurveyRoute route;

    private final SurveyOutcome outcome = new SurveyOutcome();
    private final SurveyMissionPolicy policy = new SurveyMissionPolicy();

    public SurveyContext(WorldReader world, BaritoneBridge baritone, Outputs outputs, FarmerCatalog catalog,
                         FarmerZoneLookup lookup, List<FarmerStepConfig> steps,
                         CompletableFuture<Map<Key<?>, Object>> mission, BlockPos home, String worldKey) {
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.catalog = catalog;
        this.lookup = lookup;
        this.steps = List.copyOf(steps);
        this.mission = mission;
        this.home = home;
        this.worldKey = worldKey;
    }

    public WorldReader world() { return world; }
    public BaritoneBridge baritone() { return baritone; }
    public Outputs outputs() { return outputs; }
    public FarmerZoneLookup lookup() { return lookup; }
    public CompletableFuture<Map<Key<?>, Object>> mission() { return mission; }
    public BlockPos home() { return home; }
    public String worldKey() { return worldKey; }
    public Key<BlockPos> verifiedSite() { return verifiedSite; }
    public FarmerStepConfig step() { return step; }
    public FarmerProfile profile() { return profile; }
    public FarmerZone zone() { return zone; }
    public BlockPos siteHint() { return siteHint; }
    public WorldKnowledge knowledge() { return knowledge; }
    public ZoneKnowledge memory() { return memory; }
    public ZoneCoverage coverage() { return coverage; }
    public SurveyScanner scanner() { return scanner; }
    public SurveyRoute route() { return route; }

    public SurveyOutcome outcome() { return outcome; }
    public SurveyMissionPolicy policy() { return policy; }

    public void beginScope() {
        zone = null;
        step = null;
        outcome.clearBudgetRefusal();
    }

    public void beginInitialization() {
        outcome.chooseSite(null);
        siteHint = null;
        coverage = null;
        outcome.resume();
    }

    public void startScanning() {
        scanner = new SurveyScanner(world, zone, profile, coverage, knowledge, memory);
        route = new SurveyRoute(this);
    }

    public void followMovedZone(FarmerZone current) { zone = current; }

    public void resolve(TickContext ctx) {
        if (!policy.missionMode()) ctx.bb().loadDurable("bot:farmerbuddy", mission.join());
        int current = new MissionJournal(FarmerSettings.MAX_STEPS).currentStep(ctx, "bot:farmerbuddy");
        step = steps.stream().filter(FarmerStepConfig::enabled)
            .filter(step -> step.index() >= current).findFirst()
            .orElseThrow(() -> new IllegalStateException("no enabled current FarmerBuddy step"));
        profile = catalog.profile(step.profile())
            .orElseThrow(() -> new IllegalStateException("unknown catalog profile: " + step.profile()));
        FarmerZoneLookup.Resolved resolved = lookup.resolve(step.hint());
        if (!resolved.ok()) throw new IllegalStateException(resolved.refusal());
        zone = resolved.zone();
        siteHint = resolved.siteHint();
        knowledge = WorldKnowledge.load(ctx);
        memory = knowledge.zone(zone, profile);
        long cutoff = System.currentTimeMillis() - 86_400_000L;
        memory.coverage.replaceAll((key, observation) -> observation.observedAt() < cutoff
            ? new ChunkObservation(CoverageState.OBSERVED, observation.observedAt()) : observation);
        coverage = new ZoneCoverage(zone, memory);
    }

    public MaterialSite best() {
        return SiteSelection.best(memory, zone, world.feet(), System.currentTimeMillis(), policy.eligible());
    }

    public boolean temporarilyUnavailable() {
        return memory != null && memory.sites.values().stream().anyMatch(site -> site.usable()
            && zone.containsWithMargin(site.x + 0.5, site.z + 0.5, FarmerZoneLookup.TARGET_MARGIN)
            && (site.flightAvoided() || !policy.eligible().test(site)));
    }

    public String coverageReport() {
        return coverage.verified() + "/" + coverage.chunks().size() + " chunks verified";
    }
}
