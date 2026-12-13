package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

public interface HunterDropSite {
    boolean dropColumnAllowed(Sensors sensors);

    boolean cutReady(Sensors sensors);

    default boolean crossing() { return false; }

    default boolean cutSafe(Sensors sensors) { return true; }

    default boolean anchorAllowed(BlockPos point) { return true; }

    boolean existingSupport();

    Node standOnExistingSupport();

    Function<Key<BlockPos>, Node> noteAnchor();
}
