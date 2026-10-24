package com.hunterbuddy.behavior.hunter;

import java.nio.file.Path;
import xaero.map.MapProcessor;
import xaero.map.WorldMap;
import xaero.map.WorldMapSession;

record HunterXaeroWindow(Path folder, int chunks, int busyMillis) {
    static HunterXaeroWindow locate(int chunks, int busyMillis) {
        return new HunterXaeroWindow(worldFolder(), chunks, busyMillis);
    }

    private static Path worldFolder() {
        WorldMapSession session = WorldMapSession.getCurrentSession();
        MapProcessor processor = session == null ? null : session.getMapProcessor();
        String worldId = processor == null ? null : processor.getCurrentWorldId();
        return worldId == null || WorldMap.saveFolder == null ? null : WorldMap.saveFolder.toPath().resolve(worldId);
    }
}
