package com.hunterbuddy.chatdock;

import com.hunterbuddy.modules.messenger.ui.Pointer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class HunterBuddyScreen extends Screen {
    public HunterBuddyScreen() {
        super(Text.literal("HunterBuddy"));
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        ChatDock.INSTANCE.render(context);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return ChatDock.INSTANCE.click(Pointer.fromGui(mouseX), Pointer.fromGui(mouseY), button)
            || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return ChatDock.INSTANCE.scroll(Pointer.fromGui(x), Pointer.fromGui(y), vertical)
            || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(keyCode, scanCode, modifiers);
        return ChatDock.INSTANCE.key(keyCode, modifiers) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        ChatDock.INSTANCE.closed();
    }
}
