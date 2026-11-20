package com.hunterbuddy.behavior.hunter.trail.map;

import java.util.List;

public record HunterLineBit(String branch, List<Long> path, double blocks, int outside) {
    public HunterLineBit {
        path = path == null ? List.of() : List.copyOf(path);
    }
}
