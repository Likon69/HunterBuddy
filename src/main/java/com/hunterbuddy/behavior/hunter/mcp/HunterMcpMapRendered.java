package com.hunterbuddy.behavior.hunter.mcp;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPng;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasRaster;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

public final class HunterMcpMapRendered {
    private static final double MILLI = 1e6;
    private static final double TENTH = 10.0;
    private final HunterDimension dimension;
    private final HunterAtlasRaster raster;
    private final JsonObject answer;

    HunterMcpMapRendered(HunterDimension dimension, HunterAtlasRaster raster, JsonObject answer) {
        this.dimension = dimension;
        this.raster = raster;
        this.answer = answer;
    }

    public JsonObject write(Path runDirectory) throws IOException {
        Path file = runDirectory.resolve("screenshots").resolve("hunterbot-map").resolve(dimension.name().toLowerCase(Locale.ROOT) + ".png");
        long started = System.nanoTime();
        HunterAtlasPng.write(raster, file);
        JsonObject milliseconds = answer.getAsJsonObject("ms");
        milliseconds.addProperty("png", Math.round((System.nanoTime() - started) / MILLI * TENTH) / TENTH);
        answer.addProperty("path", file.toAbsolutePath().toString());
        HunterMcpBridge.testMark("MAP_IMAGE dimension=" + dimension.name() + " size=" + raster.width() + "x" + raster.height() + " ms=" + milliseconds
            + " truncated=" + raster.truncated() + " loading=" + answer.get("loading") + " points=" + answer.getAsJsonArray("points").size());
        return answer;
    }
}
