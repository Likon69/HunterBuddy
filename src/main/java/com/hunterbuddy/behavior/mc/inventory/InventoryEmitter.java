package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.sync.ItemStackHash;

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

    void emit(int slot, int button, SlotActionType action) {
        emission = Emission.OWN;
        try {
            world.client().getNetworkHandler().sendPacket(new ClickSlotC2SPacket(session.handler().syncId, session.handler().getRevision(),
                (short) slot, (byte) button, action, new Int2ObjectOpenHashMap<>(),
                ItemStackHash.fromItemStack(session.handler().getCursorStack(), world.client().getNetworkHandler().getComponentHasher())));
        } finally {
            emission = Emission.NONE;
        }
    }
}
