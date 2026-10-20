package com.hunterbuddy.behavior.bot;

import java.util.Objects;
import meteordevelopment.meteorclient.gui.utils.SettingsWidgetFactory;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.Setting;
import net.minecraft.nbt.NbtCompound;

public final class ButtonSetting extends Setting<Boolean> {
    static {
        SettingsWidgetFactory.registerCustomFactory(ButtonSetting.class, theme -> (table, setting) -> {
            ButtonSetting button = (ButtonSetting) setting;
            WButton widget = table.add(theme.button(button.label)).expandX().widget();
            widget.action = button.action;
        });
    }

    private final String label;
    private final Runnable action;

    public ButtonSetting(String name, String description, String label, Runnable action) {
        super(name, description, false, value -> { }, setting -> { }, () -> true);
        this.label = Objects.requireNonNull(label);
        this.action = Objects.requireNonNull(action);
    }

    @Override
    protected Boolean parseImpl(String str) { return false; }

    @Override
    protected boolean isValueValid(Boolean value) { return true; }

    @Override
    protected NbtCompound save(NbtCompound tag) { return tag; }

    @Override
    protected Boolean load(NbtCompound tag) { return false; }
}
