package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

public final class HunterRegearShulker {
    private static final String SHULKER = "regear-shulker";

    private final WorldReader world;
    private final Outputs outputs;
    private final EquipmentJournal journal;
    private final HunterRouteRuntime runtime;
    private final BiConsumer<TickContext, String> save;
    private final HunterRegearRounds rounds = new HunterRegearRounds();
    private TemporaryEquipment shulker;
    private BlockPos position;
    private String shortage;
    private int returns;
    private boolean suppliesTaken;
    private boolean stored;

    HunterRegearShulker(WorldReader world, Outputs outputs, EquipmentJournal journal, HunterRouteRuntime runtime, BiConsumer<TickContext, String> save) {
        this.world = world;
        this.outputs = outputs;
        this.journal = journal;
        this.runtime = runtime;
        this.save = save;
    }

    public TemporaryEquipment shulker() { return shulker; }
    public BlockPos position() { return position; }
    public int returns() { return returns; }
    public boolean stored() { return stored; }
    public String shortage() { return shortage; }
    public HunterRegearRounds rounds() { return rounds; }
    boolean chosen() { return shulker != null; }
    boolean taken() { return suppliesTaken; }

    boolean suppliesTaken() { return suppliesTaken || hasShortage() && shulker != null; }
    boolean none() { return shulker == null && (hasShortage() || stored); }
    boolean hasShortage() { return shortage != null; }
    boolean nextRoundDue() { return stored && !hasShortage() && !rounds.roundsDone(); }
    boolean storedOrNone() { return stored || none(); }
    boolean recovered() { return shulker != null && shulker.pickedUpConfirmed(); }
    boolean open() { return shulker != null && outputs.inventory().at(shulker.pos()); }

    public boolean standing() {
        return shulker != null && (shulker.tracked() || shulker.placementRequested() && blockPresent());
    }

    boolean placed() { return standing() && blockPresent(); }

    public boolean blockPresent() {
        return world.loaded(shulker.pos()) && shulker.signature().matchesBlock(world.state(shulker.pos()));
    }

    public boolean inInventory() {
        return shulker != null && world.countMatching(shulker.signature()::matches) > 0;
    }

    InventoryTransaction takeTransaction() {
        require();
        return outputs.inventory().takeShulker(shulker.signature());
    }

    InventoryTransaction storeTransaction() {
        require();
        return outputs.inventory().storeShulker(shulker.signature());
    }

    void noteTaken(TickContext ctx) {
        shulker.milestone(ctx, "transferred-from-ender-chest");
        save.accept(ctx, "shulker-taken");
    }

    public void noteContents(TickContext ctx) {
        shulker.contents(ctx, outputs.inventory());
        save.accept(ctx, "shulker-contents");
    }

    void noteStored(TickContext ctx) {
        stored = true;
        save.accept(ctx, "shulker-stored");
    }

    public void choose(TemporaryEquipment chosen, HunterSupplyKind kind) {
        shulker = chosen;
        rounds.chooseSupply(kind);
    }

    public void beginNextRound() {
        rounds.advance();
        shulker = null;
        suppliesTaken = false;
        stored = false;
    }

    public void finishRounds(List<ItemStack> contents, List<String> missing, String blocked) {
        rounds.finishChoice();
        if (missing.isEmpty()) {
            rounds.complete();
            stored = true;
        } else {
            shortage = blocked != null ? blocked : contents.stream().anyMatch(ShulkerSignature::isShulker)
                ? "supplies missing: " + String.join(", ", missing) : "no supply shulker";
            runtime.log("REGEAR_SUPPLIES_MISSING " + missing);
        }
    }

    public void confirmSupplies() { suppliesTaken = true; }
    public void locate(BlockPos point) { position = point.toImmutable(); }
    public void confirmTaken() { returns = 0; }
    public void noteNotTaken() { returns++; }
    void resetReturns() { returns = 0; }

    void forget() {
        shulker = null;
        position = null;
        suppliesTaken = false;
        stored = false;
        shortage = null;
    }

    void forgetPositionWithoutShulker() { if (shulker == null) position = null; }

    void clear() {
        shulker = null;
        position = null;
        returns = 0;
        rounds.clear();
        shortage = null;
        suppliesTaken = false;
        stored = false;
    }

    void restore(boolean taken, boolean storedValue, com.google.gson.JsonObject state, String shortageValue, BlockPos positionValue) {
        suppliesTaken = taken;
        stored = storedValue;
        rounds.restore(state);
        shortage = shortageValue;
        position = positionValue;
    }

    void restoreChosen(TickContext ctx) {
        shulker = new TemporaryEquipment(SHULKER, position, false, world, journal);
        shulker.restore(ctx);
        shulker.signature();
    }

    private void require() {
        if (shulker == null) throw new IllegalStateException("no supply shulker chosen");
    }
}
