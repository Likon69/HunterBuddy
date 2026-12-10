package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.Supplier;

final class HunterMapLook {
    private final HunterMapViewport viewport;
    private final Supplier<HunterMapGrid> grid;
    private final Supplier<HunterMapViewport.Frame> frame;
    private final Supplier<HunterGroundPoint> bot;
    private final Runnable detach;

    HunterMapLook(HunterMapViewport viewport, Supplier<HunterMapGrid> grid, Supplier<HunterMapViewport.Frame> frame, Supplier<HunterGroundPoint> bot, Runnable detach) {
        this.viewport = viewport;
        this.grid = grid;
        this.frame = frame;
        this.bot = bot;
        this.detach = detach;
    }

    String look(String cell, int maxRadiusChunks) {
        var parsed = HunterMapGrid.parse(cell);
        if (parsed.isEmpty()) return "bad-cell";
        HunterScreenBox box = grid.get().rectangle(parsed.get());
        return moveTo(viewport.worldAt((box.left() + box.right()) / 2.0, (box.top() + box.bottom()) / 2.0, frame.get()), maxRadiusChunks);
    }

    String zoomCell(String cell, int maxRadiusChunks) {
        String refusal = look(cell, maxRadiusChunks);
        if (refusal == null) viewport.stepZoom(1, maxRadiusChunks, frame.get());
        return refusal;
    }

    String pan(String direction, int maxRadiusChunks) {
        HunterMapViewport.Frame current = frame.get();
        double halfWidth = current.width() / 2.0, halfHeight = (current.height() - current.bottom() - viewport.top()) / 2.0;
        return switch (direction == null ? "" : direction) {
            case "left" -> moveTo(viewport.shifted(-halfWidth, 0), maxRadiusChunks);
            case "right" -> moveTo(viewport.shifted(halfWidth, 0), maxRadiusChunks);
            case "up" -> moveTo(viewport.shifted(0, -halfHeight), maxRadiusChunks);
            case "down" -> moveTo(viewport.shifted(0, halfHeight), maxRadiusChunks);
            default -> "bad-direction";
        };
    }

    private String moveTo(HunterGroundPoint target, int maxRadiusChunks) {
        HunterGroundPoint here = bot.get();
        if (here == null) return "no-player";
        if (!viewport.centerWithin(target, here, maxRadiusChunks)) return "too-far";
        detach.run();
        return null;
    }
}
