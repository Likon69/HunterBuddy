package com.hunterbuddy.util;

import org.lwjgl.sdl.SDLMouse;

public final class MouseButtons {
    private MouseButtons() {}

    public static boolean isDown(int button) {
        return (SDLMouse.SDL_GetMouseState(null, null) & (1 << (button - 1))) != 0;
    }
}
