package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.pet.PetHudCapture;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiGraphicsExtractor.class)
public abstract class PetHudTextureMixin {
    @ModifyVariable(method = "blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V",
        at = @At("HEAD"), argsOnly = true)
    private Identifier hunterbuddy$petSurface(Identifier sprite, RenderPipeline pipeline, Identifier original,
                                              int x, int y, int width, int height, int color) {
        PetHudCapture.texture((GuiGraphicsExtractor) (Object) this, sprite, x, y, width, height);
        return sprite;
    }
}
