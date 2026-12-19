package com.hunterbuddy.pet;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class PetInput {
    private KeyMapping[] bindings;
    private double mouseX;
    private double mouseY;
    private boolean observed;

    public void reset() {
        observed = false;
    }

    public boolean active(Minecraft mc) {
        double x = mc.mouseHandler.xpos();
        double y = mc.mouseHandler.ypos();
        boolean moved = observed && (x != mouseX || y != mouseY);
        mouseX = x;
        mouseY = y;
        observed = true;
        return moved || mc.gui.screen() == null && held(mc);
    }

    private boolean held(Minecraft mc) {
        if (bindings == null) {
            bindings = new KeyMapping[]{mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight,
                mc.options.keyJump, mc.options.keyShift, mc.options.keyAttack, mc.options.keyUse};
        }
        for (KeyMapping binding : bindings) {
            InputConstants.Key key = InputConstants.getKey(binding.saveString());
            if (key.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(mc.getWindow(), key.getValue())) return true;
            if (key.getType() == InputConstants.Type.MOUSE
                && GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == GLFW.GLFW_PRESS) return true;
        }
        return false;
    }
}
