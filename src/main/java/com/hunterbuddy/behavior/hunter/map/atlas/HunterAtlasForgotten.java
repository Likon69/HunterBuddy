package com.hunterbuddy.behavior.hunter.map.atlas;

import com.google.gson.Gson;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

final class HunterAtlasForgotten {
    private static final int REACH = 1;
    private final Gson gson = new Gson();
    private final Path path;
    private final Set<Long> cells = new HashSet<>();

    HunterAtlasForgotten(Path atlas) {
        path = atlas.resolveSibling(atlas.getFileName() + ".forgotten");
        read();
    }

    boolean hides(HunterAtlasData.Mark mark) {
        return mark.marker() != HunterAtlasData.Marker.BOT_PORTAL && mark.marker() != HunterAtlasData.Marker.USER_PORTAL && cells.contains(mark.cell());
    }

    void add(Collection<Long> centers) {
        for (long center : centers) {
            for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) cells.add(HunterCell.key(HunterCell.x(center) + dx, HunterCell.z(center) + dz));
        }
        write();
    }

    void clear() {
        if (cells.isEmpty()) return;
        cells.clear();
        write();
    }

    private void read() {
        if (!Files.exists(path)) return;
        try {
            long[] saved = gson.fromJson(new String(Files.readAllBytes(path), StandardCharsets.UTF_8), long[].class);
            if (saved != null) for (long cell : saved) cells.add(cell);
        } catch (IOException | RuntimeException ex) { cells.clear(); }
    }

    private void write() {
        try {
            Files.createDirectories(path.getParent());
            Files.write(path, gson.toJson(cells.stream().mapToLong(Long::longValue).toArray()).getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) { HunterBuddyAddon.LOG.info("HunterBot MAP_FORGET state=save-failed reason=" + ex.getMessage()); }
    }
}
