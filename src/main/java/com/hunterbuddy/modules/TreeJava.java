package com.hunterbuddy.modules;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterBtLines;
import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.bot.LiveWorldBot;
import com.hunterbuddy.behavior.core.engine.BehaviorEngine;
import com.hunterbuddy.behavior.core.runtime.Clock;
import com.hunterbuddy.behavior.core.engine.EngineSnapshot;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.result.StopReport;
import com.hunterbuddy.behavior.farmer.bot.FarmerBuddyBot;
import com.hunterbuddy.behavior.farmer.profile.FarmerCatalog;
import com.hunterbuddy.behavior.farmer.profile.FarmerSettings;
import com.hunterbuddy.behavior.farmer.profile.FarmerStepConfig;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneLookup;
import com.hunterbuddy.behavior.farmer.zones.FarmerZoneReport;
import com.hunterbuddy.behavior.farmer.mission.MissionJournal;
import com.hunterbuddy.behavior.farmer.knowledge.WorldKnowledge;
import com.hunterbuddy.behavior.hooks.Hook;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapScreen;
import com.hunterbuddy.behavior.mc.navigation.BaritoneBridge;
import com.hunterbuddy.behavior.mc.runtime.BehaviorEvents;
import com.hunterbuddy.behavior.mc.runtime.BehaviorMessages;
import com.hunterbuddy.behavior.mc.flight.FlightBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.runtime.McSensors;
import com.hunterbuddy.behavior.mc.world.MiningBridge;
import com.hunterbuddy.behavior.mc.world.PlacementBridge;
import com.hunterbuddy.behavior.mc.runtime.ResumeGate;
import com.hunterbuddy.behavior.mc.runtime.ServerFacts;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.mc.world.XaeroWaypoints;
import com.hunterbuddy.behavior.nodes.flight.KeepFlying;
import com.hunterbuddy.behavior.persist.PersistentStore;
import com.hunterbuddy.behavior.plugin.AlertPlugin;
import com.hunterbuddy.behavior.plugin.StatsPlugin;
import com.hunterbuddy.behavior.resource.BaritoneOutput;
import com.hunterbuddy.behavior.resource.ConsumablePolicy;
import com.hunterbuddy.behavior.resource.ElytraOutput;
import com.hunterbuddy.behavior.resource.LookOutput;
import com.hunterbuddy.behavior.resource.MovementOutput;
import com.hunterbuddy.behavior.resource.Resource;
import com.hunterbuddy.behavior.resource.SlotOutput;
import com.hunterbuddy.behavior.routine.GateCombatRoutine;
import com.hunterbuddy.behavior.routine.GateRegearRoutine;
import com.hunterbuddy.behavior.routine.GateSurvivalRoutine;
import com.hunterbuddy.behavior.trace.JsonlSink;
import com.hunterbuddy.behavior.trace.LogSink;
import com.hunterbuddy.util.ServerSlot;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ProvidedStringSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.screen.NoticeScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import net.minecraft.client.gui.screen.GameMenuScreen;
import com.hunterbuddy.modules.mixin.accessors.GameMenuScreenAccessor;

public final class TreeJava extends Module {
    private final SettingGroup general = settings.getDefaultGroup();
    private final WorldReader world = new WorldReader(mc);
    private final ServerFacts serverFacts = new ServerFacts();
    private final BaritoneBridge baritone = new BaritoneBridge();
    private final FarmerSettings farmerSettings = new FarmerSettings();
    private final FarmerCatalog farmerCatalog = FarmerCatalog.load();
    private final com.hunterbuddy.behavior.hunter.route.composition.HunterSettings hunterSettings;
    private final XaeroWaypoints farmerWaypoints = new XaeroWaypoints(world);
    private final FarmerZoneLookup farmerZoneLookup = new FarmerZoneLookup(farmerWaypoints, farmerSettings::zone);
    private final Setting<Boolean> censorCoords = general.add(new BoolSetting.Builder()
        .name("censor-coords").description("Hide coordinates on screen (TreeJava HUD, HunterBot journal HUD and chat messages) while streaming; log files keep them.")
        .defaultValue(true).build());
    private final Setting<Boolean> hud = general.add(new BoolSetting.Builder()
        .name("hud").description("Show the registered TreeJava behavior HUD.").defaultValue(true).build());
    private final Setting<Integer> rocketReserve = general.add(new IntSetting.Builder()
        .name("rocket-reserve").description("Minimum rockets kept by the consumable policy.")
        .defaultValue(1).min(0).build());
    private final BehaviorMessages messages = new BehaviorMessages(text -> info("%s", CoordinateCensor.apply(text)), HunterBuddyAddon.LOG::info,
        () -> mc.world != null);
    private final AlertPlugin alerts = new AlertPlugin(this::notifyBehavior, messages::stopped);
    private final JsonlSink jsonl = new JsonlSink(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/bt"));
    private final BehaviorEngine engine = new BehaviorEngine(new Clock(), alerts::stopped,
        alerts::notify, new LogSink(new HunterBtLines(HunterBuddyAddon.LOG::info, () -> "hunterbot".equals(this.selectedBot.get()))), jsonl);
    private final Setting<String> selectedBot = general.add(new ProvidedStringSetting.Builder()
        .name("bot").description("Registered bot started when TreeJava is activated.").defaultValue("hunterbot")
        .supplier(() -> engine.bots().names().toArray(String[]::new))
        .onChanged(name -> {
            if (!isActive()) return;
            try {
                switchBot(name);
            } catch (RuntimeException ex) {
                error("%s", ex.getMessage());
            }
        }).build());
    private final McSensors mcSensors = new McSensors(mc, world, serverFacts, baritone, engine.leases());
    private final ConsumablePolicy consumables = new ConsumablePolicy(world, baritone, rocketReserve::get);
    private final MiningBridge mining = new MiningBridge(world, baritone, engine.outputs()::ownBaritone);
    private final PlacementBridge placement = new PlacementBridge(world, engine.outputs(), consumables);
    private final InventoryBridge inventory = new InventoryBridge(world, serverFacts::tick, alerts::notify);
    private final FlightBridge flight = new FlightBridge(world, consumables, engine.outputs(), baritone, WorldKnowledge::load);
    private final PersistentStore store = new PersistentStore(MeteorClient.FOLDER.toPath().resolve("hunterbuddy/bt"));
    private final Map<Hook, Setting<GateMode>> routineSelection = new EnumMap<>(Hook.class);
    private final Map<String, Setting<Boolean>> pluginSelection = new java.util.LinkedHashMap<>();
    private String requestedBot;
    private volatile boolean userPaused;
    private StopReport disconnectedStop;

    public TreeJava() {
        super(HunterBuddyAddon.HUNT_CATEGORY, "TreeJava", "Run HunterBot or FarmerBuddy behavior trees.");
        CoordinateCensor.source(censorCoords::get);
        CoordinateCensor.sink(censorCoords::set);
        engine.gates().userPause(() -> userPaused);
        runInMainMenu = true;
        autoSubscribe = false;
        engine.bots().register("farmerbuddy", () -> new FarmerBuddyBot(farmerSettings, farmerCatalog, world, baritone, engine.outputs(), farmerWaypoints));
        hunterSettings = new com.hunterbuddy.behavior.hunter.route.composition.HunterSettings();
        engine.bots().register("hunterbot", () -> hunterSettings.autopilot()
            ? new com.hunterbuddy.behavior.hunter.route.composition.HunterPilotBot(hunterSettings, world, baritone, engine.outputs())
            : new com.hunterbuddy.behavior.hunter.route.composition.HunterBot(hunterSettings));
        hunterSettings.actionRunner(this::runBotAction);
        com.hunterbuddy.behavior.hunter.map.minimap.HunterMinimapHud.bind(hunterSettings);
        com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.resets(hunterSettings::resetRoute, hunterSettings::resetMap);
        hunterSettings.modeChanged(() -> mc.execute(() -> {
            if (isActive() && selectedBot.get().equals("hunterbot")) switchBot("hunterbot");
        }));
        engine.botSession(jsonl::session);
        for (String bot : engine.bots().names()) {
            if (!bot.equals("farmerbuddy")) engine.bots().create(bot).onRegister(settings.createGroup("Bot: " + bot));
        }
        hunterSettings.registerRegear(settings.createGroup("Regear"));
        MeteorClient.EVENT_BUS.subscribe(new com.hunterbuddy.behavior.hunter.map.screen.HunterMapKey(hunterSettings));
        MeteorClient.EVENT_BUS.subscribe(new com.hunterbuddy.behavior.hunter.map.xaero.HunterXaeroRestore());
        engine.outputs().connect(new MovementOutput(baritone), new LookOutput(mc), new SlotOutput(mc), serverFacts::tick);
        engine.outputs().connectBaritone(new BaritoneOutput(baritone, engine.leases(), consumables, serverFacts::tick));
        engine.outputs().connectMinecraft(mining, placement);
        engine.outputs().connectInventory(inventory);
        engine.outputs().connectFlight(flight, new ElytraOutput(baritone, world));
        engine.persistence(store, new ResumeGate(world, this::resumeRefusal));
        engine.registerSharedOwner(WorldKnowledge.OWNER);
        engine.gates().connect(mining::ownsMining, engine.outputs()::ownBaritone);
        mcSensors.screenOwner(() -> inventory.isOurs() || net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof HunterMapScreen);
        engine.flightKeeper(new KeepFlying(world, baritone, engine.outputs()));
        engine.registerRoutine(new GateSurvivalRoutine());
        engine.registerRoutine(new GateCombatRoutine(world, baritone, engine.outputs()));
        engine.registerRoutine(new GateRegearRoutine());
        for (var routine : engine.routines()) if (routine.hasSettings()) routine.onRegister(settings.createGroup(routine.settingsGroup()));
        for (Hook slot : List.of(Hook.SURVIVAL, Hook.COMBAT, Hook.REGEAR)) {
            String name = "gate-" + slot.name().toLowerCase(Locale.ROOT);
            routineSelection.put(slot, settings.createGroup("Slot: " + slot).add(new EnumSetting.Builder<GateMode>()
                .name("routine").description("Development: NONE turns off the wait for AutoEat / combat / regear; leave on GATE.").defaultValue(GateMode.GATE)
                .visible(() -> hunterSettings.advanced() || routineSelection.get(slot).get() != GateMode.GATE)
                .onChanged(mode -> engine.selectRoutine(slot, mode == GateMode.NONE ? "none" : name)).build()));
        }
        for (var plugin : List.of(new StatsPlugin(engine::stats), alerts)) {
            String name = plugin.name();
            SettingGroup group = settings.createGroup("Plugin: " + name);
            engine.plugins().register(plugin, group);
            engine.plugins().enable(name);
            pluginSelection.put(name, group.add(new BoolSetting.Builder().name("enabled")
                .description("Enable this behavior plugin.").defaultValue(true).visible(() -> hunterSettings.advanced() || !pluginSelection.get(name).get()).onChanged(value -> applyPlugin(name, value)).build()));
        }
        alerts.enabledWhen(() -> engine.plugins().enabled("alerts"));
        List<SettingGroup> farmerStepGroups = new ArrayList<>();
        for (int i = 1; i <= FarmerSettings.MAX_STEPS; i++) farmerStepGroups.add(settings.createGroup("FarmerBuddy: step " + i, false));
        farmerSettings.visibleWhen(hunterSettings::advanced);
        farmerSettings.register(farmerStepGroups, settings.createGroup("FarmerBuddy: base", false));
        ServerSlot.get();
        MeteorClient.EVENT_BUS.subscribe(serverFacts);
        MeteorClient.EVENT_BUS.subscribe(mining);
        MeteorClient.EVENT_BUS.subscribe(placement);
        MeteorClient.EVENT_BUS.subscribe(inventory);
        MeteorClient.EVENT_BUS.subscribe(flight);
        MeteorClient.EVENT_BUS.subscribe(new BehaviorEvents(this));
    }

    private void notifyBehavior(String message) {
        boolean fault = message.startsWith("Inventory quarantined: ") || message.startsWith("Plugin ")
            && (message.contains(" disabled: trace callback failed: ") || message.contains(" disabled: pulse failed: "));
        if (engine.botName().equals("hunterbot") && !fault) messages.fileOnly(message);
        else messages.alert(message);
    }

    @Override
    public void onActivate() {
        userPaused = false;
        try {
            String name = requestedBot == null ? selectedBot.get() : requestedBot;
            if (!engine.bots().names().contains(name)) throw new IllegalArgumentException("unknown bot: " + name);
            requireLiveBot(name);
            engine.bindWorld(world.storageKey());
            engine.startBot(engine.bots().create(name));
        } catch (RuntimeException ex) {
            error("%s", ex.getMessage());
            if (isActive()) toggle();
        }
    }

    @Override
    public void onDeactivate() {
        userPaused = false;
        engine.stopBot(ExitReason.STOPPED, "TreeJava disabled");
    }

    private void runBotAction(Runnable action) {
        if (isActive() && engine.snapshot().state() != RootState.STOPPED) {
            if (engine.botName().equals("hunterbot")) messages.fileOnly("stop TreeJava first");
            info("stop TreeJava first");
            return;
        }
        action.run();
    }

    public void startBot(String name) {
        Objects.requireNonNull(name);
        if (!engine.bots().names().contains(name)) throw new IllegalArgumentException("unknown bot: " + name);
        if (isActive()) throw new IllegalStateException("TreeJava is already active; use .bt switch " + name);
        requireLiveBot(name);
        requestedBot = name;
        try {
            if (!isActive()) toggle();
        } finally {
            requestedBot = null;
        }
        if (!isActive() || engine.snapshot().state() == RootState.STOPPED) {
            if (isActive()) toggle();
            throw new IllegalStateException("Bot " + name + " failed to start; see stop report");
        }
    }

    public void switchBot(String name) {
        if (!isActive()) throw new IllegalStateException("TreeJava is not active");
        if (!engine.bots().names().contains(name)) throw new IllegalArgumentException("unknown bot: " + name);
        requireLiveBot(name);
        engine.switchBot(engine.bots().create(name), world.storageKey());
    }

    private void requireLiveBot(String name) {
        String refusal = world.refusal(Set.of(Resource.MOVEMENT, Resource.MINING, Resource.INVENTORY),
            baritone.capture(), engine.outputs().ownBaritone() || engine.outputs().borrowedBaritone());
        if (refusal == null && !world.legacyRegear() && engine.outputs().foreignMovement()) refusal = "Another producer owns Baritone movement inputs";
        if (refusal == null) refusal = name.equals("farmerbuddy") ? mining.temporaryRefusal() : mining.refusal();
        if (refusal == null && name.equals("farmerbuddy") && world.countMatching(com.hunterbuddy.behavior.mc.inventory.InventoryLayout::silkPickaxe) == 0) refusal = "Silk Touch pickaxe missing from inventory";
        if (refusal == null && name.equals("farmerbuddy")) {
            AutoFlyingRegear regear = Modules.get().get(AutoFlyingRegear.class);
            if (regear != null && regear.isActive()) refusal = "FarmerBuddy handles its own regear";
        }
        if (refusal == null && name.equals("farmerbuddy")) refusal = farmerSettings.refusal(farmerCatalog);
        if (refusal != null) throw new IllegalStateException(refusal);
    }

    public List<String> farmerZoneStatus() {
        FarmerStepConfig step = farmerSettings.steps().stream().filter(FarmerStepConfig::enabled).findFirst().orElse(null);
        return FarmerZoneReport.lines(step, farmerZoneLookup, farmerCatalog, world);
    }

    public void farmerReset() {
        if (!world.available()) throw new IllegalStateException("Minecraft world is unavailable");
        String owner = "bot:farmerbuddy";
        engine.editDurableMemory(world.storageKey(), owner, ctx -> MissionJournal.clear(ctx, owner));
    }

    private String resumeRefusal(Sensors sensors) {
        LiveWorldBot live = engine.liveBot();
        String refused = world.refusal(live != null ? live.resources() : Set.of(), baritone.capture(), engine.outputs().ownBaritone() || engine.outputs().borrowedBaritone());
        if (refused != null) return refused;
        if (!sensors.gliding() && sensors.eating()) return "AutoEatSync eating";
        if (!sensors.gliding() && sensors.combatTarget()) return "KillAuraPlus combat target";
        if (sensors.regearRunning() || sensors.regearPending()) return "AutoFlyingRegear running or pending";
        if (!sensors.gliding() && sensors.hMining() && !mining.ownsMining()) return "HMine foreign mining";
        if (engine.outputs().foreignMovement()) return "foreign forced movement";
        return null;
    }

    public void stopEngine(ExitReason reason, String detail) {
        if (reason == ExitReason.WORLD_CHANGED) engine.outputs().worldLost();
        engine.stopBot(reason, detail);
        finishStopped();
        if (isActive()) toggle();
    }

    public void tickEngine() {
        serverFacts.beginTick();
        try {
            serverFacts.bind(mc.player == null ? -1 : mc.player.getId(), mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getConnection());
            engine.advanceNativeOutputs();
            messages.flush();
            if (!isActive()) return;
            LiveWorldBot live = engine.liveBot();
            if (live == null) engine.tick();
            else if (!world.available()) engine.disconnected();
            else if (engine.suspended()) {
                Sensors captured = mcSensors.capture();
                if (!captured.inQueue() && !engine.worldKey().equals(world.storageKey())) engine.requestStop(
                    ExitReason.WORLD_CHANGED, "Reconnected into another server or dimension", captured);
                else engine.tickCaptured(() -> captured, serverFacts::samplesValid);
            }
            else if (!engine.landingToStop() && !live.identity().equals(world.identity())) engine.requestStop(
                ExitReason.WORLD_CHANGED, "Live world or player changed", mcSensors.capture());
            else if (userPaused && com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.controlsGame()) engine.tickCaptured(mcSensors::capture, serverFacts::samplesValid);
            else {
                String refusal = world.refusal(live.resources(), baritone.capture(), engine.outputs().ownBaritone() || engine.outputs().borrowedBaritone());
                if (refusal == null && !world.legacyRegear() && engine.outputs().foreignMovement()) refusal = "Another producer owns Baritone movement inputs";
                if (refusal != null && !engine.landingToStop()) engine.requestStop(
                    ExitReason.STOPPED, "Live refused: " + refusal, mcSensors.capture());
                else engine.tickCaptured(mcSensors::capture, serverFacts::samplesValid);
            }
        } catch (RuntimeException ex) {
            engine.fault(ex);
        } finally {
            serverFacts.endTick();
            finishStopped();
        }
    }

    private void finishStopped() {
        if (!isActive()) return;
        EngineSnapshot snapshot = engine.snapshot();
        if (snapshot.state() != RootState.STOPPED) return;
        StopReport report = snapshot.stop();
        if (isActive()) toggle();
        if (report == null || !report.disconnect() || report == disconnectedStop) return;
        disconnectedStop = report;
        mc.send(() -> {
            if (!world.available()) return;
            ((GameMenuScreenAccessor) new GameMenuScreen(true)).hb$disconnect();
            mc.setScreen(new NoticeScreen(() -> mc.setScreen(new TitleScreen()), Text.literal("TreeJava stopped"), Text.literal(CoordinateCensor.apply(report.detail()))));
        });
    }

    public EngineSnapshot snapshot() {
        return engine.snapshot();
    }

    public List<String> botNames() {
        return engine.bots().names();
    }

    public List<String> outputStatus() {
        List<String> lines = new ArrayList<>(engine.outputs().status());
        lines.add(jsonl.status());
        lines.add(store.status());
        return List.copyOf(lines);
    }

    public List<String> why() {
        List<String> lines = new ArrayList<>(engine.why());
        lines.add(inventory.status());
        lines.add(jsonl.status());
        lines.add(store.status());
        return List.copyOf(lines);
    }
    public List<String> routineStatus() { return engine.routineStatus(); }
    public List<String> pluginStatus() { return engine.plugins().status(); }
    public void resetStats() { engine.resetStats(); }

    public void selectRoutine(String slotName, String name) {
        Hook slot = Hook.valueOf(slotName.toUpperCase(Locale.ROOT));
        Setting<GateMode> setting = routineSelection.get(slot);
        if (setting == null) throw new IllegalArgumentException("slot must be survival, combat or regear");
        if (!name.equals("none") && !name.equals("gate-" + slot.name().toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("unknown routine: " + name);
        setting.set(name.equals("none") ? GateMode.NONE : GateMode.GATE);
    }

    public void setPlugin(String name, boolean enabled) {
        Setting<Boolean> setting = pluginSelection.get(name);
        if (setting == null) throw new IllegalArgumentException("unknown plugin: " + name);
        setting.set(enabled);
        applyPlugin(name, enabled);
    }

    private void applyPlugin(String name, boolean enabled) {
        if (enabled) engine.plugins().enable(name);
        else engine.plugins().disable(name);
    }

    public void worldLost() {
        serverFacts.bind(-1, null);
        mining.worldLost();
        placement.worldLost();
        inventory.worldLost();
        engine.outputs().worldLost();
        engine.disconnected();
        finishStopped();
    }

    public void worldJoined() { engine.joined(); }

    public void tickPost() {
        if (!isActive() || !world.available() || engine.suspended()) return;
        LiveWorldBot live = engine.liveBot();
        if (live == null || !live.identity().equals(world.identity())) return;
        if (world.legacyRegear()) { flight.cancel(); return; }
        engine.tickPost();
        finishStopped();
    }

    public boolean lavaFlowCounted() { return hunterSettings.lavaFlowCounted(); }

    public void switchLavaFlow() { hunterSettings.switchLavaFlow(); }

    public boolean seenPortalsChecked() { return hunterSettings.seenPortalsChecked(); }

    public void switchSeenPortals() { hunterSettings.switchSeenPortals(); }

    public com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailKind trailKind() { return hunterSettings.trailKind(); }

    public void switchTrailKind() { hunterSettings.switchTrailKind(); }

    public boolean landingToStop() {
        return engine.landingToStop();
    }

    public boolean userPaused() {
        return userPaused;
    }

    public InventoryBridge mcpInventory() { return inventory; }

    public boolean pauseAvailable() {
        return isActive() && engine.rootState() != RootState.STOPPED;
    }

    public String pauseRefusal() {
        if (!pauseAvailable()) return "pause: module is off";
        if (mc.player == null) return "pause: no player";
        return null;
    }

    public void pauseByUser() {
        if (pauseRefusal() == null) userPaused = true;
    }

    public void resumeFromUser() {
        userPaused = false;
    }

    public boolean censorCoordsEnabled() {
        return censorCoords.get();
    }

    public boolean hudEnabled() {
        return hud.get();
    }

    @Override
    public String getInfoString() {
        EngineSnapshot snapshot = engine.snapshot();
        return snapshot.bot() + " " + snapshot.state();
    }

    private enum GateMode { GATE, NONE }
}
