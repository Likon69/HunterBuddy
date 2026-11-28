package com.hunterbuddy.behavior.hunter.map.scale;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public abstract class HunterScaledScreen extends Screen {
    private HunterMapUiScale.Metrics metrics = HunterMapUiScale.Metrics.now();

    protected HunterScaledScreen(Text title) { super(title); }

    protected abstract void populate();

    protected final void rescale() { init(); }

    protected abstract void paint(DrawContext context, int mouseX, int mouseY, float delta);

    protected abstract boolean clicked(Click click, boolean doubled);

    protected abstract boolean dragged(Click click, double deltaX, double deltaY);

    protected abstract boolean released(Click click);

    protected abstract boolean scrolled(double x, double y, double horizontal, double vertical);

    @Override
    protected final void init() {
        metrics = HunterMapUiScale.Metrics.now();
        width = metrics.width();
        height = metrics.height();
        populate();
    }

    @Override
    public final void render(DrawContext context, int mouseX, int mouseY, float delta) {
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            float scale = metrics.drawScale();
            matrices.scale(scale, scale);
            paint(context, (int) Math.round(metrics.toVirtual(mouseX)), (int) Math.round(metrics.toVirtual(mouseY)), delta);
            HunterMapTooltip.flush(context);
        } finally { matrices.popMatrix(); }
    }

    protected final void renderWidgets(DrawContext context, int mouseX, int mouseY, float delta) { super.render(context, mouseX, mouseY, delta); }

    protected final boolean widgetsClicked(Click click, boolean doubled) { return super.mouseClicked(click, doubled); }

    protected final boolean widgetsDragged(Click click, double deltaX, double deltaY) { return super.mouseDragged(click, deltaX, deltaY); }

    protected final boolean widgetsReleased(Click click) { return super.mouseReleased(click); }

    protected final boolean widgetsScrolled(double x, double y, double horizontal, double vertical) { return super.mouseScrolled(x, y, horizontal, vertical); }

    @Override
    public final boolean mouseClicked(Click click, boolean doubled) { return clicked(virtual(click), doubled); }

    @Override
    public final boolean mouseDragged(Click click, double deltaX, double deltaY) {
        return dragged(virtual(click), metrics.toVirtual(deltaX), metrics.toVirtual(deltaY));
    }

    @Override
    public final boolean mouseReleased(Click click) { return released(virtual(click)); }

    @Override
    public final boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return scrolled(metrics.toVirtual(x), metrics.toVirtual(y), horizontal, vertical);
    }

    private Click virtual(Click click) { return new Click(metrics.toVirtual(click.x()), metrics.toVirtual(click.y()), click.buttonInfo()); }
}
