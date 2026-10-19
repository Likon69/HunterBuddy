package com.hunterbuddy.behavior.hunter;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.InventoryLayout;
import com.hunterbuddy.behavior.mc.InventoryTransaction;
import com.hunterbuddy.behavior.mc.TemporaryEquipment;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.BlockPos;

public final class HunterRegear {
    static final int MAX_FAILURES = 3;
    static final int MAX_SITES = 5;
    private static final String JOURNAL = "regear";
    private static final String SHULKER = "regear-shulker";
    final HunterRoute route;
    final HunterRegearNeeds needs;
    final HunterRegearChest service = new HunterRegearChest("service");
    final HunterRegearChest spare = new HunterRegearChest("spare");
    final Set<BlockPos> excludedSites = new HashSet<>();
    TemporaryEquipment shulker;
    BlockPos shulkerPos;
    BlockPos walkTarget;
    String impossible;
    String shortage;
    String failure;
    String requestReason;
    private String dimension;
    private long now;
    private long retryAt;
    int failures;
    boolean started;
    boolean done;
    boolean suppliesTaken;
    boolean stored;
    boolean toolHeld;
    boolean obsidianExhausted;

    HunterRegear(HunterRoute route) {
        this.route = route;
        needs = new HunterRegearNeeds(route);
    }

    static boolean breakPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.isIn(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamage() > 10
            && !InventoryLayout.silkPickaxe(stack) && stack.isSuitableFor(Blocks.ENDER_CHEST.getDefaultState());
    }

    boolean wanted() { return route.regearRequested || needs.triggered(); }
    boolean incomplete() { return started && !done && service.pos != null; }
    boolean needed() { return paused() ? standing() : wanted() || cleanupNeeded(); }
    boolean paused() { return now < retryAt; }
    boolean sitesLeft() { return excludedSites.size() < MAX_SITES; }
    boolean standing() { return incomplete() && (service.placed || spare.placed) || shulkerStanding(); }
    boolean finished() { return done || failure != null; }
    boolean done() { return done; }
    boolean spareChestAvailable() { return needs.enderChests() > needs.enderChestFloor(); }
    boolean impossible() { return impossibleReason() != null; }
    boolean suppliesTaken() { return suppliesTaken || hasShortage() && shulker != null; }
    boolean noSupplyShulker() { return shulker == null && (hasShortage() || stored); }
    boolean hasShortage() { return shortage != null; }
    boolean shulkerStored() { return stored || noSupplyShulker(); }
    boolean shulkerRecovered() { return shulker != null && shulker.pickedUpConfirmed(); }
    boolean serviceChestBroken() { return service.broken(route.world); }
    boolean serviceChestPlaced() { return service.placed && service.present(route.world); }
    boolean serviceChestOpen() { return service.pos != null && route.outputs.inventory().at(service.pos); }
    boolean shulkerOpen() { return shulker != null && route.outputs.inventory().at(shulker.pos()); }
    boolean onSafeFloor() { return HunterRegearSite.find(route.world) != null; }
    boolean cleanupNeeded() { return incomplete() || shulkerStanding(); }
    BlockPos site() { return service.pos == null ? shulkerPos : service.pos; }
    boolean inCurrentDimension() { return dimension != null && dimension.equals(route.world.identity().dimensionKey()); }

    boolean shulkerStanding() {
        return shulker != null && (shulker.tracked() || shulker.placementRequested() && shulkerBlockPresent());
    }

    boolean shulkerPlaced() { return shulkerStanding() && shulkerBlockPresent(); }

    boolean shulkerBlockPresent() {
        return route.world.loaded(shulker.pos()) && shulker.signature().matchesBlock(route.world.state(shulker.pos()));
    }

    boolean shulkerInInventory() {
        return shulker != null && route.world.countMatching(shulker.signature()::matches) > 0;
    }

    boolean breakPickaxeAvailable() { return route.world.countMatching(HunterRegear::breakPickaxe) > 0; }

    boolean spareConversionDue() {
        return !hasShortage() && (spare.running || (service.confirmed && (route.settings.portalCheck() || route.crossingRefused)
            && route.world.count(Items.OBSIDIAN) < needs.obsidianTarget()
            && needs.enderChests() > needs.enderChestFloor() + 1 && breakPickaxeAvailable()));
    }

    String impossibleReason() {
        if (impossible != null) return impossible;
        if (service.placed || service.present(route.world)) return null;
        if (!spareChestAvailable()) return "no spare ender chest";
        if (!breakPickaxeAvailable()) return "no pickaxe without silk touch";
        if (route.world.client().player.isGliding() && route.noChestplate()) return "no chestplate";
        if (needs.freeSlots() < HunterRegearNeeds.reservedSlots(route.world.count(Items.OBSIDIAN))) return "no free inventory slot";
        return null;
    }

    String step() {
        if (failure != null) return "failed " + failures + "/" + MAX_FAILURES + ": " + failure;
        if (!started) return route.regearRequested ? "requested" : "idle";
        if (done) return "done";
        if (awayFromSite()) return "RETURN_SITE";
        if (impossible()) return "EXHAUSTED: " + impossibleReason();
        if (spareConversionDue()) return "SPARE";
        if (serviceChestBroken()) return "COLLECT";
        if (shulkerStored()) return "BREAK";
        if (!route.world.client().player.isGliding() && awayFromContainer()) return "WALK_TO_SITE";
        if (shulkerRecovered()) return "STORE";
        if (suppliesTaken()) return "RECOVER";
        if (shulkerOpen()) return "TAKE";
        if (shulkerPlaced()) return "OPEN_SHULKER";
        if (shulkerInInventory()) return "PLACE_SHULKER";
        if (serviceChestOpen()) return "TAKE_SHULKER";
        if (serviceChestPlaced()) return "OPEN_SERVICE";
        return onSafeFloor() ? "PLACE_SERVICE" : "LAND";
    }

    boolean awayFromContainer() {
        return service.pos != null && service.pos.getSquaredDistance(route.world.feet()) > 16;
    }

    boolean near(BlockPos pos) {
        return pos.getSquaredDistance(route.world.feet()) <= 9;
    }

    void begin() {
        if (done) clearProgress();
        dimension = route.world.identity().dimensionKey();
        done = false;
        failure = null;
        impossible = null;
        started = true;
        route.runtime.log("REGEAR_START needs=" + needs.triggerSummary() + " requested=" + (route.regearRequested ? Objects.toString(requestReason, "unknown") : "none"));
    }

    void tick(long tick) {
        now = tick;
    }

    void complete(TickContext ctx) {
        excludedSites.clear();
        done = true;
        failures = 0;
        route.regearRequested = false;
        obsidianExhausted = route.world.count(Items.OBSIDIAN) < needs.obsidianTarget();
        if (route.crossingRefused) {
            String refusal = HunterPortalMaterials.refusal(route);
            route.crossingRefused = refusal != null;
            route.crossingRefusal = refusal;
        }
        route.runtime.log("REGEAR_DONE obsidian=" + route.world.count(Items.OBSIDIAN) + " enderChests=" + needs.enderChests());
        save(ctx, "done");
    }

    void fail(TickContext ctx, String reason) {
        releaseTool();
        excludedSites.clear();
        if (impossible != null || failure != null) return;
        failure = reason;
        failures++;
        retryAt = ctx.tick() + route.settings.integer("regear-retry-seconds") * 20L;
        route.runtime.log("REGEAR_FAILED count=" + failures + "/" + MAX_FAILURES + " reason=" + reason);
        if (failures >= MAX_FAILURES) route.end = new HunterRouteEnd(HunterRouteEnd.Kind.NO_RESOURCES, "regear failed: " + reason);
        save(ctx, "failed");
    }

    void request(TickContext ctx, String reason) {
        route.regearRequested = true;
        requestReason = reason;
        route.runtime.log("REGEAR_REQUESTED reason=" + reason);
        save(ctx, "requested");
    }

    void refreshSupplies(TickContext ctx) {
        if (obsidianExhausted && route.world.count(Items.OBSIDIAN) >= needs.obsidianTarget()) {
            obsidianExhausted = false;
            save(ctx, "obsidian-restored");
        }
        if (route.crossingRefused && HunterPortalMaterials.refusal(route) == null) {
            route.crossingRefused = false;
            route.crossingRefusal = null;
        }
    }

    void holdTool(BlockPos pos, int slot) {
        route.outputs.mining().trackTemporaryBlock(pos);
        route.outputs.mining().holdTool(pos, slot);
        toolHeld = true;
    }

    void releaseTool() {
        if (!toolHeld) return;
        route.outputs.mining().releaseTool();
        toolHeld = false;
    }

    void noteShulkerTaken(TickContext ctx) {
        shulker.milestone(ctx, "transferred-from-ender-chest");
        save(ctx, "shulker-taken");
    }

    void noteShulkerContents(TickContext ctx) {
        shulker.contents(ctx, route.outputs.inventory());
        save(ctx, "shulker-contents");
    }

    void noteStored(TickContext ctx) {
        stored = true;
        save(ctx, "shulker-stored");
    }

    InventoryTransaction takeShulkerTransaction() {
        requireShulker();
        return route.outputs.inventory().takeShulker(shulker.signature());
    }

    InventoryTransaction storeShulkerTransaction() {
        requireShulker();
        return route.outputs.inventory().storeShulker(shulker.signature());
    }

    void save(TickContext ctx, String event) {
        route.journal.equipment(ctx, JOURNAL, json().toString());
        route.journal.milestone(ctx, "regear " + event);
    }

    void restore(TickContext ctx) {
        String saved = route.journal.equipment(ctx, JOURNAL);
        if (saved.isEmpty()) return;
        try {
            JsonObject state = JsonParser.parseString(saved).getAsJsonObject();
            dimension = state.get("dimension").getAsString();
            if (!inCurrentDimension()) {
                route.runtime.log("REGEAR_STATE_DROPPED reason=dimension changed");
                reset();
                return;
            }
            started = state.get("started").getAsBoolean();
            done = state.get("done").getAsBoolean();
            route.regearRequested = state.get("requested").getAsBoolean();
            suppliesTaken = state.get("suppliesTaken").getAsBoolean();
            stored = state.get("stored").getAsBoolean();
            requestReason = state.has("requestReason") ? state.get("requestReason").getAsString() : null;
            obsidianExhausted = state.has("obsidianExhausted") && state.get("obsidianExhausted").getAsBoolean();
            shortage = state.has("shortage") ? state.get("shortage").getAsString() : null;
            shulkerPos = state.has("shulkerPos") ? HunterRegearChest.position(state.getAsJsonObject("shulkerPos")) : null;
            service.read(state.getAsJsonObject("service"));
            spare.read(state.getAsJsonObject("spare"));
            if (state.get("shulkerChosen").getAsBoolean()) {
                shulker = new TemporaryEquipment(SHULKER, shulkerPos, false, route.world, route.journal);
                shulker.restore(ctx);
                shulker.signature();
            }
            route.runtime.log("REGEAR_STATE_RESTORED started=" + started + " done=" + done + " failures=" + failures
                + " service=" + (service.pos == null ? "none" : service.pos.toShortString()) + " shulker=" + (shulker != null));
        } catch (RuntimeException ex) {
            route.runtime.log("REGEAR_STATE_UNREADABLE reason=" + ex.getMessage());
            reset();
        }
    }

    boolean awayFromSite() {
        if (!cleanupNeeded()) return false;
        BlockPos feet = route.world.feet();
        return service.pos != null && service.pos.getSquaredDistance(feet) > 1024
            || shulkerPos != null && shulkerPos.getSquaredDistance(feet) > 1024;
    }

    private void requireShulker() {
        if (shulker == null) throw new IllegalStateException("no supply shulker chosen");
    }

    private void clearProgress() {
        dimension = null;
        service.clear();
        spare.clear();
        shulker = null;
        shulkerPos = null;
        walkTarget = null;
        shortage = null;
        suppliesTaken = false;
        stored = false;
        started = false;
    }

    private void reset() {
        clearProgress();
        done = false;
        failures = 0;
        failure = null;
        impossible = null;
        requestReason = null;
        route.regearRequested = false;
        obsidianExhausted = false;
    }

    private JsonObject json() {
        JsonObject state = new JsonObject();
        state.addProperty("dimension", dimension == null ? route.world.identity().dimensionKey() : dimension);
        state.addProperty("started", started);
        state.addProperty("done", done);
        state.addProperty("requested", route.regearRequested);
        if (requestReason != null) state.addProperty("requestReason", requestReason);
        state.addProperty("suppliesTaken", suppliesTaken);
        state.addProperty("stored", stored);
        state.addProperty("obsidianExhausted", obsidianExhausted);
        if (shortage != null) state.addProperty("shortage", shortage);
        state.addProperty("shulkerChosen", shulker != null);
        if (shulkerPos != null) state.add("shulkerPos", HunterRegearChest.position(shulkerPos));
        state.add("service", service.json());
        state.add("spare", spare.json());
        return state;
    }
}
