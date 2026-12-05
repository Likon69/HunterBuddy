package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalShape;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalSite;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckPortal {
    private final List<BlockPos> placed = new ArrayList<>();
    private HunterPortalSite site;
    private HunterPortalShape sourcePortal;
    private HunterPortalShape destinationPortal;
    private boolean siteReached;

    public void chooseSite(HunterPortalSite chosen) { site = chosen; }
    public void noteSourcePortal(HunterPortalShape portal) { sourcePortal = portal; }
    void noteDestinationPortal(HunterPortalShape portal) { destinationPortal = portal; }
    public void noteSiteReached() { siteReached = true; }
    void clearSite() { site = null; }
    void clearSource() { sourcePortal = null; }
    void noteSiteUnreached() { siteReached = false; }

    public HunterPortalSite site() { return site; }

    public HunterPortalShape sourcePortal() { return sourcePortal; }

    public HunterPortalShape destinationPortal() { return destinationPortal; }

    public List<BlockPos> placed() { return java.util.Collections.unmodifiableList(placed); }

    boolean siteReached() { return siteReached; }

    public boolean notePlaced(BlockPos value) { return placed.add(value); }
}
