package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTerrain;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterMemoryStore;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public final class HunterMapForgetting {
    public static final int MAX_REGIONS = 256;

    private HunterMapForgetting() {}

    public static void forgetPoints(String server, HunterDimension dimension, HunterMapOrders.Kind kind, List<HunterAtlasData.Mark> marks, Predicate<HunterSelectionPlan.Step> planned) {
        List<String> exits = HunterMapForgottenPoints.exitIds(marks);
        if (!exits.isEmpty()) HunterMapOrders.place(server, new HunterMapOrders.Order(kind, exits));
        HunterBuddyAddon.LOG.info("HunterBot MAP_ORDER kind=" + kind.label + " points=" + marks.size() + " exits=" + exits.size()
            + (exits.isEmpty() ? " state=nothing-to-forget" : " state=placed"));
        HunterAtlasMaps.forget(server, dimension, HunterMapForgottenPoints.cells(marks));
        HunterSelectionView.View view = HunterSelectionView.get(server);
        if (view != null && view.plan() != null && view.plan().dimension() == dimension && view.plan().steps().stream().anyMatch(planned)) {
            HunterBranchRequest.cancel(server);
            HunterMapOrders.place(server, new HunterMapOrders.Order(HunterMapOrders.Kind.CANCEL, List.of()));
        }
    }

    public static List<HunterAtlasData.Mark> selectedPoints(String server, HunterDimension dimension, Set<String> branches) {
        return HunterMapSelectedExits.marks(HunterAtlasMaps.atlas(server, dimension), branches);
    }

    public static List<HunterAtlasData.Mark> pointsIn(String server, HunterDimension dimension, HunterGridBits.Rect zone) {
        return HunterAtlasMaps.atlas(server, dimension).marks().stream().filter(mark -> HunterCell.x(mark.cell()) >= zone.minX() && HunterCell.x(mark.cell()) <= zone.maxX()
            && HunterCell.z(mark.cell()) >= zone.minZ() && HunterCell.z(mark.cell()) <= zone.maxZ()).toList();
    }

    public static void clearSelection(String server, HunterDimension dimension) {
        HunterMapSelection.set(server, dimension, List.of(), java.util.Map.of());
    }

    public static int regions(HunterGridBits.Rect zone) {
        return (Math.floorDiv(zone.maxX(), HunterRegion.CHUNKS) - Math.floorDiv(zone.minX(), HunterRegion.CHUNKS) + 1)
            * (Math.floorDiv(zone.maxZ(), HunterRegion.CHUNKS) - Math.floorDiv(zone.minZ(), HunterRegion.CHUNKS) + 1);
    }

    public static String exploredRefusal(HunterGridBits.Rect zone) {
        if (HunterJournal.get().running()) return "bot is running: stop it first";
        int regions = regions(zone);
        return regions > MAX_REGIONS ? "zone too large: " + regions + " regions > " + MAX_REGIONS : null;
    }

    public static void forgetExplored(String server, HunterDimension dimension, HunterGridBits.Rect zone) {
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
}
