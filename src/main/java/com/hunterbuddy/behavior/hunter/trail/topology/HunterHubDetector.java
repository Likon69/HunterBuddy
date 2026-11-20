package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterHubDetector {
    public void detect(List<HunterNode> nodes, List<HunterSegment> segments, HunterTuning tuning, long now) {
        List<HunterNode> hubs = new ArrayList<>();
        for (HunterNode node : nodes) {
            if (node.kind() != HunterNode.Kind.FORK && node.kind() != HunterNode.Kind.CROSSING && node.kind() != HunterNode.Kind.HUB) continue;
            if (hubs.stream().anyMatch(hub -> distance(node, hub.chunkX(), hub.chunkZ()) <= tuning.hubRadius())) continue;
            List<String> incident = new ArrayList<>();
            Set<Integer> quadrants = new HashSet<>();
            for (HunterSegment segment : segments) {
                if (segment.era() != node.era() || segment.centerline().stream().noneMatch(key ->
                    distance(node, HunterCell.x(key), HunterCell.z(key)) <= tuning.hubRadius())) continue;
                incident.add(segment.id());
                for (long end : List.of(segment.centerline().getFirst(), segment.centerline().getLast())) {
                    int dx = HunterCell.x(end) - node.chunkX();
                    int dz = HunterCell.z(end) - node.chunkZ();
                    if (Math.hypot(dx, dz) <= tuning.hubRadius()) continue;
                    double angle = Math.atan2(dz, dx) + Math.PI;
                    quadrants.add((int) Math.floor(angle / (Math.PI / 2)) % 4);
                }
            }
            if (incident.size() >= tuning.hubSegments() && quadrants.size() >= 3) {
                hubs.add(new HunterNode(node.dimension(), node.chunkX(), node.chunkZ(), HunterNode.Kind.HUB,
                    HunterNode.Square.NONE, 0, node.era(), incident, now));
            }
        }
        nodes.removeIf(node -> node.kind() != HunterNode.Kind.SQUARE && hubs.stream().anyMatch(hub -> distance(hub, node.chunkX(), node.chunkZ()) <= tuning.hubRadius()));
        nodes.addAll(hubs);
    }

    private double distance(HunterNode node, int x, int z) {
        return Math.hypot(node.chunkX() - x, node.chunkZ() - z);
    }
}
