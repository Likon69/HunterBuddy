package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasPlan;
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
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineCoverage;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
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
    private final HunterMapMenu menu = new HunterMapMenu();

    private final HunterMapLayers layers = new HunterMapLayers();
    private final HunterMapLayersMenu layersMenu = new HunterMapLayersMenu(layers);
    private final HunterMapLegend legend = new HunterMapLegend();
    private HunterMapToolbar toolbar;
    private final HunterMapPauseButton pauseButton = new HunterMapPauseButton();
    private HunterMapBotControls botControls;
    private final HunterMapConfirmations confirmations = new HunterMapConfirmations();

    private HunterMapPanels panels;
    private final HunterMapMenuActions menuActions;
    private final HunterMapVisible visible;
    private final HunterMapRender rendering;
    private final HunterMapPointer pointer;
    private boolean followBot;

    private Click menuClick;

    private HunterMapScreen(String server, HunterDimension dimension) {
        super(Text.literal("HunterBot atlas"));
        this.server = server;
        this.dimension = dimension;
        home = dimension;
        rendering = new HunterMapRender(this, () -> textRenderer, server, () -> this.dimension, () -> overlay, this::view, selection, area, () -> panels,
            () -> showsThePlayersDimension() && !menu.isOpen() && !layersMenu.isOpen() && !legend.isOpen());
        pointer = new HunterMapPointer(this, viewport, area, () -> panels, this::bottom, new HunterMapPointer.Targets() {
            @Override public void select(Click click) { HunterMapScreen.this.select(click); }
            @Override public void selectArea(Click click) { HunterMapScreen.this.selectArea(click); }
            @Override public void menuAt(Click click) { confirmations.reset(); menuClick = click; openMenu(click); }
            @Override public void stopFollowing() { followBot = false; }
        });
        visible = new HunterMapVisible(server, () -> this.dimension, viewport, layers, selection, this::view);
        menuActions = new HunterMapMenuActions(server, () -> this.dimension, selection, confirmations, menu, visible, () -> openMenu(menuClick),
            this::clearSelection);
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
        botControls = new HunterMapBotControls(List.of(new HunterMapBotButton(() -> "Cancel order", menuActions::orderActive, menuActions::cancel),
            new HunterMapBotButton(() -> "Land and stop the bot", () -> true, menuActions::land)));
        buildPanels();
    }

    private void buildPanels() {
        panels = new HunterMapPanels(List.of(
            new HunterMapBotPanel(() -> HunterActivity.current(server)),
            new HunterMapSelectionPanel(selection.ids(), selection.lengths(), () -> HunterSelectionView.shown(server), () -> dimension,
                menuActions::followSelection, this::clearSelection, menuActions::crossFollowSelection, menuActions::crossFollowLabel, this::showsThePlayersDimension, () -> HunterLineCoverage.panel(server)),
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
    }

    private void clearSelection() {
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
    public void tick() { HunterAtlasMaps.atlas(server, dimension); HunterAtlasMaps.refresh(server); HunterMapVeil.instance().refresh(server); }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void removed() { rendering.close(); }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (followBot) followPlayer();
        HunterAtlasCanvas canvas = rendering.drawMap(context, mouseX, mouseY);
        panels.draw(context, mouseX, mouseY, width, height - bottom(), textRenderer);
        super.render(context, mouseX, mouseY, delta);
        toolbar.reserveRight(botControls.left(textRenderer, pauseButton.left(textRenderer, width) - 4) - 4);
        toolbar.draw(context, mouseX, mouseY);
        pauseButton.draw(context, textRenderer, width, mouseX, mouseY);
        botControls.draw(context, textRenderer, pauseButton.left(textRenderer, width) - 4, mouseX, mouseY);
        layersMenu.draw(context, mouseX, mouseY, textRenderer);
        legend.draw(context, textRenderer);
        if (!menu.isOpen() && !layersMenu.isOpen() && !legend.isOpen() && !panels.contains(mouseX, mouseY) && mouseY >= TOP && mouseY < height - bottom()) {
            rendering.drawTooltip(context, canvas, mouseX, mouseY);
        }
        menu.draw(context, mouseX, mouseY, delta);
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
        noteSelection(click, "reason=area branches=" + branches.size());
    }

    private void noteSelection(Click click, String reason) {
        HunterBuddyAddon.LOG.info("HunterBot MAP_SELECT click=" + Math.round(click.x()) + "," + Math.round(click.y()) + " dimension=" + dimension
            + " scale=" + viewport.scale() + " " + reason + " selected=" + (selection.ids().isEmpty() ? "none" : String.join(",", selection.ids())));
    }

    private void openMenu(Click click) {
        HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), Set.of());
        HunterAtlasTarget target = probe.target(HunterAtlasMaps.atlas(server, dimension));
        List<HunterMapMenuEntries.Entry> entries = HunterMapMenuEntries.of(target, menuActions, showsThePlayersDimension());
        if (entries.isEmpty()) menu.close();
        else menu.open(new HunterMapMenu.Anchor((int) click.x(), (int) click.y(), width, height), target.title(), entries, textRenderer);
    }

    private void flipDimension() {
        viewport.projectCenter(dimension);
        selection.rememberDimension(dimension);
        dimension = dimension.opposite();
        selection.restoreDimension(server, dimension);
    }

    private String dimensionName() { return dimension == HunterDimension.NETHER ? "Nether" : "Overworld"; }

    private static boolean actionable(HunterAtlasScene.Group group) {
        return group.marks().stream().anyMatch(mark -> switch (mark.marker()) {
            case USER_PORTAL, BOT_PORTAL, PORTAL, USED_PORTAL, BASE, FRONTIER -> true;
            default -> false;
        });
    }

    private void openGroup(HunterAtlasScene.Group group, int page, int x, int y) {
        List<HunterMapMenuEntries.Entry> entries = new ArrayList<>();
        int first = page * 8, end = Math.min(group.marks().size(), first + 8);
        for (HunterAtlasData.Mark mark : group.marks().subList(first, end)) {
            entries.add(new HunterMapMenuEntries.Entry(CoordinateCensor.active() ? mark.marker().label : mark.marker().label + " "
                + HunterCell.x(mark.cell()) * 16 + ", " + HunterCell.z(mark.cell()) * 16, () -> {
                viewport.focusMark(mark);
            }));
        }
        if (page > 0) entries.add(new HunterMapMenuEntries.Entry("Previous", () -> openGroup(group, page - 1, x, y)));
        if (end < group.marks().size()) entries.add(new HunterMapMenuEntries.Entry("Next", () -> openGroup(group, page + 1, x, y)));
        menu.open(new HunterMapMenu.Anchor(x, y, width, height), null, entries, textRenderer);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (menu.keyPressed(input)) return true;
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && (layersMenu.isOpen() || legend.isOpen())) { layersMenu.close(); legend.close(); return true; }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && showsThePlayersDimension() && !selection.ids().isEmpty()) { selection.clear(); return true; }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (menu.mouseClicked(click, doubled)) return true;
        if (layersMenu.click(click) || legend.click(click, textRenderer)) return true;
        toolbar.reserveRight(botControls.left(textRenderer, pauseButton.left(textRenderer, width) - 4) - 4);
        if (pauseButton.click(click, textRenderer, width) || botControls.click(click, textRenderer, pauseButton.left(textRenderer, width) - 4) || toolbar.click(click)) return true;
        if (panels.click(click, width, textRenderer)) return true;
        if (pointer.inMapArea(click) && (click.button() == 0 || click.button() == HunterMapPointer.RIGHT_BUTTON)) {
            HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), selection.ids());
            HunterAtlasScene.Group group = probe.group(HunterAtlasMaps.atlas(server, dimension));
            if (group != null && group.marks().size() > 1) {
                if (click.button() == 0) noteSelection(click, "reason=marker-group markers=" + group.marks().size());
                if (actionable(group) && showsThePlayersDimension()) openGroup(group, 0, (int) click.x(), (int) click.y());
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
