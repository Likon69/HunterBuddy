package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterFlowTally {
    static final int MAX_POSITIONS_PER_CHUNK = 1024;
    static final int MAX_CHUNKS = 4096;
    private final Map<Long, Chunk> chunks = new HashMap<>();
    private final Set<Long> changed = new LinkedHashSet<>();

    private static final class Chunk {
        final Set<Long> positions = new HashSet<>();
        final int x;
        final int y;
        final int z;

        Chunk(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public synchronized void add(int x, int y, int z) {
        long key = HunterCell.key(x >> 4, z >> 4);
        Chunk chunk = chunks.get(key);
        if (chunk == null && chunks.size() < MAX_CHUNKS) {
            chunk = new Chunk(x, y, z);
            chunks.put(key, chunk);
        }
        if (chunk != null && chunk.positions.size() < MAX_POSITIONS_PER_CHUNK && chunk.positions.add(pack(x, y, z))) changed.add(key);
    }

    public synchronized List<HunterSignal> drain(long now) {
        List<HunterSignal> signals = new ArrayList<>();
        for (Iterator<Long> iterator = changed.iterator(); iterator.hasNext();) {
            Chunk chunk = chunks.get(iterator.next());
            iterator.remove();
            signals.add(new HunterSignal(HunterSignal.Kind.LAVA_FLOW, chunk.x, chunk.y, chunk.z, now, ChunkEra.UNSEEN, chunk.positions.size(), Set.of()));
        }
        return signals;
    }

    public synchronized void clear() {
        chunks.clear();
        changed.clear();
    }

    private static long pack(int x, int y, int z) {
        return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }
}
