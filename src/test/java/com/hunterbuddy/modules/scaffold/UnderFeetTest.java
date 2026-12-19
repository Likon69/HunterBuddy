package com.hunterbuddy.modules.scaffold;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

final class UnderFeetTest {
    @Test
    void stationaryAirPlacementAndTowerStayBelowTheFeetWithoutLeadingThePlayer() {
        assertEquals(new BlockPos(4, 63, -3), NormalTarget.underFeet(new Vec3(4.8, 64, -2.1)));
        assertEquals(new BlockPos(4, 63, -3), NormalTarget.underFeet(new Vec3(4.8, 64.95, -2.1)));
        assertEquals(new BlockPos(4, 64, -3), NormalTarget.underFeet(new Vec3(4.8, 65, -2.1)));
        assertEquals(new BlockPos(-1, -2, -1), NormalTarget.underFeet(new Vec3(-0.1, -0.01, -0.1)));
    }
}
