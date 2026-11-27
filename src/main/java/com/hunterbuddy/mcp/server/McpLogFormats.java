package com.hunterbuddy.mcp.server;

import java.util.List;
import java.util.regex.Pattern;

public final class McpLogFormats {
    public enum Unit { BLOCK, CHUNK, RELATIVE_BLOCK, RELATIVE_CHUNK, PACKED_CHUNK, HIDDEN }
    public enum Layout { PLAIN, ANALYSIS_WINDOW, DIMENSION_PREFIX }
    public record Format(String name, String source, Unit unit, Pattern pattern, Layout layout) {
        public Format(String name, String source, Unit unit, Pattern pattern) { this(name, source, unit, pattern, Layout.PLAIN); }
    }
    private static final String N = "-?\\d+(?:\\.\\d+)?";
    private static final String PAIR = N + "\\s*,\\s*" + N;
    private static final String TRIPLE = PAIR + "\\s*,\\s*" + N;
    private static final String END = "(?![\\d.,])";
    private static final List<Format> FORMATS = List.of(
        format("relative-chunk", "HunterChunkIntake:103; HunterSeedCensus:24", Unit.RELATIVE_CHUNK,
            "\\b(?:rel|centerFromPlayer)=(?<pos>" + PAIR + ")" + END),
        format("relative-motion", "HunterPassedWithoutCut:49,63", Unit.RELATIVE_BLOCK,
            "\\b(?:velocity|predictedDelta|desiredDelta|nativeDelta)=(?<pos>" + TRIPLE + "|" + PAIR + ")" + END),
        format("view-offset", "HunterViewTrace:12,24", Unit.RELATIVE_CHUNK,
            "^(?:HunterBot )?VIEW\\b.*?\\b(?:anchor|target)=(?<pos>" + PAIR + ")" + END),
        format("view-branch-offset", "HunterViewTrace:12,24", Unit.RELATIVE_CHUNK,
            "(?<=[@])(?<pos>" + PAIR + ")" + END),
        format("crossing-diag-target", "HunterCrossingDiag:17,22", Unit.RELATIVE_BLOCK,
            "^(?:HunterBot )?CROSSING_DIAG\\b.*?\\btarget=(?<pos>" + TRIPLE + ")" + END),
        format("block-position", "HunterCellText:10; HunterDropFlight:24; HunterRoute:1057; HunterRetargetNativePath:58",
            Unit.BLOCK, "\\b(?:player|target|goal|pos|at|center|from|to|carrot|predictedCell|actualCell|against|cell|service|near|stand|anchor|feet|destination|start|out)=(?<pos>"
                + TRIPLE + ")" + END),
        format("portal-interior", "HunterCheckInterior:27,34", Unit.BLOCK,
            "(?<pos>" + TRIPLE + ")(?==minecraft:)"),
        format("landing-offset", "HunterFindNativeLandingFloor:79", Unit.RELATIVE_BLOCK,
            "^(?:HunterBot )?PORTAL_LANDING_REFUSED\\b.*?(?:cells=|;)(?<pos>" + PAIR + ")(?=:)"),
        format("block-position-prose", "HunterLeaveStandingShulker:22; HunterNoteFound:26; HunterRegear:423",
            Unit.BLOCK, "(?:\\bat |ender-chest@|shulker@)(?<pos>" + TRIPLE + "|" + PAIR + ")" + END),
        format("blockpos-object", "Minecraft BlockPos.toString, external exception text", Unit.BLOCK,
            "BlockPos\\{(?<pos>x=" + N + ",\\s*y=" + N + ",\\s*z=" + N + ")\\}"),
        format("found-center", "HunterFoundWatch:101; HunterExploration:114; HunterFoundSite:19", Unit.BLOCK,
            "^(?:HunterBot )?(?:FOUND|PASSAGE_SQUARE)\\b.*?\\bcenter=(?<pos>" + PAIR + ")" + END),
        format("chunk-fields", "HunterExitRegistry:161,179,201; HunterPilot:710,1284; HunterRoute:626,968; HunterTrailMap:587,746",
            Unit.CHUNK, "\\b(?:chunk|attach|entrance|kept|stop|open-by|key|lastKnown|returnTo|cell|front|follow|selected|observe|tip|diverge)=(?<pos>" + PAIR + ")" + END),
        format("chunk-context", "HunterPilot:824,1284; HunterSearchSlots:82; HunterWatchSurvey:37; HunterRoute:507",
            Unit.CHUNK,
                "^(?:HunterBot )?(?:GOAL_DECISION|PERCEPTION_WAIT|TRAIL_END|PILOT_DECISION|TRANSIT_ABANDONED|ACQUIRE_BAND|ISLAND_CHOSEN|GROUP_CHOSEN|GROUP_REACHED|ISLAND_REACHED|SURVEY_SEEN|APPROACH_SWITCH|MAP_HANDOFF)\\b.*?\\b(?:player|goal|center|target|from|to)=(?<pos>"
                + PAIR + ")" + END),
        format("exit-box", "HunterExitRegistry:132", Unit.CHUNK,
            "\\bbox=(?<pos>" + PAIR + ":" + PAIR + ")" + END),
        format("coverage-runs", "HunterLineCoverage:111", Unit.CHUNK,
            "(?<pos>" + PAIR + ">" + PAIR + ")" + END),
        format("analysis-window", "HunterShadows:61; HunterWindow:47", Unit.BLOCK, Layout.ANALYSIS_WINDOW,
            "^(?:HunterBot )?SQUARE_PROJECTION\\b.*?\\bwindow=(?<pos>" + N + "\\.\\." + N + "," + N + "\\.\\." + N + ")" + END),
        format("exit-coordinate-id", "HunterExitRegistry:169,201; HunterPilot:239,343; HunterForkExits:47",
            Unit.CHUNK, Layout.DIMENSION_PREFIX, ":(?<pos>" + PAIR + ")" + END),
        format("node-coordinate-id", "HunterNode:55; HunterPortalFrames:87; HunterUserPortals:86", Unit.CHUNK, Layout.DIMENSION_PREFIX,
            "\\b(?:seen|user|FORK|CROSSING|END|STOP|PORTAL|SIGNAL_MOTIF|SQUARE|FRONTIER|HUB|CROSS|SKIP|NETHER|OVERWORLD)[A-Za-z0-9_:.-]*:(?<pos>-?\\d+:-?\\d+)(?![\\d:])"),
        format("frame-coordinate-id", "HunterPortalGeometry:48", Unit.BLOCK,
            "\\bframe:(?<pos>" + N + ":" + N + ":" + N + ")(?![\\d.])"),
        format("packed-cell", "HunterTrailMap:701,309; HunterTrailGraph:316; HunterTrailFrontiers:144; HunterCell:17", Unit.PACKED_CHUNK,
            "(?:\\b(?:cell|key|returnTo|lastKnown|tip)=|\\bjunction:)(?<pos>-?\\d+)(?![\\d.,])"),
        format("chunk-xz", "HunterAnalysis:104; HunterReturnToAnchor:36,39", Unit.CHUNK,
            "^(?:HunterBot )?(?:WINDOW_DONE|ANCHOR_REACHED|ANCHOR_PATH)\\b.*?(?<pos>x=" + N + " z=" + N + ")(?![\\d.])"),
        format("block-xz", "HunterEscapeReturn:31", Unit.BLOCK,
            "^(?:HunterBot )?ESCAPE_(?:START|RESUME)\\b.*?(?<pos>x=" + N + " z=" + N + ")(?![\\d.])"),
        format("unseen-cells", "HunterRoute:1626", Unit.CHUNK,
            "(?:cells=\\[|; )(?<pos>" + PAIR + ")(?= loaded=)"),
        format("unknown-xz", "Unclassified named position", Unit.HIDDEN,
            "\\b[xyzXYZ]=(?<pos>" + N + ")(?![\\d.])"),
        format("unknown-colon-triple", "unclassified coordinate id", Unit.HIDDEN,
            "[A-Za-z_][A-Za-z0-9_.-]*:(?<pos>-?\\d+:-?\\d+:-?\\d+)(?![\\d:])"),
        format("unknown-colon-id", "CoordinateCensor:19; unclassified coordinate id", Unit.HIDDEN,
            "[A-Za-z_][A-Za-z0-9_.:-]*:(?<pos>-?\\d+:-?\\d+)(?![\\d:])"),
        format("unknown-underscore", "CoordinateCensor:18", Unit.HIDDEN,
            "(?<pos>-?\\d+_-?\\d+)"),
        format("unknown-tuple", "CoordinateCensor:14; unclassified tuple", Unit.HIDDEN,
            "(?<![\\w.])(?<pos>" + TRIPLE + "|" + PAIR + "|" + N + "(?:\\s+" + N + "){1,2})(?![\\w.,])")
    );

    private McpLogFormats() {}
    public static List<Format> all() { return FORMATS; }

    private static Format format(String name, String source, Unit unit, String expression) {
        return new Format(name, source, unit, Pattern.compile(expression));
    }

    private static Format format(String name, String source, Unit unit, Layout layout, String expression) {
        return new Format(name, source, unit, Pattern.compile(expression), layout);
    }
}

