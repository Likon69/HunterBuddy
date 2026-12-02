package com.hunterbuddy.behavior.hunter.map.minimap;

import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;

final class HunterMinimapPlan {
    interface Measure {
        double width(String text, double scale);

        double lineHeight(double scale);
    }

    record Scales(double heading, double small) {}

    record Rows(Scales scales, boolean compact, double header, double progress, double footer) {}

    record Placed(String text, double x, double y, double scale) {
        double width(Measure measure) { return measure.width(text, scale); }
    }

    record Labels(HunterMinimapLayout.Rect badge, Placed status, Placed reason, Placed dimension, Placed percent, Placed distance, Placed session, Placed refused) {}

    private static final Scales[] LADDER = {new Scales(2, 1.5), new Scales(1.75, 1.5), new Scales(1.5, 1.25), new Scales(1.25, 1.25), new Scales(1.25, 1), new Scales(1, 1)};
    private static final Scales[] GRID = {new Scales(2, 2), new Scales(1, 1)};
    private static final Scales FLOOR = new Scales(1, 1);
    private static final double[] COMPACT_LADDER = {2, 1.75, 1.5, 1.25, 1};
    private static final double[] COMPACT_GRID = {2, 1};
    private static final double MARGIN = 8;
    private static final double COMPACT_GAP = 4;
    private static final double HEADER_HEIGHT = 26;
    private static final double PROGRESS_HEIGHT = 24;
    private static final double FOOTER_HEIGHT = 22;
    private static final double LINE_PADDING = 4;
    private static final double LINE_GAP = 1;
    private static final double STATUS_START = HunterMinimapFrame.PADDING * 2 + HunterMinimapFrame.DOT;
    private static final double BADGE_EDGE = HunterMinimapFrame.PADDING / 2;
    private static final double STATUS_BADGE_GAP = HunterMinimapFrame.PADDING / 2;
    private static final String ELLIPSIS = "...";

    private HunterMinimapPlan() {}

    static Rows rows(double outerWidth, boolean integerGrid, Measure measure) {
        double layoutScale = Math.max(HunterMinimapLayout.MIN_CHROME_SCALE, outerWidth / HunterMinimapLayout.BASE_WIDTH);
        double inner = Math.max(1, outerWidth - HunterMinimapLayout.BORDER * 2);
        boolean compact = outerWidth < HunterMinimapFrame.COMPACT_WIDTH;
        Scales chosen = compact ? compactScales(inner, layoutScale, integerGrid, measure) : fullScales(inner, layoutScale, outerWidth, integerGrid, measure);
        double heading = measure.lineHeight(chosen.heading()), small = measure.lineHeight(chosen.small());
        double header = compact ? heading + LINE_PADDING * 2 * layoutScale : heading + small + (LINE_GAP + LINE_PADDING * 2) * layoutScale;
        return new Rows(chosen, compact, Math.max(HEADER_HEIGHT * layoutScale, header),
            Math.max(PROGRESS_HEIGHT * layoutScale, heading + LINE_PADDING * 2 * layoutScale), Math.max(FOOTER_HEIGHT * layoutScale, small + LINE_PADDING * 2 * layoutScale));
    }

    private static Scales fullScales(double inner, double layoutScale, double outerWidth, boolean integerGrid, Measure measure) {
        for (Scales candidate : integerGrid ? GRID : LADDER) if (headerFits(candidate, inner, layoutScale, outerWidth, measure)) return candidate;
        return FLOOR;
    }

    private static Scales compactScales(double inner, double layoutScale, boolean integerGrid, Measure measure) {
        for (double candidate : integerGrid ? COMPACT_GRID : COMPACT_LADDER) {
            double status = 0;
            for (HunterMinimapReadout.Status each : HunterMinimapReadout.Status.values()) status = Math.max(status, measure.width(each.compactLabel(), candidate));
            if (status + compactStatusRoomTaken(layoutScale) <= inner) return new Scales(candidate, candidate);
        }
        return FLOOR;
    }

    private static double compactStatusRoomTaken(double layoutScale) {
        return (HunterMinimapFrame.BADGE_COMPACT + STATUS_START + BADGE_EDGE) * layoutScale + COMPACT_GAP;
    }

    private static boolean headerFits(Scales scales, double inner, double layoutScale, double outerWidth, Measure measure) {
        double status = 0;
        for (HunterMinimapReadout.Status each : HunterMinimapReadout.Status.values()) status = Math.max(status, measure.width(each.label(), scales.heading()));
        double badge = badgeWidth(outerWidth, layoutScale, Math.max(measure.width("Overworld", scales.small()), measure.width("Nether", scales.small())));
        return status + badge + (STATUS_START + BADGE_EDGE + STATUS_BADGE_GAP) * layoutScale <= inner;
    }

    private static double badgeWidth(double outerWidth, double layoutScale, double dimensionText) {
        return outerWidth < HunterMinimapFrame.COMPACT_WIDTH ? HunterMinimapFrame.BADGE_COMPACT * layoutScale : HunterMinimapFrame.chromeWidth() * layoutScale + dimensionText;
    }

    static Labels labels(HunterMinimapLayout layout, HunterMinimapReadout.View view, Rows rows, double dock, Measure measure, UnaryOperator<String> mask) {
        if (rows.compact()) return compactLabels(layout, view, rows, measure);
        double scale = layout.scale(), padding = HunterMinimapFrame.PADDING * scale;
        double heading = rows.scales().heading(), small = rows.scales().small();
        double headingHeight = measure.lineHeight(heading), smallHeight = measure.lineHeight(small);
        var header = layout.header();
        boolean compact = layout.outer().width() < HunterMinimapFrame.COMPACT_WIDTH;
        double statusWidth = measure.width(view.status().label(), heading);
        double dimensionWidth = measure.width(view.dimensionLabel(), small);
        double badgeWidth = badgeWidth(layout.outer().width(), scale, dimensionWidth);
        double taken = (BADGE_EDGE + STATUS_BADGE_GAP + STATUS_START) * scale;
        boolean dimensionText = !compact && statusWidth + badgeWidth + taken <= header.width();
        if (!dimensionText) badgeWidth = HunterMinimapFrame.BADGE_COMPACT * scale;
        var badge = new HunterMinimapLayout.Rect(header.right() - badgeWidth - BADGE_EDGE * scale, header.y() + padding / 2, badgeWidth, header.height() - padding);
        double room = header.width() - badgeWidth - taken;
        String status = fit(view.status().label(), room, heading, measure);
        String reason = "";
        boolean twoLines = headingHeight + smallHeight + LINE_GAP * scale <= header.height();
        if (view.reason() != null && twoLines && status.equals(view.status().label())) reason = fit(compactReason(mask.apply(view.reason())), room, small, measure);
        double block = reason.isEmpty() ? headingHeight : headingHeight + LINE_GAP * scale + smallHeight;
        double statusX = header.x() + STATUS_START * scale, statusY = header.y() + (header.height() - block) / 2;
        var placedReason = new Placed(reason, statusX, statusY + headingHeight + LINE_GAP * scale, small);
        var placedDimension = new Placed(dimensionText ? view.dimensionLabel() : "", badge.x() + (HunterMinimapFrame.PADDING + HunterMinimapFrame.ICON) * scale,
            badge.y() + (badge.height() - smallHeight) / 2, small);
        Placed percent = percent(layout, view, headingHeight, smallHeight, heading, small, measure);
        var map = layout.map();
        double distanceRoom = map.width() - padding * 4 - HunterMinimapFrame.ICON * scale / 2;
        String distance = firstFitting(view.distanceVariants(), distanceRoom, small, measure);
        double distanceWidth = measure.width(distance, small);
        var placedDistance = new Placed(distance, map.right() - padding - distanceWidth, map.y() + padding, small);
        String session = firstFitting(view.sessionVariants(), layout.footer().width() - padding * 2 - dock, small, measure);
        var placedSession = new Placed(session, layout.footer().x() + padding, layout.footer().y() + (layout.footer().height() - smallHeight) / 2, small);
        var refused = new Placed(view.refused() ? "Refused" : "", map.x() + padding, map.bottom() - padding - smallHeight, small);
        return new Labels(badge, new Placed(status, statusX, statusY, heading), placedReason, placedDimension, percent, placedDistance, placedSession, refused);
    }

    private static Labels compactLabels(HunterMinimapLayout layout, HunterMinimapReadout.View view, Rows rows, Measure measure) {
        double scale = layout.scale(), size = rows.scales().heading(), lineHeight = measure.lineHeight(size);
        var header = layout.header();
        double badgeWidth = HunterMinimapFrame.BADGE_COMPACT * scale;
        var badge = new HunterMinimapLayout.Rect(header.right() - badgeWidth - BADGE_EDGE * scale, header.y() + HunterMinimapFrame.PADDING * scale / 2, badgeWidth, header.height() - HunterMinimapFrame.PADDING * scale);
        String status = fit(view.status().compactLabel(), header.width() - compactStatusRoomTaken(scale), size, measure);
        var placedStatus = new Placed(status, header.x() + STATUS_START * scale, header.y() + (header.height() - lineHeight) / 2, size);
        var bar = HunterMinimapFrame.bar(layout);
        String percent = view.showsCoverage() ? view.coverage() + "%" : "";
        double percentWidth = measure.width(percent, size);
        boolean percentFits = !percent.isEmpty() && percentWidth <= layout.progress().right() - MARGIN - bar.right() - 1;
        var placedPercent = new Placed(percentFits ? percent : "", layout.progress().right() - MARGIN - percentWidth, layout.progress().y() + (layout.progress().height() - lineHeight) / 2, size);
        var map = layout.map();
        double distanceRoom = map.width() - MARGIN * 2 - HunterMinimapFrame.PADDING * scale * 3 - HunterMinimapFrame.ICON * scale / 2;
        String distance = view.hasGoal() ? firstFitting(List.of(view.distanceVariants().getLast()), distanceRoom, size, measure) : "";
        var placedDistance = new Placed(distance, map.right() - MARGIN - measure.width(distance, size), map.y() + MARGIN, size);
        String refused = view.refused() && measure.width("Refused", size) <= map.width() - MARGIN * 2 ? "Refused" : "";
        var placedRefused = new Placed(refused, map.x() + MARGIN, map.bottom() - MARGIN - lineHeight, size);
        return new Labels(badge, placedStatus, new Placed("", 0, 0, size), new Placed("", 0, 0, size), placedPercent, placedDistance, new Placed("", 0, 0, size), placedRefused);
    }

    private static Placed percent(HunterMinimapLayout layout, HunterMinimapReadout.View view, double headingHeight, double smallHeight, double heading, double small, Measure measure) {
        if (!view.showsCoverage()) return new Placed("", 0, 0, heading);
        double reserve = (HunterMinimapFrame.PERCENT_RESERVE - 2) * layout.scale(), x = layout.progress().right() - HunterMinimapFrame.PERCENT_RESERVE * layout.scale();
        String text = view.coverage() + "%";
        for (double candidate : new double[] {heading, small}) {
            if (measure.width(text, candidate) <= reserve) {
                double height = candidate == heading ? headingHeight : smallHeight;
                return new Placed(text, x, layout.progress().y() + (layout.progress().height() - height) / 2, candidate);
            }
        }
        return new Placed("", x, layout.progress().y(), small);
    }

    private static String firstFitting(List<String> variants, double room, double scale, Measure measure) {
        for (String variant : variants) if (measure.width(variant, scale) <= room) return variant;
        return "";
    }

    private static String fit(String text, double width, double scale, Measure measure) {
        if (measure.width(text, scale) <= width) return text;
        if (measure.width(ELLIPSIS, scale) >= width) return "";
        String kept = text;
        while (!kept.isEmpty() && measure.width(kept + ELLIPSIS, scale) > width) kept = kept.substring(0, kept.length() - 1);
        return kept.isBlank() ? "" : kept + ELLIPSIS;
    }

    private static String compactReason(String reason) {
        if (reason.startsWith("Turning back: ")) return reason.substring("Turning back: ".length());
        return switch (reason) {
            case "Resuming from a known trail point" -> "Known trail point";
            case "Supplies need refilling" -> "Refilling supplies";
            case "Trail data is unavailable" -> "Trail data unavailable";
            default -> reason;
        };
    }

    static List<String> distanceVariants(String distance) {
        if (distance.equals("-- ch")) return List.of("No goal");
        if (!distance.endsWith(" ch")) return List.of(distance);
        String chunks = distance.substring(0, distance.length() - " ch".length());
        return Arrays.asList(chunks + " chunks to goal", chunks + " chunks", distance);
    }
}
