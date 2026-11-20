package com.hunterbuddy.behavior.hunter.perception.entities;

import java.util.List;

public record HunterMobFacts(String species, HunterMobTraits traits, List<HunterItemFacts> items, HunterCarry carry) {
    public HunterMobFacts {
        items = List.copyOf(items);
    }
}
