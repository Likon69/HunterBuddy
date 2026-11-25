package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrainTexture;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrain;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapBotPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapFoundPanel;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapLegend;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapPanels;
import com.hunterbuddy.behavior.hunter.map.panels.HunterMapSelectionPanel;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemoryStore;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.composition.HunterWorldSession;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineCoverage;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBotPause;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.Locale;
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
    private static final int SELECT_PIXELS = 4;
    private static final int SHORT_ID = 12;
    private static final int TOOLTIP_PADDING = 3;
    private static final int TOOLTIP_SWATCH = 8;
    private static final int RIGHT_BUTTON = 1;
    private static final int MIDDLE_BUTTON = 2;
    private static final int TEXT_COLOR = HunterMapTheme.SCREEN_TEXT;
    private static final int BACKGROUND = HunterMapTheme.SCREEN_BACKGROUND;

    private final HunterAtlasTerrainTexture terrainTexture = new HunterAtlasTerrainTexture();
    private final HunterMapViewport viewport = new HunterMapViewport();
    private final String server;
    private HunterDimension dimension;
    private final HunterDimension home;
    private boolean overlay;
    private final HunterHighwayLines highwayLines = new HunterHighwayLines();

    private HunterGroundPoint drag;
    private HunterGroundPoint press;
    private boolean moved;
    private int dragButton;
    private final HunterMapBranchSelection selection = new HunterMapBranchSelection();
    private final HunterMapAreaSelection area = new HunterMapAreaSelection();
    private final HunterMapMenu menu = new HunterMapMenu();

    private final HunterMapLayers layers = new HunterMapLayers();
    private final HunterMapLayersMenu layersMenu = new HunterMapLayersMenu(layers);
    private final HunterMapLegend legend = new HunterMapLegend();
    private HunterMapToolbar toolbar;
    private final HunterMapPauseButton pauseButton = new HunterMapPauseButton();
    private final HunterMapConfirmations confirmations = new HunterMapConfirmations();

    private HunterMapPanels panels;
    private final MenuActions menuActions = new MenuActions();
    private boolean followBot;

    private static final String HINT = "Click: select branch · Ctrl+click: add/remove · Drag: move map · Right-drag: select area · Right-click: menu";
    private static final int MAX_FORGET_REGIONS = 256;

    private static final String SELECTION_CROSS = "selection:cross";

    private Click menuClick;
    private int terrainRows;

    private HunterMapScreen(String server, HunterDimension dimension) {
        super(Text.literal("HunterBot atlas"));
        this.server = server;
        this.dimension = dimension;
        home = dimension;
        selection.restore(server, dimension);
        centerOnPlayer();
    }

    public static void open() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;
        HunterDimension dimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (dimension != null) client.setScreen(new HunterMapScreen(HunterWorldSession.serverOf(client), dimension));
    }

    @Override
    protected void init() {
        toolbar = new HunterMapToolbar(List.of(
            new HunterMapButton(() -> "Dimension: " + dimensionName(), () -> false, this::flipDimension),
            new HunterMapButton(() -> "Overlay other trails", () -> overlay, () -> overlay = !overlay),
            new HunterMapButton(() -> "Center", () -> false, this::centerOnPlayer),
            new HunterMapButton(() -> "Track bot", () -> followBot, () -> followBot = !followBot),
            new HunterMapButton(() -> "Layers", layersMenu::isOpen, () -> { legend.close(); layersMenu.toggle(toolbar.left(4), toolbar.bottom() + 2, textRenderer); }),
            new HunterMapButton(() -> "?", legend::isOpen, () -> { layersMenu.close(); legend.toggle(toolbar.left(5), toolbar.bottom() + 2); }),
            new HunterMapButton(() -> "Hide coordinates", CoordinateCensor::active, CoordinateCensor::toggle)), textRenderer);
        buildPanels();
    }

    private void buildPanels() {
        panels = new HunterMapPanels(List.of(
            new HunterMapBotPanel(() -> HunterActivity.current(server)),
            new HunterMapSelectionPanel(selection.ids(), selection.lengths(), () -> HunterSelectionView.shown(server), () -> dimension,
                menuActions::followSelection, this::clearSelection, menuActions::crossFollowSelection, menuActions::crossFollowLabel, () -> HunterLineCoverage.panel(server)),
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
        selection.clear();
        HunterMapSelection.set(server, dimension, List.of(), Map.of());
    }

    @Override
    public void tick() { HunterAtlasMaps.atlas(server, dimension); HunterAtlasMaps.refresh(server); }

    @Override
    public boolean shouldPause() { return false; }

    @Override
    public void removed() { terrainTexture.close(); }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (followBot) followPlayer();
        context.fill(0, 0, width, height, BACKGROUND);
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        terrainRows = 1 + (atlas.terrain().loading() ? 1 : 0) + (atlas.unavailable() ? 1 : 0);
        HunterAtlasCanvas canvas = canvas(context, mouseX, mouseY);
        drawMap(context, canvas);
        if (area.active()) area.draw(context);
        panel(context, atlas);
        panels.draw(context, mouseX, mouseY, width, height - bottom(), textRenderer);
        super.render(context, mouseX, mouseY, delta);
        toolbar.reserveRight(pauseButton.left(textRenderer, width) - 4);
        toolbar.draw(context, mouseX, mouseY);
        pauseButton.draw(context, textRenderer, width, mouseX, mouseY);
        layersMenu.draw(context, mouseX, mouseY, textRenderer);
        legend.draw(context, textRenderer);
        if (!menu.isOpen() && !layersMenu.isOpen() && !legend.isOpen() && !panels.contains(mouseX, mouseY) && mouseY >= TOP && mouseY < height - bottom()) {
            HunterAtlasScene.Group group = canvas.group(atlas);
            if (group != null) shortTooltip(context, group.marks().size() == 1 ? markText(atlas,
                group.marks().getFirst()) : group.marks().size() + " objects | Click to expand", mouseX, mouseY, group.color());
            else {
                if (canvas.hover() != null) tooltip(context, canvas.hover(), new HunterGroundPoint(mouseX, mouseY));
                else shortTooltip(context, canvas.terrainLabel(atlas), mouseX, mouseY, TEXT_COLOR);
            }
        }
        menu.draw(context, mouseX, mouseY, delta);
    }

    private HunterAtlasCanvas canvas(DrawContext context, int mouseX, int mouseY) {
        return new HunterAtlasCanvas(context, view(), new HunterGroundPoint(mouseX, mouseY), selection.ids(), terrainTexture);
    }

    public static Set<String> selected(HunterDimension dimension) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof HunterMapScreen screen) || !screen.server.equals(HunterWorldSession.serverOf(client))) return Set.of();
        return screen.selection.selected(screen.dimension, dimension, screen.server);
    }

    private void drawMap(DrawContext context, HunterAtlasCanvas canvas) {
        context.enableScissor(0, TOP, width, Math.max(TOP + 1, height - bottom()));
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        canvas.highways(highwayLines, dimension);
        canvas.drawTerrain(atlas, 1);
        if (overlay) canvas.overlay(HunterAtlasMaps.atlas(server, dimension.opposite()), dimension.opposite().project(1));
        canvas.drawLines(atlas, 1, HunterAtlasCanvas.Layer.PRIMARY);
        canvas.selectionPlan(HunterSelectionView.shown(server), dimension);
        canvas.activity(HunterActivity.current(server), dimension);
        drawPlayer(canvas);
        context.disableScissor();
    }

    private void drawPlayer(HunterAtlasCanvas canvas) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) return;
        HunterDimension playerDimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (playerDimension == null || playerDimension != dimension) return;
        canvas.player(new HunterGroundPoint(client.player.getX() / HunterMapViewport.BLOCKS_PER_CHUNK,
            client.player.getZ() / HunterMapViewport.BLOCKS_PER_CHUNK), Math.toRadians(client.player.getYaw() + 90));
    }

    private void tooltip(DrawContext context, HunterAtlasCanvas.Hover hover, HunterGroundPoint mouse) {
        String id = hover.line().id();
        double width = HunterAtlasMaps.atlas(server, dimension).width(id);
        shortTooltip(context, CoordinateCensor.apply((CoordinateCensor.active() ? "branch" : shortId(id)) + " | " + hover.role().label + (width > 0
            ? " | width " + Math.round(width) + " chunks" : "")), (int) mouse.x(), (int) mouse.z(), HunterAtlasCanvas.idColor(id));
    }

    private static String markText(HunterAtlas atlas, HunterAtlasData.Mark mark) {
        String note = atlas.note(mark.id());
        return note.isEmpty() ? mark.marker().label : mark.marker().label + " | " + note;
    }

    private void shortTooltip(DrawContext context, String shown, int mouseX, int mouseY, int color) {
        String text = CoordinateCensor.apply(shown);
        int x = Math.clamp(mouseX + 12, MARGIN, Math.max(MARGIN, width - textRenderer.getWidth(text) - MARGIN - TOOLTIP_SWATCH));
        int y = Math.clamp(mouseY + 12, TOP, Math.max(TOP, height - bottom() - textRenderer.fontHeight - MARGIN));
        context.fill(x - TOOLTIP_PADDING, y - TOOLTIP_PADDING, x + TOOLTIP_SWATCH + textRenderer.getWidth(text) + TOOLTIP_PADDING,
            y + textRenderer.fontHeight + TOOLTIP_PADDING, HunterMapTheme.TOOLTIP_BACKGROUND);
        context.fill(x, y + 1, x + TOOLTIP_SWATCH - TOOLTIP_PADDING, y + textRenderer.fontHeight - 1, color);
        context.drawTextWithShadow(textRenderer, text, x + TOOLTIP_SWATCH, y, TEXT_COLOR);
    }

    private int bottom() { return HunterMapLayout.bottom(textRenderer.fontHeight) + (terrainRows + (selection.ids().isEmpty() ? 0 : 1)
        + (HunterSelectionView.shown(server) == null ? 0 : 1)) * textRenderer.fontHeight; }

    private void panel(DrawContext context, HunterAtlas atlas) {
        int row = 0;
        HunterActivity activity = HunterActivity.current(server);
        List<String> lines;
        if (HunterBotPause.paused()) {
            lines = List.of("paused by user (you have control)");
        } else {
            if (panels.expanded(0, width)) {
                lines = List.of(activity.action() + " | Why: " + activity.reason());
            } else {
                lines = activity.lines();
            }
        }
        int hintWidth = textRenderer.getWidth(HINT);
        int hintLeft = width - MARGIN - hintWidth;
        for (String line : lines) {
            context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(CoordinateCensor.apply(line), Math.max(0, width - MARGIN * 2)),
                MARGIN, height - bottom() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        }
        if (!lines.isEmpty() && hintLeft > MARGIN + textRenderer.getWidth(CoordinateCensor.apply(lines.getFirst())) + MARGIN) {
            context.drawTextWithShadow(textRenderer, HINT, hintLeft, height - bottom() + MARGIN, TEXT_COLOR);
        }
        if (atlas.terrain().loading()) context.drawTextWithShadow(textRenderer, "Loading terrain",
            MARGIN, height - bottom() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        if (atlas.unavailable()) context.drawTextWithShadow(textRenderer, "Map data unavailable",
            MARGIN, height - bottom() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        if (!selection.ids().isEmpty()) context.drawTextWithShadow(textRenderer,
            String.format(Locale.ROOT, "%d branches, %.1f chunks", selection.ids().size(), selection.lengths().values().stream().mapToDouble(Double::doubleValue).sum()),
            MARGIN, height - bottom() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
        HunterSelectionView.View selection = HunterSelectionView.shown(server);
        if (selection != null) context.drawTextWithShadow(textRenderer,
            textRenderer.trimToWidth(CoordinateCensor.apply(selection.text()), Math.max(0, width - MARGIN * 2)),
            MARGIN, height - bottom() + MARGIN + row++ * textRenderer.fontHeight, TEXT_COLOR);
    }

    private List<HunterAtlasData.Mark> visiblePoints() {
        HunterAtlasData.Bounds screen = view().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return HunterMapForgottenPoints.visible(HunterAtlasMaps.atlas(server, dimension), layers, viewport.center().x(), viewport.center().z(), halfX, halfZ);
    }

    private List<HunterAtlasData.Mark> selectedPoints() {
        return HunterMapSelectedExits.marks(HunterAtlasMaps.atlas(server, dimension), selection.ids());
    }

    private void forgetPoints(HunterMapOrders.Kind kind, List<HunterAtlasData.Mark> marks, Predicate<HunterSelectionPlan.Step> planned) {
        List<String> exits = HunterMapForgottenPoints.exitIds(marks);
        if (!exits.isEmpty()) HunterMapOrders.place(server, new HunterMapOrders.Order(kind, exits));
        HunterAtlasMaps.forget(server, dimension, HunterMapForgottenPoints.cells(marks));
        HunterSelectionView.View view = HunterSelectionView.get(server);
        if (view != null && view.plan() != null && view.plan().dimension() == dimension && view.plan().steps().stream().anyMatch(planned)) {
            HunterBranchRequest.cancel(server);
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
        }
    }

    private boolean visible(HunterSelectionPlan.Step step) {
        if (step.start() == null) return false;
        HunterAtlasData.Bounds screen = view().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return Math.abs(HunterCell.x(step.start()) + .5 - viewport.center().x()) <= halfX && Math.abs(HunterCell.z(step.start()) + .5 - viewport.center().z()) <= halfZ;
    }

    private void order(HunterAtlasData.Line line) {
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension);
        HunterBranchRequest.Reason refusal = HunterBranchRequest.entryRefusal(atlas.activity(), dimension.name(), line.id(), atlas.followed());
        if (refusal == null) HunterBranchRequest.place(intent(line), atlas.activity().requestTicks()).waiting(HunterBranchRequest.entryWait(atlas.activity()));
        else HunterBranchRequest.reject(server, refusal);
    }

    private HunterBranchRequest.Intent intent(HunterAtlasData.Line line) {
        return new HunterBranchRequest.Intent(server, dimension, line.id(), accessCell(line));
    }

    private static long accessCell(HunterAtlasData.Line line) { return line.levels().getFirst().getFirst().getFirst(); }

    private static String shortId(String id) { return id.substring(0, Math.min(SHORT_ID, id.length())); }

    private HunterGridBits.Rect visibleZone() {
        HunterAtlasData.Bounds screen = view().screen();
        double halfX = (screen.maxX() - screen.minX()) / 2 / viewport.scale(), halfZ = (screen.maxZ() - screen.minZ()) / 2 / viewport.scale();
        return new HunterGridBits.Rect((int) Math.floor(viewport.center().x() - halfX), (int) Math.floor(viewport.center().x() + halfX),
            (int) Math.floor(viewport.center().z() - halfZ), (int) Math.floor(viewport.center().z() + halfZ));
    }

    private int visibleRegions() {
        HunterGridBits.Rect zone = visibleZone();
        return (Math.floorDiv(zone.maxX(), HunterRegion.CHUNKS) - Math.floorDiv(zone.minX(), HunterRegion.CHUNKS) + 1)
            * (Math.floorDiv(zone.maxZ(), HunterRegion.CHUNKS) - Math.floorDiv(zone.minZ(), HunterRegion.CHUNKS) + 1);
    }

    private HunterAtlasCanvas.View view() { return viewport.view(width, height, this::bottom, layers); }

    private void select(Click click) {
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
        menu.open(new HunterMapMenu.Anchor((int) click.x(), (int) click.y(), width, height), HunterMapMenuEntries.of(target, new MenuActions()), textRenderer);
    }

    private final class MenuActions implements HunterMapMenuEntries.Actions {
        @Override public int selectionCount() { return selection.ids().size(); }

        @Override public String crossFollowLabel() {
            return (SELECTION_CROSS.equals(confirmations.crossPending()) ? "Confirm: cross and follow (" : "Cross and follow selection (") + selection.ids().size() + ")";
        }

        @Override public void crossFollowSelection() {
            if (!SELECTION_CROSS.equals(confirmations.crossPending())) {
                confirmations.askCross(SELECTION_CROSS);
                if (menu.isOpen()) openMenu(menuClick);
                return;
            }
            confirmations.clearCross();
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.copyOf(selection.ids()), dimension, 0));
        }

        @Override public void followSelection() {
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.FOLLOW_SELECTION, List.copyOf(selection.ids()), dimension, 0));
        }

        @Override
        public void explore(HunterAtlasData.Line line) {
            selection.chooseLine(line, false, server, dimension);
            order(line);
        }

        @Override
        public void forget(HunterAtlasData.Mark mark) {
            forgetPoints(HunterMapOrders.Kind.FORGET_POINT, List.of(mark), step -> false);
        }

        @Override
        public String forgetVisibleLabel() {
            return confirmations.forgetVisiblePending() >= 0 ? "Confirm: forget visible points (" + confirmations.forgetVisiblePending() + ")" : "Forget visible points";
        }

        @Override
        public void forgetVisible() {
            List<HunterAtlasData.Mark> points = visiblePoints();
            if (confirmations.forgetVisiblePending() != points.size()) {
                confirmations.askForgetVisible(points.size());
                openMenu(menuClick);
                return;
            }
            confirmations.clearForgetVisible();
            forgetPoints(HunterMapOrders.Kind.FORGET_VISIBLE, points, HunterMapScreen.this::visible);
        }

        @Override
        public int selectedPointCount() { return selectedPoints().size(); }

        @Override
        public String forgetSelectedLabel() {
            int count = selectedPoints().size();
            return confirmations.forgetSelectedPending() == count ? "Confirm: forget selected points (" + count + ")" : "Forget selected points (" + count + ")";
        }

        @Override
        public void forgetSelected() {
            List<HunterAtlasData.Mark> points = selectedPoints();
            if (points.isEmpty()) return;
            if (confirmations.forgetSelectedPending() != points.size()) {
                confirmations.askForgetSelected(points.size());
                openMenu(menuClick);
                return;
            }
            confirmations.clearForgetSelected();
            forgetPoints(HunterMapOrders.Kind.FORGET_VISIBLE, points, step -> selection.ids().contains(step.id()));
            clearSelection();
        }

        @Override
        public void go(HunterAtlasData.Mark mark) {
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.GO_POINT, List.of(mark.id().substring(HunterAtlas.EXIT_PREFIX.length()))));
        }

        @Override
        public void goCell(HunterAtlasTarget target) {
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.GO_CELL,
                target.line() == null ? List.of() : List.of(target.line().id()), dimension, target.cell()));
        }

        @Override
        public void land() {
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.LAND, List.of()));
        }

        @Override
        public String forgetExploredLabel() {
            int regions = visibleRegions();
            if (HunterJournal.get().running()) return "Forget explored here (stop the bot first)";
            if (regions > MAX_FORGET_REGIONS) return "Forget explored here (zoom in: " + regions + " > " + MAX_FORGET_REGIONS + " regions)";
            return confirmations.forgetPending() == regions ? "Confirm: forget explored (" + regions + " regions)" : "Forget explored here";
        }

        @Override
        public void forgetExplored() {
            int regions = visibleRegions();
            if (HunterJournal.get().running() || regions > MAX_FORGET_REGIONS) return;
            if (confirmations.forgetPending() != regions) {
                confirmations.askForgetRegions(regions);
                openMenu(menuClick);
                return;
            }
            confirmations.clearForgetRegions();
            HunterGridBits.Rect zone = visibleZone();
            HunterAtlasTerrain terrain = HunterAtlasMaps.atlas(server, dimension).terrain();
            HunterMemoryStore.open(HunterBuddyAddon.LOG::info).forgetExplored(server, dimension, zone).whenComplete((counts, error) -> {
                if (error != null) {
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    HunterBuddyAddon.LOG.info("HunterBot MAP_ORDER kind=forget-explored state=failed reason=" + cause.getMessage());
                    return;
                }
                terrain.forgetExplored(zone);
                HunterBuddyAddon.LOG.info("HunterBot MAP_ORDER kind=forget-explored regions=" + counts[0] + " cells=" + counts[1]);
            });
        }

        @Override
        public String crossLabel(HunterAtlasData.Mark mark) { return mark.id().equals(confirmations.crossPending()) ? "Confirm: cross this portal" : "Cross here"; }

        @Override
        public String crossCellLabel(HunterAtlasTarget target) { return ("cell:" + target.cell()).equals(confirmations.crossPending()) ? "Confirm: cross here" : "Cross here"; }

        @Override
        public void crossCell(HunterAtlasTarget target) {
            String key = "cell:" + target.cell();
            if (!key.equals(confirmations.crossPending())) {
                confirmations.askCross(key);
                openMenu(menuClick);
                return;
            }
            confirmations.clearCross();
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_CELL,
                target.line() == null ? List.of() : List.of(target.line().id()), dimension, target.cell()));
        }

        @Override
        public void crossPortal(HunterAtlasData.Mark mark) {
            if (!mark.id().equals(confirmations.crossPending())) {
                confirmations.askCross(mark.id());
                openMenu(menuClick);
                return;
            }
            confirmations.clearCross();
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_PORTAL, List.of(mark.id()), dimension, 0));
        }

        @Override
        public boolean orderActive() { return HunterMapOrders.active(server) || HunterBranchRequest.current(server) != null && HunterBranchRequest.current(server).active(); }

        @Override
        public void cancel() {
            HunterBranchRequest.cancel(server);
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
        }

        @Override
        public void center() { centerOnPlayer(); }

        @Override
        public void fit() { HunterMapScreen.this.fit(); }

        @Override
        public String dimensionsLabel() { return dimensionName(); }

        @Override
        public void cycleDimensions() { flipDimension(); }

        @Override
        public String copyLabel() { return CoordinateCensor.active() && confirmations.copyPending() ? "Confirm: copy coordinates" : "Copy coordinates"; }

        @Override
        public void copy(HunterAtlasTarget target) {
            if (CoordinateCensor.active() && !confirmations.copyPending()) {
                confirmations.askCopy();
                openMenu(menuClick);
                return;
            }
            confirmations.confirmCopy();
            MinecraftClient.getInstance().keyboard.setClipboard(target.blockX() + " " + target.blockZ());
        }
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
        menu.open(new HunterMapMenu.Anchor(x, y, width, height), entries, textRenderer);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (menu.keyPressed(input)) return true;
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && (layersMenu.isOpen() || legend.isOpen())) { layersMenu.close(); legend.close(); return true; }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && !selection.ids().isEmpty()) { selection.clear(); return true; }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (menu.mouseClicked(click, doubled)) return true;
        if (layersMenu.click(click) || legend.click(click, textRenderer)) return true;
        toolbar.reserveRight(pauseButton.left(textRenderer, width) - 4);
        if (pauseButton.click(click, textRenderer, width) || toolbar.click(click)) return true;
        if (panels.click(click, width, textRenderer)) return true;
        if (inMapArea(click) && (click.button() == 0 || click.button() == RIGHT_BUTTON)) {
            HunterAtlasCanvas probe = new HunterAtlasCanvas(null, view(), new HunterGroundPoint(click.x(), click.y()), selection.ids());
            HunterAtlasScene.Group group = probe.group(HunterAtlasMaps.atlas(server, dimension));
            if (group != null && group.marks().size() > 1) {
                if (click.button() == 0) noteSelection(click, "reason=marker-group markers=" + group.marks().size());
                if (actionable(group)) openGroup(group, 0, (int) click.x(), (int) click.y());
                else viewport.focusMarks(group.marks(), width, height, this::bottom);
                return true;
            }
        }
        if (click.button() != RIGHT_BUTTON && super.mouseClicked(click, doubled)) return true;
        if (!pressesMap(click)) return false;
        drag = new HunterGroundPoint(click.x(), click.y());
        press = drag;
        dragButton = click.button();
        moved = false;
        if (click.button() == RIGHT_BUTTON) area.begin(click.x(), click.y());
        return true;
    }

    private boolean pressesMap(Click click) {
        return (click.button() == 0 || click.button() == RIGHT_BUTTON || click.button() == MIDDLE_BUTTON) && inMapArea(click);
    }

    private boolean inMapArea(Click click) {
        return click.y() >= TOP && click.y() < height - bottom();
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (drag == null || click.button() != dragButton) return super.mouseDragged(click, dx, dy);
        moved |= pressDistance(click) >= SELECT_PIXELS;
        if (area.active()) {
            area.update(click.x(), click.y());
            return true;
        }
        if (moved) followBot = false;
        viewport.pan(dx, dy);
        return true;
    }

    private double pressDistance(Click click) {
        return press == null ? 0 : Math.hypot(click.x() - press.x(), click.y() - press.z());
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (area.active() && moved) { selectArea(click); confirmations.reset(); menuClick = click; openMenu(click); }
        else if (clicked(click)) select(click);
        else if (menuReleased(click)) { confirmations.reset(); menuClick = click; openMenu(click); }
        area.end();
        press = null;
        moved = false;
        drag = null;
        return super.mouseReleased(click);
    }

    private boolean clicked(Click click) { return press != null && !moved && click.button() == 0; }

    private boolean menuReleased(Click click) { return press != null && !moved && click.button() == RIGHT_BUTTON && dragButton == RIGHT_BUTTON; }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y < TOP || y >= height - bottom() || panels.contains(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        viewport.zoom(x, y, vertical, width, height, this::bottom);
        return true;
    }

    private void followPlayer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.world != null && HunterDimension.from(client.world.getRegistryKey().getValue().toString()) == dimension) centerOnPlayer();
    }

    private void centerOnPlayer() { viewport.centerOnPlayer(dimension); }

    private void fit() { viewport.fit(server, dimension, width, height, this::bottom); }
}
