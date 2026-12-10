package com.hunterbuddy.behavior.hunter.map.screen;

import java.util.function.LongPredicate;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.orders.HunterCrossLookHere;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;

final class HunterMapActions implements HunterMapActionEntries.Actions {
    private static final int MAX_FORGET_REGIONS = HunterMapForgetting.MAX_REGIONS;
    private static final String SELECTION_CROSS = "selection:cross";

    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final HunterMapBranchSelection selection;
    private final HunterMapConfirmations confirmations;
    private final HunterMapVisible visible;
    private final Runnable clearSelection;
    private final Runnable clearTarget;
    private final HunterMapForgetVisible forgetVisible;

    HunterMapActions(String server, Supplier<HunterDimension> dimension, HunterMapBranchSelection selection, HunterMapConfirmations confirmations,
                         HunterMapVisible visible, Runnable clearSelection, Runnable clearTarget) {
        this.server = server;
        this.dimension = dimension;
        this.selection = selection;
        this.confirmations = confirmations;
        this.visible = visible;
        this.clearSelection = clearSelection;
        this.clearTarget = clearTarget;
        forgetVisible = new HunterMapForgetVisible(visible::scope, confirmations,
            scope -> visible.forgetPoints(HunterMapOrders.Kind.FORGET_VISIBLE, scope.points(), visible::contains));
    }

    String crossFollowLabel() { return confirmable(SELECTION_CROSS, "Cross and follow selection"); }

    void crossFollowSelection() {
        if (!SELECTION_CROSS.equals(confirmations.crossPending())) {
            confirmations.askCross(SELECTION_CROSS);
            return;
        }
        confirmations.clearCross();
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.copyOf(selection.ids()), dimension.get(), 0));
    }

    void followSelection() {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.FOLLOW_SELECTION, List.copyOf(selection.ids()), dimension.get(), 0));
    }

    @Override
    public void forget(HunterAtlasData.Mark mark) {
        visible.forgetPoints(HunterMapOrders.Kind.FORGET_POINT, List.of(mark), step -> false);
        clearTarget.run();
    }

    @Override public String forgetVisibleLabel() { return forgetVisible.label(); }

    @Override public void forgetVisible() { forgetVisible.run(); }

    @Override
    public int selectedPointCount() { return visible.selectedPoints().size(); }

    @Override
    public String forgetSelectedLabel() {
        int count = visible.selectedPoints().size();
        return forgetLabel(count, confirmations.forgetSelectedPending() == count);
    }

    static String forgetLabel(int count, boolean confirming) {
        String noun = count == 1 ? " selected point" : " selected points";
        return (confirming ? "Confirm: forget " : "Forget ") + count + noun;
    }

    @Override
    public void forgetSelected() {
        List<HunterAtlasData.Mark> points = visible.selectedPoints();
        if (points.isEmpty()) return;
        if (confirmations.forgetSelectedPending() != points.size()) {
            confirmations.askForgetSelected(points.size());
            return;
        }
        confirmations.clearForgetSelected();
        visible.forgetPoints(HunterMapOrders.Kind.FORGET_VISIBLE, points, step -> selection.ids().contains(step.id()));
        clearSelection.run();
    }

    @Override
    public void go(HunterAtlasData.Mark mark) {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.GO_POINT, List.of(mark.id().substring(HunterAtlas.EXIT_PREFIX.length()))));
    }

    @Override
    public void goCell(HunterAtlasTarget target) {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.GO_CELL,
            target.line() == null ? List.of() : List.of(target.line().id()), dimension.get(), target.cell()));
    }

    public void land() {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.LAND, List.of()));
    }

    @Override
    public String forgetExploredLabel() {
        int regions = visible.regions();
        if (HunterJournal.get().running()) return "Forget explored (stop the bot first)";
        if (regions > MAX_FORGET_REGIONS) return "Forget explored (zoom in: " + regions + " > " + MAX_FORGET_REGIONS + " regions)";
        return confirmations.forgetPending() == regions ? "Confirm: forget explored (" + regions + " regions)" : "Forget explored";
    }

    @Override
    public boolean forgetExploredAvailable() { return !HunterJournal.get().running() && visible.regions() <= MAX_FORGET_REGIONS; }

    @Override
    public void forgetExplored() {
        int regions = visible.regions();
        if (!forgetExploredAvailable()) return;
        if (confirmations.forgetPending() != regions) {
            confirmations.askForgetRegions(regions);
            return;
        }
        confirmations.clearForgetRegions();
        HunterGridBits.Rect zone = visible.zone();
        HunterMapForgetting.forgetExplored(server, dimension.get(), zone);
    }

    @Override
    public String crossLookLabel(HunterAtlasTarget target) { return confirmable("cell:" + target.cell(), "Cross here and look"); }

    private String confirmable(String key, String label) {
        return key.equals(confirmations.crossPending()) ? "Confirm: " + Character.toLowerCase(label.charAt(0)) + label.substring(1) : label;
    }

    @Override
    public void crossLook(HunterAtlasTarget target) {
        String key = "cell:" + target.cell();
        if (!key.equals(confirmations.crossPending())) {
            confirmations.askCross(key);
            return;
        }
        confirmations.clearCross();
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_LOOK, List.of(), dimension.get(), target.cell()));
    }

    public String crossLookHereLabel() { return confirmable("here", "Cross here and look"); }

    public void crossLookHere() {
        if (!"here".equals(confirmations.crossPending())) {
            confirmations.askCross("here");
            return;
        }
        confirmations.clearCross();
        var player = MinecraftClient.getInstance().player;
        HunterDimension bot = HunterDimension.from(MinecraftClient.getInstance().world.getRegistryKey().getValue().toString());
        HunterCrossLookHere.Placed placed = HunterCrossLookHere.at(bot, player.getBlockX() >> 4, player.getBlockZ() >> 4,
            trailOf(bot));
        if (placed.order() == null) HunterMapOrders.refuse(server, "cross here and look: refused: " + placed.refusal());
        else HunterMapOrders.place(server, placed.order());
    }

    private LongPredicate trailOf(HunterDimension bot) {
        LongPredicate navigation = HunterMcpBridge.navigationTrail(bot);
        return navigation != null ? navigation : cell -> HunterAtlasMaps.atlas(server, bot).terrain().trailAt(cell);
    }

    @Override
    public boolean onTrailCell(HunterAtlasTarget target) { return HunterAtlasMaps.atlas(server, dimension.get()).terrain().trailAt(target.cell()); }

    public boolean orderActive() { return HunterMapOrders.active(server) || HunterBranchRequest.current(server) != null && HunterBranchRequest.current(server).active(); }

    public void cancel() {
        HunterBranchRequest.cancel(server);
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
    }

    @Override
    public String copyLabel() { return CoordinateCensor.active() && confirmations.copyPending() ? "Confirm: copy coordinates" : "Copy coordinates"; }

    @Override
    public void copy(HunterAtlasTarget target) {
        if (CoordinateCensor.active() && !confirmations.copyPending()) {
            confirmations.askCopy();
            return;
        }
        confirmations.confirmCopy();
        MinecraftClient.getInstance().keyboard.setClipboard(target.blockX() + " " + target.blockZ());
    }

}
