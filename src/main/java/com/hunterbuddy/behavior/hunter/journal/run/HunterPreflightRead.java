package com.hunterbuddy.behavior.hunter.journal.run;

import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyKind;
import com.hunterbuddy.behavior.hunter.regear.inventory.HunterSupplyNeed;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.flight.FlightPlan;
import com.hunterbuddy.modules.AutoEatSync;
import com.hunterbuddy.modules.AutoLogPlus;
import com.hunterbuddy.modules.KillAuraPlus;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;

public final class HunterPreflightRead {
    private static final List<HunterSupplyKind> READ = List.of(HunterSupplyKind.ELYTRAS, HunterSupplyKind.ROCKETS, HunterSupplyKind.CHESTPLATE,
        HunterSupplyKind.FOOD, HunterSupplyKind.TOTEMS);

    private HunterPreflightRead() {}

    public static HunterPreflight of(HunterRoute route) {
        Map<HunterSupplyKind, Integer> minimums = new EnumMap<>(HunterSupplyKind.class);
        for (HunterSupplyNeed need : route.regear().needs().all(false)) minimums.put(need.kind(), need.minimum());
        Map<String, IntSupplier> counts = new LinkedHashMap<>();
        for (HunterSupplyKind kind : READ) counts.put(kind.name().toLowerCase(java.util.Locale.ROOT), () -> route.world().countMatching(kind.filter));
        counts.put("obsidian", route.player()::obsidian);
        counts.put("flintAndSteel", route.player()::usableFlintAndSteel);
        Map<String, Integer> minimumByName = new LinkedHashMap<>();
        minimums.forEach((kind, minimum) -> minimumByName.put(kind.name().toLowerCase(java.util.Locale.ROOT), minimum));
        Map<String, Boolean> support = new LinkedHashMap<>();
        support.put("autoEat", active(AutoEatSync.class));
        support.put("killAura", active(KillAuraPlus.class));
        support.put("autoLog", active(AutoLogPlus.class));
        return from(counts, minimumByName, FlightPlan.totalDurability(route.world()), route.player().obsidianPickaxes(), support);
    }

    public static HunterPreflight from(Map<String, IntSupplier> counts, Map<String, Integer> minimums, long elytraDurability, int pickaxes, Map<String, Boolean> support) {
        List<HunterPreflight.Supply> supplies = new ArrayList<>();
        counts.forEach((name, count) -> supplies.add(new HunterPreflight.Supply(name, count.getAsInt(), minimums.getOrDefault(name, HunterPreflight.NO_MINIMUM))));
        return new HunterPreflight(List.copyOf(supplies), elytraDurability, pickaxes, java.util.Collections.unmodifiableMap(new LinkedHashMap<>(support)));
    }

    private static boolean active(Class<? extends Module> type) {
        Module module = Modules.get().get(type);
        return module != null && module.isActive();
    }
}
