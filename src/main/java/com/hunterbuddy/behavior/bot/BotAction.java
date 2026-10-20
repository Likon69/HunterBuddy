package com.hunterbuddy.behavior.bot;

import java.util.Objects;

public record BotAction(String name, Runnable run) {
    public BotAction {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("empty action name");
        Objects.requireNonNull(run);
    }
}
