package com.hunterbuddy.chatdock;

import com.hunterbuddy.util.LegacyNames;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class DockMigrationTest {
    @Test
    void preservesPositionAndWindowSettingsWithoutChangingTheOldProfile() {
        CompoundTag old = new CompoundTag();
        old.putString("name", "log");
        old.putBoolean("active", true);
        ListTag general = new ListTag();
        general.add(number("dock-x", 0.73));
        general.add(number("dock-y", 0.28));
        general.add(number("scale", 1.3));
        general.add(number("text-scale", 0.9));
        ListTag colors = new ListTag();
        CompoundTag background = new CompoundTag();
        background.putString("name", "background");
        background.putInt("value", 12345);
        colors.add(background);
        ListTag groups = new ListTag();
        groups.add(group("General", general));
        groups.add(group("Colors", colors));
        CompoundTag settings = new CompoundTag();
        settings.put("groups", groups);
        old.put("settings", settings);
        CompoundTag original = old.copy();

        CompoundTag migrated = DockMigration.convert(old);
        assertEquals(original, old);
        assertEquals("hunterbuddy-menu", LegacyNames.module("log"));
        assertEquals("hunterbuddy-menu", migrated.getStringOr("name", ""));
        assertTrue(migrated.getBooleanOr("active", false));
        ListTag result = migrated.getCompoundOrEmpty("settings").getListOrEmpty("groups");
        CompoundTag menu = result.getCompoundOrEmpty(0);
        CompoundTag log = result.getCompoundOrEmpty(1);
        assertEquals("Menu", menu.getStringOr("name", ""));
        assertEquals("Log", log.getStringOr("name", ""));
        assertEquals(0.73, find(menu, "dock-x").getDoubleOr("value", 0));
        assertEquals(0.28, find(menu, "dock-y").getDoubleOr("value", 0));
        assertEquals(1.3, find(menu, "scale").getDoubleOr("value", 0));
        assertEquals(1.3, find(log, "window-scale").getDoubleOr("value", 0));
        assertEquals(0.9, find(log, "text-scale").getDoubleOr("value", 0));
        assertEquals(12345, find(menu, "background").getIntOr("value", 0));
        assertEquals(12345, find(log, "window-background").getIntOr("value", 0));
        assertFalse(log.getListOrEmpty("settings").stream()
            .anyMatch(value -> value instanceof CompoundTag setting && setting.getStringOr("name", "").equals("dock-x")));
    }

    @Test
    void absentSettingsKeepAutomaticPlacementAndAllNewDefaults() {
        CompoundTag old = new CompoundTag();
        old.putString("name", "log");
        CompoundTag converted = DockMigration.convert(old);
        assertFalse(converted.getBooleanOr("active", false));
        for (var group : converted.getCompoundOrEmpty("settings").getListOrEmpty("groups"))
            assertTrue(((CompoundTag) group).getListOrEmpty("settings").isEmpty());
    }

    private static CompoundTag number(String name, double value) {
        CompoundTag setting = new CompoundTag();
        setting.putString("name", name);
        setting.putDouble("value", value);
        return setting;
    }

    private static CompoundTag group(String name, ListTag settings) {
        CompoundTag group = new CompoundTag();
        group.putString("name", name);
        group.put("settings", settings);
        return group;
    }

    private static CompoundTag find(CompoundTag group, String name) {
        return group.getListOrEmpty("settings").stream().filter(value -> value instanceof CompoundTag setting
            && setting.getStringOr("name", "").equals(name)).map(CompoundTag.class::cast).findFirst().orElseThrow();
    }
}
