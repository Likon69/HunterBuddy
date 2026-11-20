package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.memory.session.HunterLearningState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterPendingResult;

public final class HunterCrossingLearning {
    private final HunterKnowledge knowledge;
    private final HunterCrossingValue crossingValue;
    private final HunterPendingResult pending = new HunterPendingResult();

    public HunterLearningState learningState() {
        return new HunterLearningState(knowledge.learning().snapshot(), knowledge.cost().snapshot(), pending.node(), pending.classes());
    }

    public boolean crossingResultKnown() { return pending.resolved(); }

    public void trailFoundAfterCrossing() { pending.succeed(); }

    public void nothingFoundAfterCrossing() { pending.fail(); }

    HunterCrossingValue crossingValue() { return crossingValue; }

    public HunterKnowledge knowledge() { return knowledge; }

    public HunterPendingResult pending() { return pending; }


    public HunterCrossingLearning(HunterKnowledge knowledge, HunterCrossingValue crossingValue) {
        this.knowledge = knowledge;
        this.crossingValue = crossingValue;
    }

}
