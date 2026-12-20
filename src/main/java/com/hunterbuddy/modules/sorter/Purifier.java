package com.hunterbuddy.modules.sorter;

import com.hunterbuddy.util.HandSwing;
import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.modules.regear.util.RotationUtils;
import com.hunterbuddy.modules.sorter.ShulkerSorter.ContainerType;
import com.hunterbuddy.modules.sorter.logic.PurificationPlan;
import com.hunterbuddy.modules.sorter.logic.ShulkerClassifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public final class Purifier {
    public enum Result {
        RUNNING, DONE, FAILURE, STOP
    }

    private enum State {
        GOTO, PLACE, OPEN, TRANSFER, CLOSE, BREAK, PICKUP
    }

    private final ShulkerSorter owner;
    private final SorterInventory inventory;
    private final SorterSafety safety;
    private final Set<Integer> emptyBeforeBreak = new HashSet<>();
    private final Map<Integer, ItemStack> extracted = new LinkedHashMap<>();
    private PurificationPlan plan;
    private PackingPlan fillingPlan;
    private List<ItemStack> expectedFillContents;
    private int contentsSyncId = -1;
    private BlockPos pos;
    private State state;
    private State afterGoto;
    private int selectedSlot = -1;
    private int slot;
    private int ticks;
    private int jobTicks;
    private int index;
    private int timer;
    private boolean placed;
    private boolean placementSent;
    private int placeTicks;
    private boolean failed;
    private boolean contentsChecked;
    private String pauseReason;
    private long pauseStarted;
    private long clearSince;
    private ItemStack completedShulker = ItemStack.EMPTY;

    Purifier(ShulkerSorter owner, SorterInventory inventory, SorterSafety safety) {
        this.owner = owner;
        this.inventory = inventory;
        this.safety = safety;
    }

    public static boolean validStation(BlockPos support) {
        BlockPos box = support.above();
        return mc.level != null && !mc.level.getBlockState(support).getCollisionShape(mc.level, support).isEmpty()
            && mc.level.getBlockState(box).canBeReplaced()
            && mc.level.noCollision(new AABB(box).deflate(1.0E-6))
            && mc.level.noCollision(Shulker.getProgressDeltaAabb(1.0F, Direction.UP, 0.0F, 0.5F,
                Vec3.atBottomCenterOf(box)).deflate(1.0E-6))
            && standingPosition(box) != null;
    }

    private static BlockPos standingPosition(BlockPos box) {
        if (mc.level == null || mc.player == null) {
            return null;
        }
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos feet = box.relative(side);
            BlockPos ground = feet.below();
            if (!mc.level.getBlockState(ground).isRedstoneConductor(mc.level, ground)
                || !mc.level.noCollision(mc.player, new AABB(feet).expandTowards(0, 1, 0).deflate(1.0E-6))) {
                continue;
            }
            double candidate = mc.player.distanceToSqr(Vec3.atCenterOf(feet));
            if (candidate < distance) {
                distance = candidate;
                best = feet;
            }
        }
        return best;
    }

    static PurificationPlan plan(ItemStack stack) {
        NonNullList<ItemStack> contents = NonNullList.withSize(27, ItemStack.EMPTY);
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents);
        return plan(contents);
    }

    private static PurificationPlan plan(List<ItemStack> contents) {
        List<ShulkerClassifier.Slot> slots = new ArrayList<>();
        for (ItemStack stack : contents) {
            slots.add(new ShulkerClassifier.Slot(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount()));
        }
        return PurificationPlan.create(slots, SorterStore.get().rules);
    }

    boolean needsRecovery() {
        if (SorterStore.get().unpackStation == null) {
            return false;
        }
        BlockPos station = SorterStore.blockPos(SorterStore.get().unpackStation).above();
        return mc.level.getBlockState(station).getBlock() instanceof ShulkerBoxBlock;
    }

    void start(PurificationPlan plan, int slot, int delay) {
        startJob(plan, null, slot, delay);
    }

    void startFilling(PackingPlan plan, int slot, int delay) {
        startJob(new PurificationPlan(plan.category(), List.of()), plan, slot, delay);
    }

    private void startJob(PurificationPlan plan, PackingPlan fillingPlan, int slot, int delay) {
        this.fillingPlan = fillingPlan;
        selectedSlot = mc.player.getInventory().getSelectedSlot();
        expectedFillContents = null;
        contentsSyncId = -1;
        completedShulker = ItemStack.EMPTY;
        this.plan = plan;
        this.slot = slot;
        timer = delay;
        pos = SorterStore.blockPos(SorterStore.get().unpackStation).above();
        placed = mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock;
        if (placed) {
            owner.warning("Recovering the shulker left at %s.", pos.toShortString());
        }
        placementSent = false;
        placeTicks = 0;
        failed = placed && plan != null;
        afterGoto = placed ? State.CLOSE : State.PLACE;
        contentsChecked = false;
        pauseReason = null;
        pauseStarted = 0;
        clearSince = 0;
        jobTicks = 0;
        index = 0;
        extracted.clear();
        emptyBeforeBreak.clear();
        inventory.resetClicks();
        enter(State.GOTO);
        walkToStation();
    }

    Result tick() {
        if (state == State.BREAK && !(mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock)) {
            enter(State.PICKUP);
            pauseReason = null;
            pauseStarted = 0;
            clearSince = 0;
        }
        if (pauseReason != null && System.nanoTime() - pauseStarted >= SorterSafety.PAUSE_LIMIT_NANOS) {
            return stop("Pause exceeded two minutes: " + pauseReason);
        }
        if (state == State.PLACE || state == State.BREAK) {
            String reason = safety.waitingReason(owner.ignoreFriends());
            long now = System.nanoTime();
            if (reason != null) {
                if (pauseReason == null) {
                    pauseStarted = now;
                    owner.stopPathing();
                    if (state == State.BREAK) {
                        mc.gameMode.stopDestroyBlock();
                    }
                }
                pauseReason = reason;
                clearSince = 0;
                return Result.RUNNING;
            }
            if (pauseReason != null) {
                if (clearSince == 0) {
                    clearSince = now;
                }
                if (now - clearSince < SorterSafety.RESUME_DELAY_NANOS) {
                    return Result.RUNNING;
                }
                pauseReason = null;
                pauseStarted = 0;
                clearSince = 0;
            }
        }
        ticks++;
        jobTicks++;
        if (state == State.PLACE) {
            placeTicks++;
        }
        if (!placed && mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock) {
            placed = true;
        }
        if (jobTicks > globalLimit()) {
            return stop("Job deadline reached");
        }
        if ((state == State.PLACE ? placeTicks : ticks) > stateLimit()) {
            if (state == State.BREAK || state == State.PICKUP || state == State.CLOSE) {
                return stop("Recovery deadline reached");
            }
            if (!placed) {
                if (state == State.GOTO) {
                    return stationFailure("Station could not be reached");
                }
                if (state == State.PLACE && mc.player.getInventory().getItem(slot).isEmpty()) {
                    return stop("Placement was not confirmed");
                }
                if (!validStation(pos.below())) {
                    return stationFailure("Station obstructed");
                }
                return fail("Station deadline reached");
            }
            recover("Station deadline reached");
        }
        if ((state == State.PLACE || state == State.OPEN || state == State.BREAK)
            && (!owner.inReach(pos) || state == State.PLACE && !owner.inReach(pos.below()))) {
            if (state == State.BREAK) {
                mc.gameMode.stopDestroyBlock();
            }
            afterGoto = state;
            enter(State.GOTO);
            timer = 0;
            walkToStation();
            return Result.RUNNING;
        }
        if (timer > 0) {
            timer--;
            return Result.RUNNING;
        }
        switch (state) {
            case GOTO -> {
                BlockPos standing = standingPosition(pos);
                if (!placed && standing == null) {
                    return stationFailure("Station has no accessible side");
                }
                if ((placed || mc.player.blockPosition().equals(standing))
                    && owner.inReach(pos) && owner.inReach(pos.below())
                    && !mc.player.getBoundingBox().intersects(new AABB(pos))) {
                    owner.stopPathing();
                    enter(afterGoto);
                } else if (ticks % 40 == 0) {
                    walkToStation();
                }
            }
            case PLACE -> {
                if (mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock) {
                    placed = true;
                    enter(State.OPEN);
                    timer = owner.actionDelay();
                } else if (placementSent) {
                    if (sourceReturned()) {
                        return finishReturnedSource();
                    }
                } else if (ticks == 1) {
                    if (nearestDrop() != null) {
                        return stop("Uncollected shulker near the station");
                    }
                    ItemStack stack = mc.player.getInventory().getItem(slot);
                    if (!validStation(pos.below())) {
                        return stationFailure("Station obstructed; keeping normal routing");
                    }
                    if (!ShulkerSorter.isShulker(stack) || !matchesSource(stack)) {
                        return fail("Source changed; keeping normal routing");
                    }
                    mc.player.getInventory().setSelectedSlot(slot);
                    Vec3 hit = Vec3.atCenterOf(pos.below()).add(0, 0.5, 0);
                    rotate(hit, true);
                    Input previous = mc.player.input.keyPresses;
                    Input sneaking = new Input(previous.forward(), previous.backward(), previous.left(),
                        previous.right(), previous.jump(), true, previous.sprint());
                    mc.player.input.keyPresses = sneaking;
                    mc.player.connection.send(new ServerboundPlayerInputPacket(sneaking));
                    try {
                        placementSent = true;
                        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(hit, Direction.UP, pos.below(), false));
                    } finally {
                        mc.player.input.keyPresses = previous;
                        mc.player.connection.send(new ServerboundPlayerInputPacket(previous));
                    }
                }
            }
            case OPEN -> {
                if (mc.player.containerMenu instanceof ShulkerBoxMenu) {
                    inventory.resetClicks();
                    enter(State.TRANSFER);
                    timer = owner.actionDelay();
                } else if ((ticks - owner.actionDelay() - 1) % owner.openTimeout() == 0) {
                    if (!owner.interact(pos, ContainerType.SHULKER)) {
                        if (sourceReturned()) {
                            return finishReturnedSource();
                        }
                        recover("Station shulker disappeared");
                    }
                }
            }
            case TRANSFER -> transfer();
            case CLOSE -> {
                if (!mc.player.containerMenu.getCarried().isEmpty()) {
                    if (!(mc.player.containerMenu instanceof ShulkerBoxMenu handler)) {
                        return stop("Cursor could not be recovered");
                    }
                    inventory.emptyCursor(handler);
                    timer = owner.clickDelay();
                } else if (mc.player.containerMenu != mc.player.inventoryMenu) {
                    mc.player.closeContainer();
                    timer = owner.actionDelay();
                } else {
                    if (!(mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock) && sourceReturned()) {
                        return finishReturnedSource();
                    }
                    emptyBeforeBreak.clear();
                    for (int i = 0; i < 36; i++) {
                        if (mc.player.getInventory().getItem(i).isEmpty()) {
                            emptyBeforeBreak.add(i);
                        }
                    }
                    if (emptyBeforeBreak.isEmpty()) {
                        return stop("No room to collect the shulker");
                    }
                    BlockState block = mc.level.getBlockState(pos);
                    int best = -1;
                    float speed = 1;
                    for (int i = 0; i < 9; i++) {
                        ItemStack stack = mc.player.getInventory().getItem(i);
                        if (stack.isDamageableItem() && stack.getMaxDamage() - stack.getDamageValue() < 10) {
                            continue;
                        }
                        float candidate = stack.getDestroySpeed(block);
                        if (candidate > speed) {
                            speed = candidate;
                            best = i;
                        } else if (best < 0 && !stack.isDamageableItem()) {
                            best = i;
                        }
                    }
                    if (best < 0) {
                        return stop("No safe tool or hand slot to break the shulker");
                    }
                    mc.player.getInventory().setSelectedSlot(best);
                    enter(State.BREAK);
                }
            }
            case BREAK -> {
                rotate(Vec3.atCenterOf(pos), ticks == 1);
                if (ticks == 1) {
                    mc.gameMode.startDestroyBlock(pos, Direction.UP);
                } else {
                    mc.gameMode.continueDestroyBlock(pos, Direction.UP);
                }
                HandSwing.attack(mc.player, InteractionHand.MAIN_HAND);
            }
            case PICKUP -> {
                if (mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock) {
                    recover("Server restored the shulker block");
                    break;
                }
                if (sourceReturned()) {
                    return finishReturnedSource();
                }
                for (int i : emptyBeforeBreak) {
                    ItemStack stack = mc.player.getInventory().getItem(i);
                    if (!ShulkerSorter.isShulker(stack)) {
                        continue;
                    }
                    inventory.acceptRecovered(i);
                    owner.stopPathing();
                    if (SorterShulkers.classify(stack, SorterStore.get().rules, owner.purity.get()).isMixed()) {
                        owner.warning("Recovered shulker is still mixed; using normal routing.");
                    }
                    if (!failed) {
                        completedShulker = stack.copy();
                    }
                    restoreSelectedSlot();
                    return failed ? Result.FAILURE : Result.DONE;
                }
                if (ticks >= 10 && ticks % 20 == 10) {
                    ItemEntity nearest = nearestDrop();
                    if (nearest != null) {
                        walk(nearest.blockPosition());
                    }
                }
            }
        }
        return owner.isActive() ? Result.RUNNING : Result.STOP;
    }

    private boolean sourceReturned() {
        if (slot < 0 || plan == null) {
            return false;
        }
        ItemStack stack = mc.player.getInventory().getItem(slot);
        return ShulkerSorter.isShulker(stack) && matchesSource(stack);
    }

    private Result finishReturnedSource() {
        inventory.acceptRecovered(slot);
        return fail(isFilling() ? "Shulker returned unchanged; no packing progress"
            : "Placement cancelled; shulker returned to inventory, using normal routing");
    }

    void receiveContents(int syncId) {
        contentsSyncId = syncId;
    }

    boolean isFilling() {
        return fillingPlan != null;
    }

    private boolean matchesSource(ItemStack stack) {
        return fillingPlan == null ? plan.equals(plan(stack)) : fillingPlan.matches(stack);
    }

    private void transfer() {
        if (!(mc.player.containerMenu instanceof ShulkerBoxMenu handler)) {
            recover("Station screen closed");
            return;
        }
        if (!contentsChecked) {
            if (contentsSyncId != handler.containerId) {
                return;
            }
            List<ItemStack> contents = PackingPlan.contents(handler);
            contentsChecked = true;
            if (fillingPlan == null ? !plan.equals(plan(contents)) : !fillingPlan.matches(contents)) {
                recover("Source contents changed");
                return;
            }
        }
        if (isFilling()) {
            fill(handler);
        } else {
            extract(handler);
        }
    }

    private void extract(ShulkerBoxMenu handler) {
        for (Map.Entry<Integer, ItemStack> entry : extracted.entrySet()) {
            if (!ItemStack.matches(entry.getValue(), handler.getSlot(entry.getKey()).getItem())) {
                recover("Server undid extraction clicks");
                return;
            }
        }
        for (int i = 0; i < index; i++) {
            if (!handler.getSlot(plan.extractionSlots().get(i)).getItem().isEmpty()) {
                recover("Server restored extracted contents");
                return;
            }
        }
        int before = inventory.openingClicks;
        for (int clicks = 0; clicks < owner.clicksPerTick(); clicks++) {
            if (inventory.openingClicks >= SorterInventory.clickLimit(handler)) {
                recover("Too many extraction clicks");
                break;
            }
            if (!handler.getCarried().isEmpty()) {
                int destination = inventory.firstEmptyCargoSlot(handler);
                if (destination == -1) {
                    recover("Cargo space changed");
                    break;
                }
                ItemStack stack = handler.getCarried().copy();
                if (!inventory.emptyCursor(handler)) {
                    break;
                }
                extracted.put(destination, stack);
            } else if (index == plan.requiredCargoSlots()) {
                enter(State.CLOSE);
                break;
            } else {
                int source = plan.extractionSlots().get(index);
                if (handler.getSlot(source).getItem().isEmpty()) {
                    index++;
                    clicks--;
                    continue;
                }
                inventory.cursorSourceSlot = source;
                mc.gameMode.handleContainerInput(handler.containerId, source, 0, ContainerInput.PICKUP, mc.player);
                inventory.openingClicks++;
            }
        }
        if (inventory.openingClicks > before) {
            timer = owner.clickDelay();
        }
    }

    private void fill(ShulkerBoxMenu handler) {
        List<ItemStack> contents = PackingPlan.contents(handler);
        if (!fillingPlan.accepts(contents)
            || expectedFillContents != null && !PackingPlan.equal(expectedFillContents, contents)) {
            recover("Server changed packed contents");
            return;
        }
        for (Map.Entry<Integer, ItemStack> entry : extracted.entrySet()) {
            if (!ItemStack.matches(entry.getValue(), handler.getSlot(entry.getKey()).getItem())) {
                recover("Server undid filling clicks");
                return;
            }
        }
        int before = inventory.openingClicks;
        for (int clicks = 0; clicks < owner.clicksPerTick(); clicks++) {
            if (inventory.openingClicks >= SorterInventory.clickLimit(handler)) {
                recover("Too many filling clicks");
                break;
            }
            if (!handler.getCarried().isEmpty()) {
                if (!inventory.emptyCursor(handler)) {
                    recover("Filling cursor could not be recovered");
                    break;
                }
                continue;
            }
            int source = -1;
            contents = PackingPlan.contents(handler);
            for (int inv = 0; inv < 36; inv++) {
                ItemStack stack = mc.player.getInventory().getItem(inv);
                if (inv != inventory.reservedSlot && inventory.isCargoSlot(inv)
                    && PackingPlan.loose(stack, fillingPlan.category()) && PackingPlan.capacity(contents, stack) > 0) {
                    source = SorterInventory.handlerSlotOf(27, inv);
                    break;
                }
            }
            if (source == -1) {
                enter(State.CLOSE);
                break;
            }
            ItemStack previous = handler.getSlot(source).getItem().copy();
            mc.gameMode.handleContainerInput(handler.containerId, source, 0, ContainerInput.QUICK_MOVE, mc.player);
            inventory.openingClicks++;
            ItemStack after = handler.getSlot(source).getItem();
            expectedFillContents = PackingPlan.contents(handler);
            extracted.put(source, after.copy());
            if (ItemStack.matches(previous, after)) {
                enter(State.CLOSE);
                break;
            }
        }
        if (inventory.openingClicks > before) {
            timer = owner.clickDelay();
        }
    }

    private int stateLimit() {
        return switch (state) {
            case GOTO -> owner.pathTimeout() * 20;
            case PLACE -> 60;
            case OPEN -> owner.openTimeout() * 3 + owner.actionDelay();
            case TRANSFER, CLOSE -> 126 * (owner.clickDelay() + 1) + 2 * owner.actionDelay() + 40;
            case BREAK -> 200;
            case PICKUP -> 200;
        };
    }

    private int globalLimit() {
        return owner.pathTimeout() * 20 + 252 * (owner.clickDelay() + 1)
            + 3 * owner.openTimeout() + 5 * owner.actionDelay() + 600;
    }

    private void enter(State state) {
        this.state = state;
        ticks = 0;
    }

    private void walkToStation() {
        BlockPos standing = standingPosition(pos);
        if (standing != null) {
            walk(standing);
        }
    }

    private ItemEntity nearestDrop() {
        ItemEntity nearest = null;
        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4),
            entity -> ShulkerSorter.isShulker(entity.getItem()))) {
            if (nearest == null
                || item.distanceToSqr(Vec3.atCenterOf(pos)) < nearest.distanceToSqr(Vec3.atCenterOf(pos))) {
                nearest = item;
            }
        }
        return nearest;
    }

    private void walk(BlockPos target) {
        owner.pathTo(new GoalBlock(target));
    }

    private void recover(String reason) {
        owner.warning("%s at %s; recovering the shulker.", reason, pos.toShortString());
        failed = true;
        enter(State.CLOSE);
    }

    private Result stationFailure(String reason) {
        owner.disablePurification(reason + " at " + pos.toShortString());
        owner.stopPathing();
        restoreSelectedSlot();
        return Result.FAILURE;
    }

    private Result fail(String reason) {
        owner.warning("%s at %s.", reason, pos.toShortString());
        owner.stopPathing();
        restoreSelectedSlot();
        return Result.FAILURE;
    }

    private Result stop(String reason) {
        owner.blockingWarning("%s; sorter stopped. Recover the shulker at %s.", reason, pos.toShortString());
        owner.stopPathing();
        restoreSelectedSlot();
        return Result.STOP;
    }

    void restoreSelectedSlot() {
        if (selectedSlot >= 0 && mc.player != null) {
            mc.player.getInventory().setSelectedSlot(selectedSlot);
        }
        selectedSlot = -1;
    }

    ItemStack completedShulker() {
        return completedShulker;
    }

    BlockPos position() {
        return pos;
    }

    String pauseReason() {
        return pauseReason;
    }

    String hudState() {
        return switch (state) {
            case GOTO -> "Station: walking";
            case PLACE -> "Station: placing";
            case OPEN -> "Station: opening";
            case TRANSFER -> isFilling() ? "Station: filling" : "Station: extracting";
            case CLOSE -> "Station: closing";
            case BREAK -> "Station: breaking";
            case PICKUP -> "Station: collecting";
        };
    }

    String statusLine() {
        if (pauseReason != null) {
            return (isFilling() ? "PACK PAUSED: " : "PURIFY PAUSED: ") + pauseReason + " @ " + pos.toShortString();
        }
        return (isFilling() ? "PACK " : "PURIFY ") + state + " @ " + pos.toShortString();
    }

    private void rotate(Vec3 hit, boolean sendPacket) {
        float yaw = RotationUtils.getYaw(hit);
        float pitch = RotationUtils.getPitch(hit);
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        if (sendPacket) {
            mc.player.connection.send(new Rot(yaw, pitch,
                mc.player.onGround(), mc.player.horizontalCollision));
        }
    }
}
