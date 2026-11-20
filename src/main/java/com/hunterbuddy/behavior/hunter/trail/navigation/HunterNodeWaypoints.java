package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterSquareProjection;
import java.util.ArrayList;
import java.util.List;

public final class HunterNodeWaypoints {
    private final HunterSquareProjection projection = new HunterSquareProjection();

    public List<Pin> pins(HunterNode node) {
        if (node.kind() != HunterNode.Kind.SQUARE && node.kind() != HunterNode.Kind.END && node.kind() != HunterNode.Kind.STOP) return List.of();
        List<Pin> pins = new ArrayList<>();
        pins.add(new Pin(node.dimension(), node.id(), (int) node.x(), (int) node.z(), nodeLabel(node)));
        if (node.square() == HunterNode.Square.SQUARE_PORTAL_112 || node.square() == HunterNode.Square.SQUARE_PASSAGE_MODERN) {
            HunterWindow window = projection.project(node).window();
            pins.add(new Pin(node.dimension().opposite(), "SOURCE " + node.id(), window.centerX(), window.centerZ(), "SR"));
        }
        if (node.arrival() != null) pins.add(new Pin(node.dimension(), "ARRIVAL " + node.id(), node.arrival().blockX(), node.arrival().blockZ(), "AR"));
        return pins;
    }

    public record Pin(HunterDimension dimension, String name, int x, int z, String symbol) {
    }

    private static String nodeLabel(HunterNode node) {
        if (node.kind() == HunterNode.Kind.SQUARE) {
            return "SQ";
        }
        if (node.kind() == HunterNode.Kind.STOP) {
            return "ST";
        }
        return "E";
    }

}
