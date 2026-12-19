package com.hunterbuddy.modules.rotationdetector;

import java.util.Set;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class DetectionRenderer {
    private final Minecraft mc = Minecraft.getInstance();
    private final RotationDetectorOptions options;
    private final DetectionEngine engine;

    public DetectionRenderer(RotationDetectorOptions options, DetectionEngine engine) {
        this.options = options;
        this.engine = engine;
    }

    public void render(Render3DEvent event) {
        if (mc.player == null) return;
        Vec3 viewer = mc.player.position();
        double limit = (double) options.renderDistance.get() * options.renderDistance.get();
        for (Set<BlockPos> blocks : engine.cache().chunkBlocks()) {
            for (BlockPos pos : blocks) {
                if (Vec3.atCenterOf(pos).distanceToSqr(viewer) <= limit) {
                    drawBox(event, pos);
                }
            }
        }
    }

    private void drawBox(Render3DEvent event, BlockPos pos) {
        event.renderer.box(pos, options.sideColor.get(), options.lineColor.get(), options.shapeMode.get(), 0);
    }
}
