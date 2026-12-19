package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.pet.PetHudCapture;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Hud.class)
public abstract class PetHudFrameMixin {
    @ModifyVariable(method = "extractRenderState", at = @At("HEAD"), argsOnly = true)
    private GuiGraphicsExtractor hunterbuddy$beginPetSurfaces(GuiGraphicsExtractor context) {
        PetHudCapture.begin();
        return context;
    }
}
