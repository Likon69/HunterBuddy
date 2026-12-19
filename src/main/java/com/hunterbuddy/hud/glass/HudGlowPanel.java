package com.hunterbuddy.hud.glass;

import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IVisible;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;

public final class HudGlowPanel {
    public enum Severity {
        OK,
        WARN,
        CRITICAL
    }

    private final Setting<Boolean> background;
    private final Setting<SettingColor> backgroundColor;
    private final Setting<Double> padding;
    private final Setting<Boolean> glow;
    private final Setting<Integer> glowLayers;
    private final Setting<Double> glowSpread;
    private final Setting<Integer> glowAlpha;
    private final Setting<Boolean> glowUnderPanel;
    private final Setting<Boolean> glowFollowsState;
    private final Setting<Boolean> glowIntensifies;
    private final Setting<SettingColor> glowColor;
    private final Setting<SettingColor> okColor;
    private final Setting<SettingColor> warnColor;
    private final Setting<SettingColor> criticalColor;

    public HudGlowPanel(SettingGroup group) {
        this(group, () -> true);
    }

    public HudGlowPanel(SettingGroup group, IVisible shown) {
        this(group, shown, shown);
    }

    public HudGlowPanel(SettingGroup group, IVisible shown, IVisible paddingShown) {
        background = group.add(new BoolSetting.Builder()
            .name("background")
            .description("Draw a translucent panel behind the line.")
            .defaultValue(true).visible(shown).build());

        backgroundColor = group.add(new ColorSetting.Builder()
            .name("background-color").description("Colour of that panel.")
            .defaultValue(new SettingColor(0, 0, 0, 120))
            .visible(() -> shown.isVisible() && background.get()).build());

        padding = group.add(new DoubleSetting.Builder()
            .name("padding").description("Space between the text and the edge of the panel.")
            .defaultValue(4.0).min(0.0).max(20.0).sliderRange(0.0, 12.0).visible(paddingShown).build());

        glow = group.add(new BoolSetting.Builder()
            .name("glow").description("Soft halo around the panel.")
            .defaultValue(true).visible(shown).build());

        glowLayers = group.add(new IntSetting.Builder()
            .name("glow-layers")
            .description("How many rings make up the halo. More is smoother and slightly costlier.")
            .defaultValue(4).min(1).max(12).sliderRange(1, 8)
            .visible(() -> shown.isVisible() && glow.get()).build());

        glowSpread = group.add(new DoubleSetting.Builder()
            .name("glow-spread").description("How far each ring reaches beyond the last, in pixels.")
            .defaultValue(3.0).min(0.5).max(16.0).sliderRange(1.0, 8.0)
            .visible(() -> shown.isVisible() && glow.get()).build());

        glowAlpha = group.add(new IntSetting.Builder()
            .name("glow-alpha").description("Opacity of the innermost ring.")
            .defaultValue(90).min(4).max(255).sliderRange(10, 200)
            .visible(() -> shown.isVisible() && glow.get()).build());

        glowUnderPanel = group.add(new BoolSetting.Builder()
            .name("glow-under-panel")
            .description("Let the halo spread under the panel too, which tints its inside. Off keeps the halo around the panel only.")
            .defaultValue(false).visible(() -> shown.isVisible() && glow.get()).build());

        glowFollowsState = group.add(new BoolSetting.Builder()
            .name("glow-follows-state")
            .description("Take the halo colour from the worst field on the line, instead of one fixed colour.")
            .defaultValue(true).visible(() -> shown.isVisible() && glow.get()).build());

        glowIntensifies = group.add(new BoolSetting.Builder()
            .name("glow-intensifies")
            .description("Grow the halo as things get worse. A halo that is always bright stops being read after a minute; one that only swells when it matters pulls the eye at the right moment.")
            .defaultValue(true).visible(() -> shown.isVisible() && glow.get()).build());

        glowColor = group.add(new ColorSetting.Builder()
            .name("glow-color").description("Fixed halo colour, used when it does not follow the state.")
            .defaultValue(new SettingColor(90, 200, 255, 255))
            .visible(() -> shown.isVisible() && glow.get() && !glowFollowsState.get()).build());

        okColor = group.add(new ColorSetting.Builder()
            .name("glow-ok-color").description("Halo colour while everything is fine.")
            .defaultValue(new SettingColor(90, 220, 130, 255))
            .visible(() -> shown.isVisible() && glow.get() && glowFollowsState.get()).build());

        warnColor = group.add(new ColorSetting.Builder()
            .name("glow-warn-color").description("Halo colour once a field is low.")
            .defaultValue(new SettingColor(255, 190, 70, 255))
            .visible(() -> shown.isVisible() && glow.get() && glowFollowsState.get()).build());

        criticalColor = group.add(new ColorSetting.Builder()
            .name("glow-critical-color").description("Halo colour once something is actually wrong.")
            .defaultValue(new SettingColor(255, 70, 70, 255))
            .visible(() -> shown.isVisible() && glow.get() && glowFollowsState.get()).build());
    }

    public double padding() {
        return padding.get();
    }

    public double outset(double scale) {
        double expansion = glow.get() ? glowLayers.get() * glowSpread.get() * (glowIntensifies.get() ? 1.6 : 1) : 0;
        return (padding.get() + expansion) * scale;
    }

    public void draw(HudRenderer renderer, double x, double y, double w, double h, Severity severity) {
        draw(renderer, x, y, w, h, severity, 1, 1);
    }

    public void draw(HudRenderer renderer, double x, double y, double w, double h, Severity severity, double opacity) {
        draw(renderer, x, y, w, h, severity, opacity, 1);
    }

    public void draw(HudRenderer renderer, double x, double y, double w, double h, Severity severity,
                     double opacity, double scale) {
        draw(renderer, x, y, w, h, severity, opacity, scale, null, 0);
    }

    public void draw(HudRenderer renderer, double x, double y, double w, double h, Severity severity,
                     double opacity, double scale, Color alertColor, double alertStrength) {
        opacity = Double.isFinite(opacity) ? Math.clamp(opacity, 0, 1) : 0;
        if (opacity == 0) return;
        alertStrength = alertColor != null && Double.isFinite(alertStrength)
            ? Math.clamp(alertStrength, 0, 1) * alertColor.a / 255.0 : 0;
        double pad = padding.get() * scale;
        double bx = x - pad;
        double by = y - pad;
        double bw = w + pad * 2;
        double bh = h + pad * 2;

        if (glow.get()) {
            Color tint = glowFollowsState.get() ? colorFor(severity) : glowColor.get();
            if (alertStrength > 0) {
                tint = new Color((int) Math.round(tint.r + (alertColor.r - tint.r) * alertStrength),
                    (int) Math.round(tint.g + (alertColor.g - tint.g) * alertStrength),
                    (int) Math.round(tint.b + (alertColor.b - tint.b) * alertStrength), tint.a);
            }
            int layers = glowLayers.get();
            double spread = glowSpread.get() * scale;
            double boost = glowIntensifies.get()
                ? switch (severity) {
                    case OK -> 0.55;
                    case WARN -> 1.0;
                    case CRITICAL -> 1.6;
                }
                : 1.0;

            int base = (int) (glowAlpha.get() * boost);
            if (alertStrength > 0) base += (int) Math.round((Math.max(base, 255) - base) * alertStrength);
            for (int i = layers; i >= 1; i--) {
                double expansion = spread * i * (glowIntensifies.get() ? Math.max(0.6, boost) : 1.0);
                double t = (double) (i - 1) / layers;
                int alpha = Math.max(4, Math.min(255, (int) (base * (1.0 - t * t))));
                alpha = (int) Math.round(alpha * opacity);
                Color ringColor = new Color(tint.r, tint.g, tint.b, alpha);
                double ox = bx - expansion;
                double oy = by - expansion;
                double ow = bw + expansion * 2;

                if (glowUnderPanel.get()) {
                    renderer.quad(ox, oy, ow, bh + expansion * 2, ringColor);
                } else {
                    renderer.quad(ox, oy, ow, expansion, ringColor);
                    renderer.quad(ox, by + bh, ow, expansion, ringColor);
                    renderer.quad(ox, by, expansion, bh, ringColor);
                    renderer.quad(bx + bw, by, expansion, bh, ringColor);
                }
            }
        }

        if (background.get()) {
            renderer.quad(bx, by, bw, bh, faded(backgroundColor.get(), opacity));
        }
    }

    public void drawRound(HudRenderer renderer, net.minecraft.resources.Identifier disc,
                          double x, double y, double diameter, Severity severity) {
        double pad = padding.get();
        double cx = x + diameter / 2.0;
        double cy = y + diameter / 2.0;

        if (glow.get()) {
            SettingColor tint = glowFollowsState.get() ? colorFor(severity) : glowColor.get();
            int layers = glowLayers.get();
            double spread = glowSpread.get();

            double boost = glowIntensifies.get()
                ? switch (severity) {
                    case OK -> 0.55;
                    case WARN -> 1.0;
                    case CRITICAL -> 1.6;
                }
                : 1.0;

            int base = (int) (glowAlpha.get() * boost);

            for (int i = layers; i >= 1; i--) {
                double expansion = spread * i * (glowIntensifies.get() ? Math.max(0.6, boost) : 1.0);
                double t = (double) (i - 1) / layers;
                int alpha = Math.max(4, Math.min(255, (int) (base * (1.0 - t * t))));
                double r = diameter / 2.0 + pad + expansion;

                renderer.texture(disc, cx - r, cy - r, r * 2.0, r * 2.0,
                    new Color(tint.r, tint.g, tint.b, alpha));
            }
        }

        if (background.get()) {
            double r = diameter / 2.0 + pad;
            renderer.texture(disc, cx - r, cy - r, r * 2.0, r * 2.0, backgroundColor.get());
        }
    }

    private static Color faded(Color color, double opacity) {
        if (opacity == 1) return color;
        return new Color(color.r, color.g, color.b, (int) Math.round(color.a * opacity));
    }

    private SettingColor colorFor(Severity severity) {
        return switch (severity) {
            case OK -> okColor.get();
            case WARN -> warnColor.get();
            case CRITICAL -> criticalColor.get();
        };
    }

    public static Severity worst(Severity a, Severity b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
