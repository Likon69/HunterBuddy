package com.hunterbuddy.modules.mixin.accessors;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingSwingAccessor {
    @Accessor("swingState") LivingEntity.SwingState hunterbuddy$getSwingState();
}
