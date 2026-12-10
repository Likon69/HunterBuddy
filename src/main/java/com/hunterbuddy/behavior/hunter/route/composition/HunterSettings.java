package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.bot.ButtonSetting;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeDecision;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterPriors;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.minimap.HunterMinimapHud;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapUiScale;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayers;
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
    private Setting<Boolean> showAdvanced;
    private Setting<Boolean> exitsAtOnce;
    private Setting<Boolean> lavaFallLog;
    private Setting<Boolean> hunterDiagnostics;
    private Setting<Boolean> lavaFlowCounted;
    private Setting<Boolean> seenPortalsChecked;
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
        showAdvanced = group.add(new BoolSetting.Builder().name("hunter-show-advanced")
            .description("Show advanced HunterBot tuning and diagnostics, and also the gate slots, the plugins and FarmerBuddy; changes display only.")
            .defaultValue(false).build());
        waypoints = group.add(new BoolSetting.Builder().name("hunter-waypoints").description("Publish only confirmed trail nodes as Xaero waypoints; off publishes none.").defaultValue(true).build());
        announcements = group.add(new BoolSetting.Builder().name("hunter-announcements").description("Announce new trail nodes and changed decisions in the game chat; off keeps the chat quiet.")
            .defaultValue(true).build());
        autopilot = group.add(new BoolSetting.Builder().name("hunter-autopilot")
            .description("Follow old trails with the flight system; changing it restarts HunterBot and releases its previous controls.")
            .defaultValue(true).onChanged(value -> modeChanged.run()).build());
        exitsAtOnce = group.add(new BoolSetting.Builder().name("exits-at-once")
            .description("Visit each new open exit once as soon as it appears, then go back to the front of the branch that was left; off keeps following the current branch first.")
            .defaultValue(false).build());
        lavaFlowCounted = group.add(new BoolSetting.Builder().name("lava-flow-counted")
            .description("Count lava flows as signals when grouping clues; the Lava flow button on the map switches the same option.")
            .defaultValue(true).build());
        seenPortalsChecked = group.add(new BoolSetting.Builder().name("seen-portals-checked")
            .description("Check seen portals as crossing candidates; the Seen portals button on the map switches the same option.")
            .defaultValue(true).build());
        hunterDiagnostics = group.add(new BoolSetting.Builder().name("hunter-diagnostics")
            .description("Development traces (goals, clusters, windows, signals, timings); off by default. When on they are also written to bounded trace files; lava-fall-log only writes when this is on too.")
            .defaultValue(false).visible(this::showAdvanced).build());
        HunterDiagnostics.source(() -> hunterDiagnostics.get());
        lavaFallLog = group.add(new BoolSetting.Builder().name("lava-fall-log")
            .description("Measurement aid: write to the log the lava columns falling from the Nether roof of every received chunk; it reads 8192 blocks per chunk, so leave it off.")
            .defaultValue(false).visible(this::showAdvanced).build());
        crossingMeasureLog = group.add(new BoolSetting.Builder().name("crossing-measure-log")
            .description("Measurement aid: write to the log the cut flips and the descents of more than 10 blocks during an air crossing; it writes a lot, so leave it off.")
            .defaultValue(false).visible(this::showAdvanced).build());
        group.add(new ButtonSetting("hunter-reset-route",
            "Forget the current and recent routes, saved frontiers, branch map, saved refills and visited trace in every saved region of this server; only works while HunterBot is stopped.",
            "Reset route", this::resetRoute));
        endAction = group.add(new EnumSetting.Builder<HunterEndAction>().name("hunter-end-action")
            .description("What to do after HunterBot ends a run with an explained reason: disconnect or stay connected.").defaultValue(HunterEndAction.DISCONNECT).build());
        resumeAfterDisconnect = group.add(new BoolSetting.Builder().name("hunter-resume-after-disconnect")
            .description("After a disconnection, resume the run when the game is back instead of stopping; off by default, bounded by the resume limits below.").defaultValue(false).build());
        trailKind = group.add(new EnumSetting.Builder<HunterTrailKind>().name("hunter-trail-kind")
            .description("Which trails to follow: both kinds, only old 1.12 trails, or only modern stored trails.").defaultValue(HunterTrailKind.BOTH).build());
        mapKey = group.add(new KeybindSetting.Builder().name("hunter-open-map").description(
            "Key that opens the global trail map, even while the module is off; drag to move and scroll to zoom.").defaultValue(Keybind.none()).build());
        mapUiScale = group.add(new DoubleSetting.Builder().name("hunter-map-scale")
            .description("Size of the whole map screen from 1 to 3 in steps of 0.25, whatever the game interface scale; higher makes everything bigger.")
            .defaultValue(HunterMapUiScale.MIN).min(HunterMapUiScale.MIN).max(HunterMapUiScale.MAX).sliderRange(HunterMapUiScale.MIN, HunterMapUiScale.MAX).build());
        HunterMapUiScale.bind(mapUiScale::get, mapUiScale::set);
        registerMapLayers(group);
        group.add(new ButtonSetting("hunter-map-screen", "Open the global trail map.", "Open map", HunterMapScreen::open));
        group.add(new ButtonSetting("hunter-reset-map", "Clear only this server's global map; resetting the route keeps the map.", "Reset map", this::resetMap));
        legacyMapRadius = group.add(new IntSetting.Builder().name("hunter-map-zoom").description("Radius in blocks of the previous minimap, used when its overlay element is created; higher shows a wider area.")
            .defaultValue(HunterMinimapHud.DEFAULT_RADIUS).min(4).max(256).visible(() -> false).build());
        legacyMapSize = group.add(new IntSetting.Builder().name("hunter-map-size").description("Size in pixels of the previous minimap, used when its overlay element is created; higher draws a larger minimap.")
            .defaultValue(192).min(96).max(512).visible(() -> false).build());
        legacyMapRotate = group.add(new BoolSetting.Builder().name("hunter-map-rotate").description("Whether the previous minimap rotates with the player, used when its overlay element is created.")
            .defaultValue(false).visible(() -> false).build());
        group.add(new KeybindSetting.Builder().name("hunter-map-zoom-in").description("Key that zooms the minimap in.")
            .defaultValue(Keybind.none()).action(() -> HunterMinimapHud.zoom(-4)).build());
        group.add(new KeybindSetting.Builder().name("hunter-map-zoom-out").description("Key that zooms the minimap out.")
            .defaultValue(Keybind.none()).action(() -> HunterMinimapHud.zoom(4)).build());
        declare(group);
    }

    private void registerMapLayers(SettingGroup group) {
        Map<HunterMapLayers.Layer, Setting<Boolean>> preferences = new EnumMap<>(HunterMapLayers.Layer.class);
        for (HunterMapLayers.Layer layer : HunterMapLayers.Layer.values()) {
            Setting<Boolean> setting = group.add(new BoolSetting.Builder().name(layer.settingName())
                .description("Large Hunter map layer visibility; controlled by the Layers menu.")
                .defaultValue(layer.defaultShown()).visible(() -> false).build());
            preferences.put(layer, setting);
        }
        HunterMapLayers.bind(preferences);
    }

    public void registerRegear(SettingGroup group) {
        integer(group, "regear-rockets-min", 128, 0, 4096, "Number of plain rockets below which HunterBot goes to refill its supplies; a higher value refills earlier.");
        integer(group, "regear-elytras-min", 2, 0, 36, "Number of usable elytras below which HunterBot refills (never above the elytra target); a higher value refills earlier.");
        integer(group, "regear-elytras-goal", 3, 0, 36, "Number of usable elytras HunterBot tries to carry after a refill.");
        integer(group, "regear-gaps-min", 5, 0, 2304, "Number of enchanted golden apples below which HunterBot refills (never above the golden apple target); a higher value refills earlier.");
        integer(group, "regear-gaps-goal", 32, 0, 2304, "Number of enchanted golden apples HunterBot tries to carry after a refill.");
        integer(group, "regear-totems-min", 1, 0, 36, "Number of totems of undying below which HunterBot refills (never above the totem target); 0 ignores totems.");
        integer(group, "regear-totems-goal", 3, 0, 36, "Number of totems of undying HunterBot tries to carry after a refill; 0 ignores totems.");
        integer(group, "regear-obsidian-min", 40, 0, 270, "Number of obsidian blocks below which HunterBot refills (never above the obsidian target); a higher value refills earlier.");
        integer(group, "regear-obsidian-goal", 128, 0, 270, "Number of obsidian blocks HunterBot tries to carry after a refill, always keeping what portals and the reserve need.");
        integer(group, "regear-ender-chests", 2, 2, 27, "Number of ender chests HunterBot keeps untouched during a refill instead of using them.");
        integer(group, "regear-ender-chests-goal", 64, 0, 64, "Number of ender chests HunterBot tries to carry after a refill, the untouched reserve included.");
        integer(group, "regear-max-shulkers", 8, 1, 8, "Largest number of supply shulker boxes HunterBot uses in one refill; a lower value makes refills shorter but smaller.");
        integer(group, "regear-rocket-shulkers", 3, 0, 8, "Largest number of rocket shulker boxes HunterBot uses in one refill; 0 uses none.");
        integer(group, "regear-seconds", 600, 60, 3600, "Seconds allowed for one refill before it counts as failed; a higher value is more patient with slow servers.");
        integer(group, "regear-retry-seconds", 30, 1, 3600, "Seconds HunterBot waits before trying a failed refill again when it has no equipment left standing.");
        integer(group, "regear-place-delay", 8, 0, 40, "Game ticks (20 per second) between two blocks placed during a refill; a higher value is slower but safer on a laggy server.");
        integer(group, "regear-open-delay", 10, 0, 40, "Game ticks HunterBot waits before opening a placed shulker box or using an open container; a higher value is slower but safer on a laggy server.");
        integer(group, "regear-return-attempts", 2, 1, 5, "Number of failed landings tolerated when flying back to the refill spot before giving up.");
        integer(group, "regear-return-max-drop", 6, 0, 24, "Largest drop in blocks HunterBot accepts onto the refill floor instead of building a platform in the air; a higher value saves obsidian but lands harder.");
    }

    private void declare(SettingGroup group) {
        integer(group, BUDGET_KM, 1000, 1, 100000, "Kilometres flown in one run after which HunterBot lands and stops; counted for the current run only and not saved.");
        integer(group, BUDGET_HOURS, 12, 1, 1000, "Real hours in one run after which HunterBot lands and stops; counted for the current run only and not saved.");
        integer(group, "resume-max-offline-minutes", 15, 1, 60, "Longest disconnection in minutes after which HunterBot still resumes; a longer one makes it land and stop. Used only when resume after disconnection is on.");
        integer(group, "resume-max-per-hour", 2, 1, 6, "Largest number of resumes allowed in one hour; beyond it HunterBot lands and stops. Used only when resume after disconnection is on.");
        decimal(group, "native-path-distance", 400, 100, 2000, "Distance in blocks ahead along the trail direction at which the native elytra flight aims; higher flies longer legs, lower corrects the course more often.");
        decimal(group, "modern-heading-turn-limit", 45, 1, 180, "Largest turn in degrees per second the bot may make while following a modern trail; lower is smoother, higher reacts faster to bends.");
        integer(group, "modern-probe-chunks", 32, 1, 256, "Distance in chunks from a used escape point beyond which that point is forgotten; higher remembers escape points longer.");
        integer(group, "modern-approach-chunks", 32, 1, 256, "Distance in chunks the bot flies toward a highway before returning to where it started the approach; higher probes farther.");
        integer(group, "modern-visited-chunks", 3, 1, 8, "Radius in chunks around the bot counted as already visited while following a modern trail; higher skips more nearby ground.");
        integer(group, "modern-corridor-reach", 8, 1, 32, "Largest radius in chunks around the flown path counted as visited when the trail is wide; higher covers wide trails with fewer passes.");
        integer(group, "modern-highway-corridor", 192, 16, 1024, "Distance in blocks from a highway within which modern trail cells are ignored as public traffic; higher ignores more.");
        decimal(group, "crossing-min-angle", 30, 5, 90, "Smallest angle in degrees between two border groups for the view to count as a dimension crossing; higher accepts only clear crossings.");
        integer(group, "crossing-hold-ticks", 40, 1, 400, "Game ticks (20 per second) a new crossing state must stay visible before it replaces the stable one; higher is steadier but slower to react.");
        decimal(group, "highway-relevance-blocks", 10000, 200, 30000000,
            "Distance in blocks from the nearest highway beyond which no highway rule applies; lower makes highway rules local.");
        integer(group, "modern-end-min-chunks", 16, 1, 256, "Shortest followed distance in chunks for a modern trail end to rank first; higher ignores short trail stubs.");
        decimal(group, "modern-heading-smoothing", 0.5, 0.05, 1, "Share (0 to 1) of the difference to the average trail heading corrected at each view; higher turns faster, lower is smoother.");
        decimal(group, "modern-path-distance", 400, 100, 2000, "Distance in blocks ahead at which a modern trail flight aims; higher flies longer legs, lower corrects more often.");
        integer(group, "modern-follow-chunks", 6, 2, 32, "Number of visible trail steps ahead the bot aims for while following a modern trail; higher looks farther ahead.");
        integer(group, "modern-memory-chunks", 64, 2, 256, "Largest distance in chunks to a trail continuation that can be reached through known terrain; higher accepts farther continuations.");
        integer(group, "overworld-cruise-y", 150, 64, 300, "Height in blocks at which HunterBot cruises in the Overworld and the lowest height it accepts for classic flight; higher flies above more terrain.");
        decimal(group, "native-advance-distance", 160, 64, 350, "Remaining distance in blocks to the flight target at which a continuous native trail flight moves on before landing; higher moves on later.");
        decimal(group, "native-turn-angle", 20, 1, 90, "Heading change in degrees that allows a new native flight target; lower retargets on small bends, higher only on clear turns.");
        decimal(group, "native-arrival-distance", 96, 64, 160, "Distance in blocks from the target at which the native flight hands over to a landing; higher starts landing earlier.");
        decimal(group, "native-min-carrot", 208, 64, 2000,
            "Shortest distance in blocks between the bot and a native flight target; higher keeps the target farther away.");
        decimal(group, "native-retarget-min-blocks", 32, 1, 400, "Blocks the wanted flight target must move before a new target is sent to the flight controller; higher sends fewer updates.");
        integer(group, "native-retarget-min-ticks", 10, 1, 200, "Game ticks (20 per second) between two flight targets sent to the flight controller; higher sends fewer updates.");
        decimal(group, "air-arrival-blocks", 24, 4, 96, "Horizontal distance in blocks at which a bot flying toward a point counts as arrived; higher is more forgiving.");
        integer(group, "portal-passage-seconds", 30, 5, 120, "Longest time in seconds a dimension passage may stay armed; higher waits longer for a slow portal.");
        integer(group, "portal-stage-seconds", 120, 10, 600, "Seconds allowed for each step of a portal crossing before it fails; higher is more patient.");
        integer(group, "portal-obsidian-reserve", 25, 25, 256, "Obsidian blocks kept in reserve on top of the fourteen needed for a portal; higher keeps more spare.");
        integer(group, "portal-scan-budget", 4096, 256, 16384, "World blocks inspected per tick while searching for a portal; higher finds portals faster but costs more performance.");
        integer(group, "fallback-reads", 2, 1, 16, "Seen portals read per tick by the fallback platform check; higher is faster but costs more performance.");
        integer(group, "fallback-retry-seconds", 30, 1, 600, "Seconds a seen portal waits for its neighbouring chunks before the fallback read is dropped; higher waits longer for chunks to load.");
        integer(group, "fallback-pending", 64, 8, 1024, "Largest number of seen portals waiting for the fallback platform check; higher remembers more, lower saves memory.");
        integer(group, "lava-glide-min-height", 6, 1, 64,
            "Height in blocks above lava under which a falling bot stops trying to open its elytra and places an obsidian block instead; higher switches to obsidian earlier.");
        decimal(group, "lava-fall-min-speed", 0.5, 0.1, 4,
            "Downward speed in blocks per tick above which a fall over lava counts as a real fall and takes over from the route; lower reacts to slower falls.");
        integer(group, "lava-fall-min-gap", 3, 1, 64, "Height in blocks above lava beyond which a fast fall over lava takes over from the route; higher reacts only to higher falls.");
        integer(group, "lava-cushion-health-margin", 4, 0, 20,
            "Health points kept in reserve when deciding whether fire resistance lets lava cushion the fall instead of an obsidian block; higher uses obsidian more often.");
        integer(group, "ascent-handoff-height", 40, 10, 100, "Height in blocks above the ground at which the rocket ascent hands the flight to the flight controller; higher climbs longer by rocket.");
        integer(group, "lava-low-flight-blocks", 9, 1, 64, "Height in blocks above a lava column under which low flight is written to the log; higher warns more often.");
        integer(group, "lava-low-flight-log-seconds", 5, 1, 600, "Shortest time in seconds between two low flight over lava log lines; higher writes fewer lines.");
        integer(group, "lava-glide-escape-ticks", 10, 1, 200,
            "Game ticks (20 per second) a gliding bot may stay in lava before it is written to the log; the flight keeps control while gliding.");
        integer(group, "lava-sink-escape-ticks", 60, 1, 600,
            "Game ticks (20 per second) spent in lava before the lava escape takes over from the flight, so Baritone can take off from the lava first; higher gives Baritone more time.");
        integer(group, "lava-stop-previous", 8, 2, 32, "Number of earlier lava carrier chunks along the same trail branch a lava stop is judged against; higher needs a longer history.");
        integer(group, "lava-stop-min-judged", 3, 1, 32, "Fewest of those earlier chunks that must still have hanging lava for a stop to be judged; lower judges in more places.");
        integer(group, "lava-stop-min-suspended", 6, 1, 32, "Fewest of those earlier chunks with hanging lava needed to flag a stop; higher flags fewer stops.");
        decimal(group, "lava-stop-height-factor", 2, 1, 10, "How many times the median fall of the hanging lava the finished flow must be tall to flag a stop; higher is stricter.");
        integer(group, "lava-stop-min-height", 8, 1, 127, "Smallest height in blocks of a finished lava flow that can flag a stop; higher is stricter.");
        integer(group, "lava-anchor-margin", 8, 0, 64,
            "Height in blocks above lava at which the predicted landing cell must lie for the chestplate cut over lava to be allowed; higher is safer but allows fewer cuts.");
        integer(group, "steady-flight-max-ticks", 40, 1, 400,
            "Game ticks (20 per second) a step outside normal flight may hold a steady glide before the bot anchors in the air; higher glides longer.");
        integer(group, "branch-request-ticks", 1200, 20, 72000, "Game ticks (20 per second) a placed branch request waits before it expires; higher keeps requests longer.");
        integer(group, "branch-failure-resumes", 3, 1, 20, "Number of times the same branch may fail or stay unreachable before it ends as unreachable; higher retries more.");
        integer(group, "nether-lava-clearance", 24, 0, 96, "Height in blocks above lava under which no Nether flight goal is ever placed; higher keeps goals farther from lava.");
        integer(group, "trail-end-confirm-ticks", 10, 1, 200, "Game ticks (20 per second) an off-trail cell must block the way ahead before the branch ends at the visible trail end; higher is slower but surer.");
        integer(group, "crossing-now-chunks", 12, 1, 64,
            "Radius in chunks around the bot inside which a seen portal is crossed at once and the current branch is parked; higher crosses sooner.");
        integer(group, "return-arrival-chunks", 8, 1, 64,
            "Radius in chunks around the return portal beyond which the bot flies back toward it before the return counts as done; higher accepts a looser return.");
        integer(group, "motif-enderman-carry-min-total", 4, 1, 1000, "Number of endermen carrying a natural block needed in one area to count as a signal; higher needs more endermen.");
        integer(group, "user-portal-start-radius", 512, 16, 4096, "Radius in blocks around the start point inside which an active portal is treated as the player's own and never used; higher protects a larger area.");
        decimal(group, "user-portal-arrival-radius", 16, 1, 128,
            "Radius in blocks around the arrival point after the last dimension change inside which a portal is treated as the arrival portal; higher covers more.");
        integer(group, "flight-retry-ticks", 40, 1, 1200, "Game ticks (20 per second) the bot waits after a failed flight before flying the same branch again; higher waits longer.");
        integer(group, "stalled-wait-ticks", 1200, 60, 72000,
            "Game ticks (20 per second) the bot may stand idle at the end of its course, with nothing new, before the wait counts as failed; higher waits longer.");
        integer(group, "stalled-move-blocks", 4, 1, 64, "Blocks the player may drift while an idle wait keeps counting; higher tolerates more drift.");
        integer(group, "lava-escape-retry-ticks", 20, 1, 200, "Game ticks (20 per second) spent swimming between two failed lava escape rounds; higher pauses longer between rounds.");
        integer(group, "lava-shore-reach", 2, 1, 4, "Radius in blocks searched for a dry standing cell when the bot is in lava; higher searches farther.");
        integer(group, "lava-shore-scan", 256, 32, 4096, "Cells inspected per tick when searching for a dry standing cell after falling in lava; higher is faster but costs more performance.");
        integer(group, "found-radius", 128, 16, 512, "Radius in blocks around a candidate whose evidence is considered for a base or stash; higher gathers more evidence.");
        integer(group, "found-stash-storage", 20, 1, 256, "Number of storage blocks needed as evidence to call a place a stash; higher is stricter.");
        integer(group, "found-stash-shulkers", 0, 0, 256, "Number of placed shulker boxes among that storage evidence needed to call a place a stash; 0 does not require any.");
        integer(group, "found-base-life", 1, 1, 256, "Number of life or decoration blocks needed as evidence to call a place a base; higher is stricter.");
        integer(group, "found-base-support", 10, 1, 256, "Number of storage or construction blocks needed together with life or decoration blocks to call a place a base; higher is stricter.");
        integer(group, "found-construction-chunks", 4, 1, 64, "Number of chunks with player blocks away from the followed trail needed as construction evidence; higher is stricter.");
        integer(group, "found-retreat", 256, 128, 2048, "Distance in blocks the bot retreats from a found site toward where it arrived before stopping; higher retreats farther.");
        decimal(group, "stop-width-factor", 1.9, 1, 8, "Width compared to the usual width of that era's trails above which a spot counts as a stop point; higher finds fewer stop points.");
        integer(group, "stop-max-length", 12, 1, 128, "Longest widened stretch in chunks that still counts as a stop point; higher accepts longer stretches.");
        integer(group, "stop-approach", 16, 1, 64, "Distance in chunks at which an unchecked stop point is approached; higher goes to check it from farther away.");
        squareSides = text(group, "hunter-portal-sides", "13,15,17",
            "Comma separated square sides, from 3 to 31, tried when estimating old portal squares; each value widens the search.");
        alertWebhook = text(group, "hunter-alert-webhook", "",
            "Discord webhook address that receives HunterBot alerts about stuck steps, discoveries, session ends and stops on a fault; leave empty to send nothing. Positions are always hidden.");
        passageSides = text(group, "hunter-passage-sides", "7-41",
            "Range of block sides in chunks, written min-max, read as portal passages from reloaded old chunks; a wider range finds more passages and more false ones.");
        decimal(group, "passage-reloaded", 0.9, 0.5, 1, "Smallest share (0 to 1) of known old cells inside a passage block that must have reloaded; higher is stricter.");
        decimal(group, "passage-virgin", 0.7, 0.5, 1, "Smallest share (0 to 1) of known old cells on the ring around a passage block that must be untouched; higher is stricter.");
        integer(group, "passage-min-cells", 16, 1, 1024, "Fewest known old cells required inside a passage block and on its ring; higher needs more evidence.");
        integer(group, "passage-slack", 1, 0, 4, "Chunks added around the expected source window when the block size is not the usual one; higher is more tolerant.");
        integer(group, "passage-weight", 0, -100, 100, "Score added for a portal passage; 0 gives it no weight, negative values count against it.");
        integer(group, "radius-samples", 20, 1, 100000, "Number of squares needed in a size family before the search radius is estimated; higher waits for more data.");
        integer(group, "no-trace-weight", 0, -100, 100, "Score added for an old square with no crossing trail, arrival mark or built frame; 0 gives it no weight, negative values count against it.");
        integer(group, "analysis-radius", 64, 32, 128, "Radius in chunks of the local map analysis; higher sees farther but costs more performance.");
        integer(group, "analysis-ticks", 40, 10, 1200, "Game ticks (20 per second) between two map analyses; higher is lighter but updates less often.");
        integer(group, "save-ticks", 200, 20, 2400, "Game ticks (20 per second) between two memory saves; higher writes less often but risks losing more on a crash.");
        integer(group, "palette-sections", 3, 1, 24, "Number of chunk sections that must look fresh to flag a chunk as fresh; higher is stricter.");
        integer(group, "signals-per-region", 256, 16, 4096, "Largest number of player signal groups kept per region; higher remembers more but uses more memory.");
        integer(group, "pending-signals", 256, 16, 4096, "Largest number of signals queued for processing; higher avoids dropping signals but uses more memory.");
        integer(group, "live-signal-seconds", 60, 1, 3600, "Seconds a live container opening signal stays valid; higher keeps it longer.");
        integer(group, "own-action-seconds", 8, 1, 120, "Seconds after one of the bot's own actions during which nearby signals are ignored; higher ignores more.");
        decimal(group, "own-action-radius", 8, 1, 64, "Radius in blocks around the bot's own recent actions inside which signals are ignored; higher ignores more.");
        for (HunterSignal.Kind kind : HunterSignal.Kind.values()) {
            if (kind == HunterSignal.Kind.OVERWORLD_FIRE) continue;
            integer(group, "signal-" + kind.slug() + "-weight", kind.defaultWeight,
                0, 100, "Score weight of the " + kind.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') + " signal; higher makes this clue count for more, 0 ignores it.");
        }
        integer(group, "resident-regions", 32, 9, 128, "Largest number of 32 by 32 chunk regions kept in memory per dimension; higher uses more memory.");
        integer(group, "region-loads", 4, 1, 16, "Largest number of regions read from disk at the same time; higher loads faster but costs more performance.");
        integer(group, "pending-chunks", 128, 16, 1024, "Largest number of chunk copies waiting to be analysed in the background; higher uses more memory.");
        integer(group, "waiting-passes", 64, 1, 1024, "Largest number of merge attempts before an observation is dropped; higher keeps late observations longer.");
        integer(group, "frontier-read-seconds", 15, 1, 600, "Shortest time in seconds between two searches of saved frontiers; higher searches less often.");
        integer(group, "transit-margin-seconds", 60, 1, 3600, "Extra seconds allowed for the trip to a distant frontier; higher is more patient.");
        decimal(group, "transit-min-speed", 8, 0.1, 100, "Slowest expected travel speed in blocks per second toward a frontier; lower allows longer trips.");
        decimal(group, "bedrock-agreement", 0.9, 0, 1, "Share (0 to 1) of agreeing bedrock readings below which contradictions are written to the log; higher logs more.");
        integer(group, "results-per-tick", 8, 1, 64, "Largest number of analysed chunk results merged per tick; higher catches up faster but costs more performance.");
        integer(group, "metadata-per-region", 512, 32, 4096, "Largest number of trail segment observations kept per region; higher remembers more but uses more memory.");
        integer(group, "known-perimeter", 16, 4, 128, "Fewest observed cells on a square's outline needed before its isolation is estimated; higher needs more data.");
        integer(group, "node-budget", 64, 8, 512, "Largest number of changed or nearby nodes evaluated per update; higher is more thorough but costs more performance.");
        integer(group, "acquire-seconds", 60, 5, 600, "Seconds allowed to pick up a private old trail or a saved frontier before giving up; higher is more patient.");
        integer(group, "acquire-band-chunks", 3, 1, 16, "Chunks a trail band must continue ahead of the player to start following it; higher needs a clearer trail.");
        integer(group, "transition-seconds", 180, 10, 3600, "Longest time in seconds for moving to another branch, looking for a continuation or recovering; higher is more patient.");
        integer(group, "branch-attempts", 3, 1, 10, "Number of visits to a branch that sets the order of resuming; branches visited less are resumed first and no count ever excludes a branch.");
        integer(group, "lead-max-follows", 2, 0, 20, "Number of trails the bot may leave a drawn line to follow, per line; zero keeps the line and only notes the trail.");
        integer(group, "lead-max-visits", 3, 0, 20, "Number of visit points the bot may add by itself to one drawn line to examine hunter portals; zero turns the examination off.");
        integer(group, "line-vertex-skips", 3, 1, 10, "Number of consecutive corners a drawn line may skip before it is abandoned; higher tolerates rougher lines.");
        integer(group, "memory-delay-ms", 100, 0, 30000, "Longest arrival delay in milliseconds still taken as a chunk loaded from memory; higher accepts slower loads.");
        integer(group, "generation-delay-ms", 750, 1, 60000, "Shortest arrival delay in milliseconds taken as a freshly generated chunk; higher is stricter.");
        integer(group, "min-hits", 5, 3, 128, "Fewest centreline hits a trail segment needs; higher keeps only well supported segments.");
        integer(group, "min-span", 30, 4, 128, "Shortest trail segment in chunks that is kept; higher drops short segments.");
        integer(group, "min-width-samples", 5, 1, 512, "Number of complete cross sections needed before the old view distance is estimated; higher waits for more data.");
        integer(group, "min-gap", 3, 1, 32, "Shortest gap in chunks tolerated along a trail; higher tolerates longer gaps.");
        integer(group, "hub-segments", 6, 3, 64, "Number of trail segments that must meet to form a hub in at least three directions; higher finds fewer hubs.");
        integer(group, "hub-radius", 16, 2, 64, "Radius in chunks within which incoming segments are grouped into one hub; higher merges more segments.");
        integer(group, "fresh-max-age-seconds", 60, 1, 3600, "Oldest observation in seconds that still counts for a fresh presence score; lower forgets sooner.");
        integer(group, "player-radius", 48, 1, 512, "Radius in blocks around the bot inside which a nearby player pauses the shadow checks; higher pauses more often.");
        integer(group, "player-cooldown-seconds", 60, 1, 3600, "Seconds the shadow checks stay paused after seeing a nearby player; higher pauses longer.");
        integer(group, "remote-blocks", 1000, 16, 100000, "Shortest distance in blocks from Nether axes and hubs for an endpoint to be checked; higher checks only far endpoints.");
        decimal(group, "max-residual", 2, 0.1, 16, "Largest error in chunks allowed when fitting a local line; lower is stricter.");
        decimal(group, "gap-multiplier", 3, 1, 10, "How many times the usual gap length is tolerated; higher tolerates longer gaps.");
        decimal(group, "isolation", 0.6, 0.51, 1, "Smallest share (0 to 1) of non matching cells on a square's outline for it to count as isolated; higher is stricter.");
        decimal(group, "dense-old-ratio", 0.8, 0.1, 1, "Share (0 to 1) of old chunks above which no trail junctions or endpoints are inferred; lower infers fewer.");
        decimal(group, "virgin-priority", 4, 0, 100, "Priority bonus for frontier segments made mostly of first-load old chunks; higher visits them sooner.");
        decimal(group, "highway-tolerance", 16, 0, 256, "Distance in blocks from a known highway still treated as public traffic; higher treats more trails as public.");
        decimal(group, "highway-follow-ratio", 0.8, 0.5, 1, "Share (0 to 1) of a segment's centreline near a highway that makes the whole segment public; lower treats more segments as public.");
        decimal(group, "departure-priority", 8, 0, 100, "Priority bonus for the end of a segment that leads away from a highway; higher prefers those ends.");
        decimal(group, "crossing-angle", 30, 5, 90, "Smallest angle in degrees between two branches for them to count as different; higher needs clearer forks.");
        decimal(group, "width-axis-angle", 1, 0, 10, "Largest angle in degrees from an axis at which a segment may be used to calibrate the old view distance; higher accepts more segments.");
        decimal(group, "high-probability", 0.8, 0, 1, "Starting chance (0 to 1) given to portals linked to a known square; higher assumes they work more often.");
        decimal(group, "unlinked-square-probability", 0.35, 0, 1, "Starting chance (0 to 1) given to portals on a square with no known link; higher assumes they work more often.");
        decimal(group, "crossing-gain-seconds", 1000, 0, 10000, "Value of a successful portal crossing in seconds of trail following; higher makes crossings more attractive.");
        decimal(group, "crossing-cost-seconds", 300, 0, 10000, "Starting cost of a portal crossing in seconds, used until measured crossings replace it; higher makes crossings less attractive.");
        decimal(group, "crossing-move-seconds-per-block", 0.03, 0, 1, "Cost in seconds of each block of detour to reach a crossing; higher discourages detours.");
        decimal(group, "public-multiplier", 0.3, 0, 1, "Factor (0 to 1) applied to the score and crossing chance of axes and hubs; lower avoids public places more.");
        decimal(group, "prior-strength", 4, 1, 100, "Number of imaginary observations behind each crossing class starting estimate; higher learns more slowly from real crossings.");
        decimal(group, "learning-optimism", 1, 0, 4, "Number of standard deviations added to the learned average of a crossing class; higher tries uncertain crossings more.");
        integer(group, "cost-min-samples", 3, 1, 100, "Number of measured crossings needed before their median replaces the starting cost; higher waits for more data.");
        integer(group, "cost-window", 15, 1, 100, "Number of latest measured crossings used for the median cost; higher is steadier, lower follows recent changes.");
        integer(group, "census-log-seconds", 300, 10, 86400, "Seconds between two trail census log lines; higher writes fewer lines.");
        integer(group, "simulation-chunks", 8, 2, 32, "Radius in chunks around the bot in which the server simulates entities; match it to the server's simulation distance.");
        integer(group, "enderman-pickup-seconds", 5, 1, 600, "Seconds near an enderman after which its carried block may have been picked up while the bot was there; higher is more cautious.");
        integer(group, "motif-window-chunks", 1, 1, 4, "Radius in chunks of the area that groups player signals into one cluster; higher groups more signals together.");
        integer(group, "motif-max-chunks", 3, 1, 9, "Largest number of chunks in a cluster area that may carry a concentrated signal; higher accepts more spread signals.");
        decimal(group, "motif-concentration-factor", 4, 1, 100, "How many times the trail's usual amount per chunk a signal needs to count as concentrated; higher is stricter.");
        integer(group, "census-min-chunks", 16, 1, 10000,
            "Number of trail chunks with a signal kind needed before the trail's usual amount replaces the fixed minimum; higher waits for more data.");
        integer(group, "motif-mob-mass-min-total", 8, 1, 1000, "Number of monsters needed in one area to count as a mob mass signal; higher is stricter.");
        integer(group, "motif-lava-flow-min-total", 12, 1, 1000, "Number of flowing lava positions needed in one area to count as a lava flow signal; higher is stricter.");
        integer(group, "motif-cumul-threshold", 5, 1, 100, "Total signal weight needed from at least two kinds of signals to flag an area; higher flags fewer areas.");
        integer(group, "motif-min-separation-blocks", 32, 1, 1024, "Nether blocks needed between a signal cluster and an earlier crossing (multiplied by eight in the Overworld); higher keeps clusters farther from crossings.");
        for (Map.Entry<String, Double> prior : HunterPriors.defaultValues().entrySet()) {
            decimal(group, "prior-" + prior.getKey(), prior.getValue(), 0, 1, "Starting chance (0 to 1) that a crossing of the " + prior.getKey() + " class works; higher assumes it works more often.");
        }
        integer(group, "fresh-weight", 5, 0, 100, "Score for chunks that look freshly loaded by another player; higher weighs them more.");
        integer(group, "square-weight", 4, 0, 100, "Score for an isolated old portal square; higher weighs it more.");
        integer(group, "end-weight", 3, 0, 100, "Score for a confirmed remote trail endpoint; higher weighs it more.");
        integer(group, "geometry-weight", 1, 0, 100, "Score for a geometric trail junction; higher weighs it more.");
        integer(group, "portal-weight", 4, 0, 100, "Score for an observed active portal; higher weighs it more.");
        integer(group, "group-plan-seconds", 60, 5, 600, "Seconds allowed to read saved segments and XaeroPlus data and pick a group; higher is more patient.");
        integer(group, "group-flight-seconds", 1800, 60, 7200, "Seconds allowed for the flight toward a chosen group or island before it is abandoned; higher is more patient.");
    }

    public boolean advanced() { return showAdvanced(); }

    private boolean showAdvanced() { return showAdvanced != null && showAdvanced.get(); }

    private boolean visibleParameter(String name) {
        return switch (name) {
            case "hunter-budget-km", "hunter-budget-hours",
                 "hunter-resume-max-offline-minutes", "hunter-resume-max-per-hour",
                 "hunter-alert-webhook", "hunter-portal-obsidian-reserve",
                 "hunter-regear-rockets-min", "hunter-regear-elytras-min", "hunter-regear-elytras-goal",
                 "hunter-regear-gaps-min", "hunter-regear-gaps-goal",
                 "hunter-regear-totems-min", "hunter-regear-totems-goal",
                 "hunter-regear-obsidian-min", "hunter-regear-obsidian-goal",
                 "hunter-regear-ender-chests", "hunter-regear-ender-chests-goal", "hunter-regear-max-shulkers", "hunter-regear-rocket-shulkers" -> true;
            default -> showAdvanced();
        };
    }

    private void integer(SettingGroup group, String name, int value, int min, int max, String description) {
        if (group == null) {
            integers.put(name, () -> value);
            return;
        }
        Setting<Integer> setting = group.add(new IntSetting.Builder().name(meteorName(name)).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max)
                .visible(() -> visibleParameter(meteorName(name))).build());
        integers.put(name, setting::get);
    }

    private void decimal(SettingGroup group, String name, double value, double min, double max, String description) {
        if (group == null) {
            decimals.put(name, () -> value);
            return;
        }
        Setting<Double> setting = group.add(new DoubleSetting.Builder().name("hunter-" + name).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max)
                .visible(() -> visibleParameter(meteorName(name))).build());
        decimals.put(name, setting::get);
    }

    private Supplier<String> text(SettingGroup group, String name, String value, String description) {
        if (group == null) return () -> value;
        Setting<String> setting = group.add(new StringSetting.Builder().name(name).description(description).defaultValue(value)
            .visible(() -> visibleParameter(name)).build());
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

    public boolean seenPortalsChecked() { return seenPortalsChecked == null || seenPortalsChecked.get(); }

    public void switchSeenPortals() { if (seenPortalsChecked != null) seenPortalsChecked.set(!seenPortalsChecked.get()); }

    public boolean lavaFallLog() { return HunterDiagnostics.on() && lavaFallLog != null && lavaFallLog.get(); }

    public boolean crossingMeasureLog() { return crossingMeasureLog != null && crossingMeasureLog.get(); }

    public boolean exitsAtOnce() { return exitsAtOnce != null && exitsAtOnce.get(); }

    public HunterEndAction endAction() { return endAction.get(); }
    public boolean resumeAfterDisconnect() { return resumeAfterDisconnect != null && resumeAfterDisconnect.get(); }
    public HunterResumeDecision.Limits resumeLimits() { return new HunterResumeDecision.Limits(integer("resume-max-offline-minutes"), integer("resume-max-per-hour")); }
    public HunterTrailKind trailKind() { return trailKind.get(); }

    public void switchTrailKind() {
        HunterTrailKind[] kinds = HunterTrailKind.values();
        trailKind.set(kinds[(trailKind.get().ordinal() + 1) % kinds.length]);
    }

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
