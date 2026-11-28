package com.hunterbuddy.behavior.hunter.perception.signals;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.biome.BiomeKeys;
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
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.EnderChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.SpectralArrowEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.ChestMinecartEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockEventS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityEquipmentUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityTrackerUpdateS2CPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.BlockPos;

public final class HunterSignalSource {
    private static final int REPORTED_LIMIT = 4096;
    private final MinecraftClient client;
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

    public HunterSignalSource(MinecraftClient client, HunterSignalPerception processor, HunterSettings settings, Consumer<String> log) {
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
        frame = new Frame(session, dimension, System.identityHashCode(client.getNetworkHandler().getConnection()),
            client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
    }

    @EventHandler
    private void received(PacketEvent.Receive event) {
        Frame current = frame;
        if (current == null || event.isCancelled() || current.connection() != System.identityHashCode(event.connection)) return;
        if (event.packet instanceof EntityTrackerUpdateS2CPacket packet) track(current, packet.id());
        if (event.packet instanceof EntityEquipmentUpdateS2CPacket packet) track(current, packet.getEntityId());
        if (event.packet instanceof BlockUpdateS2CPacket packet) noteFlow(packet.getPos(), packet.getState());
        if (event.packet instanceof ChunkDeltaUpdateS2CPacket packet) packet.visitUpdates(this::noteFlow);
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

    private void observeLavaAndPresence(Frame current, HunterSignalPolicy policy) {
        long now = System.currentTimeMillis();
        track.note(now, client.player.getX(), client.player.getZ());
        processor.chunks(current.session(), current.dimension(), lava.drain(now), policy);
    }

    private void noteFlow(BlockPos pos, BlockState state) {
        Frame current = frame;
        if (current == null || !current.dimension().openSky(pos.getY()) || !state.getFluidState().isOf(Fluids.FLOWING_LAVA)) return;
        if (inBasaltDeltas(pos)) {
            if (deltaChunksLogged.add(HunterCell.key(pos.getX() >> 4, pos.getZ() >> 4))) log.accept("HunterBot LAVA_FLOW_IGNORED reason=basalt_deltas chunk=" + (pos.getX() >> 4) + "," + (pos.getZ() >> 4));
            return;
        }
        lava.add(pos.getX(), pos.getY(), pos.getZ());
    }

    private boolean inBasaltDeltas(BlockPos pos) { return client.world != null && client.world.getBiome(pos).matchesKey(BiomeKeys.BASALT_DELTAS); }

    private void track(Frame frame, int id) { offer(entities, new Tracked(frame.session(), id, 0, System.currentTimeMillis())); }

    private <T> void offer(ArrayBlockingQueue<T> queue, T value) { if (!queue.offer(value)) dropped.incrementAndGet(); }

    public void poll() {
        Frame current = frame;
        if (current == null || client.player == null || client.world == null) return;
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
            else capture(entity, current, policy, System.currentTimeMillis());
        }
        int pendingEntities = Math.min(32, entities.size());
        for (int i = 0; i < pendingEntities; i++) {
            Tracked tracked = entities.peek();
            if (tracked == null || actionPendingBefore(tracked.seenAt())) break;
            entities.poll();
            if (tracked.session() != current.session()) continue;
            Entity entity = client.world.getEntityById(tracked.id());
            boolean captured = entity != null && capture(entity, current, policy, tracked.seenAt());
            if (!captured && tracked.attempts() < 20 && (entity == null || entity instanceof TameableEntity
                || entity instanceof AbstractHorseEntity || entity instanceof ZombifiedPiglinEntity)) {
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
        if (entity instanceof PlayerEntity || entity == client.player.getVehicle()) return false;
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
        return reported.computeIfAbsent(entity.getUuid(), ignored -> EnumSet.noneOf(HunterSignal.Kind.class)).add(kind);
    }

    private HunterSignalCapture mobCapture(LivingEntity entity, HunterSignal.Kind kind, HunterMobFacts facts, Frame frame, long seenAt) {
        return new HunterSignalCapture(frame.session(), frame.dimension(), seenAt, kind, null,
            entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), entity.getUuid(), false, note(kind, facts));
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
        if (!facts.carry().carrying() || !facts.carry().excluded() || !excludedLogged.add(entity.getUuid())) return;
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
        else if (entity instanceof ArmorStandEntity stand) { if (!equipment.naturalArmorStand(stand)) kind = HunterSignal.Kind.ARMOR_STAND; }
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
        processor.capture(new HunterSignalCapture(frame.session(), frame.dimension(), seenAt, kind,
            own && entity instanceof ProjectileEntity ? HunterOwnActions.Action.USE : null,
            entity.getBlockX(), entity.getBlockY(), entity.getBlockZ(), entity.getUuid(), own), policy);
        return true;
    }

    public long dropped() { return dropped.get(); }
    public void clear() { frame = null; actions.clear(); entities.clear(); containers.clear(); ownProjectiles.clear(); forgetMobs(); }
    private record Frame(int session, HunterDimension dimension, int connection, int x, int y, int z) {}
    private record Tracked(int session, int id, int attempts, long seenAt) {}
}
