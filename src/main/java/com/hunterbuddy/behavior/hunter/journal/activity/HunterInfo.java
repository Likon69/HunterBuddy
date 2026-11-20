package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterEvaluation;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterInfoRow.Level;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegionMemory;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyNeed;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.math.BlockPos;

public final class HunterInfo {
    private static final HunterSupplyKind[] SHOWN = {HunterSupplyKind.ROCKETS, HunterSupplyKind.ELYTRAS, HunterSupplyKind.FOOD, HunterSupplyKind.TOTEMS,
        HunterSupplyKind.ENDER_CHESTS, HunterSupplyKind.OBSIDIAN};

    private final HunterSettings settings;
    private final HunterWorldSession world;
    private final HunterRegionMemory regions;
    private final HunterEvaluation evaluation;

    public HunterInfo(HunterSettings settings, HunterWorldSession world, HunterRegionMemory regions, HunterEvaluation evaluation) {
        this.settings = settings;
        this.world = world;
        this.regions = regions;
        this.evaluation = evaluation;
    }

    public List<HunterInfoRow> build(HunterRoute route, List<String> checkLines, long tick) {
        List<HunterInfoRow> rows = new ArrayList<>();
        status(rows, route, checkLines, tick);
        perception(rows, regions.grid());
        if (route != null) {
            rows.add(HunterInfoRow.heading("Route"));
            rows.add(target(route));
            supplies(rows, route);
        }
        return rows;
    }

    private void status(List<HunterInfoRow> rows, HunterRoute route, List<String> checkLines, long tick) {
        rows.add(HunterInfoRow.heading("Status"));
        rows.add(new HunterInfoRow("Mode", settings.autopilot() ? "PILOT" : "SHADOW", Level.GOOD));
        rows.add(HunterInfoRow.plain("Dimension", world.dimension() == null ? "waiting" : world.dimension().name()));
        rows.add(HunterInfoRow.plain("Stage", route == null ? "OBSERVE" : route.runState().stage()));
        rows.add(HunterInfoRow.plain("Doing", route == null ? "observing trails and explaining decisions" : doing(route, checkLines)));
        String waiting = route == null ? null : route.runState().waiting(tick);
        rows.add(new HunterInfoRow("Waiting", waiting == null ? "none" : waiting, waiting == null ? Level.PLAIN : Level.WARN));
        if (route != null) rows.add(end(route));
    }

    private String doing(HunterRoute route, List<String> checkLines) {
        if (!route.session().stateRestored()) return "restoring the saved pilot state";
        if (route.runState().end() != null) return "ending: " + route.runState().end().kind();
        if (route.crossingRun().skipSelected()) return checkLines.isEmpty() ? "portal crossing" : checkLines.get(0);
        if (route.regear().regearRequested() || route.regear().started() && !route.regear().finished()) return "regear: " + route.regear().step();
        if (!route.acquisition().acquired()) return "acquiring a trail";
        return switch (route.runState().stage()) {
            case "RETURN" -> "returning to the last trail anchor";
            case "TRANSIT" -> "transit to the next frontier";
            case "FOLLOW" -> "following the trail";
            default -> "choosing the next branch";
        };
    }

    private HunterInfoRow end(HunterRoute route) {
        if (route.runState().end() == null) return HunterInfoRow.plain("End", "none");
        Level level = route.runState().end().kind() == HunterRouteEnd.Kind.FOUND ? Level.GOOD : Level.BAD;
        return new HunterInfoRow("End", route.runState().end().kind() + ": " + route.runState().end().reason(), level);
    }

    private void perception(List<HunterInfoRow> rows, HunterGrid grid) {
        rows.add(HunterInfoRow.heading("Perception"));
        if (grid == null) {
            rows.add(HunterInfoRow.plain("Memory", "not loaded"));
        } else {
            rows.add(HunterInfoRow.plain("Segments", String.valueOf(grid.segments().size())));
            rows.add(HunterInfoRow.plain("Frontiers", String.valueOf(grid.frontier().size())));
            rows.add(HunterInfoRow.plain("Regions", String.valueOf(grid.regions().size())));
            Map<ChunkEra, HunterMeasurements.Totals> eras = grid.measurements().snapshot();
            for (ChunkEra era : ChunkEra.values()) {
                if (era == ChunkEra.UNSEEN) continue;
                HunterMeasurements.Totals totals = eras.get(era);
                rows.add(HunterInfoRow.plain("Chunks " + eraLabel(era), String.valueOf(totals == null ? 0 : totals.chunks())));
            }
        }
        rows.add(HunterInfoRow.plain("Evaluation", evaluation.latest()));
    }

    private static String eraLabel(ChunkEra era) {
        return switch (era) {
            case OLD_112 -> "1.12";
            case MODERN_STORED -> "modern stored";
            case MODERN_FRESH_MINE -> "modern fresh (mine)";
            case MODERN_FRESH_OTHER -> "modern fresh (other)";
            case MODERN_UNCERTAIN -> "modern uncertain";
            case UNSEEN -> "unseen";
        };
    }

    private HunterInfoRow target(HunterRoute route) {
        BlockPos target = route.movement().target();
        if (target == null) return HunterInfoRow.plain("Target", "none");
        BlockPos feet = route.world().feet();
        long distance = Math.round(Math.hypot(target.getX() - feet.getX(), target.getZ() - feet.getZ()));
        return HunterInfoRow.plain("Target", target.getX() + ", " + target.getY() + ", " + target.getZ() + "  (" + distance + " blocks)");
    }

    private void supplies(List<HunterInfoRow> rows, HunterRoute route) {
        Map<HunterSupplyKind, HunterSupplyNeed> needs = new EnumMap<>(HunterSupplyKind.class);
        route.regear().needs().all(true).forEach(need -> needs.put(need.kind(), need));
        rows.add(HunterInfoRow.heading("Supplies"));
        for (HunterSupplyKind kind : SHOWN) rows.add(supply(route, kind, needs.get(kind)));
        rows.add(HunterInfoRow.plain("Free slots", String.valueOf(route.regear().needs().freeSlots())));
        rows.add(regear(route.regear()));
    }

    private HunterInfoRow supply(HunterRoute route, HunterSupplyKind kind, HunterSupplyNeed need) {
        String label = kind == HunterSupplyKind.ELYTRAS ? "Elytras (usable)" : capitalize(kind.label);
        if (need == null) return HunterInfoRow.plain(label, String.valueOf(route.world().countMatching(kind.filter)));
        Level level = need.have() == 0 ? Level.BAD : need.unmet() ? Level.WARN : Level.GOOD;
        return new HunterInfoRow(label, need.have() + "  (min " + need.minimum() + ")", level);
    }

    private HunterInfoRow regear(HunterRegear regear) {
        Level level = regear.failure() != null ? Level.BAD : regear.done() ? Level.GOOD : regear.started() ? Level.WARN : Level.PLAIN;
        return new HunterInfoRow("Regear", regear.step(), level);
    }

    private static String capitalize(String text) {
        return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }
}
