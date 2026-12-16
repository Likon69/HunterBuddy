package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.pet.PetHudCapture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import java.util.function.Function;

@Mixin(DrawContext.class)
public abstract class PetHudTextureMixin {
    @ModifyVariable(method = "drawGuiTexture(Ljava/util/function/Function;Lnet/minecraft/util/Identifier;IIIII)V",
        at = @At("HEAD"), argsOnly = true)
    private Identifier hunterbuddy$petSurface(Identifier sprite, Function<Identifier, RenderLayer> layers, Identifier original,
                                              int x, int y, int width, int height, int color) {
        PetHudCapture.texture((DrawContext) (Object) this, sprite, x, y, width, height);
        return sprite;
    }
}
