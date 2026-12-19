package com.hunterbuddy;


import com.hunterbuddy.hud.ElytraHelperHud;
import com.hunterbuddy.hud.ModuleToastHud;
import com.hunterbuddy.hud.toast.ModuleToastFeed;
import com.hunterbuddy.hud.ElytraStatusHud;
import com.hunterbuddy.hud.HuntTallyHud;
import com.hunterbuddy.hud.MovementStatusHud;
import com.hunterbuddy.hud.RegearStatusHud;
import com.hunterbuddy.hud.SystemStatsHud;
import com.hunterbuddy.hud.TimerGaugeHud;
import com.hunterbuddy.hud.TravelHud;
import com.hunterbuddy.modules.AutoEatSync;
import com.hunterbuddy.modules.AutoEXPPlus;
import com.hunterbuddy.modules.AutoLogPlus;
import com.hunterbuddy.modules.AutoFlyingRegear;
import com.hunterbuddy.modules.AutoPortal;
import com.hunterbuddy.modules.CaveAirESP;
import com.hunterbuddy.modules.ChunkRadar;
import com.hunterbuddy.modules.ClientSideTime;
import com.hunterbuddy.modules.HunterBuddyMenu;
import com.hunterbuddy.modules.KickAlarm;
import com.hunterbuddy.modules.ElytraAutoFly;
import com.hunterbuddy.modules.ElytraBounce;
import com.hunterbuddy.modules.ElytraRecast;
import com.hunterbuddy.modules.ElytraSwap;
import com.hunterbuddy.modules.EntityView;
import com.hunterbuddy.modules.FlightTrail;
import com.hunterbuddy.modules.FlowESP;
import com.hunterbuddy.modules.InventoryCleaner;
import com.hunterbuddy.modules.GrimAirPlace;
import com.hunterbuddy.modules.FutureTotem;
import com.hunterbuddy.modules.KillAuraPlus;
import com.hunterbuddy.modules.HMine;
import com.hunterbuddy.modules.HNuker;
import com.hunterbuddy.modules.GrimScaffold;
import com.hunterbuddy.modules.logistics.PearlButler;
import com.hunterbuddy.modules.OldChunkNotifier;
import com.hunterbuddy.modules.NoJumpDelay;
import com.hunterbuddy.modules.Pitch40;
import com.hunterbuddy.modules.Pitch40Classic;
import com.hunterbuddy.modules.regear.arealoader.AreaLoader;
import com.hunterbuddy.modules.HotbarRefill;
import com.hunterbuddy.modules.FireworkDelay;
import com.hunterbuddy.modules.RocketFly;
import com.hunterbuddy.modules.RotationDetector;
import com.hunterbuddy.modules.ShulkerPeek;
import com.hunterbuddy.modules.SignHistory;
import com.hunterbuddy.modules.SignReader;
import com.hunterbuddy.modules.SpawnerDetector;
import com.hunterbuddy.modules.StashFinder;
import com.hunterbuddy.modules.TrailFollower;
import com.hunterbuddy.modules.VanityESP;
import com.hunterbuddy.modules.VisualRangeNotifier;
import com.hunterbuddy.modules.WaypointFollower;
import com.hunterbuddy.modules.HeadingLock;
import com.hunterbuddy.modules.highwaynav.HighwayTaxi;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderStarterModule;
import com.hunterbuddy.util.PortalBlocks;
import com.hunterbuddy.render.HbGlowShader;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

public class HunterBuddyAddon extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category HUNT_CATEGORY = new Category("Hunt", Items.ELYTRA.getDefaultInstance());
    public static final Category VISUALS_CATEGORY = new Category("Visuals", Items.SPYGLASS.getDefaultInstance());
    public static final Category LOGISTICS_CATEGORY = new Category("Logistics", Items.SHULKER_BOX.getDefaultInstance());
    public static final Category UTILITY_CATEGORY = new Category("Utility", Items.TOTEM_OF_UNDYING.getDefaultInstance());
    public static final HudGroup HUD_GROUP = new HudGroup("HunterBuddy");

    @Override
    public void onInitialize() {
        LOG.info("Initializing HunterBuddy Addon");
        com.hunterbuddy.gui.theme.HbGuiTheme.register();
        MeteorClient.EVENT_BUS.subscribe(HbGlowShader.class);
        com.hunterbuddy.util.QuietClicks.init();
        com.hunterbuddy.util.SessionStats.init();
        com.hunterbuddy.util.HuntFeed.init();
        com.hunterbuddy.util.ActivityTracker.init();
        com.hunterbuddy.util.TpsSampler.init();
        com.hunterbuddy.util.ChunkStreamSampler.init();
        PortalBlocks.init();
        com.hunterbuddy.util.PingSampler.init();
        com.hunterbuddy.util.LifetimeStats.init();
        MeteorClient.EVENT_BUS.subscribe(new com.hunterbuddy.modules.VisualRangeNotifier.Hooks());


        MeteorClient.EVENT_BUS.subscribe(new com.hunterbuddy.modules.FireworkDelay.Hooks());


        Hud.get().register(ElytraHelperHud.INFO);
        Hud.get().register(MovementStatusHud.INFO);
        Hud.get().register(TimerGaugeHud.INFO);
        Hud.get().register(SystemStatsHud.INFO);
        Hud.get().register(ElytraStatusHud.INFO);
        Hud.get().register(RegearStatusHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.SorterStatusHud.INFO);
        Hud.get().register(TravelHud.INFO);
        Hud.get().register(HuntTallyHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.Pitch40CycleHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.FindsTickerHud.INFO);
        Hud.get().register(ModuleToastHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.SpiralCoverageHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.PlayerCardsHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.HunterSayHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.TpsCardiogramHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.PingMeterHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.OdometerHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.SpeedSpectrumHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.ChunkRadarHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.FollowerHeadingHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.FollowerRouteHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.PerformanceHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.CoordsHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.SpawnerFarmHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.SpawnerRunHud.INFO);
        Hud.get().register(com.hunterbuddy.behavior.hud.BehaviorHud.INFO);
        Hud.get().register(com.hunterbuddy.hud.MessengerBubbleHud.INFO);
        Hud.get().register(com.hunterbuddy.behavior.hunter.map.minimap.HunterMinimapHud.INFO);



        Modules.get().add(new AutoLogPlus());
        Modules.get().add(new com.hunterbuddy.mcp.server.HunterMcp());
        Modules.get().add(new AutoEXPPlus());
        Modules.get().add(new ClientSideTime());
        Modules.get().add(new HunterBuddyMenu());
        Modules.get().add(new ShulkerPeek());
        Modules.get().add(new ElytraSwap());
        Modules.get().add(new InventoryCleaner());
        Modules.get().add(new NoJumpDelay());
        Modules.get().add(new OldChunkNotifier());
        Modules.get().add(new ChunkRadar());
        Modules.get().add(new ElytraBounce());
        Modules.get().add(new HighwayTaxi());
        Modules.get().add(new ElytraRecast());
        Modules.get().add(new AutoPortal());
        Modules.get().add(new AutoFlyingRegear());
        Modules.get().add(new PearlButler());
        Modules.get().add(new com.hunterbuddy.modules.sorter.ShulkerSorter());
        Modules.get().add(new WaypointFollower());
        Modules.get().add(new TrailFollower());
        Modules.get().add(new HMine());
        Modules.get().add(new HNuker());
        Modules.get().add(new KillAuraPlus());
        Modules.get().add(new AutoEatSync());
        Modules.get().add(new FutureTotem());
        Modules.get().add(new GrimScaffold());
        Modules.get().add(new HotbarRefill());
        Modules.get().add(new StashFinder());
        Modules.get().add(new SpawnerDetector());
        Modules.get().add(new Pitch40());
        Modules.get().add(new Pitch40Classic());
        Modules.get().add(new RocketFly());
        Modules.get().add(new com.hunterbuddy.modules.TridentFly());
        Modules.get().add(new HeadingLock());
        Modules.get().add(new AreaLoader());
        Modules.get().add(new GrimAirPlace());
        Modules.get().add(new RotationDetector());
        Modules.get().add(new SignReader());
        Modules.get().add(new SignHistory());
        Modules.get().add(new FlowESP());
        Modules.get().add(new CaveAirESP());
        Modules.get().add(new VanityESP());
        Modules.get().add(new EntityView());
        Modules.get().add(new FlightTrail());
        Modules.get().add(new com.hunterbuddy.modules.DroneCamera());
        Modules.get().add(new com.hunterbuddy.modules.SpeedBlur());
        Modules.get().add(new com.hunterbuddy.modules.Skybox());
        Modules.get().add(new com.hunterbuddy.modules.Pet());


        Modules.get().add(new ElytraAutoFly());
        Modules.get().add(new com.hunterbuddy.modules.Shader());
        Modules.get().add(new FireworkDelay());
        Modules.get().add(new KickAlarm());
        Modules.get().add(new VisualRangeNotifier());
        Modules.get().add(new com.hunterbuddy.modules.TreeJava());
        Modules.get().add(new com.hunterbuddy.modules.messenger.Messenger());
        Commands.add(new com.hunterbuddy.commands.logistics.SorterCommand());
        Commands.add(new com.hunterbuddy.behavior.command.BehaviorCommand());
        Commands.add(new com.hunterbuddy.commands.AreaLoaderReset());
        Commands.add(new com.hunterbuddy.commands.Trails());
        Commands.add(new com.hunterbuddy.commands.MessengerCommand());
        ExperienceTraderModule module = new ExperienceTraderModule(UTILITY_CATEGORY);
        Modules.get().add(module);
        Modules.get().add(new ExperienceTraderStarterModule(UTILITY_CATEGORY, module));
        ModuleToastFeed.INSTANCE.init();
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(HUNT_CATEGORY);
        Modules.registerCategory(VISUALS_CATEGORY);
        Modules.registerCategory(LOGISTICS_CATEGORY);
        Modules.registerCategory(UTILITY_CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.hunterbuddy";
    }
}
