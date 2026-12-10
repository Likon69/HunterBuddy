package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.journal.run.HunterStartNotes;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotConfig;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotStatus;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.bot.RestartLimit;
import com.hunterbuddy.behavior.core.progress.EvidenceKind;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.progress.ProgressPolicy;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hooks.Contributor;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hooks.HookEntry;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.routine.DeathPolicy;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

public class HunterBot implements Bot {
    protected final HunterSettings settings;
    protected HunterRuntime runtime;

    public HunterBot(HunterSettings settings) {
        this.settings = Objects.requireNonNull(settings);
    }

    @Override
    public String name() {
        return "hunterbot";
    }

    @Override
    public String description() {
        return "HunterBot: regional trail perception, explained shadow decisions and optional behavior tree flight.";
    }

    @Override
    public void onRegister(SettingGroup group) {
        settings.register(group);
    }

    protected final void requireContext(BotContext context) {
        Objects.requireNonNull(context);
        if (!context.owner().equals("bot:" + name())) throw new IllegalArgumentException("wrong HunterBot owner");
    }

    @Override
    public HookEntry taskEntry(BotContext context) {
        requireContext(context);
        Node work = new Timeout(Integer.MAX_VALUE, new HunterObserveTrails(() -> Objects.requireNonNull(runtime, "HunterBot has not started")));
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
        return new BotConfig(DeathPolicy.STOP, settings.resumeAfterDisconnect(),
            new ProgressPolicy(EnumSet.allOf(EvidenceKind.class), Long.MAX_VALUE), 1200, RestartLimit.WAIT);
    }

    @Override
    public void onStart(BotContext context) {
        requireContext(context);
        runtime = new HunterRuntime(settings, HunterBuddyAddon.LOG::info, message -> {
            if (message.startsWith("HunterBot FOUND kind=BASE ") || message.startsWith("HunterBot FOUND kind=STASH "))
                ChatUtils.info("%s", CoordinateCensor.apply(message));
        });
        runtime.start();
        if (getClass() == HunterBot.class) HunterStartNotes.watching();
    }

    @Override
    public void onStop(StopReport report) {
        Objects.requireNonNull(report);
        if (runtime != null) HunterJournal.get().stopped(HunterActivity.stopped(runtime.world().server(), String.valueOf(report.reason()), String.valueOf(report.detail())));
        if (runtime != null) runtime.log("STOP reason=" + report.reason() + " detail=" + report.detail());
        if (runtime != null) runtime.close();
    }

    @Override
    public BotStatus status() {
        return new BotStatus("hunterbot", runtime == null ? "waiting" : runtime.status(), runtime == null ? 0 : runtime.chunks().observed());
    }
}
