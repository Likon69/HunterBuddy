package com.hunterbuddy.behavior.mc.runtime;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.resource.Leases;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.modules.AutoEatSync;
import com.hunterbuddy.modules.AutoFlyingRegear;
import com.hunterbuddy.modules.HMine;
import com.hunterbuddy.modules.KillAuraPlus;
import com.hunterbuddy.modules.regear.util.Utils;
import com.hunterbuddy.util.ServerSlot;
import com.hunterbuddy.util.SessionStats;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.world.TickRate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.navigation.BaritoneSnapshot;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class McSensors {
    private final Minecraft client;
    private final WorldReader world;
    private final ServerFacts facts;
    private final BaritoneBridge baritone;
    private final Leases leases;
    private BooleanSupplier screenOwner = () -> false;

    public McSensors(Minecraft client, WorldReader world, ServerFacts facts, BaritoneBridge baritone, Leases leases) {
        this.client = Objects.requireNonNull(client);
        this.world = Objects.requireNonNull(world);
        this.facts = Objects.requireNonNull(facts);
        this.baritone = Objects.requireNonNull(baritone);
        this.leases = Objects.requireNonNull(leases);
    }

    public void screenOwner(BooleanSupplier owner) { screenOwner = Objects.requireNonNull(owner); }

    public Sensors capture() {
        if (!world.available()) throw new IllegalStateException("Minecraft world is unavailable");
        WorldIdentity identity = world.identity();
        facts.bind(identity.playerId(), client.getConnection() == null ? null : client.getConnection().getConnection());
        ServerSnapshot server = facts.drain();
        BaritoneSnapshot path = baritone.capture();
        BlockPos feet = client.player.blockPosition();
        Vec3 velocity = client.player.getDeltaMovement();
        Modules modules = Modules.get();
        AutoEatSync eat = modules.get(AutoEatSync.class);
        AutoFlyingRegear regear = modules.get(AutoFlyingRegear.class);
        KillAuraPlus combat = modules.get(KillAuraPlus.class);
        HMine mine = modules.get(HMine.class);
        int visible = (int) client.level.players().stream().filter(player -> player != client.player && !player.isInvisibleTo(client.player)).count();
        return new Sensors(client.player.getX(), client.player.getY(), client.player.getZ(), feet.getX(), feet.getY(), feet.getZ(),
            client.player.getYRot(), client.player.getXRot(), velocity.x, velocity.y, velocity.z,
            client.player.onGround(), client.player.isInWater(), client.player.isUnderWater(), client.player.isInLava(),
            client.player.isFallFlying(), client.player.onClimbable(), client.player.horizontalCollision,
            client.player.getHealth(), client.player.getFoodData().getFoodLevel(), client.player.getAirSupply(), client.player.isDeadOrDying(), server.hurtThisTick(),
            server.lastAttackerId(), client.player.getInventory().getSelectedSlot(), ServerSlot.get().slot(),
            client.gui.screen() != null, screenOwner.getAsBoolean() || regear != null && regear.isRunning()
                && client.gui.screen() instanceof AbstractContainerScreen<?>, client.gui.screen() == null ? "none" : client.gui.screen().getClass().getSimpleName(),
                    client.player.isUsingItem(),
            client.gameMode.isDestroying(), identity.dimensionKey(), identity.worldId(), identity.playerId(),
            Utils.isIn2b2tQueue(), TickRate.INSTANCE.getTimeSinceLastTick() >= 1.0f, path.available(),
            path.pathing(), path.hasPath(), path.goalActive(), path.calcInProgress(), path.inControl(), path.lastPathEvent(),
            path.elytraActive(), path.elytraDestinationSet(), SessionStats.get().blocksMined(), server.pickups(), server.setbacks(),
            mine != null && mine.isActive() && mine.isMining(), regear != null && regear.isRunning(), regear != null && regear.wantsRegear(),
            eat != null && eat.isEating(), combat != null && combat.hasActiveTarget(), leases.holder(Resource.MOVEMENT).map(lease -> lease.owner()).orElse(null),
            world.count(Items.FIREWORK_ROCKET), world.count(Items.OBSIDIAN), world.count(Items.ENDER_CHEST), visible);
    }
}
