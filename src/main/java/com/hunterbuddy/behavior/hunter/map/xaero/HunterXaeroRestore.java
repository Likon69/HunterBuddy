package com.hunterbuddy.behavior.hunter.map.xaero;

import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.orbit.EventHandler;

public final class HunterXaeroRestore {
    @EventHandler
    private void onOpenScreen(OpenScreenEvent event) { HunterXaeroView.instance().screenOpening(event.screen); }

    @EventHandler
    private void onGameLeft(GameLeftEvent event) { HunterXaeroView.instance().worldLeft(); }
}
