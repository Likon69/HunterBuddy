package com.hunterbuddy.chatdock;

import com.hunterbuddy.modules.messenger.ui.Pointer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

public final class HunterBuddyScreen extends Screen {
    public HunterBuddyScreen() {
        super(Component.literal("HunterBuddy"));
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        ChatDock.INSTANCE.render(context);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        return ChatDock.INSTANCE.click(Pointer.fromGui(click.x()), Pointer.fromGui(click.y()), click.button())
            || super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return ChatDock.INSTANCE.scroll(Pointer.fromGui(x), Pointer.fromGui(y), vertical)
            || super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent input) {
        if (input.key() == InputConstants.KEY_ESCAPE) return super.keyPressed(input);
        return ChatDock.INSTANCE.key(input.key(), input.modifiers()) || super.keyPressed(input);
    }

    @Override
    public void removed() {
        ChatDock.INSTANCE.closed();
    }
}
