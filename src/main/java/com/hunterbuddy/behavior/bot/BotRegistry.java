package com.hunterbuddy.behavior.bot;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public final class BotRegistry {
    private final Map<String, Supplier<? extends Bot>> factories = new LinkedHashMap<>();
    private final Map<String, Supplier<List<BotAction>>> actions = new LinkedHashMap<>();

    public void register(String name, Supplier<? extends Bot> factory) {
        register(name, factory, List::of);
    }

    public void register(String name, Supplier<? extends Bot> factory, Supplier<List<BotAction>> botActions) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("empty bot name");
        Objects.requireNonNull(factory);
        Objects.requireNonNull(botActions);
        if (factories.containsKey(name)) throw new IllegalArgumentException("duplicate bot: " + name);
        factories.put(name, factory);
        actions.put(name, botActions);
    }

    public Map<String, List<BotAction>> actions() {
        Map<String, List<BotAction>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Supplier<List<BotAction>>> entry : actions.entrySet()) {
            List<BotAction> list = Objects.requireNonNull(entry.getValue().get(), "bot actions returned null: " + entry.getKey());
            if (!list.isEmpty()) result.put(entry.getKey(), List.copyOf(list));
        }
        return result;
    }

    public List<String> names() {
        return List.copyOf(factories.keySet());
    }

    public Bot create(String name) {
        Supplier<? extends Bot> factory = factories.get(Objects.requireNonNull(name));
        if (factory == null) throw new IllegalArgumentException("unknown bot: " + name);
        Bot bot = Objects.requireNonNull(factory.get(), "bot factory returned null: " + name);
        if (!name.equals(bot.name())) throw new IllegalArgumentException("bot factory name mismatch: " + name);
        return bot;
    }
}
