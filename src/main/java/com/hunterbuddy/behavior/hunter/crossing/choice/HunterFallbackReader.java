package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterFrameShape;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNodeWaypoints;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterFallbackReader {
    private final HunterRegionMemory regions;
    private final BiConsumer<HunterDimension, HunterPortal> rememberPortal;
    private final Consumer<HunterNodeWaypoints.Pin> pin;
    private final Consumer<String> log;
    private final HunterSettings settings;
    private final WorldReader world;
    private final HunterFallbackSignature signature = new HunterFallbackSignature();
    private final HunterFallbackTarget targets = new HunterFallbackTarget();
    private final Map<String, Request> pending = new LinkedHashMap<>();
    private final Set<String> reported = new HashSet<>();

    public HunterFallbackReader(HunterRegionMemory regions, BiConsumer<HunterDimension, HunterPortal> rememberPortal,
                                Consumer<HunterNodeWaypoints.Pin> pin, Consumer<String> log, HunterSettings settings, WorldReader world) {
        this.regions = regions;
        this.rememberPortal = rememberPortal;
        this.pin = pin;
        this.log = log;
        this.settings = settings;
        this.world = world;
    }

    public void request(HunterDimension dimension, int session, String id, BlockPos at, boolean lit) {
        if (pending.containsKey(id) || pending.size() >= settings.integer("fallback-pending")) return;
        pending.put(id, new Request(dimension, session, id, at.toImmutable(), lit,
            System.currentTimeMillis() + settings.integer("fallback-retry-seconds") * 1000L));
    }

    public void tick(HunterDimension dimension, int session) {
        if (pending.isEmpty() || !world.available()) return;
        int budget = settings.integer("fallback-reads");
        long now = System.currentTimeMillis();
        for (Iterator<Request> iterator = pending.values().iterator(); iterator.hasNext() && budget > 0; ) {
            Request request = iterator.next();
            if (request.session() != session || request.dimension() != dimension || now > request.deadline()) {
                iterator.remove();
                continue;
            }
            boolean finished;
            try { finished = read(request); }
            catch (RuntimeException ex) {
                log.accept("FALLBACK_READ_DROPPED id=" + request.id() + " reason=" + ex.getMessage());
                finished = true;
            }
            if (!finished) continue;
            iterator.remove();
            budget--;
        }
    }

    private boolean read(Request request) {
        BlockPos at = request.at();
        if (!regions.regionReady(request.dimension(), at.getX(), at.getZ()) || !neighborsLoaded(at)) return false;
        Shape shape = shape(request);
        if (shape == null) return !request.lit() || verdict(request, HunterPortal.Marker.PLAIN, null);
        if (shape.corners() < 4) return verdict(request, shape.hunter() ? HunterPortal.Marker.FLOATING : HunterPortal.Marker.PLAIN, null);
        BlockPos base = shape.base();
        HunterCell cell = regions.regionReady(request.dimension(), base.getX(), base.getZ())
            ? regions.grid(request.dimension()).cell(base.getX() >> 4, base.getZ() >> 4) : null;
        if (cell == null || cell.era() == ChunkEra.UNSEEN || !signature.complete(world, base)) return false;
        boolean old = cell.era() == ChunkEra.OLD_112 && shape.along() == Direction.SOUTH;
        if (!fallback(request.dimension(), shape, old)) return verdict(request, HunterPortal.Marker.CORNERED, null);
        HunterFallbackTarget.Result result = targets.resolve(request.dimension(), base, shape.along(), old);
        announce(request, base, result);
        return verdict(request, HunterPortal.Marker.FALLBACK, result.origin());
    }

    private boolean fallback(HunterDimension dimension, Shape shape, boolean old) {
        int top = dimension == HunterDimension.NETHER ? 118 : old ? 246 : 310;
        int y = shape.base().getY();
        return shape.width() == 2 && shape.height() == 3 && y >= 70 && y <= top
            && signature.matches(world, shape.base(), shape.along());
    }

    private boolean verdict(Request request, HunterPortal.Marker marker, HunterWindow origin) {
        HunterDimension dimension = request.dimension();
        HunterPortal known = regions.grid(dimension).portals().get(request.id());
        if (known != null && (known.treatedAsOwn() || known.marker() == HunterPortal.Marker.FLOATING)) return true;
        if (known == null && marker != HunterPortal.Marker.FALLBACK) return true;
        BlockPos at = request.at();
        HunterPortal portal = known == null
            ? new HunterPortal(request.id(), at.getX(), at.getY(), at.getZ(), HunterPortal.Source.OBSERVED,
                System.currentTimeMillis(), marker, origin)
            : known.withVerdict(marker, origin);
        if (!regions.regionReady(dimension, portal.x(), portal.z())) return false;
        rememberPortal.accept(dimension, portal);
        return true;
    }

    private void announce(Request request, BlockPos base, HunterFallbackTarget.Result result) {
        if (!reported.add(request.dimension() + ":" + base.asLong())) return;
        log.accept("FALLBACK_PORTAL pos=" + base.getX() + "," + base.getY() + "," + base.getZ()
            + " target=" + result.describeTargets() + " source=" + result.origin().describe()
            + " dim=" + request.dimension() + " epoch=" + (result.old() ? "V112" : "MODERN"));
        pin.accept(new HunterNodeWaypoints.Pin(request.dimension().opposite(), "FALLBACK_SOURCE " + request.id(),
            result.origin().centerX(), result.origin().centerZ(), "FS"));
    }

    private boolean neighborsLoaded(BlockPos at) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (!world.client().world.getChunkManager().isChunkLoaded((at.getX() >> 4) + x, (at.getZ() >> 4) + z)) return false;
        }
        return true;
    }

    private Shape shape(Request request) {
        if (request.lit()) {
            HunterPortalShape portal = HunterPortalShape.read(world, request.at());
            return portal == null ? null : new Shape(portal.base(), portal.along(), portal.width(), portal.height(), portal.corners(), portal.hunterFrame());
        }
        Shape found = null;
        for (Direction along : new Direction[] {Direction.EAST, Direction.SOUTH}) {
            HunterFrameShape frame = HunterFrameShape.read(world, request.at(), along);
            if (frame == null) continue;
            Shape shape = new Shape(frame.base(), frame.along(), frame.width(), frame.height(), frame.corners(), false);
            if (shape.width() == 2 && shape.height() == 3) return shape;
            if (found == null) found = shape;
        }
        return found;
    }

    private record Request(HunterDimension dimension, int session, String id, BlockPos at, boolean lit, long deadline) {
    }

    private record Shape(BlockPos base, Direction along, int width, int height, int corners, boolean hunter) {
    }
}
