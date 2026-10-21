package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Scope;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckContext {
    public static final Key<String> CHECK_FAILURE = new Key<>("hunter-check-failure", String.class, Scope.OWNER, false);
    final HunterRoute route;
    final String node;
    final HunterDimension originDimension;
    final HunterDimension targetDimension;
    final HunterNode skipNode;
    final HunterCrossing returnCrossing;
    final String id = UUID.randomUUID().toString();
    final long startedAt = System.currentTimeMillis();
    final Map<String, Long> stages = new HashMap<>();
    final Set<String> flags = new HashSet<>();
    final List<BlockPos> placed = new ArrayList<>();
    final Map<Long, ChunkEra> eras = new HashMap<>();
    final Map<HunterSignal.Kind, Long> signals = new EnumMap<>(HunterSignal.Kind.class);
    HunterCheckPoint nether;
    HunterCheckPoint source;
    HunterCheckPoint expected;
    HunterCheckPoint destination;
    HunterPortalSite site;
    HunterPortalShape sourcePortal;
    HunterPortalShape destinationPortal;
    HunterCheckRecord.Result result = HunterCheckRecord.Result.ABORTED;
    String detail = "check started";
    String stage = "Candidate";
    long stageAt = startedAt;
    long arrivedAt;
    long departedAt;
    boolean fatal;
    boolean persisted;
    boolean committed;
    boolean toolHeld;
    int obsidianBeforeBuild;
    String failedStage;
    boolean atArea;
    boolean portalsScanned;
    boolean siteReached;
    boolean returned;
    BlockPos exit;
    BlockPos dropTarget;
    boolean persistFailed;
    boolean obsidianCounted;
    boolean returnPortalSearched;
    private boolean interruptedSaved;

    HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point) {
        this(route, node, point, null);
    }

    HunterCheckContext(HunterRoute route, HunterCrossing crossing) {
        this(route, route.skips.stream().filter(node -> node.dimension == crossing.from() && node.id.equals(crossing.candidate()))
            .findFirst().orElse(null), crossing.destination(), crossing);
    }

    private HunterCheckContext(HunterRoute route, HunterNode node, HunterCheckPoint point, HunterCrossing returnCrossing) {
        this.route = route;
        this.node = route.dimension() + ":" + (node == null ? "return:" + returnCrossing.id() : node.id);
        this.returnCrossing = returnCrossing;
        originDimension = route.dimension();
        targetDimension = returnCrossing == null ? originDimension.opposite() : returnCrossing.from();
        skipNode = node;
        source = point;
        nether = originDimension == HunterDimension.NETHER ? point : projected(point);
        expected = projected(point);
        flags.add("SKIP_CROSSING");
        if (returnCrossing != null) flags.add("RETURN_CROSSING");
    }

    HunterCheckPoint projected(HunterCheckPoint point) {
        return originDimension == HunterDimension.NETHER ? point.overworld() : new HunterCheckPoint(point.x() / 8, point.y(), point.z() / 8);
    }

    void begin(String next) {
        finishStage(); stage = next; stageAt = System.currentTimeMillis();
        route.runtime.log("PORTAL_STAGE check=" + id + " stage=" + stage);
        route.runtime.display().checkLines(List.of("Portal check=" + stage + " target=" + expected.x() + "," + expected.z()));
    }

    void finishStage() { stages.merge(stage, Math.max(0, System.currentTimeMillis() - stageAt), Long::sum); stageAt = System.currentTimeMillis(); }

    void releaseTool() {
        if (toolHeld) {
            route.outputs.mining().releaseTool();
            toolHeld = false;
        }
    }

    void saveInterrupted(ExitReason reason) {
        if (persisted || interruptedSaved) return;
        if (started()) {
            if (!placed.isEmpty() && !flags.contains("FRAME_RECOVERED")) flags.add("SOURCE_FRAME_REMAINS");
            if (!flags.contains("PERSIST_FAILED")) abort("check interrupted: " + reason,
                returning() && !returned
                    ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            finishStage();
            route.runtime.checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_INTERRUPTED_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            interruptedSaved = true;
        } else if (!committed) {
            abort("candidate interrupted: " + reason, HunterCheckRecord.Result.ABORTED);
            route.runtime.checks().persistCheck(this, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_CANDIDATE_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
            interruptedSaved = true;
        }
    }

    void abort(String reason, HunterCheckRecord.Result failure) {
        failedStage = stage;
        if (result == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL || result == HunterCheckRecord.Result.CREATED_NEW_PORTAL) flags.add("OBSERVED_" + result);
        result = failure; detail = reason;
        fatal |= route.runtime.world().dimension() != originDimension || failure == HunterCheckRecord.Result.FAILED_RETURN;
        route.runtime.log("PORTAL_ABORT check=" + id + " result=" + result + " reason=" + reason);
    }

    public boolean started() { return !stage.equals("Candidate"); }
    public boolean finished() { return persisted || persistFailed; }
    public boolean failed() { return failedStage != null; }
    public boolean readyToPersist() { return returned && !ownFrameToRecover(); }
    public boolean ownFrameToRecover() {
        return returned && !flags.contains("FRAME_RECOVERED") && (returnCrossing == null ? !placed.isEmpty() : !returnCrossing.placed().isEmpty());
    }
    public boolean returning() { return returnCrossing != null; }
    public boolean inDestination() { return arrivedAt > 0; }
    public boolean sourcePortalLit() { return sourcePortal != null; }
    public boolean frameComplete() { return site != null && placed.containsAll(site.frame()); }
    public boolean frameSiteReached() { return siteReached; }
    public boolean atCheckArea() { return atArea; }
    public boolean siteReady() { return sourcePortal != null || siteReached; }
    public boolean frameSiteChosen() { return site != null; }
    public boolean portalsScanned() { return portalsScanned; }
    public boolean ownFrameBlockUnchanged(BlockPos pos) { return route.world.loaded(pos) && (route.world.state(pos).isAir() || route.world.state(pos).isOf(Blocks.OBSIDIAN)); }
    public boolean obsidianRestored() {
        return route.world.count(Items.OBSIDIAN) >= obsidianBeforeBuild
            && route.outputs.inventory().confirmedCount(stack -> stack.isOf(Items.OBSIDIAN)) >= obsidianBeforeBuild;
    }
    public HunterPortalShape portal(HunterDimension target) { return target == targetDimension ? sourcePortal : destinationPortal; }
    public boolean passageConfirmed(HunterDimension target) { return target == targetDimension ? arrivedAt > 0 : returned; }
    public boolean passageArrived() { return route.passage.arrived(); }
    public boolean passageExpired() { return route.passage.expired(); }
    public boolean cooldownOutsidePortal(HunterDimension target) {
        return cooldownInsidePortal() && !insidePortal(target);
    }
    public boolean insidePortal(HunterDimension target) { return portal(target).contains(route.world.feet()) && HunterPortalShape.portal(route.world, route.world.feet()); }
    public boolean cooldownInsidePortal() { return !route.passage.armed() && route.world.client().player.hasPortalCooldown(); }
    public boolean portalCooldownOver() { return !route.world.client().player.hasPortalCooldown(); }

    HunterCheckRecord record() {
        Map<String,Long> durations = new HashMap<>(stages);
        durations.merge(stage, Math.max(0, System.currentTimeMillis() - stageAt), Long::sum);
        return new HunterCheckRecord(id, node, nether, expected, destination, startedAt, System.currentTimeMillis() - startedAt,
            durations, result, flags, HunterCheckRecord.Coverage.around(nether), eras, signals, detail, List.of());
    }
}
