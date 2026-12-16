package com.hunterbuddy.modules.mixin.accessors;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GameRendererGuiAccessor {
    @Accessor("guiRenderer")
    GuiRenderer hb$getGuiRenderer();

    @Accessor("fogRenderer")
    FogRenderer hb$getFogRenderer();
}
