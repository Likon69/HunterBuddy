package com.hunterbuddy.modules.stash;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;

public final class FrameClassifier {
    private final StashDetectionSettings detection;

    public FrameClassifier(StashDetectionSettings detection) {
        this.detection = detection;
    }

    public StashType classify(ItemFrame frame) {
        ItemStack held = frame.getItem();
        if (detection.detects(StashType.MAP_ITEM_FRAME) && held.has(DataComponents.MAP_ID)) {
            return StashType.MAP_ITEM_FRAME;
        }
        return detection.detects(StashType.ITEM_FRAME) ? StashType.ITEM_FRAME : null;
    }
}
