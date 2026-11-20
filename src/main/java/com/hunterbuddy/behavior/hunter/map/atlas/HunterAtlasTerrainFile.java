package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

final class HunterAtlasTerrainFile {
    private static final int MAGIC = 0x48435431;
    private static final int VERSION = 1;
    private static final int MAGIC_AGES = 0x48435432;
    private final Path path;
    private final Path resetMarker;
    private final Path agesPath;
    private boolean writable;
    private boolean agesWritable;

    HunterAtlasTerrainFile(Path atlas) {
        path = atlas.resolveSibling(atlas.getFileName() + ".cells-v1");
        resetMarker = path.resolveSibling(path.getFileName() + ".reset");
        agesPath = atlas.resolveSibling(atlas.getFileName() + ".cells-v2");
    }

    Map<Long, byte[]> loadAges() {
        Map<Long, byte[]> tiles = new HashMap<>();
        agesWritable = !Files.exists(agesPath);
        if (agesWritable) return tiles;
        boolean intact = false;
        try (DataInputStream input = new DataInputStream(Files.newInputStream(agesPath))) {
            if (input.readInt() != MAGIC_AGES || input.readInt() != VERSION) return tiles;
            intact = true;
            while (intact && input.available() > 0) {
                long key = input.readLong();
                byte[] ages = input.readNBytes(HunterRegion.CHUNKS * HunterRegion.CHUNKS);
                CRC32 checksum = new CRC32();
                checksum.update(ages);
                intact = ages.length == HunterRegion.CHUNKS * HunterRegion.CHUNKS && input.readInt() == (int) checksum.getValue() && valid(ages);
                if (intact) tiles.put(key, ages);
            }
        } catch (IOException | RuntimeException ex) { intact = false; }
        agesWritable = intact || rewriteAges(tiles);
        return tiles;
    }

    private boolean rewriteAges(Map<Long, byte[]> tiles) {
        Path temporary = agesPath.resolveSibling(agesPath.getFileName() + ".tmp");
        try {
            try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(temporary, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE))) {
                output.writeInt(MAGIC_AGES);
                output.writeInt(VERSION);
                for (Map.Entry<Long, byte[]> tile : tiles.entrySet()) writeAges(output, tile.getKey(), tile.getValue());
            }
            Files.move(temporary, agesPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException | RuntimeException ex) {
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            return false;
        }
    }

    private static void writeAges(DataOutputStream output, long key, byte[] ages) throws IOException {
        output.writeLong(key);
        output.write(ages);
        CRC32 checksum = new CRC32();
        checksum.update(ages);
        output.writeInt((int) checksum.getValue());
    }

    private static boolean valid(byte[] ages) {
        for (byte age : ages) if (age < 0 || age > HunterAtlasTerrainTile.AGE_FRESH) return false;
        return true;
    }

    private static boolean any(byte[] ages) {
        for (byte age : ages) if (age != 0) return true;
        return false;
    }

    void saveAges(long key, byte[] ages) {
        if (!agesWritable || !any(ages)) return;
        try {
            Files.createDirectories(agesPath.getParent());
            boolean header = !Files.exists(agesPath);
            try (DataOutputStream output = new DataOutputStream(Files.newOutputStream(agesPath, StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
                if (header) { output.writeInt(MAGIC_AGES); output.writeInt(VERSION); }
                writeAges(output, key, ages);
            }
        } catch (IOException ex) { agesWritable = false; }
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
        Files.deleteIfExists(agesPath);
        writable = true;
        agesWritable = true;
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
