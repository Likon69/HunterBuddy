package com.hunterbuddy.behavior.resource;

import baritone.api.pathing.goals.Goal;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.Item;

public record BaritoneIntent(Goal goal, boolean allowBreak, boolean allowPlace, List<Item> placementItems) {
    public BaritoneIntent(Goal goal, boolean allowBreak, boolean allowPlace) { this(goal, allowBreak, allowPlace, null); }
    public BaritoneIntent {
        Objects.requireNonNull(goal);
        placementItems = placementItems == null ? null : List.copyOf(placementItems);
    }
}
