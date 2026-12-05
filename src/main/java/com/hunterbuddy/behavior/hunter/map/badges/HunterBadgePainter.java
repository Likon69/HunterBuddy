package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasGroupLabel;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.List;

public final class HunterBadgePainter {
    private static final int FILL = 0xee18222e;
    private static final int CHIP_COLOR = HunterMapTheme.TEXT_DIM;
    private final HunterAtlasCanvas.Surface surface;

    public HunterBadgePainter(HunterAtlasCanvas.Surface surface) { this.surface = surface; }

    public void drawDocked(List<HunterAtlasBadge> badges, HunterAtlasBadge hovered) {
        for (HunterAtlasBadge badge : badges) if (badge.kind() == HunterAtlasBadge.Kind.DOCK && badge.box().width() > 0) draw(badge, badge == hovered);
    }

    public void draw(List<HunterAtlasBadge> badges, HunterAtlasBadge hovered) {
        for (HunterAtlasBadge badge : badges) if (badge.linked()) {
            HunterScreenBox box = badge.box();
            surface.line(new HunterAtlasCanvas.Segment(badge.anchor().x(), badge.anchor().z(), (box.left() + box.right()) / 2.0, (box.top() + box.bottom()) / 2.0), color(badge), 1, 0, false);
        }
        for (HunterAtlasBadge badge : badges) if (badge.kind() != HunterAtlasBadge.Kind.SINGLE && badge.kind() != HunterAtlasBadge.Kind.DOCK && badge.box().width() > 0) draw(badge, badge == hovered);
    }

    private void draw(HunterAtlasBadge badge, boolean hovered) {
        HunterScreenBox box = badge.box();
        if (hovered) frame(new HunterScreenBox(box.left() - 2, box.top() - 2, box.right() + 2, box.bottom() + 2), HunterMapTheme.HOVER_OUTLINE);
        HunterScreenBox main = badge.hasChip() ? new HunterScreenBox(box.left(), box.top(), badge.chipBox().left(), box.bottom()) : box;
        part(main, badge.label(), color(badge));
        if (badge.hasChip()) part(badge.chipBox(), badge.chip(), HunterAtlasData.Marker.CANDIDATE.color);
    }

    private void part(HunterScreenBox box, String label, int color) {
        surface.box(box.left(), box.top(), box.right(), box.bottom(), color);
        surface.box(box.left() + 1, box.top() + 1, box.right() - 1, box.bottom() - 1, FILL);
        surface.text(box.left() + 2, box.top() + 2, label, color);
    }

    private int color(HunterAtlasBadge badge) { return badge.kind() == HunterAtlasBadge.Kind.CHIP || badge.kind() == HunterAtlasBadge.Kind.DOCK ? CHIP_COLOR : HunterAtlasGroupLabel.badge(badge.group()).color(); }

    private void frame(HunterScreenBox box, int color) {
        surface.box(box.left(), box.top(), box.right(), box.top() + 1, color);
        surface.box(box.left(), box.bottom() - 1, box.right(), box.bottom(), color);
        surface.box(box.left(), box.top(), box.left() + 1, box.bottom(), color);
        surface.box(box.right() - 1, box.top(), box.right(), box.bottom(), color);
    }
}
