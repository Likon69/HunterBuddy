package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;

public enum HunterPathReason {
    UNREACHABLE("unreachable", FailureCode.UNREACHABLE),
    BUDGET("budget", FailureCode.BUDGET),
    HIGHWAY("highway", FailureCode.REFUSED);

    private final String label;
    private final FailureCode code;

    HunterPathReason(String label, FailureCode code) {
        this.label = label;
        this.code = code;
    }

    public String label() { return label; }

    public OperationFailure failure() { return new OperationFailure(code, "flight path unavailable: " + label); }
}
