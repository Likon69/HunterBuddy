package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.Items;

public final class HunterNaturalEquipment {
    private static final Set<String> ARMOR_TIERS = armorTiers();
    private static final Set<String> PUMPKINS = Set.of("jack_o_lantern", "carved_pumpkin");
    private static final Set<String> ARMED_FAMILIES = Set.of("zombie", "zombie_villager", "husk", "skeleton", "stray", "bogged", "parched");
    private static final Map<String, Table> TABLES = tables();

    private record Table(Set<String> items, boolean piglinLoved, boolean piglinFood) {
        boolean accepts(HunterItemFacts item) {
            return items.contains(item.id()) || piglinLoved && item.piglinLoved() || piglinFood && item.piglinFood();
        }
    }

    public boolean natural(String species, HunterItemFacts item) {
        Table table = TABLES.get(species);
        return table != null && table.accepts(item);
    }

    public boolean naturalArmorStand(ArmorStandEntity stand) {
        boolean helmet = stand.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.IRON_HELMET) && stand.getEquippedStack(EquipmentSlot.HEAD).getCount() == 1;
        boolean chestplate = stand.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.IRON_CHESTPLATE);
        boolean others = stand.getEquippedStack(EquipmentSlot.MAINHAND).isEmpty() && stand.getEquippedStack(EquipmentSlot.OFFHAND).isEmpty()
            && stand.getEquippedStack(EquipmentSlot.LEGS).isEmpty() && stand.getEquippedStack(EquipmentSlot.FEET).isEmpty();
        boolean headEmpty = stand.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
        boolean chestEmpty = stand.getEquippedStack(EquipmentSlot.CHEST).isEmpty();
        return others && (helmet && chestEmpty || chestplate && headEmpty);
    }

    public boolean armed(String species) { return ARMED_FAMILIES.contains(species); }

    private static Map<String, Table> tables() {
        Map<String, Table> tables = new HashMap<>();
        Table zombie = plain(union(Set.of("iron_sword", "iron_spear", "iron_shovel"), ARMOR_TIERS, PUMPKINS));
        Table skeleton = plain(union(Set.of("bow"), ARMOR_TIERS, PUMPKINS));
        for (String species : Set.of("zombie", "zombie_villager", "husk")) tables.put(species, zombie);
        for (String species : Set.of("skeleton", "stray", "bogged", "parched")) tables.put(species, skeleton);
        tables.putAll(nether());
        tables.putAll(illagersAndOthers());
        return Map.copyOf(tables);
    }

    private static Map<String, Table> nether() {
        Set<String> golden = Set.of("golden_helmet", "golden_chestplate", "golden_leggings", "golden_boots", "golden_sword", "golden_spear", "crossbow");
        return Map.of(
            "piglin", new Table(golden, true, true),
            "piglin_brute", new Table(Set.of("golden_axe"), true, false),
            "zombified_piglin", new Table(Set.of("golden_sword", "golden_spear", "warped_fungus_on_a_stick"), true, false),
            "wither_skeleton", plain(Set.of("stone_sword")));
    }

    private static Map<String, Table> illagersAndOthers() {
        return Map.of(
            "drowned", plain(Set.of("trident", "fishing_rod", "nautilus_shell")),
            "vindicator", plain(Set.of("iron_axe")),
            "pillager", plain(Set.of("crossbow")),
            "illusioner", plain(Set.of("bow")),
            "vex", plain(Set.of("iron_sword")),
            "witch", plain(Set.of("potion")));
    }

    private static Table plain(Set<String> items) { return new Table(items, false, false); }

    private static Set<String> armorTiers() {
        Set<String> tiers = new HashSet<>();
        for (String material : new String[] {"leather", "copper", "golden", "chainmail", "iron", "diamond"}) {
            for (String piece : new String[] {"helmet", "chestplate", "leggings", "boots"}) tiers.add(material + "_" + piece);
        }
        return Set.copyOf(tiers);
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        Set<String> all = new HashSet<>();
        for (Set<String> set : sets) all.addAll(set);
        return Set.copyOf(all);
    }
}
