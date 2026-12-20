package com.hunterbuddy.modules.mixin.accessors;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.SwingState.class)
public interface SwingStateAccessor {
    @Accessor("currentSwing") void hunterbuddy$setCurrentSwing(LivingEntity.SwingDescription swing);
    @Accessor("ticks") void hunterbuddy$setTicks(int ticks);
    @Accessor("animation") void hunterbuddy$setAnimation(float animation);
    @Accessor("oldAnimation") void hunterbuddy$setOldAnimation(float animation);
}
