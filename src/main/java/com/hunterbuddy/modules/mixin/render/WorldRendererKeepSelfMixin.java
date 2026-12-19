package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.FlightTrail;
import com.hunterbuddy.modules.Shader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererKeepSelfMixin {
    @ModifyExpressionValue(
        method = "extractVisibleEntities",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z"
        )
    )
    private boolean hb$keepSelfPastCulling(boolean original, @Local Entity entity, @Local(argsOnly = true) Camera camera) {
        return original || hb$wanted(entity, camera);
    }

    @ModifyExpressionValue(
        method = "extractVisibleEntities",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"
        )
    )
    private boolean hb$keepSelfInUnbuiltSections(boolean original, @Local Entity entity, @Local(argsOnly = true) Camera camera) {
        return original || hb$wanted(entity, camera);
    }

    private static boolean hb$wanted(Entity entity, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        if (entity == null || entity != mc.player || !camera.isDetached()) return false;
        Shader shader = Modules.get().get(Shader.class);
        if (shader != null && shader.isActive() && shader.selfEnabled()) return true;
        FlightTrail flightTrail = Modules.get().get(FlightTrail.class);
        return flightTrail != null && flightTrail.isActive() && mc.player.isFallFlying();
    }
}
