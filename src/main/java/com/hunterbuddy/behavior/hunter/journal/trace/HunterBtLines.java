package com.hunterbuddy.behavior.hunter.journal.trace;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class HunterBtLines implements Consumer<String> {
    private static final String PREFIX = "[bt] ";
    private static final String SURROGATE = "HunterBot BT_";
    private static final String SUMMARY = "HunterBot REPEATED_BT_";
    private static final Pattern FIELDS = Pattern.compile("^\\[bt\\] tick=\\S+ nowMs=\\S+ (hook=.*? owner=.*? path=.*?) kind=(\\w+) (code=.*)$");
    private static volatile HunterBtLines active;

    private final Consumer<String> sink;
    private final BooleanSupplier hunterSelected;
    private final HunterRepeatedLines repeated;

    public HunterBtLines(Consumer<String> sink, BooleanSupplier hunterSelected) {
        this(sink, hunterSelected, new HunterRepeatedLines(System::currentTimeMillis));
        active = this;
    }

    HunterBtLines(Consumer<String> sink, BooleanSupplier hunterSelected, HunterRepeatedLines repeated) {
        this.sink = sink;
        this.hunterSelected = hunterSelected;
        this.repeated = repeated;
    }

    public static void flushPending() {
        HunterBtLines current = active;
        if (current != null) current.flush();
    }

    @Override
    public void accept(String line) {
        if (!hunterSelected.getAsBoolean()) {
            sink.accept(line);
            return;
        }
        Matcher fields = FIELDS.matcher(line);
        if (!line.startsWith(PREFIX) || !fields.matches() || !HunterRepeatedLines.repeatable(SURROGATE + fields.group(2))) {
            sink.accept(line);
            return;
        }
        HunterRepeatedLines.Verdict verdict = repeated.admit(SURROGATE + fields.group(2) + " " + fields.group(1) + " " + fields.group(3));
        write(verdict.summaries());
        if (verdict.write()) sink.accept(line);
    }

    public void flush() { write(repeated.flush()); }

    private void write(List<String> summaries) {
        for (String summary : summaries) sink.accept(PREFIX + "REPEATED kind=" + summary.substring(SUMMARY.length()));
    }
}
