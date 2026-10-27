package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.List;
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
    private static final double PADDING = 7;
    private static final double TRAIL_STROKE_PIXELS = 2;
    private static final Color PANEL = new Color(12, 17, 25, 225);
    private static final Color FIELD = new Color(18, 26, 37, 245);
    private static final Color BORDER = new Color(75, 94, 116, 220);
    private static final Color FOLLOWED = new Color(54, 235, 132, 255);
    private static final Color BRANCH = new Color(115, 142, 166, 210);
    private static final Color ROUTE = new Color(74, 177, 255, 230);
    private static final Color CROSSING = new Color(189, 124, 255, 235);
    private static final Color PLAYER = new Color(250, 252, 255, 255);
    private static final Color ARROW_OUTLINE = new Color(8, 10, 14, 235);
    private static final double ARROW_MIN_PIXELS = 10;
    private static final double ARROW_SCALE = 0.075;
    private static final double ARROW_OUTLINE_SCALE = 1.35;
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
        HunterSettings current = moduleSettings;
        HunterAtlas atlas = source.get();
        if ((current == null || atlas == null || MeteorClient.mc.player == null || !HunterJournal.get().running()) && !isInEditor()) {
            setSize(0, 0);
            return;
        }
        double size = mapSize.get();
        int radius = mapRadius.get();
        setSize(size, size + HEADER);
        renderer.quad(x, y, size, size + HEADER, PANEL);
        renderer.quad(x, y, size, 2, new Color(48, 215, 156, 255));
        String title = "HUNTER", label = radius + " chunks";
        double textWidth = renderer.textWidth(title, true, 1) + renderer.textWidth(label, true, 1);
        double scale = Math.min(0.85, (size - 30) / Math.max(1, textWidth));
        renderer.text(title, x + 9, y + 6, PLAYER, true, scale);
        renderer.text(label, x + size - renderer.textWidth(label, true, scale) - 9,
            y + 6, new Color(166, 184, 202, 255), true, scale);
        double plot = size - PADDING * 2;
        double plotX = x + PADDING, plotY = y + HEADER + PADDING;
        renderer.quad(plotX, plotY, plot, plot, FIELD);
        renderer.quad(plotX, plotY, plot, 1, BORDER);
        renderer.quad(plotX, plotY + plot - 1, plot, 1, BORDER);
        renderer.quad(plotX, plotY, 1, plot, BORDER);
        renderer.quad(plotX + plot - 1, plotY, 1, plot, BORDER);
        double centerX = MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getX() / 16.0;
        double centerZ = MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getZ() / 16.0;
        HunterAtlasData.Bounds bounds = new HunterAtlasData.Bounds(centerX - radius, centerZ - radius, centerX + radius, centerZ + radius);
        Frame frame = new Frame(plotX, plotY, plot, radius, centerX, centerZ, mapRotate.get(),
            MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getYaw(), renderer);
        List<HunterAtlasData.Tile> tiles = atlas == null ? List.of() : atlas.view(bounds);
        for (HunterAtlasData.Tile tile : tiles) for (HunterAtlasData.Line line : tile.lines().values()) {
            Color color = switch (line.kind()) {
                case BRANCH -> line.id().equals(atlas.followed()) ? FOLLOWED
                    : line.summary().state() == HunterAtlasData.State.CLOSED ? new Color(255, 86, 94, 240) : BRANCH;
                case ROUTE -> ROUTE;
                case CROSSING -> CROSSING;
            };
            for (List<Long> piece : line.levels().getFirst()) frame.line(piece, color);
        }
        for (HunterAtlasData.Tile tile : tiles) for (HunterAtlasData.Mark mark : tile.marks().values()) frame.mark(mark.cell(), new Color(mark.marker().color));
        frame.player(MeteorClient.mc.player == null ? 0 : MeteorClient.mc.player.getYaw(), mapRotate.get());
    }

    private record Segment(double x1, double y1, double x2, double y2) {}

    private static final class Frame {
        private final double left, top, size, radius, centerX, centerZ, yaw;
        private final boolean rotate;
        private final HudRenderer renderer;

        private Frame(double left, double top, double size, double radius, double centerX, double centerZ,
                      boolean rotate, float yaw, HudRenderer renderer) {
            this.left = left; this.top = top; this.size = size; this.radius = radius;
            this.centerX = centerX; this.centerZ = centerZ; this.rotate = rotate;
            this.yaw = Math.toRadians(yaw); this.renderer = renderer;
        }

        private double sx(long cell) {
            double dx = HunterCell.x(cell) + .5 - centerX, dz = HunterCell.z(cell) + .5 - centerZ;
            double horizontal = rotate ? -dx * Math.cos(yaw) - dz * Math.sin(yaw) : dx;
            return left + size / 2 + horizontal * size / (2 * radius);
        }

        private double sy(long cell) {
            double dx = HunterCell.x(cell) + .5 - centerX, dz = HunterCell.z(cell) + .5 - centerZ;
            double vertical = rotate ? dx * Math.sin(yaw) - dz * Math.cos(yaw) : dz;
            return top + size / 2 + vertical * size / (2 * radius);
        }

        private void line(List<Long> cells, Color color) {
            for (int i = 1; i < cells.size(); i++) {
                Segment visible = clip(new Segment(sx(cells.get(i - 1)), sy(cells.get(i - 1)), sx(cells.get(i)), sy(cells.get(i))));
                if (visible != null) stroke(visible, color);
            }
        }

        private void stroke(Segment segment, Color color) {
            double dx = segment.x2 - segment.x1, dy = segment.y2 - segment.y1;
            double length = Math.hypot(dx, dy);
            if (length == 0) return;
            double nx = -dy * TRAIL_STROKE_PIXELS / (2 * length), ny = dx * TRAIL_STROKE_PIXELS / (2 * length);
            renderer.triangle(segment.x1 + nx, segment.y1 + ny, segment.x2 + nx, segment.y2 + ny,
                segment.x1 - nx, segment.y1 - ny, color);
            renderer.triangle(segment.x2 + nx, segment.y2 + ny, segment.x2 - nx, segment.y2 - ny,
                segment.x1 - nx, segment.y1 - ny, color);
        }

        private void mark(long cell, Color color) {
            double px = sx(cell), py = sy(cell);
            if (px < left || px > left + size || py < top || py > top + size) return;
            renderer.quad(px - 2, py - 2, 4, 4, color);
        }

        private void player(float playerYaw, boolean rotated) {
            double heading = rotated ? -Math.PI / 2 : Math.toRadians(playerYaw + 90);
            double length = Math.max(ARROW_MIN_PIXELS, size * ARROW_SCALE);
            arrow(heading, length * ARROW_OUTLINE_SCALE, ARROW_OUTLINE);
            arrow(heading, length, PLAYER);
        }

        private void arrow(double heading, double length, Color color) {
            double cx = left + size / 2, cy = top + size / 2;
            double dx = Math.cos(heading), dy = Math.sin(heading);
            double tipX = cx + dx * length * 0.6, tipY = cy + dy * length * 0.6;
            double backX = cx - dx * length * 0.4, backY = cy - dy * length * 0.4;
            double notchX = cx - dx * length * 0.1, notchY = cy - dy * length * 0.1;
            double half = length * 0.42;
            renderer.triangle(tipX, tipY, backX - dy * half, backY + dx * half, notchX, notchY, color);
            renderer.triangle(tipX, tipY, notchX, notchY, backX + dy * half, backY - dx * half, color);
        }

        private Segment clip(Segment segment) {
            double dx = segment.x2 - segment.x1, dy = segment.y2 - segment.y1;
            double[] p = {-dx, dx, -dy, dy};
            double[] q = {segment.x1 - left, left + size - segment.x1, segment.y1 - top, top + size - segment.y1};
            double enter = 0, leave = 1;
            for (int side = 0; side < p.length; side++) {
                if (p[side] == 0) { if (q[side] < 0) return null; continue; }
                double at = q[side] / p[side];
                if (p[side] < 0) enter = Math.max(enter, at); else leave = Math.min(leave, at);
            }
            return enter > leave ? null : new Segment(segment.x1 + enter * dx, segment.y1 + enter * dy,
                segment.x1 + leave * dx, segment.y1 + leave * dy);
        }
    }
}
