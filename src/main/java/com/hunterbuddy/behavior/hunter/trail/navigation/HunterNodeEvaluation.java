package com.hunterbuddy.behavior.hunter.trail.navigation;


public final class HunterNodeEvaluation {

    private long evaluatedAt;
    private double crossingRatio;

    public void noteEvaluatedAt(long now) { evaluatedAt = now; }
    void noteRatio(double ratio) { crossingRatio = ratio; }
    public long evaluatedAt() { return evaluatedAt; }
    public double crossingRatio() { return crossingRatio; }
}
