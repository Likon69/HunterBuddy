package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.mcp.hunter.McpCompass;
import java.time.Instant;

final class HunterMcpMapAnswer {
    private static final double MILLI = 1e6;
    private static final double THOUSAND = 1000.0;
    private static final double TENTH = 10.0;
    private static final double FULL_TURN = 360.0;
    private static final double EAST_TO_NORTH_DEGREES = 90;
    private final HunterMcpMapContext context;

    HunterMcpMapAnswer(HunterMcpMapContext context) { this.context = context; }

    JsonObject of(HunterMcpMapImage.Drawn drawn, HunterMcpMapImage.Timing timing) {
        JsonObject answer = new JsonObject();
        header(answer, drawn, timing);
        geometry(answer, drawn);
        bot(answer, drawn);
        orders(answer);
        answer.add("legend", HunterMcpMapLegend.entries());
        answer.add("points", drawn.points().json(drawn.listed(), context.ids(), context.scope()));
        answer.addProperty("morePoints", drawn.points().more());
        return answer;
    }

    private void header(JsonObject answer, HunterMcpMapImage.Drawn drawn, HunterMcpMapImage.Timing timing) {
        answer.addProperty("dimension", context.dimension().name());
        answer.addProperty("renderedAt", Instant.now().toString());
        answer.addProperty("width", drawn.frame().width());
        answer.addProperty("height", drawn.frame().height());
        answer.addProperty("north", "up");
        answer.addProperty("loading", timing.pending() > 0);
        answer.addProperty("pendingTiles", timing.pending());
        answer.addProperty("truncated", drawn.raster().truncated());
        JsonObject milliseconds = new JsonObject();
        milliseconds.addProperty("request", tenths(timing.requestNanos() / MILLI));
        milliseconds.addProperty("draw", tenths(timing.drawNanos() / MILLI));
        answer.add("ms", milliseconds);
    }

    private void geometry(JsonObject answer, HunterMcpMapImage.Drawn drawn) {
        HunterMcpMapFrame frame = drawn.frame();
        HunterAtlasData.Bounds area = frame.covered();
        answer.addProperty("pixelsPerChunk", Math.round(frame.scale() * THOUSAND) / THOUSAND);
        answer.addProperty("chunksPerPixel", Math.round(THOUSAND / frame.scale()) / THOUSAND);
        if (context.request().radius().isPresent()) answer.addProperty("radiusChunks", context.request().radius().getAsInt());
        else answer.addProperty("radiusChunks", "all");
        answer.add("areaMin", chunk(area.minX(), area.minZ()));
        answer.add("areaMax", chunk(area.maxX(), area.maxZ()));
        answer.add("center", chunk(frame.center().x(), frame.center().z()));
        HunterMcpMapScaleBar.Bar bar = HunterMcpMapScaleBar.choose(frame.scale());
        JsonObject scale = new JsonObject();
        scale.addProperty("chunks", bar.chunks());
        scale.addProperty("pixels", bar.pixels());
        scale.addProperty("corner", "bottom-left");
        answer.add("scaleBar", scale);
    }

    private void bot(JsonObject answer, HunterMcpMapImage.Drawn drawn) {
        HunterMcpMapImage.Bot bot = drawn.bot();
        HunterGroundPoint pixel = drawn.frame().pixel(bot.position().x(), bot.position().z());
        JsonObject item = new JsonObject();
        item.addProperty("pixelX", Math.round(pixel.x()));
        item.addProperty("pixelY", Math.round(pixel.z()));
        item.addProperty("facing", McpCompass.heading(bot.yaw()));
        item.addProperty("projected", bot.projected());
        item.add("position", chunk(bot.position().x(), bot.position().z()));
        answer.add("bot", item);
    }

    private void orders(JsonObject answer) {
        String name = context.dimension().name();
        answer.addProperty("order", context.coords().text(HunterMcpBridge.orderText(), name));
        answer.addProperty("selectedBranches", com.hunterbuddy.behavior.hunter.map.screen.HunterMapSelection.get(context.server(), context.dimension()).size());
        HunterSelectionView.View plan = HunterSelectionView.get(context.server());
        if (plan != null && plan.text() != null) answer.addProperty("plan", context.coords().text(plan.text(), name));
        if (context.atlas().followed() != null) answer.add("followed", followed());
        HunterActivity activity = HunterActivity.current();
        if (activity.goal() != null && activity.dimension() == context.dimension()) answer.add("goal", chunk(activity.goal().x(), activity.goal().z()));
    }

    private JsonObject followed() {
        JsonObject item = new JsonObject();
        item.addProperty("branch", context.ids().encode(context.scope(), context.atlas().followed()));
        double heading = context.grid() == null ? Double.NaN : context.grid().trailMap().settledHeading();
        if (Double.isFinite(heading)) item.addProperty("bearingDegrees", Math.round((Math.toDegrees(heading) + EAST_TO_NORTH_DEGREES + FULL_TURN) % FULL_TURN));
        return item;
    }

    private JsonObject chunk(double x, double z) { return context.coords().chunk(context.dimension().key(), x, z); }

    private static double tenths(double value) { return Math.round(value * TENTH) / TENTH; }
}
