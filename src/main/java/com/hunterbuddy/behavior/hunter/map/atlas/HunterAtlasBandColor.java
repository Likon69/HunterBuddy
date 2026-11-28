package com.hunterbuddy.behavior.hunter.map.atlas;

final class HunterAtlasBandColor {
    private HunterAtlasBandColor() {}

    static int carried(int reference, int band, int source) {
        return 0xff000000 | channel(reference, band, source, 16) << 16 | channel(reference, band, source, 8) << 8 | channel(reference, band, source, 0);
    }

    private static int channel(int reference, int band, int source, int shift) {
        return (int) Math.round((double) (source >> shift & 255) * (band >> shift & 255) / (reference >> shift & 255));
    }
}
