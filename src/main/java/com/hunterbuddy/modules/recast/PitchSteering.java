package com.hunterbuddy.modules.recast;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public final class PitchSteering {
    private static final float DEAD_ZONE_DEGREES = 0.5F;
    private static final float PITCH_LIMIT = 89.0F;

    private PitchSteering() {
    }

    public static void steer(LocalPlayer player, double targetPitch, double degreesPerTick) {
        float difference = (float) targetPitch - player.getXRot();
        if (Math.abs(difference) < DEAD_ZONE_DEGREES) return;
        float step = (float) Math.copySign(Math.min(Math.abs(difference), degreesPerTick), difference);
        player.setXRot(Mth.clamp(player.getXRot() + step, -PITCH_LIMIT, PITCH_LIMIT));
    }
}
