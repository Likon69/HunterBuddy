package com.hunterbuddy.behavior.hunter.route.selection;

import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class HunterSelectionBranches {
    private HunterSelectionBranches() {}

    public static Map<String, HunterTrailMap.Branch> read(Path directory, Set<String> ids, Gson gson, Consumer<String> log) {
        return read(directory, ids, gson, log, ignored -> {});
    }

    public static Map<String, HunterTrailMap.Branch> read(Path directory, Set<String> ids, Gson gson, Consumer<String> log, IntConsumer fileRead) {
        Map<String, HunterTrailMap.Branch> found = new HashMap<>();
        if (!Files.isDirectory(directory)) return Map.of();
        try (var files = Files.list(directory)) {
            var iterator = files.filter(path -> path.getFileName().toString().endsWith(".json")).iterator();
            while (iterator.hasNext() && found.size() < ids.size()) {
                Path file = iterator.next();
                fileRead.accept(1);
                try (JsonReader reader = new JsonReader(Files.newBufferedReader(file))) {
                    reader.beginObject();
                    while (reader.hasNext()) {
                        if (!reader.nextName().equals("trailMap") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
                        readTrailMap(reader, ids, gson, found);
                    }
                    reader.endObject();
                } catch (IOException | RuntimeException ex) { log.accept("HunterBot SELECTION_METADATA_UNREADABLE file=" + file.getFileName() + " reason=" + ex.getMessage()); }
            }
        } catch (IOException ex) { throw new IllegalStateException("Cannot read selected branch metadata", ex); }
        return Map.copyOf(found);
    }

    private static void readTrailMap(JsonReader reader, Set<String> ids, Gson gson, Map<String, HunterTrailMap.Branch> found) throws IOException {
        reader.beginObject();
        while (reader.hasNext()) {
            if (!reader.nextName().equals("branches") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
            readSelectedBranches(reader, ids, gson, found);
        }
        reader.endObject();
    }

    private static void readSelectedBranches(JsonReader reader, Set<String> ids, Gson gson, Map<String, HunterTrailMap.Branch> found) throws IOException {
        reader.beginArray();
        while (reader.hasNext()) {
            HunterTrailMap.Branch branch = gson.fromJson(reader, HunterTrailMap.Branch.class);
            boolean selected = branch != null && ids.contains(branch.id()) && branch.line().size() >= 2;
            if (selected) found.put(branch.id(), branch);
        }
        reader.endArray();
    }

}
