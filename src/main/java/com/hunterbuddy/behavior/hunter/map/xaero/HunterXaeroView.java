package com.hunterbuddy.behavior.hunter.map.xaero;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterXaeroView {
    public record Result(boolean done, String reason) {
        static Result ok() { return new Result(true, "ok"); }

        static Result refused(String reason) { return new Result(false, reason); }
    }

    private static final HunterXaeroView INSTANCE = new HunterXaeroView(new HunterXaeroInstalled(), line -> HunterBuddyAddon.LOG.info("HunterBot " + line));

    private final HunterXaeroLink link;
    private final Consumer<String> log;
    private final Set<Object> chain = Collections.newSetFromMap(new IdentityHashMap<>());
    private Object origin;
    private Object xaero;
    private HunterXaeroLink.Saved saved;

    HunterXaeroView(HunterXaeroLink link, Consumer<String> log) { this.link = link; this.log = log; }

    public static HunterXaeroView instance() { return INSTANCE; }

    public Result open(Object screen, HunterDimension displayed, HunterDimension player, HunterGroundPoint center) {
        if (displayed == null || center == null) return Result.refused("no-view");
        String unavailable = link.unavailable();
        if (unavailable != null) return Result.refused(unavailable);
        if (saved == null) saved = link.saved();
        origin = screen;
        xaero = null;
        chain.clear();
        HunterXaeroTarget target = HunterXaeroTarget.of(center, displayed);
        try {
            xaero = link.show(screen, target, target.viewedKey(player));
            chain.clear();
            chain.add(xaero);
        } catch (RuntimeException | LinkageError ex) {
            restore("open-failed");
            return Result.refused("xaero-open-failed");
        }
        return Result.ok();
    }

    public Result close() {
        if (!active()) return Result.refused("not-open");
        link.leave(origin);
        return Result.ok();
    }

    public boolean active() { return origin != null && xaero != null && chain.contains(link.current()); }

    boolean pending() { return saved != null || origin != null; }

    public void returned() { restore("returned"); }

    public void screenOpening(Object screen) {
        if (!pending() || xaero == null) return;
        if (screen != null && (chain.contains(screen) || chain.stream().anyMatch(member -> link.childOf(screen, member)))) {
            chain.add(screen);
            return;
        }
        restore("screen-changed");
    }

    public void worldLeft() { restore("world-left"); }

    private void restore(String reason) {
        HunterXaeroLink.Saved state = saved;
        saved = null;
        origin = null;
        xaero = null;
        chain.clear();
        if (state == null) return;
        log.accept("XAERO_VIEW state=" + (link.restore(state) ? "restored" : "restore-failed") + " reason=" + reason);
    }
}
