package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.Shader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.render.OutlineVertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.ColorHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldRenderer.class)
public class EntityOutlineAlphaMixin {
    @WrapOperation(
        method = "renderEntities",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/OutlineVertexConsumerProvider;setColor(IIII)V")
    )
    private void hb$applyOutlineAlpha(OutlineVertexConsumerProvider provider, int red, int green, int blue, int alpha,
                                      Operation<Void> original, @Local Entity entity) {
        Shader shader = Modules.get().get(Shader.class);
        if (shader == null || !shader.isActive() || !shader.shouldGlow(entity)) {
            original.call(provider, red, green, blue, alpha);
            return;
        }

        int argb = shader.outlineArgb(entity);
        original.call(provider, ColorHelper.getRed(argb), ColorHelper.getGreen(argb), ColorHelper.getBlue(argb), ColorHelper.getAlpha(argb));
    }
}
