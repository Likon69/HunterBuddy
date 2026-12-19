package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.profile.FarmerCatalog;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import com.hunterbuddy.behavior.farmer.mission.MissionJournal;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryLayout;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;
import com.hunterbuddy.behavior.mc.runtime.WorldIdentity;
import com.hunterbuddy.behavior.mc.world.WorldReader;

public final class LogisticsContext {
    private final WorldReader world;
    private final BaritoneBridge baritone;
    private final Outputs outputs;
    private final MissionJournal mission;
    private final Supplier<FarmerZone> zones;
    private final Supplier<FarmerProfile> profiles;
    private final boolean store;
    private final BooleanSupplier regear;
    private final BooleanSupplier exitTop;
    private final IntSupplier step;
    private final Map<String, TemporaryEquipment> equipment = new HashMap<>();
    private LogisticsFacts facts;
    private LogisticsMemory memory;
    private FarmerProfile profile;
    private InventoryLayout layout;
    private WorldIdentity identity;

    private final LogisticsRequest request = new LogisticsRequest();

    public LogisticsContext(Supplier<FarmerProfile> profiles, Supplier<FarmerZone> zones, boolean store,
                            BooleanSupplier regear, BooleanSupplier exitTop, IntSupplier step, WorldReader world,
                            BaritoneBridge baritone, Outputs outputs, MissionJournal mission) {
        this.profiles = profiles;
        this.zones = zones;
        this.store = store;
        this.regear = regear;
        this.exitTop = exitTop;
        this.step = step;
        this.world = world;
        this.baritone = baritone;
        this.outputs = outputs;
        this.mission = mission;
    }

    public WorldReader world() { return world; }
    public BaritoneBridge baritone() { return baritone; }
    public Outputs outputs() { return outputs; }
    public MissionJournal mission() { return mission; }
    public Supplier<FarmerZone> zones() { return zones; }
    public LogisticsFacts facts() { return facts; }
    public LogisticsMemory memory() { return memory; }
    public FarmerProfile profile() { return profile; }
    public InventoryLayout layout() { return layout; }

    public LogisticsRequest request() { return request; }

    public void prepareBase(FarmerProfile material) {
        profile = material;
        request.useEquipmentPrefix("base");
    }

    public void restoreBaseMemory(LogisticsMemory recorded, TickContext ctx) {
        memory = recorded;
        facts = memory.load(ctx);
    }

    public void beginBaseOperation() { facts = new LogisticsFacts(); }

    public void prepareBaseInventory() { layout = new InventoryLayout(world); }

    public void initialize(TickContext ctx) {
        memory = new LogisticsMemory(mission, ctx.owner());
        facts = memory.load(ctx);
        identity = world.identity();
        equipment.clear();
        if (facts == null || facts.departure() != null) {
            profile = profiles.get();
            if (profile == null) throw new IllegalStateException("logistics profile missing");
            facts = new LogisticsFacts();
            facts.captureRequest(this);
            for (String role : List.of(LogisticsRoles.CHEST, LogisticsRoles.MATERIAL, LogisticsRoles.MISCELLANEOUS, LogisticsRoles.RESERVE)) {
                mission.equipment(ctx, equipmentName(role), "");
            }
            save(ctx, "logistics requested");
        } else {
            if (facts.store() != store) throw new IllegalStateException("resume the logistics activity already recorded in the journal");
            if (!facts.dimension().equals(identity.dimensionKey())) {
                throw new IllegalStateException("logistics facts belong to another dimension");
            }
            profile = FarmerCatalog.load().profile(facts.profile()).orElseThrow();
        }
        layout = new InventoryLayout(world, LogisticsInventory.toolTag(profile));
        String refusal = outputs.mining().temporaryRefusal();
        if (refusal != null) throw new IllegalStateException(refusal);
        if (world.countMatching(InventoryLayout::silkPickaxe) == 0) {
            throw new IllegalStateException("Silk Touch pickaxe missing from inventory");
        }
        if (facts.site() == null && world.count(Items.ENDER_CHEST) == 0) {
            throw new IllegalStateException("ender chest missing from inventory");
        }
        restore(ctx);
    }

    public void restore(TickContext ctx) {
        outputs.mining().breakRule(pos -> facts.activeZone().contains(pos.getX() + 0.5, pos.getZ() + 0.5));
        ProtectionRegistry.restore(ctx, mission, outputs.mining());
        if (facts.site() == null) return;
        equipment.clear();
        restoreEquipment(ctx, LogisticsRoles.CHEST);
        for (String role : List.of(LogisticsRoles.MATERIAL, LogisticsRoles.MISCELLANEOUS, LogisticsRoles.RESERVE)) {
            if (!cycle(role).signature().isEmpty()) restoreEquipment(ctx, role);
        }
        identity = world.identity();
    }

    private void restoreEquipment(TickContext ctx, String role) {
        TemporaryEquipment item = equipment(role);
        item.restore(ctx);
        if (!role.equals(LogisticsRoles.CHEST)) item.signature(ShulkerSignature.decode(cycle(role).signature(), world));
        if (!item.tracked()) return;
        outputs.mining().trackTemporaryBlock(item.pos());
        if (item.enderChest()) outputs.mining().trackTemporaryChest(item.pos());
    }

    public boolean worldChanged() {
        return !identity.equals(world.identity());
    }

    public ShulkerCycleFacts cycle(String role) {
        if (role.equals(LogisticsRoles.MATERIAL)) return facts.material();
        if (role.equals(LogisticsRoles.MISCELLANEOUS)) return facts.divers();
        if (role.equals(LogisticsRoles.RESERVE)) return facts.reserve();
        throw new IllegalArgumentException("unknown shulker role " + role);
    }

    public TemporaryEquipment equipment(String role) {
        return equipment.computeIfAbsent(role, key -> {
            boolean chest = key.equals(LogisticsRoles.CHEST);
            BlockPos pos = chest ? facts.chest() : facts.shulker();
            TemporaryEquipment item = new TemporaryEquipment(equipmentName(key), pos, chest, world,
                mission);
            if (!chest) item.signature(ShulkerSignature.decode(cycle(key).signature(), world));
            return item;
        });
    }

    public String equipmentName(String role) {
        return request.equipmentName(role);
    }

    public void forget(String role) {
        equipment.remove(role);
    }

    public void save(TickContext ctx, String milestone) {
        memory.save(ctx, facts, milestone);
    }

    public boolean placed(String role) {
        TemporaryEquipment item = equipment(role);
        if (item.pickedUpConfirmed()) return false;
        return item.tracked() && world.loaded(item.pos()) && (item.enderChest()
            ? world.state(item.pos()).is(Blocks.ENDER_CHEST) : item.signature().matchesBlock(world.state(item.pos())));
    }

    public boolean returned(String role) {
        TemporaryEquipment item = equipment(role);
        if (!item.pickedUpConfirmed()) return false;
        if (!world.cleared(item.pos()) || world.countMatching(item.filter()) != item.beforePickup() + 1) {
            throw new IllegalStateException("recovered " + role + " no longer matches position and inventory evidence");
        }
        return true;
    }

    public boolean stored(String role) {
        ShulkerCycleFacts cycle = cycle(role);
        if (cycle.storedContents().isEmpty()) return false;
        if (cycle.storageSlot() < 0 || !ShulkerSignature.decode(cycle.signature(), world)
            .matches(LogisticsInventory.decode(cycle.storedContents(), 27, world).get(cycle.storageSlot()))) {
            throw new IllegalStateException("stored " + role + " has no matching container receipt");
        }
        if (world.countMatching(ShulkerSignature.decode(cycle.signature(), world)::matches)
            != equipment(role).beforePickup()) {
            throw new IllegalStateException("stored " + role + " disagrees with the actual player inventory");
        }
        if (outputs.inventory().at(facts.chest()) && !ShulkerSignature.decode(cycle.signature(), world)
            .matches(outputs.inventory().containerContents().get(cycle.storageSlot()))) {
            throw new IllegalStateException("stored " + role + " differs from the actual ender chest");
        }
        return true;
    }

    public boolean finishing() {
        return facts.site() != null && (equipment(LogisticsRoles.CHEST).breakRequested() || returned(LogisticsRoles.CHEST));
    }

    public boolean topExitRequested() {
        return exitTop.getAsBoolean() || request.evacuationRequested() || facts.baseRequested()
            || !facts.material().unavailable().isEmpty() || !facts.divers().unavailable().isEmpty();
    }

    public boolean protectedSite() {
        if (facts.site() == null || !LogisticsSite.inside(facts.origin(), facts.activeZone())) return false;
        for (BlockPos pos : LogisticsSite.shell(facts.origin())) {
            if (facts.exitBreaking() && pos.equals(facts.door()) && world.cleared(pos)) continue;
            if (!world.loaded(pos) || !world.state(pos).isCollisionShapeFullBlock(world.client().level, pos)) return false;
        }
        for (int i = 0; i < facts.walls().size(); i++) {
            BlockPos pos = LogisticsFacts.position(facts.walls().get(i));
            if (facts.exitBreaking() && pos.equals(facts.door()) && world.cleared(pos)) continue;
            String actual = BuiltInRegistries.ITEM.getKey(world.state(pos).getBlock().asItem()).toString();
            if (!actual.equals(facts.wallItems().get(i))) throw new IllegalStateException("recorded protection replaced at " + pos);
        }
        return facts.walls().size() == 32;
    }

    boolean storeRequested() { return store; }
    boolean regearRequested() { return regear.getAsBoolean(); }
    int requestedStep() { return step.getAsInt(); }
    String recordedDimension() { return identity.dimensionKey(); }
}
