package com.hunterbuddy.behavior.hunter.map.scale;

import com.hunterbuddy.gui.input.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public abstract class HunterScaledScreen extends Screen {
    private HunterMapUiScale.Metrics metrics = HunterMapUiScale.Metrics.now();

    protected HunterScaledScreen(Text title) { super(title); }

    protected abstract void populate();

    protected final void rescale() { init(); }

    protected abstract void paint(DrawContext context, int mouseX, int mouseY, float delta);

    protected abstract boolean clicked(Click click);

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

    protected final boolean widgetsClicked(Click click) { return super.mouseClicked(click.x(), click.y(), click.button()); }

    protected final boolean widgetsDragged(Click click, double deltaX, double deltaY) { return super.mouseDragged(click.x(), click.y(), click.button(), deltaX, deltaY); }

    protected final boolean widgetsReleased(Click click) { return super.mouseReleased(click.x(), click.y(), click.button()); }

    protected final boolean widgetsScrolled(double x, double y, double horizontal, double vertical) { return super.mouseScrolled(x, y, horizontal, vertical); }

    @Override
    public final boolean mouseClicked(double x, double y, int button) { return clicked(virtual(x, y, button)); }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double deltaX, double deltaY) {
        return dragged(virtual(x, y, button), metrics.toVirtual(deltaX), metrics.toVirtual(deltaY));
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) { return released(virtual(x, y, button)); }

    @Override
    public final boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return scrolled(metrics.toVirtual(x), metrics.toVirtual(y), horizontal, vertical);
    }

    private Click virtual(double x, double y, int button) { return new Click(metrics.toVirtual(x), metrics.toVirtual(y), button, controlHeld()); }

    private boolean controlHeld() {
        long window = client.getWindow().getHandle();
        return InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_LEFT_CONTROL) || InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
    }
}
