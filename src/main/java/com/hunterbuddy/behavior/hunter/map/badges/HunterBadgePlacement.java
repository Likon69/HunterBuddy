package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupLabel;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

final class HunterBadgePlacement {
    private record Item(HunterAtlasScene.Group group, List<HunterAtlasScene.Group> sources, HunterGroundPoint anchor, String label, String chip, int chipWidth, int width, int height) {}
    private record Pending(HunterAtlasScene.Group group, HunterGroundPoint anchor) {}
    private record Placed(Item item, HunterScreenBox box) {}

    static final int SINGLE_HALF = 8;
    private static final int GLYPH_HALF = 6;
    private static final int PADDING = 4;
    private static final int GAP = 2;
    private static final String OVERFLOW_CANDIDATES = " I";
    private static final int SCAN = 4;
    private static final int MAX_SCANNED = 600;
    private static final int REACH = 3;
    private static final int MAX_PLACED = 300;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};

    private final HunterAtlasBadges.Frame input;
    private final ToIntFunction<String> textWidth;
    private final HunterBadgeMemory memory;
    private final HunterBadgeNumbers numbers;
    private final Map<HunterScreenBox, Placed> placed = new LinkedHashMap<>();
    private final List<Item> chipped = new ArrayList<>();
    private final HunterBoxGrid fixed = new HunterBoxGrid();
    private final HunterBoxGrid taken = new HunterBoxGrid();

    private HunterBadgePlacement(HunterAtlasBadges.Frame input, ToIntFunction<String> textWidth, HunterBadgeMemory memory, HunterBadgeNumbers numbers) {
        this.input = input;
        this.memory = memory;
        this.numbers = numbers;
        this.textWidth = textWidth;
        input.obstacles().forEach(fixed::add);
    }

    static List<HunterAtlasBadge> run(HunterAtlasBadges.Frame input, ToIntFunction<String> textWidth, HunterBadgeMemory memory, HunterBadgeNumbers numbers) { return new HunterBadgePlacement(input, textWidth, memory, numbers).result(); }

    static int byFirstMark(HunterAtlasScene.Group first, HunterAtlasScene.Group second) {
        HunterAtlasData.Mark a = first.marks().getFirst(), b = second.marks().getFirst();
        int order = Integer.compare(a.marker().ordinal(), b.marker().ordinal());
        if (order == 0) order = a.id().compareTo(b.id());
        return order != 0 ? order : Long.compare(a.cell(), b.cell());
    }

    private static int byWeight(Pending first, Pending second) {
        int order = Integer.compare(second.group().composition().total(), first.group().composition().total());
        return order != 0 ? order : byFirstMark(first.group(), second.group());
    }

    private List<HunterAtlasBadge> result() {
        List<HunterAtlasBadge> out = new ArrayList<>();
        List<Pending> pending = new ArrayList<>();
        for (int index = 0; index < input.groups().size(); index++) {
            HunterAtlasScene.Group group = input.groups().get(index);
            HunterGroundPoint at = input.anchors().get(index);
            if (group.marks().size() > 1) { if (input.area().contains(at.x(), at.z())) pending.add(new Pending(group, at)); }
            else if (input.area().contains(at.x(), at.z())) {
                fixed.add(HunterScreenBox.around(at.x(), at.z(), GLYPH_HALF));
                out.add(new HunterAtlasBadge(HunterAtlasBadge.Kind.SINGLE, group, List.of(group), HunterScreenBox.around(at.x(), at.z(), SINGLE_HALF), at, ""));
            }
        }
        pending.sort(HunterBadgePlacement::byWeight);
        Deque<Item> queue = new ArrayDeque<>();
        for (int index = 0; index < pending.size(); index++) {
            Pending one = pending.get(index);
            if (index < MAX_PLACED) queue.add(item(one.group(), List.of(one.group()), one.anchor()));
            else chipped.add(new Item(one.group(), List.of(one.group()), one.anchor(), "", "", 0, 0, 0));
        }
        while (!queue.isEmpty()) settle(queue.poll(), queue);
        HunterAtlasBadge chip = chipped.isEmpty() ? null : chip();
        placed.values().stream().sorted((first, second) -> byFirstMark(first.item().group(), second.item().group())).forEach(one -> out.add(badge(one)));
        if (chip != null) out.add(chip);
        return out;
    }

    private void settle(Item item, Deque<Item> queue) {
        if (!input.area().contains(item.anchor().x(), item.anchor().z())) return;
        HunterScreenBox centred = box(item, 0, 0);
        if (!memory.candidates(item.group()).isEmpty() && free(centred, HunterBadgeMemory.ROUNDING + 1)) { placed.put(centred, new Placed(item, centred)); taken.add(centred); return; }
        for (HunterBadgeMemory.Offset kept : memory.candidates(item.group())) {
            HunterScreenBox remembered = box(item, kept.dx(), kept.dz());
            if (free(remembered)) { placed.put(remembered, new Placed(item, remembered)); taken.add(remembered); return; }
        }
        for (int ring = 0; ring <= REACH; ring++) for (int[] direction : ring == 0 ? new int[][] {{0, 0}} : DIRECTIONS) {
            HunterScreenBox candidate = box(item, direction[0] * ring * (item.width() + GAP), direction[1] * ring * (item.height() + GAP));
            if (free(candidate)) { placed.put(candidate, new Placed(item, candidate)); taken.add(candidate); return; }
        }
        Placed touching = taken.touching(centred, 1).stream().map(placed::get)
            .min(Comparator.comparingDouble((Placed other) -> distance(other.item().anchor(), item.anchor())).thenComparing((first, second) -> byFirstMark(first.item().group(), second.item().group()))).orElse(null);
        if (touching == null) { chipped.add(item); return; }
        placed.remove(touching.box());
        taken.remove(touching.box());
        queue.addFirst(merged(item, touching.item()));
    }

    private boolean free(HunterScreenBox candidate) { return free(candidate, 0); }

    private boolean free(HunterScreenBox candidate, int extra) {
        if (!candidate.within(input.area())) return false;
        return !fixed.touches(candidate, GAP + extra) && !taken.touches(candidate, 1 + extra);
    }

    private HunterScreenBox box(Item item, int dx, int dz) {
        int left = (int) Math.round(item.anchor().x()) - item.width() / 2 + dx, top = (int) Math.round(item.anchor().z()) - item.height() / 2 + dz;
        return new HunterScreenBox(left, top, left + item.width(), top + item.height());
    }

    private Item item(HunterAtlasScene.Group group, List<HunterAtlasScene.Group> sources, HunterGroundPoint anchor) {
        String label = HunterAtlasGroupLabel.badge(group).label();
        HunterAtlasGroupLabel.Badge candidates = HunterAtlasGroupLabel.candidates(group);
        String chip = candidates == null ? "" : candidates.label();
        int chipWidth = chip.isEmpty() ? 0 : textWidth.applyAsInt(chip) + PADDING;
        return new Item(group, sources, anchor, label, chip, chipWidth, textWidth.applyAsInt(numbers.prefix(group, input.groups().size()) + label) + PADDING + chipWidth, input.textHeight() + PADDING);
    }

    private Item merged(Item first, Item second) {
        Set<HunterAtlasData.Mark> union = new LinkedHashSet<>(first.group().marks());
        union.addAll(second.group().marks());
        HunterAtlasScene.Group group = fused(new ArrayList<>(union));
        List<HunterAtlasScene.Group> sources = new ArrayList<>(first.sources());
        sources.addAll(second.sources());
        sources.sort(HunterBadgePlacement::byFirstMark);
        return item(group, sources, new HunterGroundPoint((first.anchor().x() * first.group().marks().size() + second.anchor().x() * second.group().marks().size()) / group.marks().size(),
            (first.anchor().z() * first.group().marks().size() + second.anchor().z() * second.group().marks().size()) / group.marks().size()));
    }

    static HunterAtlasScene.Group fused(List<HunterAtlasData.Mark> marks) {
        double x = 0, z = 0;
        for (HunterAtlasData.Mark mark : marks) { x += HunterCell.x(mark.cell()) + .5; z += HunterCell.z(mark.cell()) + .5; }
        return HunterAtlasScene.Group.of(x / marks.size(), z / marks.size(), marks);
    }

    private HunterAtlasBadge badge(Placed one) {
        HunterScreenBox box = one.box();
        HunterScreenBox chipBox = one.item().chip().isEmpty() ? null : new HunterScreenBox(box.right() - one.item().chipWidth(), box.top(), box.right(), box.bottom());
        return new HunterAtlasBadge(HunterAtlasBadge.Kind.BADGE, one.item().group(), one.item().sources(), box, one.item().anchor(), numbers.label(one.item().group(), one.item().label()), one.item().chip(), chipBox);
    }

    private HunterAtlasBadge chip() {
        int sum = input.groups().stream().mapToInt(group -> group.marks().size()).sum();
        int reserved = textWidth.applyAsInt("+" + sum + OVERFLOW_CANDIDATES + sum) + PADDING, height = input.textHeight() + PADDING;
        HunterScreenBox spot = spot(reserved, height, true);
        if (spot == null) spot = spot(reserved, height, false);
        if (spot != null) evict(spot);
        Set<HunterAtlasData.Mark> union = new LinkedHashSet<>();
        List<HunterAtlasScene.Group> sources = new ArrayList<>();
        for (Item item : chipped) {
            sources.addAll(item.sources());
            union.addAll(item.group().marks());
        }
        sources.sort(HunterBadgePlacement::byFirstMark);
        long candidates = union.stream().filter(mark -> mark.marker() == HunterAtlasData.Marker.CANDIDATE).count();
        String label = "+" + union.size() + (candidates > 0 ? OVERFLOW_CANDIDATES + candidates : "");
        HunterAtlasScene.Group all = fused(new ArrayList<>(union));
        if (spot != null) {
            HunterScreenBox box = new HunterScreenBox(spot.left(), spot.top(), spot.left() + textWidth.applyAsInt(label) + PADDING, spot.bottom());
            return new HunterAtlasBadge(HunterAtlasBadge.Kind.CHIP, all, sources, box, new HunterGroundPoint(box.left(), box.top()), label);
        }
        HunterScreenBox dock = input.dock();
        if (textWidth.applyAsInt(label) + PADDING > dock.width()) label = "+" + union.size();
        if (textWidth.applyAsInt(label) + PADDING > dock.width()) label = label.substring(1);
        HunterScreenBox box = new HunterScreenBox(dock.left(), dock.top(), Math.min(dock.right(), dock.left() + textWidth.applyAsInt(label) + PADDING), dock.bottom());
        return new HunterAtlasBadge(HunterAtlasBadge.Kind.DOCK, all, sources, box, new HunterGroundPoint(box.left(), box.top()), label);
    }

    private void evict(HunterScreenBox spot) {
        for (HunterScreenBox box : taken.touching(spot, 1)) {
            chipped.add(placed.remove(box).item());
            taken.remove(box);
        }
    }

    private HunterScreenBox spot(int width, int height, boolean clearOfBadges) {
        HunterScreenBox area = input.area();
        int right = area.right() - GAP - width, bottom = area.bottom() - GAP - height, middleX = (area.left() + area.right() - width) / 2, middleZ = (area.top() + area.bottom() - height) / 2;
        int[][] fixedSpots = {{area.left() + GAP, area.top() + GAP}, {right, area.top() + GAP}, {area.left() + GAP, bottom}, {right, bottom},
            {middleX, area.top() + GAP}, {middleX, bottom}, {area.left() + GAP, middleZ}, {right, middleZ}};
        for (int[] at : fixedSpots) {
            HunterScreenBox candidate = new HunterScreenBox(at[0], at[1], at[0] + width, at[1] + height);
            if (room(candidate, clearOfBadges)) return candidate;
        }
        if (!clearOfBadges) for (HunterScreenBox box : placed.keySet()) {
            HunterScreenBox candidate = new HunterScreenBox(box.left(), box.top(), box.left() + width, box.top() + height);
            if (room(candidate, false)) return candidate;
        }
        int step = Math.max(SCAN, (int) Math.ceil(Math.sqrt((double) area.width() * area.height() / MAX_SCANNED)));
        for (int top = area.top() + GAP; top + height <= area.bottom() - GAP; top += step)
            for (int left = area.left() + GAP; left + width <= area.right() - GAP; left += step) {
                HunterScreenBox candidate = new HunterScreenBox(left, top, left + width, top + height);
                if (room(candidate, clearOfBadges)) return candidate;
            }
        return null;
    }

    private boolean room(HunterScreenBox candidate, boolean clearOfBadges) {
        return candidate.within(input.area()) && !fixed.touches(candidate, GAP) && !(clearOfBadges && taken.touches(candidate, 1));
    }

    private static double distance(HunterGroundPoint a, HunterGroundPoint b) { return Math.hypot(a.x() - b.x(), a.z() - b.z()); }
}
