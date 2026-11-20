package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterArrival;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Map;

public final class HunterSquareBump {
    public HunterArrival find(HunterNode square, Map<Long, HunterCell> cells, int vd) {
        int maxX = square.squareMinX() + square.side() - 1;
        int maxZ = square.squareMinZ() + square.side() - 1;
        HunterArrival best = null;
        int bestOutside = 0;
        for (int x = square.squareMinX(); x <= maxX; x++) for (int z = square.squareMinZ(); z <= maxZ; z++) {
            int outside = explained(square, maxX, maxZ, cells, x, z, vd);
            if (outside > bestOutside) {
                best = new HunterArrival(x, z);
                bestOutside = outside;
            }
        }
        return best;
    }

    private int explained(HunterNode square, int maxX, int maxZ, Map<Long, HunterCell> cells, int px, int pz, int vd) {
        int outside = 0;
        int required = 0;
        for (int x = px - vd; x <= px + vd; x++) for (int z = pz - vd; z <= pz + vd; z++) {
            if (inside(square, maxX, maxZ, x, z)) continue;
            HunterCell cell = known(cells, x, z);
            if (cell == null) return 0;
            outside++;
            if (x < px + vd && z < pz + vd) {
                if (cell.era() != ChunkEra.OLD_112) return 0;
                required++;
            }
        }
        if (required == 0) return 0;
        for (int x = px - vd - 1; x <= px + vd + 1; x++) for (int z = pz - vd - 1; z <= pz + vd + 1; z++) {
            if (inside(square, maxX, maxZ, x, z) || Math.abs(x - px) <= vd && Math.abs(z - pz) <= vd) continue;
            if (!touchesBump(square, maxX, maxZ, px, pz, vd, x, z)) continue;
            HunterCell cell = known(cells, x, z);
            if (cell == null || cell.era() == ChunkEra.OLD_112) return 0;
        }
        return outside;
    }

    private boolean touchesBump(HunterNode square, int maxX, int maxZ, int px, int pz, int vd, int x, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int nx = x + dx;
            int nz = z + dz;
            if (Math.abs(nx - px) <= vd && Math.abs(nz - pz) <= vd && !inside(square, maxX, maxZ, nx, nz)) return true;
        }
        return false;
    }

    private boolean inside(HunterNode square, int maxX, int maxZ, int x, int z) {
        return x >= square.squareMinX() && x <= maxX && z >= square.squareMinZ() && z <= maxZ;
    }

    private HunterCell known(Map<Long, HunterCell> cells, int x, int z) {
        HunterCell cell = cells.get(HunterCell.key(x, z));
        return cell == null || cell.era() == ChunkEra.UNSEEN ? null : cell;
    }
}
