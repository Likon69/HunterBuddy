package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.OperationFailure;

enum HunterPathReason {
    UNREACHABLE("unreachable", FailureCode.UNREACHABLE),
    BUDGET("budget", FailureCode.BUDGET),
    HIGHWAY("highway", FailureCode.REFUSED),
    ADVANCE_LIMIT("advance-limit", FailureCode.BUDGET);

    private final String label;
    private final FailureCode code;

    HunterPathReason(String label, FailureCode code) {
        this.label = label;
        this.code = code;
    }

    String label() { return label; }

    OperationFailure failure() { return new OperationFailure(code, "flight path unavailable: " + label); }
}
