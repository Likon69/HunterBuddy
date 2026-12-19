package com.hunterbuddy.modules.scaffold;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class NormalTarget {
    private static final long HOLD_MS = 150;
    private final ScaffoldSettings settings;
    private PlacementTarget target;
    private long expires;
    private boolean pending;

    NormalTarget(ScaffoldSettings settings) {
        this.settings = settings;
    }

    void reset() {
        target = null;
        expires = 0;
        pending = false;
    }

    void sent(long now) {
        pending = true;
        expires = now + HOLD_MS;
    }

    PlacementTarget find(long now) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Vec3 eye = player.getEyePosition();
        double reach = SupportHit.reach(settings);
        if (target != null && now < expires && SupportHit.usable(target.position())
            && (!target.hit().isInside() || settings.airPlace.get()) && SupportHit.visible(target.hit(), eye, reach)) {
            return pending ? null : target;
        }
        reset();
        if (settings.airPlace.get()) {
            BlockPos position = underFeet(player.position());
            if (!SupportHit.usable(position)) return null;
            BlockHitResult hit = SupportHit.air(position, eye, reach);
            if (hit == null) return null;
            target = new PlacementTarget(position, hit);
            expires = now + HOLD_MS;
            return target;
        }
        ScaffoldPath path = ScaffoldPath.create(player.position(), player.getDeltaMovement(),
            MovementKeys.direction(mc.options, player.getYRot()), settings.velocityPredict.get());
        target = search(path, eye, reach, false);
        if (target == null) target = search(path, eye, reach, true);
        expires = now + HOLD_MS;
        return target;
    }

    private PlacementTarget search(ScaffoldPath path, Vec3 eye, double reach, boolean extend) {
        BlockPos previous = null;
        for (int step = 0; step <= settings.lookahead.get() * 2; step++) {
            BlockPos position = path.at(step * 0.5);
            if (position.equals(previous)) continue;
            previous = position;
            if (extend) {
                PlacementTarget bridge = bridge(position, eye, reach);
                if (bridge != null) return bridge;
            } else if (SupportHit.usable(position)) {
                BlockHitResult hit = SupportHit.find(position, eye, reach);
                if (hit != null) return new PlacementTarget(position, hit);
            }
        }
        return null;
    }

    private PlacementTarget bridge(BlockPos position, Vec3 eye, double reach) {
        if (!SupportHit.usable(position)) return null;
        PlacementTarget best = null;
        double nearest = Double.MAX_VALUE;
        for (Direction side : Direction.values()) {
            if (side == Direction.UP) continue;
            BlockPos candidate = position.relative(side);
            if (!SupportHit.usable(candidate)) continue;
            BlockHitResult hit = SupportHit.find(candidate, eye, reach);
            if (hit == null) continue;
            double distance = hit.getLocation().distanceToSqr(eye);
            if (distance < nearest) {
                nearest = distance;
                best = new PlacementTarget(candidate, hit);
            }
        }
        return best;
    }

    static BlockPos underFeet(Vec3 feet) {
        return BlockPos.containing(feet).below();
    }
}
