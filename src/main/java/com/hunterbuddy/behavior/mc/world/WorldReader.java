package com.hunterbuddy.behavior.mc.world;

import com.hunterbuddy.behavior.core.runtime.TargetPoint;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.modules.AutoFlyingRegear;
import com.hunterbuddy.modules.AutoPortal;
import com.hunterbuddy.modules.ElytraBounce;
import com.hunterbuddy.modules.ElytraRecast;
import com.hunterbuddy.modules.ElytraSwap;
import com.hunterbuddy.modules.GrimAirPlace;
import com.hunterbuddy.modules.GrimScaffold;
import com.hunterbuddy.modules.Pitch40;
import com.hunterbuddy.modules.Pitch40Classic;
import com.hunterbuddy.modules.RocketFly;
import com.hunterbuddy.modules.SpawnerDetector;
import com.hunterbuddy.modules.TrailFollower;
import com.hunterbuddy.modules.WaypointFollower;
import com.hunterbuddy.modules.logistics.PearlButler;
import com.hunterbuddy.modules.regear.arealoader.AreaLoader;
import com.hunterbuddy.modules.sorter.ShulkerSorter;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderStarterModule;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.movement.elytrafly.ElytraFly;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import com.hunterbuddy.behavior.mc.navigation.BaritoneSnapshot;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;

public final class WorldReader {
    private static final Set<Class<? extends Module>> REFUSED = Set.of(SpawnerDetector.class, WaypointFollower.class,
        TrailFollower.class, AreaLoader.class, RocketFly.class, Pitch40.class, Pitch40Classic.class, ElytraRecast.class,
        ElytraBounce.class, ElytraSwap.class, AutoPortal.class, GrimScaffold.class, GrimAirPlace.class, PearlButler.class, ShulkerSorter.class,
        ExperienceTraderModule.class, ExperienceTraderStarterModule.class, ElytraFly.class);
    private final Minecraft client;

    public WorldReader(Minecraft client) {
        this.client = Objects.requireNonNull(client);
    }

    public boolean available() {
        return client.level != null && client.player != null && client.gameMode != null;
    }

    public WorldIdentity identity() {
        return WorldIdentity.capture(client);
    }

    public String storageKey() {
        if (!available()) throw new IllegalStateException("Minecraft world is unavailable");
        String server = client.getCurrentServer() != null ? client.getCurrentServer().ip
            : client.getSingleplayerServer() != null ? "sp:" + client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize() : null;
        if (server == null) throw new IllegalStateException("server identity is unavailable");
        return server + "/" + identity().dimensionKey();
    }

    public boolean loadedRadiusOne() {
        if (!available() || !client.player.isAlive()) return false;
        BlockPos feet = feet();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (!client.level.getChunkSource().hasChunk((feet.getX() >> 4) + dx, (feet.getZ() >> 4) + dz)) return false;
        }
        return true;
    }

    public boolean elytraEquipped() {
        return available() && LivingEntity.canGlideUsing(client.player.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST);
    }

    public Minecraft client() {
        return client;
    }

    public BlockPos feet() {
        if (!available()) throw new IllegalStateException("Minecraft world is unavailable");
        return client.player.blockPosition();
    }

    public boolean loaded(BlockPos pos) {
        return available() && client.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    public boolean inBounds(BlockPos pos) {
        return available() && pos.getY() >= client.level.getMinY() && pos.getY() <= client.level.getMaxY()
            && client.level.getWorldBorder().isWithinBounds(pos);
    }

    public int bottomY() {
        if (!available()) throw new IllegalStateException("Minecraft world is unavailable");
        return client.level.getMinY();
    }

    public int topY() {
        if (!available()) throw new IllegalStateException("Minecraft world is unavailable");
        return client.level.getMaxY();
    }

    public double elytraDurabilityFraction() {
        if (!available()) return 0;
        ItemStack chest = client.player.getItemBySlot(EquipmentSlot.CHEST);
        if (!chest.is(net.minecraft.world.item.Items.ELYTRA) || chest.getMaxDamage() <= 0) return 0;
        return 1.0 - (double) chest.getDamageValue() / chest.getMaxDamage();
    }

    public BlockState state(BlockPos pos) {
        if (!loaded(pos)) throw new IllegalStateException("Block chunk is not loaded: " + pos);
        return client.level.getBlockState(pos);
    }

    public boolean cleared(BlockPos pos) {
        BlockState state = state(pos);
        return state.isAir() || state.getBlock() instanceof LiquidBlock;
    }

    public float hardness(BlockPos pos) {
        return state(pos).getDestroySpeed(client.level, pos);
    }

    public boolean openDryNeighbor(BlockPos column) {
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = column.relative(direction);
            if (loaded(neighbor) && state(neighbor).isAir() && state(neighbor.above()).isAir()) return true;
        }
        return false;
    }

    public boolean loaded(TargetPoint point) {
        return available() && client.level.getChunkSource().hasChunk((int) Math.floor(point.x()) >> 4, (int) Math.floor(point.z()) >> 4);
    }

    public TargetPoint eyes() {
        if (!available()) throw new IllegalStateException("Minecraft world is unavailable");
        Vec3 eyes = client.player.getEyePosition();
        return new TargetPoint(eyes.x, eyes.y, eyes.z);
    }

    public int findSlot(Predicate<ItemStack> filter) {
        Objects.requireNonNull(filter);
        if (!available()) return -1;
        for (int slot = 0; slot < 9; slot++) {
            if (filter.test(client.player.getInventory().getItem(slot))) return slot;
        }
        return -1;
    }

    public int count(Item item) {
        if (!available()) return 0;
        int count = 0;
        for (int slot = 0; slot < client.player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = client.player.getInventory().getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    public int countMatching(Predicate<ItemStack> filter) {
        if (!available()) return 0;
        int count = 0;
        for (int slot = 0; slot < client.player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = client.player.getInventory().getItem(slot);
            if (filter.test(stack)) count += stack.getCount();
        }
        return count;
    }

    public BlockPos surface(int x, int z) {
        BlockPos column = new BlockPos(x, feet().getY(), z);
        if (!loaded(column)) return null;
        BlockPos point = new BlockPos(x, terrainTopY(column), z);
        if (!inBounds(point.above(2)) || !state(point).isAir() || !state(point.above()).isAir() || !state(point.above(2)).isAir()) return null;
        return state(point.below()).getFluidState().isEmpty() && !cleared(point.below()) ? point : null;
    }

    public int terrainTopY(BlockPos column) {
        return loaded(column) ? client.level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) : bottomY();
    }

    public boolean matchesSlot(int slot, Predicate<ItemStack> filter) {
        return available() && slot >= 0 && slot < 9 && filter.test(client.player.getInventory().getItem(slot));
    }

    public String refusal(Set<Resource> resources, BaritoneSnapshot baritone, boolean ownBaritone) {
        if (!available()) return "Minecraft world is unavailable";
        if (resources.contains(Resource.MOVEMENT) && !baritone.available()) return "Baritone is unavailable for movement";
        if (!ownBaritone && !legacyRegear() && (baritone.inControl() || baritone.pathing() || baritone.calcInProgress())) return "Baritone is already controlling the player";
        Modules modules = Modules.get();
        for (Module module : modules.getActive()) {
            if (REFUSED.contains(module.getClass())) return "Active producer: " + module.name;
        }
        return null;
    }

    public boolean legacyRegear() {
        AutoFlyingRegear regear = Modules.get().get(AutoFlyingRegear.class);
        return regear != null && (regear.isRunning() || regear.wantsRegear());
    }
}
