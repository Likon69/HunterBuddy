package com.hunterbuddy.behavior.hunter;

public record HunterCrossing(String id, HunterDimension from, HunterDimension to,
                             HunterCheckPoint source, HunterCheckPoint destination) {
}
