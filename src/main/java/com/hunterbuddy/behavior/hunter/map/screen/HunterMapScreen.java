package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterMapVisitNumbers;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapBotPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapFoundPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapLegend;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapSelectionPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPointsPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapActionsPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapGroupPanel;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineCoverage;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class HunterMapScreen extends Screen {
    private static final int TOP = HunterMapLayout.TOP;
    private static final int MARGIN = HunterMapLayout.MARGIN;
    private static final int RIGHT_BUTTON = 1;

    private final HunterMapViewport viewport = new HunterMapViewport();
    private final String server;
    private HunterDimension dimension;
    private final HunterDimension home;
    private boolean overlay;

    private final HunterMapBranchSelection selection = new HunterMapBranchSelection();
    private final HunterMapAreaSelection area = new HunterMapAreaSelection();
    private final HunterMapTargetSelection targetSelection = new HunterMapTargetSelection();

    private final HunterMapLayers layers = new HunterMapLayers();
    private final HunterMapLayersMenu layersMenu = new HunterMapLayersMenu(layers);
    private final HunterMapLegend legend = new HunterMapLegend();
    private HunterMapToolbar toolbar;
    private final HunterMapPauseButton pauseButton = new HunterMapPauseButton();
    private HunterMapBotControls botControls;
    private final HunterMapConfirmations confirmations = new HunterMapConfirmations();

    private HunterMapPanels panels;
    private final HunterMapActions actions;
    private final HunterMapVisible visible;
    private final HunterMapRender rendering;
    private final HunterMapPointer pointer;
    private final HunterMapVisits visits;
    private final HunterMapPointPlacement pointPlacement;
    private boolean followBot;

    private HunterMapScreen(String server, HunterDimension dimension) {
        super(Text.literal("HunterBot atlas"));
        this.server = server;
        this.dimension = dimension;
        home = dimension;
        visits = HunterMapVisits.forMap(server, () -> this.dimension);
        pointPlacement = new HunterMapPointPlacement(() -> this.dimension, this::showsThePlayersDimension,
            cell -> HunterAtlasMaps.atlas(server, this.dimension).inCorridor(cell), visits);
        rendering = new HunterMapRender(this, () -> textRenderer, server, () -> this.dimension, () -> overlay, this::view, selection, area, () -> panels,
            () -> showsThePlayersDimension() && !layersMenu.isOpen() && !legend.isOpen());
        pointer = new HunterMapPointer(this, viewport, area, () -> panels, this::bottom, new HunterMapPointer.Targets() {
            @Override public void select(Click click) { HunterMapScreen.this.select(click); }
            @Override public void selectArea(Click click) { HunterMapScreen.this.selectArea(click); }
            @Override public void stopFollowing() { followBot = false; }
        });
        visible = new HunterMapVisible(server, () -> this.dimension, viewport, layers, selection, this::view);
        actions = new HunterMapActions(server, () -> this.dimension, selection, confirmations, visible, this::clearSelection);
        selection.restore(server, dimension);
        centerOnPlayer();
    }

    public static void open() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        HunterDimension dimension = playersDimension();
        if (dimension != null) client.setScreen(new HunterMapScreen(HunterWorldSession.serverOf(client), dimension));
    }

    @Override
    protected void init() {
        toolbar = new HunterMapToolbar(List.of(
            new HunterMapButton(() -> "Dimension: " + dimensionName(), () -> false, this::flipDimension),
            new HunterMapButton(() -> "Overlay other trails", () -> overlay, () -> overlay = !overlay),
            new HunterMapButton(() -> "Center", () -> false, this::centerOnPlayer),
            new HunterMapButton(() -> "Fit map", () -> false, this::fit),
            new HunterMapButton(() -> "Track bot", () -> followBot, () -> followBot = !followBot),
            new HunterMapButton(() -> "Layers", layersMenu::isOpen, () -> { legend.close(); layersMenu.toggle(toolbar.left(5), toolbar.bottom() + 2, textRenderer); }),
            new HunterMapButton(() -> "?", legend::isOpen, () -> { layersMenu.close(); legend.toggle(toolbar.left(6), toolbar.bottom() + 2); }),
            new HunterMapButton(() -> "Hide coordinates", CoordinateCensor::active, CoordinateCensor::toggle)), textRenderer);
        botControls = new HunterMapBotControls(List.of(new HunterMapBotButton(() -> "Cancel order", actions::orderActive, actions::cancel),
            new HunterMapBotButton(() -> "Land and stop the bot", () -> true, actions::land)));
        buildPanels();
    }

    private void buildPanels() {
        visits.refreshStored();
        panels = new HunterMapPanels(List.of(
            new HunterMapBotPanel(() -> HunterActivity.current(server)),
            new HunterMapActionsPanel(this::chosenTarget, target -> HunterMapActionEntries.of(target, actions, showsThePlayersDimension()), this::showsThePlayersDimension),
            new HunterMapGroupPanel(this::chosenGroup, this::chooseMark),
            new HunterMapPointsPanel(() -> HunterMapVisitNumbers.of(HunterAtlasMaps.atlas(server, dimension).visits()), pointPlacement, this::showsThePlayersDimension),
            new HunterMapSelectionPanel(selection.ids(), selection.lengths(), () -> HunterSelectionView.shown(server), () -> dimension,
                actions::followSelection, this::clearSelection, actions::crossFollowSelection, actions::crossFollowLabel, this::showsThePlayersDimension, () -> HunterLineCoverage.panel(server)),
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
        if (showsThePlayersDimension()) chooseMark(mark);
    }

    private HunterAtlasTarget chosenTarget() {
        return showsThePlayersDimension() ? targetSelection.target(dimension, HunterAtlasMaps.atlas(server, dimension).visits()::contains) : null;
    }

    private HunterAtlasScene.Group chosenGroup() { return showsThePlayersDimension() ? targetSelection.group(dimension) : null; }

    private void chooseMark(HunterAtlasData.Mark mark) {
        if (!showsThePlayersDimension()) return;
        confirmations.reset();
        targetSelection.choose(dimension, HunterAtlasTarget.ofMark(mark));
        panels.revealTop();
    }

    private void clearSelection() {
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
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
        HunterBuddyAddon.LOG.info("HunterBot MAP_SELECTION_CLEARED reason=user");
    }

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
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (followBot) followPlayer();
        HunterAtlasCanvas canvas = rendering.drawMap(context, mouseX, mouseY,
            showsThePlayersDimension() ? HunterAtlasCanvas.Layer.PRIMARY : HunterAtlasCanvas.Layer.READ_ONLY);
        canvas.selected(chosenTarget());
        panels.draw(context, mouseX, mouseY, width, height - bottom(), textRenderer);
        super.render(context, mouseX, mouseY, delta);
        toolbar.reserveRight(botControls.left(textRenderer, pauseButton.left(textRenderer, width) - 4) - 4);
        toolbar.draw(context, mouseX, mouseY);
        pauseButton.draw(context, textRenderer, width, mouseX, mouseY);
        botControls.draw(context, textRenderer, pauseButton.left(textRenderer, width) - 4, mouseX, mouseY);
        layersMenu.draw(context, mouseX, mouseY, textRenderer);
        legend.draw(context, textRenderer);
        if (!layersMenu.isOpen() && !legend.isOpen() && !panels.contains(mouseX, mouseY) && mouseY >= TOP && mouseY < height - bottom()) {
            rendering.drawTooltip(context, canvas, mouseX, mouseY);
        }
    }

    public static Set<String> selected(HunterDimension dimension) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof HunterMapScreen screen) || !screen.server.equals(HunterWorldSession.serverOf(client))) return Set.of();
        return screen.selection.selected(screen.dimension, dimension, screen.server);
    }

    private int bottom() { return rendering.bottom(); }

    private HunterAtlasCanvas.View view() { return viewport.view(width, height, this::bottom, layers); }

    private static HunterDimension playersDimension() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? null : HunterDimension.from(client.world.getRegistryKey().getValue().toString());
    }

    private boolean showsThePlayersDimension() { return playersDimension() == dimension; }

    private void select(Click click) {
        if (!showsThePlayersDimension()) return;
        HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), Set.of());
        if (pointPlacement.active()) { pointPlacement.place(probe.cellAt(new HunterGroundPoint(click.x(), click.y()))); return; }
        confirmations.reset();
        targetSelection.choose(dimension, probe.target(HunterAtlasMaps.atlas(server, dimension)));
        panels.revealTop();
        HunterAtlasCanvas.Hover hit = probe.hit(HunterAtlasMaps.atlas(server, dimension));
        selection.chooseLine(hit == null ? null : hit.line(), (click.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, server, dimension);
        noteSelection(click, "reason=" + (hit == null ? "empty" : "branch") + " " + probe.hitReport());
    }


    public static void mcpSelection(String server, HunterDimension dimension, List<String> ids, Map<String, Double> lengths) {
        HunterMapSelection.set(server, dimension, ids, lengths);
        if (MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen screen && screen.server.equals(server)) {
            screen.selection.acceptSelection(screen.dimension, dimension, ids, lengths);
        }
    }

    private void selectArea(Click click) {
        if (!showsThePlayersDimension()) return;
        HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), Set.of());
        List<HunterAtlasData.Line> branches = area.branches(HunterAtlasMaps.atlas(server, dimension), probe);
        selection.chooseLines(branches, (click.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, server, dimension);
        confirmations.reset();
        HunterAtlasTarget pointed = probe.target(HunterAtlasMaps.atlas(server, dimension));
        targetSelection.choose(dimension, branches.isEmpty() ? pointed : new HunterAtlasTarget(HunterAtlasTarget.Kind.BRANCH, null, branches.getFirst(), pointed.cell()));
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
        selection.rememberDimension(dimension);
        dimension = dimension.opposite();
        selection.restoreDimension(server, dimension);
        visits.refreshStored();
    }

    private String dimensionName() { return dimension == HunterDimension.NETHER ? "Nether" : "Overworld"; }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && pointPlacement.active()) { pointPlacement.cancel(); return true; }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && (layersMenu.isOpen() || legend.isOpen())) { layersMenu.close(); legend.close(); return true; }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && showsThePlayersDimension() && (chosenTarget() != null || chosenGroup() != null || !selection.ids().isEmpty())) {
            targetSelection.clear(); confirmations.reset(); selection.clear(); return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (layersMenu.click(click) || legend.click(click, textRenderer)) return true;
        toolbar.reserveRight(botControls.left(textRenderer, pauseButton.left(textRenderer, width) - 4) - 4);
        if (pauseButton.click(click, textRenderer, width) || botControls.click(click, textRenderer, pauseButton.left(textRenderer, width) - 4) || toolbar.click(click)) return true;
        if (panels.click(click, width, textRenderer)) return true;
        if (pointer.inMapArea(click) && click.button() == 0 && !pointPlacement.active()) {
            HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), selection.ids());
            HunterAtlasScene.Group group = probe.group(HunterAtlasMaps.atlas(server, dimension));
            if (group != null && group.marks().size() > 1) {
                noteSelection(click, "reason=marker-group markers=" + group.marks().size());
                if (showsThePlayersDimension()) { confirmations.reset(); targetSelection.chooseGroup(dimension, group); panels.revealTop(); }
                else viewport.focusMarks(group.marks(), width, height, this::bottom);
                return true;
            }
        }
        if (click.button() != HunterMapPointer.RIGHT_BUTTON && super.mouseClicked(click, doubled)) return true;
        return pointer.begin(click);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (!pointer.tracks(click)) return super.mouseDragged(click, dx, dy);
        pointer.dragged(click, dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        pointer.released(click);
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (panels.scroll(x, y, vertical)) return true;
        if (!pointer.scrolled(x, y, vertical)) return super.mouseScrolled(x, y, horizontal, vertical);
        return true;
    }

    private void followPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && showsThePlayersDimension()) centerOnPlayer();
    }

    private void centerOnPlayer() { viewport.centerOnPlayer(dimension); }

    private void fit() { viewport.fit(server, dimension, width, height, this::bottom); }
}
