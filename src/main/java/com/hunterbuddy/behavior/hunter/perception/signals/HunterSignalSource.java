package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import com.hunterbuddy.behavior.hunter.map.screen.HunterArrowState;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterBotTrack;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterEndermanWatch;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterMobFacts;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterMobReader;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterMobView;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterNaturalCarriedBlocks;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterNaturalEquipment;
import com.hunterbuddy.behavior.hunter.perception.entities.HunterNaturalSpecies;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.events.entity.EntityAddedEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.SpectralArrow;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

public final class HunterSignalSource {
    private static final int REPORTED_LIMIT = 4096;
    private final Minecraft client;
    private final HunterSignalPerception processor;
    private final HunterSettings settings;
    private final Consumer<String> log;
    private final LongSet deltaChunksLogged = new LongOpenHashSet();
    private final HunterFlowTally lava = new HunterFlowTally();
    private final HunterBotTrack track;
    private final HunterEndermanWatch watch;
    private final HunterMobView view;
    private final HunterNaturalEquipment equipment = new HunterNaturalEquipment();
    private final HunterMobReader reader = new HunterMobReader(equipment, new HunterNaturalCarriedBlocks(), new HunterNaturalSpecies());
    private final Map<UUID, EnumSet<HunterSignal.Kind>> reported = new HashMap<>();
    private final Set<UUID> excludedLogged = new HashSet<>();
    private final ArrayBlockingQueue<HunterSignalCapture> actions;
    private final ArrayBlockingQueue<Tracked> entities;
    private final ArrayBlockingQueue<HunterSignalCapture> containers;
    private final Set<Integer> ownProjectiles = new HashSet<>();
    private final AtomicLong dropped = new AtomicLong();
    private volatile Frame frame;
    private HunterSignalCapture opened;

    public HunterSignalSource(Minecraft client, HunterSignalPerception processor, HunterSettings settings, Consumer<String> log) {
        this.client = client;
        this.processor = processor;
        this.settings = settings;
        this.log = log;
        track = new HunterBotTrack(settings.integer("enderman-pickup-seconds") * 1000L);
        watch = new HunterEndermanWatch(track, settings.integer("simulation-chunks"), settings.integer("enderman-pickup-seconds"));
        view = new HunterMobView(watch);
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
        forgetMobs();
        opened = null;
        frame = new Frame(session, dimension, System.identityHashCode(client.getConnection().getConnection()),
            client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
    }

    @EventHandler
    private void received(PacketEvent.Receive event) {
        Frame current = frame;
        if (current == null || event.isCancelled() || current.connection() != System.identityHashCode(event.connection)) return;
        if (event.packet instanceof ClientboundSetEntityDataPacket packet) track(current, packet.id());
        if (event.packet instanceof ClientboundSetEquipmentPacket packet) track(current, packet.getEntity());
        if (event.packet instanceof ClientboundBlockUpdatePacket packet) noteFlow(packet.getPos(), packet.getBlockState());
        if (event.packet instanceof ClientboundSectionBlocksUpdatePacket packet) packet.runUpdates(this::noteFlow);
        if (event.packet instanceof ClientboundBlockEventPacket packet && packet.getB0() == 1 && packet.getB1() > 0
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
        if (current != null && event.entity.level() == client.level) track(current, event.entity.getId());
    }

    @EventHandler
    private void sent(PacketEvent.Sent event) {
        Frame current = frame;
        if (current == null || current.connection() != System.identityHashCode(event.connection)) return;
        if (event.packet instanceof ServerboundPlayerActionPacket packet) {
            switch (packet.getAction()) {
                case DROP_ITEM, DROP_ALL_ITEMS -> action(current, HunterOwnActions.Action.DROP, null);
                case START_DESTROY_BLOCK, STOP_DESTROY_BLOCK -> action(current, HunterOwnActions.Action.MINE, packet.getPos());
                case RELEASE_USE_ITEM -> action(current, HunterOwnActions.Action.USE, null);
                default -> {}
            }
        } else if (event.packet instanceof ServerboundUseItemOnPacket packet) {
            action(current, HunterOwnActions.Action.OPEN, packet.getHitResult().getBlockPos());
            action(current, HunterOwnActions.Action.USE, packet.getHitResult().getBlockPos().relative(packet.getHitResult().getDirection()));
        } else if (event.packet instanceof ServerboundUseItemPacket) action(current, HunterOwnActions.Action.USE, null);
        else if (event.packet instanceof ServerboundInteractPacket) action(current, HunterOwnActions.Action.ATTACK, null);
        else if (event.packet instanceof ServerboundContainerClosePacket) action(current, HunterOwnActions.Action.CLOSE, null);
        else if (event.packet instanceof ServerboundContainerClickPacket packet && (packet.containerInput() == ContainerInput.THROW || packet.slotNum() == -999)) {
            action(current, HunterOwnActions.Action.DROP, null);
        }
    }

    private void action(Frame frame, HunterOwnActions.Action action, BlockPos pos) {
        offer(actions, new HunterSignalCapture(frame.session(), frame.dimension(), System.currentTimeMillis(), null, action,
            pos == null ? frame.x() : pos.getX(), pos == null ? frame.y() : pos.getY(), pos == null ? frame.z() : pos.getZ(), null, false));
    }

    private void observeLavaAndPresence(Frame current, HunterSignalPolicy policy) {
        long now = System.currentTimeMillis();
        track.note(now, client.player.getX(), client.player.getZ());
        processor.chunks(current.session(), current.dimension(), lava.drain(now), policy);
    }

    private void noteFlow(BlockPos pos, BlockState state) {
        Frame current = frame;
        if (current == null || !current.dimension().openSky(pos.getY()) || !state.getFluidState().is(Fluids.FLOWING_LAVA)) return;
        if (inBasaltDeltas(pos)) {
            if (deltaChunksLogged.add(HunterCell.key(pos.getX() >> 4, pos.getZ() >> 4))) log.accept("HunterBot LAVA_FLOW_IGNORED reason=basalt_deltas chunk=" + (pos.getX() >> 4) + "," + (pos.getZ() >> 4));
            return;
        }
        lava.add(pos.getX(), pos.getY(), pos.getZ());
    }

    private boolean inBasaltDeltas(BlockPos pos) { return client.level != null && client.level.getBiome(pos).is(Biomes.BASALT_DELTAS); }

    private void track(Frame frame, int id) { offer(entities, new Tracked(frame.session(), id, 0, System.currentTimeMillis())); }

    private <T> void offer(ArrayBlockingQueue<T> queue, T value) { if (!queue.offer(value)) dropped.incrementAndGet(); }

    public void poll() {
        Frame current = frame;
        if (current == null || client.player == null || client.level == null) return;
        frame = new Frame(current.session(), current.dimension(), current.connection(), client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
        HunterSignalPolicy policy = settings.signalPolicy();
        observeLavaAndPresence(current, policy);
        for (int i = 0; i < 64; i++) {
            HunterSignalCapture action = actions.poll();
            if (action == null) break;
            if (action.action() == HunterOwnActions.Action.OPEN) opened = action;
            if (action.action() == HunterOwnActions.Action.CLOSE) opened = null;
            processor.capture(action, policy);
        }
        if (opened != null && client.gui.screen() instanceof AbstractContainerScreen<?>) {
            processor.capture(new HunterSignalCapture(current.session(), current.dimension(), System.currentTimeMillis(), null,
                HunterOwnActions.Action.OPEN, opened.x(), opened.y(), opened.z(), null, false), policy);
        } else if (opened != null && System.currentTimeMillis() - opened.seenAt() > 1000) {
            processor.capture(new HunterSignalCapture(current.session(), current.dimension(), System.currentTimeMillis(), null,
                HunterOwnActions.Action.CLOSE, opened.x(), opened.y(), opened.z(), null, false), policy);
            opened = null;
        }
        for (int id : Set.copyOf(ownProjectiles)) {
            Entity entity = client.level.getEntity(id);
            if (entity == null || entity.isRemoved()) ownProjectiles.remove(id);
            else capture(entity, current, policy, System.currentTimeMillis());
        }
        int pendingEntities = Math.min(32, entities.size());
        for (int i = 0; i < pendingEntities; i++) {
            Tracked tracked = entities.peek();
            if (tracked == null || actionPendingBefore(tracked.seenAt())) break;
            entities.poll();
            if (tracked.session() != current.session()) continue;
            Entity entity = client.level.getEntity(tracked.id());
            boolean captured = entity != null && capture(entity, current, policy, tracked.seenAt());
            if (!captured && tracked.attempts() < 20 && (entity == null || entity instanceof TamableAnimal
                || entity instanceof AbstractHorse || entity instanceof ZombifiedPiglin)) {
                offer(entities, new Tracked(tracked.session(), tracked.id(), tracked.attempts() + 1, tracked.seenAt()));
            }
        }
        for (int i = 0; i < 32; i++) {
            HunterSignalCapture container = containers.peek();
            if (container == null || actionPendingBefore(container.seenAt())) break;
            containers.poll();
            processor.capture(container, policy);
        }
        processor.prune(oldestPending(), policy);
    }

    private boolean actionPendingBefore(long seenAt) {
        HunterSignalCapture oldest = actions.peek();
        return oldest != null && oldest.seenAt() <= seenAt + HunterOwnActions.ACTION_LEAD_MS;
    }

    private long oldestPending() {
        long oldest = System.currentTimeMillis();
        for (Tracked tracked : entities) oldest = Math.min(oldest, tracked.seenAt());
        for (HunterSignalCapture container : containers) oldest = Math.min(oldest, container.seenAt());
        return oldest;
    }

    private boolean capture(Entity entity, Frame frame, HunterSignalPolicy policy, long seenAt) {
        boolean mob = entity instanceof LivingEntity living && captureMob(living, frame, policy, seenAt);
        return captureKind(entity, frame, policy, seenAt) || mob;
    }

    private boolean captureMob(LivingEntity entity, Frame frame, HunterSignalPolicy policy, long seenAt) {
        if (entity instanceof Player || entity == client.player.getVehicle()) return false;
        HunterMobFacts facts = view.facts(entity, System.currentTimeMillis());
        logExcludedCarry(entity, facts);
        boolean emitted = false;
        for (HunterSignal.Kind kind : reader.kinds(facts, frame.dimension(), entity.getBlockY())) {
            if (!firstReport(entity, kind)) continue;
            processor.capture(mobCapture(entity, kind, facts, frame, seenAt), policy);
            emitted = true;
        }
        return emitted;
    }

    private boolean firstReport(LivingEntity entity, HunterSignal.Kind kind) {
        if (reported.size() >= REPORTED_LIMIT) reported.clear();
        return reported.computeIfAbsent(entity.getUUID(), ignored -> EnumSet.noneOf(HunterSignal.Kind.class)).add(kind);
    }

    private HunterSignalCapture mobCapture(LivingEntity entity, HunterSignal.Kind kind, HunterMobFacts facts, Frame frame, long seenAt) {
        return new HunterSignalCapture(frame.session(), frame.dimension(), seenAt, kind, null,
            entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), entity.getUUID(), false, note(kind, facts));
    }

    private String note(HunterSignal.Kind kind, HunterMobFacts facts) {
        return switch (kind) {
            case MOB_MASS -> "";
            case ENDERMAN_BLOCK, ENDERMAN_CARRY -> "species=" + facts.species() + " block=" + facts.carry().block().id()
                + " presence=" + facts.carry().presence().name().toLowerCase(Locale.ROOT);
            default -> "species=" + facts.species();
        };
    }

    private void logExcludedCarry(LivingEntity entity, HunterMobFacts facts) {
        if (!facts.carry().carrying() || !facts.carry().excluded() || !excludedLogged.add(entity.getUUID())) return;
        if (excludedLogged.size() >= REPORTED_LIMIT) excludedLogged.clear();
        log.accept("HunterBot ENDERMAN_CARRY_EXCLUDED reason=" + facts.carry().presence() + " block=" + facts.carry().block().id()
            + " pos=" + entity.getBlockX() + "," + entity.getBlockY() + "," + entity.getBlockZ());
    }

    private void forgetMobs() {
        lava.clear();
        track.clear();
        watch.clear();
        reported.clear();
        excludedLogged.clear();
    }

    private boolean captureKind(Entity entity, Frame frame, HunterSignalPolicy policy, long seenAt) {
        HunterSignal.Kind kind = null;
        boolean own = entity == client.player.getVehicle();
        if (entity instanceof Projectile projectile) {
            own = projectile.getOwner() == client.player;
            if (own && ownProjectiles.size() < 128) ownProjectiles.add(entity.getId());
            if (!own && (entity instanceof Arrow arrow && HunterArrowState.read(arrow)
                || entity instanceof SpectralArrow spectral && HunterArrowState.read(spectral))) kind = HunterSignal.Kind.ARROW;
        } else if (entity instanceof ItemEntity item) { kind = HunterSignal.Kind.ITEM; own = item.getOwner() == client.player; }
        else if (entity instanceof ExperienceOrb) kind = HunterSignal.Kind.XP;
        else if (entity instanceof AbstractBoat) kind = HunterSignal.Kind.BOAT;
        else if (entity instanceof AbstractMinecart && !(entity instanceof MinecartChest)) kind = HunterSignal.Kind.MINECART;
        else if (entity instanceof ItemFrame) kind = HunterSignal.Kind.FRAME;
        else if (entity instanceof ArmorStand stand) { if (!equipment.naturalArmorStand(stand)) kind = HunterSignal.Kind.ARMOR_STAND; }
        else if (entity instanceof TamableAnimal pet && pet.isTame() && pet.getOwnerReference() != null) {
            kind = HunterSignal.Kind.TAMED;
            own = pet.getOwnerReference().getUUID().equals(client.player.getUUID());
        } else if (entity instanceof AbstractHorse horse && horse.isTamed() && horse.getOwnerReference() != null) {
            kind = HunterSignal.Kind.TAMED;
            own = horse.getOwnerReference().getUUID().equals(client.player.getUUID());
        } else if (entity instanceof ZombifiedPiglin && frame.dimension() == HunterDimension.OVERWORLD && entity.onGround()) {
            kind = HunterSignal.Kind.PIGLIN;
        }
        if (kind == null && !own) return false;
        processor.capture(new HunterSignalCapture(frame.session(), frame.dimension(), seenAt, kind,
            own && entity instanceof Projectile ? HunterOwnActions.Action.USE : null,
            entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), entity.getUUID(), own), policy);
        return true;
    }

    public long dropped() { return dropped.get(); }
    public void clear() { frame = null; actions.clear(); entities.clear(); containers.clear(); ownProjectiles.clear(); forgetMobs(); }
    private record Frame(int session, HunterDimension dimension, int connection, int x, int y, int z) {}
    private record Tracked(int session, int id, int attempts, long seenAt) {}
}
