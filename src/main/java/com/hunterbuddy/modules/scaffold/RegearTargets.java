package com.hunterbuddy.modules.scaffold;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class RegearTargets {
    private static final double PREDICTION_FACTOR = 3.0;
    private static final double VERTICAL_TRIGGER = 0.05;
    private static final double HORIZONTAL_TRIGGER_SQUARED = 0.0025;
    private static final double DEPTH_MARGIN = 1.5;
    private static final int MAX_DEPTH = 4;

    private final ScaffoldSettings settings;

    RegearTargets(ScaffoldSettings settings) {
        this.settings = settings;
    }

    List<BlockPos> candidates(double reach) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos base = baseBlock(mc.player, mc);
        int depth = depth(mc.player.getDeltaMovement().y);
        List<BlockPos> result = new ArrayList<>();
        for (int offset = 0; offset < depth; offset++) {
            BlockPos candidate = base.below(offset);
            if (isUsable(candidate, mc, reach)) result.add(candidate);
        }
        return result;
    }

    private BlockPos baseBlock(LocalPlayer player, Minecraft mc) {
        Vec3 predicted = extended(predicted(player), player, mc);
        return new BlockPos(Mth.floor(predicted.x), Mth.floor(predicted.y) - 1, Mth.floor(predicted.z));
    }

    private Vec3 predicted(LocalPlayer player) {
        Vec3 velocity = player.getDeltaMovement();
        double horizontalSquared = velocity.x * velocity.x + velocity.z * velocity.z;
        boolean moving = Math.abs(velocity.y) > VERTICAL_TRIGGER || horizontalSquared > HORIZONTAL_TRIGGER_SQUARED;
        if (!settings.velocityPredict.get() || !moving) return player.position();
        return player.position().add(velocity.scale(PREDICTION_FACTOR));
    }

    private Vec3 extended(Vec3 position, LocalPlayer player, Minecraft mc) {
        double distance = settings.extendDistance.get();
        if (!MovementKeys.anyPressed(mc.options) || distance <= 0.0) return position;
        return position.add(MovementKeys.direction(mc.options, player.getYRot()).scale(distance));
    }

    private int depth(double verticalVelocity) {
        if (!settings.velocityPredict.get()) return 1;
        int wanted = (int) Math.ceil(Math.abs(verticalVelocity) * PREDICTION_FACTOR * DEPTH_MARGIN) + 1;
        return Mth.clamp(wanted, 1, MAX_DEPTH);
    }

    private boolean isUsable(BlockPos candidate, Minecraft mc, double reach) {
        boolean inReach = Vec3.atCenterOf(candidate).distanceTo(mc.player.getEyePosition()) <= reach;
        return inReach && mc.level.getBlockState(candidate).canBeReplaced();
    }
}
