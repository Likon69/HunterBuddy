package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;

final class HunterMapMenuActions implements HunterMapMenuEntries.Actions {
    private static final int MAX_FORGET_REGIONS = HunterMapForgetting.MAX_REGIONS;
    private static final String SELECTION_CROSS = "selection:cross";

    private final String server;
    private final Supplier<HunterDimension> dimension;
    private final HunterMapBranchSelection selection;
    private final HunterMapConfirmations confirmations;
    private final HunterMapMenu menu;
    private final HunterMapVisible visible;
    private final Runnable reopen;
    private final Runnable clearSelection;
    private final Runnable fit;

    HunterMapMenuActions(String server, Supplier<HunterDimension> dimension, HunterMapBranchSelection selection, HunterMapConfirmations confirmations,
                         HunterMapMenu menu, HunterMapVisible visible, Runnable reopen, Runnable clearSelection, Runnable fit) {
        this.server = server;
        this.dimension = dimension;
        this.selection = selection;
        this.confirmations = confirmations;
        this.menu = menu;
        this.visible = visible;
        this.reopen = reopen;
        this.clearSelection = clearSelection;
        this.fit = fit;
    }

    String crossFollowLabel() {
        return (SELECTION_CROSS.equals(confirmations.crossPending()) ? "Confirm: cross and follow (" : "Cross and follow selection (") + selection.ids().size() + ")";
    }

    void crossFollowSelection() {
        if (!SELECTION_CROSS.equals(confirmations.crossPending())) {
            confirmations.askCross(SELECTION_CROSS);
            if (menu.isOpen()) reopen.run();
            return;
        }
        confirmations.clearCross();
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_SELECTION, List.copyOf(selection.ids()), dimension.get(), 0));
    }

    void followSelection() {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.FOLLOW_SELECTION, List.copyOf(selection.ids()), dimension.get(), 0));
    }

    @Override
    public void explore(HunterAtlasData.Line line) {
        selection.chooseLine(line, false, server, dimension.get());
        order(line);
    }

    @Override
    public void forget(HunterAtlasData.Mark mark) {
        visible.forgetPoints(HunterMapOrders.Kind.FORGET_POINT, List.of(mark), step -> false);
    }

    @Override
    public String forgetVisibleLabel() {
        return confirmations.forgetVisiblePending() >= 0 ? "Confirm: forget visible points (" + confirmations.forgetVisiblePending() + ")" : "Forget visible points";
    }

    @Override
    public void forgetVisible() {
        List<HunterAtlasData.Mark> points = visible.points();
        if (confirmations.forgetVisiblePending() < 0) {
            confirmations.askForgetVisible(points.size());
            reopen.run();
            return;
        }
        confirmations.clearForgetVisible();
        visible.forgetPoints(HunterMapOrders.Kind.FORGET_VISIBLE, points, visible::contains);
    }

    @Override
    public int selectedPointCount() { return visible.selectedPoints().size(); }

    @Override
    public String forgetSelectedLabel() {
        int count = visible.selectedPoints().size();
        return confirmations.forgetSelectedPending() == count ? "Confirm: forget selected points (" + count + ")" : "Forget selected points (" + count + ")";
    }

    @Override
    public void forgetSelected() {
        List<HunterAtlasData.Mark> points = visible.selectedPoints();
        if (points.isEmpty()) return;
        if (confirmations.forgetSelectedPending() != points.size()) {
            confirmations.askForgetSelected(points.size());
            reopen.run();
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

    @Override
    public void land() {
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.LAND, List.of()));
    }

    @Override
    public String forgetExploredLabel() {
        int regions = visible.regions();
        if (HunterJournal.get().running()) return "Forget explored here (stop the bot first)";
        if (regions > MAX_FORGET_REGIONS) return "Forget explored here (zoom in: " + regions + " > " + MAX_FORGET_REGIONS + " regions)";
        return confirmations.forgetPending() == regions ? "Confirm: forget explored (" + regions + " regions)" : "Forget explored here";
    }

    @Override
    public void forgetExplored() {
        int regions = visible.regions();
        if (HunterJournal.get().running() || regions > MAX_FORGET_REGIONS) return;
        if (confirmations.forgetPending() != regions) {
            confirmations.askForgetRegions(regions);
            reopen.run();
            return;
        }
        confirmations.clearForgetRegions();
        HunterGridBits.Rect zone = visible.zone();
        HunterMapForgetting.forgetExplored(server, dimension.get(), zone);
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
            reopen.run();
            return;
        }
        confirmations.clearCross();
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_CELL,
            target.line() == null ? List.of() : List.of(target.line().id()), dimension.get(), target.cell()));
    }

    @Override
    public void crossPortal(HunterAtlasData.Mark mark) {
        if (!mark.id().equals(confirmations.crossPending())) {
            confirmations.askCross(mark.id());
            reopen.run();
            return;
        }
        confirmations.clearCross();
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_PORTAL, List.of(mark.id()), dimension.get(), 0));
    }

    @Override
    public boolean orderActive() { return HunterMapOrders.active(server) || HunterBranchRequest.current(server) != null && HunterBranchRequest.current(server).active(); }

    @Override
    public void cancel() {
        HunterBranchRequest.cancel(server);
        HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
    }

    @Override
    public void fit() { fit.run(); }

    @Override
    public String copyLabel() { return CoordinateCensor.active() && confirmations.copyPending() ? "Confirm: copy coordinates" : "Copy coordinates"; }

    @Override
    public void copy(HunterAtlasTarget target) {
        if (CoordinateCensor.active() && !confirmations.copyPending()) {
            confirmations.askCopy();
            reopen.run();
            return;
        }
        confirmations.confirmCopy();
        MinecraftClient.getInstance().keyboard.setClipboard(target.blockX() + " " + target.blockZ());
    }

    private void order(HunterAtlasData.Line line) {
        HunterAtlas atlas = HunterAtlasMaps.atlas(server, dimension.get());
        HunterBranchRequest.Reason refusal = HunterBranchRequest.entryRefusal(atlas.activity(), dimension.get().name(), line.id(), atlas.followed());
        if (refusal == null) HunterBranchRequest.place(intent(line), atlas.activity().requestTicks()).waiting(HunterBranchRequest.entryWait(atlas.activity()));
        else HunterBranchRequest.reject(server, refusal);
    }

    private HunterBranchRequest.Intent intent(HunterAtlasData.Line line) {
        return new HunterBranchRequest.Intent(server, dimension.get(), line.id(), accessCell(line));
    }

    private static long accessCell(HunterAtlasData.Line line) { return line.levels().getFirst().getFirst().getFirst(); }
}
