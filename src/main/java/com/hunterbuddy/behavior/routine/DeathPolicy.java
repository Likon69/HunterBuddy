package com.hunterbuddy.behavior.routine;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.nodes.recovery.StopBot;

public enum DeathPolicy {
    STOP;

    public Node behavior() {
        return new StopBot(ExitReason.DEAD, "Player died");
    }
}
