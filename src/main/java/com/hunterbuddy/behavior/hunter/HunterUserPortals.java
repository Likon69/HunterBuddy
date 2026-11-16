package com.hunterbuddy.behavior.hunter;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

final class HunterUserPortals {
    static final String ARRIVAL = "ARRIVAL";
    static final String START_ZONE = "START_ZONE";
    private static final String SEPARATOR = "|";
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Supplier<HunterWorldSession.Landing> landing;
    private final Start start;
    private final Set<String> marked = new TreeSet<>();
    private boolean startLeft;
    private long markedEpoch;

    record State(long marked, boolean startLeft, HunterWorldSession.Landing landing, double arrivalRadius, int startRadius) {}

    record Start(HunterDimension dimension, double x, double z) {}

    HunterUserPortals(HunterSettings settings, Consumer<String> log, Supplier<HunterWorldSession.Landing> landing, Start start) {
        this.settings = settings;
        this.log = log;
        this.landing = landing;
        this.start = start;
    }

    boolean isUser(HunterDimension dimension, HunterPortal portal) {
        String key = dimension + SEPARATOR + portal.id();
        if (marked.contains(key)) return true;
        BlockPos point = HunterPortalGeometry.portalPoint(portal);
        if (marked.contains(legacyKey(dimension, point))) { marked.add(key); markedEpoch++; return true; }
        String reason = reasonOf(dimension, portal);
        if (reason == null) return false;
        marked.add(key);
        markedEpoch++;
        log.accept("PORTAL_USER id=" + portal.id() + " reason=" + reason);
        return true;
    }

    List<HunterPortal> crossable(HunterDimension dimension, Collection<HunterPortal> portals) {
        return portals.stream().filter(portal -> portal.source() == HunterPortal.Source.OBSERVED
            && portal.marker() != HunterPortal.Marker.FLOATING && !isUser(dimension, portal)).toList();
    }

    List<HunterPortal> returnable(HunterDimension dimension, Collection<HunterPortal> portals) {
        return portals.stream().filter(portal -> portal.source() == HunterPortal.Source.OWN && !isUser(dimension, portal)).toList();
    }


    void observe(HunterDimension dimension, double x, double z) {
        if (startLeft || start == null) return;
        startLeft = start.dimension() != dimension || Math.hypot(x - start.x(), z - start.z()) > settings.integer("user-portal-start-radius");
    }

    State state() { return new State(markedEpoch, startLeft, landing.get(), settings.decimal("user-portal-arrival-radius"), settings.integer("user-portal-start-radius")); }

    List<String> snapshot() { return List.copyOf(marked); }

    void restore(List<String> saved) {
        marked.clear();
        marked.addAll(saved);
        markedEpoch++;
    }

    void migrate(HunterDimension dimension, HunterPortalShape shape) {
        String key = dimension + SEPARATOR + HunterPortalGeometry.frameId(shape);
        if (marked.contains(key)) return;
        for (int column = -1; column <= shape.width(); column++) {
            if (marked.contains(legacyKey(dimension, shape.base().offset(shape.along(), column)))) {
                marked.add(key);
                markedEpoch++;
                log.accept("PORTAL_USER id=" + HunterPortalGeometry.frameId(shape) + " reason=LEGACY_MARK");
                return;
            }
        }
    }

    private static String legacyKey(HunterDimension dimension, BlockPos point) {
        return dimension + SEPARATOR + "seen:" + (point.getX() >> 4) + ":" + (point.getZ() >> 4);
    }

    private String reasonOf(HunterDimension dimension, HunterPortal portal) {
        if (portal.source() != HunterPortal.Source.OBSERVED) return null;
        if (nearArrival(dimension, portal)) return ARRIVAL;
        return nearStart(dimension, portal) ? START_ZONE : null;
    }

    private boolean nearArrival(HunterDimension dimension, HunterPortal portal) {
        HunterWorldSession.Landing arrival = landing.get();
        return arrival != null && arrival.dimension() == dimension
            && Math.hypot(portal.x() - arrival.x(), portal.z() - arrival.z()) <= settings.decimal("user-portal-arrival-radius");
    }

    private boolean nearStart(HunterDimension dimension, HunterPortal portal) {
        return start != null && !startLeft && start.dimension() == dimension
            && Math.hypot(portal.x() - start.x(), portal.z() - start.z()) <= settings.integer("user-portal-start-radius");
    }
}
