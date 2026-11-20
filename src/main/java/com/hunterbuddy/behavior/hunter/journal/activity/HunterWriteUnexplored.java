package com.hunterbuddy.behavior.hunter.journal.activity;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterExit;
import com.hunterbuddy.behavior.hunter.trail.exits.HunterUnlinkedTrails;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import meteordevelopment.meteorclient.MeteorClient;

public final class HunterWriteUnexplored extends Action {
    private static final String HEADER = "kind;id;dimension;attach_x;attach_z;entry_x;entry_z;chunk_cells\n";
    private static final int CHUNK_BLOCKS = 16;
    private static final int CHUNK_CENTER = 8;
    private static final String SEPARATOR = ";";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final HunterRoute route;
    private boolean written;

    public HunterWriteUnexplored(HunterRoute route) {
        super("write-unexplored");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (!written) {
                written = true;
                write();
            }
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (IOException | RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void write() throws IOException {
        List<HunterExit> open = route.pilot().exitState().stream().filter(HunterExit::open).toList();
        List<HunterUnlinkedTrails.Trail> unlinked = unlinked();
        Path file = unexploredFile();
        Files.writeString(file, HEADER + rows(open, unlinked));
        route.runtime().log("UNEXPLORED_FILE path=" + file + " exits=" + open.size() + " unlinked=" + unlinked.size());
    }

    private Path unexploredFile() throws IOException {
        Path file = MeteorClient.FOLDER.toPath().resolve("hunterbuddy").resolve(fileName());
        Files.createDirectories(file.getParent());
        return file;
    }

    private List<HunterUnlinkedTrails.Trail> unlinked() {
        HunterGrid grid = route.runtime().regions().grid();
        return grid == null ? List.of() : HunterUnlinkedTrails.find(grid.trailMap());
    }

    private String rows(List<HunterExit> open, List<HunterUnlinkedTrails.Trail> unlinked) {
        StringBuilder text = new StringBuilder();
        open.forEach(exit -> text.append(row(exit)));
        unlinked.forEach(trail -> text.append(row(trail)));
        return text.toString();
    }

    private String row(HunterUnlinkedTrails.Trail trail) {
        return line("UNLINKED_TRAIL", trail.id(), route.session().dimension(), trail.first(), trail.last(), trail.chunkCells());
    }

    private String fileName() {
        String server = route.runtime().world().server().replaceAll("[^A-Za-z0-9.-]", "_");
        return "hunter-unexplored-" + server + "-" + LocalDateTime.now().format(STAMP) + ".csv";
    }

    private static String row(HunterExit exit) {
        return line("EXIT", exit.id(), exit.dimension(), exit.attach(), exit.entry(), exit.cells().size());
    }

    private static String line(String kind, String id, HunterDimension dimension, long from, long to, int chunkCells) {
        return String.join(SEPARATOR, kind, id, String.valueOf(dimension), String.valueOf(block(HunterCell.x(from))), String.valueOf(block(HunterCell.z(from))),
            String.valueOf(block(HunterCell.x(to))), String.valueOf(block(HunterCell.z(to))), String.valueOf(chunkCells)) + "\n";
    }

    private static int block(int chunk) { return chunk * CHUNK_BLOCKS + CHUNK_CENTER; }
}
