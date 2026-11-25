package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.item.Items;

public final class HunterObserveActivity extends Action {
    private static final long MILLIS_PER_TICK = 50;
    private final HunterRoute route;

    public HunterObserveActivity(HunterRoute route) {
        super("observe-hunter-activity");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!route.world().available() || route.session().dimension() != route.runtime().world().dimension()) {
                HunterJournal.get().activity(HunterActivity.WAITING);
            } else {
                publish(ctx);
            }
        } catch (RuntimeException ignored) { HunterJournal.get().activity(HunterActivity.WAITING); }
        return new Running("publishing Hunter activity");
    }

    private void publish(TickContext ctx) {
        boolean regear = route.regear().started() && !route.regear().done();
        boolean crossing = !regear && route.crossingRun().skip() != null;
        boolean searching = !regear && !crossing && route.search().active();
        ActivityIntent intent = describeActivity(regear, crossing, searching);
        List<String> lines = activityLines(ctx, intent, regear);
        String id = Integer.toHexString(System.identityHashCode(route)) + ":" + intent.action();
        HunterJournal.get().activity(new HunterActivity(route.runtime().world().server(), route.session().dimension(),
            System.identityHashCode(route.world().client().world), ctx.tick(), id, intent.action(), intent.reason(), intent.goal(), intent.next(), lines));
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

    private record ActivityIntent(String action, String reason, HunterActivity.Target goal, HunterActivity.Target next) {}

    private ActivityIntent describeActivity(boolean regear, boolean crossing, boolean searching) {
        String action = "unknown", reason = "unknown";
        HunterActivity.Target goal = null;
        HunterActivity.Target next = null;
        if (regear) {
            String step = route.regear().step();
            action = "Regearing: " + stepName(step);
            reason = route.regear().regearRequested() ? "Supplies required for the next trip" : "Supplies need refilling";
            goal = HunterActivity.Target.block(route.regear().box().center(), "supplies");
            if (step.contains("PLATFORM")) goal = HunterActivity.Target.block(route.regear().airTarget(), "landing point");
        } else if (crossing) {
            HunterCheckContext check = route.crossingRun().skip();
            action = "Crossing: " + stageName(check.stages().current());
            reason = crossingReason(check);
            goal = new HunterActivity.Target(check.journey().source().x() / 16, check.journey().source().z() / 16, "portal");
            if (check.originDimension() != route.session().dimension()) goal = check.journey().destination() == null ? null
                : new HunterActivity.Target(check.journey().destination().x() / 16, check.journey().destination().z() / 16, "portal");
            else if (check.reused().stand() != null) goal = HunterActivity.Target.block(check.reused().stand(), "portal");
            else if (check.aim().chosen()) goal = HunterActivity.Target.block(check.aim().target(), "portal");
        } else if (route.pilot().directOrderActive()) {
            action = "Flying to the ordered point";
            reason = "Direct flight to the clicked point";
            goal = HunterActivity.Target.cell(route.pilot().directOrderCell(), "ordered point");
        } else if (searching) {
            action = "Searching for a trail";
            reason = route.search().request() == null ? "Search active" : switch (route.search().request().reason()) {
                case EXHAUSTED -> "The known trail is finished";
                case NO_TRAIL_AT_START -> "No trail at the starting point";
                case DATA_UNAVAILABLE -> "Trail data is unavailable";
                case USER_LINE -> "Flying the crossing line";
            };
            HunterSearchTarget target = route.search().target();
            if (target != null) goal = HunterActivity.Target.cell(HunterCell.key(target.chunkX(), target.chunkZ()), "trail");
        } else if (route.acquisition().anchorReturn() != null || route.branch().returnToTrail() != null) {
            action = "Returning to the trail";
            reason = "Resuming from a known trail point";
            goal = route.acquisition().anchorReturn() != null ? HunterActivity.Target.cell(route.acquisition().anchorReturn(), "trail")
                : HunterActivity.Target.block(route.branch().returnToTrail(), "trail");
        } else if (route.branch().frontier() != null) {
            action = "Flying to the next trail";
            reason = "An existing frontier was selected";
            goal = HunterActivity.Target.cell(route.branch().frontier().target(), "trail");
        } else if (route.branch().lastKnown() != null) {
            goal = route.pilot().activityTarget();
            action = followingAction(goal);
            reason = route.pilot().activityReason();
            HunterNode candidate = route.skipMemory().activityNext();
            if (candidate != null) next = HunterActivity.Target.cell(HunterCell.key(candidate.chunkX(), candidate.chunkZ()),
                candidate.side() > 0 ? "portal at a " + candidate.side() + "x" + candidate.side() + " square" : "portal");
        }
        return new ActivityIntent(action, reason, goal, next);
    }

    private List<String> activityLines(TickContext ctx, ActivityIntent intent, boolean regear) {
        List<String> lines = new ArrayList<>();
        lines.add(intent.action());
        lines.add("Goal: " + relative(intent.goal(), ctx));
        lines.add(intent.next() == null ? "Next: unknown" : "Next: " + intent.next().label() + ", " + relative(intent.next(), ctx));
        String order = HunterMapOrders.describe(route.runtime().world().server(), route.settings().integer("branch-request-ticks") * MILLIS_PER_TICK);
        if (order != null) lines.add("Order: " + order);
        String stack = route.passageZones().crossingsStream().map(pending -> label(pending.from()) + " \u2192 "
            + label(pending.to())).collect(java.util.stream.Collectors.joining(", "));
        if (!stack.isEmpty()) lines.add("Stack: " + stack + " (return by arrival portal)");
        if (regear) lines.add("Regear: obsidian " + route.world().count(Items.OBSIDIAN) + "/" + route.regear().needs().obsidianTarget());
        String crossingWait = route.skipMemory().activityWait();
        lines.add("Why: " + intent.reason());
        if (intent.action().equals("Following the trail") && crossingWait != null) lines.add("Crossing waits: " + crossingWait);
        lines.add(HunterJournal.get().tally().line());
        return lines;
    }


    private String crossingReason(HunterCheckContext check) {
        if (check.inPlace()) return "Building a portal here to return to the Nether";
        if (check.skipNode() == null) return "Returning through a known portal";
        if (check.skipNode().square() == HunterNode.Square.SEEN_PORTAL) return "Reusing a seen portal";
        return "Crossing approved from trail evidence";
    }

    private String followingAction(HunterActivity.Target goal) {
        if (goal == null) return "Waiting for the trail";
        if (route.pilot().activityReturning()) return "Returning to an exit";
        return "Following the trail";
    }

}
