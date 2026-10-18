package com.hunterbuddy.behavior.hunter;

import java.util.HashMap;
import java.util.Map;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;

public final class HunterSettings {
    private final Map<String, Setting<Integer>> integers = new HashMap<>();
    private final Map<String, Setting<Double>> decimals = new HashMap<>();
    private Setting<Boolean> hud;
    private Setting<Boolean> waypoints;
    private Setting<Boolean> announcements;

    public void register(SettingGroup group) {
        if (hud != null) return;
        hud = group.add(new BoolSetting.Builder().name("hunter-hud").description("Show HunterBot shadow observations.").defaultValue(true).build());
        waypoints = group.add(new BoolSetting.Builder().name("hunter-waypoints").description("Publish only confirmed topology nodes to Xaero.").defaultValue(true).build());
        announcements = group.add(new BoolSetting.Builder().name("hunter-announcements").description("Announce new nodes and changed shadow decisions in chat.").defaultValue(true).build());
        integer(group, "hud-x", 12, 0, 4096, "HUD horizontal position.");
        integer(group, "hud-y", 180, 0, 4096, "HUD vertical position.");
        integer(group, "analysis-radius", 64, 32, 128, "Local topology radius in chunks.");
        integer(group, "analysis-ticks", 40, 10, 1200, "Ticks between topology snapshots.");
        integer(group, "save-ticks", 200, 20, 2400, "Ticks between atomic memory saves.");
        integer(group, "palette-sections", 2, 1, 24, "M: positive block palette sections required for a fresh classification.");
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
        decimal(group, "isolation", 0.6, 0.51, 1, "M: minimum nonmatching fraction of a fully observed square perimeter.");
        decimal(group, "crossing-angle", 30, 5, 90, "M: minimum distinct branch angle in degrees.");
        decimal(group, "width-axis-angle", 1, 0, 10, "M: maximum angle from an axis for historical view distance calibration.");
        decimal(group, "thin-width", 13, 1, 65, "M: maximum width for a lone traveler endpoint candidate.");
        decimal(group, "continuity", 0.8, 0, 1, "M: minimum observed segment continuity for endpoint checks.");
        decimal(group, "high-probability", 0.8, 0, 1, "M: initial linked-square portal probability estimate.");
        decimal(group, "medium-probability", 0.4, 0, 1, "M: initial remote old endpoint probability estimate.");
        decimal(group, "low-probability", 0.1, 0, 1, "M: initial unlinked candidate probability estimate.");
        decimal(group, "gain", 10, 0, 10000, "M: value assigned to a useful portal check.");
        decimal(group, "check-cost", 3, 0, 10000, "M: estimated time and risk cost of a portal check.");
        decimal(group, "move-cost", 0.001, 0, 1, "M: detour cost per block.");
        decimal(group, "public-multiplier", 0.3, 0, 1, "M: score multiplier for axes and hubs.");
        decimal(group, "min-check-score", 3, 0, 1000, "M: minimum anomaly score for a shadow portal check.");
        integer(group, "fresh-weight", 5, 0, 100, "M: weight for estimated fresh chunks of another observer.");
        integer(group, "square-weight", 4, 0, 100, "M: weight for an isolated historical portal square.");
        integer(group, "spawn-weight", 2, 0, 100, "M: weight for an isolated historical view square.");
        integer(group, "end-weight", 3, 0, 100, "M: weight for a confirmed remote endpoint.");
        integer(group, "geometry-weight", 1, 0, 100, "M: weight for a geometric junction.");
        integer(group, "portal-weight", 4, 0, 100, "M: weight for an observed active portal.");
    }

    private void integer(SettingGroup group, String name, int value, int min, int max, String description) {
        integers.put(name, group.add(new IntSetting.Builder().name("hunter-" + name).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max).build()));
    }

    private void decimal(SettingGroup group, String name, double value, double min, double max, String description) {
        decimals.put(name, group.add(new DoubleSetting.Builder().name("hunter-" + name).description(description)
            .defaultValue(value).min(min).max(max).sliderRange(min, max).build()));
    }

    public int integer(String name) {
        return integers.get(name).get();
    }

    private double decimal(String name) {
        return decimals.get(name).get();
    }

    public boolean hud() {
        return hud.get();
    }

    public boolean waypoints() {
        return waypoints.get();
    }

    public boolean announcements() {
        return announcements.get();
    }

    public HunterTuning tuning() {
        return new HunterTuning(integer("analysis-radius"), integer("min-hits"), integer("min-span"),
            decimal("max-residual"), integer("min-width-samples"), integer("min-gap"), decimal("gap-multiplier"),
            decimal("isolation"), integer("hub-segments"), decimal("crossing-angle"), integer("remote-blocks"),
            decimal("thin-width"), decimal("continuity"), decimal("high-probability"), decimal("medium-probability"),
            decimal("low-probability"), decimal("gain"), decimal("check-cost"), decimal("move-cost"),
            decimal("public-multiplier"), decimal("min-check-score"), integer("fresh-weight"), integer("square-weight"),
            integer("spawn-weight"), integer("end-weight"), integer("geometry-weight"), integer("portal-weight"),
            integer("fresh-max-age-seconds") * 1000L, integer("hub-radius"), decimal("width-axis-angle"));
    }
}
