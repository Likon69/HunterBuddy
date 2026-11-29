package com.hunterbuddy.behavior.hunter.journal.alerts;

import com.hunterbuddy.behavior.core.runtime.Node;

public final class HunterStageId {
    private static final char SEPARATOR = '/';
    private static final int LEAF_DEPTH = 1;
    private static final int RECOVERY_DEPTH = 2;
    private static final char INDEX_MARK = ':';
    private static final String UNBOUND = "unbound:";

    private HunterStageId() {}

    public static String ofLeaf(Node leaf, String label) {
        String parent = strip(leaf.path(), LEAF_DEPTH, label);
        return underRefusalNote(parent) ? strip(parent, LEAF_DEPTH, label) : parent;
    }

    public static String ofRefusal(Node refusal, String label) { return strip(refusal.path(), LEAF_DEPTH, label); }

    public static String ofRecovery(Node recovery, String label) { return strip(recovery.path(), RECOVERY_DEPTH, label); }

    public static String tag(String id) { return Integer.toHexString(id.hashCode()); }

    private static boolean underRefusalNote(String path) {
        String segment = path.substring(path.lastIndexOf(SEPARATOR) + 1);
        int colon = segment.indexOf(INDEX_MARK);
        return segment.substring(colon + 1).startsWith(HunterNoteLeafRefusal.NAME_PREFIX);
    }

    private static String strip(String path, int depth, String label) {
        String parent = path;
        for (int level = 0; level < depth; level++) {
            int cut = parent.lastIndexOf(SEPARATOR);
            if (cut < 0) return UNBOUND + label;
            parent = parent.substring(0, cut);
        }
        return parent;
    }
}
