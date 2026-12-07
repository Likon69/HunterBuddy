package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMeteor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadge;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadges;
import com.hunterbuddy.behavior.hunter.map.badges.HunterBadgePainter;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayers;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.Set;
import java.util.function.LongConsumer;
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
    private static final double GLYPH_SHARE = 0.5;
    private static final double HALF_TURN = Math.PI;
    private static final double QUARTER_TURN = Math.PI / 2;
    private static final double YAW_OFFSET = 90;
    private static final long REFUSED_SHOWN_MS = 10_000;
    private static final long PUMP_NANOS = 50_000_000L;
    public static final int DEFAULT_RADIUS = 32;
    private static final int OVERWORLD_ZOOM_OUT = 4;
    private static final int MIN_RADIUS = 4;
    private static final double DOCK_SHARE = 56;
    private static final int MAX_RADIUS = 256;
    private static volatile LongConsumer timing = nanos -> {};
    private static volatile HunterSettings moduleSettings;
    private final HunterHighwayLines highways = new HunterHighwayLines();
    private final HunterMinimapReadout readout = new HunterMinimapReadout();
    private final HunterMinimapText labels = new HunterMinimapText(HunterMinimapHud::measured);
    private HunterMinimapLayout layout;
    private HunterAtlasData.Bounds screen;
    private HunterAtlasMeteor surface;
    private long pumpedAt;
    private final HunterAtlasBadges badges = new HunterAtlasBadges();
    private HunterAtlasBadge docked;
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<Integer> mapSize = general.add(new IntSetting.Builder().name("size")
        .description("Minimap width in pixels.").defaultValue(192).min(96).max(512).sliderRange(96, 512).build());
    private final Setting<Integer> mapRadius = general.add(new IntSetting.Builder().name("zoom")
        .description("Visible radius in chunks.").defaultValue(DEFAULT_RADIUS).min(MIN_RADIUS).max(MAX_RADIUS).sliderRange(MIN_RADIUS, 96).build());
    private final Setting<Boolean> mapRotate = general.add(new BoolSetting.Builder().name("rotate")
        .description("Map turns with the player's heading; off keeps north up.").defaultValue(false).build());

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

    public static void bind(HunterSettings mapSettings) { moduleSettings = mapSettings; }

    public static void timing(LongConsumer renderTiming) { timing = renderTiming; }

    private static void measured(long nanos) { if (HunterJournal.get().running()) timing.accept(nanos); }

    private static HunterAtlas currentAtlas() {
        HunterDimension dimension = currentDimension();
        return dimension == null ? null : HunterAtlasMaps.atlas(HunterWorldSession.serverOf(MeteorClient.mc), dimension);
    }

    private void pumpAtlas(long now) {
        if (HunterJournal.get().running() || now < pumpedAt) return;
        pumpedAt = now + PUMP_NANOS;
        HunterAtlasMaps.refresh(HunterWorldSession.serverOf(MeteorClient.mc));
    }

    public static void zoom(int amount) {
        if (MeteorClient.mc.currentScreen != null) return;
        show();
        for (HudElement element : Hud.get()) if (element instanceof HunterMinimapHud panel) {
            panel.mapRadius.set(Math.clamp(panel.mapRadius.get() + amount, MIN_RADIUS, MAX_RADIUS));
            return;
        }
    }

    @Override public void render(HudRenderer renderer) {
        long started = System.nanoTime();
        HunterAtlas atlas = currentAtlas();
        if (hidden(atlas)) {
            setSize(0, 0);
            layout = null;
            readout.clear();
            measured(System.nanoTime() - started);
            return;
        }
        pumpAtlas(started);
        try {
            draw(renderer, atlas);
        } finally {
            labels.renderCost(System.nanoTime() - started);
        }
    }

    private boolean hidden(HunterAtlas atlas) {
        boolean absent = moduleSettings == null || atlas == null || MeteorClient.mc.player == null;
        return absent && !isInEditor();
    }

    private record MapFrame(HunterAtlas atlas, HunterActivity activity, HunterDimension dimension, HunterGroundPoint player) {}

    private void draw(HudRenderer renderer, HunterAtlas atlas) {
        HunterActivity activity = HunterActivity.current();
        HunterDimension dimension = currentDimension();
        HunterGroundPoint player = player();
        var view = readout(activity, dimension, player);
        docked = null;
        updateLayout(view);
        labels.beginFrame();
        HunterMinimapFrame.draw(renderer, layout, view, labels.badge(layout, view));
        if (atlas != null) drawMap(renderer, new MapFrame(atlas, activity, dimension, player));
        labels.prepare(renderer, layout, view, docked == null ? 0 : docked.box().width() + HunterMinimapFrame.PADDING * layout.scale());
        drawDock(renderer);
        var actual = new HunterMinimapReadout.Player(dimension, player, yaw());
        labels.drawDirection(renderer, HunterMinimapDirection.of(activity, actual, orientation()));
    }

    private HunterMinimapReadout.View readout(HunterActivity activity, HunterDimension dimension, HunterGroundPoint player) {
        long now = System.nanoTime();
        HunterBotStatus status = HunterBotStatus.current();
        if (readout.due(now) || readout.changed(activity, status) || readout.current().dimension() != dimension) readout.refresh(now, activity,
            new HunterMinimapReadout.Player(dimension, player, yaw()), new HunterMinimapReadout.Flags(status, HunterMapOrders.refused(activity.server(), REFUSED_SHOWN_MS), HunterJournal.get().tally().report()));
        return readout.current();
    }

    private void updateLayout(HunterMinimapReadout.View view) {
        var rows = labels.rows(mapSize.get());
        if (layout != null && layout.outer().x() == x && layout.outer().y() == y && layout.outer().width() == mapSize.get()
            && (layout.progress().height() > 0) == view.showsCoverage() && layout.header().height() == rows.header() && layout.footer().height() == rows.footer()) return;
        layout = HunterMinimapLayout.of(new HunterMinimapLayout.Rect(x, y, mapSize.get(), 0), view, rows);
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
        canvas.drawLines(frame.atlas(), 1, HunterAtlasCanvas.Layer.PRIMARY);
        canvas.glyphs().activity(frame.activity(), frame.dimension(), glyphScale());
        canvas.glyphs().player(frame.player(), heading(), glyphScale());
        drawBadges(canvas, frame);
    }

    private void drawBadges(HunterAtlasCanvas canvas, MapFrame frame) {
        var obstacles = canvas.obstacles(frame.atlas(), new HunterAtlasCanvas.Obstacles(frame.player(), glyphScale(), List.of(), null, frame.activity(), frame.dimension()));
        var area = new HunterScreenBox((int) screen.minX(), (int) screen.minZ(), (int) screen.maxX(), (int) screen.maxZ());
        var footer = layout.footer();
        int dockHeight = (int) (footer.height() - HunterMinimapFrame.PADDING * layout.scale()), dockWidth = (int) Math.min(footer.width() / 2, DOCK_SHARE * layout.scale());
        var dock = new HunterScreenBox((int) (footer.right() - HunterMinimapFrame.PADDING * layout.scale() - dockWidth), (int) (footer.y() + (footer.height() - dockHeight) / 2), (int) (footer.right() - HunterMinimapFrame.PADDING * layout.scale()), (int) (footer.y() + (footer.height() + dockHeight) / 2));
        var groups = canvas.groups(frame.atlas());
        badges.place(new HunterAtlasBadges.Frame(groups, groups.stream().map(group -> canvas.toScreen(group.x(), group.z())).toList(), canvas.surface().textHeight(), area, obstacles, dock), canvas.surface()::textWidth);
        docked = badges.placed().stream().filter(badge -> badge.kind() == HunterAtlasBadge.Kind.DOCK && badge.box().width() > 0).findFirst().orElse(null);
        new HunterBadgePainter(canvas.surface()).draw(badges.placed(), null);
    }

    private void drawDock(HudRenderer renderer) {
        if (docked == null) return;
        var box = docked.box();
        renderer.quad(box.left(), box.top(), box.width(), box.height(), HunterMinimapFrame.BORDER);
        renderer.quad(box.left() + 1, box.top() + 1, box.width() - 2, box.height() - 2, HunterMinimapFrame.FIELD);
        labels.draw(box.left() + 2, box.top() + 2, docked.label(), HunterMinimapFrame.TITLE.getPacked());
    }

    private double glyphScale() { return layout.scale() * GLYPH_SHARE; }

    private int visibleRadius() {
        return currentDimension() == HunterDimension.OVERWORLD ? Math.min(MAX_RADIUS, mapRadius.get() * OVERWORLD_ZOOM_OUT) : mapRadius.get();
    }

    private HunterAtlasCanvas.View mapView(HunterGroundPoint player) {
        int radius = visibleRadius();
        var actual = new HunterMinimapReadout.Player(currentDimension(), player, yaw());
        var center = HunterMinimapDirection.center(actual, orientation(), radius);
        return new HunterAtlasCanvas.View(center, (screen.maxX() - screen.minX()) / (radius * 2), screen, rotation(), HunterMapLayers.history(), 0);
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
