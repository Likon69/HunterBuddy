package com.hunterbuddy.behavior.hunter;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import meteordevelopment.meteorclient.events.entity.EntityAddedEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.SpectralArrowEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockEventS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;

public final class HunterSignalSource {
    private final MinecraftClient client;
    private final HunterSignalPerception processor;
    private final HunterSettings settings;
    private final ArrayBlockingQueue<HunterSignalCapture> actions;
    private final ArrayBlockingQueue<Tracked> entities;
    private final ArrayBlockingQueue<HunterSignalCapture> containers;
    private final Set<Integer> ownProjectiles = new HashSet<>();
    private final AtomicLong dropped = new AtomicLong();
    private volatile Frame frame;
    private HunterSignalCapture opened;

    public HunterSignalSource(MinecraftClient client, HunterSignalPerception processor, HunterSettings settings) {
        this.client = client;
        this.processor = processor;
        this.settings = settings;
        int capacity = settings.integer("pending-signals");
        actions = new ArrayBlockingQueue<>(capacity);
        entities = new ArrayBlockingQueue<>(capacity);
        containers = new ArrayBlockingQueue<>(capacity);
    }

    public void bind(int session, HunterDimension dimension) {
        actions.clear();
        entities.clear();
        containers.clear();
        ownProjectiles.clear();
        opened = null;
        frame = new Frame(session, dimension, System.identityHashCode(client.getNetworkHandler().getConnection()),
            client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
    }

    @EventHandler
    private void received(PacketEvent.Receive event) {
        Frame current = frame;
        if (current == null || event.isCancelled() || current.connection() != System.identityHashCode(event.connection)) return;
        if (event.packet instanceof EntityTrackerUpdateS2CPacket packet) track(current, packet.id());
        if (event.packet instanceof BlockEventS2CPacket packet && packet.getType() == 1 && packet.getData() > 0
            && (packet.getBlock() instanceof ChestBlock || packet.getBlock() instanceof EnderChestBlock
                || packet.getBlock() instanceof ShulkerBoxBlock || packet.getBlock() instanceof BarrelBlock)) {
            BlockPos pos = packet.getPos();
            offer(containers, new HunterSignalCapture(current.session(), current.dimension(), System.currentTimeMillis(),
                HunterSignal.Kind.CONTAINER_OPEN, null, pos.getX(), pos.getY(), pos.getZ(), null, false));
        }
    }

    @EventHandler
    private void added(EntityAddedEvent event) {
        Frame current = frame;
        if (current != null && event.entity.getEntityWorld() == client.world) track(current, event.entity.getId());
    }

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        Frame current = frame;
        if (current == null || current.connection() != System.identityHashCode(event.connection)) return;
        if (event.packet instanceof PlayerActionC2SPacket packet) {
            switch (packet.getAction()) {
                case DROP_ITEM, DROP_ALL_ITEMS -> action(current, HunterOwnActions.Action.DROP, null);
                case START_DESTROY_BLOCK, STOP_DESTROY_BLOCK -> action(current, HunterOwnActions.Action.MINE, packet.getPos());
                case RELEASE_USE_ITEM -> action(current, HunterOwnActions.Action.USE, null);
                default -> {}
            }
        } else if (event.packet instanceof PlayerInteractBlockC2SPacket packet) {
            action(current, HunterOwnActions.Action.OPEN, packet.getBlockHitResult().getBlockPos());
            action(current, HunterOwnActions.Action.USE, packet.getBlockHitResult().getBlockPos().offset(packet.getBlockHitResult().getSide()));
        } else if (event.packet instanceof PlayerInteractItemC2SPacket) action(current, HunterOwnActions.Action.USE, null);
        else if (event.packet instanceof PlayerInteractEntityC2SPacket) action(current, HunterOwnActions.Action.ATTACK, null);
        else if (event.packet instanceof CloseHandledScreenC2SPacket) action(current, HunterOwnActions.Action.CLOSE, null);
        else if (event.packet instanceof ClickSlotC2SPacket packet && (packet.actionType() == SlotActionType.THROW || packet.slot() == -999)) {
            action(current, HunterOwnActions.Action.DROP, null);
        }
    }

    private void action(Frame frame, HunterOwnActions.Action action, BlockPos pos) {
        offer(actions, new HunterSignalCapture(frame.session(), frame.dimension(), System.currentTimeMillis(), null, action,
            pos == null ? frame.x() : pos.getX(), pos == null ? frame.y() : pos.getY(), pos == null ? frame.z() : pos.getZ(), null, false));
    }

    private void track(Frame frame, int id) { offer(entities, new Tracked(frame.session(), id, 0)); }

    private <T> void offer(ArrayBlockingQueue<T> queue, T value) { if (!queue.offer(value)) dropped.incrementAndGet(); }

    public void poll() {
        Frame current = frame;
        if (current == null || client.player == null || client.world == null) return;
        frame = new Frame(current.session(), current.dimension(), current.connection(), client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
        HunterSignalPolicy policy = settings.signalPolicy();
        for (int i = 0; i < 64; i++) {
            HunterSignalCapture action = actions.poll();
            if (action == null) break;
            if (action.action() == HunterOwnActions.Action.OPEN) opened = action;
            if (action.action() == HunterOwnActions.Action.CLOSE) opened = null;
            processor.capture(action, policy);
        }
        if (opened != null && client.currentScreen instanceof HandledScreen<?>) {
            processor.capture(new HunterSignalCapture(current.session(), current.dimension(), System.currentTimeMillis(), null,
                HunterOwnActions.Action.OPEN, opened.x(), opened.y(), opened.z(), null, false), policy);
        } else if (opened != null && System.currentTimeMillis() - opened.seenAt() > 1000) {
            processor.capture(new HunterSignalCapture(current.session(), current.dimension(), System.currentTimeMillis(), null,
                HunterOwnActions.Action.CLOSE, opened.x(), opened.y(), opened.z(), null, false), policy);
            opened = null;
        }
        for (int id : Set.copyOf(ownProjectiles)) {
            Entity entity = client.world.getEntityById(id);
            if (entity == null || entity.isRemoved()) ownProjectiles.remove(id);
            else capture(entity, current, policy);
        }
        int pendingEntities = Math.min(32, entities.size());
        for (int i = 0; i < pendingEntities; i++) {
            Tracked tracked = entities.poll();
            if (tracked == null) break;
            if (tracked.session() != current.session()) continue;
            Entity entity = client.world.getEntityById(tracked.id());
            boolean captured = entity != null && capture(entity, current, policy);
            if (!captured && tracked.attempts() < 20 && (entity == null || entity instanceof TameableEntity
                || entity instanceof AbstractHorseEntity || entity instanceof ZombifiedPiglinEntity)) {
                offer(entities, new Tracked(tracked.session(), tracked.id(), tracked.attempts() + 1));
            }
        }
        for (int i = 0; i < 32; i++) {
            HunterSignalCapture container = containers.poll();
            if (container == null) break;
            processor.capture(container, policy);
        }
    }

    private boolean capture(Entity entity, Frame frame, HunterSignalPolicy policy) {
        HunterSignal.Kind kind = null;
        boolean own = entity == client.player.getVehicle();
        if (entity instanceof ProjectileEntity projectile) {
            own = projectile.getOwner() == client.player;
            if (own && ownProjectiles.size() < 128) ownProjectiles.add(entity.getId());
            if (!own && (entity instanceof ArrowEntity arrow && HunterArrowState.read(arrow)
                || entity instanceof SpectralArrowEntity spectral && HunterArrowState.read(spectral))) kind = HunterSignal.Kind.ARROW;
        } else if (entity instanceof ItemEntity item) { kind = HunterSignal.Kind.ITEM; own = item.getOwner() == client.player; }
        else if (entity instanceof ExperienceOrbEntity) kind = HunterSignal.Kind.XP;
        else if (entity instanceof AbstractBoatEntity) kind = HunterSignal.Kind.BOAT;
        else if (entity instanceof AbstractMinecartEntity && !(entity instanceof ChestMinecartEntity)) kind = HunterSignal.Kind.MINECART;
        else if (entity instanceof ItemFrameEntity) kind = HunterSignal.Kind.FRAME;
        else if (entity instanceof ArmorStandEntity) kind = HunterSignal.Kind.ARMOR_STAND;
        else if (entity instanceof TameableEntity pet && pet.isTamed() && pet.getOwnerReference() != null) {
            kind = HunterSignal.Kind.TAMED;
            own = pet.getOwnerReference().getUuid().equals(client.player.getUuid());
        } else if (entity instanceof AbstractHorseEntity horse && horse.isTame() && horse.getOwnerReference() != null) {
            kind = HunterSignal.Kind.TAMED;
            own = horse.getOwnerReference().getUuid().equals(client.player.getUuid());
        } else if (entity instanceof ZombifiedPiglinEntity && frame.dimension() == HunterDimension.OVERWORLD && entity.isOnGround()) {
            kind = HunterSignal.Kind.PIGLIN;
        }
        if (kind == null && !own) return false;
        processor.capture(new HunterSignalCapture(frame.session(), frame.dimension(), System.currentTimeMillis(), kind,
            own && entity instanceof ProjectileEntity ? HunterOwnActions.Action.USE : null,
            entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), entity.getUuid(), own), policy);
        return true;
    }

    public long dropped() { return dropped.get(); }
    public void clear() { frame = null; actions.clear(); entities.clear(); containers.clear(); ownProjectiles.clear(); }
    private record Frame(int session, HunterDimension dimension, int connection, int x, int y, int z) {}
    private record Tracked(int session, int id, int attempts) {}
}
