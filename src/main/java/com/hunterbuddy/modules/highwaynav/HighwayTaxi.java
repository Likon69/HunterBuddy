package com.hunterbuddy.modules.highwaynav;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.modules.highwaynav.drive.NavigatorConfig;
import com.hunterbuddy.modules.highwaynav.trip.ArrivalAction;
import com.hunterbuddy.modules.highwaynav.trip.HighwayTrip;
import com.hunterbuddy.modules.highwaynav.trip.TripOptions;
import com.hunterbuddy.modules.highwaynav.xaero.XaeroMods;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.Level;

public class HighwayTaxi extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Boolean> renderPathOnMap = sgGeneral.add(new BoolSetting.Builder()
        .name("render-path-on-map").description("Displays the navigation path on the Xaero minimap and world map (needs XaeroPlus).")
        .defaultValue(true).visible(XaeroMods::xaeroPlusLoaded).build());
    private final Setting<Boolean> showLabel = sgGeneral.add(new BoolSetting.Builder()
        .name("show-label").description("Shows the remaining distance and time over the current waypoint.")
        .defaultValue(true).build());
    private final Setting<ArrivalAction> onArrival = sgGeneral.add(new EnumSetting.Builder<ArrivalAction>()
        .name("on-arrival").description("What to do once no temporary waypoint is left.")
        .defaultValue(ArrivalAction.STOP).build());
    private final Setting<Double> approachRadius = sgGeneral.add(new DoubleSetting.Builder()
        .name("approach-radius").description("Start slowing down when within this many blocks of a waypoint.")
        .defaultValue(64.0).min(1).sliderMax(200).build());
    private final Setting<Double> arriveRadius = sgGeneral.add(new DoubleSetting.Builder()
        .name("arrive-radius").description("Stop bouncing and let Baritone walk the rest when within this many blocks of a waypoint.")
        .defaultValue(32.0).min(1).sliderMax(100).build());
    private final Setting<Integer> settleTicks = sgGeneral.add(new IntSetting.Builder()
        .name("settle-ticks").description("Ticks waited at a waypoint before the next leg.")
        .defaultValue(10).min(0).sliderMax(100).build());
    private final Setting<Integer> stuckTicks = sgGeneral.add(new IntSetting.Builder()
        .name("stuck-ticks").description("Ticks without getting 2 blocks closer to the waypoint while bouncing or approaching before the trip is stopped.")
        .defaultValue(200).min(1).sliderMax(600).build());
    private final Setting<Integer> walkTimeoutTicks = sgGeneral.add(new IntSetting.Builder()
        .name("walk-timeout").description("Ticks Baritone may take to reach a junction before the trip is stopped.")
        .defaultValue(600).min(1).sliderMax(2400).build());

    private HighwayTrip trip;

    public HighwayTaxi() {
        super(HunterBuddyAddon.HUNT_CATEGORY, "highway-taxi",
            "Travels along Nether highways to your Xaero temporary waypoints, oldest first, removing each one on arrival. Place a temporary waypoint on the Xaero map, then enable.");
    }

    @Override
    public void onActivate() {
        trip = null;
        if (mc.player == null || mc.level == null) {
            toggle();
            return;
        }
        if (mc.level.dimension() != Level.NETHER) {
            error("Highway navigation only works in the Nether.");
            toggle();
            return;
        }
        if (!XaeroMods.minimapLoaded()) {
            error("Highway navigation needs the Xaero minimap for its waypoints.");
            toggle();
            return;
        }
        boolean xaeroPlus = XaeroMods.xaeroPlusLoaded();
        NavigatorConfig navigator = new NavigatorConfig(approachRadius.get(), arriveRadius.get(), settleTicks.get(), stuckTicks.get(), walkTimeoutTicks.get());
        trip = new HighwayTrip(new TripOptions(xaeroPlus && renderPathOnMap.get(), showLabel.get(), onArrival.get(), navigator),
            line -> info("%s", line), line -> error("%s", line));
        if (!trip.begin()) toggle();
    }

    @Override
    public void onDeactivate() {
        if (trip != null) trip.end();
        trip = null;
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (trip != null) trip.renderLabel(event);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (trip == null || mc.player == null || mc.level == null) return;
        if (!trip.tickAndContinue()) toggle();
    }
}
