package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.core.result.ExitReason;

record MemoryLoadResult(boolean ready, ExitReason stopReason, String stopDetail) {
    static final MemoryLoadResult READY = new MemoryLoadResult(true, null, null);
    static final MemoryLoadResult WAITING = new MemoryLoadResult(false, null, null);

    static MemoryLoadResult stop(ExitReason reason, String detail) {
        return new MemoryLoadResult(false, reason, detail);
    }

    boolean stops() {
        return stopReason != null;
    }
}
