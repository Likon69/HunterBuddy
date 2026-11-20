package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.Map;

public final class HunterPlayerTrace {
    private final HunterSeenFrames frames = new HunterSeenFrames();

    public boolean absent(HunterNode node, Map<HunterDimension, HunterGrid> grids) {
        if (node.square() != HunterNode.Square.SQUARE_PORTAL_112 || node.arrival() != null) return false;
        int maxX = node.squareMinX() + node.side() - 1;
        int maxZ = node.squareMinZ() + node.side() - 1;
        for (HunterSegment segment : grids.get(node.dimension()).segmentIndex().query(node.squareMinX() - 1, node.squareMinZ() - 1, maxX + 1, maxZ + 1)) {
            if (segment.era().trail() && crosses(segment, node, maxX, maxZ)) return false;
        }
        HunterWindow blocks = new HunterWindow(node.squareMinX() * 16, node.squareMinZ() * 16, maxX * 16 + 15, maxZ * 16 + 15);
        return frames.within(grids, node.dimension(), blocks).stream().noneMatch(HunterSeenFrames.Frame::created);
    }

    private boolean crosses(HunterSegment segment, HunterNode node, int maxX, int maxZ) {
        boolean near = false;
        boolean outside = false;
        for (long key : segment.centerline()) {
            int x = HunterCell.x(key);
            int z = HunterCell.z(key);
            near |= x >= node.squareMinX() - 1 && x <= maxX + 1 && z >= node.squareMinZ() - 1 && z <= maxZ + 1;
            outside |= x < node.squareMinX() || x > maxX || z < node.squareMinZ() || z > maxZ;
        }
        return near && outside;
    }
}
