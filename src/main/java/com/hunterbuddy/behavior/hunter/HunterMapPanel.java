package com.hunterbuddy.behavior.hunter;

import java.util.List;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

final class HunterMapPanel {
    private static final int RADIUS_CHUNKS = 64;
    private static final double PANEL_PIXELS = 220;
    private static final double MARGIN_PIXELS = 10;
    private static final double MARK_PIXELS = 3;
    private static final double ARROW_PIXELS = 8;
    private static final double ARROW_BACK = 0.6;
    private static final Color BACKGROUND = new Color(10, 14, 20, 150);
    private static final Color FRAME = new Color(180, 190, 200, 200);
    private static final Color FOLLOWED = new Color(40, 255, 80, 255);
    private static final Color OTHER = new Color(140, 170, 180, 200);
    private static final Color ROUTE = new Color(90, 200, 255, 220);
    private static final Color FRONTIER = new Color(255, 220, 40, 255);
    private static final Color CLOSED = new Color(255, 55, 55, 255);
    private static final Color PLAYER = new Color(255, 255, 255, 255);

    void draw(HunterGrid grid, MinecraftClient client) {
        Window window = client.getWindow();
        double scale = window.getScaleFactor();
        double size = PANEL_PIXELS * scale;
        Frame frame = new Frame(window.getFramebufferWidth() - size - MARGIN_PIXELS * scale, MARGIN_PIXELS * scale, size,
            new HunterGroundPoint(client.player.getX() / 16, client.player.getZ() / 16));
        int x = (int) Math.floor(frame.center.x());
        int z = (int) Math.floor(frame.center.z());
        List<HunterTrailMap.Branch> branches = grid.trailMap.around(x, z, RADIUS_CHUNKS);
        Renderer2D.COLOR.begin();
        frame.background();
        for (HunterTrailMap.Branch branch : branches) if (!branch.id().equals(grid.trailMap.engaged())) frame.polyline(branch.line(), OTHER);
        for (HunterRouteTrace.Piece piece : grid.trailMap.trace.around(x, z, RADIUS_CHUNKS)) frame.polyline(piece.line(), ROUTE);
        HunterTrailMap.Branch followed = grid.trailMap.branch(grid.trailMap.engaged());
        if (followed != null) frame.polyline(followed.line(), FOLLOWED);
        for (HunterFrontier frontier : grid.frontiersAround(x, z, RADIUS_CHUNKS)) frame.mark(frontier.target(), FRONTIER);
        for (HunterTrailMap.Branch branch : branches) {
            HunterTrailMap.Tip tip = grid.trailMap.tip(branch.id());
            if (tip != null && tip.closed()) frame.mark(tip.cell(), CLOSED);
        }
        frame.arrow(client.player.getYaw());
        Renderer2D.COLOR.render();
    }

    private record Segment(double fromX, double fromY, double toX, double toY) {}

    private static final class Frame {
        private final double left;
        private final double top;
        private final double size;
        private final HunterGroundPoint center;

        private Frame(double left, double top, double size, HunterGroundPoint center) {
            this.left = left;
            this.top = top;
            this.size = size;
            this.center = center;
        }

        private double x(long cell) { return left + size / 2 + (HunterCell.x(cell) + .5 - center.x()) * size / 2 / RADIUS_CHUNKS; }

        private double y(long cell) { return top + size / 2 + (HunterCell.z(cell) + .5 - center.z()) * size / 2 / RADIUS_CHUNKS; }

        private void background() {
            Renderer2D.COLOR.quad(left, top, size, size, BACKGROUND);
            Renderer2D.COLOR.boxLines(left, top, size, size, FRAME);
        }

        private void polyline(List<Long> line, Color color) {
            for (int i = 1; i < line.size(); i++) {
                Segment visible = clipped(new Segment(x(line.get(i - 1)), y(line.get(i - 1)), x(line.get(i)), y(line.get(i))));
                if (visible != null) Renderer2D.COLOR.line(visible.fromX, visible.fromY, visible.toX, visible.toY, color);
            }
        }

        private void mark(long cell, Color color) {
            double x = x(cell);
            double y = y(cell);
            if (x < left || x > left + size || y < top || y > top + size) return;
            Renderer2D.COLOR.quad(x - MARK_PIXELS / 2, y - MARK_PIXELS / 2, MARK_PIXELS, MARK_PIXELS, color);
        }

        private void arrow(float yaw) {
            double heading = Math.toRadians(yaw);
            double directionX = -Math.sin(heading);
            double directionY = Math.cos(heading);
            double x = left + size / 2;
            double y = top + size / 2;
            double backX = x - directionX * ARROW_PIXELS * ARROW_BACK;
            double backY = y - directionY * ARROW_PIXELS * ARROW_BACK;
            double sideX = -directionY * ARROW_PIXELS * ARROW_BACK;
            double sideY = directionX * ARROW_PIXELS * ARROW_BACK;
            Renderer2D.COLOR.triangle(x + directionX * ARROW_PIXELS, y + directionY * ARROW_PIXELS, backX + sideX, backY + sideY, backX - sideX, backY - sideY, PLAYER);
        }

        private Segment clipped(Segment segment) {
            double deltaX = segment.toX - segment.fromX;
            double deltaY = segment.toY - segment.fromY;
            double[] direction = {-deltaX, deltaX, -deltaY, deltaY};
            double[] room = {segment.fromX - left, left + size - segment.fromX, segment.fromY - top, top + size - segment.fromY};
            double enter = 0;
            double leave = 1;
            for (int side = 0; side < direction.length; side++) {
                if (direction[side] == 0) {
                    if (room[side] < 0) return null;
                    continue;
                }
                double at = room[side] / direction[side];
                if (direction[side] < 0) enter = Math.max(enter, at);
                else leave = Math.min(leave, at);
            }
            if (enter > leave) return null;
            return new Segment(segment.fromX + enter * deltaX, segment.fromY + enter * deltaY,
                segment.fromX + leave * deltaX, segment.fromY + leave * deltaY);
        }
    }
}
