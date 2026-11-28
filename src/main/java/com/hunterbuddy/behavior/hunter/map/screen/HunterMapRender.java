package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupLabel;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTexture;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapFooterBar;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

final class HunterMapRender {
    record Sources(String server, Supplier<HunterDimension> dimension, BooleanSupplier overlay) {}
    record Display(Screen screen, Supplier<TextRenderer> text, Supplier<HunterAtlasCanvas.View> view, BooleanSupplier targetShown, HunterMapFooterBar.Commands footer) {}
    private static final int MARGIN = HunterMapLayout.MARGIN;
    private static final int TOOLTIP_PADDING = 3;
    private static final int TOOLTIP_SWATCH = 8;
    private static final int TEXT_COLOR = HunterMapTheme.SCREEN_TEXT;
    private static final int BACKGROUND = HunterMapTheme.SCREEN_BACKGROUND;

    private final Screen screen;
    private final Supplier<TextRenderer> text;
    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final BooleanSupplier overlay;
    private final BooleanSupplier targetShown;
    private final Supplier<HunterAtlasCanvas.View> view;
    private final HunterMapBranchSelection selection;
    private final HunterMapAreaSelection area;
    private final HunterMapStatusBar statusBar;
    private final HunterAtlasTerrainTexture terrainTexture = new HunterAtlasTerrainTexture();
    private static final int GRID_STEP = 53;
    private final HunterTrailFrameCost trailCost = new HunterTrailFrameCost();
    private final HunterHighwayLines highwayLines = new HunterHighwayLines();

    HunterMapRender(Sources sources, Display display, HunterMapBranchSelection selection, HunterMapAreaSelection area) {
        targetShown = display.targetShown();
        screen = display.screen();
        text = display.text();
        server = sources.server();
        dimension = sources.dimension();
        overlay = sources.overlay();
        view = display.view();
        this.selection = selection;
        this.area = area;
        statusBar = new HunterMapStatusBar(screen, text, server, selection, new HunterMapFooterBar(display.footer()));
    }

    void close() { terrainTexture.close(); }

    boolean clickStatus(Click click) { return statusBar.click(click); }

    void prepare() { statusBar.refresh(HunterAtlasMaps.atlas(server, dimension.get())); }

    private int top() { return (int) view.get().screen().minZ(); }

    int bottom() { return HunterMapLayout.bottom(text.get().fontHeight); }

    void drawStatusTooltip(DrawContext context, int mouseX, int mouseY) {
        statusBar.tooltip(context, new HunterMapMouse(mouseX, mouseY));
    }

    private void drawGrid(DrawContext context) {
        int bottom = screen.height - bottom();
        for (int x = 0; x < screen.width; x += GRID_STEP) context.fill(x, top(), x + 1, bottom, HunterMapTheme.GRID);
        for (int y = top(); y < bottom; y += GRID_STEP) context.fill(0, y, screen.width, y + 1, HunterMapTheme.GRID);
    }

    HunterAtlasCanvas drawMap(DrawContext context, int mouseX, int mouseY, HunterAtlasCanvas.Layer layer) {
        context.fill(0, 0, screen.width, screen.height, BACKGROUND);
        drawGrid(context);
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasCanvas canvas = new HunterAtlasCanvas(context, view.get(), new HunterGroundPoint(mouseX, mouseY), selection.ids(), terrainTexture);
        drawAtlas(context, canvas, new HunterGroundPoint(mouseX, mouseY), layer);
        if (area.active()) area.draw(context);
        statusBar.draw(context, new HunterMapMouse(mouseX, mouseY));
        return canvas;
    }

    void drawTooltip(DrawContext context, HunterAtlasCanvas canvas, int mouseX, int mouseY) {
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasScene.Group group = canvas.group(atlas);
        if (group != null) shortTooltip(context, group.marks().size() == 1 ? markText(atlas,
            group.marks().getFirst()) : HunterAtlasGroupLabel.of(group) + (targetShown.getAsBoolean() ? " | Click to select" : " | Click to zoom"), mouseX, mouseY, group.color());
        else {
            HunterAtlasTarget target = canvas.target(atlas);
            String terrain = canvas.terrainLabel(atlas);
            String label = target.kind() == HunterAtlasTarget.Kind.LOOK_POINT && !targetShown.getAsBoolean() ? terrain : target.hoverLabel(terrain);
            shortTooltip(context, label, mouseX, mouseY, TEXT_COLOR);
        }
    }

    private void drawAtlas(DrawContext context, HunterAtlasCanvas canvas, HunterGroundPoint mouse, HunterAtlasCanvas.Layer layer) {
        HunterDimension shown = dimension.get();
        context.enableScissor(0, top(), screen.width, Math.max(top() + 1, screen.height - bottom()));
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, shown);
        canvas.highways(highwayLines, shown);
        long started = System.nanoTime();
        canvas.drawTerrain(atlas, 1);
        int segments = canvas.drawTrails(atlas);
        if (overlay.getAsBoolean()) canvas.overlayBands(HunterAtlasMaps.atlas(server, shown.opposite()), shown.opposite().project(1));
        trailCost.note(System.nanoTime() - started, segments);
        canvas.drawLines(atlas, 1, layer);
        if (targetShown.getAsBoolean() && mouse.z() >= top() && mouse.z() < screen.height - bottom()) canvas.highlight(atlas, canvas.target(atlas), HunterMapTheme.ACCENT);
        canvas.selectionPlan(HunterSelectionView.shown(server), shown);
        canvas.glyphs().activity(HunterActivity.current(server), shown, 1);
        drawPlayer(canvas);
        context.disableScissor();
    }

    private void drawPlayer(HunterAtlasCanvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        HunterGroundPoint position = HunterPlayerProjection.onMapOf(dimension.get(), HunterDimension.from(client.world.getRegistryKey().getValue().toString()),
            client.player.getX(), client.player.getZ());
        if (position == null) return;
        if (dimension.get() == HunterDimension.from(client.world.getRegistryKey().getValue().toString())) canvas.glyphs().player(position, Math.toRadians(client.player.getYaw() + 90), 1);
        else canvas.glyphs().projectedPlayer(position);
    }

    private static String markText(HunterAtlas atlas, HunterAtlasData.Mark mark) {
        String note = atlas.note(mark.id());
        return note.isEmpty() ? mark.marker().label : mark.marker().label + " | " + note;
    }

    private void shortTooltip(DrawContext context, String shown, int mouseX, int mouseY, int color) {
        TextRenderer textRenderer = text.get();
        String label = CoordinateCensor.apply(shown);
        int x = Math.clamp(mouseX + 12, MARGIN, Math.max(MARGIN, screen.width - textRenderer.getWidth(label) - MARGIN - TOOLTIP_SWATCH));
        int y = Math.clamp(mouseY + 12, top(), Math.max(top(), screen.height - bottom() - textRenderer.fontHeight - MARGIN));
        context.fill(x - TOOLTIP_PADDING, y - TOOLTIP_PADDING, x + TOOLTIP_SWATCH + textRenderer.getWidth(label) + TOOLTIP_PADDING,
            y + textRenderer.fontHeight + TOOLTIP_PADDING, HunterMapTheme.TOOLTIP_BACKGROUND);
        context.fill(x, y + 1, x + TOOLTIP_SWATCH - TOOLTIP_PADDING, y + textRenderer.fontHeight - 1, color);
        context.drawTextWithShadow(textRenderer, label, x + TOOLTIP_SWATCH, y, TEXT_COLOR);
    }
}
