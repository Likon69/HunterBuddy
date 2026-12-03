package com.hunterbuddy.behavior.hunter.route.selection;

import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterLineBit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongFunction;

public final class HunterSelectionBits {
    private HunterSelectionBits() {}

    public static Map<String, List<HunterLineBit>> read(Path directory, Set<String> ids, Gson gson, Consumer<String> log) {
        return read(directory, ids, gson, log, ignored -> {});
    }

    public static Map<String, List<HunterLineBit>> read(Path directory, Set<String> ids, Gson gson, Consumer<String> log, IntConsumer fileRead) {
        Map<String, List<HunterLineBit>> found = new HashMap<>();
        if (!Files.isDirectory(directory)) return Map.of();
        try (var files = Files.list(directory)) {
            var iterator = files.filter(path -> path.getFileName().toString().endsWith(".json")).iterator();
            while (iterator.hasNext()) readFile(iterator.next(), ids, gson, log, fileRead, found);
        } catch (IOException ex) { throw new IllegalStateException("Cannot read selected branch bits", ex); }
        return Map.copyOf(found);
    }

    public static Map<String, List<HunterLineBit>> readRegions(LongFunction<Path> regionFile, Set<Long> regions, Set<String> ids, Gson gson, Consumer<String> log, IntConsumer fileRead) {
        Map<String, List<HunterLineBit>> found = new HashMap<>();
        for (long region : regions) {
            Path file = regionFile.apply(region);
            if (!Files.isRegularFile(file)) {
                log.accept("HunterBot SELECTION_BITS_REGION_MISSING key=" + HunterCell.x(region) + "," + HunterCell.z(region));
                continue;
            }
            readFile(file, ids, gson, log, fileRead, found);
        }
        return Map.copyOf(found);
    }

    private static void readFile(Path file, Set<String> ids, Gson gson, Consumer<String> log, IntConsumer fileRead, Map<String, List<HunterLineBit>> found) {
        fileRead.accept(1);
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(file))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (!reader.nextName().equals("trailMap") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
                readTrailMap(reader, ids, gson, found);
            }
            reader.endObject();
        } catch (IOException | RuntimeException ex) { log.accept("HunterBot SELECTION_BITS_UNREADABLE file=" + file.getFileName() + " reason=" + ex.getMessage()); }
    }

    private static void readTrailMap(JsonReader reader, Set<String> ids, Gson gson, Map<String, List<HunterLineBit>> found) throws IOException {
        reader.beginObject();
        while (reader.hasNext()) {
            if (!reader.nextName().equals("bits") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
            readSelectedBits(reader, ids, gson, found);
        }
        reader.endObject();
    }

    private static void readSelectedBits(JsonReader reader, Set<String> ids, Gson gson, Map<String, List<HunterLineBit>> found) throws IOException {
        reader.beginArray();
        while (reader.hasNext()) {
            HunterLineBit bit = gson.fromJson(reader, HunterLineBit.class);
            boolean selected = bit != null && ids.contains(bit.branch()) && bit.path().size() >= 2;
            if (selected) found.computeIfAbsent(bit.branch(), id -> new ArrayList<>()).add(bit);
        }
        reader.endArray();
    }

}
