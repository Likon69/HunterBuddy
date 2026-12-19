package com.hunterbuddy.render;

import java.util.List;
import net.minecraft.world.phys.Vec3;

public record DroneStage(DroneScene scene, List<Vec3> roomCorners, Vec3 interest, boolean combat, boolean climbing) {
    public static final DroneStage CRUISE = new DroneStage(DroneScene.CRUISE, List.of(), null, false, false);
}
