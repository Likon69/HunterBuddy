package com.hunterbuddy.behavior.hunter.trail.exits;

import java.util.ArrayList;
import java.util.List;

final class HunterExitChain {
    private HunterExitChain() {}

    static String check(HunterExit exit, long from, HunterExitReturn.Terrain terrain) {
        List<Long> path = path(exit);
        if (path.isEmpty()) return "chain=empty len=0";
        return "chain=" + verdict(path, from, terrain) + " len=" + path.size();
    }

    private static List<Long> path(HunterExit exit) {
        List<Long> path = new ArrayList<>(exit.backbone().reversed());
        boolean joined = !path.isEmpty() && !exit.fragment().isEmpty() && path.getLast().equals(exit.fragment().getFirst());
        path.addAll(joined ? exit.fragment().subList(1, exit.fragment().size()) : exit.fragment());
        return path;
    }

    private static String verdict(List<Long> path, long from, HunterExitReturn.Terrain terrain) {
        if (HunterExitReturn.apart(from, path.getFirst()) > 1) return "start";
        long previous = from;
        for (int rank = 0; rank < path.size(); rank++) {
            long cell = path.get(rank);
            if (HunterExitReturn.apart(previous, cell) > 1) return "gap@" + rank;
            if (!terrain.step(previous, cell)) return "step@" + rank;
            previous = cell;
        }
        return "ok";
    }
}
