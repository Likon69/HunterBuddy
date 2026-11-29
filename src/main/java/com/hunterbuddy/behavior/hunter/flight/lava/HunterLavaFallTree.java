package com.hunterbuddy.behavior.hunter.flight.lava;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAirDropTree;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterPlaceUnderFall;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCatchMethod;
import com.hunterbuddy.behavior.hunter.regear.site.HunterBoxTree;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearDropSite;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.nodes.flow.Condition;
import com.hunterbuddy.behavior.nodes.flow.Guard;
import com.hunterbuddy.behavior.nodes.recovery.Retry;
import com.hunterbuddy.behavior.nodes.flow.Selector;
import com.hunterbuddy.behavior.nodes.flow.Sequence;
import com.hunterbuddy.behavior.nodes.recovery.Succeed;
import com.hunterbuddy.behavior.nodes.timing.Timeout;
import com.hunterbuddy.behavior.nodes.timing.WaitUntil;
import com.hunterbuddy.behavior.nodes.lifecycle.WithLease;
import com.hunterbuddy.behavior.resource.LeasePolicy;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import net.minecraft.util.math.BlockPos;

public final class HunterLavaFallTree {
    private static final int CATCH_TICKS = 400;
    private static final int PLACE_TICKS = 100;
    private static final int PLACE_ATTEMPTS = 3;
    private static final int STAND_TICKS = 60;

    private HunterLavaFallTree() {}

    public static Node build(HunterRoute route) {
        return new Timeout(CATCH_TICKS, new Sequence("catch-fall-toward-lava", new HunterNoteLavaFall(route),
            new Selector("glide-or-lava-cushion-or-obsidian-block", glideCatch(route), lavaCushion(route), blockCatch(route))));
    }

    static Node startAirBoxWithoutElytra(HunterRoute route, Key<BlockPos> block) {
        return new Selector("fly-on-or-start-air-box", new Condition("elytra-available", route.lava()::glideAvailable),
            new HunterRegearDropSite(route).noteAnchor().apply(block), new Succeed());
    }

    private static Node glideCatch(HunterRoute route) {
        return new Guard(new Condition("elytra-available", route.lava()::glideAvailable), new Sequence("wear-elytra-and-redeploy-glide",
            wearElytra(route), HunterAirDropTree.redeployGlide(route), new Condition("gliding-restored", Sensors::gliding),
            new HunterNoteLavaCaught(route, HunterCatchMethod.GLIDE))).stayWhile(new Condition("room-to-glide", route.lava()::roomToGlide));
    }

    private static Node wearElytra(HunterRoute route) {
        return new Selector("elytra-worn-or-exchange", new Condition("elytra-worn", sensors -> route.world().elytraEquipped()),
            HunterAirDropTree.equipElytra(route, route.regear().drop(), "elytra-worn-or-exchange"));
    }

    private static Node lavaCushion(HunterRoute route) {
        return new Guard(new Condition("lava-cushions-the-fall", route.lava()::lavaCushionsFall), new Sequence("let-the-lava-cushion-the-fall",
            new HunterNoteLavaCaught(route, HunterCatchMethod.LAVA_CUSHION), new WaitUntil(new Condition("fall-ended-in-lava", Sensors::inLava), CATCH_TICKS)))
            .stayWhile(new Condition("not-yet-in-lava", route.lava()::outOfLava));
    }

    private static Node blockCatch(HunterRoute route) {
        Key<BlockPos> block = new Key<>("hunter-lava-catch-block", BlockPos.class, Scope.OWNER, false);
        Node[] placement = placement(route, block);
        return new Sequence("catch-fall-with-obsidian-block", placement[0], placement[1],
            new HunterNoteLavaCaught(route, HunterCatchMethod.BLOCK), startAirBoxWithoutElytra(route, block));
    }

    public static Node blockUnderFall(HunterRoute route) {
        Key<BlockPos> block = new Key<>("hunter-air-rescue-block", BlockPos.class, Scope.OWNER, false);
        Node[] placement = placement(route, block);
        return new Sequence("rescue-block-under-the-fall", placement[0], placement[1]);
    }

    private static Node[] placement(HunterRoute route, Key<BlockPos> block) {
        return new Node[] {HunterBoxTree.obsidianReady(route),
            new WithLease(Set.of(Resource.SLOT, Resource.LOOK, Resource.INTERACT), LeasePolicy.WAIT, new Retry(PLACE_ATTEMPTS, 0, placeUnderFall(route, block)))};
    }

    private static Node placeUnderFall(HunterRoute route, Key<BlockPos> block) {
        return new Sequence("place-obsidian-under-the-fall", new Timeout(PLACE_TICKS, new HunterPlaceUnderFall(route, block)),
            new WaitUntil(new Condition("standing-out-of-lava", route.lava()::standingDry), STAND_TICKS));
    }
}
