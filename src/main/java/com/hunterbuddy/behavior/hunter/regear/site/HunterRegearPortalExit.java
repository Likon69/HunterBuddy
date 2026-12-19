package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterRegearPortalExit {
    public static final int EXIT_TICKS = 70;
    public static final int SEARCH_RADIUS = 7;
    static final int MAX_EXITS = 2;
    public static final int CUT_LIMIT = 2;
    private int attempts;
    private boolean walking;
    private boolean gaveUp;
    private boolean boxRefused;
    private BlockPos cutBox;
    private int cuts;
    private int siteWalks;

    public static boolean contact(BlockPos feet, Predicate<BlockPos> portal) {
        for (BlockPos level : new BlockPos[] {feet, feet.above()}) {
            if (portal.test(level) || portal.test(level.north()) || portal.test(level.south()) || portal.test(level.east()) || portal.test(level.west())) return true;
        }
        return false;
    }

    public static BlockPos target(BlockPos feet, Predicate<BlockPos> tenable, Predicate<BlockPos> boxFitsAround) {
        List<BlockPos> cells = new ArrayList<>();
        for (int dx = -SEARCH_RADIUS; dx <= SEARCH_RADIUS; dx++) {
            for (int dz = -SEARCH_RADIUS; dz <= SEARCH_RADIUS; dz++) {
                for (int dy = -1; dy <= 1; dy++) cells.add(feet.offset(dx, dy, dz));
            }
        }
        cells.sort(Comparator.comparingDouble(cell -> cell.distSqr(feet)));
        for (BlockPos cell : cells) if (tenable.test(cell) && boxFitsAround.test(cell.below())) return cell.immutable();
        return null;
    }

    public static boolean tenable(WorldReader world, BlockPos cell) {
        if (!world.inBounds(cell.above()) || !world.loaded(cell) || !world.loaded(cell.above()) || !world.loaded(cell.below())) return false;
        if (!world.state(cell).isAir() || !world.state(cell.above()).isAir()) return false;
        if (!world.state(cell.below()).isRedstoneConductor(world.client().level, cell.below())) return false;
        BlockPos below = cell.below();
        for (BlockPos near : new BlockPos[] {below, below.north(), below.south(), below.east(), below.west()}) {
            if (world.loaded(near) && world.state(near).is(Blocks.MAGMA_BLOCK)) return false;
        }
        return !HunterRegearBox.lavaNear(world, cell, 0, 1);
    }

    public void observe(boolean contact) {
        if (contact || walking) return;
        attempts = 0;
        gaveUp = false;
    }

    public boolean mayTry() { return attempts < MAX_EXITS; }

    void noteAttempt() { attempts++; }

    int attempts() { return attempts; }

    public void beginWalk() { walking = true; }

    public void endWalk() { walking = false; }

    public boolean walking() { return walking; }

    public void noteCut(BlockPos box) {
        if (!box.equals(cutBox)) {
            cutBox = box.immutable();
            cuts = 0;
        }
        cuts++;
    }

    public int cutsFor(BlockPos box) { return box.equals(cutBox) ? cuts : 0; }

    public void giveUp() {
        walking = false;
        gaveUp = true;
    }

    public boolean gaveUp() { return gaveUp; }

    public void noteBoxRefusal(boolean refused) { boxRefused = refused; }

    public boolean siteWalkLeft() { return siteWalks < MAX_EXITS; }

    public void clearRefusal() { boxRefused = false; }

    void noteSiteWalk() { siteWalks++; }

    public boolean boxRefused() { return boxRefused; }

    public void reset() {
        attempts = 0;
        walking = false;
        gaveUp = false;
        boxRefused = false;
        cutBox = null;
        cuts = 0;
        siteWalks = 0;
    }
}
