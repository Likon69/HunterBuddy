package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.HandGlowState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererGlowMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true)
    private VertexConsumerProvider hb$outlineHand(VertexConsumerProvider vertexConsumers) {
        return HandGlowState.vertexConsumers(vertexConsumers);
    }
}
