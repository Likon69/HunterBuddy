package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotConfig;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotStatus;
import com.hunterbuddy.behavior.core.EvidenceKind;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.ProgressPolicy;
import com.hunterbuddy.behavior.core.StopReport;
import com.hunterbuddy.behavior.hooks.Contributor;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.nodes.Condition;
import com.hunterbuddy.behavior.nodes.Guard;
import com.hunterbuddy.behavior.routine.DeathPolicy;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

public final class HunterBot implements Bot {
    private final HunterSettings settings;
    private HunterRuntime runtime;

    public HunterBot(HunterSettings settings) {
        this.settings = Objects.requireNonNull(settings);
    }

    @Override
    public String name() {
        return "hunterbot";
    }

    @Override
    public String description() {
        return "HunterBot: passive trail perception, persistent topology and explained shadow decisions.";
    }

    @Override
    public void onRegister(SettingGroup group) {
        settings.register(group);
    }

    private void requireContext(BotContext context) {
        Objects.requireNonNull(context);
        if (!context.owner().equals("bot:" + name())) throw new IllegalArgumentException("wrong HunterBot owner");
    }

    @Override
    public HookEntry taskEntry(BotContext context) {
        requireContext(context);
        Node work = new HunterObserve(() -> Objects.requireNonNull(runtime, "HunterBot has not started"));
        return new HookEntry(Hook.BOT, context.owner(), Contributor.BOT, 0,
            new Guard(new Condition("hunter-shadow-ready", sensors -> true), work), true, work);
    }

    @Override
    public List<HookEntry> extraEntries(BotContext context) {
        requireContext(context);
        return List.of();
    }

    @Override
    public BotConfig config() {
        return new BotConfig(DeathPolicy.STOP, false,
            new ProgressPolicy(Set.of(EvidenceKind.MILESTONE), Long.MAX_VALUE), 1200);
    }

    @Override
    public void onStart(BotContext context) {
        requireContext(context);
        runtime = new HunterRuntime(settings, HunterBuddyAddon.LOG::info, message -> ChatUtils.info("%s", message));
        runtime.start();
    }

    @Override
    public void onStop(StopReport report) {
        Objects.requireNonNull(report);
        if (runtime != null) runtime.close();
    }

    @Override
    public BotStatus status() {
        return new BotStatus("hunter-shadow", runtime == null ? "shadow: waiting" : runtime.status(), runtime == null ? 0 : runtime.observed());
    }
}
