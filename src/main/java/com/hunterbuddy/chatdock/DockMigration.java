package com.hunterbuddy.chatdock;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

public final class DockMigration {
    private DockMigration() {
    }

    public static CompoundTag convert(CompoundTag legacy) {
        CompoundTag result = legacy.copy();
        result.putString("name", "hunterbuddy-menu");
        ListTag menu = new ListTag();
        ListTag log = new ListTag();
        for (Tag element : legacy.getCompoundOrEmpty("settings").getListOrEmpty("groups")) {
            if (!(element instanceof CompoundTag group)) continue;
            for (Tag value : group.getListOrEmpty("settings")) {
                if (!(value instanceof CompoundTag setting)) continue;
                String name = setting.getStringOr("name", "");
                if (name.equals("dock-x") || name.equals("dock-y") || name.equals("menu-key")) menu.add(setting.copy());
                else if (name.equals("scale")) {
                    menu.add(setting.copy());
                    CompoundTag window = setting.copy();
                    window.putString("name", "window-scale");
                    log.add(window);
                } else {
                    CompoundTag journal = setting.copy();
                    if (name.equals("background")) journal.putString("name", "window-background");
                    if (name.equals("accent")) journal.putString("name", "log-accent");
                    log.add(journal);
                    if (name.equals("background") || name.equals("accent")) menu.add(setting.copy());
                }
            }
        }
        ListTag groups = new ListTag();
        groups.add(group("Menu", menu));
        groups.add(group("Log", log));
        CompoundTag settings = new CompoundTag();
        settings.put("groups", groups);
        result.put("settings", settings);
        return result;
    }

    private static CompoundTag group(String name, ListTag settings) {
        CompoundTag group = new CompoundTag();
        group.putString("name", name);
        group.put("settings", settings);
        return group;
    }
}
