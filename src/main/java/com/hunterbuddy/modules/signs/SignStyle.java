package com.hunterbuddy.modules.signs;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignText;

public record SignStyle(String color, boolean glowing) {
    public static SignStyle of(SignText text) {
        return new SignStyle(text.getColor().getName(), text.hasGlowingText());
    }

    public DyeColor dye() {
        return DyeColor.byName(color, null);
    }
}
