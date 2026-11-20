package com.hunterbuddy.behavior.hunter.map.screen;

import java.util.List;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.DirectionalLayoutWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

final class HunterMapMenu {
    record Anchor(int x, int y, int screenWidth, int screenHeight) {}

    private static final Identifier BACKGROUND = Identifier.ofVanilla("popup/background");
    private static final int ESCAPE_KEY = 256;
    private static final int PADDING = 5;
    private static final int ENTRY_HEIGHT = 16;
    private static final int ENTRY_GAP = 1;
    private static final int TEXT_PADDING = 12;
    private DirectionalLayoutWidget layout;

    boolean isOpen() { return layout != null; }

    void close() { layout = null; }

    void open(Anchor anchor, List<HunterMapMenuEntries.Entry> entries, TextRenderer text) {
        int buttonWidth = entries.stream().mapToInt(entry -> text.getWidth(entry.label())).max().orElse(0) + TEXT_PADDING;
        DirectionalLayoutWidget stack = DirectionalLayoutWidget.vertical().spacing(ENTRY_GAP);
        for (HunterMapMenuEntries.Entry entry : entries) stack.add(button(entry, buttonWidth));
        stack.refreshPositions();
        int x = Math.clamp(anchor.x(), PADDING, Math.max(PADDING, anchor.screenWidth() - stack.getWidth() - PADDING));
        int y = Math.clamp(anchor.y(), PADDING, Math.max(PADDING, anchor.screenHeight() - stack.getHeight() - PADDING));
        stack.setPosition(x, y);
        layout = stack;
    }

    private ButtonWidget button(HunterMapMenuEntries.Entry entry, int width) {
        return ButtonWidget.builder(Text.literal(entry.label()), pressed -> choose(entry)).dimensions(0, 0, width, ENTRY_HEIGHT).build();
    }

    private void choose(HunterMapMenuEntries.Entry entry) {
        close();
        entry.action().run();
    }

    void draw(DrawContext context, int mouseX, int mouseY, float delta) {
        if (layout == null) return;
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND, layout.getX() - PADDING, layout.getY() - PADDING,
            layout.getWidth() + PADDING * 2, layout.getHeight() + PADDING * 2);
        layout.forEachChild(button -> button.render(context, mouseX, mouseY, delta));
    }

    boolean mouseClicked(Click click, boolean doubled) {
        if (layout == null) return false;
        DirectionalLayoutWidget open = layout;
        open.forEachChild(button -> {
            if (layout != null && button.isMouseOver(click.x(), click.y())) button.mouseClicked(click, doubled);
        });
        if (layout == open) close();
        return true;
    }

    boolean keyPressed(KeyInput input) {
        if (layout == null || input.key() != ESCAPE_KEY) return false;
        close();
        return true;
    }
}
