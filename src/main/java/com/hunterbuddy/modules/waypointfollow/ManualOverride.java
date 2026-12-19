package com.hunterbuddy.modules.waypointfollow;

import com.mojang.blaze3d.platform.InputConstants;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.Freecam;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import meteordevelopment.meteorclient.systems.modules.render.FreeLook;

public final class ManualOverride {
    private long lastInputAt = Long.MIN_VALUE;

    public void noteLook(double dx, double dy) {
        if (dx == 0.0 && dy == 0.0) return;
        if (cameraDetached()) return;
        if (Minecraft.getInstance().gui.screen() != null) return;
        this.lastInputAt = System.currentTimeMillis();
    }

    public void poll(Minecraft mc) {
        if (mc.gui.screen() != null || mc.options == null) return;
        if (anyHeld(mc, mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft,
            mc.options.keyRight, mc.options.keyJump, mc.options.keyShift)) {
            this.lastInputAt = System.currentTimeMillis();
        }
    }

    public boolean steering(long idleMillis) {
        return this.lastInputAt != Long.MIN_VALUE && System.currentTimeMillis() - this.lastInputAt < idleMillis;
    }

    public void reset() {
        this.lastInputAt = Long.MIN_VALUE;
    }

    private static boolean anyHeld(Minecraft mc, KeyMapping... bindings) {
        for (KeyMapping binding : bindings) {
            if (physicallyHeld(mc, binding)) return true;
        }
        return false;
    }

    private static boolean physicallyHeld(Minecraft mc, KeyMapping binding) {
        InputConstants.Key key = InputConstants.getKey(binding.saveString());
        return key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow(), key.getValue());
    }

    private static boolean cameraDetached() {
        Modules modules = Modules.get();
        return modules.isActive(Freecam.class) || modules.isActive(FreeLook.class);
    }
}
