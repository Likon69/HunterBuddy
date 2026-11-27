package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTexture;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

final class HunterMapRender {
    private static final int TOP = HunterMapLayout.TOP;
    private static final int MARGIN = HunterMapLayout.MARGIN;
    private static final int SHORT_ID = 12;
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
    private final HunterHighwayLines highwayLines = new HunterHighwayLines();

    HunterMapRender(Screen screen, Supplier<TextRenderer> text, String server, Supplier<HunterDimension> dimension, BooleanSupplier overlay,
                    Supplier<HunterAtlasCanvas.View> view, HunterMapBranchSelection selection, HunterMapAreaSelection area,
                    Supplier<com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels> panels, BooleanSupplier targetShown) {
        this.targetShown = targetShown;
        this.screen = screen;
        this.text = text;
        this.server = server;
        this.dimension = dimension;
        this.overlay = overlay;
        this.view = view;
        this.selection = selection;
        this.area = area;
        statusBar = new HunterMapStatusBar(screen, text, server, selection, panels);
    }

    void close() { terrainTexture.close(); }

    int bottom() { return HunterMapLayout.bottom(text.get().fontHeight, statusBar.lines(HunterAtlasMaps.atlas(server, dimension.get())).size()); }

    HunterAtlasCanvas drawMap(DrawContext context, int mouseX, int mouseY) {
        context.fill(0, 0, screen.width, screen.height, BACKGROUND);
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasCanvas canvas = new HunterAtlasCanvas(context, view.get(), new HunterGroundPoint(mouseX, mouseY), selection.ids(), terrainTexture);
        drawAtlas(context, canvas, mouseX, mouseY);
        if (area.active()) area.draw(context);
        statusBar.draw(context, atlas);
        return canvas;
    }

    void drawTooltip(DrawContext context, HunterAtlasCanvas canvas, int mouseX, int mouseY) {
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasScene.Group group = canvas.group(atlas);
        if (group != null) shortTooltip(context, group.marks().size() == 1 ? markText(atlas,
            group.marks().getFirst()) : group.marks().size() + " objects | Click to expand", mouseX, mouseY, group.color());
        else {
            if (canvas.hover() != null) tooltip(context, canvas.hover(), new HunterGroundPoint(mouseX, mouseY));
            else shortTooltip(context, (canvas.target(atlas).kind() == HunterAtlasTarget.Kind.TRAIL_CELL ? "Trail | " : "") + canvas.terrainLabel(atlas), mouseX, mouseY, TEXT_COLOR);
        }
    }

    private void drawAtlas(DrawContext context, HunterAtlasCanvas canvas, int mouseX, int mouseY) {
        HunterDimension shown = dimension.get();
        context.enableScissor(0, TOP, screen.width, Math.max(TOP + 1, screen.height - bottom()));
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, shown);
        canvas.highways(highwayLines, shown);
        canvas.drawTerrain(atlas, 1);
        if (overlay.getAsBoolean()) canvas.overlay(HunterAtlasMaps.atlas(server, shown.opposite()), shown.opposite().project(1));
        canvas.drawLines(atlas, 1, HunterAtlasCanvas.Layer.PRIMARY);
        if (targetShown.getAsBoolean() && mouseY >= TOP && mouseY < screen.height - bottom()) canvas.highlight(atlas, canvas.target(atlas), HunterMapTheme.ACCENT);
        canvas.selectionPlan(HunterSelectionView.shown(server), shown);
        canvas.activity(HunterActivity.current(server), shown);
        drawPlayer(canvas);
        context.disableScissor();
    }

    private void drawPlayer(HunterAtlasCanvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        HunterGroundPoint position = HunterPlayerProjection.onMapOf(dimension.get(), HunterDimension.from(client.world.getRegistryKey().getValue().toString()),
            client.player.getX(), client.player.getZ());
        if (position != null) canvas.player(position, Math.toRadians(client.player.getYaw() + 90));
    }

    private void tooltip(DrawContext context, HunterAtlasCanvas.Hover hover, HunterGroundPoint mouse) {
        String id = hover.line().id();
        double width = HunterAtlasMaps.atlas(server, dimension.get()).width(id);
        shortTooltip(context, CoordinateCensor.apply((CoordinateCensor.active() ? "branch" : shortId(id)) + " | " + hover.role().label + (width > 0
            ? " | width " + Math.round(width) + " chunks" : "")), (int) mouse.x(), (int) mouse.z(), HunterAtlasCanvas.idColor(id));
    }

    private static String markText(HunterAtlas atlas, HunterAtlasData.Mark mark) {
        String note = atlas.note(mark.id());
        return note.isEmpty() ? mark.marker().label : mark.marker().label + " | " + note;
    }

    private void shortTooltip(DrawContext context, String shown, int mouseX, int mouseY, int color) {
        TextRenderer textRenderer = text.get();
        String label = CoordinateCensor.apply(shown);
        int x = Math.clamp(mouseX + 12, MARGIN, Math.max(MARGIN, screen.width - textRenderer.getWidth(label) - MARGIN - TOOLTIP_SWATCH));
        int y = Math.clamp(mouseY + 12, TOP, Math.max(TOP, screen.height - bottom() - textRenderer.fontHeight - MARGIN));
        context.fill(x - TOOLTIP_PADDING, y - TOOLTIP_PADDING, x + TOOLTIP_SWATCH + textRenderer.getWidth(label) + TOOLTIP_PADDING,
            y + textRenderer.fontHeight + TOOLTIP_PADDING, HunterMapTheme.TOOLTIP_BACKGROUND);
        context.fill(x, y + 1, x + TOOLTIP_SWATCH - TOOLTIP_PADDING, y + textRenderer.fontHeight - 1, color);
        context.drawTextWithShadow(textRenderer, label, x + TOOLTIP_SWATCH, y, TEXT_COLOR);
    }

    private static String shortId(String id) { return id.substring(0, Math.min(SHORT_ID, id.length())); }
}
