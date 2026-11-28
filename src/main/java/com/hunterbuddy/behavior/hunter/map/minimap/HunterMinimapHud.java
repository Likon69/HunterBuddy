package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMeteor;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Set;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;

public final class HunterMinimapHud extends HudElement {
    public static final HudElementInfo<HunterMinimapHud> INFO = new HudElementInfo<>(HunterBuddyAddon.HUD_GROUP,
        "HunterMinimap", "Movable and resizable local Hunter trail minimap.", HunterMinimapHud::new);
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double HALF_TURN = Math.PI;
    private static final double QUARTER_TURN = Math.PI / 2;
    private static final double YAW_OFFSET = 90;
    private static final long REFUSED_SHOWN_MS = 10_000;
    private static final int MIN_RADIUS = 4;
    private static final int MAX_RADIUS = 256;
    private static volatile Supplier<HunterAtlas> source = () -> null;
    private static volatile LongConsumer timing = nanos -> {};
    private static volatile HunterSettings moduleSettings;
    private final HunterHighwayLines highways = new HunterHighwayLines();
    private final HunterMinimapReadout readout = new HunterMinimapReadout();
    private final HunterMinimapText labels = new HunterMinimapText(nanos -> timing.accept(nanos));
    private HunterMinimapLayout layout;
    private HunterAtlasData.Bounds screen;
    private HunterAtlasMeteor surface;
    private HunterAtlas opposite;
    private String oppositeServer;
    private HunterDimension oppositeDimension;
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<Integer> mapSize = general.add(new IntSetting.Builder().name("size")
        .description("Minimap width in pixels.").defaultValue(192).min(96).max(512).sliderRange(96, 512).build());
    private final Setting<Integer> mapRadius = general.add(new IntSetting.Builder().name("zoom")
        .description("Visible radius in chunks.").defaultValue(32).min(MIN_RADIUS).max(MAX_RADIUS).sliderRange(MIN_RADIUS, 96).build());
    private final Setting<Boolean> mapRotate = general.add(new BoolSetting.Builder().name("rotate")
        .description("Keep the player heading at the top.").defaultValue(false).build());

    public HunterMinimapHud() {
        super(INFO);
        HunterSettings current = moduleSettings;
        if (current != null) current.initializeMap(this);
    }

    public void initialize(int size, int radius, boolean rotate) {
        mapSize.set(size);
        mapRadius.set(radius);
        mapRotate.set(rotate);
    }

    public static void show() {
        Hud hud = Hud.get();
        for (HudElement element : hud) if (element instanceof HunterMinimapHud) return;
        hud.add(INFO, -10, 10, meteordevelopment.meteorclient.systems.hud.XAnchor.Right,
            meteordevelopment.meteorclient.systems.hud.YAnchor.Top);
    }

    public static void bind(HunterSettings mapSettings, Supplier<HunterAtlas> atlas, LongConsumer renderTiming) {
        moduleSettings = mapSettings;
        source = atlas;
        timing = renderTiming;
    }

    public static void zoom(int amount) {
        show();
        for (HudElement element : Hud.get()) if (element instanceof HunterMinimapHud panel) {
            panel.mapRadius.set(Math.clamp(panel.mapRadius.get() + amount, MIN_RADIUS, MAX_RADIUS));
            return;
        }
    }

    @Override public void render(HudRenderer renderer) {
        long started = System.nanoTime();
        HunterAtlas atlas = source.get();
        if (hidden(atlas)) {
            setSize(0, 0);
            layout = null;
            readout.clear();
            timing.accept(System.nanoTime() - started);
            return;
        }
        try {
            draw(renderer, atlas);
        } finally {
            labels.renderCost(System.nanoTime() - started);
        }
    }

    private boolean hidden(HunterAtlas atlas) {
        boolean absent = moduleSettings == null || atlas == null || MeteorClient.mc.player == null || !HunterJournal.get().running();
        return absent && !isInEditor();
    }

    private record MapFrame(HunterAtlas atlas, HunterActivity activity, HunterDimension dimension, HunterGroundPoint player) {}

    private void draw(HudRenderer renderer, HunterAtlas atlas) {
        HunterActivity activity = HunterActivity.current();
        HunterDimension dimension = currentDimension();
        HunterGroundPoint player = player();
        var view = readout(activity, dimension, player);
        updateLayout(view);
        labels.beginFrame();
        HunterMinimapFrame.draw(renderer, layout, view);
        if (atlas != null) drawMap(renderer, new MapFrame(atlas, activity, dimension, player));
        labels.prepare(renderer, layout, view);
        var actual = new HunterMinimapReadout.Player(dimension, player, yaw());
        labels.drawDirection(renderer, HunterMinimapDirection.of(activity, actual, orientation()));
    }

    private HunterMinimapReadout.View readout(HunterActivity activity, HunterDimension dimension, HunterGroundPoint player) {
        long now = System.nanoTime();
        if (readout.due(now) || readout.current().dimension() != dimension) readout.refresh(now, activity,
            new HunterMinimapReadout.Player(dimension, player, yaw()), new HunterMinimapReadout.Flags(HunterBotStatus.current(), HunterMapOrders.refused(activity.server(), REFUSED_SHOWN_MS), HunterJournal.get().tally().report()));
        return readout.current();
    }

    private void updateLayout(HunterMinimapReadout.View view) {
        if (layout != null && layout.outer().x() == x && layout.outer().y() == y && layout.outer().width() == mapSize.get()
            && (layout.progress().height() > 0) == view.showsCoverage()) return;
        layout = HunterMinimapLayout.of(new HunterMinimapLayout.Rect(x, y, mapSize.get(), 0), view);
        var map = layout.map();
        screen = new HunterAtlasData.Bounds(map.x(), map.y(), map.right(), map.bottom());
        setSize(layout.outer().width(), layout.outer().height());
    }

    private void drawMap(HudRenderer renderer, MapFrame frame) {
        if (surface == null) surface = new HunterAtlasMeteor(renderer, screen, labels);
        surface.clip(screen);
        var canvas = HunterAtlasCanvas.drawingOn(surface, mapView(frame.player()), Set.of());
        if (frame.dimension() != null) canvas.highways(highways, frame.dimension());
        canvas.drawTerrain(frame.atlas(), 1);
        drawOpposite(canvas, frame);
        canvas.trailCenters(frame.atlas(), HunterMinimapFrame.ACCENT.getPacked(), layout.scale());
        canvas.drawLines(frame.atlas(), 1, HunterAtlasCanvas.Layer.PRIMARY);
        canvas.glyphs().activity(frame.activity(), frame.dimension(), layout.scale());
        canvas.glyphs().player(frame.player(), heading(), layout.scale());
    }

    private void drawOpposite(HunterAtlasCanvas canvas, MapFrame frame) {
        if (frame.activity().mode() != HunterActivity.Mode.LINE || frame.dimension() == null || frame.activity().server().isEmpty()) return;
        if (opposite == null || oppositeDimension != frame.dimension() || !frame.activity().server().equals(oppositeServer)) {
            oppositeServer = frame.activity().server();
            oppositeDimension = frame.dimension();
            opposite = HunterAtlasMaps.atlas(oppositeServer, oppositeDimension.opposite());
        }
        canvas.overlay(opposite, frame.dimension().opposite().project(1));
    }

    private HunterAtlasCanvas.View mapView(HunterGroundPoint player) {
        int radius = mapRadius.get();
        var actual = new HunterMinimapReadout.Player(currentDimension(), player, yaw());
        var center = HunterMinimapDirection.center(actual, orientation(), radius);
        return new HunterAtlasCanvas.View(center, (screen.maxX() - screen.minX()) / (radius * 2), screen, rotation());
    }

    private static HunterDimension currentDimension() {
        return MeteorClient.mc.world == null ? null : HunterDimension.from(MeteorClient.mc.world.getRegistryKey().getValue().toString());
    }

    private HunterGroundPoint player() {
        return MeteorClient.mc.player == null ? new HunterGroundPoint(0, 0)
            : new HunterGroundPoint(MeteorClient.mc.player.getX() / BLOCKS_PER_CHUNK, MeteorClient.mc.player.getZ() / BLOCKS_PER_CHUNK);
    }

    private float yaw() { return MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getYaw(); }

    private HunterMinimapDirection.Orientation orientation() { return mapRotate.get() ? HunterMinimapDirection.Orientation.HEADING_UP : HunterMinimapDirection.Orientation.NORTH_UP; }

    private double rotation() { return mapRotate.get() ? HALF_TURN - Math.toRadians(yaw()) : HunterAtlasCanvas.NO_ROTATION; }

    private double heading() { return mapRotate.get() ? -QUARTER_TURN : Math.toRadians(yaw() + YAW_OFFSET); }
}
