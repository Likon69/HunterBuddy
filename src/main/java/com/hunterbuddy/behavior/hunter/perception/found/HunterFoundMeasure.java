package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;

public record HunterFoundMeasure(HunterFoundCounts counts, int constructionChunks, long hubBlocks, long highwayBlocks, HunterFoundThresholds limits, boolean current) {
    public static final int UNMEASURED = -1;
    static final long DISTANCE_CAP = 9_999L;

    public static HunterFoundMeasure detected(HunterFoundSite site, HunterSettings settings, HunterGrid grid, int constructionChunks, HunterFoundDistances distances) {
        return new HunterFoundMeasure(HunterFoundCounts.of(site.evidence()), constructionChunks, distances.hub(grid, site.x(), site.z()),
            distances.highway(site.dimension(), site.x(), site.z()), HunterFoundThresholds.of(settings), false);
    }

    public static HunterFoundMeasure recalculated(HunterFoundSite site, HunterSettings settings, HunterGrid grid, HunterFoundDistances distances) {
        return new HunterFoundMeasure(HunterFoundCounts.of(site.evidence()), UNMEASURED, distances.hub(grid, site.x(), site.z()),
            distances.highway(site.dimension(), site.x(), site.z()), HunterFoundThresholds.of(settings), true);
    }

    public String line(HunterFoundSite site) { return "FOUND_MEASURE kind=" + site.kind() + " dim=" + site.dimension() + " " + note(); }

    public String note() {
        return "life=" + counts.life() + "/" + limits.baseLife() + " support=" + counts.support() + "/" + limits.baseSupport()
            + " storage=" + counts.storage() + "/" + limits.stashStorage() + " shulkers=" + counts.shulkers() + "/" + limits.stashShulkers()
            + " constructionChunks=" + (constructionChunks == UNMEASURED ? "n/a" : constructionChunks + "/" + limits.constructionChunks())
            + " hubBlocks=" + (hubBlocks == HunterFoundDistances.NONE ? "none" : distance(hubBlocks)) + " highwayBlocks=" + distance(highwayBlocks)
            + " radius=" + limits.radius() + " thresholds=" + (current ? "current" : "detection");
    }

    private static String distance(long blocks) { return blocks > DISTANCE_CAP ? ">" + DISTANCE_CAP : String.valueOf(blocks); }
}
