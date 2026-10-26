package com.hunterbuddy.behavior.hunter;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

final class HunterMapScreen extends Screen {
    private static final int TOP = 38;
    private static final int BOTTOM = 62;
    private static final int MARGIN = 8;
    private static final int BUTTON_WIDTH = 110;
    private static final int BUTTON_HEIGHT = 20;
    private static final int TEXT_COLOR = 0xffdee8f5;
    private static final int BACKGROUND = 0xff0c121d;
    private static final double MIN_SCALE = 1.0 / 1000000;
    private static final double MAX_SCALE = 16;
    private static final double ZOOM_FACTOR = 1.3;
    private static final double BLOCKS_PER_CHUNK = 16;
    private final String server;
    private HunterDimension dimension;
    private Dimensions dimensions = Dimensions.BOTH;
    private HunterGroundPoint center;
    private HunterGroundPoint drag;
    private double scale = 1;

    private enum Dimensions {
        BOTH("Both dimensions"), OVERWORLD("Overworld"), NETHER("Nether");
        final String label;
        Dimensions(String label) { this.label = label; }
    }

    private HunterMapScreen(String server, HunterDimension dimension) {
        super(Text.literal("HunterBot atlas"));
        this.server = server;
        this.dimension = dimension;
        centerOnPlayer();
    }

    static void open() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        HunterDimension dimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (dimension != null) client.setScreen(new HunterMapScreen(HunterWorldSession.serverOf(client), dimension));
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(BUTTON_WIDTH, Math.max(60, (width - MARGIN * 4 - 12) / 3));
        addDrawableChild(ButtonWidget.builder(Text.literal("Center on me"), button -> centerOnPlayer()).dimensions(MARGIN, MARGIN, buttonWidth, BUTTON_HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Fit atlas"), button -> fit()).dimensions(MARGIN * 2 + buttonWidth, MARGIN, buttonWidth, BUTTON_HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(dimensions.label), button -> {
            dimensions = Dimensions.values()[(dimensions.ordinal() + 1) % Dimensions.values().length];
            HunterDimension next = dimensions == Dimensions.NETHER ? HunterDimension.NETHER : dimensions == Dimensions.OVERWORLD ? HunterDimension.OVERWORLD : dimension;
            if (next != dimension) { center = new HunterGroundPoint(dimension.project(center.x()), dimension.project(center.z())); dimension = next; }
            button.setMessage(Text.literal(dimensions.label));
        }).dimensions(MARGIN * 3 + buttonWidth * 2, MARGIN, buttonWidth + 12, BUTTON_HEIGHT).build());
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, width, height, BACKGROUND);
        HunterAtlasData.Bounds screen = new HunterAtlasData.Bounds(0, TOP, width, Math.max(TOP + 1, height - BOTTOM));
        HunterAtlasCanvas canvas = new HunterAtlasCanvas(context, new HunterAtlasCanvas.View(center, scale, screen), new HunterGroundPoint(mouseX, mouseY));
        context.enableScissor(0, TOP, width, Math.max(TOP + 1, height - BOTTOM));
        if (dimensions == Dimensions.BOTH) canvas.draw(HunterAtlasMaps.atlas(server, dimension.opposite()), dimension.opposite().project(1), HunterAtlasCanvas.Layer.OVERLAY);
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        canvas.draw(atlas, 1, HunterAtlasCanvas.Layer.PRIMARY);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.world != null) {
            HunterDimension playerDimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
            if (playerDimension != null) {
                double factor = playerDimension == dimension ? 1 : playerDimension.project(1);
                canvas.player(new HunterGroundPoint(client.player.getX() / BLOCKS_PER_CHUNK * factor, client.player.getZ() / BLOCKS_PER_CHUNK * factor), Math.toRadians(client.player.getYaw() + 90));
            }
        }
        context.disableScissor();
        legend(context);
        String status = atlas.unavailable() ? "Map data unavailable; original file preserved" : dimension.name() + " | " + String.format(java.util.Locale.ROOT, "%.2f chunks/pixel", 1 / scale) + " | Drag to pan, scroll to zoom";
        context.drawTextWithShadow(textRenderer, status, MARGIN, height - MARGIN - textRenderer.fontHeight, TEXT_COLOR);
        super.render(context, mouseX, mouseY, delta);
        if (canvas.hover() != null && mouseY >= TOP && mouseY < height - BOTTOM) tooltip(context, canvas.hover(), new HunterGroundPoint(mouseX, mouseY));
    }

    private void tooltip(DrawContext context, HunterAtlasCanvas.Hover hover, HunterGroundPoint mouse) {
        String id = hover.line().id();
        String text = id.substring(0, Math.min(12, id.length())) + " | " + Math.round(hover.line().summary().blocks()) + " blocks | " + hover.state();
        int x = Math.clamp((int) mouse.x() + 12, MARGIN, Math.max(MARGIN, width - textRenderer.getWidth(text) - MARGIN));
        int y = Math.clamp((int) mouse.z() + 12, TOP, Math.max(TOP, height - BOTTOM - textRenderer.fontHeight - MARGIN));
        context.fill(x - 3, y - 3, x + textRenderer.getWidth(text) + 3, y + textRenderer.fontHeight + 3, 0xee172437);
        context.drawTextWithShadow(textRenderer, text, x, y, TEXT_COLOR);
    }

    private void legend(DrawContext context) {
        int x = MARGIN;
        int y = height - BOTTOM + MARGIN;
        for (HunterAtlasData.Marker marker : HunterAtlasData.Marker.values()) {
            int item = textRenderer.getWidth(marker.label) + 18;
            if (x + item > width - MARGIN) { x = MARGIN; y += textRenderer.fontHeight + 5; }
            context.fill(x, y + 2, x + 5, y + 7, marker.color);
            context.drawTextWithShadow(textRenderer, marker.label, x + 9, y, TEXT_COLOR);
            x += item;
        }
        context.drawTextWithShadow(textRenderer, "Green: followed (thick) | Branches: stable colors | Light blue: bot routes | Dashed: other dimension / crossings", MARGIN, height - BOTTOM - textRenderer.fontHeight - 3, TEXT_COLOR);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        if (click.button() == 0 && click.y() >= TOP && click.y() < height - BOTTOM) { drag = new HunterGroundPoint(click.x(), click.y()); return true; }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (drag == null || click.button() != 0) return super.mouseDragged(click, dx, dy);
        center = new HunterGroundPoint(center.x() - dx / scale, center.z() - dy / scale);
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) { drag = null; return super.mouseReleased(click); }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y < TOP || y >= height - BOTTOM) return super.mouseScrolled(x, y, horizontal, vertical);
        double next = Math.clamp(scale * Math.pow(ZOOM_FACTOR, vertical), MIN_SCALE, MAX_SCALE);
        double screenX = x - width / 2.0;
        double screenY = y - (TOP + height - BOTTOM) / 2.0;
        center = new HunterGroundPoint(center.x() + screenX / scale - screenX / next, center.z() + screenY / scale - screenY / next);
        scale = next;
        return true;
    }

    private void centerOnPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) { center = new HunterGroundPoint(0, 0); return; }
        HunterDimension playerDimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        double factor = playerDimension == null || playerDimension == dimension ? 1 : playerDimension.project(1);
        center = new HunterGroundPoint(client.player.getX() / BLOCKS_PER_CHUNK * factor, client.player.getZ() / BLOCKS_PER_CHUNK * factor);
    }

    private void fit() {
        HunterAtlasData.Bounds bounds = HunterAtlasMaps.atlas(server, dimension).bounds();
        if (dimensions == Dimensions.BOTH) {
            HunterAtlasData.Bounds other = HunterAtlasMaps.atlas(server, dimension.opposite()).bounds();
            if (other != null) {
                double factor = dimension.opposite().project(1);
                HunterAtlasData.Bounds projected = new HunterAtlasData.Bounds(other.minX() * factor, other.minZ() * factor, other.maxX() * factor, other.maxZ() * factor);
                bounds = bounds == null ? projected : new HunterAtlasData.Bounds(Math.min(bounds.minX(), projected.minX()), Math.min(bounds.minZ(), projected.minZ()), Math.max(bounds.maxX(), projected.maxX()), Math.max(bounds.maxZ(), projected.maxZ()));
            }
        }
        if (bounds == null) return;
        center = new HunterGroundPoint((bounds.minX() + bounds.maxX()) / 2, (bounds.minZ() + bounds.maxZ()) / 2);
        scale = Math.clamp(Math.min((width - MARGIN * 2.0) / Math.max(1, bounds.maxX() - bounds.minX()),
            (height - TOP - BOTTOM - MARGIN * 2.0) / Math.max(1, bounds.maxZ() - bounds.minZ())), MIN_SCALE, MAX_SCALE);
    }
}
