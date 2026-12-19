package com.hunterbuddy.modules.highwaynav.trip;

import com.hunterbuddy.modules.highwaynav.drive.HighwayNavigator;
import com.hunterbuddy.modules.highwaynav.drive.NavigatorState;
import com.hunterbuddy.modules.highwaynav.route.HighwayRouter;
import com.hunterbuddy.modules.highwaynav.route.Plan;
import com.hunterbuddy.modules.highwaynav.xaero.TempWaypoint;
import com.hunterbuddy.modules.highwaynav.xaero.XaeroWaypoints;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;

public final class HighwayTrip {
    private final Minecraft mc = Minecraft.getInstance();
    private final TripOptions options;
    private final Consumer<String> info;
    private final Consumer<String> error;
    private final XaeroWaypoints waypoints = new XaeroWaypoints();
    private final MapRoutePath path = new MapRoutePath();
    private final TripLabel label = new TripLabel();
    private final TripLog log = new TripLog();
    private HighwayNavigator navigator;
    private TempWaypoint current;
    private double goalOffset;

    public HighwayTrip(TripOptions options, Consumer<String> info, Consumer<String> error) {
        this.options = options;
        this.info = info;
        this.error = error;
    }

    public boolean begin() {
        log.begin(mc.player.getX(), mc.player.getZ());
        TempWaypoint first = waypoints.oldest();
        if (first == null) {
            error.accept("No temporary waypoint found. Place a temporary waypoint on the Xaero map, then enable.");
            return false;
        }
        return startLeg(first);
    }

    public boolean tickAndContinue() {
        log.step(mc.player.getX(), mc.player.getZ());
        if (options.renderPath()) path.refresh(waypoints.temporary(), mc.player.getX(), mc.player.getZ());
        navigator.tick();
        if (options.showLabel()) label.update(navigator.remaining() + goalOffset, mc.level.getGameTime(), mc.player.getX(), mc.player.getZ());
        if (navigator.state() == NavigatorState.FAILED) {
            error.accept("Navigation failed: " + navigator.failure());
            return false;
        }
        return navigator.state() != NavigatorState.DONE || arrive();
    }

    public void renderLabel(Render2DEvent event) {
        if (options.showLabel() && current != null) label.render(event, current);
    }

    public void end() {
        if (navigator != null) navigator.cancel();
        navigator = null;
        current = null;
        label.clear();
        path.clear();
    }

    private boolean arrive() {
        double remaining = Math.hypot(current.x() - mc.player.getX(), current.z() - mc.player.getZ());
        info.accept(String.format("Highway end reached, %.0f blocks from the waypoint at %d, %d.", remaining, current.x(), current.z()));
        if (!waypoints.delete(current)) {
            error.accept(String.format("Could not remove the waypoint at %d, %d from Xaero.", current.x(), current.z()));
            return false;
        }
        current = null;
        label.clear();
        TempWaypoint next = waypoints.oldest();
        if (next == null) {
            info.accept("No waypoints found, assuming destination was reached!");
            if (options.onArrival() == ArrivalAction.DISCONNECT) disconnect();
            return false;
        }
        return startLeg(next);
    }

    private void disconnect() {
        String reason = "Highway taxi arrived: " + log.summary() + ".";
        info.accept(reason);
        mc.player.connection.handleDisconnect(new ClientboundDisconnectPacket(Component.literal(reason)));
    }

    private boolean startLeg(TempWaypoint waypoint) {
        Plan plan = HighwayRouter.compute(mc.player.getX(), mc.player.getZ(), waypoint.x(), waypoint.z());
        if (plan.route() == null) {
            error.accept(plan.refusal());
            return false;
        }
        current = waypoint;
        goalOffset = plan.goalOffset();
        label.clear();
        String offset = plan.goalOffset() > 0 ? String.format(", the waypoint is %.0f blocks off the highway", plan.goalOffset()) : "";
        info.accept("Navigating to " + waypoint.name() + ": " + plan.route().summary() + offset + ".");
        navigator = new HighwayNavigator(plan.route(), options.navigator(), info);
        return true;
    }
}
