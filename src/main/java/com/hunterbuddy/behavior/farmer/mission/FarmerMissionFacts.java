package com.hunterbuddy.behavior.farmer.mission;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsFacts;
import com.hunterbuddy.behavior.farmer.zones.FarmerZone;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.Collections;

public final class FarmerMissionFacts {
    private String world = "";
    private String profile = "";
    private int step;
    private Long site;
    private List<int[]> zone = new ArrayList<>();
    private MaterialSite siteSnapshot;
    private boolean siteActive;
    private boolean baseRequested;
    private boolean changeRequested;
    private String changeReason = "";
    private long waitUntil;
    private boolean waitAtBase;
    private Map<Long, Long> occupied = new LinkedHashMap<>();
    private Map<Long, Integer> siteFailures = new LinkedHashMap<>();

    public void beginStep(FarmerMissionContext mission) {
        world = mission.world().storageKey();
        step = mission.step().index();
        profile = mission.profile().key();
    }

    public void selectSite(MaterialSite selected) {
        site = selected == null ? null : selected.seed().asLong();
        changeRequested = false;
        changeReason = "";
    }

    public void captureSite(FarmerZone current, MaterialSite selected) {
        if (current != null) zone = current.corners().stream().map(LogisticsFacts::coordinates).toList();
        siteSnapshot = selected;
    }

    public void requestSiteChange(String reason) { changeRequested = true; changeReason = reason; }
    public void requestSiteReview() { changeRequested = true; }
    public void beginSiteWork() { siteActive = true; }
    public void finishSiteWork() { siteActive = false; }
    public void requestBase() { baseRequested = true; }
    public void returnToWaitAtBase() { baseRequested = true; waitAtBase = true; }

    public void noteSurveyReturn(boolean requested, BooleanSupplier waiting) {
        baseRequested = requested;
        waitAtBase = waiting.getAsBoolean();
    }

    public void beginBaseWait(LongSupplier until) {
        baseRequested = false;
        waitUntil = until.getAsLong();
    }

    public void finishBaseWait() { waitUntil = 0; waitAtBase = false; }

    public void completeBaseVisit(LongSupplier until) {
        baseRequested = false;
        if (waitAtBase) waitUntil = until.getAsLong();
    }

    public boolean expireOccupations(Predicate<Map.Entry<Long, Long>> expired) {
        return occupied.entrySet().removeIf(expired);
    }

    public void rememberPlayerPresence(long cell, long until) { occupied.put(cell, until); }
    public void clearSiteFailures(long site) { siteFailures.remove(site); }
    public int noteSiteFailure(long site) { return siteFailures.merge(site, 1, Integer::sum); }

    public String world() { return world; }
    public String profile() { return profile; }
    public int step() { return step; }
    public Long site() { return site; }
    public List<int[]> zone() { return zone == null ? null : Collections.unmodifiableList(zone); }
    public MaterialSite siteSnapshot() { return siteSnapshot; }
    public boolean siteActive() { return siteActive; }
    public boolean baseRequested() { return baseRequested; }
    public boolean changeRequested() { return changeRequested; }
    public String changeReason() { return changeReason; }
    public long waitUntil() { return waitUntil; }
    public boolean waitAtBase() { return waitAtBase; }
    public Map<Long, Long> occupied() { return occupied == null ? null : Collections.unmodifiableMap(occupied); }
}
