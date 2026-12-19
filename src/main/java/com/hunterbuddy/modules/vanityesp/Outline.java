package com.hunterbuddy.modules.vanityesp;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Outline {
    private Outline() {
    }

    static void box(Render3DEvent event, AABB box, FeatureStyle style) {
        event.renderer.box(box, style.sideColor.get(), style.lineColor.get(), style.shapeMode(), 0);
    }

    static void block(Render3DEvent event, BlockPos pos, FeatureStyle style) {
        event.renderer.box(pos, style.sideColor.get(), style.lineColor.get(), style.shapeMode(), 0);
    }

    static void tracer(Render3DEvent event, Vec3 target, FeatureStyle style) {
        if (!style.tracers.get()) return;
        event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z, target.x, target.y, target.z,
            style.tracerColor.get());
    }
}
