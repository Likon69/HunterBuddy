package com.hunterbuddy.behavior.hunter.map.panels;

import com.hunterbuddy.behavior.bot.CoordinateCensor;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasZone;
import com.hunterbuddy.behavior.hunter.map.screen.HunterMapLayers;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;

public final class HunterMapFoundPanel implements HunterMapSidePanel {
    private record Key(HunterAtlas atlas, long revision, int hidden, long playerCell, boolean censored, Set<String> zone) {}

    private static final List<HunterAtlasData.Marker> MARKERS = List.of(HunterAtlasData.Marker.BASE,
        HunterAtlasData.Marker.PORTAL, HunterAtlasData.Marker.USED_PORTAL, HunterAtlasData.Marker.USER_PORTAL, HunterAtlasData.Marker.CLOSED);
    private static final int MAX_LISTED = 8;
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final double ZONE_REACH = 6;
    private final Supplier<HunterAtlas> atlas;
    private final Supplier<HunterDimension> dimension;
    private final HunterMapLayers layers;
    private final Supplier<Set<String>> zone;
    private final Consumer<HunterAtlasData.Mark> goTo;
    private Key key;
    private List<HunterMapPanelRow> rows = List.of();

    public HunterMapFoundPanel(Supplier<HunterAtlas> atlas, Supplier<HunterDimension> dimension, HunterMapLayers layers, Supplier<Set<String>> zone,
                               Consumer<HunterAtlasData.Mark> goTo) {
        this.atlas = atlas;
        this.dimension = dimension;
        this.layers = layers;
        this.zone = zone;
        this.goTo = goTo;
    }

    @Override public String title() { return "Found near trail"; }

    @Override public String icon() { return "F"; }

    @Override public Look look() { return Look.ROW; }

    @Override public boolean visible() { return true; }

    @Override
    public List<HunterMapPanelRow> rows() {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean here = client.player != null && client.world != null && HunterDimension.from(client.world.getRegistryKey().getValue().toString()) == dimension.get();
        double[] player = here ? new double[] {client.player.getX(), client.player.getZ()} : null;
        long cell = here ? HunterCell.key((int) Math.floor(player[0] / BLOCKS_PER_CHUNK), (int) Math.floor(player[1] / BLOCKS_PER_CHUNK)) : Long.MIN_VALUE;
        HunterAtlas current = atlas.get();
        Key next = new Key(current, current.marksRevision(), layers.hiddenMarkers(), cell, CoordinateCensor.active(), Set.copyOf(zone.get()));
        if (!next.equals(key)) {
            key = next;
            rows = build(current, player, next.censored(), next.zone());
        }
        return rows;
    }

    private List<HunterMapPanelRow> build(HunterAtlas current, double[] player, boolean censored, Set<String> branches) {
        if (branches.isEmpty()) return List.of(HunterMapPanelRow.text("Select a trail to list what is near it", HunterMapPanelRow.DIM));
        List<HunterAtlasData.Mark> marks = new ArrayList<>(HunterAtlasZone.marksNear(current, branches, ZONE_REACH));
        marks.removeIf(mark -> !MARKERS.contains(mark.marker()) || !layers.shows(mark.marker()));
        if (player != null) marks.sort(Comparator.comparingDouble(mark -> distance(mark, player)));
        List<HunterMapPanelRow> built = new ArrayList<>();
        for (HunterAtlasData.Mark mark : marks.subList(0, Math.min(MAX_LISTED, marks.size()))) {
            String text = mark.marker().label + "  " + (censored ? "hidden" : coordinates(mark)) + "  " + (player == null ? "unknown" : Math.round(distance(mark, player)) + " blocks");
            built.add(HunterMapPanelRow.link(text, mark.marker().color, () -> goTo.accept(mark)));
        }
        if (marks.size() > MAX_LISTED) built.add(HunterMapPanelRow.text("+" + (marks.size() - MAX_LISTED) + " more", HunterMapPanelRow.DIM));
        if (marks.isEmpty()) built.add(HunterMapPanelRow.text("Nothing near this trail", HunterMapPanelRow.DIM));
        return List.copyOf(built);
    }

    private static String coordinates(HunterAtlasData.Mark mark) {
        long half = (long) (BLOCKS_PER_CHUNK / 2);
        return (HunterCell.x(mark.cell()) * (long) BLOCKS_PER_CHUNK + half) + ", " + (HunterCell.z(mark.cell()) * (long) BLOCKS_PER_CHUNK + half);
    }

    private static double distance(HunterAtlasData.Mark mark, double[] player) {
        return Math.hypot((HunterCell.x(mark.cell()) + .5) * BLOCKS_PER_CHUNK - player[0], (HunterCell.z(mark.cell()) + .5) * BLOCKS_PER_CHUNK - player[1]);
    }
}
