package com.hunterbuddy.behavior.bot;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public final class CoordinateCensor {
    private static final Pattern COMMAS = Pattern.compile("(?<![\\d.])-?\\d{3,}(?:\\.\\d+)?(?:\\s*,\\s*-?\\d+(?:\\.\\d+)?){1,2}");
    private static final Pattern UNDERSCORES = Pattern.compile("-?\\d{3,}_-?\\d{3,}");
    private static final Pattern CHUNKS = Pattern.compile("(?::-?\\d{4,}){2}");
    private static final Pattern PACKED = Pattern.compile("\\b(returnTo|key|cell|lastKnown)=-?\\d{6,}");
    private static BooleanSupplier enabledSource;
    private static Consumer<Boolean> enabledSink;

    private CoordinateCensor() {}

    public static void source(BooleanSupplier enabled) {
        enabledSource = enabled;
    }

    public static void sink(Consumer<Boolean> enabled) {
        enabledSink = enabled;
    }

    public static void toggle() {
        if (enabledSink != null) enabledSink.accept(!active());
    }

    public static boolean active() {
        return enabledSource != null && enabledSource.getAsBoolean();
    }

    public static String apply(String text) {
        if (enabledSource == null || !enabledSource.getAsBoolean()) return text;
        String result = COMMAS.matcher(text).replaceAll("***");
        result = UNDERSCORES.matcher(result).replaceAll("***");
        result = CHUNKS.matcher(result).replaceAll(":***");
        return PACKED.matcher(result).replaceAll("$1=***");
    }
}
