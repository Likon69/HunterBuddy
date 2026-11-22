package com.hunterbuddy.behavior.hunter.crossing.portals;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;

final class HunterGonePortal {
    private HunterGonePortal() {}

    static boolean gone(HunterCheckContext check) {
        HunterPortalShape shape = check.reused().shape();
        return shape != null && check.route().world().loaded(shape.base()) && HunterPortalShape.read(check.route().world(), shape.base()) == null;
    }

    static void forget(HunterCheckContext check) {
        HunterPortal gone = check.reused().portal();
        check.route().skipMemory().noteFailedPortal(HunterPortalGeometry.portalKey(check.originDimension(), gone));
        check.route().runtime().log("PORTAL_GONE check=" + check.id() + " portal=" + gone.id());
        check.outcome().addFlag("PORTAL_GONE");
        check.outcome().removeFlag("REUSED_SOURCE");
        check.reused().lose();
        check.abort("PORTAL_GONE: seen portal disappeared", HunterCheckRecord.Result.ABORTED);
    }
}
