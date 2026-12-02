package com.hunterbuddy.behavior.hunter.map.controls;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

final class HunterFooterLayout {
    enum Kind { SESSION, DISTANCE, PLANNED, LAVA, CANCEL, HELP }

    record Slot(Kind kind, String text, int left, int right) {}

    record Input(int width, int dockWidth, boolean order, Map<Kind, List<String>> forms, ToIntFunction<String> measure, int chevron) {}

    static final int MARGIN = 15;
    static final int DOT_SPAN = 10;
    static final int GAP = 28;
    static final int MIN_GAP = 6;
    private static final String ELLIPSIS = "…";
    private static final int MIN_KEPT = 3;
    private static final String HELP = "[?]";
    private static final List<String> CANCEL = List.of("Cancel order", "Cancel", "×");
    private static final List<Kind> PRIORITY = List.of(Kind.LAVA, Kind.SESSION, Kind.DISTANCE, Kind.PLANNED);
    private static final List<Kind> DISPLAY = List.of(Kind.SESSION, Kind.DISTANCE, Kind.PLANNED, Kind.LAVA);

    private final Input input;

    private HunterFooterLayout(Input input) { this.input = input; }

    static int start(int dockWidth) { return MARGIN + DOT_SPAN + (dockWidth > 0 ? dockWidth + GAP / 2 : 0); }

    static List<Slot> of(Input input) { return new HunterFooterLayout(input).slots(); }

    private List<Slot> slots() {
        List<Slot> slots = new ArrayList<>();
        int right = input.width() - MARGIN, helpLeft = right - input.measure().applyAsInt(HELP), begin = start(input.dockWidth()), limit = helpLeft - GAP;
        slots.add(new Slot(Kind.HELP, HELP, helpLeft, right));
        if (input.order()) {
            String form = cancelForm(helpLeft, begin);
            int cancelRight = helpLeft - (helpLeft - GAP - input.measure().applyAsInt(form) >= begin ? GAP : MIN_GAP);
            slots.add(new Slot(Kind.CANCEL, form, cancelRight - input.measure().applyAsInt(form), cancelRight));
            limit = slots.getLast().left() - (slots.getLast().left() - GAP >= begin ? GAP : MIN_GAP);
        }
        Map<Kind, String> chosen = new EnumMap<>(Kind.class);
        int used = 0;
        for (Kind kind : PRIORITY) {
            int gap = chosen.isEmpty() ? 0 : GAP, extra = kind == Kind.LAVA ? input.chevron() : 0;
            String text = fit(input.forms().getOrDefault(kind, List.of()), limit - begin - used - gap - extra);
            if (text == null) continue;
            chosen.put(kind, text);
            used += gap + input.measure().applyAsInt(text) + extra;
        }
        int x = begin;
        for (Kind kind : DISPLAY) {
            String text = chosen.get(kind);
            if (text == null) continue;
            int width = input.measure().applyAsInt(text) + (kind == Kind.LAVA ? input.chevron() : 0);
            slots.add(new Slot(kind, text, x, x + width));
            x += width + GAP;
        }
        slots.sort(Comparator.comparingInt(Slot::left));
        return List.copyOf(slots);
    }

    private String cancelForm(int helpLeft, int begin) {
        for (String form : CANCEL) if (helpLeft - GAP - input.measure().applyAsInt(form) >= begin + MIN_GAP) return form;
        return CANCEL.getLast();
    }

    private String fit(List<String> forms, int room) {
        for (String form : forms) if (input.measure().applyAsInt(form) <= room) return form;
        if (forms.isEmpty()) return null;
        String last = forms.getLast();
        for (int kept = last.length() - 1; kept >= MIN_KEPT; kept--) {
            String trimmed = last.substring(0, kept) + ELLIPSIS;
            if (input.measure().applyAsInt(trimmed) <= room) return trimmed;
        }
        return null;
    }
}
