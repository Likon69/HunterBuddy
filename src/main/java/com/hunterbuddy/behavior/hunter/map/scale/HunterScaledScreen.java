package com.hunterbuddy.behavior.hunter.map.scale;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public abstract class HunterScaledScreen extends Screen {
    private HunterMapUiScale.Metrics metrics = HunterMapUiScale.Metrics.now();

    protected HunterScaledScreen(Component title) { super(title); }

    protected abstract void populate();

    protected final void rescale() { init(); }

    protected abstract void paint(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta);

    protected abstract boolean clicked(MouseButtonEvent click, boolean doubled);

    protected abstract boolean dragged(MouseButtonEvent click, double deltaX, double deltaY);

    protected abstract boolean released(MouseButtonEvent click);

    protected abstract boolean scrolled(double x, double y, double horizontal, double vertical);

    @Override
    protected final void init() {
        metrics = HunterMapUiScale.Metrics.now();
        width = metrics.width();
        height = metrics.height();
        populate();
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        var matrices = context.pose();
        matrices.pushMatrix();
        try {
            float scale = metrics.drawScale();
            matrices.scale(scale, scale);
            paint(context, (int) Math.round(metrics.toVirtual(mouseX)), (int) Math.round(metrics.toVirtual(mouseY)), delta);
            HunterMapTooltip.flush(context);
        } finally { matrices.popMatrix(); }
    }

    protected final void renderWidgets(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) { super.extractRenderState(context, mouseX, mouseY, delta); }

    protected final boolean widgetsClicked(MouseButtonEvent click, boolean doubled) { return super.mouseClicked(click, doubled); }

    protected final boolean widgetsDragged(MouseButtonEvent click, double deltaX, double deltaY) { return super.mouseDragged(click, deltaX, deltaY); }

    protected final boolean widgetsReleased(MouseButtonEvent click) { return super.mouseReleased(click); }

    protected final boolean widgetsScrolled(double x, double y, double horizontal, double vertical) { return super.mouseScrolled(x, y, horizontal, vertical); }

    @Override
    public final boolean mouseClicked(MouseButtonEvent click, boolean doubled) { return clicked(virtual(click), doubled); }

    @Override
    public final boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        return dragged(virtual(click), metrics.toVirtual(deltaX), metrics.toVirtual(deltaY));
    }

    @Override
    public final boolean mouseReleased(MouseButtonEvent click) { return released(virtual(click)); }

    @Override
    public final boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return scrolled(metrics.toVirtual(x), metrics.toVirtual(y), horizontal, vertical);
    }

    private MouseButtonEvent virtual(MouseButtonEvent click) { return new MouseButtonEvent(metrics.toVirtual(click.x()), metrics.toVirtual(click.y()), click.buttonInfo()); }
}
