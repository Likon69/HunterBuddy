package com.hunterbuddy.behavior.farmer.mining;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.mc.world.MineGeometry;
import com.hunterbuddy.behavior.nodes.flow.Deferred;
import com.hunterbuddy.behavior.nodes.lifecycle.InventoryMilestone;
import com.hunterbuddy.behavior.nodes.recovery.RepeatUntil;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

import com.hunterbuddy.behavior.trees.navigation.GroundTravel;
import com.hunterbuddy.behavior.nodes.flow.TreeOperations;

public final class MineLayerTree {
    private MineLayerTree() {}

    public static Node build(MineSiteContext mine) {
        return new Sequence("staircase-layer-galleries",
            new PlanStaircase(mine),
            new Deferred("reach-recorded-staircase-bottom", () -> GroundTravel.withoutBreaking(
                BlockPos.fromLong(mine.facts().stairs().getLast()), mine.baritone(), mine.outputs())),
            new RepeatUntil("dig-and-traverse-staircase", () -> !mine.access().staircasePending() || mine.finished(), 384, stairStep(mine)),
            MineSiteTree.measure(mine),
            new RepeatUntil("mine-connected-layer-galleries", mine::finished, 1800,
                new Sequence("choose-clear-and-enter-gallery", new ChooseGalleryStep(mine),
                    TreeOperations.unless("gallery work finished", mine::finished,
                        new TryMiningChoice(mine, () -> mine.access().nextFeet(), corridor(mine, false)))).resumable())).resumable();
    }

    private static Node stairStep(MineSiteContext mine) {
        return new Sequence("next-stair-tread",
            new InventoryMilestone("choose-stair-tread", ctx -> {
                mine.access().chooseStairStep(() -> BlockPos.fromLong(mine.facts().stairs().getLast()));
                if (!MineGeometry.floor(mine.world(), mine.access().nextFeet().down())) throw new IllegalStateException("stair floor changed");
                mine.protectSupport(mine.access().nextFeet().down());
                mine.save(ctx, "mine-site protect stair floor=" + mine.access().nextFeet().down().toShortString());
            }), corridor(mine, true)).resumable();
    }

    private static Node corridor(MineSiteContext mine, boolean staircase) {
        List<Node> nodes = new ArrayList<>();
        if (staircase) nodes.add(clear(mine, 2));
        nodes.add(clear(mine, 1));
        nodes.add(TreeOperations.unless("mining quota reached", mine::finished, clear(mine, 0)));
        Node traverse = new Sequence("enter-confirmed-carved-cell",
            new Deferred("native-travel-to-carved-tread", () -> GroundTravel.build(mine.access().nextFeet(), 0, mine.baritone(), mine.outputs())),
            new InventoryMilestone("record-traversed-mine-step", ctx -> {
                if (!MineGeometry.standing(mine.world(), mine.access().nextFeet())) throw new IllegalStateException("carved step lost its support");
                if (staircase) {
                    mine.facts().addStair(mine.access().nextFeet().asLong());
                    mine.access().confirmStairStep();
                } else mine.facts().addGalleryStep(mine.access().nextFeet().asLong());
                mine.protectSupport(mine.access().nextFeet().down());
                mine.save(ctx, "mine-site traversed=" + mine.access().nextFeet().toShortString());
                ctx.progress("carved mine step reached");
            })).resumable();
        nodes.add(TreeOperations.unless("quota reached before entering next cell", mine::finished, traverse));
        return new Sequence(staircase ? "three-high-stair-clearance" : "two-high-gallery-clearance",
            nodes.toArray(Node[]::new)).resumable();
    }

    private static Node clear(MineSiteContext mine, int height) {
        return new Deferred("clear-mine-corridor-height-" + height, () -> {
            BlockPos point = mine.access().nextFeet().up(height);
            return TreeOperations.unless("corridor cell already clear", () -> MineGeometry.clear(mine.world(), point)
                && (mine.facts().pending() == null || mine.facts().pending() != point.asLong()),
                MineBlockTree.build(mine, point, mine.work().blocks().contains(point) && mine.material(point), mine.access().stand()));
        }).resumable();
    }
}
