package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import net.minecraft.util.math.BlockPos;

public final class HunterCheckJourney {
    private HunterCheckPoint nether;
    private HunterCheckPoint source;
    private HunterCheckPoint expected;
    private HunterCheckPoint destination;
    private HunterCheckPoint returnArrival;
    private long arrivedAt;
    private long departedAt;
    private boolean atArea;
    private boolean returned;
    private BlockPos exit;
    private boolean returnPortalSearched;

    private final HunterDimension originDimension;

    HunterCheckJourney(HunterDimension originDimension, HunterCheckPoint point) {
        this.originDimension = originDimension;
        source = point;
        nether = originDimension == HunterDimension.NETHER ? point : projected(point);
        expected = projected(point);
    }

    HunterCheckPoint projected(HunterCheckPoint point) {
        return originDimension == HunterDimension.NETHER ? point.overworld() : new HunterCheckPoint(point.x() / 8, point.y(), point.z() / 8);
    }

    public void armPassage(HunterRoute route) {
        departedAt = System.currentTimeMillis();
        source = new HunterCheckPoint(route.world().client().player.getX(), route.world().client().player.getY(), route.world().client().player.getZ());
        nether = originDimension == HunterDimension.NETHER ? source : projected(source);
        expected = projected(source);
    }

    void locateReturn(HunterRoute route) { destination = returnArrival != null ? returnArrival : HunterCheckPoint.at(route.player().feet()); }
    void noteDeparture() { departedAt = System.currentTimeMillis(); }
    public void confirmDestinationArrival() { arrivedAt = System.currentTimeMillis(); }
    public void confirmReturned() { returned = true; }
    public void noteExit(BlockPos point) { exit = point; }
    public void markReturnPortalSearched() { returnPortalSearched = true; }
    void noteAreaReached() { atArea = true; }
    void leaveArea() { atArea = false; }
    void noteDestination(HunterCheckPoint point) { destination = point; }
    public void observeReturnArrival(HunterRoute route) { returnArrival = HunterCheckPoint.at(route.player().feet()); }

    public HunterCheckPoint nether() { return nether; }

    public HunterCheckPoint source() { return source; }

    HunterCheckPoint expected() { return expected; }

    public HunterCheckPoint destination() { return destination; }

    public HunterCheckPoint returnArrival() { return returnArrival; }

    long arrivedAt() { return arrivedAt; }

    public long departedAt() { return departedAt; }

    public boolean returned() { return returned; }

    public BlockPos exit() { return exit; }

    boolean returnPortalSearched() { return returnPortalSearched; }

    boolean atArea() { return atArea; }
}
