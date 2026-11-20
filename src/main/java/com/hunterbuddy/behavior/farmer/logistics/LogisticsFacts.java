package com.hunterbuddy.behavior.farmer.logistics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import com.hunterbuddy.behavior.farmer.base.BaseVisitContext;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.Collections;

public final class LogisticsFacts {
    private String profile;
    private String dimension;
    private boolean store;
    private boolean regear;
    private boolean exitTop;
    private boolean groundExitRequired;
    private boolean baseRequested;
    private int step;
    private String materialSite = "";
    private boolean reusedShelter;
    private int[] site;
    private int[] departure;
    private List<int[]> zone = new ArrayList<>();
    private int siteAttempts;
    private int[] building;
    private String buildingItem = "";
    private List<int[]> walls = new ArrayList<>();
    private List<String> wallItems = new ArrayList<>();
    private String enderContents = "";
    private String incomplete = "";
    private String exitItem = "";
    private int exitBaseline;
    private boolean exitBreaking;
    private ShulkerCycleFacts material = new ShulkerCycleFacts();
    private ShulkerCycleFacts divers = new ShulkerCycleFacts();
    private ShulkerCycleFacts reserve = new ShulkerCycleFacts();
    private TransferFacts transfer = new TransferFacts();

    public static int[] coordinates(BlockPos pos) {
        return new int[]{
            pos.getX(), pos.getY(), pos.getZ()
        };
    }

    public static BlockPos position(int[] pos) {
        return new BlockPos(pos[0], pos[1], pos[2]);
    }

    public FarmerZone activeZone() {
        return FarmerZone.restore(zone.stream().map(LogisticsFacts::position).toList());
    }

    public BlockPos origin() {
        return position(site);
    }

    public BlockPos chest() {
        return origin().east();
    }

    public BlockPos shulker() {
        return origin().south();
    }

    public BlockPos door() {
        return origin().north(2);
    }

    public void captureRequest(LogisticsContext logistics) {
        profile = logistics.profile().key();
        materialSite = logistics.request().materialSite();
        dimension = logistics.recordedDimension();
        store = logistics.storeRequested();
        regear = logistics.regearRequested();
        step = logistics.requestedStep();
        zone = logistics.zones().get().corners().stream().map(LogisticsFacts::coordinates).toList();
    }

    public void captureBase(BaseVisitContext visit) {
        profile = visit.facts().profile();
        dimension = visit.logistics().world().identity().dimensionKey();
        step = visit.facts().step();
        zone = visit.logistics().zones().get().corners().stream().map(LogisticsFacts::coordinates).toList();
    }

    public void retrySite() {
        site = null;
        reusedShelter = false;
        walls.clear();
        wallItems.clear();
        siteAttempts = Math.min(LogisticsSite.MAX_ATTEMPTS, siteAttempts + 1);
    }

    public void requireGroundExit() { exitTop = false; groundExitRequired = true; }

    public void recordWall(int[] position, Supplier<String> item) {
        walls.add(position);
        wallItems.add(item.get());
    }

    public void beginPlacement(int[] position, Supplier<String> item) {
        building = position;
        buildingItem = item.get();
    }

    public void confirmPlacement() { building = null; buildingItem = ""; }

    public void beginExitBreak(String item, IntSupplier baseline) {
        exitItem = item;
        exitBaseline = baseline.getAsInt();
        exitBreaking = true;
    }

    public void noteReserveResult(boolean requested, String status) {
        baseRequested = requested;
        if (baseRequested) incomplete = status;
        else incomplete = "";
    }

    public void boundSiteAttempts(int attempts) { siteAttempts = attempts; }
    public void chooseZone(List<int[]> corners) { zone = corners; }
    public void noteReusedShelter(boolean reused) { reusedShelter = reused; }
    public void chooseSite(int[] position) { site = position; }
    public void confirmDeparture(int[] position) { departure = position; }
    public void noteIncomplete(String reason) { incomplete = reason; }
    public void chooseTopExit(boolean requested) { exitTop = requested; }
    public void observeEnderContents(String contents) { enderContents = contents; }
    public void continueMaterialCycle(ShulkerCycleFacts next) { material = next; }
    public void continueMiscellaneousCycle(ShulkerCycleFacts next) { divers = next; }
    public void continueReserveCycle(ShulkerCycleFacts next) { reserve = next; }

    public String profile() { return profile; }
    public String dimension() { return dimension; }
    public boolean store() { return store; }
    public boolean regear() { return regear; }
    public boolean exitTop() { return exitTop; }
    public boolean groundExitRequired() { return groundExitRequired; }
    public boolean baseRequested() { return baseRequested; }
    public int step() { return step; }
    public String materialSite() { return materialSite; }
    public boolean reusedShelter() { return reusedShelter; }
    public int[] site() { return site; }
    public int[] departure() { return departure; }
    public int siteAttempts() { return siteAttempts; }
    public int[] building() { return building; }
    public String buildingItem() { return buildingItem; }
    public List<int[]> walls() { return walls == null ? null : Collections.unmodifiableList(walls); }
    public List<String> wallItems() { return wallItems == null ? null : Collections.unmodifiableList(wallItems); }
    public String enderContents() { return enderContents; }
    public String incomplete() { return incomplete; }
    public String exitItem() { return exitItem; }
    public int exitBaseline() { return exitBaseline; }
    public boolean exitBreaking() { return exitBreaking; }
    public ShulkerCycleFacts material() { return material; }
    public ShulkerCycleFacts divers() { return divers; }
    public ShulkerCycleFacts reserve() { return reserve; }
    public TransferFacts transfer() { return transfer; }
}
