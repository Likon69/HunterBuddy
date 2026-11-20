package com.hunterbuddy.behavior.bot;

import com.hunterbuddy.behavior.core.progress.ProgressPolicy;
import com.hunterbuddy.behavior.routine.DeathPolicy;
import java.util.Objects;

public record BotConfig(DeathPolicy deathPolicy, boolean resumeAfterReconnect,
                        ProgressPolicy progress, int defaultActionLimitTicks, RestartLimit restartLimit) {
    public BotConfig(DeathPolicy deathPolicy, boolean resumeAfterReconnect,
                     ProgressPolicy progress, int defaultActionLimitTicks) {
        this(deathPolicy, resumeAfterReconnect, progress, defaultActionLimitTicks, RestartLimit.STOP);
    }

    public BotConfig {
        Objects.requireNonNull(deathPolicy);
        Objects.requireNonNull(progress);
        Objects.requireNonNull(restartLimit);
        if (defaultActionLimitTicks < 1) throw new IllegalArgumentException("action limit must be positive");
    }
}
