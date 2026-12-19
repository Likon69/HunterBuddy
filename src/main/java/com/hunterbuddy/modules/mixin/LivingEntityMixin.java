package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.AutoFlyingRegear;
import com.hunterbuddy.modules.ElytraBounce;
import com.hunterbuddy.modules.ElytraRecast;
import com.hunterbuddy.modules.NoJumpDelay;
import com.hunterbuddy.modules.regear.util.RotationUtils;
import com.hunterbuddy.util.CachedModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    private int noJumpDelay;

    @Shadow
    public abstract Brain<?> getBrain();

    @Unique
    private final CachedModule<ElytraBounce> hunterBuddy$bounce = new CachedModule<>(ElytraBounce.class);
    @Unique
    private final CachedModule<NoJumpDelay> hunterBuddy$noJumpDelay = new CachedModule<>(NoJumpDelay.class);

    @Inject(at = @At("HEAD"), method = "aiStep")
    private void hunterBuddy$clearJumpCooldown(CallbackInfo ci) {
        if (hunterBuddy$isLocalPlayer() && hunterBuddy$cooldownBlocked()) {
            this.noJumpDelay = 0;
        }
    }

    @Inject(at = @At("RETURN"), method = "isFallFlying", cancellable = true)
    private void hunterBuddy$alterGliding(CallbackInfoReturnable<Boolean> cir) {
        if (!hunterBuddy$isLocalPlayer()) return;
        ElytraBounce bounce = hunterBuddy$bounce.get();
        if (bounce == null || !bounce.enabled()) return;
        boolean real = cir.getReturnValue();
        boolean altered = bounce.modifyIsGliding(real);
        if (altered != real) cir.setReturnValue(altered);
    }

    @WrapOperation(
        method = "updateFallFlyingMovement(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getXRot()F")
    )
    private float hunterBuddy$sustainedPitch(LivingEntity entity, Operation<Float> original) {
        if (entity != MeteorClient.mc.player) return original.call(entity);
        Float pitch = RotationUtils.getInstance().getMovementPitch();
        return pitch != null ? pitch : original.call(entity);
    }

    @Unique
    private boolean hunterBuddy$isLocalPlayer() {
        return MeteorClient.mc.player != null && MeteorClient.mc.player.getBrain().equals(this.getBrain());
    }

    @Unique
    private boolean hunterBuddy$cooldownBlocked() {
        ElytraBounce bounce = hunterBuddy$bounce.get();
        NoJumpDelay noJumpDelay = hunterBuddy$noJumpDelay.get();
        ElytraRecast recast = Modules.get().get(ElytraRecast.class);
        AutoFlyingRegear regear = Modules.get().get(AutoFlyingRegear.class);
        return (bounce != null && bounce.enabled())
            || (noJumpDelay != null && noJumpDelay.isActive())
            || (recast != null && recast.isRecovering())
            || (regear != null && regear.isTakingOff());
    }
}
