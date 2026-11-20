package com.hunterbuddy.behavior.hunter.perception.entities;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Set;

public final class HunterNaturalSpecies {
    private static final Set<String> OVERWORLD_DATA = Set.of(
        "allay", "armadillo", "axolotl", "bat", "bogged", "breeze",
        "camel", "cat", "cave_spider", "chicken", "cod", "cow",
        "creeper", "dolphin", "donkey", "drowned", "enderman", "evoker",
        "fox", "frog", "glow_squid", "goat", "guardian", "horse",
        "husk", "illusioner", "iron_golem", "llama", "mooshroom", "nautilus",
        "ocelot", "panda", "parched", "parrot", "pig", "pillager",
        "polar_bear", "pufferfish", "rabbit", "ravager", "salmon", "sheep",
        "silverfish", "skeleton", "slime", "spider", "squid", "stray",
        "tropical_fish", "turtle", "villager", "vindicator", "witch", "wolf",
        "zombie", "zombie_horse", "zombie_villager");
    private static final Set<String> OVERWORLD_JAVA_SPAWNED = Set.of(
        "bee", "creaking", "elder_guardian", "phantom", "skeleton_horse", "tadpole", "trader_llama", "vex", "wandering_trader");
    private static final Set<String> NETHER_DATA = Set.of(
        "blaze", "chicken", "enderman", "ghast", "hoglin", "magma_cube", "piglin",
        "piglin_brute", "skeleton", "strider", "wither_skeleton", "zombified_piglin");

    public boolean natural(HunterDimension dimension, String species) {
        return dimension == HunterDimension.NETHER ? NETHER_DATA.contains(species)
            : OVERWORLD_DATA.contains(species) || OVERWORLD_JAVA_SPAWNED.contains(species);
    }
}
