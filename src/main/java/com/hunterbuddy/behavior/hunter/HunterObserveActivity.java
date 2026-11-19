package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.item.Items;

final class HunterObserveActivity extends Action {
    private static final long MILLIS_PER_TICK = 50;
    private final HunterRoute route;

    HunterObserveActivity(HunterRoute route) {
        super("observe-hunter-activity");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.world.available() || route.dimension() != route.runtime.world().dimension()) {
                HunterJournal.get().activity(HunterActivity.WAITING);
            } else {
                publish(ctx);
            }
        } catch (RuntimeException ignored) { HunterJournal.get().activity(HunterActivity.WAITING); }
        return new Running("publishing Hunter activity");
    }

    private void publish(TickContext ctx) {
        boolean regear = route.regear.started && !route.regear.done;
        boolean crossing = !regear && route.skip != null;
        boolean searching = !regear && !crossing && route.search.active();
        String action = "unknown", reason = "unknown";
        HunterActivity.Target goal = null;
        HunterActivity.Target next = null;
        if (regear) {
            String step = route.regear.step();
            action = "Regearing: " + stepName(step);
            reason = route.regearRequested ? "Supplies required for the next trip" : "Supplies need refilling";
            goal = HunterActivity.Target.block(route.regear.box.center, "supplies");
            if (step.contains("PLATFORM")) goal = HunterActivity.Target.block(route.regear.airTarget, "landing point");
        } else if (crossing) {
            action = "Crossing: " + stageName(route.skip.stages.current());
            reason = route.skip.inPlace() ? "Building a portal here to return to the Nether" : route.skip.skipNode == null ? "Returning through a known portal"
                : route.skip.skipNode.square == HunterNode.Square.SEEN_PORTAL ? "Reusing a seen portal" : "Crossing approved from trail evidence";
            goal = new HunterActivity.Target(route.skip.source.x() / 16, route.skip.source.z() / 16, "portal");
            if (route.skip.originDimension != route.dimension()) goal = route.skip.destination == null ? null
                : new HunterActivity.Target(route.skip.destination.x() / 16, route.skip.destination.z() / 16, "portal");
            else if (route.skip.reused.stand() != null) goal = HunterActivity.Target.block(route.skip.reused.stand(), "portal");
            else if (route.skip.aim.chosen()) goal = HunterActivity.Target.block(route.skip.aim.target(), "portal");
        } else if (searching) {
            action = "Searching for a trail";
            reason = route.search.request.get() == null ? "Search active" : switch (route.search.request.get().reason()) {
                case EXHAUSTED -> "The known trail is finished";
                case NO_TRAIL_AT_START -> "No trail at the starting point";
                case DATA_UNAVAILABLE -> "Trail data is unavailable";
                case USER_LINE -> "Flying the crossing line";
            };
            HunterSearchTarget target = route.search.target.get();
            if (target != null) goal = HunterActivity.Target.cell(HunterCell.key(target.chunkX(), target.chunkZ()), "trail");
        } else if (route.anchorReturn != null || route.returnToTrail() != null) {
            action = "Returning to the trail";
            reason = "Resuming from a known trail point";
            goal = route.anchorReturn != null ? HunterActivity.Target.cell(route.anchorReturn, "trail")
                : HunterActivity.Target.block(route.returnToTrail(), "trail");
        } else if (route.frontier != null) {
            action = "Flying to the next trail";
            reason = "An existing frontier was selected";
            goal = HunterActivity.Target.cell(route.frontier.target(), "trail");
        } else if (route.lastKnown != null) {
            goal = route.pilot.activityTarget();
            action = goal == null ? "Waiting for the trail" : route.pilot.activityReturning() ? "Returning to an exit" : "Following the trail";
            reason = route.pilot.activityReason();
            HunterNode candidate = route.skipMemory.activityNext();
            if (candidate != null) next = HunterActivity.Target.cell(HunterCell.key(candidate.chunkX, candidate.chunkZ),
                candidate.side > 0 ? "portal at a " + candidate.side + "x" + candidate.side + " square" : "portal");
        }
        List<String> lines = new ArrayList<>();
        lines.add(action);
        lines.add("Goal: " + relative(goal, ctx));
        lines.add(next == null ? "Next: unknown" : "Next: " + next.label() + ", " + relative(next, ctx));
        String order = HunterMapOrders.describe(route.runtime.world().server(), route.settings.integer("branch-request-ticks") * MILLIS_PER_TICK);
        if (order != null) lines.add("Order: " + order);
        String stack = route.crossings.stream().map(pending -> label(pending.from()) + " \u2192 " + label(pending.to())).collect(java.util.stream.Collectors.joining(", "));
        if (!stack.isEmpty()) lines.add("Stack: " + stack + " (return by arrival portal)");
        if (regear) lines.add("Regear: obsidian " + route.world.count(Items.OBSIDIAN) + "/" + route.regear.needs.obsidianTarget());
        String crossingWait = route.skipMemory.activityWait();
        lines.add("Why: " + reason);
        if (action.equals("Following the trail") && crossingWait != null) lines.add("Crossing waits: " + crossingWait);
        String id = Integer.toHexString(System.identityHashCode(route)) + ":" + action;
        HunterJournal.get().activity(new HunterActivity(route.runtime.world().server(), route.dimension(),
            System.identityHashCode(route.world.client().world), ctx.tick(), id, action, reason, goal, next, lines));
    }

    private static String label(HunterDimension dimension) { return dimension.name().charAt(0) + dimension.name().substring(1).toLowerCase(Locale.ROOT); }

    private static String relative(HunterActivity.Target target, TickContext ctx) {
        if (target == null) return "unknown";
        double dx = target.x() - ctx.sensors().x() / 16, dz = target.z() - ctx.sensors().z() / 16;
        double angle = Math.atan2(dz, dx) - Math.toRadians(ctx.sensors().yaw() + 90);
        int sector = Math.floorMod((int) Math.round(angle / (Math.PI / 4)), 8);
        String direction = switch (sector) {
            case 0 -> "ahead";
            case 1 -> "ahead-right";
            case 2 -> "right";
            case 3 -> "behind-right";
            case 4 -> "behind";
            case 5 -> "behind-left";
            case 6 -> "left";
            default -> "ahead-left";
        };
        return String.format(Locale.ROOT, "%.1f chunks %s", Math.hypot(dx, dz), direction);
    }

    private static String stepName(String step) {
        if (step.startsWith("failed ")) return "unknown";
        if (step.contains("TAKEOFF")) return "taking off";
        if (step.contains("EXHAUSTED")) return "supplies unavailable";
        if (step.contains("CENTER_BOX")) return "moving into shelter";
        if (step.contains("SPARE")) return "making obsidian";
        if (step.contains("OPEN")) return "opening supplies";
        if (step.contains("TAKE")) return "taking supplies";
        if (step.contains("STORE")) return "storing supplies";
        if (step.contains("RETURN")) return "returning to supplies";
        if (step.contains("PLACE")) return "placing a container";
        if (step.contains("BUILD") || step.contains("BOX")) return "preparing shelter";
        if (step.contains("PLATFORM")) return "preparing to land";
        if (step.contains("EXIT")) return "leaving shelter";
        if (step.contains("BREAK") || step.contains("RECOVER") || step.contains("COLLECT")) return "collecting items";
        return "unknown";
    }

    private static String stageName(String stage) {
        return switch (stage) {
            case "CHOOSE" -> "choosing a landing point";
            case "READ" -> "reading the portal frame";
            case "CROSSED" -> "checking the arrival";
            case "PERSIST" -> "saving the crossing";
            case "NAVIGATE", "STAND", "PLATFORM", "ARRIVAL" -> "approaching the portal";
            case "BUILD", "SITE_CHECK" -> "preparing the frame";
            case "IGNITE" -> "lighting the portal";
            case "ENTER" -> "entering the portal";
            case "RETURN" -> "returning through the portal";
            case "ABORT" -> "ending the crossing";
            default -> "unknown";
        };
    }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { HunterJournal.get().activity(HunterActivity.WAITING); }

    @Override
    protected void onSuspend(TickContext ctx) { HunterJournal.get().activity(HunterActivity.WAITING); }
}
