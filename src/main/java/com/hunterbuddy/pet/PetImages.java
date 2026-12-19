package com.hunterbuddy.pet;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

final class PetImages {
    private PetImages() {
    }

    static void draw(GuiGraphicsExtractor context, Identifier texture, int x, int y, int width, int height, int direction, int color) {
        boolean mirrored = direction < 0;
        context.blit(RenderPipelines.GUI_TEXTURED, texture, mirrored ? -x - width : x, y,
            mirrored ? width : 0, 0, width, height, mirrored ? -width : width, height, width, height, color);
    }
}
