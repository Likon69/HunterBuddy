package com.hunterbuddy.mcp.hunter;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class McpOverviewTrace {
    public static final String LEGEND = "@ bot, ! order target, P portal, o open end, % followed branch on flown cells, # followed branch not flown, = branch on flown cells, + branch not flown, "
        + "comma flown cell, . nothing; north is up";
    private static final int MAX_ROWS = 60;
    private final McpOverviewScene scene;
    private final McpOverviewFrame frame;
    private final int scale;
    private final McpOverviewCanvas canvas;
    private final boolean[][] flown;
    private final Set<Long> branchCells = new HashSet<>();
    private final Set<Long> followedCells = new HashSet<>();
    private int flownCells;
    private int branchCellsFlown;
    private int followedCellsFlown;

    public McpOverviewTrace(McpOverviewScene scene, int width) {
        this.scene = scene;
        frame = scene.frame();
        scale = (int) Math.max(1, Math.ceil(Math.max(frame.spanX() / width, frame.spanZ() / (2.0 * MAX_ROWS))));
        int columns = (int) Math.ceil(frame.spanX() / scale), rows = (int) Math.ceil(frame.spanZ() / (2.0 * scale));
        canvas = new McpOverviewCanvas(columns, rows);
        flown = new boolean[rows][columns];
    }

    public McpOverviewImage draw() {
        for (long chunk : scene.flown()) {
            McpOverviewImage.Place place = place(chunk);
            if (!canvas.contains(place.column(), place.row()) || flown[place.row()][place.column()]) continue;
            flown[place.row()][place.column()] = true;
            flownCells++;
            canvas.plot(place.column(), place.row(), ',');
        }
        for (McpOverviewPath path : scene.paths()) line(path.cells(), path.followed());
        scene.openEnds().forEach(cell -> plot(cell, 'o'));
        scene.portals().forEach(cell -> plot(cell, 'P'));
        scene.order().ifPresent(cell -> plot(cell, '!'));
        Optional<McpOverviewImage.Place> bot = scene.bot().map(value -> place(value.cell()));
        bot.ifPresent(place -> canvas.plot(place.column(), place.row(), '@'));
        return new McpOverviewImage(canvas.rows(), scale, bot, flownCells, branchCells.size(), branchCellsFlown, followedCells.size(), followedCellsFlown);
    }

    private void line(List<Long> cells, boolean followed) {
        for (int i = 1; i < cells.size(); i++) {
            McpOverviewImage.Place from = place(cells.get(i - 1));
            McpOverviewImage.Place to = place(cells.get(i));
            int steps = Math.max(1, Math.max(Math.abs(to.column() - from.column()), Math.abs(to.row() - from.row())));
            for (int step = 0; step <= steps; step++) {
                branch(from.column() + Math.round((float) (to.column() - from.column()) * step / steps),
                    from.row() + Math.round((float) (to.row() - from.row()) * step / steps), followed);
            }
        }
    }

    private void branch(int column, int row, boolean followed) {
        if (!canvas.contains(column, row)) return;
        boolean onFlown = flown[row][column];
        long key = (long) row << 32 | column;
        if (branchCells.add(key) && onFlown) branchCellsFlown++;
        if (followed && followedCells.add(key) && onFlown) followedCellsFlown++;
        canvas.plot(column, row, followed ? onFlown ? '%' : '#' : onFlown ? '=' : '+');
    }

    private void plot(long cell, char symbol) {
        McpOverviewImage.Place place = place(cell);
        canvas.plot(place.column(), place.row(), symbol);
    }

    private McpOverviewImage.Place place(long cell) {
        return new McpOverviewImage.Place((int) Math.floor((HunterCell.x(cell) + 0.5 - frame.minX()) / scale),
            (int) Math.floor((HunterCell.z(cell) + 0.5 - frame.minZ()) / (2.0 * scale)));
    }
}
