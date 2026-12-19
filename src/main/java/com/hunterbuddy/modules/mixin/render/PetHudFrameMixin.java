package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.pet.PetHudCapture;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public abstract class PetHudFrameMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true)
    private GuiGraphics hunterbuddy$beginPetSurfaces(GuiGraphics context) {
        PetHudCapture.begin();
        return context;
    }
}
