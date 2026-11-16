package com.hunterbuddy.behavior.hunter;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

final class HunterAtlasTerrainFile {
    private static final int MAGIC = 0x48435431;
    private static final int VERSION = 1;
    private final Path path;
    private final Path resetMarker;
    private boolean writable;

    HunterAtlasTerrainFile(Path atlas) {
        path = atlas.resolveSibling(atlas.getFileName() + ".cells-v1");
        resetMarker = path.resolveSibling(path.getFileName() + ".reset");
    }

    Map<Long, byte[]> load() throws IOException {
        Map<Long, byte[]> tiles = new HashMap<>();
        if (Files.exists(path)) {
            try (DataInputStream input = new DataInputStream(Files.newInputStream(path))) {
                if (input.readInt() != MAGIC || input.readInt() != VERSION) throw new IOException("Unsupported terrain cache; original file preserved");
                while (input.available() > 0) {
                    long key = input.readLong();
                    byte[] cells = input.readNBytes(HunterRegion.CHUNKS * HunterRegion.CHUNKS);
                    if (cells.length != HunterRegion.CHUNKS * HunterRegion.CHUNKS) throw new EOFException("Incomplete terrain tile");
                    CRC32 checksum = new CRC32();
                    checksum.update(cells);
                    if (input.readInt() != (int) checksum.getValue()) throw new IOException("Invalid terrain tile checksum");
                    for (byte cell : cells) if (cell < 0 || cell > HunterAtlasTerrainTile.FLOWN) throw new IOException("Invalid terrain cell");
                    tiles.put(key, cells);
                }
            }
        }
        writable = true;
        return tiles;
    }

    boolean importsAllowed() { return !Files.exists(resetMarker); }

    void clear() throws IOException {
        writable = false;
        Files.createDirectories(path.getParent());
        try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(path,
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE))) {
            output.writeInt(MAGIC);
            output.writeInt(VERSION);
        }
        Files.write(resetMarker, new byte[0], StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        writable = true;
    }

    void save(long key, byte[] cells) throws IOException {
        if (!writable) return;
        Files.createDirectories(path.getParent());
        boolean header = !Files.exists(path);
        try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(path, StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
            if (header) { output.writeInt(MAGIC); output.writeInt(VERSION); }
            output.writeLong(key);
            output.write(cells);
            CRC32 checksum = new CRC32();
            checksum.update(cells);
            output.writeInt((int) checksum.getValue());
        } catch (IOException ex) {
            writable = false;
            throw ex;
        }
    }
}
