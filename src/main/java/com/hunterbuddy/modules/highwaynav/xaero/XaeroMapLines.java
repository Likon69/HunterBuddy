package com.hunterbuddy.modules.highwaynav.xaero;

import java.util.List;
import xaeroplus.Globals;
import xaeroplus.feature.render.DrawFeatureFactory;
import xaeroplus.feature.render.line.Line;

public final class XaeroMapLines {
    private static final String KEY = "Path";
    private static final int COLOR = 0xFF00AAFF;
    private static final float WIDTH = 1.0f;
    private static final int PRIORITY = 50;

    public void draw(List<MapLine> lines) {
        if (!XaeroMods.xaeroPlusLoaded()) return;
        List<Line> drawn = lines.stream().map(line -> new Line(line.x1(), line.z1(), line.x2(), line.z2())).toList();
        Globals.drawManager.registry().unregister(KEY);
        Globals.drawManager.registry().register(DrawFeatureFactory.lines(KEY, (chunkX, chunkZ, zoom, dimension) -> drawn, () -> COLOR, () -> WIDTH, PRIORITY));
    }

    public void clear() {
        if (!XaeroMods.xaeroPlusLoaded()) return;
        try {
            Globals.drawManager.registry().unregister(KEY);
        } catch (RuntimeException alreadyClear) {
            return;
        }
    }
}
