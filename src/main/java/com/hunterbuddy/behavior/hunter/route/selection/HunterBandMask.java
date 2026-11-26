package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public final class HunterBandMask {
    public static final int BORDER = 1;
    private static final double UNREACHED = 1e20;
    private static final double FAR = 1e30;

    private final int minX, minZ, width, height;
    private final boolean[] cells;

    public HunterBandMask(Collection<Long> band) { this(band, BORDER); }

    public HunterBandMask(Collection<Long> band, int padding) {
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (long cell : band) {
            x0 = Math.min(x0, HunterCell.x(cell));
            x1 = Math.max(x1, HunterCell.x(cell));
            z0 = Math.min(z0, HunterCell.z(cell));
            z1 = Math.max(z1, HunterCell.z(cell));
        }
        boolean empty = band.isEmpty();
        minX = empty ? 0 : x0 - padding;
        minZ = empty ? 0 : z0 - padding;
        width = empty ? 1 : x1 - x0 + 1 + 2 * padding;
        height = empty ? 1 : z1 - z0 + 1 + 2 * padding;
        cells = new boolean[width * height];
        for (long cell : band) cells[index(HunterCell.x(cell) - minX, HunterCell.z(cell) - minZ)] = true;
    }

    private HunterBandMask(HunterBandMask like, boolean[] cells) {
        minX = like.minX;
        minZ = like.minZ;
        width = like.width;
        height = like.height;
        this.cells = cells;
    }

    public int minX() { return minX; }

    public int minZ() { return minZ; }

    public int width() { return width; }

    public int height() { return height; }

    public int index(int x, int z) { return z * width + x; }

    public boolean at(int x, int z) { return x >= 0 && z >= 0 && x < width && z < height && cells[index(x, z)]; }

    public boolean contains(long cell) { return at(HunterCell.x(cell) - minX, HunterCell.z(cell) - minZ); }

    public int count() {
        int count = 0;
        for (boolean cell : cells) if (cell) count++;
        return count;
    }

    public List<Set<Long>> components() {
        List<Set<Long>> components = new ArrayList<>();
        boolean[] seen = new boolean[cells.length];
        for (int start = 0; start < cells.length; start++) {
            if (!cells[start] || seen[start]) continue;
            Set<Long> component = new HashSet<>();
            List<Integer> stack = new ArrayList<>(List.of(start));
            seen[start] = true;
            while (!stack.isEmpty()) {
                int at = stack.removeLast();
                int x = at % width, z = at / width;
                component.add(HunterCell.key(x + minX, z + minZ));
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (!at(x + dx, z + dz) || seen[index(x + dx, z + dz)]) continue;
                    seen[index(x + dx, z + dz)] = true;
                    stack.add(index(x + dx, z + dz));
                }
            }
            components.add(component);
        }
        return components;
    }

    public boolean[] copyOfCells() { return cells.clone(); }

    public Set<Long> asCells() {
        Set<Long> set = new HashSet<>();
        for (int z = 0; z < height; z++) for (int x = 0; x < width; x++) if (cells[index(x, z)]) set.add(HunterCell.key(x + minX, z + minZ));
        return set;
    }

    public HunterBandMask closed(double radius) { return grown(radius, false).grown(radius, true); }

    private HunterBandMask grown(double radius, boolean erode) {
        int reach = (int) Math.ceil(radius);
        boolean[] next = new boolean[cells.length];
        for (int z = 0; z < height; z++) for (int x = 0; x < width; x++) {
            boolean any = false, all = true;
            for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
                if (Math.hypot(dx, dz) > radius) continue;
                boolean on = at(x + dx, z + dz);
                any |= on;
                all &= on;
            }
            next[index(x, z)] = erode ? all : any;
        }
        return new HunterBandMask(this, next);
    }

    public double[] distanceToOutside() {
        double[] squared = new double[cells.length];
        for (int at = 0; at < cells.length; at++) squared[at] = cells[at] ? UNREACHED : 0;
        double[] line = new double[Math.max(width, height)];
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < height; z++) line[z] = squared[index(x, z)];
            double[] out = transform(line, height);
            for (int z = 0; z < height; z++) squared[index(x, z)] = out[z];
        }
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) line[x] = squared[index(x, z)];
            double[] out = transform(line, width);
            for (int x = 0; x < width; x++) squared[index(x, z)] = out[x];
        }
        double[] distance = new double[cells.length];
        for (int at = 0; at < cells.length; at++) distance[at] = Math.sqrt(squared[at]);
        return distance;
    }

    private static double[] transform(double[] f, int n) {
        double[] d = new double[n];
        int[] v = new int[n];
        double[] z = new double[n + 1];
        int k = 0;
        z[0] = -FAR;
        z[1] = FAR;
        for (int q = 1; q < n; q++) {
            double s;
            while (true) {
                int p = v[k];
                s = ((f[q] + (double) q * q) - (f[p] + (double) p * p)) / (2.0 * q - 2.0 * p);
                if (s <= z[k] && k > 0) k--; else break;
            }
            k++;
            v[k] = q;
            z[k] = s;
            z[k + 1] = FAR;
        }
        k = 0;
        for (int q = 0; q < n; q++) {
            while (z[k + 1] < q) k++;
            d[q] = (double) (q - v[k]) * (q - v[k]) + f[v[k]];
        }
        return d;
    }
}
