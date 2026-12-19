package com.hunterbuddy.modules.scaffold;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

final class PlacedBlocks {
    private final Map<BlockPos, Long> positions = new LinkedHashMap<>();

    void add(BlockPos position) {
        positions.put(position.immutable(), System.currentTimeMillis());
    }

    void clear() {
        positions.clear();
    }

    void render(Render3DEvent event, ScaffoldRenderSettings settings) {
        Minecraft mc = Minecraft.getInstance();
        if (!settings.enabled.get() || positions.isEmpty() || mc.level == null) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, Long>> iterator = positions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Long> entry = iterator.next();
            if (mc.level.getBlockState(entry.getKey()).canBeReplaced()) {
                if (now - entry.getValue() >= 150) iterator.remove();
                continue;
            }
            event.renderer.box(entry.getKey(), settings.sideColor.get(), settings.lineColor.get(), settings.shapeMode.get(), 0);
        }
    }
}
