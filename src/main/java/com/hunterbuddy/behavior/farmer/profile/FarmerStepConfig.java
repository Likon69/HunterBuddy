package com.hunterbuddy.behavior.farmer.profile;

import java.util.Objects;
import net.minecraft.core.BlockPos;

public record FarmerStepConfig(int index, boolean enabled, String hint, String profile, int shulkerTarget, BlockPos deliveryChest) {
    public FarmerStepConfig {
        if (index < 1) throw new IllegalArgumentException("step index must be positive");
        Objects.requireNonNull(hint);
        Objects.requireNonNull(profile);
        Objects.requireNonNull(deliveryChest);
    }
}
