package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.FlightTrail;
import com.hunterbuddy.modules.Shader;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
public abstract class WorldRendererKeepSelfMixin {
    @ModifyExpressionValue(
        method = "isEntityVisible",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z"
        )
    )
    private boolean hb$keepSelfPastCulling(boolean original, @Local(argsOnly = true) Entity entity) {
        if (Modules.get() == null) return original;
        return original || hb$wanted(entity, Minecraft.getInstance().gameRenderer.mainCamera());
    }

    @ModifyExpressionValue(
        method = "isEntityVisible",
        require = 0,
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;J)Z"
        )
    )
    private boolean hb$keepSelfInUnbuiltSections(boolean original, @Local(argsOnly = true) Entity entity) {
        if (Modules.get() == null) return original;
        return original || hb$wanted(entity, Minecraft.getInstance().gameRenderer.mainCamera());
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
