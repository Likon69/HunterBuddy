package com.hunterbuddy.behavior.hunter.route.composition;

public final class HunterFinishRun {
    private HunterFinishRun() {}

    public static void finish(HunterRoute route, HunterRouteEnd end) { finish(route.runState(), end); }

    public static void finish(HunterRunState runState, HunterRouteEnd end) { runState.finishRun(end); }
}
