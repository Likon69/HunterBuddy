package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.LongPredicate;

public final class HunterCrossLookHere {
    public static final int REACH = 3;

    public record Placed(HunterMapOrders.Order order, String refusal) {}

    private HunterCrossLookHere() {}

    public static Long trailCell(int chunkX, int chunkZ, LongPredicate trail) { return HunterCell.nearest(chunkX, chunkZ, REACH, trail); }

    public static Placed at(HunterDimension botDimension, int chunkX, int chunkZ, LongPredicate trail) {
        if (botDimension != HunterDimension.NETHER) return new Placed(null, "not in the Nether");
        Long cell = trailCell(chunkX, chunkZ, trail);
        if (cell == null) return new Placed(null, "no trail within " + REACH + " chunks");
        return new Placed(new HunterMapOrders.Order(HunterMapOrders.Kind.CROSS_LOOK, List.of(), botDimension, cell), null);
    }
}
