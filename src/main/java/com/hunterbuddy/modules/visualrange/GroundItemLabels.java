package com.hunterbuddy.modules.visualrange;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.utils.render.NametagUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class GroundItemLabels {
    private static final int MAX_LABELS = 5;
    private static final double MIN_DISTANCE = 16.0;
    private static final double LABEL_LIFT = 1.0;
    private static final int PADDING = 2;
    private static final int TEXT_HEIGHT = 8;
    private static final int BACKGROUND = new Color(0, 0, 0, 150).getPacked();

    private final GroundItemSettings settings;

    public GroundItemLabels(GroundItemSettings settings) {
        this.settings = settings;
    }

    public void render(Render2DEvent event) {
        Vec3 player = MeteorClient.mc.player.position();
        for (ItemEntity item : closestItems(player)) draw(event, item, player);
    }

    private List<ItemEntity> closestItems(Vec3 player) {
        List<ItemEntity> items = new ArrayList<>();
        for (Entity entity : MeteorClient.mc.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item)) continue;
            if (!settings.trackedItems.get().contains(item.getItem().getItem())) continue;
            if (item.position().distanceTo(player) > MIN_DISTANCE) items.add(item);
        }
        items.sort(Comparator.comparingDouble(item -> item.position().distanceToSqr(player)));
        return items.subList(0, Math.min(MAX_LABELS, items.size()));
    }

    private void draw(Render2DEvent event, ItemEntity item, Vec3 player) {
        Vec3 at = item.getPosition(event.tickDelta);
        Vector3d screen = new Vector3d(at.x, at.y + LABEL_LIFT, at.z);
        if (!NametagUtils.to2D(screen, 1.0)) return;
        String text = describe(item.getItem(), at.distanceTo(player));
        int width = MeteorClient.mc.font.width(text);
        SettingColor color = settings.beamColor.get();
        NametagUtils.begin(screen, event.drawContext);
        event.drawContext.fill(
            -width / 2 - PADDING, -PADDING, width / 2 + PADDING, TEXT_HEIGHT + PADDING, BACKGROUND);
        event.drawContext.drawString(
            MeteorClient.mc.font, text, -width / 2, 0, new Color(color.r, color.g, color.b, 255).getPacked(), true);
        NametagUtils.end(event.drawContext);
    }

    private static String describe(ItemStack stack, double distance) {
        String count = stack.getCount() > 1 ? " x" + stack.getCount() : "";
        return stack.getHoverName().getString() + count + " · " + Math.round(distance) + "m";
    }
}
