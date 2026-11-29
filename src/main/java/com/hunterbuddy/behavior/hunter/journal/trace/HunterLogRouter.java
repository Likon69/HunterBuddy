package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class HunterLogRouter {
    private final Consumer<String> game;
    private final Consumer<String> traceFiles;
    private final BooleanSupplier diagnostics;

    public HunterLogRouter(Consumer<String> game, Consumer<String> traceFiles, BooleanSupplier diagnostics) {
        this.game = game;
        this.traceFiles = traceFiles;
        this.diagnostics = diagnostics;
    }

    public void write(String line) {
        if (diagnostics.getAsBoolean() && HunterDiagnosticLines.is(line)) traceFiles.accept(line);
        else game.accept(line);
    }
}
