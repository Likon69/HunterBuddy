package com.hunterbuddy.behavior.farmer.mining;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import com.hunterbuddy.behavior.farmer.survey.PatchMeasurement;
import java.util.Collections;

public final class MaterialSite {
    public static final int SHULKER_BLOCKS = 1728;
    private long shelterId;
    private int x;
    private int y;
    private int z;
    private int quantity;
    private long observedAt;
    private long verifiedAt;
    private long flightAvoidedUntil;
    private String status = "observed";
    private String reason = "";
    private boolean lowerBound;
    private boolean started;
    private List<Long> blocks = new ArrayList<>();

    public MaterialSite(BlockPos seed, int quantity, boolean lowerBound, long now) {
        shelterId = seed.asLong();
        x = seed.getX();
        y = seed.getY();
        z = seed.getZ();
        this.quantity = quantity;
        this.lowerBound = lowerBound;
        observedAt = now;
    }

    public BlockPos seed() {
        return new BlockPos(x, y, z);
    }

    public boolean usable() {
        return quantity >= (started ? 1 : SHULKER_BLOCKS) && (status.equals("observed") || status.equals("verified"));
    }

    public boolean flightAvoided() {
        return flightAvoidedUntil > System.currentTimeMillis();
    }

    public void avoidFlight(String reason) {
        flightAvoidedUntil = System.currentTimeMillis() + 1_800_000L;
        this.reason = reason;
    }

    public void unavailable(String status, String reason) {
        if (!status.equals("exhausted") && !status.equals("inaccessible")) {
            throw new IllegalArgumentException("invalid site disposition");
        }
        this.status = status;
        this.reason = reason;
        verifiedAt = 0;
    }

    public void restoreHistory(MaterialSite previous) {
        flightAvoidedUntil = previous.flightAvoidedUntil;
        shelterId = previous.shelterId;
        started = previous.started;
    }

    public void confirmMeasurement(int count, PatchMeasurement measurement) {
        quantity = count;
        lowerBound = !measurement.complete();
        blocks = measurement.blocks();
        observedAt = System.currentTimeMillis();
        verifiedAt = observedAt;
        status = "verified";
        reason = "";
    }

    public void invalidateVerification() { status = "observed"; verifiedAt = 0; }

    public void finishMining(MineSiteContext mine) {
        blocks = new ArrayList<>(mine.work().blocks().stream().map(point -> point.asLong()).toList());
        quantity = Math.max(blocks.size(), Math.max(0, mine.facts().estimatedQuantity() - mine.facts().mined()));
        lowerBound = true;
        verifiedAt = 0;
        status = !mine.failure().isEmpty() && mine.facts().outcome().isEmpty() ? "inaccessible" : mine.facts().siteState();
        reason = mine.failure().isEmpty() ? mine.facts().outcome() : mine.failure();
    }

    public void relocateSeed(BlockPos point) { x = point.getX(); y = point.getY(); z = point.getZ(); }
    public void markStarted() { started = true; }
    public void rememberBlocks(List<Long> measured) { blocks = measured; }
    public void noteMeasuredQuantity(int count) { quantity = count; }

    public long shelterId() { return shelterId; }
    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }
    public int quantity() { return quantity; }
    public long observedAt() { return observedAt; }
    public long verifiedAt() { return verifiedAt; }
    public String status() { return status; }
    public String reason() { return reason; }
    public boolean started() { return started; }
    public List<Long> blocks() { return blocks == null ? null : Collections.unmodifiableList(blocks); }
}
