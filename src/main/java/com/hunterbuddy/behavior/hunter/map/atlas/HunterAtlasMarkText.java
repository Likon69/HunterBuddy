package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HunterAtlasMarkText {
    private static final Pattern SIGNAL = Pattern.compile("^SIGNAL_([A-Z_]+) x(\\d+)(?:\\s|$)");
    private static final Pattern EVIDENCE = Pattern.compile("\\b([A-Z_]+) x(\\d+)\\b");
    private static final Pattern DETECTOR = Pattern.compile("\\b(life|support|storage|shulkers|constructionChunks)=(\\d+)(?:/\\d+)?\\b");
    private static final int MAX_CLUES = 3;
    private static final int MAX_CLUE_CHARACTERS = 120;

    private HunterAtlasMarkText() {}

    static String candidate(HunterNode node, String lastConstraint) {
        List<String> lines = new ArrayList<>();
        lines.add("Candidate — " + nature(node));
        String assessment = node.reasons().isEmpty() ? "" : assessment(node.decision());
        if (!assessment.isEmpty()) lines.add("Assessment: " + assessment + (assessment.equals("Crossing supported") ? " (conditions apply)" : ""));
        List<String> reasons = node.reasons().stream().map(HunterAtlasMarkText::decisionReason).filter(value -> !value.isEmpty()).distinct().toList();
        if (!reasons.isEmpty()) lines.add("Reason: " + String.join(", ", reasons));
        if (lastConstraint != null && !lastConstraint.isBlank()) lines.add("Last reported constraint: " + lastConstraint);
        List<String> clues = node.reasons().stream().map(HunterAtlasMarkText::clue).filter(value -> !value.isEmpty()).distinct().toList();
        if (!clues.isEmpty()) lines.add("Clues: " + clueSummary(clues));
        lines.add(lines.size() == 1 ? "Details unavailable" : "Latest assessment; historical trigger unknown.");
        return String.join("\n", lines);
    }

    private static String nature(HunterNode node) {
        String square = switch (node.square()) {
            case SQUARE_PORTAL_112 -> "old portal square";
            case SQUARE_PORTAL_MODERN -> "modern portal square";
            case SQUARE_PASSAGE_MODERN -> "modern portal passage";
            case SEEN_PORTAL -> "seen portal";
            case OWN_PORTAL -> "own portal";
            case SIGNAL_MOTIF -> "signal motif";
            case NONE -> null;
        };
        if (square != null) return square + (node.side() > 0 ? " " + node.side() + "x" + node.side() : "");
        return switch (node.kind()) {
            case FORK -> "trail fork";
            case CROSSING -> "trail crossing";
            case END -> "trail end";
            case SQUARE -> "portal square";
            case HUB -> "trail hub";
            case STOP -> "trail stop";
        };
    }

    private static String assessment(String decision) {
        return switch (decision) {
            case "OBSERVE" -> "Observation";
            case "CROSS", "CROSS_ALWAYS" -> "Crossing supported";
            case "EXPLORE_FRONTIER" -> "Frontier exploration";
            default -> "";
        };
    }

    private static String clueSummary(List<String> clues) {
        String summary = String.join(", ", clues.subList(0, Math.min(MAX_CLUES, clues.size())));
        if (clues.size() > MAX_CLUES || summary.length() > MAX_CLUE_CHARACTERS) {
            return summary.substring(0, Math.min(summary.length(), MAX_CLUE_CHARACTERS - 3)).stripTrailing() + "...";
        }
        return summary;
    }

    private static String countedSignal(String kind, String count) {
        String label = switch (kind) {
            case "XP" -> "XP";
            case "MOB_EQUIPPED" -> "mob equipment";
            case "CHEST" -> "chests";
            case "SHULKER" -> "shulkers";
            default -> kind.toLowerCase(Locale.ROOT).replace('_', ' ');
        };
        return label + " ×" + count;
    }

    private static String clue(String note) {
        var signal = SIGNAL.matcher(note);
        if (signal.find()) return countedSignal(signal.group(1), signal.group(2));
        if (note.startsWith("KNOWN_SHADOW=")) return "known trail link";
        if (note.startsWith("EXACT_SHADOW_MATCH=")) return "matching trail link";
        if (note.startsWith("REMOTE_CONFIRMED_END ")) return "confirmed remote trail end";
        if (note.startsWith("GEOMETRIC_JUNCTION ")) return "trail junction";
        if (note.startsWith("FRESH_OTHER_M_ESTIMATE ")) return "estimated recent loading by another player";
        if (note.startsWith("OLD_112_FIRST_LOAD_BY_OTHER ")) return "old chunks first loaded by another player";
        if (note.startsWith("OBSERVED_ACTIVE_PORTAL ")) return "active portal observed";
        if (note.startsWith("POSSIBLE_ENTITY_OR_IMMEDIATE_RETURN ")) return "possible entity passage or immediate return";
        if (note.startsWith("POSSIBLE_LIT_OVERWORLD_PORTAL ")) return "possible lit Overworld portal";
        if (note.startsWith("STOP_WIDTH ")) return "trail width measured";
        return "";
    }

    private static String decisionReason(String note) {
        if (note.startsWith("ROUTE_VALUE ")) return "crossing value assessed";
        return switch (note) {
            case "UNCONFIRMED_END_NO_CHECK" -> "trail end not confirmed";
            case "TRANSIT_NODE_NO_CHECK" -> "transit point";
            case "CROSSES_WITHOUT_VALUE_CHECK" -> "no value check required";
            case "PUBLIC_HIGHWAY_NO_CHECK" -> "public highway";
            case "KNOWN_PORTAL_EXCLUSION_128_OW_BLOCKS" -> "known portal nearby";
            case "NODE_NOT_A_CHECK_CANDIDATE" -> "not eligible for a crossing";
            case "not retained" -> "not retained";
            default -> "";
        };
    }

    public static String title(HunterAtlas atlas, HunterAtlasData.Mark mark) {
        if (mark.marker() == HunterAtlasData.Marker.CANDIDATE) {
            String note = atlas.note(mark.id());
            return note.isBlank() ? "Candidate" : note.lines().findFirst().orElse("Candidate");
        }
        if (mark.marker() == HunterAtlasData.Marker.BASE) return "Detected " + (mark.stash() ? "stash" : "base");
        return mark.label();
    }

    public static String details(HunterAtlas atlas, HunterAtlasData.Mark mark) {
        String note = atlas.note(mark.id());
        if (mark.marker() == HunterAtlasData.Marker.CANDIDATE) return note.isBlank()
            ? "Candidate\nDetails unavailable"
            : note;
        String title = title(atlas, mark);
        if (mark.marker() == HunterAtlasData.Marker.BASE) return discovery(title, note, mark.stash());
        return note.isBlank() ? title : title + "\n" + note.replace(" | ", "\n");
    }

    private static String discovery(String title, String note, boolean stash) {
        List<String> lines = new ArrayList<>(List.of(title));
        List<String> clues = new ArrayList<>();
        var evidence = EVIDENCE.matcher(note);
        while (evidence.find()) clues.add(countedSignal(evidence.group(1), evidence.group(2)));
        List<String> counts = new ArrayList<>();
        var detector = DETECTOR.matcher(note);
        while (detector.find()) {
            String label = switch (detector.group(1)) {
                case "storage" -> stash ? "storage" : "";
                case "shulkers" -> stash ? "shulkers" : "";
                case "life" -> stash ? "" : "life signs";
                case "support" -> stash ? "" : "support";
                case "constructionChunks" -> stash ? "" : "construction chunks";
                default -> "";
            };
            if (!label.isEmpty()) counts.add(label + " " + detector.group(2));
        }
        if (!counts.isEmpty()) lines.add("Detector: " + String.join(", ", counts));
        if (!clues.isEmpty()) lines.add("Clues: " + clueSummary(clues));
        if (lines.size() == 1) lines.add("Details unavailable");
        return String.join("\n", lines);
    }
}
