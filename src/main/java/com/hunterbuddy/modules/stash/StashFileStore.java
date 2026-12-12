package com.hunterbuddy.modules.stash;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.modules.StashFinder.StashChunk;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.Utils;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StashFileStore {
    private static final String FOLDER_NAME = "stashes";
    private static final String FILE_NAME = "stashes.json";
    private static final String LEGACY_FILE_NAME = "stashes-mlep.json";
    private static final String TEMP_SUFFIX = ".tmp";

    private final Set<Path> blocked = new HashSet<>();
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "StashFinder-io");
        thread.setDaemon(true);
        return thread;
    });

    public List<StashChunk> read() {
        return read(file());
    }

    private synchronized List<StashChunk> read(Path target) {
        Path file = readableFile(target);
        if (Files.notExists(file)) {
            blocked.remove(target);
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            List<StashChunk> loaded = gson.fromJson(reader, new TypeToken<List<StashChunk>>() { }.getType());
            if (loaded == null) throw new IOException("Missing stash list");
            return restoreCoordinates(loaded);
        } catch (IOException | RuntimeException failure) {
            HunterBuddyAddon.LOG.error("Error reading stash list {}", file, failure);
            Path backup = file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis() + "-" + UUID.randomUUID());
            try {
                Files.move(file, backup);
                blocked.remove(target);
                HunterBuddyAddon.LOG.warn("Moved unreadable stash list to {}", backup);
            } catch (IOException | RuntimeException preserve) {
                blocked.add(target);
                HunterBuddyAddon.LOG.error("Cannot preserve stash list {}, writes blocked", file, preserve);
            }
            return null;
        }
    }

    public void writeComplete(List<StashChunk> snapshot) {
        Path target = file();
        ioExecutor.execute(() -> write(target, snapshot));
    }

    public void writeMergedWithDisk(List<StashChunk> snapshot) {
        Path target = file();
        ioExecutor.execute(() -> {
            List<StashChunk> disk = read(target);
            write(target, disk == null ? snapshot : mergeByPosition(disk, snapshot));
        });
    }

    public static List<StashChunk> mergeByPosition(List<StashChunk> base, List<StashChunk> winners) {
        Map<StashChunk, StashChunk> merged = new LinkedHashMap<>();
        for (StashChunk chunk : base) merged.put(chunk, chunk);
        for (StashChunk chunk : winners) merged.put(chunk, chunk);
        return new ArrayList<>(merged.values());
    }

    private synchronized void write(Path file, List<StashChunk> chunks) {
        if (blocked.contains(file)) return;
        Path temporary = file.resolveSibling(file.getFileName() + TEMP_SUFFIX);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                gson.toJson(chunks, writer);
            }
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            HunterBuddyAddon.LOG.error("Error saving stash list", failure);
        }
    }

    private static synchronized Path readableFile(Path file) {
        Path legacy = file.resolveSibling(LEGACY_FILE_NAME);
        if (Files.exists(file) || !Files.exists(legacy)) return file;
        try {
            Files.move(legacy, file);
            return file;
        } catch (IOException failure) {
            HunterBuddyAddon.LOG.error("Error migrating stash list", failure);
            return legacy;
        }
    }

    private static List<StashChunk> restoreCoordinates(List<StashChunk> loaded) {
        loaded.forEach(StashChunk::calculatePos);
        return new ArrayList<>(loaded);
    }

    private static Path file() {
        return MeteorClient.FOLDER.toPath().resolve(FOLDER_NAME).resolve(Utils.getFileWorldName()).resolve(FILE_NAME);
    }
}
