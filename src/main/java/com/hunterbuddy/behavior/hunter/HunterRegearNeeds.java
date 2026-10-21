package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.item.ItemStack;

public final class HunterRegearNeeds {
    private final HunterRoute route;

    HunterRegearNeeds(HunterRoute route) {
        this.route = route;
    }

    List<HunterSupplyNeed> all(boolean withEnderChests) {
        boolean check = route.crossingRefused ? HunterPortalMaterials.toolsRefusal(route) == null : route.settings.portalCheck();
        List<HunterSupplyNeed> needs = new ArrayList<>();
        int rockets = route.settings.integer("regear-rockets");
        needs.add(need(HunterSupplyKind.ROCKETS, rockets, Integer.MAX_VALUE));
        int elytras = route.settings.integer("regear-elytras");
        needs.add(need(HunterSupplyKind.ELYTRAS, elytras, elytras));
        int food = route.settings.integer("regear-food");
        needs.add(need(HunterSupplyKind.FOOD, food, food));
        needs.add(need(HunterSupplyKind.CHESTPLATE, 1, 1));
        if (check) needs.add(need(HunterSupplyKind.LIGHTER, 1, 1));
        if (check) needs.add(need(HunterSupplyKind.OBSIDIAN, obsidianTarget(), obsidianTarget()));
        if (withEnderChests) needs.add(need(HunterSupplyKind.ENDER_CHESTS, enderChestFloor() + 1, enderChestFloor() + 1));
        return needs;
    }

    List<HunterSupplyNeed> triggers() {
        return all(false).stream().filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN || !route.regear.obsidianExhausted)
            .filter(HunterSupplyNeed::unmet).toList();
    }

    boolean triggered() {
        return !triggers().isEmpty();
    }

    String triggerSummary() {
        List<HunterSupplyNeed> triggers = triggers();
        return triggers.isEmpty() ? "none" : triggers.stream().map(need -> need.kind().label + " " + need.have() + "/" + need.minimum()).collect(Collectors.joining(", "));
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

    static int reservedSlots(int obsidian) {
        return 2 + (obsidian == 0 ? 1 : 0);
    }

    static List<HunterSupplyNeed> nonRocketTargets(List<HunterSupplyNeed> needs) {
        return List.of(HunterSupplyKind.ELYTRAS, HunterSupplyKind.CHESTPLATE, HunterSupplyKind.FOOD,
            HunterSupplyKind.LIGHTER, HunterSupplyKind.ENDER_CHESTS, HunterSupplyKind.OBSIDIAN).stream()
            .flatMap(kind -> needs.stream().filter(need -> need.kind() == kind && need.missing() > 0)).toList();
    }

    static List<HunterSupplyTake> plan(List<HunterSupplyNeed> needs, List<ItemStack> contents, int freeSlots, int obsidian,
                                      HunterSupplyKind roundKind) {
        List<HunterSupplyTake> takes = new ArrayList<>();
        int free = Math.max(0, freeSlots - reservedSlots(obsidian));
        List<HunterSupplyNeed> targets = roundKind == HunterSupplyKind.ROCKETS
            ? needs.stream().filter(need -> need.kind() == HunterSupplyKind.ROCKETS).toList() : nonRocketTargets(needs);
        for (HunterSupplyNeed need : targets) {
            int remaining = need.missing();
            for (int slot : slots(need.kind(), contents)) {
                if (remaining <= 0 || free <= 0) break;
                ItemStack stack = contents.get(slot);
                int count = Math.min(stack.getCount(), remaining);
                takes.add(new HunterSupplyTake(need.kind(), slot, stack.copy(), count));
                remaining -= count;
                free--;
            }
        }
        return takes;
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
