package com.hunterbuddy.behavior.farmer.mining;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import com.hunterbuddy.behavior.mc.world.MineGeometry;

public final class MineDropReceipt {
    private final MineSiteContext mine;
    private final BlockPos origin;
    private boolean first = true;

    public MineDropReceipt(MineSiteContext mine, BlockPos origin) {
        this.mine = mine;
        this.origin = origin;
    }

    public void begin() {
        mine.facts().beginReceipt(this::inventory, () -> mine.outputs().inventory().playerVersion());
        for (ItemEntity entity : nearby(3)) mine.facts().noteExistingEntity(entityKey(entity), entity.getItem().getCount());
    }

    public boolean observe() {
        Map<String, Integer> visible = new HashMap<>();
        for (ItemEntity entity : nearby(3)) {
            int added = entity.getItem().getCount() - mine.facts().entities().getOrDefault(entityKey(entity), 0);
            if (added > 0) visible.merge(id(entity.getItem()), added, Integer::sum);
        }
        Map<String, Integer> carried = inventory();
        if (mine.outputs().inventory().playerVersion() > mine.facts().receiptVersion()) {
            carried.forEach((item, count) -> {
                int added = Math.max(0, count - mine.facts().before().getOrDefault(item, 0));
                if (added > 0) visible.merge(item, added, Math::max);
            });
        }
        visible.forEach((item, count) -> {
            mine.facts().noteDrop(item, count);
        });
        return !mine.facts().drops().isEmpty();
    }

    public boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && mine.facts().drops().contains(id(stack));
    }

    public int baseline() {
        return mine.facts().drops().stream().mapToInt(item -> mine.facts().before().getOrDefault(item, 0)).sum();
    }

    public int pickupBaseline() {
        int result = first ? baseline() : mine.outputs().inventory().confirmedCount(this::accepts);
        first = false;
        return result;
    }

    public boolean collected() {
        observe();
        if (mine.facts().drops().isEmpty() || nearby(8).stream().anyMatch(e -> accepts(e.getItem()))) return false;
        for (String item : mine.facts().drops()) {
            int needed = mine.facts().before().getOrDefault(item, 0) + mine.facts().dropCounts().getOrDefault(item, 1);
            if (mine.outputs().inventory().confirmedCount(stack -> id(stack).equals(item)) < needed
                || mine.world().countMatching(stack -> !stack.isEmpty() && id(stack).equals(item)) < needed) return false;
        }
        return true;
    }

    public boolean safePickup(BlockPos feet) {
        return pickupPoint(feet) != null;
    }

    public BlockPos pickupPoint(BlockPos item) {
        BlockPos best = null;
        double score = Double.POSITIVE_INFINITY;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                for (int y = -1; y <= 1; y++) {
                    BlockPos feet = item.offset(x, y, z);
                    if (!mine.inside(feet) || !(MineGeometry.standing(mine.world(), feet)
                        || MineGeometry.swimmable(mine.world(), feet))) continue;
                    double cost = feet.distSqr(item) * 16 + feet.distSqr(mine.world().feet());
                    if (cost < score) {
                        score = cost;
                        best = feet;
                    }
                }
            }
        }
        return best;
    }

    private List<ItemEntity> nearby(int radius) {
        return mine.world().client().level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(radius), ItemEntity::isAlive);
    }

    private Map<String, Integer> inventory() {
        Map<String, Integer> result = new HashMap<>();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = mine.world().client().player.getInventory().getItem(slot);
            if (!stack.isEmpty()) result.merge(id(stack), stack.getCount(), Integer::sum);
        }
        return result;
    }

    private String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private String entityKey(ItemEntity entity) {
        return entity.getStringUUID() + "/" + id(entity.getItem());
    }
}
