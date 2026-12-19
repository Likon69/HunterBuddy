package com.hunterbuddy.behavior.mc.flight;

import baritone.api.utils.input.Input;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Outputs;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.modules.regear.util.ElytraTakeoff;
import com.hunterbuddy.modules.regear.util.Utils;
import com.hunterbuddy.util.Rockets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntSupplier;
import meteordevelopment.meteorclient.events.entity.player.InteractItemEvent;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class FlightBridge {
    private final WorldReader world;
    private final ConsumablePolicy consumables;
    private final Outputs outputs;
    private final BaritoneBridge baritone;
    private final Function<TickContext, FlightKnowledge> knowledge;
    private final ElytraTakeoff takeoff = new ElytraTakeoff();
    private Lease lease;
    private Stage stage = Stage.IDLE;
    private String failure;
    private long preAt = -1;
    private long postAt = -1;
    private boolean waterJump;
    private String pilot;
    private final Map<String, Integer> landings = new HashMap<>();

    public FlightBridge(WorldReader world, ConsumablePolicy consumables, Outputs outputs, BaritoneBridge baritone,
                        Function<TickContext, FlightKnowledge> knowledge) {
        this.world = world; this.consumables = consumables; this.outputs = outputs; this.baritone = baritone;
        this.knowledge = Objects.requireNonNull(knowledge);
    }

    public FlightKnowledge knowledge(TickContext ctx) {
        return knowledge.apply(ctx);
    }

    public void require(TickContext ctx, Resource... resources) {
        for (Resource resource : resources) if (ctx.leases().holder(resource).filter(holder -> holder.state() == LeaseState.GRANTED
            && holder.owner().equals(ctx.owner())).isEmpty()) {
            throw new IllegalStateException("flight action without " + resource + " lease");
        }
    }

    public void start(TickContext ctx, int slot) {
        require(ctx, Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.ROCKETS);
        if (!canTakeoff(slot)) throw new IllegalStateException("usable elytra and reserved plain rockets required");
        if (takeoff.isActive()) throw new IllegalStateException("takeoff already active");
        lease = ctx.leases().holder(Resource.ROCKETS).orElseThrow();
        stage = Stage.ACTIVE;
        failure = null;
        takeoff.start(slot, new ElytraTakeoff.Listener() {
            @Override
            public void onTakeoffSuccess(double speedBps) { stage = Stage.SUCCEEDED; }
            @Override
            public void onTakeoffFailed(String reason) { failure = reason; stage = Stage.FAILED; }
        });
    }

    public boolean rocketAvailable() {
        return consumables.rocket();
    }

    public FailureCode rocketRefusal(int slot) {
        if (!world.available() || !world.client().player.isFallFlying()) return FailureCode.NOT_CONFIRMED;
        FailureCode supply = supplyRefusal(world.countMatching(Rockets::isPlain) > 0);
        if (supply != null) return supply;
        return landing() || !world.matchesSlot(slot, Rockets::isPlain) ? FailureCode.REFUSED : null;
    }

    private FailureCode supplyRefusal(boolean rocketsPresent) {
        if (!rocketsPresent) return FailureCode.MISSING_ITEM;
        return consumables.rocket() ? null : FailureCode.BUDGET;
    }

    public boolean canTakeoff(int slot) {
        return world.elytraEquipped() && world.matchesSlot(slot, Rockets::isPlain) && consumables.rocket();
    }

    public void pre(TickContext ctx) {
        if (stage != Stage.ACTIVE || preAt == ctx.tick()) return;
        require(ctx, Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.ROCKETS);
        preAt = ctx.tick();
        takeoff.tickPre();
    }

    public void post(TickContext ctx) {
        if (stage != Stage.ACTIVE || preAt != ctx.tick() || postAt == ctx.tick()) return;
        require(ctx, Resource.MOVEMENT, Resource.LOOK, Resource.SLOT, Resource.ROCKETS);
        postAt = ctx.tick();
        takeoff.tickPost();
    }

    public void jump(TickContext ctx, boolean pressed) {
        require(ctx, Resource.MOVEMENT, Resource.LOOK);
        waterJump = pressed;
        if (pressed) Utils.holdJump(world.client()); else Utils.releaseJump(world.client());
    }

    public FailureCode swappedRocketRefusal() {
        if (!world.available()) return FailureCode.REFUSED;
        FailureCode supply = supplyRefusal(world.findSlot(Rockets::isPlain) >= 0);
        if (supply != null) return supply;
        return landing() ? FailureCode.REFUSED : null;
    }

    public boolean rocketBySlotSwap(TickContext ctx) {
        require(ctx, Resource.INTERACT);
        if (ctx.landing() || swappedRocketRefusal() != null || !world.client().player.isFallFlying()) return false;
        int held = world.client().player.getInventory().getSelectedSlot();
        int rockets = world.findSlot(Rockets::isPlain);
        if (rockets != held && !InvUtils.swap(rockets, false)) return false;
        boolean accepted = world.client().gameMode.useItem(world.client().player, InteractionHand.MAIN_HAND).consumesAction();
        if (rockets != held) InvUtils.swap(held, false);
        return accepted;
    }

    public boolean rocket(TickContext ctx, int slot) {
        require(ctx, Resource.SLOT, Resource.ROCKETS, Resource.INTERACT);
        if (ctx.landing() || landing()) return false;
        if (!world.available() || !world.client().player.isFallFlying() || !world.matchesSlot(slot, Rockets::isPlain) || !consumables.rocket()) return false;
        return world.client().gameMode.useItem(world.client().player, InteractionHand.MAIN_HAND).consumesAction();
    }

    public void cancel() {
        FlightEvents.note("flight-bridge-cancel");
        if (takeoff.isActive()) takeoff.cancel();
        if (waterJump) Utils.releaseJump(world.client());
        waterJump = false;
        lease = null;
        stage = Stage.IDLE;
    }

    public void release(Lease candidate) { if (candidate == lease) cancel(); }
    public void endJump() { if (waterJump) Utils.releaseJump(world.client()); waterJump = false; }
    public boolean jumpPressed() { return baritone.inputs().map(input -> input.isInputForcedDown(Input.JUMP)).orElse(false); }

    public boolean ownsMovement() { return takeoff.isActive() || waterJump; }
    public boolean succeeded() { return stage == Stage.SUCCEEDED; }
    public boolean running() { return stage == Stage.ACTIVE; }
    public String failure() { return stage == Stage.FAILED ? failure : null; }

    public void claim(String owner, IntSupplier reserve) {
        if (pilot != null) {
            throw new IllegalStateException("another subtree already owns flight");
        }
        consumables.claimFlight(owner, reserve);
        pilot = owner;
    }

    public void releasePilot(String owner) {
        if (!Objects.equals(pilot, owner)) return;
        pilot = null;
        consumables.releaseFlight(owner);
    }

    public boolean claimed() { return pilot != null; }

    public boolean ownsPilot(String owner) { return Objects.equals(pilot, owner); }

    public void stopPilots() {
        if (pilot != null) releasePilot(pilot);
        landings.clear();
    }

    public int minimumRockets() { return consumables.minimumRockets(); }

    public void enterLanding(String owner) {
        landings.merge(owner, 1, Integer::sum);
    }

    public void leaveLanding(String owner) {
        landings.computeIfPresent(owner, (key, depth) -> depth == 1 ? null : depth - 1);
    }

    public boolean landing() { return !landings.isEmpty(); }

    @EventHandler(priority = EventPriority.LOWEST)
    private void interact(InteractItemEvent event) {
        if (!world.available() || !world.client().player.getItemInHand(event.hand).is(Items.FIREWORK_ROCKET)) return;
        if (landing() || claimed() && !consumables.rocket()) {
            event.toReturn = InteractionResult.FAIL;
            return;
        }
        if (world.legacyRegear()) return;
        boolean owned = claimed() || landing() || outputs.ownElytra() || stage == Stage.ACTIVE;
        if (owned && (!Rockets.isPlain(world.client().player.getItemInHand(event.hand)) || !consumables.rocket() || outputs.landingFlight()
            || landing() || stage == Stage.ACTIVE && (lease == null || lease.state() != LeaseState.GRANTED))) {
            event.toReturn = InteractionResult.FAIL;
        }
    }

    private enum Stage { IDLE, ACTIVE, SUCCEEDED, FAILED }
}
