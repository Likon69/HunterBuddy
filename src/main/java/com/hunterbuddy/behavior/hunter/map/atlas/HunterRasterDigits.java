package com.hunterbuddy.behavior.hunter.map.atlas;

final class HunterRasterDigits {
    static final int WIDTH = 3;
    static final int HEIGHT = 5;
    private static final String GLYPHS = "0123456789-";
    private static final String[] BITS = {"111101101101111", "010110010010111", "111001111100111", "111001111001111", "101101111001001",
        "111100111001111", "111100111101111", "111001001001001", "111101111101111", "111101111001111", "000000111000000"};

    private HunterRasterDigits() {}

    static boolean lit(char glyph, int column, int row) {
        int index = GLYPHS.indexOf(glyph);
        return index >= 0 && BITS[index].charAt(row * WIDTH + column) == '1';
    }
}
