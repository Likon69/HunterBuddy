package com.hunterbuddy.modules.vanityesp;

import com.hunterbuddy.modules.regear.util.MapUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.entity.vehicle.minecart.MinecartHopper;

final class StackedFeature implements VanityFeature {
    private static final float SOUND_PITCH = 0.5f;
    private static final double TRACER_HEIGHT = 0.5;
    private static final String WAYPOINT_INITIALS = "⚠";

    private final Minecraft mc = Minecraft.getInstance();
    private final VanityOptions options;
    private final AlertDispatcher alerts;
    private final Set<BlockPos> announced = new HashSet<>();

    StackedFeature(VanityOptions options) {
        this.options = options;
        this.alerts = new AlertDispatcher(options.stackedAlerts);
    }

    @Override
    public void deactivate() {
        announced.clear();
    }

    @Override
    public void render(Render3DEvent event) {
        if (!options.stackedEntities.get() || !options.stackedStyle.drawsShapes() || mc.level == null) return;
        Set<BlockPos> stillStacked = new HashSet<>();
        for (Map.Entry<BlockPos, List<Entity>> group : groupByBlock().entrySet()) {
            if (group.getValue().size() < options.minStackedCount.get()) continue;
            stillStacked.add(group.getKey());
            if (announced.add(group.getKey())) {
                announce(group.getKey(), group.getValue());
            }
            group.getValue().forEach(entity -> outline(event, entity));
        }
        announced.retainAll(stillStacked);
    }

    private Map<BlockPos, List<Entity>> groupByBlock() {
        Map<BlockPos, List<Entity>> groups = new HashMap<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (isInventoryHolder(entity)) {
                groups.computeIfAbsent(entity.blockPosition(), pos -> new ArrayList<>()).add(entity);
            }
        }
        return groups;
    }

    private static boolean isInventoryHolder(Entity entity) {
        return entity instanceof MinecartChest || entity instanceof MinecartHopper
            || entity instanceof AbstractChestBoat || entity instanceof Container;
    }

    private void outline(Render3DEvent event, Entity entity) {
        Outline.box(event, entity.getBoundingBox(), options.stackedStyle);
        Outline.tracer(event, entity.position().add(0.0, TRACER_HEIGHT, 0.0), options.stackedStyle);
    }

    private void announce(BlockPos pos, List<Entity> members) {
        String type = typeName(members.get(0));
        int count = members.size();
        alerts.chat(ChatFormatting.GOLD + "Found " + ChatFormatting.YELLOW + count + ChatFormatting.GOLD + " stacked " + ChatFormatting.YELLOW + type
            + ChatFormatting.GRAY, pos);
        alerts.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, SOUND_PITCH);
        alerts.waypoint(pos, count + " Stacked " + type, WAYPOINT_INITIALS, MapUtil.WpColor.Gold);
    }

    private static String typeName(Entity first) {
        if (first instanceof MinecartChest) return "Chest Minecarts";
        if (first instanceof MinecartHopper) return "Hopper Minecarts";
        return first instanceof AbstractChestBoat ? "Chest Boats" : "Entities";
    }
}
