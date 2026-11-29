package com.hunterbuddy.behavior.hunter.journal.alerts;

import java.util.regex.Pattern;

public final class HunterAlertText {
    private static final String HIDDEN = "<hidden>";
    private static final Pattern BRACES = Pattern.compile("\\w*\\{[^}]*}");
    private static final Pattern AXIS = Pattern.compile("\\b[xyzXYZ]\\s*=\\s*-?\\d+(?:\\.\\d+)?");
    private static final Pattern LIST = Pattern.compile("-?\\d+(?:\\.\\d+)?(?:\\s*,\\s*-?\\d+(?:\\.\\d+)?){1,2}");
    private static final Pattern LONG = Pattern.compile("-?\\d{5,}(?:\\.\\d+)?");

    private HunterAlertText() {}

    public static String clean(String text) {
        if (text == null) return "";
        String result = BRACES.matcher(text).replaceAll(HIDDEN);
        result = AXIS.matcher(result).replaceAll(HIDDEN);
        result = LIST.matcher(result).replaceAll(HIDDEN);
        return LONG.matcher(result).replaceAll(HIDDEN);
    }
}
