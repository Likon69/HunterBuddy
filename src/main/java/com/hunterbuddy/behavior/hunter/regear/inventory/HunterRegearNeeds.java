package com.hunterbuddy.behavior.hunter.regear.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.regear.session.HunterObsidianOutcome;
import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HunterRegearNeeds {
    private static final int MAIN_INVENTORY_SLOTS = 36;
    static final int OBSIDIAN_PER_ENDER_CHEST = 8;
    private final HunterRegear regear;
    private final HunterSettings settings;
    private final WorldReader world;



    public List<HunterSupplyNeed> all(boolean withEnderChests) {
        boolean check = settings.autopilot();
        List<HunterSupplyNeed> needs = new ArrayList<>();
        int rockets = settings.integer("regear-rockets-min");
        needs.add(need(HunterSupplyKind.ROCKETS, rockets, Integer.MAX_VALUE));
        needs.add(need(HunterSupplyKind.ELYTRAS, elytraMinimum(), elytraTarget()));
        int gaps = settings.integer("regear-gaps-goal");
        needs.add(need(HunterSupplyKind.FOOD, Math.min(settings.integer("regear-gaps-min"), gaps), gaps));
        int totems = settings.integer("regear-totems-goal");
        needs.add(need(HunterSupplyKind.TOTEMS, Math.min(settings.integer("regear-totems-min"), totems), totems));
        needs.add(new HunterSupplyNeed(HunterSupplyKind.CHESTPLATE, regear.triggers().chestplatesHeld(), 1, 1));
        if (check) needs.add(need(HunterSupplyKind.LIGHTER, 1, 1));
        if (check) needs.add(need(HunterSupplyKind.OBSIDIAN, HunterObsidianOutcome.triggerMinimum(settings.integer("regear-obsidian-min"), obsidianTarget(), regear.obsidianContinues()), obsidianTarget()));
        if (withEnderChests) needs.add(need(HunterSupplyKind.ENDER_CHESTS, enderChestFloor() + 1, Math.max(settings.integer("regear-ender-chests-goal"), enderChestFloor() + 1) + chestsForMissingObsidian()));
        return needs;
    }

    public List<HunterSupplyNeed> triggers() {
        return all(false).stream().filter(need -> need.kind() != HunterSupplyKind.OBSIDIAN || !regear.obsidianExhausted())
            .filter(need -> need.kind() != HunterSupplyKind.ELYTRAS || !regear.elytrasExhausted())
            .filter(HunterSupplyNeed::unmet).toList();
    }

    public boolean triggered() {
        return !triggers().isEmpty();
    }

    public String triggerSummary() {
        List<HunterSupplyNeed> triggers = triggers();
        return triggers.isEmpty() ? "none" : triggers.stream().map(need -> need.kind().label + " " + need.have() + "/" + need.minimum()).collect(Collectors.joining(", "));
    }

    List<HunterSupplyNeed> unmet() {
        return all(true).stream().filter(HunterSupplyNeed::unmet).toList();
    }

    private int chestsForMissingObsidian() {
        return (Math.max(0, obsidianTarget() - world.count(Items.OBSIDIAN)) + OBSIDIAN_PER_ENDER_CHEST - 1) / OBSIDIAN_PER_ENDER_CHEST;
    }

    public int enderChests() {
        return world.countMatching(HunterSupplyKind.ENDER_CHESTS.filter);
    }

    public int enderChestFloor() {
        return Math.max(ConsumablePolicy.ENDER_CHESTS_MIN, settings.integer("regear-ender-chests"));
    }

    public int shulkerCount() {
        return (int) carried().stream().filter(ShulkerSignature::isShulker).count();
    }

    private int elytraCount() {
        return world.countMatching(HunterSupplyKind.ELYTRAS.filter);
    }

    private int elytraTarget() {
        return settings.integer("regear-elytras-goal");
    }

    public boolean elytrasBelowMinimum() {
        return HunterElytraFloor.exhausted(elytraCount(), settings.integer("regear-elytras-min"), elytraTarget());
    }

    private int elytraMinimum() {
        return HunterElytraFloor.minimum(settings.integer("regear-elytras-min"), elytraTarget());
    }

    public int obsidianTarget() {
        return Math.max(settings.integer("regear-obsidian-goal"), 14 + settings.integer("portal-obsidian-reserve"));
    }

    public int freeSlots() {
        InventoryLayout layout = new InventoryLayout(world);
        return (int) IntStream.range(0, MAIN_INVENTORY_SLOTS).filter(slot -> layout.stack(slot).isEmpty()).count();
    }

    public static boolean roomLeft(int free, int obsidian) {
        return free > reservedSlots(obsidian);
    }

    public static int reservedSlots(int obsidian) {
        return 2 + (obsidian == 0 ? 1 : 0);
    }

    public static String inventoryFull(int free, int obsidian) {
        return "inventory full: free=" + free + " reserve=" + reservedSlots(obsidian);
    }

    static List<HunterSupplyNeed> nonRocketTargets(List<HunterSupplyNeed> needs) {
        return List.of(HunterSupplyKind.ELYTRAS, HunterSupplyKind.CHESTPLATE, HunterSupplyKind.FOOD, HunterSupplyKind.TOTEMS,
            HunterSupplyKind.LIGHTER, HunterSupplyKind.ENDER_CHESTS, HunterSupplyKind.OBSIDIAN).stream()
            .flatMap(kind -> needs.stream().filter(need -> need.kind() == kind && need.missing() > 0)).toList();
    }

    public List<ItemStack> carried() {
        InventoryLayout layout = new InventoryLayout(world);
        return IntStream.range(0, MAIN_INVENTORY_SLOTS).mapToObj(layout::stack).toList();
    }

    static List<HunterSupplyTake> plan(List<HunterSupplyNeed> needs, List<ItemStack> contents, List<ItemStack> carried, int obsidian,
                                      HunterSupplyKind roundKind, Consumer<String> log) {
        if (roundKind == HunterSupplyKind.ROCKETS) {
            return needs.stream().filter(need -> need.kind() == HunterSupplyKind.ROCKETS).findFirst()
                .map(need -> HunterRocketRoom.plan(need.missing(), contents, carried, reservedSlots(obsidian), log)).orElse(List.of());
        }
        int freeSlots = (int) carried.stream().filter(ItemStack::isEmpty).count();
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
        return new HunterSupplyNeed(kind, world.countMatching(kind.filter), minimum, target);
    }

    private static List<Integer> slots(HunterSupplyKind kind, List<ItemStack> contents) {
        Comparator<Integer> order = kind == HunterSupplyKind.ELYTRAS
            ? Comparator.comparingInt(slot -> -(contents.get(slot).getMaxDamage() - contents.get(slot).getDamageValue()))
            : Comparator.naturalOrder();
        return IntStream.range(0, contents.size()).filter(slot -> kind.filter.test(contents.get(slot))).boxed().sorted(order).toList();
    }

    public HunterRegearNeeds(HunterRegear regear, HunterSettings settings, WorldReader world) {
        this.regear = regear;
        this.settings = settings;
        this.world = world;
    }

}
