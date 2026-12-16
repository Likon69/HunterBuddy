package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemoryStore;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisits;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapFont;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapUiScale;
import com.hunterbuddy.behavior.hunter.map.scale.HunterScaledScreen;
import com.hunterbuddy.behavior.hunter.map.xaero.HunterXaeroView;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterLineZone;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineVisitRefusals;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterMapVisitNumbers;
import com.hunterbuddy.behavior.hunter.map.badges.HunterAtlasBadge;
import com.hunterbuddy.behavior.hunter.map.badges.HunterGroupClickDecision;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapControlState;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapDimensionView;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapEscape;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapFooterBar;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapMouse;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapSelectionClearing;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTool;
import com.hunterbuddy.behavior.hunter.map.controls.HunterMapTrailLegend;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapDataEntries;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapMenu;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapMenus;
import com.hunterbuddy.behavior.hunter.map.menus.HunterMapPopup;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapActionsPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapBotDetailsPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapBotPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapFoundPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapGroupPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapLegend;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapOrderPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPointsPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapReadOnlyPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapSelectionPanel;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonStyle;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapIcons;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineCoverage;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotStatus;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

public final class HunterMapScreen extends HunterScaledScreen {
    private static final java.util.Set<String> SAVED_AREAS_READ = new java.util.HashSet<>();
    private static final int LAVA_MENU_GAP = 4;
    private static final long BOT_REFUSAL_MS = 4000;
    private static final int STOP_WIDTH = 76;
    private static final int MARGIN = HunterMapLayout.MARGIN;
    private static final int TITLE_GAP = 2 * HunterMapButtonMetrics.ACTION_PADDING;

    private final HunterMapSelectionClearing clearing = new HunterMapSelectionClearing(this::clearSelectionState, this::cancelOrders);
    private final HunterMapLook looks;
    private final HunterMapCellPoints cellPoints;
    private final HunterMapViewport viewport = new HunterMapViewport(this::mapTop, this::viewChanged);
    private final String server;
    private HunterDimension dimension;
    private boolean overlay;

    private final HunterMapBranchSelection selection = new HunterMapBranchSelection();
    private final HunterMapAreaSelection area = new HunterMapAreaSelection();
    private final HunterMapTargetSelection targetSelection = new HunterMapTargetSelection();

    private final HunterMapLayers layers = new HunterMapLayers();
    private final HunterMapTrailLegend trailLegend = new HunterMapTrailLegend(this::dimensionView, () -> overlay);
    private HunterMapToolbar toolbar;
    private final HunterMapPauseButton pauseButton = new HunterMapPauseButton(() -> unlessPlacing("pause", HunterBotPause::toggle));
    private final HunterMapEdgeButton closeButton = new HunterMapEdgeButton(() -> "\u00d7", () -> HunterMapButtonStyle.PLAIN, this::close, "");
    private HunterMapEdgeButton powerButton;
    private HunterMapBotControls botControls;
    private final HunterMapConfirmations confirmations = new HunterMapConfirmations();
    private final HunterMapMenus menus = new HunterMapMenus(confirmations::reset);

    private HunterMapPanels panels;
    private final HunterMapActions actions;
    private final HunterMapVisible visible;
    private final HunterMapRender rendering;
    private final HunterMapPointer pointer;
    private final HunterMapVisits visits;
    private final HunterMapPointPlacement pointPlacement;
    private boolean followBot;
    private int mapTop = HunterMapLayout.TOP;

    private HunterMapScreen(String server, HunterDimension dimension) {
        super(Text.literal("HunterBot atlas"));
        this.server = server;
        this.dimension = dimension;
        visits = HunterMapVisits.forMap(server, () -> this.dimension);
        pointPlacement = new HunterMapPointPlacement(() -> this.dimension, this::pointsEditable, new PlacementCorridor(), visits, line -> HunterBuddyAddon.LOG.info("HunterBot " + line));
        rendering = new HunterMapRender(new HunterMapRender.Sources(server, () -> this.dimension, () -> overlay,
            () -> pointPlacement.active() ? null : chosenTarget(), () -> pointPlacement.hasClickedCell() ? pointPlacement.clickedCell() : null, badge -> viewport.separates(badge.group().marks(), frame())),
            new HunterMapRender.Display(this, () -> textRenderer, this::view, () -> showsThePlayersDimension() && !menusOpen(), () -> selectable() && !menusOpen(),
                new HunterMapFooterBar.Commands(this::orderActive, this::cancelOrder, this::openLava, () -> toggleMenu(HunterMapMenus.Kind.HELP))), selection, area);
        pointer = new HunterMapPointer(new HunterMapPointer.Host(this, () -> panels, this::bottom, new HunterMapPointer.Targets() {
            @Override public void select(Click click) { HunterMapScreen.this.select(click); }
            @Override public void selectArea(Click click) { HunterMapScreen.this.selectArea(click); }
            @Override public void stopFollowing() { followBot = false; }
        }), viewport, area);
        visible = new HunterMapVisible(server, () -> this.dimension, viewport, layers, selection, this::view);
        actions = new HunterMapActions(server, () -> this.dimension, selection, confirmations, visible, clearing::forgetOnly, targetSelection::clear);
        selection.restore(server, dimension);
        showSavedArea(server);
        viewport.centerOnPlayer(dimension, HunterMapViewport.Cause.FOLLOW);
        cellPoints = new HunterMapCellPoints(viewport, rendering::grid, this::frame, server, () -> this.dimension, visits);
        looks = new HunterMapLook(viewport, rendering::grid, this::frame, this::botOnMap, () -> followBot = false);
    }

    private static void showSavedArea(String server) {
        if (!SAVED_AREAS_READ.add(server)) return;
        HunterMemoryStore.open(HunterBuddyAddon.LOG::info).loadPilotState(server).thenAcceptAsync(state -> {
            if (state.area() != null && !HunterMapOrders.areaOrder(server) && !HunterMapOrders.areaCancelQueued(server)) HunterMapOrders.showArea(server, state.area());
        }, MinecraftClient.getInstance());
    }

    public static void open() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        HunterDimension dimension = playersDimension();
        if (dimension != null) client.setScreen(new HunterMapScreen(HunterWorldSession.serverOf(client), dimension));
    }

    @Override
    protected void populate() {
        HunterXaeroView.instance().returned();
        closeMenus();
        registerMenus();
        buildToolbar();
        powerButton = new HunterMapEdgeButton(HunterMapPower::label, HunterMapPower::style, () -> HunterMapPower.on() ? HunterMapIcons.STOP : HunterMapIcons.NONE, () -> unlessPlacing("power", () -> HunterMapPower.toggle(this.server)), "").minWidth(STOP_WIDTH);
        botControls = new HunterMapBotControls(List.of(new HunterMapBotButton(() -> "Land & Stop", HunterMapPower::on, () -> unlessPlacing("land-and-stop", actions::land))));
        if (panels == null) buildPanels();
        prepareLayout();
    }

    private void buildToolbar() {
        toolbar = new HunterMapToolbar(List.of(
            new HunterMapButton(HunterMapTool.DIMENSION, () -> dimensionName(), () -> menus.isOpen(HunterMapMenus.Kind.DIMENSION), () -> toggleMenu(HunterMapMenus.Kind.DIMENSION), HunterMapIcons.CHEVRON),
            new HunterMapButton(HunterMapTool.CENTER, () -> "Center on the bot", () -> false, this::centerOnPlayer, HunterMapIcons.CENTER),
            new HunterMapButton(HunterMapTool.TRACK, () -> "Track the bot", () -> followBot, () -> followBot = !followBot, HunterMapIcons.TRACK),
            new HunterMapButton(HunterMapTool.LAYERS, () -> "Layers", () -> menus.isOpen(HunterMapMenus.Kind.LAYERS), () -> toggleMenu(HunterMapMenus.Kind.LAYERS), HunterMapIcons.LAYERS),
            new HunterMapButton(HunterMapTool.OVERLAY, () -> "Overlay other trails: " + (overlay ? "on" : "off"), () -> overlay, () -> overlay = !overlay, HunterMapIcons.OVERLAY),
            new HunterMapButton(HunterMapTool.HELP, () -> "Help", () -> menus.isOpen(HunterMapMenus.Kind.HELP), () -> toggleMenu(HunterMapMenus.Kind.HELP), HunterMapIcons.HELP),
            new HunterMapButton(HunterMapTool.DATA, () -> "Map data", () -> menus.isOpen(HunterMapMenus.Kind.DATA), () -> toggleMenu(HunterMapMenus.Kind.DATA), HunterMapIcons.CHEVRON),
            new HunterMapButton(HunterMapTool.XAERO, () -> "Open in Xaero", () -> false, this::openInXaero),
            new HunterMapButton(HunterMapTool.CROSS_LOOK_HERE, actions::crossLookHereLabel, () -> false, actions::crossLookHere),
            new HunterMapButton(HunterMapTool.HIDE_COORDINATES, () -> "Hide coords", CoordinateCensor::active, CoordinateCensor::toggle),
            new HunterMapButton(HunterMapTool.UI_SMALLER, () -> "UI -", () -> false, () -> { HunterMapUiScale.smaller(); rescale(); }),
            new HunterMapButton(HunterMapTool.UI_LARGER, () -> "UI +", () -> false, () -> { HunterMapUiScale.larger(); rescale(); })), textRenderer, menus::beforeControl);
    }

    private HunterMapControlState controlsState() { return HunterMapControlState.from(HunterBotStatus.current()); }

    private List<HunterMapPopup.Item> dimensionChoices() {
        return List.of(new HunterMapPopup.Item("Nether", HunterMapButtonStyle.SECONDARY, () -> chooseDimension(HunterDimension.NETHER)),
            new HunterMapPopup.Item("Overworld", HunterMapButtonStyle.SECONDARY, () -> chooseDimension(HunterDimension.OVERWORLD)));
    }

    private List<HunterMapPopup.Item> lavaChoices() {
        return List.of(new HunterMapPopup.Item(HunterLavaFlowSwitch.label(), HunterMapButtonStyle.SECONDARY, HunterLavaFlowSwitch::toggle),
            new HunterMapPopup.Item(HunterSeenPortalSwitch.label(), HunterMapButtonStyle.SECONDARY, HunterSeenPortalSwitch::toggle),
            new HunterMapPopup.Item(HunterTrailKindSwitch.label(), HunterMapButtonStyle.SECONDARY, HunterTrailKindSwitch::toggle));
    }

    private void chooseDimension(HunterDimension chosen) { if (dimension != chosen) flipDimension(); closeMenus(); }

    private void registerMenus() {
        menus.register(HunterMapMenus.Kind.DIMENSION, new HunterMapPopup("VIEWING DIMENSION", this::dimensionChoices));
        menus.register(HunterMapMenus.Kind.LAYERS, new HunterMapLayersMenu(layers));
        menus.register(HunterMapMenus.Kind.DATA, new HunterMapPopup("MAP DATA", this::dataChoices));
        menus.register(HunterMapMenus.Kind.HELP, new HunterMapLegend());
        menus.register(HunterMapMenus.Kind.LAVA_FLOW, new HunterMapPopup("LAVA FLOW ANALYSIS", this::lavaChoices));
    }

    private boolean menusOpen() { return menus.isOpen(); }

    private void closeMenus() { menus.close(); }

    private void viewChanged() { menus.close(); confirmations.reset(); }

    private List<HunterMapPopup.Item> dataChoices() { return HunterMapDataEntries.of(actions, this::showsThePlayersDimension); }

    private boolean orderActive() { return actions.orderActive(); }

    private void huntArea() {
        actions.huntArea(area.selected());
        area.clear();
    }

    private void cancelArea() {
        if (HunterMapOrders.areaOrder(server))
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL_AREA, List.of()));
    }

    private void cancelOrder() { area.clear(); actions.cancel(); }

    private void openLava(int left) { menus.toggle(HunterMapMenus.Kind.LAVA_FLOW, new HunterMapMenu.Anchor(left, height - HunterMapFooterBar.HEIGHT - HunterMapPopup.height(textRenderer, lavaChoices().size()) - LAVA_MENU_GAP, width), textRenderer); }

    private void toggleMenu(HunterMapMenus.Kind kind) { menus.toggle(kind, toolbar.anchor(kind.tool(), width), textRenderer); }

    private int mapTop() { return mapTop; }

    private void prepareLayout() {
        rendering.prepare();
        int globalLeft = pauseButton.visible() ? pauseButton.left(textRenderer, pauseRight())
            : botControls.left(textRenderer, powerButton.left(textRenderer, powerRight()) - HunterMapEdgeButton.GAP);
        toolbar.prepare(width - MARGIN, MARGIN * 2 + HunterMapFont.width(textRenderer, "HUNTERBOT") + TITLE_GAP, globalLeft - HunterMapEdgeButton.GAP - stateWidth());
        mapTop = barBottom() + (!showsThePlayersDimension() || pointPlacement.active() ? HunterMapLayout.CONTEXT_STATUS_HEIGHT : 0);
    }

    private void buildPanels() {
        visits.refreshStored();
        var order = new HunterMapOrderPanel(() -> HunterActivity.current(server), () -> HunterMapOrders.last(server));
        var trailSelection = new HunterMapSelectionPanel(
            new HunterMapSelectionPanel.Selection(selection.ids(), selection.lengths(), () -> HunterSelectionView.shown(server), () -> dimension),
            new HunterMapSelectionPanel.Commands(actions::followSelection, this::clearSelection, actions::crossFollowSelection, actions::crossFollowLabel),
            new HunterMapSelectionPanel.Display(this::selectable, this::showsThePlayersDimension, () -> HunterLineCoverage.panel(server), () -> HunterAtlasMaps.atlas(server, dimension).plan()),
            new HunterMapSelectionPanel.Area(area::selected, this::huntArea, () -> HunterMapOrders.areaView(server), this::cancelArea));
        panels = new HunterMapPanels(List.of(
            new HunterMapBotPanel(() -> HunterActivity.current(server), new HunterMapBotPanel.Controls(HunterBotStatus::current, actions::orderActive, this::cancelOrder), order::summary),
            new HunterMapActionsPanel(this::chosenTarget, target -> HunterMapActionEntries.of(target, actions, showsThePlayersDimension()), this::showsThePlayersDimension),
            trailSelection
        ), List.of(
            new HunterMapReadOnlyPanel(this::dimensionView, this::selectable, this::viewBotDimension),
            new HunterMapBotDetailsPanel(() -> HunterActivity.current(server), HunterBotStatus::current),
            order,
            trailSelection.details(),
            new HunterMapGroupPanel(() -> targetSelection.group(dimension), this::chooseMark, () -> HunterAtlasMaps.atlas(server, dimension), this::showsThePlayersDimension),
            new HunterMapPointsPanel(() -> HunterMapVisitNumbers.of(HunterAtlasMaps.atlas(server, dimension).visits()), pointPlacement, this::pointsEditable,
                cell -> HunterAtlasMaps.atlas(server, dimension).botVisitText().apply(cell) != null),
            new HunterMapFoundPanel(() -> HunterAtlasMaps.atlas(server, dimension), () -> dimension, layers, this::zoneBranches, this::goTo)));
    }

    private Set<String> zoneBranches() {
        if (!selection.ids().isEmpty()) return selection.ids();
        String followed = HunterAtlasMaps.atlas(server, dimension).followed();
        return followed == null ? Set.of() : Set.of(followed);
    }

    private void goTo(HunterAtlasData.Mark mark) {
        viewport.focusMark(mark);
        followBot = false;
        if (showsThePlayersDimension() && !mark.marker().portal()) chooseMark(mark);
    }

    private HunterAtlasTarget chosenTarget() {
        return showsThePlayersDimension() ? targetSelection.target(dimension, HunterAtlasMaps.atlas(server, dimension).visits()::contains) : null;
    }

    private void chooseMark(HunterAtlasData.Mark mark) {
        if (!showsThePlayersDimension()) return;
        confirmations.reset();
        targetSelection.choose(dimension, HunterAtlasTarget.ofMark(mark));
        panels.revealTop();
    }

    private void clearSelection() { clearing.clearAndCancel(); }

    private void clearSelectionState() {
        area.clear();
        pointPlacement.cancel();
        targetSelection.clear();
        confirmations.reset();
        selection.clearAll();
        HunterMapSelection.clear(server);
        for (HunterDimension each : HunterDimension.values()) {
            HunterAtlasMaps.atlas(server, each).plan(HunterAtlasPlan.NONE);
            HunterAtlasMaps.atlas(server, each).lineOfOtherDimension(HunterAtlasPlan.NONE);
            HunterAtlasMaps.atlas(server, each).visits(Set.of());
        }
        HunterBuddyAddon.LOG.info("HunterBot MAP_SELECTION_CLEARED reason=user");
    }

    private void cancelOrders() { HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of())); }

    @Override
    public void tick() {
        pointPlacement.refresh();
        HunterAtlasMaps.atlas(server, dimension);
        HunterAtlasMaps.refresh(server);
        HunterMapVeil.instance().refresh(server);
    }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void removed() { pointPlacement.cancel(); rendering.close(); }

    @Override
    protected void paint(DrawContext context, int mouseX, int mouseY, float delta) {
        prepareLayout();
        if (followBot) followPlayer();
        var mouse = new HunterMapMouse(mouseX, mouseY);
        HunterAtlasCanvas canvas = rendering.drawMap(context, mouseX, mouseY,
            showsThePlayersDimension() ? HunterAtlasCanvas.Layer.PRIMARY : HunterAtlasCanvas.Layer.READ_ONLY);
        canvas.selected(pointPlacement.active() ? null : chosenTarget());
        if (pointPlacement.hasClickedCell()) canvas.selectedCell(pointPlacement.clickedCell());
        rendering.drawBadges(context, canvas, mouseX, mouseY);
        if (pointPlacement.refusalVisible(System.currentTimeMillis())) canvas.refusal(pointPlacement.refusedCell(), HunterMapTheme.DESTRUCTIVE_TEXT);
        var botRefusal = HunterLineVisitRefusals.recent(server, System.currentTimeMillis(), BOT_REFUSAL_MS);
        if (botRefusal != null) canvas.refusal(botRefusal.cell(), HunterMapTheme.DESTRUCTIVE_TEXT);
        drawPanels(context, mouse);
        renderWidgets(context, mouseX, mouseY, delta);
        drawControls(context, mouse);
        drawMenus(context, mouse);
        drawTooltips(context, canvas, mouse);
    }

    private void drawPanels(DrawContext context, HunterMapMouse mouse) {
        panels.layoutTop(mapTop());
        trailLegend.draw(context, textRenderer, new HunterMapTrailLegend.Bounds(width, mapTop(), height - bottom()));
        panels.draw(new HunterMapPanels.Surface(context, textRenderer, width, height - bottom()), mouse);
    }

    private void drawControls(DrawContext context, HunterMapMouse mouse) {
        drawHeader(context);
        toolbar.draw(context, mouse.x(), mouse.y());
        pauseButton.draw(context, textRenderer, pauseRight(), mouse);
        powerButton.draw(context, textRenderer, powerRight(), mouse);
        closeButton.draw(context, textRenderer, closeRight(), mouse);
        botControls.draw(context, textRenderer, powerButton.left(textRenderer, powerRight()) - HunterMapEdgeButton.GAP, mouse);
    }

    private void drawMenus(DrawContext context, HunterMapMouse mouse) {
        menus.draw(new HunterMapMenu.Display(context, textRenderer, width, height, mouse));
    }

    private void drawTooltips(DrawContext context, HunterAtlasCanvas canvas, HunterMapMouse mouse) {
        if (!menusOpen() && !panels.contains(mouse.x(), mouse.y()) && !trailLegend.contains(mouse.x(), mouse.y()) && mouse.y() >= mapTop() && mouse.y() < height - bottom()) {
            rendering.drawTooltip(canvas, mouse.x(), mouse.y());
        }
        if (!menusOpen()) rendering.drawStatusTooltip(context, mouse.x(), mouse.y());
    }

    private int barBottom() { return toolbar.bottom() + HunterMapButtonMetrics.TOP; }

    private void drawHeader(DrawContext context) {
        context.fill(0, 0, width, mapTop(), HunterMapTheme.SCREEN_BACKGROUND);
        context.fill(0, 0, width, barBottom(), HunterMapTheme.BAR);
        int controlsLeft = pauseButton.visible() ? pauseButton.left(textRenderer, pauseRight()) : powerButton.left(textRenderer, powerRight());
        HunterMapFont.draw(context, textRenderer, Text.literal(HunterMapFont.trim(textRenderer, "HUNTERBOT", Math.max(0, controlsLeft - MARGIN * 2))).formatted(Formatting.BOLD), MARGIN * 2,
            (HunterMapButtonMetrics.BAR - HunterMapFont.height(textRenderer)) / 2 + 1, HunterMapTheme.TITLE);
        drawState(context, controlsLeft);
        var botRefusal = HunterLineVisitRefusals.recent(server, System.currentTimeMillis(), BOT_REFUSAL_MS);
        String contextLabel = pointPlacement.active() ? botRefusal != null ? "POINT REFUSED BY THE LINE: " + botRefusal.reason() + " | Esc: done" : pointPlacement.message()
            : !showsThePlayersDimension() ? readOnlyLabel() : "";
        if (!contextLabel.isEmpty()) HunterMapFont.draw(context, textRenderer, HunterMapFont.trim(textRenderer, contextLabel, width - MARGIN * 2), MARGIN,
            mapTop() - HunterMapLayout.CONTEXT_STATUS_HEIGHT, pointPlacement.active() && (botRefusal != null || pointPlacement.status() == HunterMapPointPlacement.Status.OUTSIDE_CORRIDOR)
                ? HunterMapTheme.DESTRUCTIVE_TEXT : HunterMapTheme.HIGHLIGHT);
    }

    private void drawState(DrawContext context, int controlsLeft) {
        HunterMapControlState state = controlsState();
        int color = switch (state) {
            case RUNNING -> HunterMapTheme.STATE_RUNNING;
            case PAUSED, LANDING -> HunterMapTheme.HIGHLIGHT;
            case STOPPED -> HunterMapTheme.TEXT_DIM;
        };
        int textLeft = controlsLeft - HunterMapEdgeButton.GAP - HunterMapFont.width(textRenderer, state.label());
        int middle = HunterMapButtonMetrics.BAR / 2;
        HunterMapFont.draw(context, textRenderer, state.label(), textLeft, middle - HunterMapFont.height(textRenderer) / 2 + 1, color);
        HunterMapIcons.DOT.draw(context, textLeft - HunterMapIcons.SIZE / 2 - 2, middle, color);
    }

    private int stateWidth() { return HunterMapFont.width(textRenderer, controlsState().label()) + HunterMapIcons.SIZE + HunterMapEdgeButton.GAP; }

    public static Set<String> selected(HunterDimension dimension) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof HunterMapScreen screen) || !screen.server.equals(HunterWorldSession.serverOf(client))) return Set.of();
        return screen.selection.selected(screen.dimension, dimension, screen.server);
    }

    private int closeRight() { return width - HunterMapLayout.MARGIN; }

    private int powerRight() { return closeButton.left(textRenderer, closeRight()) - HunterMapEdgeButton.GAP; }

    private int pauseRight() { return botControls.left(textRenderer, powerButton.left(textRenderer, powerRight()) - HunterMapEdgeButton.GAP) - HunterMapEdgeButton.GAP; }

    private int bottom() { return rendering.bottom(); }

    private HunterMapViewport.Frame frame() { return new HunterMapViewport.Frame(width, height, bottom()); }

    private HunterAtlasCanvas.View view() { return viewport.view(frame(), layers); }

    private static HunterDimension playersDimension() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? null : HunterDimension.from(client.world.getRegistryKey().getValue().toString());
    }

    private boolean selectable() {
        var atlas = HunterAtlasMaps.atlas(server, dimension);
        return dimensionView().selectable() && !atlas.lineHere() && !atlas.lineThere();
    }

    private String readOnlyLabel() {
        return selectable() ? "READ ONLY - only branch selection and Cross and follow selection are allowed here"
            : "READ ONLY - view the bot dimension to issue orders";
    }

    private HunterMapDimensionView dimensionView() { return new HunterMapDimensionView(dimension, playersDimension()); }

    private boolean showsThePlayersDimension() { return dimensionView().editable(); }

    private boolean pointsEditable() {
        var atlas = HunterAtlasMaps.atlas(server, dimension);
        return HunterMapPointsAccess.editable(showsThePlayersDimension(), !selection.ids().isEmpty(), atlas.lineHere(), atlas.lineThere());
    }

    private final class PlacementCorridor implements HunterMapPointPlacement.Corridor {
        @Override public boolean contains(long cell) { return inCorridor(cell); }

        @Override public String describe(long cell) { return HunterLineZone.describe(server, dimension, cell); }
    }

    private boolean inCorridor(long cell) {
        var atlas = HunterAtlasMaps.atlas(server, dimension);
        if (atlas.lineHere()) return HunterLineZone.contains(server, dimension, cell);
        if (!atlas.lineThere()) return atlas.inCorridor(cell);
        return HunterAtlasMaps.atlas(server, dimension.opposite()).inCorridor(HunterLineVisits.projected(cell, dimension.project(1)));
    }

    private void viewBotDimension() { if (playersDimension() != null && !showsThePlayersDimension()) flipDimension(); }

    private void select(Click click) {
        HunterAtlasCanvas probe = new HunterAtlasCanvas(null, textRenderer, view(), new HunterGroundPoint(click.x(), click.y()), Set.of(), null).groupHits(rendering.badges());
        if (pointPlacement.active()) { pointPlacement.place(probe.cellAt(new HunterGroundPoint(click.x(), click.y()))); return; }
        if (!selectable() && !showsThePlayersDimension()) return;
        confirmations.reset();
        area.clear();
        HunterAtlasTarget picked = probe.target(HunterAtlasMaps.atlas(server, dimension));
        if (showsThePlayersDimension()) targetSelection.choose(dimension, picked);
        panels.revealTop();
        HunterAtlasCanvas.Hover hit = probe.hit(HunterAtlasMaps.atlas(server, dimension));
        if (selectable()) selection.chooseLine(hit == null ? null : hit.line(), (click.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, server, dimension);
        noteSelection(click, "reason=" + (hit == null ? "empty" : "branch") + " target=" + picked.kind()
            + (picked.kind() == HunterAtlasTarget.Kind.MARK ? " mark=" + picked.mark().id() + " marker=" + picked.mark().marker() : "") + " " + probe.hitReport());
    }

    public static void mcpSelection(String server, HunterDimension dimension, List<String> ids, Map<String, Double> lengths) {
        HunterMapSelection.set(server, dimension, ids, lengths);
        if (MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen && screen.server.equals(server)) {
            screen.selection.acceptSelection(screen.dimension, dimension, HunterMapSelection.get(server, dimension),
                HunterMapSelection.lengths(server, dimension));
        }
    }

    private void selectArea(Click click) {
        if (!selectable() && !showsThePlayersDimension()) return;
        HunterAtlasCanvas probe = new HunterAtlasCanvas(null, textRenderer, view(), new HunterGroundPoint(click.x(), click.y()), Set.of(), null).groupHits(rendering.badges());
        area.remember(dimension, probe);
        List<HunterAtlasData.Line> branches = selectable() ? area.branches(HunterAtlasMaps.atlas(server, dimension), probe) : List.of();
        if (selectable()) selection.chooseLines(branches, (click.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, server, dimension);
        confirmations.reset();
        HunterAtlasTarget pointed = probe.target(HunterAtlasMaps.atlas(server, dimension));
        if (showsThePlayersDimension()) targetSelection.choose(dimension, branches.isEmpty() ? pointed : new HunterAtlasTarget(HunterAtlasTarget.Kind.BRANCH, null, branches.getFirst(), pointed.cell()));
        panels.revealTop();
        noteSelection(click, "reason=area branches=" + branches.size());
    }

    private void noteSelection(Click click, String reason) {
        HunterBuddyAddon.LOG.info("HunterBot MAP_SELECT click=" + Math.round(click.x()) + "," + Math.round(click.y()) + " dimension=" + dimension
            + " scale=" + viewport.scale() + " " + reason + " selected=" + (selection.ids().isEmpty() ? "none" : String.join(",", selection.ids())));
    }

    private void flipDimension() {
        pointPlacement.cancel();
        targetSelection.clear();
        confirmations.reset();
        viewport.projectCenter(dimension);
        area.clear();
        selection.rememberDimension(dimension);
        dimension = dimension.opposite();
        selection.restoreDimension(server, dimension);
        visits.refreshStored();
    }

    private String dimensionName() { return dimension == HunterDimension.NETHER ? "Nether" : "Overworld"; }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            var state = new HunterMapEscape.State(pointPlacement.active(), menusOpen(), chosenTarget() != null || targetSelection.group(dimension) != null || area.selected() != null || !selection.ids().isEmpty());
            switch (HunterMapEscape.next(state)) {
                case PLACEMENT -> { pointPlacement.cancel(); return true; }
                case MENU -> { closeMenus(); return true; }
                case SELECTION -> { area.clear(); targetSelection.clear(); confirmations.reset(); selection.clear(); return true; }
                case CLOSE -> { return super.keyPressed(input); }
            }
        }
        return super.keyPressed(input);
    }

    @Override
    protected boolean clicked(Click click, boolean doubled) {
        prepareLayout();
        boolean menuWasOpen = menusOpen();
        if (rendering.clickStatus(click)) return swallowed("bar:status", click);
        String control = clickControls(click);
        if (control != null) return swallowed("bar:" + control, click);
        if (clickMenus(click)) return swallowed("menu", click);
        if (menuWasOpen) return swallowed("menu", click);
        if (panels.click(click, width)) return swallowed("panel", click);
        if (trailLegend.contains(click.x(), click.y())) return swallowed("widget", click);
        if (chooseGroupAt(click)) return true;
        if (click.button() != HunterMapPointer.RIGHT_BUTTON && widgetsClicked(click, doubled)) return swallowed("widget", click);
        return pointer.begin(click);
    }

    private void unlessPlacing(String control, Runnable action) {
        boolean placing = pointPlacement.active();
        HunterBuddyAddon.LOG.info("HunterBot MAP_CONTROL_CLICK control=" + control + " placing=" + placing + " result=" + (placing ? "left-placing" : "run"));
        if (placing) pointPlacement.cancel();
        else action.run();
    }

    private boolean swallowed(String by, Click click) {
        if (pointsEditable() || pointPlacement.status() != HunterMapPointPlacement.Status.IDLE) {
            HunterBuddyAddon.LOG.info("HunterBot MAP_POINT_CLICK result=swallowed by=" + by + " placing=" + (pointPlacement.status() != HunterMapPointPlacement.Status.IDLE) + " dim=" + dimension + " at=" + Math.round(click.x()) + "," + Math.round(click.y()) + " mapTop=" + mapTop);
        }
        return true;
    }

    private boolean clickMenus(Click click) { return menus.click(click, textRenderer); }

    private String clickControls(Click click) {
        int botRight = powerButton.left(textRenderer, powerRight()) - HunterMapEdgeButton.GAP;
        String global = closeButton.click(click, textRenderer, closeRight()) ? "close" : powerButton.click(click, textRenderer, powerRight()) ? "power"
            : pauseButton.click(click, textRenderer, pauseRight()) ? "pause" : botControls.click(click, textRenderer, botRight) ? "bot-controls" : null;
        if (global != null) { menus.close(); return global; }
        return toolbar.click(click) ? "toolbar" : null;
    }

    private boolean chooseGroupAt(Click click) {
        if (!(pointer.inMapArea(click) || rendering.docked(click.x(), click.y())) || click.button() != 0 || pointPlacement.active()) return false;
        HunterAtlasBadge badge = rendering.badges().badgeAt(click.x(), click.y());
        var decision = rendering.decision(badge);
        if (decision == HunterGroupClickDecision.NOTHING) return false;
        long selectable = badge.group().marks().stream().filter(mark -> !mark.marker().portal()).count();
        if (selectable > 1) noteSelection(click, "reason=marker-group markers=" + selectable);
        if (decision == HunterGroupClickDecision.PANEL) { confirmations.reset(); targetSelection.chooseGroup(dimension, badge.group()); panels.revealTop(); }
        else viewport.focusMarks(badge.group().marks(), frame());
        return true;
    }

    @Override
    protected boolean dragged(Click click, double dx, double dy) {
        if (!pointer.tracks(click)) return widgetsDragged(click, dx, dy);
        pointer.dragged(click, dx, dy);
        return true;
    }

    @Override
    protected boolean released(Click click) {
        pointer.released(click);
        return widgetsReleased(click);
    }

    @Override
    protected boolean scrolled(double x, double y, double horizontal, double vertical) {
        if (menus.scroll(vertical)) return true;
        if (panels.scroll(x, y, vertical)) return true;
        if (!pointer.scrolled(x, y, vertical)) return widgetsScrolled(x, y, horizontal, vertical);
        return true;
    }

    private void followPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && showsThePlayersDimension()) viewport.centerOnPlayer(dimension, HunterMapViewport.Cause.FOLLOW);
    }

    private void openInXaero() {
        HunterXaeroView.Result result = HunterXaeroView.instance().open(this, dimension, playersDimension(), viewport.center());
        HunterBuddyAddon.LOG.info("HunterBot XAERO_VIEW state=" + (result.done() ? "open" : "refused") + " reason=" + result.reason() + " viewing=" + dimension + " player=" + playersDimension());
    }

    public static String openInXaeroFromMcp() {
        if (!(MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen)) return HunterXaeroView.instance().active() ? "already-open" : "hunter-map-not-open";
        screen.openInXaero();
        return HunterXaeroView.instance().active() ? "open" : "refused";
    }

    void showBot(int direction, int maxRadiusChunks) {
        followBot = true;
        viewport.centerOnPlayer(dimension, HunterMapViewport.Cause.FOLLOW);
        viewport.stepZoom(direction, maxRadiusChunks, frame());
    }

    void showDimension(HunterDimension chosen, int maxRadiusChunks) {
        chooseDimension(chosen);
        showBot(0, maxRadiusChunks);
    }

    String dimensionLabel() { return dimensionName(); }

    void numberBadges(boolean on) { rendering.badges().numbering(on); }

    boolean focusNumber(int number, int maxRadiusChunks) {
        HunterAtlasBadge badge = rendering.badges().numbered(number);
        if (badge == null) return false;
        followBot = false;
        viewport.focusMarks(badge.group().marks(), frame());
        viewport.stepZoom(0, maxRadiusChunks, frame());
        return true;
    }

    String lookCell(String cell, int maxRadiusChunks) { return looks.look(cell, maxRadiusChunks); }

    String zoomCell(String cell, int maxRadiusChunks) { return looks.zoomCell(cell, maxRadiusChunks); }

    String pointCell(String cell) { return cellPoints.point(cell); }

    String unpointCell(String cell) { return cellPoints.unpoint(cell); }

    String panView(String direction, int maxRadiusChunks) { return looks.pan(direction, maxRadiusChunks); }

    private HunterGroundPoint botOnMap() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player == null ? null : HunterPlayerProjection.onMapOf(dimension, playersDimension(), client.player.getX(), client.player.getZ());
    }

    HunterMapNumberedPoints.Listing numberedPoints(java.util.function.Predicate<HunterAtlasData.Marker> acceptable, int limit) {
        HunterGroundPoint bot = botOnMap();
        return bot == null ? null : HunterMapNumberedPoints.of(rendering.badges(), bot, acceptable, limit, server + "|" + dimension);
    }

    int radiusChunks() { return viewport.radiusChunks(frame()); }

    private void centerOnPlayer() { viewport.centerOnPlayer(dimension, HunterMapViewport.Cause.GESTURE); }

}
