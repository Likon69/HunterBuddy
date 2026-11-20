package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.Key;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.Sensors;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

public interface HunterDropSite {
    boolean dropColumnAllowed(Sensors sensors);

    boolean cutReady(Sensors sensors);

    default boolean crossing() { return false; }

    boolean existingSupport();

    Node standOnExistingSupport();

    Function<Key<BlockPos>, Node> noteAnchor();
}
