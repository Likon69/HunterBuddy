package com.hunterbuddy.modules.regear.util;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class AimMath {
    private static final float HALF_TURN = 180.0f;

    private AimMath() {
    }

    static float yawTo(Vec3 target) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return 0.0f;
        return rotationsBetween(client.player.getEyePosition(), target)[0];
    }

    static float pitchTo(Vec3 target) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return 0.0f;
        return rotationsBetween(client.player.getEyePosition(), target)[1];
    }

    static float[] rotationsBetween(Vec3 source, Vec3 destination) {
        double dx = destination.x - source.x;
        double dy = destination.y - source.y;
        double dz = destination.z - source.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        return new float[]{Mth.wrapDegrees(yaw), Mth.wrapDegrees(pitch)};
    }

    static float[] rotationsToEntity(Entity entity, RotationUtils.HitVector hit) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return new float[]{0.0f, 0.0f};
        return rotationsBetween(client.player.getEyePosition(), hitPoint(entity, hit));
    }

    static Vec3 hitPoint(Entity entity, RotationUtils.HitVector hit) {
        Vec3 feet = entity.position();
        Vec3 torso = feet.add(0.0, entity.getBbHeight() / 2.0, 0.0);
        Vec3 eyes = entity.getEyePosition();
        return switch (hit) {
            case FEET -> feet;
            case TORSO -> torso;
            case EYES -> eyes;
            case CLOSEST -> closestToViewer(feet, torso, eyes);
        };
    }

    private static Vec3 closestToViewer(Vec3 feet, Vec3 torso, Vec3 eyes) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return feet;
        Vec3 view = client.player.getEyePosition();
        Vec3 best = feet;
        if (torso.distanceToSqr(view) < best.distanceToSqr(view)) {
            best = torso;
        }
        return eyes.distanceToSqr(view) < best.distanceToSqr(view) ? eyes : best;
    }

    static Vec3 lookVector(float pitch, float yaw) {
        float pitchRad = pitch * Mth.DEG_TO_RAD;
        float yawRad = -yaw * Mth.DEG_TO_RAD;
        float horizontal = Mth.cos(pitchRad);
        return new Vec3(Mth.sin(yawRad) * horizontal, -Mth.sin(pitchRad), Mth.cos(yawRad) * horizontal);
    }

    static boolean isWithinFov(Vec3 from, Vec3 to, float fov) {
        if (fov >= HALF_TURN) return true;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return false;
        float toTarget = rotationsBetween(from, to)[0];
        return Math.abs(Mth.wrapDegrees(client.player.getYRot() - toTarget)) <= fov;
    }

    static double angleDifference(float a, float b) {
        return (((a - b) % 360.0 + 540.0) % 360.0) - HALF_TURN;
    }
}
