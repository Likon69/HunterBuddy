package com.hunterbuddy.behavior.mc.world;

import baritone.api.utils.input.Input;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.modules.HMine;
import com.hunterbuddy.modules.HMine.MiningData;
import com.hunterbuddy.modules.mine.BreakMath;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import meteordevelopment.meteorclient.events.entity.player.StartBreakingBlockEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;

public final class MiningBridge {
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final BooleanSupplier ownBaritone;
    private volatile Job job;
    private boolean clicking;
    private boolean foreign;
    private boolean gateNoted;
    private BlockPos toolPos;
    private int heldTool = -1;
    private final java.util.Map<BlockPos, WorldIdentity> temporaryChests = new java.util.HashMap<>();
    private final java.util.Map<BlockPos, WorldIdentity> shelters = new java.util.HashMap<>();
    private BlockPos exit;
    private Predicate<BlockPos> breakRule;
    private List<Block> baritoneProtected = List.of();
    private final java.util.Map<BlockPos, WorldIdentity> temporaryBlocks = new java.util.HashMap<>();

    public void breakRule(Predicate<BlockPos> rule) { breakRule = rule; }
    public void protectFromBaritone(List<Block> blocks) { baritoneProtected = List.copyOf(blocks); }
    public List<Block> baritoneProtected() { return baritoneProtected; }

    public Predicate<BlockPos> breakRule() {
        return breakRule;
    }
    public void trackTemporaryBlock(BlockPos pos) { temporaryBlocks.put(pos.immutable(), world.identity()); }
    public void forgetTemporaryBlock(BlockPos pos) { temporaryBlocks.remove(pos); }
    private boolean outsideBreakRule(BlockPos pos) {
        return breakRule != null && !breakRule.test(pos) && !world.identity().equals(temporaryBlocks.get(pos));
    }

    public void protectShelter(BlockPos center) { shelters.put(center.immutable(), world.identity()); }
    public void allowExit(BlockPos pos) { exit = pos.immutable(); }
    public void releaseExit() { exit = null; }
    private boolean protectedPosition(BlockPos pos) {
        return protectedPosition(pos, true);
    }

    private boolean protectedPosition(BlockPos pos, boolean doorAccess) {
        if (doorAccess && pos.equals(exit)) return false;
        for (var entry : shelters.entrySet()) {
            if (!entry.getValue().equals(world.identity())) continue;
            BlockPos center = entry.getKey();
            int x = Math.abs(pos.getX() - center.getX());
            int z = Math.abs(pos.getZ() - center.getZ());
            int y = pos.getY() - center.getY();
            if (x <= 2 && z <= 2 && (y == -1 || y >= 0 && y <= 1 && Math.max(x, z) == 2)) return true;
        }
        return false;
    }

    public void trackTemporaryChest(BlockPos pos) { temporaryChests.put(pos.immutable(), world.identity()); }
    public void forgetTemporaryChest(BlockPos pos) { temporaryChests.remove(pos); }

    public void holdTool(BlockPos pos, int slot) {
        toolPos = pos.immutable();
        heldTool = slot;
    }

    public void releaseTool() {
        toolPos = null;
        heldTool = -1;
    }

    public MiningBridge(WorldReader world, BaritoneBridge baritone, BooleanSupplier ownBaritone) {
        this.world = Objects.requireNonNull(world);
        this.baritone = Objects.requireNonNull(baritone);
        this.ownBaritone = Objects.requireNonNull(ownBaritone);
    }

    private HMine mine() {
        return Modules.get().get(HMine.class);
    }

    public boolean active() {
        HMine mine = mine();
        return mine != null && mine.isActive();
    }

    public String refusal() {
        if (!active()) return "HMine is inactive";
        Setting<?> mode = mine().settings.get("mode");
        if (mode == null || mode.get() != HMine.SpeedmineMode.PACKET) return "HMine must use PACKET mode";
        Setting<?> rotate = mine().settings.get("rotate");
        return rotate != null && Boolean.TRUE.equals(rotate.get()) ? "HMine rotate must be off for visible LOOK" : null;
    }

    public String temporaryRefusal() {
        String refusal = refusal();
        if (refusal != null) return refusal;
        Setting<?> setting = mine().settings.get("leave-to-vanilla");
        return setting != null && setting.get() instanceof List<?> blocks && blocks.contains(net.minecraft.world.level.block.Blocks.ENDER_CHEST)
            ? null : "add minecraft:ender_chest to HMine leave-to-vanilla";
    }

    public boolean ownsMining() {
        HMine mine = mine();
        if (mine == null || !mine.isMining()) foreign = false;
        Job current = job;
        boolean owns = !foreign && current != null && current.world.equals(world.identity());
        if (HunterDiagnostics.on()) noteGate(mine, current, owns);
        return owns;
    }

    private void noteGate(HMine mine, Job current, boolean owns) {
        boolean mining = mine != null && mine.isMining();
        if (!mining || owns) {
            gateNoted = false;
            return;
        }
        if (gateNoted) return;
        gateNoted = true;
        com.hunterbuddy.HunterBuddyAddon.LOG.info("HunterBot MINING_GATE mine=true isMining=true foreign=" + foreign + " job=" + (current == null ? "none" : current.pos.toShortString())
            + " jobWorldMatches=" + (current != null && current.world.equals(world.identity())) + " ownBaritone=" + ownBaritone.getAsBoolean() + " clicking=" + clicking
            + " active=" + mine.miningPositions().stream().map(BlockPos::toShortString).toList());
    }

    private void noteForeign(String via, BlockPos position) {
        if (!foreign && HunterDiagnostics.on()) {
            Job current = job;
            com.hunterbuddy.HunterBuddyAddon.LOG.info("HunterBot MINING_FOREIGN via=" + via + " pos=" + position.toShortString() + " job=" + (current == null ? "none" : current.pos.toShortString())
                + " clicking=" + clicking + " ownBaritone=" + ownBaritone.getAsBoolean());
        }
        foreign = true;
    }

    public boolean protectedBlock(BlockPos pos) {
        return outsideBreakRule(pos) || protectedPosition(pos) || typeProtected(pos);
    }

    private boolean typeProtected(BlockPos pos) {
        Block block = world.state(pos).getBlock();
        return baritone.settings().blocksToDisallowBreaking.value.contains(block)
            && !(baritoneProtected.contains(block) && world.identity().equals(temporaryBlocks.get(pos)));
    }

    public boolean stopDue() {
        HMine mine = mine();
        return mine != null && mine.stopNear();
    }

    public boolean vanilla(BlockPos pos) {
        HMine mine = mine();
        if (mine == null) return false;
        BlockState state = world.state(pos);
        Setting<?> blocks = mine.settings.get("leave-to-vanilla");
        if (blocks != null && blocks.get() instanceof List<?> list && list.contains(state.getBlock())) return true;
        Setting<?> oneShot = mine.settings.get("vanilla-one-shot");
        return oneShot != null && Boolean.TRUE.equals(oneShot.get())
            && state.getDestroyProgress(world.client().player, world.client().level, pos) >= 1;
    }

    public int bestTool(BlockPos pos) {
        if (pos.equals(toolPos)) return heldTool;
        int faster = BreakMath.fasterThanHeld(world.client().player, world.state(pos));
        return faster < 0 ? world.client().player.getInventory().getSelectedSlot() : faster;
    }

    public boolean canQueue(BlockPos pos) {
        HMine mine = mine();
        if (mine == null || !mine.isMining()) return true;
        return ownsMining() && job.pos.equals(pos);
    }

    public void queue(TickContext ctx, BlockPos pos, Direction face) {
        requireLease(ctx);
        if (!active() || !canQueue(pos)) throw new IllegalStateException("HMine is unavailable or busy");
        if (job == null || !job.pos.equals(pos) || !job.world.equals(world.identity())) job = new Job(pos.immutable(), world.identity());
        mine().queueMiningData(mine().new MiningData(pos, face));
    }

    public boolean holdVanilla(TickContext ctx, BlockPos pos) {
        requireLease(ctx);
        if (!(world.client().hitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(pos)) {
            releaseClick();
            return false;
        }
        if (job == null || !job.pos.equals(pos) || !job.world.equals(world.identity())) job = new Job(pos.immutable(), world.identity());
        var inputs = baritone.inputs().orElseThrow();
        if (!clicking && inputs.isInputForcedDown(Input.CLICK_LEFT)) return false;
        clicking = true;
        if (!inputs.isInputForcedDown(Input.CLICK_LEFT)) inputs.setInputForceState(Input.CLICK_LEFT, true);
        return true;
    }

    public boolean confirmed(BlockPos pos) {
        Job current = job;
        return current != null && current.world.equals(world.identity()) && current.pos.equals(pos) && current.confirmed.get();
    }

    public void prepare(TickContext ctx, BlockPos pos) {
        requireLease(ctx);
        job = new Job(pos.immutable(), world.identity());
    }

    public void releaseClick() {
        if (!clicking) return;
        baritone.inputs().ifPresent(inputs -> {
            if (inputs.isInputForcedDown(Input.CLICK_LEFT)) inputs.setInputForceState(Input.CLICK_LEFT, false);
        });
        clicking = false;
    }

    public void worldLost() {
        releaseTool();
        temporaryChests.clear();
        shelters.clear();
        exit = null;
        breakRule = null;
        baritoneProtected = List.of();
        temporaryBlocks.clear();
        releaseClick();
        job = null;
        foreign = false;
    }

    private void requireLease(TickContext ctx) {
        if (ctx.leases().holder(Resource.MINING).filter(lease -> lease.state() == LeaseState.GRANTED
            && lease.owner().equals(ctx.owner())).isEmpty()) throw new IllegalStateException("mining without MINING lease");
    }

    @EventHandler
    private void onBreaking(StartBreakingBlockEvent event) {
        if (!ownBaritone.getAsBoolean() && (!clicking || job == null || !job.pos.equals(event.blockPos))) noteForeign("event", event.blockPos);
    }

    @EventHandler
    private void onSend(PacketEvent.Send event) {
        boolean protectedMiningAction = (event.packet instanceof ServerboundPlayerActionPacket protectedAction && world.available()
            && (protectedAction.getAction() == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK || protectedAction.getAction() == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK)
            && (ownBaritone.getAsBoolean() || ownsMining()) && (protectedPosition(protectedAction.getPos(),
                !ownBaritone.getAsBoolean()) || outsideBreakRule(protectedAction.getPos())));
        if (protectedMiningAction) { event.cancel(); return; }
        if (event.packet instanceof ServerboundPlayerActionPacket action
            && action.getAction() == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
            && world.available() && world.identity().equals(temporaryChests.get(action.getPos()))
            && !InventoryLayout.silkPickaxe(world.client().player.getInventory().getItem(com.hunterbuddy.util.ServerSlot.get().slot()))) {
            event.cancel();
            return;
        }
        if (!ownBaritone.getAsBoolean() && event.packet instanceof ServerboundPlayerActionPacket action
            && action.getAction() == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK
            && (job == null || !job.pos.equals(action.getPos()))) noteForeign("packet", action.getPos());
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (event.isCancelled() || world.client().getConnection() == null
            || event.connection != world.client().getConnection().getConnection()) return;
        if (event.packet instanceof ClientboundBlockUpdatePacket update) confirm(update.getPos(), update.getBlockState());
        else if (event.packet instanceof ClientboundSectionBlocksUpdatePacket update) update.runUpdates(this::confirm);
    }

    private void confirm(BlockPos pos, BlockState state) {
        Job current = job;
        if (current != null && current.pos.equals(pos) && (state.isAir() || state.getBlock() instanceof LiquidBlock)) current.confirmed.set(true);
    }

    private static final class Job {
        private final BlockPos pos;
        private final WorldIdentity world;
        private final AtomicBoolean confirmed = new AtomicBoolean();

        private Job(BlockPos pos, WorldIdentity world) {
            this.pos = pos;
            this.world = world;
        }
    }
}
