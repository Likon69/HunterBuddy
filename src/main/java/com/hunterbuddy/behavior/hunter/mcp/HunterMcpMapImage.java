package com.hunterbuddy.behavior.hunter.mcp;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasRaster;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

final class HunterMcpMapImage {
    private static final long BUDGET_NANOS = 30_000_000L;
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double YAW_TO_MAP_DEGREES = 90;
    private static final double GLYPH_SCALE = 1;
    private static final int PIN_HALF = 3;
    private static final int TAG_OFFSET = 5;
    private static final int TAG_PADDING = 3;
    private static final HunterHighwayLines HIGHWAYS = new HunterHighwayLines();
    private final HunterMcpMapContext context;
    private final Bot bot;

    record Bot(HunterGroundPoint position, boolean projected, float yaw) {}

    record Drawn(HunterMcpMapFrame frame, HunterAtlasRaster raster, Bot bot, HunterMcpMapPoints points, List<HunterMcpMapPoints.Point> listed) {}

    record Timing(int pending, long requestNanos, long drawNanos) {}

    HunterMcpMapImage(HunterMcpMapContext context) {
        this.context = context;
        bot = bot(context.dimension());
    }

    HunterMcpMapRendered render() {
        if (context.atlas().unavailable()) throw new IllegalArgumentException("map unavailable: atlas storage failed");
        long started = System.nanoTime();
        int pending = requestTiles();
        HunterMcpMapFrame frame = frame();
        long requested = System.nanoTime();
        HunterAtlasRaster raster = new HunterAtlasRaster(frame.width(), frame.height(), HunterMapTheme.SCREEN_BACKGROUND, requested + BUDGET_NANOS);
        HunterMcpMapPoints points = new HunterMcpMapPoints(context.atlas(), context.grid(), bot.position());
        Drawn drawn = new Drawn(frame, raster, bot, points, paint(frame, raster, points));
        return new HunterMcpMapRendered(context.dimension(), raster, new HunterMcpMapAnswer(context)
            .of(drawn, new Timing(pending, requested - started, System.nanoTime() - requested)));
    }

    private static Bot bot(HunterDimension dimension) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        HunterDimension current = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        boolean projected = current != null && current != dimension;
        double factor = projected ? current.project(1) : 1;
        return new Bot(new HunterGroundPoint(player.getX() * factor / BLOCKS_PER_CHUNK, player.getZ() * factor / BLOCKS_PER_CHUNK), projected, player.getYaw());
    }

    private HunterGroundPoint middle() {
        HunterMcpMapRequest request = context.request();
        if (request.x().isEmpty()) return bot.position();
        String key = context.dimension().key();
        return new HunterGroundPoint(context.coords().absoluteChunk(key, request.x().getAsLong(), true) + .5, context.coords().absoluteChunk(key, request.z().getAsLong(), false) + .5);
    }

    private int requestTiles() {
        if (context.request().radius().isEmpty()) return context.atlas().mcpRequestAll();
        HunterGroundPoint middle = middle();
        return context.atlas().mcpRequest(middle.x(), middle.z(), context.request().radius().getAsInt());
    }

    private HunterMcpMapFrame frame() {
        if (context.request().radius().isPresent()) return HunterMcpMapFrame.around(middle(), context.request().radius().getAsInt());
        HunterAtlasData.Bounds bounds = context.atlas().bounds();
        if (bounds == null) throw new IllegalArgumentException(context.atlas().terrain().importing() ? "map loading: retry shortly" : "no trail known in " + context.dimension().name());
        return HunterMcpMapFrame.covering(bounds);
    }

    private List<HunterMcpMapPoints.Point> paint(HunterMcpMapFrame frame, HunterAtlasRaster raster, HunterMcpMapPoints points) {
        HunterAtlasCanvas canvas = HunterAtlasCanvas.drawingOn(raster, frame.view(), Set.copyOf(HunterMapSelection.get(context.server(), context.dimension())));
        canvas.highways(HIGHWAYS, context.dimension());
        canvas.drawTerrain(context.atlas(), 1);
        raster.endBudget();
        canvas.drawLines(context.atlas(), 1, HunterAtlasCanvas.Layer.PRIMARY);
        HunterSelectionView.View plan = HunterSelectionView.get(context.server());
        if (plan != null) canvas.selectionPlan(plan, context.dimension());
        canvas.glyphs().activity(HunterActivity.current(), context.dimension(), GLYPH_SCALE);
        drawBot(canvas);
        List<HunterMcpMapPoints.Point> listed = points.nearest(frame.covered(), frame.center(), context.request().points());
        listed.forEach(point -> pin(raster, frame, point));
        HunterMcpMapScaleBar.draw(raster, HunterMcpMapScaleBar.choose(frame.scale()), frame.height());
        return listed;
    }

    private void drawBot(HunterAtlasCanvas canvas) {
        if (bot.projected()) canvas.glyphs().projectedPlayer(bot.position());
        else canvas.glyphs().player(bot.position(), Math.toRadians(bot.yaw() + YAW_TO_MAP_DEGREES), GLYPH_SCALE);
    }

    private static void pin(HunterAtlasRaster raster, HunterMcpMapFrame frame, HunterMcpMapPoints.Point point) {
        HunterGroundPoint at = frame.pixel(point.x(), point.z());
        int x = (int) Math.round(at.x()), y = (int) Math.round(at.z());
        raster.box(x - PIN_HALF - 1, y - PIN_HALF - 1, x + PIN_HALF + 2, y + PIN_HALF + 2, HunterMapTheme.LABEL_DARK);
        raster.box(x - PIN_HALF, y - PIN_HALF, x + PIN_HALF + 1, y + PIN_HALF + 1, point.mark().color());
        tag(raster, x + TAG_OFFSET, y, Integer.toString(point.number()));
    }

    private static void tag(HunterAtlasRaster raster, int left, int middle, String label) {
        int top = middle - raster.textHeight() / 2 - TAG_PADDING;
        raster.box(left, top, left + raster.textWidth(label) + 2 * TAG_PADDING, top + raster.textHeight() + 2 * TAG_PADDING, HunterMapTheme.TOOLTIP_BACKGROUND);
        raster.text(left + TAG_PADDING, top + TAG_PADDING, label, HunterMapTheme.TEXT);
    }
}
