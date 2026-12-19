package com.hunterbuddy.modules.tradingsystem.utilites;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;
import java.util.List;

public class RenderUtils {
    private final static Color sideColor = Color.GREEN.copy().a((int) (Color.GREEN.a * 0.3));
    private final static Color lineColor = Color.GREEN.copy();

    public static void renderBoundingBox (Render3DEvent event, ClientLevel world, List<Integer> blocked) {
        for (Entity entity : world.entitiesForRendering()) {
            if (blocked.contains(entity.getId())) continue;
            if (!(entity instanceof Villager villager)) continue;
            if (!villager.getVillagerData().profession().is(VillagerProfession.CLERIC)) continue;

            drawBoundingBox(event, entity);
        }
    }

    private static void drawBoundingBox(Render3DEvent event, Entity entity) {
        double x = Mth.lerp(event.tickDelta, entity.xOld, entity.getX()) - entity.getX();
        double y = Mth.lerp(event.tickDelta, entity.yOld, entity.getY()) - entity.getY();
        double z = Mth.lerp(event.tickDelta, entity.zOld, entity.getZ()) - entity.getZ();

        AABB box = entity.getBoundingBox();
        event.renderer.box(
            x + box.minX, y + box.minY, z + box.minZ,
            x + box.maxX, y + box.maxY, z + box.maxZ,
            sideColor, lineColor,
            ShapeMode.Lines,
            0
        );
    }
}
