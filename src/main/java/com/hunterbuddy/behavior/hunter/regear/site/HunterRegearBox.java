package com.hunterbuddy.behavior.hunter.regear.site;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterRegearChest;
import com.hunterbuddy.behavior.mc.world.MiningBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class HunterRegearBox {
    private static final int[][] RING = {{0, 2}, {1, 2}, {-1, 0}, {-1, 1}, {0, -1}, {1, -1}, {2, 0}, {2, 1}};
    public static final int FULL_BOX_CELLS = 4 + 2 * RING.length + 4;
    private static final int LAVA_RADIUS = 5;
    private final Set<BlockPos> placed = new LinkedHashSet<>();
    private BlockPos center;
    private boolean built;
    private boolean low;
    private boolean centered;
    private int baseline;
    private int lastMissing = Integer.MAX_VALUE;
    private int stalledRounds;
    private String forgetReason;

    public boolean known() { return center != null; }

    public void requestForget(String reason) {
        if (forgetReason == null) forgetReason = reason;
    }

    List<BlockPos> floor() {
        return known() ? List.of(center, center.offset(1, 0, 0), center.offset(0, 0, 1), center.offset(1, 0, 1)) : List.of();
    }

    List<BlockPos> ring(int height) {
        List<BlockPos> cells = new ArrayList<>();
        if (known()) for (int[] offset : RING) cells.add(center.offset(offset[0], height, offset[1]));
        return cells;
    }

    List<BlockPos> roof() {
        return known() && !low ? roofCells() : List.of();
    }

    private List<BlockPos> roofCells() {
        return List.of(center.offset(0, 3, 0), center.offset(1, 3, 0), center.offset(0, 3, 1), center.offset(1, 3, 1));
    }

    List<BlockPos> walls() {
        List<BlockPos> cells = ring(1);
        if (!low) cells.addAll(ring(2));
        return cells;
    }

    List<BlockPos> cells() {
        List<BlockPos> cells = new ArrayList<>(floor());
        cells.addAll(walls());
        cells.addAll(roof());
        return cells;
    }

    List<BlockPos> exitOrder() {
        if (low) return ring(1).stream().filter(placed::contains).toList();
        List<BlockPos> cells = new ArrayList<>(roof());
        cells.addAll(ring(2));
        cells.addAll(ring(1));
        cells.addAll(standingCells());
        return cells;
    }

    List<BlockPos> standingCells() {
        return known() ? List.of(center.offset(0, 1, 0), center.offset(1, 1, 0), center.offset(0, 1, 1), center.offset(1, 1, 1)) : List.of();
    }

    List<BlockPos> interior() {
        List<BlockPos> cells = new ArrayList<>(standingCells());
        for (BlockPos cell : standingCells()) cells.add(cell.above());
        return cells;
    }

    public BlockPos serviceCell() { return center.offset(1, 1, 1); }

    BlockPos shulkerCell() { return center.offset(1, 1, 0); }

    BlockPos farthestFloor(BlockPos from) {
        BlockPos best = center;
        double distance = -1;
        for (BlockPos cell : floor()) {
            double dx = cell.getX() - from.getX();
            double dz = cell.getZ() - from.getZ();
            if (dx * dx + dz * dz > distance) {
                distance = dx * dx + dz * dz;
                best = cell;
            }
        }
        return best;
    }

    public boolean wallsStarted() {
        return walls().stream().anyMatch(placed::contains);
    }

    public boolean onFloor(Sensors sensors) {
        return onFloor(new BlockPos(sensors.feetX(), sensors.feetY(), sensors.feetZ()), sensors.onGround());
    }

    public boolean onFloor(BlockPos feet, boolean onGround) {
        return known() && onGround && feet.getY() == center.getY() + 1
            && feet.getX() >= center.getX() && feet.getX() <= center.getX() + 1
            && feet.getZ() >= center.getZ() && feet.getZ() <= center.getZ() + 1;
    }

    public int missing(WorldReader world) {
        int count = 0;
        for (BlockPos pos : floor()) if (!floorFilled(world, pos)) count++;
        for (BlockPos pos : walls()) if (!closed(world, pos)) count++;
        for (BlockPos pos : roof()) if (!closed(world, pos)) count++;
        return count;
    }

    public int lowMissing(WorldReader world) {
        int count = 0;
        for (BlockPos pos : floor()) if (!floorFilled(world, pos)) count++;
        for (BlockPos pos : ring(1)) if (!closed(world, pos)) count++;
        return count;
    }

    public int fullMissing(WorldReader world) {
        int count = lowMissing(world);
        for (BlockPos pos : ring(2)) if (!closed(world, pos)) count++;
        for (BlockPos pos : roofCells()) if (!closed(world, pos)) count++;
        return count;
    }

    boolean ownDrop(BlockPos pos) {
        return known() && pos.getY() > center.getY() && pos.getX() >= center.getX() - 1 && pos.getX() <= center.getX() + 2
            && pos.getZ() >= center.getZ() - 1 && pos.getZ() <= center.getZ() + 2;
    }

    boolean dropsNear(WorldReader world) {
        return known() && !world.client().level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(8),
            entity -> entity.isAlive() && entity.getItem().is(Items.OBSIDIAN) && ownDrop(entity.blockPosition())).isEmpty();
    }

    static boolean dropsNear(WorldReader world, BlockPos origin) {
        return !world.client().level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(8),
            entity -> entity.isAlive() && entity.getItem().is(Items.OBSIDIAN)
                && entity.blockPosition().distSqr(origin) <= 64).isEmpty();
    }

    public void release(MiningBridge mining) {
        placed.forEach(mining::forgetTemporaryBlock);
    }

    public void clear() {
        center = null;
        built = false;
        low = false;
        centered = false;
        baseline = 0;
        lastMissing = Integer.MAX_VALUE;
        stalledRounds = 0;
        forgetReason = null;
        placed.clear();
    }

    public JsonObject json() {
        JsonObject state = new JsonObject();
        if (known()) state.add("center", HunterRegearChest.position(center));
        state.addProperty("built", built);
        state.addProperty("low", low);
        JsonArray positions = new JsonArray();
        placed.forEach(pos -> positions.add(HunterRegearChest.position(pos)));
        state.add("placed", positions);
        return state;
    }

    public void read(JsonObject state) {
        clear();
        if (state == null) return;
        center = state.has("center") ? HunterRegearChest.position(state.getAsJsonObject("center")) : null;
        built = state.get("built").getAsBoolean();
        low = state.has("low") && state.get("low").getAsBoolean();
        state.getAsJsonArray("placed").forEach(entry -> placed.add(HunterRegearChest.position(entry.getAsJsonObject())));
    }

    static boolean filled(WorldReader world, BlockPos pos) {
        return !world.inBounds(pos) || !world.loaded(pos) || !world.state(pos).canBeReplaced();
    }

    static boolean closed(WorldReader world, BlockPos pos) {
        if (!world.inBounds(pos) || !world.loaded(pos)) return true;
        BlockState state = world.state(pos);
        return !state.canBeReplaced() && !state.isAir() && Block.isShapeFullBlock(state.getCollisionShape(world.client().level, pos));
    }

    public static boolean floorFilled(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && !world.state(pos).isAir() && !world.state(pos).canBeReplaced();
    }

    static boolean obstruction(WorldReader world, BlockPos pos) {
        if (!world.inBounds(pos) || !world.loaded(pos)) return false;
        BlockState state = world.state(pos);
        return !state.isAir() && !state.canBeReplaced() && !state.is(Blocks.ENDER_CHEST);
    }

    static boolean breakable(WorldReader world, BlockPos pos) {
        return obstruction(world, pos) && !(world.state(pos).getBlock() instanceof ShulkerBoxBlock);
    }

    static boolean occupies(WorldReader world, BlockPos pos) {
        return world.client().player.getBoundingBox().intersects(new AABB(pos));
    }

    static boolean empty(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos)
            && (world.state(pos).isAir() || world.state(pos).canBeReplaced() && world.state(pos).getFluidState().isEmpty());
    }

    public static boolean portalAt(WorldReader world, BlockPos pos) {
        return world.inBounds(pos) && world.loaded(pos) && world.state(pos).is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL);
    }

    public static boolean portalNear(WorldReader world, BlockPos center, int radius) {
        return portalNear(pos -> portalAt(world, pos), center, radius);
    }

    static boolean portalNear(java.util.function.Predicate<BlockPos> portal, BlockPos center, int radius) {
        for (int dx = -radius; dx <= 1 + radius; dx++) {
            for (int dz = -radius; dz <= 1 + radius; dz++) {
                for (int dy = -1; dy <= 4; dy++) if (portal.test(center.offset(dx, dy, dz))) return true;
            }
        }
        return false;
    }

    public static boolean fits(WorldReader world, BlockPos center) {
        HunterRegearBox probe = new HunterRegearBox();
        probe.center = center;
        for (BlockPos pos : probe.cells()) if (!world.inBounds(pos) || !world.loaded(pos)) return false;
        for (BlockPos pos : probe.interior()) if (!world.inBounds(pos) || !world.loaded(pos)) return false;
        for (BlockPos pos : probe.floor()) if (!floorFilled(world, pos) && !empty(world, pos)) return false;
        return !lavaNear(world, center, 0, 3);
    }

    public static boolean lavaNear(WorldReader world, BlockPos origin, int from, int to) {
        return lavaNear(pos -> world.inBounds(pos) && world.loaded(pos) && world.state(pos).getFluidState().is(FluidTags.LAVA), origin, from, to);
    }

    static boolean lavaNear(java.util.function.Predicate<BlockPos> lavaAt, BlockPos origin, int from, int to) {
        for (int dx = -LAVA_RADIUS; dx <= LAVA_RADIUS; dx++) {
            for (int dz = -LAVA_RADIUS; dz <= LAVA_RADIUS; dz++) {
                for (int dy = from; dy <= to; dy++) {
                    if (lavaAt.test(origin.offset(dx, dy, dz))) return true;
                }
            }
        }
        return false;
    }

    int baseline() { return baseline; }
    public boolean built() { return built; }
    public BlockPos center() { return center; }
    public boolean centered() { return centered; }
    public String forgetReason() { return forgetReason; }
    int lastMissing() { return lastMissing; }
    public boolean low() { return low; }
    Set<BlockPos> placed() { return java.util.Collections.unmodifiableSet(placed); }
    int stalledRounds() { return stalledRounds; }

    void locate(BlockPos point) { center = point; }
    void notePickupBaseline(int count) { baseline = count; }
    void noteCentered() { centered = true; }
    void markBuilt() { built = true; }
    public void lowerRoof() { low = true; }
    public void raiseRoof() { low = false; built = false; }
    public int recoverable() { return (int) exitOrder().stream().filter(placed::contains).count(); }
    void noteBuildProgress(int missing) { lastMissing = missing; stalledRounds = 0; }
    int advanceStalledRound() { return ++stalledRounds; }
    boolean notePlaced(BlockPos point) { return placed.add(point); }
    public boolean noteRemoved(Object point) { return placed.remove(point); }
}
