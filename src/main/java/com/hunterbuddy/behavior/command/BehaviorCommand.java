package com.hunterbuddy.behavior.command;

import com.hunterbuddy.behavior.core.result.BehaviorStatus;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.modules.TreeJava;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

public final class BehaviorCommand extends Command {
    public BehaviorCommand() {
        super("bt", "Control HunterBot and FarmerBuddy behavior trees.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.then(literal("bots").executes(context -> control(() ->
            info("Bots: %s", String.join(", ", module().botNames())))));
        builder.then(literal("start").then(literal("farmerbuddy").executes(context -> control(() -> {
            module().startBot("farmerbuddy");
            info("Started farmerbuddy.");
        }))));
        builder.then(literal("switch").then(literal("farmerbuddy").executes(context -> control(() -> {
            module().switchBot("farmerbuddy");
            info("Switch to farmerbuddy requested.");
        }))));
        builder.then(literal("stop").executes(context -> control(() ->
            module().stopEngine(ExitReason.STOPPED, "Stopped by .bt stop"))));
        builder.then(literal("status").executes(context -> control(() ->
            BehaviorStatus.lines(module().snapshot()).forEach(line -> info("%s", line)))));
        builder.then(literal("stats").executes(context -> control(() ->
            BehaviorStatus.statsLines(module().snapshot()).forEach(line -> info("%s", line))))
            .then(literal("reset").executes(context -> control(() -> { module().resetStats(); info("Statistics reset."); }))));
        builder.then(literal("why").executes(context -> control(() -> module().why().forEach(line -> info("%s", line)))));
        builder.then(literal("routines").executes(context -> control(() -> module().routineStatus().forEach(line -> info("%s", line)))));
        builder.then(literal("plugins").executes(context -> control(() -> module().pluginStatus().forEach(line -> info("%s", line)))));
        builder.then(literal("routine").then(argument("slot", StringArgumentType.word())
            .then(argument("name", StringArgumentType.word()).executes(context -> control(() -> {
                module().selectRoutine(StringArgumentType.getString(context, "slot"), StringArgumentType.getString(context, "name"));
                info("Routine change requested.");
            })))));
        builder.then(literal("plugin").then(argument("name", StringArgumentType.word())
            .then(literal("on").executes(context -> control(() -> module().setPlugin(StringArgumentType.getString(context, "name"), true))))
            .then(literal("off").executes(context -> control(() -> module().setPlugin(StringArgumentType.getString(context, "name"), false))))));
        builder.then(literal("outputs").executes(context -> control(() ->
            module().outputStatus().forEach(line -> info("%s", line)))));
        builder.then(literal("farmer").then(literal("zone").executes(context -> control(() ->
            module().farmerZoneStatus().forEach(line -> info("%s", line)))))
            .then(literal("reset").executes(context -> control(() -> {
                module().farmerReset();
                info("FarmerBuddy mission reset.");
            }))));
    }

    private TreeJava module() {
        TreeJava module = Modules.get().get(TreeJava.class);
        if (module == null) throw new IllegalStateException("TreeJava is not registered");
        return module;
    }

    private int control(Runnable action) {
        try {
            action.run();
            return SINGLE_SUCCESS;
        } catch (RuntimeException ex) {
            error("%s", ex.getMessage());
            return 0;
        }
    }
}
