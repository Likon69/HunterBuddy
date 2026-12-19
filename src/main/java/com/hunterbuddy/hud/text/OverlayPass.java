package com.hunterbuddy.hud.text;

import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.renderer.text.VanillaTextRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class OverlayPass {
    private OverlayPass() { }

    public static void begin(GuiGraphicsExtractor context) {
        Utils.unscaledProjection();
        context.nextStratum();
        Renderer2D.COLOR.begin();
        VanillaTextRenderer.INSTANCE.scaleIndividually = true;
        VanillaTextRenderer.INSTANCE.begin(context);
        HudText.overlay(true);
    }

    public static void end(GuiGraphicsExtractor context) {
        try {
            Renderer2D.COLOR.render();
            VanillaTextRenderer.INSTANCE.end();
        } finally {
            HudText.overlay(false);
            VanillaTextRenderer.INSTANCE.scaleIndividually = false;
            context.nextStratum();
            Utils.scaledProjection();
        }
    }
}
