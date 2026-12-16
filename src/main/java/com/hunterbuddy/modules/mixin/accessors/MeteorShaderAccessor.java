package com.hunterbuddy.modules.mixin.accessors;

import meteordevelopment.meteorclient.renderer.Shader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Shader.class, remap = false)
public interface MeteorShaderAccessor {
    @Accessor(value = "id", remap = false)
    int hb$id();
}
