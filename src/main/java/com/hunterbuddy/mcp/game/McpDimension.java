package com.hunterbuddy.mcp.game;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Locale;

public final class McpDimension {
    private McpDimension() {}

    public static String opposite(String value) {
        String key = key(value);
        for (HunterDimension dimension : HunterDimension.values()) if (dimension.name().equals(key)) return dimension.opposite().name();
        return key;
    }

    public static String key(String value) {
        if (value == null) return "unknown";
        for (HunterDimension dimension : HunterDimension.values()) {
            if (dimension.name().equalsIgnoreCase(value) || dimension.key().equalsIgnoreCase(value)
                || dimension.key().substring(dimension.key().indexOf(':') + 1).equalsIgnoreCase(value)) return dimension.name();
        }
        return value.toLowerCase(Locale.ROOT);
    }
}
