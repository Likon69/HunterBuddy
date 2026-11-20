package com.hunterbuddy.behavior.hunter.journal.activity;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

public final class HunterJournalEntry {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final String PREFIX = "HunterBot ";
    private static final int LIMIT = 400;

    private final String time;
    private final HunterJournalTab tab;
    private final String text;
    private String fitted = "";
    private int fittedFor = -1;

    private HunterJournalEntry(String time, HunterJournalTab tab, String text) {
        this.time = time;
        this.tab = tab;
        this.text = text;
    }

    static HunterJournalEntry of(String line) {
        String text = SPACES.matcher(line.startsWith(PREFIX) ? line.substring(PREFIX.length()) : line).replaceAll(" ").strip();
        if (text.isEmpty()) return null;
        if (text.length() > LIMIT) text = text.substring(0, LIMIT) + "...";
        return new HunterJournalEntry(TIME.format(LocalTime.now()), HunterJournalTab.of(text), text);
    }

    public String time() { return time; }
    public HunterJournalTab tab() { return tab; }
    public String text() { return text; }

    public String fitted(int generation, UnaryOperator<String> fit) {
        if (fittedFor != generation) {
            fitted = fit.apply(text);
            fittedFor = generation;
        }
        return fitted;
    }
}
