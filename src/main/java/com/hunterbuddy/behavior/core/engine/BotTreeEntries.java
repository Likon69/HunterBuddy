package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TreeValidator;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.hooks.Contributor;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.nodes.flow.ReactiveSelector;
import com.hunterbuddy.behavior.nodes.recovery.Fail;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

final class BotTreeEntries {
    private BotTreeEntries() {
    }

    static List<HookEntry> botEntries(Bot next, BotContext context) {
        HookEntry task = Objects.requireNonNull(next.taskEntry(context));
        if (task.hook() != Hook.BOT || task.contributor() != Contributor.BOT
            || !task.owner().equals(context.owner())) throw new IllegalArgumentException("invalid bot entry");
        List<HookEntry> entries = new ArrayList<>();
        entries.add(task);
        for (HookEntry entry : List.copyOf(next.extraEntries(context))) {
            if (entry.contributor() != Contributor.BOT || !entry.owner().equals(context.owner())) {
                throw new IllegalArgumentException("invalid bot extra entry owner or contributor");
            }
            if (entry.hook() != Hook.BOT_PRE && entry.hook() != Hook.BOT_POST && entry.hook() != Hook.RECOVERY) {
                throw new IllegalArgumentException("bot extra hook forbidden: " + entry.hook());
            }
            entries.add(entry);
        }
        TreeValidator.validateContributions(entries);
        entries.forEach(entry -> checkInactive(entry.guard()));
        return List.copyOf(entries);
    }

    private static void checkInactive(Node node) {
        if (node.active() || node.suspended()) throw new IllegalArgumentException("bot entry node active in another tree: " + node.name());
        node.children().forEach(BotTreeEntries::checkInactive);
    }

    static Node recoveryOptions(int level, List<HookEntry> entries, List<ReactiveSelector> groups) {
        List<HookEntry> selected = entries.stream()
            .filter(entry -> entry.hook() == Hook.RECOVERY && entry.recoveryLevel() == level)
            .sorted(Comparator.comparingInt(HookEntry::priority).reversed()).toList();
        if (selected.isEmpty()) {
            return level == 2 ? new Fail(FailureCode.NO_OPTION, "no simulated alternative") : new Succeed();
        }
        selected.forEach(entry -> entry.guard().flightAware(entry.flightAware()));
        ReactiveSelector choices = new ReactiveSelector("bot-recovery-options-" + level,
            selected.stream().map(HookEntry::guard).toArray(Node[]::new));
        groups.add(choices);
        return choices;
    }
}
