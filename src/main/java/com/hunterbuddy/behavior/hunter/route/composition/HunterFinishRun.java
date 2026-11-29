package com.hunterbuddy.behavior.hunter.route.composition;

public final class HunterFinishRun {
    private HunterFinishRun() {}

    public static void finish(HunterRoute route, HunterRouteEnd end) { route.runState().finishRun(end); }
}
