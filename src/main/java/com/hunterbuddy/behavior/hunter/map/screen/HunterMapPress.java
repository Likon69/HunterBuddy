package com.hunterbuddy.behavior.hunter.map.screen;

import com.mojang.blaze3d.platform.InputConstants;

final class HunterMapPress {
    private double pressX;
    private double pressZ;
    private boolean pressed;
    private boolean moved;
    private int button;

    void begin(double x, double z, int mouseButton) {
        pressX = x;
        pressZ = z;
        pressed = true;
        button = mouseButton;
        moved = false;
    }

    boolean tracks(int mouseButton) { return pressed && mouseButton == button; }

    boolean pressed() { return pressed; }

    boolean moved() { return moved; }

    void markMoved(double x, double z, double thresholdPixels) { moved |= pressDistance(x, z) >= thresholdPixels; }

    double pressDistance(double x, double z) { return pressed ? Math.hypot(x - pressX, z - pressZ) : 0; }

    boolean clickedWith(int mouseButton) { return pressed && !moved && mouseButton == InputConstants.MOUSE_BUTTON_LEFT; }

    void release(Runnable action) {
        try { action.run(); }
        finally { clear(); }
    }

    private void clear() {
        pressed = false;
        moved = false;
    }
}
