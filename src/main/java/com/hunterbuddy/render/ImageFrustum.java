package com.hunterbuddy.render;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;

public final class ImageFrustum {
    private static Frustum current;

    private ImageFrustum() {}

    public static void capture(Frustum frustum) { current = frustum; }

    public static boolean visible(AABB box) {
        Frustum frustum = current;
        return frustum == null || frustum.isVisible(box);
    }
}
