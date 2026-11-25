package com.hunterbuddy.behavior.hunter.map.panels;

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

public final class HunterMapPanel extends HudElement {
    public static final HudElementInfo<HunterMapPanel> INFO = new HudElementInfo<>(HunterBuddyAddon.HUD_GROUP,
        "HunterMinimap", "Movable and resizable local Hunter trail minimap.", HunterMapPanel::new);
    private static final int ACTIVITY_ROWS = 5;
    private static final int ACTIVITY_LINE_HEIGHT = 12;
    private static final double PADDING = 5;
    private static final double ACTION_HEIGHT = 22;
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
        drawActivity(renderer, size);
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
        canvas.selectionPlan(HunterSelectionView.shown(HunterWorldSession.serverOf(net.minecraft.client.MinecraftClient.getInstance())), current);
        HunterActivity activity = HunterActivity.current();
        canvas.activity(activity, activity.dimension());
        canvas.player(center(), heading());
    }

    private static HunterDimension currentDimension() {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        return client.world == null ? null : HunterDimension.from(client.world.getRegistryKey().getValue().toString());
    }

    private void drawActivity(HudRenderer renderer, double size) {
        List<String> lines = new ArrayList<>(HunterBotPause.paused() ? List.of("paused by user (you have control)") : HunterActivity.current().lines());
        lines.replaceAll(CoordinateCensor::apply);
        if (lines.size() > ACTIVITY_ROWS) lines.removeIf(line -> line.startsWith("Why: "));
        if (lines.isEmpty()) return;
        double left = x + PADDING + OVERLAY_INSET;
        double width = size - PADDING * 2 - OVERLAY_INSET * 2;
        renderer.quad(left, y + PADDING + OVERLAY_INSET, width, ACTION_HEIGHT, OVERLAY);
        renderer.quad(left, y + PADDING + OVERLAY_INSET, 2, ACTION_HEIGHT, ACCENT);
        drawLine(renderer, lines.getFirst(), left + 7, y + PADDING + 9, width - 14, ACCENT);
        int rows = Math.min(lines.size() - 1, Math.min(ACTIVITY_ROWS - 1,
            Math.max(2, (int) ((size / 2 - PADDING - OVERLAY_INSET - OVERLAY_PADDING * 2 - PLAYER_CLEARANCE) / ACTIVITY_LINE_HEIGHT))));
        if (rows == 0) return;
        double top = y + size - PADDING - OVERLAY_INSET - rows * ACTIVITY_LINE_HEIGHT - OVERLAY_PADDING * 2;
        renderer.quad(left, top, width, rows * ACTIVITY_LINE_HEIGHT + OVERLAY_PADDING * 2, OVERLAY);
        renderer.quad(left, top, width, 1, BORDER);
        for (int row = 0; row < rows; row++) {
            int index = row == rows - 1 && lines.size() - 1 > rows ? lines.size() - 1 : row + 1;
            String line = lines.get(index);
            Color color = line.startsWith("Crossing waits:") ? ACCENT : row == 0 ? TITLE : SUBTITLE;
            drawLine(renderer, line, left + 5, top + 5 + row * ACTIVITY_LINE_HEIGHT, width - 10, color);
        }
    }

    private void drawLine(HudRenderer renderer, String line, double left, double top, double width, Color color) {
        double scale = Math.min(TEXT_SCALE, width / Math.max(1, renderer.textWidth(line, true, 1)));
        renderer.text(line, left, top, color, true, scale);
    }

    private static HunterAtlasData.Bounds screen(Plot plot) {
        return new HunterAtlasData.Bounds(plot.left(), plot.top(), plot.left() + plot.size(), plot.top() + plot.size());
    }

    private HunterAtlasCanvas.View view(HunterAtlasData.Bounds screen) {
        return new HunterAtlasCanvas.View(center(), (screen.maxX() - screen.minX()) / (2 * mapRadius.get()), screen, rotation());
    }

    private HunterGroundPoint center() {
        if (MeteorClient.mc.player == null) return new HunterGroundPoint(0, 0);
        return new HunterGroundPoint(MeteorClient.mc.player.getX() / BLOCKS_PER_CHUNK, MeteorClient.mc.player.getZ() / BLOCKS_PER_CHUNK);
    }

    private float yaw() { return MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getYaw(); }

    private double rotation() { return mapRotate.get() ? HALF_TURN - Math.toRadians(yaw()) : HunterAtlasCanvas.NO_ROTATION; }

    private double heading() { return mapRotate.get() ? -QUARTER_TURN : Math.toRadians(yaw() + YAW_OFFSET_DEGREES); }
}
