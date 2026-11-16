package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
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
    private static final int HEADER = 22;
    private static final int ACTIVITY_ROWS = 5;
    private static final int ACTIVITY_LINE_HEIGHT = 12;
    private static final double PADDING = 7;
    private static final Color PANEL = new Color(12, 17, 25, 225);
    private static final Color FIELD = new Color(18, 26, 37, 245);
    private static final Color BORDER = new Color(75, 94, 116, 220);
    private static final Color TITLE = new Color(250, 252, 255, 255);
    private static final Color ACCENT = new Color(48, 215, 156, 255);
    private static final Color SUBTITLE = new Color(166, 184, 202, 255);
    private static final double ACCENT_HEIGHT = 2;
    private static final double TITLE_SCALE_MAX = 0.85;
    private static final double TITLE_MARGIN = 30;
    private static final double TITLE_INSET = 9;
    private static final double TITLE_TOP = 6;
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double HALF_TURN = Math.PI;
    private static final double QUARTER_TURN = Math.PI / 2;
    private static final double YAW_OFFSET_DEGREES = 90;
    private static volatile Supplier<HunterAtlas> source = () -> null;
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

    void initialize(int size, int radius, boolean rotate) {
        mapSize.set(size);
        mapRadius.set(radius);
        mapRotate.set(rotate);
    }

    static void show() {
        Hud hud = Hud.get();
        for (HudElement element : hud) if (element instanceof HunterMapPanel) return;
        hud.add(INFO, -10, 10, meteordevelopment.meteorclient.systems.hud.XAnchor.Right,
            meteordevelopment.meteorclient.systems.hud.YAnchor.Top);
    }

    static void bind(HunterSettings mapSettings, Supplier<HunterAtlas> atlas) {
        moduleSettings = mapSettings;
        source = atlas;
    }

    static void zoom(int amount) {
        show();
        for (HudElement element : Hud.get()) if (element instanceof HunterMapPanel panel) {
            panel.mapRadius.set(Math.clamp(panel.mapRadius.get() + amount, 4, 256));
            return;
        }
    }

    @Override
    public void render(HudRenderer renderer) {
        HunterAtlas atlas = source.get();
        if (hidden(atlas)) {
            setSize(0, 0);
            return;
        }
        double size = mapSize.get();
        setSize(size, size + HEADER + PADDING * 2 + ACTIVITY_ROWS * ACTIVITY_LINE_HEIGHT);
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

    private Plot plot(double size) { return new Plot(x + PADDING, y + HEADER + PADDING, size - PADDING * 2); }

    private void drawFrame(HudRenderer renderer, double size, Plot plot) {
        renderer.quad(x, y, size, size + HEADER + PADDING * 2 + ACTIVITY_ROWS * ACTIVITY_LINE_HEIGHT, PANEL);
        renderer.quad(x, y, size, ACCENT_HEIGHT, ACCENT);
        drawTitle(renderer, size);
        drawField(renderer, plot);
    }

    private void drawTitle(HudRenderer renderer, double size) {
        String title = "HUNTER", label = mapRadius.get() + " chunks";
        double textWidth = renderer.textWidth(title, true, 1) + renderer.textWidth(label, true, 1);
        double scale = Math.min(TITLE_SCALE_MAX, (size - TITLE_MARGIN) / Math.max(1, textWidth));
        renderer.text(title, x + TITLE_INSET, y + TITLE_TOP, TITLE, true, scale);
        renderer.text(label, x + size - renderer.textWidth(label, true, scale) - TITLE_INSET, y + TITLE_TOP, SUBTITLE, true, scale);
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
        HunterAtlasCanvas canvas = HunterAtlasCanvas.drawingOn(new HunterAtlasMeteor(renderer, screen), view(screen));
        canvas.draw(atlas, 1, HunterAtlasCanvas.Layer.PRIMARY);
        HunterActivity activity = HunterActivity.current();
        canvas.activity(activity, activity.dimension());
        canvas.player(center(), heading());
    }

    private void drawActivity(HudRenderer renderer, double size) {
        int row = 0;
        for (String line : HunterActivity.current().lines()) {
            double scale = Math.min(TITLE_SCALE_MAX, (size - PADDING * 2) / Math.max(1, renderer.textWidth(line, true, 1)));
            renderer.text(line, x + PADDING, y + HEADER + size + row++ * ACTIVITY_LINE_HEIGHT, TITLE, true, scale);
        }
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
