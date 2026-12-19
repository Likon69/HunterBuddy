package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;

public final class RepeatShulkerCycle extends Decorator {
    private final LogisticsContext logistics;
    private final String role;

    public RepeatShulkerCycle(LogisticsContext logistics, String role, Node child) {
        super("all-shulkers-" + role, child);
        this.logistics = logistics;
        this.role = role;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        NodeResult result = child().execute(ctx);
        if (!(result instanceof Success)) return result;
        ShulkerCycleFacts cycle = logistics.cycle(role);
        Predicate<ItemStack> filter = role.equals(LogisticsRoles.MATERIAL)
            ? LogisticsInventory.accepted(logistics.profile()) : LogisticsInventory.miscellaneous(logistics.profile());
        if (logistics.request().evacuationRequested() || !cycle.unavailable().isEmpty()
            || logistics.world().countMatching(filter) == 0) return result;
        if (!logistics.stored(role)) throw new IllegalStateException("repeating a shulker cycle without a storage receipt");
        ShulkerCycleFacts next = new ShulkerCycleFacts();
        if (role.equals(LogisticsRoles.MATERIAL)) logistics.facts().continueMaterialCycle(next);
        else logistics.facts().continueMiscellaneousCycle(next);
        logistics.forget(role);
        logistics.save(ctx, "another " + role + " shulker needed after confirmed storage");
        child().resetMemory();
        return new Running("remaining objects need another shulker");
    }
}
