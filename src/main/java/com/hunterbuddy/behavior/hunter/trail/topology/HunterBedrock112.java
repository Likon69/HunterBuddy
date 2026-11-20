package com.hunterbuddy.behavior.hunter.trail.topology;

import java.util.Random;
import java.util.function.IntPredicate;

public final class HunterBedrock112 {
    public Result compare(int chunkX, int chunkZ, IntPredicate bedrock) {
        Random random = new Random(chunkX * 341873128712L + chunkZ * 132897987541L);
        int matches = 0;
        int compared = 0;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            random.nextDouble();
            random.nextDouble();
            random.nextDouble();
            for (int y = 127; y >= 0; y--) {
                boolean ordinary = y < 127 - random.nextInt(5) && y > random.nextInt(5);
                if (!(y >= 1 && y <= 4 || y >= 123 && y <= 126)) continue;
                if (bedrock.test(y << 8 | z << 4 | x) == !ordinary) matches++;
                compared++;
            }
        }
        return new Result(matches, compared);
    }

    public record Result(int matches, int compared) {}
}
