package com.hunterbuddy.behavior.hunter.perception.chunks;

import com.hunterbuddy.behavior.hunter.search.HunterGroupCandidates;
import com.hunterbuddy.behavior.hunter.search.HunterGroupQuery;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopology;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.rfresh.sqlite.SQLiteConfig;

public final class HunterXaeroTrailWindow {
    private static final String URL_PREFIX = "jdbc:rfresh_sqlite:";
    private static final String OLD_DATABASE = "XaeroPlusOldChunks.db";
    private static final String STORED_DATABASE = "XaeroPlusPaletteNewChunksInverse.db";
    private static final String FRESH_DATABASE = "XaeroPlusPaletteNewChunks.db";

    private static final ExecutorService READER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-xaero");
        thread.setDaemon(true);
        return thread;
    });

    static final class Unavailable extends Exception {
        Unavailable(String reason) { super(reason); }

        Unavailable(String reason, Throwable cause) { super(reason, cause); }
    }

    private final HunterXaeroWindow window;

    private HunterXaeroTrailWindow(HunterXaeroWindow window) {
        this.window = window;
    }

    public static CompletableFuture<HunterGroupCandidates> fromGameMap(HunterGroupQuery query) {
        try {
            return candidates(query, HunterXaeroWindow.locate());
        } catch (RuntimeException | LinkageError ex) {
            return CompletableFuture.completedFuture(HunterGroupCandidates.EMPTY.withXaeroUnavailable(ex.getClass().getSimpleName() + ":" + ex.getMessage()));
        }
    }

    static CompletableFuture<HunterGroupCandidates> candidates(HunterGroupQuery query, HunterXaeroWindow window) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new HunterXaeroTrailWindow(window).read(query);
            } catch (Unavailable ex) {
                return HunterGroupCandidates.EMPTY.withXaeroUnavailable(ex.getMessage());
            } catch (RuntimeException ex) {
                return HunterGroupCandidates.EMPTY.withXaeroUnavailable(ex.getClass().getSimpleName() + ":" + ex.getMessage());
            }
        }, READER);
    }

    HunterGroupCandidates read(HunterGroupQuery query) throws Unavailable {
        long started = System.nanoTime();
        Map<Long, HunterCell> cells = cells(query);
        List<HunterSegment> segments = new HunterTopology().analyze(query.dimension(), cells, query.chunkX(), query.chunkZ(), query.vd(),
            query.tuning(), System.currentTimeMillis()).segments();
        HunterXaeroRead measured = new HunterXaeroRead((System.nanoTime() - started) / 1_000_000, cells.size(), segments.size());
        return new HunterGroupCandidates(segments, Set.of(), Set.of(), null, measured);
    }

    private Map<Long, HunterCell> cells(HunterGroupQuery query) throws Unavailable {
        if (window.folder() == null) throw new Unavailable("no-world-map-folder");
        Path old = window.folder().resolve(OLD_DATABASE);
        Path stored = window.folder().resolve(STORED_DATABASE);
        if (!Files.isRegularFile(old) && !Files.isRegularFile(stored)) throw new Unavailable("no-database-file folder=" + window.folder());
        Map<Long, HunterCell> cells = new HashMap<>();
        try {
            read(old, ChunkEra.OLD_112, query, cells);
            read(stored, ChunkEra.MODERN_STORED, query, cells);
            read(window.folder().resolve(FRESH_DATABASE), ChunkEra.MODERN_FRESH_OTHER, query, cells);
        } catch (SQLException | LinkageError ex) {
            throw new Unavailable(ex.getClass().getSimpleName() + ":" + ex.getMessage(), ex);
        }
        return cells;
    }

    private void read(Path database, ChunkEra era, HunterGroupQuery query, Map<Long, HunterCell> cells) throws SQLException {
        if (!Files.isRegularFile(database)) return;
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);
        config.setBusyTimeout(query.xaeroBusyMillis());
        String sql = "SELECT x, z FROM \"" + query.dimension().key() + "\" WHERE x BETWEEN ? AND ? AND z BETWEEN ? AND ?";
        try (Connection connection = config.createConnection(URL_PREFIX + database); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, query.chunkX() - query.xaeroChunks());
            statement.setInt(2, query.chunkX() + query.xaeroChunks());
            statement.setInt(3, query.chunkZ() - query.xaeroChunks());
            statement.setInt(4, query.chunkZ() + query.xaeroChunks());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    int x = rows.getInt(1);
                    int z = rows.getInt(2);
                    cells.putIfAbsent(HunterCell.key(x, z), new HunterCell(x, z, era, 0, 0, PaletteState.UNKNOWN, 0, HunterCell.Arrival.UNKNOWN, 0));
                }
            }
        } catch (SQLException ex) {
            if (!String.valueOf(ex.getMessage()).contains("no such table")) throw ex;
        }
    }
}
