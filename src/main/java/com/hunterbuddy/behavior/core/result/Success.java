package com.hunterbuddy.behavior.core.result;

public record Success() implements NodeResult {
    public static final Success INSTANCE = new Success();
}
