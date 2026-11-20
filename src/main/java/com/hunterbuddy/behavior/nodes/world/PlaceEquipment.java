package com.hunterbuddy.behavior.nodes.world;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;

public final class PlaceEquipment extends Action {
    private final TemporaryEquipment equipment;
    private final WorldReader world;
    private final Outputs outputs;
    private boolean sent;
    private boolean prepared;

    public PlaceEquipment(TemporaryEquipment equipment, WorldReader world, Outputs outputs) {
        super("place-equipment");
        this.equipment = equipment;
        this.world = world;
        this.outputs = outputs;
        limit(160);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        if (!world.loaded(equipment.pos())) return fail(FailureCode.UNREACHABLE, "equipment chunk unavailable");
        if (equipment.enderChest() && world.findSlot(InventoryLayout::silkPickaxe) < 0)
            return fail(FailureCode.MISSING_ITEM, "Silk Touch pickaxe required before placing ender chest");
        if (sent) {
            if (!outputs.placement().confirmed(equipment.pos())) return new Running("waiting for server equipment placement");
            equipment.placed(ctx, outputs.inventory());
            outputs.mining().trackTemporaryBlock(equipment.pos());
            if (equipment.enderChest()) outputs.mining().trackTemporaryChest(equipment.pos());
            return Success.INSTANCE;
        }
        if (!world.state(equipment.pos()).isReplaceable()) return fail(FailureCode.REFUSED, "temporary position occupied");
        if (!prepared) {
            equipment.preparePlacement(ctx);
            prepared = true;
        }
        NodeResult result = outputs.placement().placeTemporary(ctx, equipment.pos(), equipment.filter());
        if (result instanceof Success) { sent = true; return new Running("confirming temporary placement"); }
        return result;
    }
}
