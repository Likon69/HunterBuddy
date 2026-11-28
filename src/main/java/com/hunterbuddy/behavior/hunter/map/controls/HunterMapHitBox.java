package com.hunterbuddy.behavior.hunter.map.controls;

public record HunterMapHitBox(int left, int top, int right, int bottom) {
    public boolean contains(double x, double y) { return x >= left && x < right && y >= top && y < bottom; }
}
