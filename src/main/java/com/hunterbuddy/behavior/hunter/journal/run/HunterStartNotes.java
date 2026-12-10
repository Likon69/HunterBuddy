package com.hunterbuddy.behavior.hunter.journal.run;

import baritone.api.BaritoneAPI;
import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.modules.InventoryCleaner;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

public final class HunterStartNotes {
    private static final String PREFIX = "HunterBot: ";

    private HunterStartNotes() {}

    public static void say(HunterRoute route, HunterPreflight preflight) {
        List<String> lines = new ArrayList<>();
        for (HunterPreflight.Supply supply : preflight.supplies()) {
            if (supply.minimum() != HunterPreflight.NO_MINIMUM && supply.have() < supply.minimum()) lines.add("needs " + supply.minimum() + " " + supply.name() + ", has " + supply.have());
        }
        preflight.support().forEach((name, active) -> { if (!active) lines.add("support module " + name + " is off"); });
        if (HunterDimension.from(route.player().dimensionKey()) != HunterDimension.NETHER) lines.add("not in the Nether");
        InventoryCleaner cleaner = Modules.get().get(InventoryCleaner.class);
        if (cleaner != null && cleaner.isActive()) lines.add("InventoryCleaner is on: it may throw away regear items");
        if (!BaritoneAPI.getSettings().elytraAutoJump.value) lines.add("Baritone elytraAutoJump is off, the bot cannot take off");
        if (memoryReady(route) && !trailInView(route)) lines.add("no trail in view: place me on a trail");
        if (lines.isEmpty()) show("HunterBot started");
        lines.forEach(line -> show(PREFIX + line));
    }

    public static void watching() { show("HunterBot is only watching: autopilot is off"); }

    private static boolean memoryReady(HunterRoute route) {
        HunterDimension dimension = route.session().dimension();
        if (dimension == null) return false;
        HunterGrid grid = route.runtime().regions().grid(dimension);
        return grid != null && grid.regions().containsKey(HunterRegion.key((int) Math.floor(route.player().x() / 16), (int) Math.floor(route.player().z() / 16)));
    }

    private static boolean trailInView(HunterRoute route) {
        int reach = Math.max(1, route.player().viewDistance());
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (route.navigation().trailCell(HunterCell.key(route.navigation().x() + dx, route.navigation().z() + dz))) return true;
        }
        return false;
    }

    private static void show(String line) { ChatUtils.info("%s", CoordinateCensor.apply(line)); }
}
