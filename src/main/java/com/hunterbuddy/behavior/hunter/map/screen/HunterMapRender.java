package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupLabel;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMarkText;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadge;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadges;
import com.hunterbuddy.behavior.hunter.map.badges.HunterBadgePainter;
import com.hunterbuddy.behavior.hunter.map.badges.HunterGroupClickDecision;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTexture;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapFooterBar;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

final class HunterMapRender {
    record Sources(String server, Supplier<HunterDimension> dimension, BooleanSupplier overlay, Supplier<HunterAtlasTarget> chosen, Supplier<Long> clicked, Predicate<HunterAtlasBadge> separates) {}
    record Display(Screen screen, Supplier<Font> text, Supplier<HunterAtlasCanvas.View> view, BooleanSupplier targetShown, BooleanSupplier selectShown, HunterMapFooterBar.Commands footer) {}
    private static final int TEXT_COLOR = HunterMapTheme.SCREEN_TEXT;
    private static final int BACKGROUND = HunterMapTheme.SCREEN_BACKGROUND;
    private static final int MAX_SOURCES = 8;
    private static final int DOCK_PADDING = 4;

    private final Screen screen;
    private final Supplier<Font> text;
    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final BooleanSupplier overlay;
    private final Supplier<HunterAtlasTarget> chosen;
    private final Supplier<Long> clicked;
    private final Predicate<HunterAtlasBadge> separates;
    private final HunterAtlasBadges badges = new HunterAtlasBadges();
    private final BooleanSupplier targetShown;
    private final BooleanSupplier selectShown;
    private final Supplier<HunterAtlasCanvas.View> view;
    private final HunterMapBranchSelection selection;
    private final HunterMapAreaSelection area;
    private final HunterMapStatusBar statusBar;
    private final HunterAtlasTerrainTexture terrainTexture = new HunterAtlasTerrainTexture();
    private static final int GRID_STEP = 53;
    private final HunterHighwayLines highwayLines = new HunterHighwayLines();

    HunterMapRender(Sources sources, Display display, HunterMapBranchSelection selection, HunterMapAreaSelection area) {
        targetShown = display.targetShown();
        selectShown = display.selectShown();
        screen = display.screen();
        text = display.text();
        server = sources.server();
        dimension = sources.dimension();
        overlay = sources.overlay();
        chosen = sources.chosen();
        clicked = sources.clicked();
        separates = sources.separates();
        view = display.view();
        this.selection = selection;
        this.area = area;
        statusBar = new HunterMapStatusBar(screen, text, server, selection, new HunterMapFooterBar(display.footer()));
    }

    void close() { terrainTexture.close(); }

    HunterAtlasBadges badges() { return badges; }

    HunterMapGrid grid() { return new HunterMapGrid(screen.width, top(), screen.height - bottom()); }

    boolean clickStatus(MouseButtonEvent click) { return !docked(click.x(), click.y()) && statusBar.click(click); }

    HunterGroupClickDecision decision(HunterAtlasBadge badge) { return HunterGroupClickDecision.of(badge, badge != null && separates.test(badge)); }

    boolean docked(double x, double z) {
        HunterAtlasBadge badge = badges.badgeAt(x, z);
        return badge != null && badge.kind() == HunterAtlasBadge.Kind.DOCK;
    }

    void prepare() { statusBar.refresh(HunterAtlasMaps.atlas(server, dimension.get())); }

    private int top() { return (int) view.get().screen().minZ(); }

    int bottom() { return HunterMapLayout.bottom(HunterMapFont.height(text.get())); }

    void drawStatusTooltip(GuiGraphicsExtractor context, int mouseX, int mouseY) {
        if (docked(mouseX, mouseY)) {
            HunterAtlasBadge chip = badges.badgeAt(mouseX, mouseY);
            shortTooltip(HunterAtlasGroupLabel.of(chip.group()) + sources(chip) + decision(chip).hint(), mouseX, mouseY, TEXT_COLOR);
            return;
        }
        statusBar.tooltip(context, new HunterMapMouse(mouseX, mouseY));
    }

    private void drawGrid(GuiGraphicsExtractor context) {
        int bottom = screen.height - bottom();
        for (int x = 0; x < screen.width; x += GRID_STEP) context.fill(x, top(), x + 1, bottom, HunterMapTheme.GRID);
        for (int y = top(); y < bottom; y += GRID_STEP) context.fill(0, y, screen.width, y + 1, HunterMapTheme.GRID);
    }

    HunterAtlasCanvas drawMap(GuiGraphicsExtractor context, int mouseX, int mouseY, HunterAtlasCanvas.Layer layer) {
        context.fill(0, 0, screen.width, screen.height, BACKGROUND);
        drawGrid(context);
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasCanvas canvas = new HunterAtlasCanvas(context, text.get(), view.get(), new HunterGroundPoint(mouseX, mouseY), selection.ids(), terrainTexture);
        canvas.groupHits(badges);
        placeBadges(canvas, atlas);
        drawAtlas(context, canvas, new HunterGroundPoint(mouseX, mouseY), layer);
        if (badges.numbering()) grid().draw(context, text.get());
        area.drawOutlines(canvas, dimension.get(), HunterMapOrders.activeArea(server));
        if (area.active()) area.draw(context, text.get(), canvas);
        statusBar.draw(context, new HunterMapMouse(mouseX, mouseY), badges.placed().stream().filter(badge -> badge.kind() == HunterAtlasBadge.Kind.DOCK).mapToInt(badge -> badge.box().width()).findFirst().orElse(0));
        return canvas;
    }

    private List<Long> rings() {
        List<Long> cells = new java.util.ArrayList<>();
        if (chosen.get() != null) cells.add(chosen.get().cell());
        if (clicked.get() != null) cells.add(clicked.get());
        return cells;
    }

    private void placeBadges(HunterAtlasCanvas canvas, HunterAtlas atlas) {
        HunterGroundPoint player = playerOnMap();
        var obstacles = canvas.obstacles(atlas, new HunterAtlasCanvas.Obstacles(player, 1, rings(), HunterSelectionView.shown(server), HunterActivity.current(server), dimension.get()));
        var mapArea = new HunterScreenBox(0, top(), screen.width, Math.max(top() + 1, screen.height - bottom()));
        var groups = canvas.groups(atlas);
        badges.place(new HunterAtlasBadges.Frame(groups, groups.stream().map(group -> canvas.toScreen(group.x(), group.z())).toList(), canvas.surface().textHeight(), mapArea, obstacles, statusBar.dock(canvas.surface().textHeight() + DOCK_PADDING)), canvas.surface()::textWidth);
    }

    void drawBadges(GuiGraphicsExtractor context, HunterAtlasCanvas canvas, int mouseX, int mouseY) {
        context.enableScissor(0, top(), screen.width, Math.max(top() + 1, screen.height - bottom()));
        boolean hovering = targetShown.getAsBoolean() && mouseY >= top() && mouseY < screen.height - bottom();
        HunterBadgePainter painter = new HunterBadgePainter(canvas.surface());
        painter.draw(badges.placed(), hovering ? badges.badgeAt(mouseX, mouseY) : null);
        context.disableScissor();
        painter.drawDocked(badges.placed(), docked(mouseX, mouseY) ? badges.badgeAt(mouseX, mouseY) : null);
    }

    void drawTooltip(HunterAtlasCanvas canvas, int mouseX, int mouseY) {
        if (area.active()) return;
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterAtlasScene.Group group = canvas.group(atlas);
        if (group != null) {
            boolean multiple = group.composition().total() > 1;
            String label = multiple ? HunterAtlasGroupLabel.of(group) + sources(badges.badgeAt(mouseX, mouseY)) : HunterAtlasMarkText.details(atlas, group.marks().getFirst());
            if (multiple) label += decision(badges.badgeAt(mouseX, mouseY)).hint();
            int color = multiple ? HunterAtlasGroupLabel.badge(group).color() : group.marks().getFirst().color();
            shortTooltip(label, mouseX, mouseY, color);
        } else {
            HunterAtlasTarget target = canvas.target(atlas);
            String terrain = canvas.terrainLabel(atlas);
            String automatic = target.kind() == HunterAtlasTarget.Kind.LOOK_POINT ? atlas.botVisitText().apply(target.cell()) : null;
            String label = automatic != null ? automatic : target.kind() == HunterAtlasTarget.Kind.LOOK_POINT && !targetShown.getAsBoolean() ? terrain : target.hoverLabel(terrain);
            shortTooltip(label, mouseX, mouseY, TEXT_COLOR);
        }
    }

    private static String sources(HunterAtlasBadge badge) {
        if (badge == null || !badge.fused()) return "";
        StringBuilder listed = new StringBuilder(badge.kind() == HunterAtlasBadge.Kind.CHIP ? "\n+N counts markers, not groups\nGroups:" : "\nGroups:");
        List<HunterAtlasScene.Group> parts = badge.sources();
        for (int index = 0; index < Math.min(MAX_SOURCES, parts.size()); index++) {
            listed.append(' ').append(HunterAtlasGroupLabel.badge(parts.get(index)).label());
        }
        if (parts.size() > MAX_SOURCES) listed.append(" +").append(parts.size() - MAX_SOURCES).append(" more");
        return listed.toString();
    }

    private void drawAtlas(GuiGraphicsExtractor context, HunterAtlasCanvas canvas, HunterGroundPoint mouse, HunterAtlasCanvas.Layer layer) {
        HunterDimension shown = dimension.get();
        context.enableScissor(0, top(), screen.width, Math.max(top() + 1, screen.height - bottom()));
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, shown);
        canvas.highways(highwayLines, shown);
        canvas.drawTerrain(atlas, 1);
        if (overlay.getAsBoolean()) canvas.overlayBands(HunterAtlasMaps.atlas(server, shown.opposite()), shown.opposite().project(1));
        canvas.drawLines(atlas, 1, layer);
        if (mouse.z() >= top() && mouse.z() < screen.height - bottom()) {
            if (targetShown.getAsBoolean()) canvas.highlight(atlas, canvas.target(atlas), HunterMapTheme.HOVER_OUTLINE);
            else if (selectShown.getAsBoolean()) highlightBranch(canvas, atlas);
        }
        canvas.selectionPlan(HunterSelectionView.shown(server), shown);
        canvas.glyphs().activity(HunterActivity.current(server), shown, 1);
        drawPlayer(canvas);
        context.disableScissor();
    }

    private void highlightBranch(HunterAtlasCanvas canvas, HunterAtlas atlas) {
        HunterAtlasTarget target = canvas.target(atlas);
        if (target.kind() == HunterAtlasTarget.Kind.BRANCH || target.kind() == HunterAtlasTarget.Kind.TRAIL_CELL) canvas.highlight(atlas, target, HunterMapTheme.HOVER_OUTLINE);
    }

    private HunterGroundPoint playerOnMap() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return null;
        return HunterPlayerProjection.onMapOf(dimension.get(), HunterDimension.from(client.level.dimension().identifier().toString()), client.player.getX(), client.player.getZ());
    }

    private void drawPlayer(HunterAtlasCanvas canvas) {
        Minecraft client = Minecraft.getInstance();
        HunterGroundPoint position = playerOnMap();
        if (position == null) return;
        if (dimension.get() == HunterDimension.from(client.level.dimension().identifier().toString())) canvas.glyphs().player(position, Math.toRadians(client.player.getYRot() + 90), 1);
        else canvas.glyphs().projectedPlayer(position);
    }

    private void shortTooltip(String shown, int mouseX, int mouseY, int color) { HunterMapTooltip.showBounded(text.get(), shown, mouseX, mouseY, color); }
}
