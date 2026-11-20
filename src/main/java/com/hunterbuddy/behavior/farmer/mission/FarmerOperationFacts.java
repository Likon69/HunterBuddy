package com.hunterbuddy.behavior.farmer.mission;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.base.BaseVisitFacts;
import com.hunterbuddy.behavior.farmer.base.BaseVisitMemory;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsFacts;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsMemory;
import com.hunterbuddy.behavior.farmer.mining.MineSiteFacts;
import com.hunterbuddy.behavior.farmer.mining.MineSiteMemory;

public final class FarmerOperationFacts {
    private final MissionJournal journal;
    private String miningData;
    private MineSiteFacts savedMining;
    private String fieldData;
    private LogisticsFacts savedField;
    private String baseData;
    private BaseVisitFacts savedBase;

    FarmerOperationFacts(MissionJournal journal) { this.journal = journal; }

    public MineSiteFacts mining(TickContext tick) {
        String data = journal.equipment(tick, "mine-site");
        if (!data.equals(miningData)) {
            savedMining = new MineSiteMemory(journal).load(tick);
            miningData = data;
        }
        return savedMining;
    }

    public LogisticsFacts field(TickContext tick) {
        String data = journal.equipment(tick, "logistics-facts");
        if (!data.equals(fieldData)) {
            savedField = new LogisticsMemory(journal, journal.owner(tick)).load(tick);
            fieldData = data;
        }
        return savedField;
    }

    public BaseVisitFacts base(TickContext tick) {
        String data = journal.equipment(tick, "base-visit-facts");
        if (!data.equals(baseData)) {
            savedBase = new BaseVisitMemory(journal).load(tick);
            baseData = data;
        }
        return savedBase;
    }

}
