package com.hunterbuddy.behavior.hunter.trail.navigation;

import java.util.List;

public record HunterTuning(int radius, int minHits, int minSpan, double maxResidual, int minWidthSamples,
                           int minGap, double gapMultiplier, double isolation, int hubSegments,
                           double crossingAngle, int remoteBlocks, double publicMultiplier,
                           int freshWeight, int squareWeight, int endWeight,
                           int geometryWeight, int portalWeight, long freshMaxAgeMs, int hubRadius, double widthAxisAngle,
                           List<Integer> squareSides, int minKnownPerimeter, double denseOldRatio,
                           double virginPriority, double highwayTolerance, double highwayFollowRatio, double departurePriority,
                           int noTraceWeight, int passageMinSide, int passageMaxSide, double passageReloaded,
                           double passageVirgin, int passageMinCells, int passageSlack, int passageWeight,
                           double stopWidthFactor, int stopMaxLength, double equalAlignmentAngle) {
    public HunterTuning {
        squareSides = List.copyOf(squareSides);
    }
}
