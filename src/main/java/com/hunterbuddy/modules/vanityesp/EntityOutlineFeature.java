package com.hunterbuddy.modules.vanityesp;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

final class EntityOutlineFeature implements VanityFeature {
    private final Minecraft mc = Minecraft.getInstance();
    private final Setting<Boolean> toggle;
    private final FeatureStyle style;
    private final EntityRule rule;

    EntityOutlineFeature(Setting<Boolean> toggle, FeatureStyle style, EntityRule rule) {
        this.toggle = toggle;
        this.style = style;
        this.rule = rule;
    }

    @Override
    public void render(Render3DEvent event) {
        if (!toggle.get() || !style.drawsShapes() || mc.level == null) return;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (rule.matches().test(entity)) {
                outline(event, entity);
            }
        }
    }

    private void outline(Render3DEvent event, Entity entity) {
        AABB box = rule.boxOf().apply(entity);
        Outline.box(event, box, style);
        Outline.tracer(event, rule.tracerTarget().apply(entity), style);
    }
}
