package com.hunterbuddy.behavior.hunter.map.atlas;

public record HunterScreenBox(int left, int top, int right, int bottom) {
    public static HunterScreenBox around(double x, double z, int half) {
        int cx = (int) Math.round(x), cz = (int) Math.round(z);
        return new HunterScreenBox(cx - half, cz - half, cx + half + 1, cz + half + 1);
    }

    public int width() { return right - left; }

    public int height() { return bottom - top; }

    public boolean touches(HunterScreenBox other, int margin) {
        return left - margin < other.right && right + margin > other.left && top - margin < other.bottom && bottom + margin > other.top;
    }

    public boolean contains(double x, double z) { return x >= left && x < right && z >= top && z < bottom; }

    public boolean within(HunterScreenBox area) { return left >= area.left && right <= area.right && top >= area.top && bottom <= area.bottom; }

    public HunterScreenBox shifted(int dx, int dz) { return new HunterScreenBox(left + dx, top + dz, right + dx, bottom + dz); }
}
