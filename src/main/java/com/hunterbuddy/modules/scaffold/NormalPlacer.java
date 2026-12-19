package com.hunterbuddy.modules.scaffold;

import meteordevelopment.meteorclient.utils.player.FindItemResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

final class NormalPlacer {
    private final ScaffoldSettings settings;
    private final NormalTarget target;
    private final ScaffoldPlacement placement;
    private final PlaceDelay delay;

    NormalPlacer(ScaffoldSettings settings, ScaffoldPlacement placement, PlaceDelay delay) {
        this.settings = settings;
        this.target = new NormalTarget(settings);
        this.placement = placement;
        this.delay = delay;
    }

    void reset() {
        target.reset();
    }

    void tick() {
        if (!delay.reached(settings.placeDelay.get())) return;
        long now = System.currentTimeMillis();
        PlacementTarget candidate = target.find(now);
        if (candidate == null) return;
        FindItemResult block = ScaffoldBlocks.forTarget(candidate.position(), settings, candidate.hit().isInside());
        placement.place(candidate, block, () -> {
            target.sent(System.currentTimeMillis());
            tower();
        });
    }

    private void tower() {
        Minecraft mc = Minecraft.getInstance();
        boolean climbing = mc.options.keyJump.isDown() && !mc.options.keyShift.isDown();
        if (!settings.tower.get() || !climbing || MovementKeys.anyPressed(mc.options)) return;
        LocalPlayer player = mc.player;
        Vec3 velocity = player.getDeltaMovement();
        player.setDeltaMovement(velocity.x, settings.towerSpeed.get(), velocity.z);
    }
}
