package com.hunterbuddy.behavior.farmer.knowledge;

import java.util.LinkedHashMap;
import java.util.Map;
import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import com.hunterbuddy.behavior.farmer.profile.FarmerProfile;
import java.util.Collections;

public final class ZoneKnowledge {
    private Map<String, ChunkObservation> coverage = new LinkedHashMap<>();
    private Map<String, MaterialSite> sites = new LinkedHashMap<>();
    private transient boolean layer;

    public CoverageState state(String chunk) {
        ChunkObservation observation = coverage.get(chunk);
        return observation == null ? CoverageState.UNKNOWN : observation.state();
    }

    public void configureMiningStrategy(FarmerProfile profile) {
        layer = profile.strategy().equals("layer");
    }

    public void reopenOldCoverage(long cutoff) {
        coverage.replaceAll((key, observation) -> observation.observedAt() < cutoff
            ? new ChunkObservation(CoverageState.OBSERVED, observation.observedAt()) : observation);
    }

    public void observeChunk(String chunk, ChunkObservation observation) { coverage.put(chunk, observation); }
    public void rememberSite(String key, MaterialSite site) { sites.put(key, site); }
    public void forgetSite(String key) { sites.remove(key); }

    public Map<String, MaterialSite> sites() { return sites == null ? null : Collections.unmodifiableMap(sites); }
    public boolean layer() { return layer; }
}
