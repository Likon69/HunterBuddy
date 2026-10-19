package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.item.ItemStack;

public final class HunterRegearNeeds {
    private final HunterRoute route;

    HunterRegearNeeds(HunterRoute route) {
        this.route = route;
    }

    List<HunterSupplyNeed> all(boolean withEnderChests) {
        boolean check = route.settings.portalCheck() || route.crossingRefused;
        List<HunterSupplyNeed> needs = new ArrayList<>();
        if (withEnderChests) needs.add(need(HunterSupplyKind.ENDER_CHESTS, enderChestFloor() + 1, enderChestFloor() + 1));
        needs.add(need(HunterSupplyKind.CHESTPLATE, 1, 1));
        int elytras = route.settings.integer("regear-elytras");
        needs.add(need(HunterSupplyKind.ELYTRAS, elytras, elytras));
        if (check) needs.add(need(HunterSupplyKind.LIGHTER, 1, 1));
        int rockets = route.settings.integer("regear-rockets");
        needs.add(need(HunterSupplyKind.ROCKETS, rockets, rockets * 2));
        int food = route.settings.integer("regear-food");
        needs.add(need(HunterSupplyKind.FOOD, food, food));
        if (check) needs.add(need(HunterSupplyKind.OBSIDIAN, obsidianTarget(), obsidianTarget()));
        return needs;
    }

    boolean triggered() {
        return all(false).stream().anyMatch(HunterSupplyNeed::unmet);
    }

    List<HunterSupplyNeed> unmet() {
        return all(true).stream().filter(HunterSupplyNeed::unmet).toList();
    }

    int enderChests() {
        return route.world.countMatching(HunterSupplyKind.ENDER_CHESTS.filter);
    }

    int enderChestFloor() {
        return Math.max(ConsumablePolicy.ENDER_CHESTS_MIN, route.settings.integer("regear-ender-chests"));
    }

    int obsidianTarget() {
        return 14 + route.settings.integer("portal-obsidian-reserve");
    }

    int freeSlots() {
        InventoryLayout layout = new InventoryLayout(route.world);
        return (int) IntStream.range(0, 36).filter(slot -> layout.stack(slot).isEmpty()).count();
    }

    static List<HunterSupplyTake> plan(List<HunterSupplyNeed> needs, List<ItemStack> contents, int freeSlots) {
        List<HunterSupplyTake> takes = new ArrayList<>();
        int free = freeSlots;
        for (HunterSupplyNeed need : needs) {
            if (!need.unmet()) continue;
            int remaining = need.missing();
            for (int slot : slots(need.kind(), contents)) {
                if (remaining <= 0 || free <= 0) break;
                ItemStack stack = contents.get(slot);
                int count = Math.min(stack.getCount(), remaining);
                takes.add(new HunterSupplyTake(need.kind(), slot, stack, count));
                remaining -= count;
                free--;
            }
        }
        return takes;
    }

    static long coverage(List<HunterSupplyNeed> unmet, List<ItemStack> contents) {
        long score = 0;
        for (HunterSupplyNeed need : unmet) {
            int available = contents.stream().filter(need.kind().filter).mapToInt(ItemStack::getCount).sum();
            score += Math.min(available, need.shortfall()) + (available >= need.shortfall() ? 1_000_000L : 0);
        }
        return score;
    }

    private HunterSupplyNeed need(HunterSupplyKind kind, int minimum, int target) {
        return new HunterSupplyNeed(kind, route.world.countMatching(kind.filter), minimum, target);
    }

    private static List<Integer> slots(HunterSupplyKind kind, List<ItemStack> contents) {
        Comparator<Integer> order = kind == HunterSupplyKind.ELYTRAS
            ? Comparator.comparingInt(slot -> -(contents.get(slot).getMaxDamage() - contents.get(slot).getDamage()))
            : Comparator.naturalOrder();
        return IntStream.range(0, contents.size()).filter(slot -> kind.filter.test(contents.get(slot))).boxed().sorted(order).toList();
    }
}
