package com.hunterbuddy.render;

import net.minecraft.client.Minecraft;

public final class DroneCullGuard {
    private static final double RELEASE_SECONDS = 1.0;

    private boolean saved;
    private boolean original;
    private double sinceInside = RELEASE_SECONDS;

    public void update(boolean insideBlock, double dt) {
        if (insideBlock) {
            sinceInside = 0.0;
            disable();
            return;
        }

        sinceInside += dt;
        if (sinceInside >= RELEASE_SECONDS) restore();
    }

    public void restore() {
        sinceInside = RELEASE_SECONDS;
        if (!saved) return;

        saved = false;
        Minecraft client = Minecraft.getInstance();
        client.smartCull = original;
        if (client.levelRenderer != null) client.levelRenderer.sectionOcclusionGraph().invalidate();
    }

    private void disable() {
        if (saved) return;

        Minecraft client = Minecraft.getInstance();
        original = client.smartCull;
        saved = true;
        client.smartCull = false;
        if (client.levelRenderer != null) client.levelRenderer.sectionOcclusionGraph().invalidate();
    }
}
