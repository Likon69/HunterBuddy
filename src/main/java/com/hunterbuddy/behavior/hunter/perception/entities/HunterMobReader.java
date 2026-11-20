package com.hunterbuddy.behavior.hunter.perception.entities;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;

public final class HunterMobReader {
    private final HunterNaturalEquipment equipment;
    private final HunterNaturalCarriedBlocks blocks;
    private final HunterNaturalSpecies species;

    public HunterMobReader(HunterNaturalEquipment equipment, HunterNaturalCarriedBlocks blocks, HunterNaturalSpecies species) {
        this.equipment = equipment;
        this.blocks = blocks;
        this.species = species;
    }

    public List<HunterSignal.Kind> kinds(HunterMobFacts facts, HunterDimension dimension, int y) {
        List<HunterSignal.Kind> kinds = new ArrayList<>();
        add(kinds, HunterSignal.Kind.MOB_MASS, facts.traits().monster() && dimension.openSky(y));
        add(kinds, HunterSignal.Kind.MOB_EQUIPPED, equipped(facts, dimension));
        add(kinds, HunterSignal.Kind.MOB_GEAR, gear(facts));
        add(kinds, HunterSignal.Kind.PERSISTENT_MOB, named(facts));
        if (carried(facts)) kinds.add(carriedKind(facts, dimension));
        add(kinds, HunterSignal.Kind.MOB_OUT_OF_PLACE, outOfPlace(facts, dimension));
        return kinds;
    }

    private void add(List<HunterSignal.Kind> kinds, HunterSignal.Kind kind, boolean present) {
        if (present) kinds.add(kind);
    }

    private boolean equipped(HunterMobFacts facts, HunterDimension dimension) {
        return dimension == HunterDimension.OVERWORLD && equipment.armed(facts.species())
            && facts.items().stream().anyMatch(item -> equipment.natural(facts.species(), item) || item.enchanted());
    }

    private boolean gear(HunterMobFacts facts) {
        return facts.traits().monster() && facts.items().stream().anyMatch(item -> !equipment.natural(facts.species(), item));
    }

    private boolean named(HunterMobFacts facts) { return facts.traits().mob() && facts.traits().named() && !facts.traits().tamed(); }

    private boolean carried(HunterMobFacts facts) { return facts.carry().carrying() && !facts.carry().excluded(); }

    private HunterSignal.Kind carriedKind(HunterMobFacts facts, HunterDimension dimension) {
        return blocks.natural(dimension, facts.carry().block()) ? HunterSignal.Kind.ENDERMAN_CARRY : HunterSignal.Kind.ENDERMAN_BLOCK;
    }

    private boolean outOfPlace(HunterMobFacts facts, HunterDimension dimension) {
        return facts.traits().mob() && !facts.traits().tamed() && !species.natural(dimension, facts.species());
    }
}
