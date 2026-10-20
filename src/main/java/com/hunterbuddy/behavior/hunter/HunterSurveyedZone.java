package com.hunterbuddy.behavior.hunter;

public record HunterSurveyedZone(HunterDimension dimension, long center, int radius) {
    public boolean contains(HunterDimension current, long cell, int margin) {
        return dimension == current && Math.max(Math.abs(HunterCell.x(cell) - HunterCell.x(center)),
            Math.abs(HunterCell.z(cell) - HunterCell.z(center))) <= radius + margin;
    }
}
