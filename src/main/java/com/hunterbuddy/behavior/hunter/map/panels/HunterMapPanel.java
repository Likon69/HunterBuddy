package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMeteor;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapScreen;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;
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
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.MinecraftClient;
import java.util.Comparator;

public final class HunterMapPanel extends HudElement {
    public static final HudElementInfo<HunterMapPanel> INFO = new HudElementInfo<>(HunterBuddyAddon.HUD_GROUP,
        "HunterMinimap", "Movable and resizable local Hunter trail minimap.", HunterMapPanel::new);
    private static final int ACTIVITY_LINE_HEIGHT = 12;
    private static final double PADDING = 5;
    private static final double ACTION_HEIGHT = 22;
    private static final double ICON_MARGIN = 3;
    private static final double BAR_GAP = 6;
    private static final double BAR_HEIGHT = 6;
    private static final double PERCENT_RESERVE = 34;
    private static final double PERCENT_GAP = 4;
    private static final double TEXT_RAISE = 4;
    private static final double OVERLAY_INSET = 3;
    private static final double OVERLAY_PADDING = 4;
    private static final double PLAYER_CLEARANCE = 8;
    private static final double TEXT_SCALE = 0.8;
    private static final Color PANEL = new Color(7, 13, 23, 250);
    private static final Color FIELD = new Color(10, 19, 31, 255);
    private static final Color BORDER = new Color(63, 119, 151, 255);
    private static final Color TITLE = new Color(241, 249, 255, 255);
    private static final Color ACCENT = new Color(63, 235, 188, 255);
    private static final Color SUBTITLE = new Color(180, 204, 224, 255);
    private static final Color WARNING = new Color(255, 160, 80, 255);
    private static final long REFUSED_SHOWN_MS = 10_000;
    private static final Color OVERLAY = new Color(7, 15, 27, 235);
    private static final double BLOCKS_PER_CHUNK = 16;
    private final HunterHighwayLines highwayLines = new HunterHighwayLines();
    private static final double HALF_TURN = Math.PI;
    private static final double QUARTER_TURN = Math.PI / 2;
    private static final double YAW_OFFSET_DEGREES = 90;
    private static volatile Supplier<HunterAtlas> source = () -> null;
    private static volatile LongConsumer timing = nanos -> { };
    private static volatile HunterSettings moduleSettings;
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<Integer> mapSize = general.add(new IntSetting.Builder().name("size")
        .description("Minimap size in pixels.").defaultValue(192).min(96).max(512).sliderRange(96, 512).build());
    private final Setting<Integer> mapRadius = general.add(new IntSetting.Builder().name("zoom")
        .description("Visible radius in chunks.").defaultValue(32).min(4).max(256).sliderRange(4, 96).build());
    private final Setting<Boolean> mapRotate = general.add(new BoolSetting.Builder().name("rotate")
        .description("Keep the player heading at the top.").defaultValue(false).build());

    public HunterMapPanel() {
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
        for (HudElement element : hud) if (element instanceof HunterMapPanel) return;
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
        for (HudElement element : Hud.get()) if (element instanceof HunterMapPanel panel) {
            panel.mapRadius.set(Math.clamp(panel.mapRadius.get() + amount, 4, 256));
            return;
        }
    }

    @Override
    public void render(HudRenderer renderer) {
        long started = System.nanoTime();
        try {
            draw(renderer);
        } finally {
            timing.accept(System.nanoTime() - started);
        }
    }

    private void draw(HudRenderer renderer) {
        HunterAtlas atlas = source.get();
        if (hidden(atlas)) {
            setSize(0, 0);
            return;
        }
        double size = mapSize.get();
        setSize(size, size);
        Plot plot = plot(size);
        drawFrame(renderer, size, plot);
        if (atlas != null) drawMap(renderer, atlas, plot);
        drawActivity(renderer, size, atlas);
    }

    private record Plot(double left, double top, double size) {}

    private boolean hidden(HunterAtlas atlas) {
        boolean absent = moduleSettings == null || atlas == null || MeteorClient.mc.player == null || !HunterJournal.get().running();
        return absent && !isInEditor();
    }

    private Plot plot(double size) { return new Plot(x + PADDING, y + PADDING, size - PADDING * 2); }

    private void drawFrame(HudRenderer renderer, double size, Plot plot) {
        renderer.quad(x, y, size, size, PANEL);
        drawField(renderer, plot);
    }

    private void drawField(HudRenderer renderer, Plot plot) {
        renderer.quad(plot.left(), plot.top(), plot.size(), plot.size(), FIELD);
        renderer.quad(plot.left(), plot.top(), plot.size(), 1, BORDER);
        renderer.quad(plot.left(), plot.top() + plot.size() - 1, plot.size(), 1, BORDER);
        renderer.quad(plot.left(), plot.top(), 1, plot.size(), BORDER);
        renderer.quad(plot.left() + plot.size() - 1, plot.top(), 1, plot.size(), BORDER);
    }

    private void drawMap(HudRenderer renderer, HunterAtlas atlas, Plot plot) {
        HunterAtlasData.Bounds screen = screen(plot);
        HunterDimension current = currentDimension();
        HunterAtlasCanvas canvas = HunterAtlasCanvas.drawingOn(new HunterAtlasMeteor(renderer, screen), view(screen), HunterMapScreen.selected(current));
        if (current != null) canvas.highways(highwayLines, current);
        canvas.draw(atlas, 1, HunterAtlasCanvas.Layer.PRIMARY);
        canvas.selectionPlan(HunterSelectionView.shown(HunterWorldSession.serverOf(MinecraftClient.getInstance())), current);
        HunterActivity activity = HunterActivity.current();
        canvas.activity(activity, activity.dimension());
        canvas.player(center(), heading());
    }

    private static HunterDimension currentDimension() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? null : HunterDimension.from(client.world.getRegistryKey().getValue().toString());
    }

    private void drawActivity(HudRenderer renderer, double size, HunterAtlas atlas) {
        HunterActivity activity = HunterActivity.current();
        HunterActivity.Mode mode = HunterBotPause.paused() ? HunterActivity.Mode.WAITING : activity.mode();
        double left = x + PADDING + OVERLAY_INSET;
        double width = size - PADDING * 2 - OVERLAY_INSET * 2;
        double top = y + PADDING + OVERLAY_INSET;
        renderer.quad(left, top, width, ACTION_HEIGHT, OVERLAY);
        renderer.quad(left, top, 2, ACTION_HEIGHT, ACCENT);
        double cell = (ACTION_HEIGHT - 2 * ICON_MARGIN) / HunterMinimapIcon.SIZE;
        HunterMinimapIcon.draw(renderer, mode, left + BAR_GAP, top + ICON_MARGIN, cell, ACCENT);
        int percent = activity.coverage() >= 0 ? activity.coverage() : atlas.plan().blocks().isEmpty() ? HunterActivity.NO_COVERAGE : atlas.plan().percent();
        if (percent >= 0) {
            double barLeft = left + BAR_GAP + HunterMinimapIcon.SIZE * cell + BAR_GAP;
            double barWidth = width - (barLeft - left) - PERCENT_RESERVE;
            renderer.quad(barLeft, top + ACTION_HEIGHT / 2 - BAR_HEIGHT / 2, barWidth, BAR_HEIGHT, BORDER);
            renderer.quad(barLeft, top + ACTION_HEIGHT / 2 - BAR_HEIGHT / 2, barWidth * Math.min(100, percent) / 100.0, BAR_HEIGHT, ACCENT);
            renderer.text(percent + "%", barLeft + barWidth + PERCENT_GAP, top + ACTION_HEIGHT / 2 - TEXT_RAISE, TITLE, true, TEXT_SCALE);
        }
        String server = HunterWorldSession.serverOf(MinecraftClient.getInstance());
        if (HunterMapOrders.refused(server, REFUSED_SHOWN_MS)) {
            double bottom = y + size - PADDING - OVERLAY_INSET - ACTION_HEIGHT;
            renderer.quad(left, bottom, width, ACTION_HEIGHT, OVERLAY);
            renderer.text("Refused", left + BAR_GAP, bottom + ACTION_HEIGHT / 2 - TEXT_RAISE, WARNING, true, TEXT_SCALE);
        }
    }

    private static HunterAtlasData.Bounds screen(Plot plot) {
        return new HunterAtlasData.Bounds(plot.left(), plot.top(), plot.left() + plot.size(), plot.top() + plot.size());
    }

    private HunterAtlasCanvas.View view(HunterAtlasData.Bounds screen) {
        HunterAtlas atlas = source == null ? null : source.get();
        int radius = atlas == null ? mapRadius.get() : Math.max(mapRadius.get(), atlas.plan().frameChunks());
        return new HunterAtlasCanvas.View(center(), (screen.maxX() - screen.minX()) / (2 * radius), screen, rotation());
    }

    private HunterGroundPoint center() {
        if (MeteorClient.mc.player == null) return new HunterGroundPoint(0, 0);
        return new HunterGroundPoint(MeteorClient.mc.player.getX() / BLOCKS_PER_CHUNK, MeteorClient.mc.player.getZ() / BLOCKS_PER_CHUNK);
    }

    private float yaw() { return MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getYaw(); }

    private double rotation() { return mapRotate.get() ? HALF_TURN - Math.toRadians(yaw()) : HunterAtlasCanvas.NO_ROTATION; }

    private double heading() { return mapRotate.get() ? -QUARTER_TURN : Math.toRadians(yaw() + YAW_OFFSET_DEGREES); }
}
