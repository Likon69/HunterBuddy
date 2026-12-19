package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ContainerInput;

final class InventoryEmitter {
    private enum Emission { NONE, OWN }

    private final WorldReader world;
    private final InventoryScreenSession session;
    private Emission emission = Emission.NONE;

    InventoryEmitter(WorldReader world, InventoryScreenSession session) {
        this.world = world;
        this.session = session;
    }

    boolean foreign() {
        return emission != Emission.OWN;
    }

    void markOwn() {
        emission = Emission.OWN;
    }

    void markNone() {
        emission = Emission.NONE;
    }

    void emit(int slot, int button, ContainerInput action) {
        emission = Emission.OWN;
        try {
            world.client().getConnection().send(new ServerboundContainerClickPacket(session.handler().containerId, session.handler().getStateId(),
                (short) slot, (byte) button, action, new Int2ObjectOpenHashMap<>(),
                HashedStack.create(session.handler().getCarried(), world.client().getConnection().decoratedHashOpsGenenerator())));
        } finally {
            emission = Emission.NONE;
        }
    }
}
