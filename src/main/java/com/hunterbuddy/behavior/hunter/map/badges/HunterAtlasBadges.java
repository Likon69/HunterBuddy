package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupHits;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.function.ToIntFunction;

public final class HunterAtlasBadges implements HunterAtlasGroupHits {
    public record Frame(List<HunterAtlasScene.Group> groups, List<HunterGroundPoint> anchors, int textHeight, HunterScreenBox area, List<HunterScreenBox> obstacles, HunterScreenBox dock) {
        public Frame {
            groups = List.copyOf(groups);
            anchors = List.copyOf(anchors);
            obstacles = List.copyOf(obstacles);
        }
    }

    private static final String WIDTH_PROBE = "W+0";
    private volatile List<HunterAtlasBadge> placed = List.of();
    private final HunterBadgeMemory memory = new HunterBadgeMemory();
    private final HunterBadgeNumbers numbers = new HunterBadgeNumbers();
    private Frame key;
    private boolean keyNumbered;
    private int keyWidth;

    public void place(Frame frame, ToIntFunction<String> textWidth) {
        int width = textWidth.applyAsInt(WIDTH_PROBE);
        if (frame.equals(key) && width == keyWidth && numbers.on() == keyNumbered) return;
        key = frame;
        keyWidth = width;
        keyNumbered = numbers.on();
        placed = HunterBadgePlacement.run(frame, textWidth, memory, numbers);
        memory.keep(placed);
        numbers.keep(placed);
    }

    public void numbering(boolean on) { numbers.enable(on); }

    public boolean numbering() { return numbers.on(); }

    public int number(HunterAtlasBadge badge) { return badge.kind() == HunterAtlasBadge.Kind.BADGE ? numbers.of(badge.group()) : 0; }

    public HunterAtlasBadge numbered(int number) {
        for (HunterAtlasBadge badge : placed) if (number > 0 && number(badge) == number) return badge;
        return null;
    }

    public List<HunterAtlasBadge> placed() { return placed; }

    public HunterAtlasBadge badgeAt(double x, double z) {
        List<HunterAtlasBadge> list = placed;
        for (int index = list.size() - 1; index >= 0; index--) {
            HunterAtlasBadge badge = list.get(index);
            if (badge.kind() != HunterAtlasBadge.Kind.SINGLE && badge.box().contains(x, z)) return badge;
        }
        HunterAtlasBadge closest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (HunterAtlasBadge badge : list) {
            if (badge.kind() != HunterAtlasBadge.Kind.SINGLE || !badge.box().contains(x, z)) continue;
            double next = Math.hypot(x - badge.anchor().x(), z - badge.anchor().z());
            if (next < distance) { distance = next; closest = badge; }
        }
        return closest;
    }

    @Override public HunterAtlasScene.Group at(double x, double z) {
        HunterAtlasBadge badge = badgeAt(x, z);
        return badge == null ? null : badge.group();
    }
}
