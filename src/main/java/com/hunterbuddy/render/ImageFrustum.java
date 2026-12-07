package com.hunterbuddy.render;

import net.minecraft.client.render.Frustum;
import net.minecraft.util.math.Box;

public final class ImageFrustum {
    private static Frustum current;

    private ImageFrustum() {}

    public static void capture(Frustum frustum) { current = frustum; }

    public static boolean visible(Box box) {
        Frustum frustum = current;
        return frustum == null || frustum.isVisible(box);
    }
}
