package com.hunterbuddy.modules.nuker;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.level.block.Block;

public final class NukerPickSelection {
    private final Set<Block> picked = new HashSet<>();

    public boolean toggle(Block block) {
        Block existing = null;
        for (Block p : picked) {
            if (NukerRules.sameBlockType(p, block)) {
                existing = p;
                break;
            }
        }
        if (existing != null) {
            picked.remove(existing);
            return false;
        }
        picked.add(block);
        return true;
    }

    public void clear() {
        picked.clear();
    }

    public boolean active() {
        return !picked.isEmpty();
    }

    public boolean allows(Block block) {
        for (Block p : picked) {
            if (NukerRules.sameBlockType(p, block)) return true;
        }
        return false;
    }

    public String infoTag() {
        return "Pick(" + picked.size() + ")";
    }
}
