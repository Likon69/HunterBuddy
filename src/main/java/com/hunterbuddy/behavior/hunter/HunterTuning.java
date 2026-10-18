package com.hunterbuddy.behavior.hunter;

public record HunterTuning(int radius, int minHits, int minSpan, double maxResidual, int minWidthSamples,
                           int minGap, double gapMultiplier, double isolation, int hubSegments,
                           double crossingAngle, int remoteBlocks, double thinWidth, double continuity,
                           double highProbability, double mediumProbability, double lowProbability,
                           double gain, double checkCost, double moveCost, double publicMultiplier, double minCheckScore,
                           int freshWeight, int squareWeight, int spawnWeight, int endWeight,
                           int geometryWeight, int portalWeight, long freshMaxAgeMs, int hubRadius, double widthAxisAngle) {
}
