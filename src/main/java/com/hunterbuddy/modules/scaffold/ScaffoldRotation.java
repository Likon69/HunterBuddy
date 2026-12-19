package com.hunterbuddy.modules.scaffold;

import com.hunterbuddy.modules.regear.util.RotationUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class ScaffoldRotation {
    private Runnable action;
    private Vec3 point;
    private boolean rotate;
    private boolean restore;
    private LocalPlayer player;
    private float yaw;
    private float pitch;
    private float clickYaw;
    private float clickPitch;
    private boolean aligned;
    private float serverYaw = Float.NaN;
    private float serverPitch = Float.NaN;

    boolean schedule(Vec3 point, boolean rotate, boolean restore, Runnable action) {
        if (this.action != null) return false;
        this.point = point;
        this.rotate = rotate;
        this.restore = restore;
        this.action = action;
        return true;
    }

    void pre() {
        if (action == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isPassenger() || mc.getCameraEntity() != mc.player) {
            reset();
            return;
        }
        player = mc.player;
        yaw = player.getYRot();
        pitch = player.getXRot();
        clickYaw = yaw;
        clickPitch = pitch;
        aligned = false;
        if (rotate) {
            float[] angles = RotationUtils.getRotationsTo(player.getEyePosition(), point);
            clickYaw = angles[0];
            clickPitch = angles[1];
            player.setYRot(clickYaw);
            player.setXRot(clickPitch);
        }
    }

    void sent(ServerboundMovePlayerPacket packet) {
        if (packet.hasRotation()) {
            serverYaw = packet.getYRot(0);
            serverPitch = packet.getXRot(0);
        }
        if (player == null) return;
        aligned = !rotate || Math.abs(Mth.wrapDegrees(serverYaw - clickYaw)) < 0.001f
            && Math.abs(serverPitch - clickPitch) < 0.001f;
    }

    void post() {
        Runnable placement = action;
        action = null;
        try {
            if (aligned && placement != null) placement.run();
        } finally {
            reset();
        }
    }

    void reset() {
        if (player != null && rotate && restore) {
            player.setYRot(yaw);
            player.setXRot(pitch);
        }
        player = null;
        action = null;
        point = null;
        aligned = false;
    }
}
