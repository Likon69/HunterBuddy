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

public final class HunterSelectionBranches {
    private HunterSelectionBranches() {}

    public static Map<String, HunterTrailMap.Branch> read(Path directory, Set<String> ids, Gson gson, Consumer<String> log) {
        Map<String, HunterTrailMap.Branch> found = new HashMap<>();
        if (!Files.isDirectory(directory)) return Map.of();
        try (var files = Files.list(directory)) {
            var iterator = files.filter(path -> path.getFileName().toString().endsWith(".json")).iterator();
            while (iterator.hasNext() && found.size() < ids.size()) {
                Path file = iterator.next();
                try (JsonReader reader = new JsonReader(Files.newBufferedReader(file))) {
                    reader.beginObject();
                    while (reader.hasNext()) {
                        if (!reader.nextName().equals("trailMap") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
                        reader.beginObject();
                        while (reader.hasNext()) {
                            if (!reader.nextName().equals("branches") || reader.peek() == JsonToken.NULL) { reader.skipValue(); continue; }
                            reader.beginArray();
                            while (reader.hasNext()) {
                                HunterTrailMap.Branch branch = gson.fromJson(reader, HunterTrailMap.Branch.class);
                                if (branch != null && ids.contains(branch.id()) && branch.line().size() >= 2) found.put(branch.id(), branch);
                            }
                            reader.endArray();
                        }
                        reader.endObject();
                    }
                    reader.endObject();
                } catch (IOException | RuntimeException ex) { log.accept("HunterBot SELECTION_METADATA_UNREADABLE file=" + file.getFileName() + " reason=" + ex.getMessage()); }
            }
        } catch (IOException ex) { throw new IllegalStateException("Cannot read selected branch metadata", ex); }
        return Map.copyOf(found);
    }
}
