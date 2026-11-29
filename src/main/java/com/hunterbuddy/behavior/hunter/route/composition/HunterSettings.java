package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.bot.ButtonSetting;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeDecision;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterPriors;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.minimap.HunterMinimapHud;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapUiScale;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapScreen;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteReset;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalPolicy;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailKind;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.KeybindSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.utils.misc.Keybind;

public final class HunterSettings {
    static final String BUDGET_KM = "budget-km";
    static final String BUDGET_HOURS = "budget-hours";
    private final Map<String, IntSupplier> integers = new HashMap<>();
    private final Map<String, DoubleSupplier> decimals = new HashMap<>();
    private Setting<Keybind> mapKey;
    private Setting<Double> mapUiScale;
    private Setting<Boolean> waypoints;
    private Setting<Integer> legacyMapRadius;
    private Setting<Integer> legacyMapSize;
    private Setting<Boolean> legacyMapRotate;
    private Setting<Boolean> announcements;
    private Setting<Boolean> autopilot;
    private Setting<Boolean> exitsAtOnce;
    private Setting<Boolean> lavaFallLog;
    private Setting<Boolean> lavaFlowCounted;
    private Setting<Boolean> crossingMeasureLog;
    private Setting<HunterEndAction> endAction;
    private Setting<Boolean> resumeAfterDisconnect;
    private Setting<HunterTrailKind> trailKind;
    private Supplier<String> squareSides;
    private Supplier<String> passageSides;
    private Supplier<String> alertWebhook;
    private Runnable modeChanged = () -> {};
    private Consumer<Runnable> actionRunner = Runnable::run;

    public static HunterSettings defaults() {
        HunterSettings settings = new HunterSettings();
        settings.declare(null);
        settings.registerRegear(null);
        return settings;
    }

    public Keybind mapKey() { return mapKey == null ? Keybind.none() : mapKey.get(); }

    public void register(SettingGroup group) {
        if (waypoints != null) return;
        waypoints = group.add(new BoolSetting.Builder().name("hunter-waypoints").description("Publish only confirmed topology nodes to Xaero.").defaultValue(true).build());
        announcements = group.add(new BoolSetting.Builder().name("hunter-announcements").description("Announce new nodes and changed shadow decisions in chat.")
            .defaultValue(true).build());
        autopilot = group.add(new BoolSetting.Builder().name("hunter-autopilot")
            .description("Follow old trails with the behavior flight stack. Changing mode restarts HunterBot and releases its previous controls.")
            .defaultValue(false).onChanged(value -> modeChanged.run()).build());
        exitsAtOnce = group.add(new BoolSetting.Builder().name("exits-at-once")
            .description("M: test only: inspect a new open exit once, then return to the left branch front")
            .defaultValue(false).build());
        lavaFlowCounted = group.add(new BoolSetting.Builder().name("lava-flow-counted")
            .description("M: lava flow votes in the motif cumulation (the map button Lava flow switches it).")
            .defaultValue(true).build());
        lavaFallLog = group.add(new BoolSetting.Builder().name("lava-fall-log")
            .description("M: measurement only: log the lava columns falling from the Nether roof of every received chunk (reads 8192 blocks per chunk on the client thread).")
            .defaultValue(false).build());
        crossingMeasureLog = group.add(new BoolSetting.Builder().name("crossing-measure-log")
            .description("M: measurement only: log the cut flips and the descents of more than 10 blocks of an air crossing flight (chatty, off by default).")
            .defaultValue(false).build());
        group.add(new ButtonSetting("hunter-reset-route",
            "Forget the current and recent trail routes, saved frontiers, the branch map, the bot routes, saved regear and visited trace in every saved region of this server while HunterBot is stopped.",
            "Reset route", this::resetRoute));
        endAction = group.add(new EnumSetting.Builder<HunterEndAction>().name("hunter-end-action")
            .description("Disconnect or stay connected after an explained HunterBot end.").defaultValue(HunterEndAction.DISCONNECT).build());
        resumeAfterDisconnect = group.add(new BoolSetting.Builder().name("hunter-resume-after-disconnect")
            .description("After a disconnection, resume the run when the game is back instead of stopping. Off by default.").defaultValue(false).build());
        trailKind = group.add(new EnumSetting.Builder<HunterTrailKind>().name("hunter-trail-kind")
            .description("Which trails to follow: both, only 1.12 old trails, or only modern stored trails.").defaultValue(HunterTrailKind.BOTH).build());
        mapKey = group.add(new KeybindSetting.Builder().name("hunter-open-map").description(
            "Open the global trail atlas, even while the module is off. Drag to pan and scroll to zoom.").defaultValue(Keybind.none()).build());
        mapUiScale = group.add(new DoubleSetting.Builder().name("hunter-map-scale")
            .description("Map UI scale: size of the whole map screen, whatever the game interface scale (from 1 to 3, in steps of 0.25).")
            .defaultValue(HunterMapUiScale.MIN).min(HunterMapUiScale.MIN).max(HunterMapUiScale.MAX).sliderRange(HunterMapUiScale.MIN, HunterMapUiScale.MAX).build());
        HunterMapUiScale.bind(mapUiScale::get, mapUiScale::set);
        group.add(new ButtonSetting("hunter-map-screen", "Open the global trail atlas.", "Open map", HunterMapScreen::open));
        group.add(new ButtonSetting("hunter-reset-map", "Clear only this server's global map atlas. Route reset keeps the atlas.", "Reset map", this::resetMap));
        legacyMapRadius = group.add(new IntSetting.Builder().name("hunter-map-zoom").description("Previous minimap radius, used when creating its HUD element.")
            .defaultValue(32).min(4).max(256).visible(() -> false).build());
        legacyMapSize = group.add(new IntSetting.Builder().name("hunter-map-size").description("Previous minimap size, used when creating its HUD element.")
            .defaultValue(192).min(96).max(512).visible(() -> false).build());
        legacyMapRotate = group.add(new BoolSetting.Builder().name("hunter-map-rotate").description("Previous minimap rotation, used when creating its HUD element.")
            .defaultValue(false).visible(() -> false).build());
        group.add(new KeybindSetting.Builder().name("hunter-map-zoom-in").description("Zoom in on the minimap.")
            .defaultValue(Keybind.none()).action(() -> HunterMinimapHud.zoom(-4)).build());
        group.add(new KeybindSetting.Builder().name("hunter-map-zoom-out").description("Zoom out on the minimap.")
            .defaultValue(Keybind.none()).action(() -> HunterMinimapHud.zoom(4)).build());
        declare(group);
    }

    public void registerRegear(SettingGroup group) {
        integer(group, "regear-rockets-min", 128, 0, 4096, "Start regear below this many plain rockets and fill the inventory space allowed by the reserve.");
        integer(group, "regear-elytras-min", 2, 0, 36, "Start regear below this many usable elytras, capped at the elytra goal.");
        integer(group, "regear-elytras-goal", 2, 0, 36, "Refill usable elytras up to this amount.");
        integer(group, "regear-gaps-min", 4, 0, 2304, "Start regear below this many enchanted golden apples, capped at the gaps goal.");
        integer(group, "regear-gaps-goal", 16, 0, 2304, "Refill enchanted golden apples up to this amount.");
        integer(group, "regear-totems-min", 0, 0, 36, "Start regear below this many totems of undying, capped at the totem goal.");
        integer(group, "regear-totems-goal", 0, 0, 36, "Refill totems of undying up to this amount.");
        integer(group, "regear-obsidian-min", 40, 0, 270, "Start regear below this many obsidian blocks, capped at the obsidian goal.");
        integer(group, "regear-obsidian-goal", 128, 0, 270, "Refill obsidian to this amount without going below the portal budget and reserve.");
        integer(group, "regear-ender-chests", 2, 2, 27, "Keep this many ender chests instead of consuming them during regear.");
        integer(group, "regear-max-shulkers", 8, 1, 8, "Use at most this many supply shulkers in one regear.");
        integer(group, "regear-rocket-shulkers", 3, 0, 8, "Use at most this many rocket supply shulkers in one regear.");
        integer(group, "regear-seconds", 600, 60, 3600, "Allow this many seconds for one regear unit.");
        integer(group, "regear-retry-seconds", 30, 1, 3600, "Wait this many seconds before retrying a failed regear when no equipment is left standing.");
        integer(group, "regear-place-delay", 8, 0, 40, "Wait this many ticks between regear block placements.");
        integer(group, "regear-open-delay", 10, 0, 40, "Wait this many ticks before opening a placed shulker or using an opened container.");
        integer(group, "regear-return-attempts", 2, 1, 5, "Allow this many failed landings when flying back to the regear site.");
        integer(group, "regear-return-max-drop", 6, 0, 24, "Allow a drop of at most this many blocks onto the box floor instead of placing an air anchor.");
    }

    private void declare(SettingGroup group) {
        integer(group, BUDGET_KM, 500, 1, 100000, "Stop and land after this many kilometres flown in one HunterBot run. Counted per run, not saved.");
        integer(group, BUDGET_HOURS, 8, 1, 1000, "Stop and land after this many real hours in one HunterBot run. Counted per run, not saved.");
        integer(group, "resume-max-offline-minutes", 15, 1, 60, "After a disconnection, resume only if the interruption was at most this many minutes; otherwise land and stop. Only used when the resume option is on.");
        integer(group, "resume-max-per-hour", 2, 1, 6, "Resume after a disconnection at most this many times in one hour; otherwise land and stop. Only used when the resume option is on.");
        decimal(group, "native-path-distance", 400, 100, 2000, "M: projected native elytra target distance along the trail heading.");
        decimal(group, "modern-heading-turn-limit", 45, 1, 180, "M: maximum modern trail heading change in degrees per second.");
        integer(group, "modern-probe-chunks", 32, 1, 256, "M: distance in chunks from a spent escape point beyond which the point is forgotten.");
        integer(group, "modern-approach-chunks", 32, 1, 256, "M: regular approach distance toward the highway before returning to the approach start.");
        integer(group, "modern-visited-chunks", 3, 1, 8, "M: Chebyshev radius in chunks treated as visited while following a modern trail.");
        integer(group, "modern-corridor-reach", 8, 1, 32, "M: maximum chunk radius around the flown trace treated as visited when the trail corridor is wide.");
        integer(group, "modern-highway-corridor", 192, 16, 1024, "M: modern trail cells within this block distance of a highway are excluded.");
        decimal(group, "crossing-min-angle", 30, 5, 90, "M: minimum angle in degrees between two border groups for the view to count a crossing.");
        integer(group, "crossing-hold-ticks", 40, 1, 400, "M: ticks a changed crossing state must be seen without interruption before the stable crossing state changes.");
        decimal(group, "highway-relevance-blocks", 10000, 200, 30000000,
            "M: block distance from the nearest highway beyond which no highway rule applies: no approach count, no escape, no highway branch and no highway end.");
        integer(group, "modern-end-min-chunks", 16, 1, 256, "M: minimum followed distance in chunks for a first-rank modern trail end.");
        decimal(group, "modern-heading-smoothing", 0.5, 0.05, 1, "M: fraction of the angular difference toward the modern trail average applied at each view.");
        decimal(group, "modern-path-distance", 400, 100, 2000, "M: projected modern trail flight target distance in blocks.");
        integer(group, "modern-follow-chunks", 6, 2, 32, "M: target distance in neighbor steps along the visible trail.");
        integer(group, "modern-memory-chunks", 64, 2, 256, "M: maximum distance in chunks to a forward trail continuation reachable through known terrain.");
        integer(group, "overworld-cruise-y", 150, 64, 300, "M: Overworld cruise height: the height of every native flight goal and the minimum classic cruise height.");
        decimal(group, "native-advance-distance", 160, 64, 350, "M: remaining target distance that advances a continuous native trail flight before landing.");
        decimal(group, "native-turn-angle", 20, 1, 90, "M: heading change in degrees that permits a new native flight target.");
        decimal(group, "native-arrival-distance", 96, 64, 160, "M: finite flight handoff distance before Baritone selects an internal landing destination.");
        decimal(group, "native-min-carrot", 208, 64, 2000,
            "M: shortest distance in blocks from the bot to a native flight goal; 208 is the 160 blocks that advance a flight plus the 48 blocks over which Baritone lands.");
        decimal(group, "native-retarget-min-blocks", 32, 1, 400, "M: blocks the wanted native flight goal must differ from the goal Baritone holds before the goal is sent again.");
        integer(group, "native-retarget-min-ticks", 10, 1, 200, "M: minimum ticks between two native flight goals sent to Baritone.");
        decimal(group, "air-arrival-blocks", 24, 4, 96, "M: horizontal distance in blocks at which a bot flying toward a point counts as arrived.");
        integer(group, "portal-passage-seconds", 30, 5, 120, "M: maximum armed dimension passage duration.");
        integer(group, "portal-stage-seconds", 120, 10, 600, "M: timeout for each portal check stage.");
        integer(group, "portal-obsidian-reserve", 25, 25, 256, "Keep this many obsidian blocks beyond the fourteen-block portal budget.");
        integer(group, "portal-scan-budget", 4096, 256, 16384, "M: world blocks inspected per portal search tick.");
        integer(group, "fallback-reads", 2, 1, 16, "M: seen portals read per tick for the fallback platform signature.");
        integer(group, "fallback-retry-seconds", 30, 1, 600, "M: seconds a seen portal waits for its neighbouring chunks and classification before the fallback read is dropped.");
        integer(group, "fallback-pending", 64, 8, 1024, "Maximum seen portals waiting for the fallback platform read.");
        integer(group, "lava-glide-min-height", 6, 1, 64,
            "M: blocks above the lava surface under which a falling bot stops trying to redeploy its elytra and places an obsidian block instead.");
        decimal(group, "lava-fall-min-speed", 0.5, 0.1, 4,
            "M: downward speed in blocks per tick above which a fall over lava counts as a real fall and takes the bot over from the route.");
        integer(group, "lava-fall-min-gap", 3, 1, 64, "M: blocks above the lava surface above which a fast fall over lava takes the bot over from the route.");
        integer(group, "lava-cushion-health-margin", 4, 0, 20,
            "M: with fire resistance, the lava cushions the fall instead of an obsidian block when the damage of landing on the block reaches the remaining health minus this margin.");
        integer(group, "ascent-handoff-height", 40, 10, 100, "M: height above the ground at which the rocket ascent hands the flight to Baritone.");
        integer(group, "lava-low-flight-blocks", 9, 1, 64, "M: height above a lava column under which a gliding bot logs LAVA_LOW_FLIGHT.");
        integer(group, "lava-low-flight-log-seconds", 5, 1, 600, "M: minimum seconds between two LAVA_LOW_FLIGHT lines.");
        integer(group, "lava-glide-escape-ticks", 10, 1, 200,
            "M: consecutive ticks a gliding bot stays in lava before LAVA_ESCAPE_WHILE_GLIDING is logged; the flight keeps control while gliding.");
        integer(group, "lava-anchor-margin", 8, 0, 64,
            "M: blocks above the lava surface at which the predicted anchor cell must lie for the chestplate cut over lava to be allowed.");
        integer(group, "steady-flight-max-ticks", 40, 1, 400,
            "M: ticks a step outside every flight may hold a steady glide before the bot anchors in the air and the step resumes standing.");
        integer(group, "branch-request-ticks", 1200, 20, 72000, "M: ticks a placed branch request waits before it expires.");
        integer(group, "branch-failure-resumes", 3, 1, 20, "M: times the same branch may fail or stay unreachable before it ends as unreachable.");
        integer(group, "nether-lava-clearance", 24, 0, 96, "M: blocks above the lava surface under which a flight goal in the Nether is never placed.");
        integer(group, "trail-end-confirm-ticks", 10, 1, 200, "M: ticks a seen off-trail cell must block the trail carrot ahead before the branch ends at the visible trail end.");
        integer(group, "crossing-now-chunks", 12, 1, 64,
            "M: chunks around the bot inside which a seen portal or a crossing decided on signs is crossed at once, the current branch being parked.");
        integer(group, "return-arrival-chunks", 8, 1, 64,
            "M: chunks around the return crossing source beyond which a returned arrival flies back toward the source before the return completes.");
        integer(group, "motif-enderman-carry-min-total", 4, 1, 1000, "M: endermen carrying a natural block required in a motif window for a concentrated carry signal.");
        integer(group, "user-portal-start-radius", 512, 16, 4096, "M: blocks around the pilot start inside which an active portal counts as the user's and is never crossed.");
        decimal(group, "user-portal-arrival-radius", 16, 1, 128,
            "M: blocks around the spawn position after the last dimension change inside which a portal is the user's arrival portal.");
        integer(group, "flight-retry-ticks", 40, 1, 1200, "M: ticks a bot standing after a failed flight waits before it flies the same branch again.");
        integer(group, "stalled-wait-ticks", 1200, 60, 72000,
            "M: ticks a bot standing on the ground at its course end waits without moving, with nothing newly received and an unchanged course before the wait fails.");
        integer(group, "stalled-move-blocks", 4, 1, 64, "M: blocks the player may drift while the stalled wait keeps counting.");
        integer(group, "lava-escape-retry-ticks", 20, 1, 200, "M: ticks spent swimming up and forward between two failed lava escape rounds.");
        integer(group, "lava-shore-reach", 2, 1, 4, "M: blocks around the bot searched for a dry standing cell when it is in lava.");
        integer(group, "lava-shore-scan", 256, 32, 4096, "M: cells inspected per tick by the dry standing cell search of a lava escape.");
        integer(group, "found-radius", 128, 16, 512, "M: radius in blocks of the evidence considered for a base or stash.");
        integer(group, "found-stash-storage", 20, 1, 256, "M: storage evidence required for a stash.");
        integer(group, "found-stash-shulkers", 0, 0, 256, "M: placed shulkers required among stash storage evidence.");
        integer(group, "found-base-life", 1, 1, 256, "M: life or decoration evidence required for a base.");
        integer(group, "found-base-support", 10, 1, 256, "M: storage or construction evidence required alongside life or decoration.");
        integer(group, "found-construction-chunks", 4, 1, 64, "M: chunks with player blocks outside the followed trail band required as construction evidence.");
        integer(group, "found-retreat", 256, 128, 2048, "M: distance in blocks from a found site for retreating toward the arrival side before stopping.");
        decimal(group, "stop-width-factor", 1.9, 1, 8, "M: width relative to the per-era median segment width required for a stop point.");
        integer(group, "stop-max-length", 12, 1, 128, "M: maximum widened run length in chunks for a stop point.");
        integer(group, "stop-approach", 16, 1, 64, "M: distance in chunks at which an uninspected stop point is approached.");
        squareSides = text(group, "hunter-portal-sides", "13,15,17",
            "Candidate historical portal square sides, comma separated values from 3 to 31, odd or even; an even side can also come from an odd square whose fringe is still old, which biases the radius estimate; M1 is measured per dimension.");
        alertWebhook = text(group, "hunter-alert-webhook", "",
            "Discord webhook URL for HunterBot alerts: stuck stage, discovery, session end. Empty disables them. Positions are always hidden.");
        passageSides = text(group, "hunter-passage-sides", "7-41",
            "M: side range in chunks, written min-max, of reloaded old chunk blocks read as modern portal passages; the exact preload sides are 21 in the Overworld and 7 in the Nether.");
        decimal(group, "passage-reloaded", 0.9, 0.5, 1, "M: minimum reloaded share of the known old cells inside a passage block.");
        decimal(group, "passage-virgin", 0.7, 0.5, 1, "M: minimum virgin share of the known old cells on the ring around a passage block.");
        integer(group, "passage-min-cells", 16, 1, 1024, "M: minimum known old cells inside a passage block and on its ring.");
        integer(group, "passage-slack", 1, 0, 4, "M: chunks added around the projected source window when the block side is not the exact preload side.");
        integer(group, "passage-weight", 0, -100, 100, "M: score weight for a modern portal passage; 0 until measured.");
        integer(group, "radius-samples", 20, 1, 100000, "M: squares required in a side family 2k+1 and 2k+2 before the search radius remainder is estimated.");
        integer(group, "no-trace-weight", 0, -100, 100, "M: score weight for a 1.12 square without a crossing trail, arrival bump or created frame inside; 0 until measured.");
        integer(group, "analysis-radius", 64, 32, 128, "Local topology radius in chunks.");
        integer(group, "analysis-ticks", 40, 10, 1200, "Ticks between topology snapshots.");
        integer(group, "save-ticks", 200, 20, 2400, "Ticks between atomic memory saves.");
        integer(group, "palette-sections", 3, 1, 24, "M: positive sections for fresh palettes and first-receipt virgin conversion flags.");
        integer(group, "signals-per-region", 256, 16, 4096, "M: maximum presence signal groups per region, keyed by kind and chunk.");
        integer(group, "pending-signals", 256, 16, 4096, "Maximum queued passive signal copies and worker results.");
        integer(group, "live-signal-seconds", 60, 1, 3600, "M: lifetime of live container opening signals only.");
        integer(group, "own-action-seconds", 8, 1, 120, "M: recent own action window for conservative signal exclusion.");
        decimal(group, "own-action-radius", 8, 1, 64, "M: blocks around recent own actions excluded from signals.");
        for (HunterSignal.Kind kind : HunterSignal.Kind.values()) {
            if (kind == HunterSignal.Kind.OVERWORLD_FIRE) continue;
            integer(group, "signal-" + kind.slug() + "-weight", kind.defaultWeight,
                0, 100, "M: passive " + kind.name() + " signal weight.");
        }
        integer(group, "resident-regions", 32, 9, 128, "Maximum resident 32 by 32 chunk regions per dimension; remote data is saved and unloaded.");
        integer(group, "region-loads", 4, 1, 16, "Maximum concurrent region reads.");
        integer(group, "pending-chunks", 128, 16, 1024, "Bound on captured chunk copies waiting for background classification.");
        integer(group, "waiting-passes", 64, 1, 1024, "M: maximum regional merge attempts before an observation is dropped and counted.");
        integer(group, "frontier-read-seconds", 15, 1, 600, "M: minimum interval between saved frontier searches.");
        integer(group, "transit-margin-seconds", 60, 1, 3600, "M: extra time for travel to a remote frontier.");
        decimal(group, "transit-min-speed", 8, 0.1, 100, "M: minimum expected transit speed in blocks per second.");
        decimal(group, "bedrock-agreement", 0.9, 0, 1, "M: agreement threshold for logging contradictory bedrock observations.");
        integer(group, "results-per-tick", 8, 1, 64, "Maximum classified chunk results merged per tick.");
        integer(group, "metadata-per-region", 512, 32, 4096, "Maximum retained segment observations per region.");
        integer(group, "known-perimeter", 16, 4, 128, "M: minimum observed cells on a square perimeter before estimating isolation.");
        integer(group, "node-budget", 64, 8, 512, "Maximum changed or nearby nodes evaluated per update.");
        integer(group, "acquire-seconds", 60, 5, 600, "M: timeout for acquiring a private old trail or a saved frontier.");
        integer(group, "acquire-band-chunks", 3, 1, 16, "M: chunks a trail band must continue ahead of the player in the look direction to start on it.");
        integer(group, "transition-seconds", 180, 10, 3600, "M: maximum time for a branch transfer, continuation search or recovery.");
        integer(group, "branch-attempts", 3, 1, 10, "M: visits to a branch that order its resumption; fewer visits resume first and no count ever excludes a branch.");
        integer(group, "line-vertex-skips", 3, 1, 10, "M: consecutive vertices a drawn line may skip before it is abandoned.");
        integer(group, "memory-delay-ms", 100, 0, 30000, "M: maximum arrival delay for a memory timing estimate.");
        integer(group, "generation-delay-ms", 750, 1, 60000, "M: minimum arrival delay for a generation timing estimate.");
        integer(group, "min-hits", 5, 3, 128, "M: minimum centerline hits per segment.");
        integer(group, "min-span", 30, 4, 128, "M: minimum segment span in chunks.");
        integer(group, "min-width-samples", 5, 1, 512, "M: independent complete cross sections before estimating historical view distance.");
        integer(group, "min-gap", 3, 1, 32, "M: minimum tolerated gap length in chunks.");
        integer(group, "hub-segments", 6, 3, 64, "M: incident segments required for a hub in at least three quadrants.");
        integer(group, "hub-radius", 16, 2, 64, "M: radius in chunks for grouping incoming hub segments.");
        integer(group, "fresh-max-age-seconds", 60, 1, 3600, "M: maximum observation age for a fresh presence score.");
        integer(group, "player-radius", 48, 1, 512, "M: nearby player radius that suppresses shadow checks.");
        integer(group, "player-cooldown-seconds", 60, 1, 3600, "M: shadow check suppression after seeing a nearby player.");
        integer(group, "remote-blocks", 1000, 16, 100000, "M: minimum Nether distance from axes and hubs for endpoint checks.");
        decimal(group, "max-residual", 2, 0.1, 16, "M: maximum local line fit residual in chunks.");
        decimal(group, "gap-multiplier", 3, 1, 10, "M: tolerated gap multiplier over the measured median.");
        decimal(group, "isolation", 0.6, 0.51, 1, "M: minimum nonmatching fraction among known square perimeter cells.");
        decimal(group, "dense-old-ratio", 0.8, 0.1, 1, "M: old chunk density above which no trail junctions or endpoints are inferred.");
        decimal(group, "virgin-priority", 4, 0, 100, "M: frontier priority bonus for segments dominated by first-load virgin old chunks.");
        decimal(group, "highway-tolerance", 16, 0, 256, "M: block distance from a known highway treated as public traffic.");
        decimal(group, "highway-follow-ratio", 0.8, 0.5, 1, "M: centerline fraction near a highway that makes an entire segment public.");
        decimal(group, "departure-priority", 8, 0, 100, "M: frontier priority bonus for the end leading away from a highway.");
        decimal(group, "crossing-angle", 30, 5, 90, "M: minimum distinct branch angle in degrees.");
        decimal(group, "width-axis-angle", 1, 0, 10, "M: maximum angle from an axis for historical view distance calibration.");
        decimal(group, "high-probability", 0.8, 0, 1, "M: prior probability of a linked-square portal class.");
        decimal(group, "unlinked-square-probability", 0.35, 0, 1, "M: prior probability of an unlinked square portal class.");
        decimal(group, "crossing-gain-seconds", 1000, 0, 10000, "M: value of a successful portal crossing, in seconds of trail following.");
        decimal(group, "crossing-cost-seconds", 300, 0, 10000, "M: starting cost of a portal crossing, in seconds, until measured crossings replace it.");
        decimal(group, "crossing-move-seconds-per-block", 0.03, 0, 1, "M: detour cost in seconds per block.");
        decimal(group, "public-multiplier", 0.3, 0, 1, "M: score and crossing probability multiplier for axes and hubs.");
        decimal(group, "prior-strength", 4, 1, 100, "M: pseudo-observations behind each crossing class prior.");
        decimal(group, "learning-optimism", 1, 0, 4, "M: standard deviations added to the learned crossing class mean.");
        integer(group, "cost-min-samples", 3, 1, 100, "M: measured crossings required before their median replaces the starting cost.");
        integer(group, "cost-window", 15, 1, 100, "M: latest measured crossings used for the median cost.");
        integer(group, "census-log-seconds", 300, 10, 86400, "M: seconds between two trail census log lines.");
        integer(group, "simulation-chunks", 8, 2, 32, "M: chunk radius around the bot in which entities are simulated by the server.");
        integer(group, "enderman-pickup-seconds", 5, 1, 600, "M: seconds near an enderman before its carried block may have been taken during our presence.");
        integer(group, "motif-window-chunks", 1, 1, 4, "M: chunk radius of the window that groups player signals into one motif.");
        integer(group, "motif-max-chunks", 3, 1, 9, "M: chunks of a motif window that may carry a concentrated signal.");
        decimal(group, "motif-concentration-factor", 4, 1, 100, "M: times the trail median per chunk required for a concentrated signal.");
        integer(group, "census-min-chunks", 16, 1, 10000,
            "M: trail chunks carrying a signal kind outside the motif window required before the trail median replaces the absolute minimum.");
        integer(group, "motif-mob-mass-min-total", 8, 1, 1000, "M: monsters required in a motif window for a concentrated mob mass.");
        integer(group, "motif-lava-flow-min-total", 12, 1, 1000, "M: flowing lava positions required in a motif window for a concentrated lava flow.");
        integer(group, "motif-cumul-threshold", 5, 1, 100, "M: summed signal weights required from at least two cumulated signal types.");
        integer(group, "motif-min-separation-blocks", 32, 1, 1024, "M: Nether blocks required between a motif and an earlier crossing, scaled by eight in the Overworld.");
        for (Map.Entry<String, Double> prior : HunterPriors.defaultValues().entrySet()) {
            decimal(group, "prior-" + prior.getKey(), prior.getValue(), 0, 1, "M: prior probability of the " + prior.getKey() + " crossing class.");
        }
        integer(group, "fresh-weight", 5, 0, 100, "M: weight for estimated fresh chunks of another observer.");
        integer(group, "square-weight", 4, 0, 100, "M: weight for an isolated historical portal square.");
        integer(group, "end-weight", 3, 0, 100, "M: weight for a confirmed remote endpoint.");
        integer(group, "geometry-weight", 1, 0, 100, "M: weight for a geometric junction.");
        integer(group, "portal-weight", 4, 0, 100, "M: weight for an observed active portal.");
        decimal(group, "group-heading-degrees", 20, 1, 90, "M: largest heading difference in degrees between two trails of a parallel group.");
        decimal(group, "group-distance-blocks", 1500, 100, 100000,
            "M: largest distance in blocks between two parallel trails, and between a convergence point and each trail of its group.");
        integer(group, "group-min-segments", 2, 2, 64, "M: unfollowed segments required to form a group.");
        integer(group, "group-segment-cap", 400, 10, 4000, "M: nearest unfollowed segments compared pairwise when looking for groups.");
        integer(group, "group-separation-chunks", 4, 1, 32, "M: chunks two segments must stay apart to count as distinct trails of a group.");
        integer(group, "group-xaero-chunks", 256, 16, 2048, "M: chunk radius around the bot of the XaeroPlus window read for groups.");
        integer(group, "xaero-busy-millis", 200, 0, 5000, "M: milliseconds the read-only XaeroPlus database read waits for a lock before giving up.");
        integer(group, "group-plan-seconds", 60, 5, 600, "M: timeout for reading saved segments and the XaeroPlus window and choosing a group.");
        integer(group, "group-flight-seconds", 1800, 60, 7200, "M: timeout of the flight toward a chosen island or group.");
        integer(group, "survey-max-blocks", 30000, 1000, 1000000, "M: length in blocks of one straight survey flight.");
        integer(group, "survey-probe-blocks", 256, 16, 4096, "M: distance in blocks at which candidate survey headings are compared for their clearance from the highways.");
        decimal(group, "survey-turn-degrees", 45, 0, 180, "M: heading change in degrees between two survey rounds.");
        integer(group, "survey-scan-ticks", 20, 1, 1200, "M: ticks between two looks for groups and trails during a survey flight.");
        integer(group, "survey-seconds", 1800, 60, 7200, "M: timeout of one survey flight.");
    }

    private void integer(SettingGroup group, String name, int value, int min, int max, String description) {
        if (group == null) {
            integers.put(name, () -> value);
            return;
        }
        Setting<Integer> setting = group.add(new IntSetting.Builder().name(meteorName(name)).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max).build());
        integers.put(name, setting::get);
    }

    private void decimal(SettingGroup group, String name, double value, double min, double max, String description) {
        if (group == null) {
            decimals.put(name, () -> value);
            return;
        }
        Setting<Double> setting = group.add(new DoubleSetting.Builder().name("hunter-" + name).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max).build());
        decimals.put(name, setting::get);
    }

    private Supplier<String> text(SettingGroup group, String name, String value, String description) {
        if (group == null) return () -> value;
        Setting<String> setting = group.add(new StringSetting.Builder().name(name).description(description).defaultValue(value).build());
        return setting::get;
    }

    public String alertWebhook() { return alertWebhook == null ? "" : alertWebhook.get(); }

    public int integer(String name) {
        return integers.get(name).getAsInt();
    }

    public static String meteorName(String name) { return "hunter-" + name; }

    public void initializeMap(HunterMinimapHud panel) {
        if (legacyMapSize != null) panel.initialize(legacyMapSize.get(), legacyMapRadius.get(), legacyMapRotate.get());
    }

    public double decimal(String name) {
        return decimals.get(name).getAsDouble();
    }

    public boolean waypoints() {
        return waypoints.get();
    }

    public boolean announcements() {
        return announcements.get();
    }

    public boolean autopilot() {
        return autopilot != null && autopilot.get();
    }

    public boolean lavaFlowCounted() { return lavaFlowCounted == null || lavaFlowCounted.get(); }

    public void switchLavaFlow() { if (lavaFlowCounted != null) lavaFlowCounted.set(!lavaFlowCounted.get()); }

    public boolean lavaFallLog() { return lavaFallLog != null && lavaFallLog.get(); }

    public boolean crossingMeasureLog() { return crossingMeasureLog != null && crossingMeasureLog.get(); }

    public boolean exitsAtOnce() { return exitsAtOnce != null && exitsAtOnce.get(); }

    public HunterEndAction endAction() { return endAction.get(); }
    public boolean resumeAfterDisconnect() { return resumeAfterDisconnect != null && resumeAfterDisconnect.get(); }
    public HunterResumeDecision.Limits resumeLimits() { return new HunterResumeDecision.Limits(integer("resume-max-offline-minutes"), integer("resume-max-per-hour")); }
    public HunterTrailKind trailKind() { return trailKind.get(); }

    public void actionRunner(Consumer<Runnable> runner) { actionRunner = runner; }
    public void resetRoute() { actionRunner.accept(HunterRouteReset::request); }
    public void resetMap() { actionRunner.accept(HunterAtlasMaps::resetCurrent); }

    public void modeChanged(Runnable changed) {
        modeChanged = changed;
    }

    public HunterTuning tuning() {
        int[] passage = passageRange();
        return new HunterTuning(integer("analysis-radius"), integer("min-hits"), integer("min-span"),
            decimal("max-residual"), integer("min-width-samples"), integer("min-gap"), decimal("gap-multiplier"),
            decimal("isolation"), integer("hub-segments"), decimal("crossing-angle"), integer("remote-blocks"),
            decimal("public-multiplier"), integer("fresh-weight"), integer("square-weight"),
            integer("end-weight"), integer("geometry-weight"), integer("portal-weight"),
            integer("fresh-max-age-seconds") * 1000L, integer("hub-radius"), decimal("width-axis-angle"),
            portalSides(),
            integer("known-perimeter"), decimal("dense-old-ratio"), decimal("virgin-priority"),
            decimal("highway-tolerance"), decimal("highway-follow-ratio"), decimal("departure-priority"),
            integer("no-trace-weight"), passage[0], passage[1], decimal("passage-reloaded"), decimal("passage-virgin"),
            integer("passage-min-cells"), integer("passage-slack"), integer("passage-weight"),
            decimal("stop-width-factor"), integer("stop-max-length"));
    }

    public HunterSignalPolicy signalPolicy() {
        Map<HunterSignal.Kind, Integer> weights = new EnumMap<>(HunterSignal.Kind.class);
        for (HunterSignal.Kind kind : HunterSignal.Kind.values()) weights.put(kind, kind == HunterSignal.Kind.OVERWORLD_FIRE ? 0
            : integer("signal-" + kind.slug() + "-weight"));
        return new HunterSignalPolicy(weights, integer("live-signal-seconds") * 1000L, integer("signals-per-region"),
            integer("own-action-seconds") * 1000L, decimal("own-action-radius"));
    }

    private java.util.List<Integer> portalSides() {
        var sides = Arrays.stream(squareSides.get().split(",")).map(String::trim).filter(value -> value.matches("[0-9]{1,2}"))
            .map(Integer::parseInt).filter(side -> side >= 3 && side <= 31)
            .distinct().sorted(Comparator.reverseOrder()).toList();
        return sides.isEmpty() ? java.util.List.of(17, 15, 13) : sides;
    }

    private int[] passageRange() {
        String[] range = passageSides.get().trim().split("\\s*-\\s*");
        if (range.length == 2 && range[0].matches("[0-9]{1,2}") && range[1].matches("[0-9]{1,2}")) {
            int low = Integer.parseInt(range[0]);
            int high = Integer.parseInt(range[1]);
            if (low >= 3 && low <= high && high <= 63) return new int[] {low, high};
        }
        return new int[] {7, 41};
    }
}
