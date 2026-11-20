package com.hunterbuddy.behavior.nodes.mining;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.mining.GallerySelection;
import com.hunterbuddy.behavior.mc.mining.MineSiteContext;

public final class ChooseGalleryStep extends Node {
    private final MineSiteContext mine;

    public ChooseGalleryStep(MineSiteContext mine) {
        super("choose-connected-two-block-high-gallery");
        this.mine = mine;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        if (!GallerySelection.choose(mine)) {
            mine.facts.siteState = "inaccessible";
            mine.facts.outcome = "no new safe gallery in the patch; return supports preserved";
        }
        return Success.INSTANCE;
    }
}
