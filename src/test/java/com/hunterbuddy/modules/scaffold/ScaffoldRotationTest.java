package com.hunterbuddy.modules.scaffold;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ScaffoldRotationTest {
    @Test
    void doesNotPlaceWithoutTheMovementWindow() {
        ScaffoldRotation rotation = new ScaffoldRotation();
        AtomicInteger placements = new AtomicInteger();
        rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet);
        rotation.sent(new ServerboundMovePlayerPacket.Rot(0, 90, true, false));
        rotation.post();
        assertEquals(0, placements.get());
        assertTrue(rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet));
    }

    @Test
    void limitsPendingPlacementsToOnePerMovementCycle() {
        ScaffoldRotation rotation = new ScaffoldRotation();
        AtomicInteger placements = new AtomicInteger();
        assertTrue(rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet));
        assertFalse(rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet));
        rotation.post();
        assertEquals(0, placements.get());
    }

    @Test
    void cancellationDiscardsPendingPlacement() {
        ScaffoldRotation rotation = new ScaffoldRotation();
        AtomicInteger placements = new AtomicInteger();
        rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet);
        rotation.reset();
        rotation.post();
        assertEquals(0, placements.get());
        assertTrue(rotation.schedule(Vec3.ZERO, true, true, placements::incrementAndGet));
    }
}
