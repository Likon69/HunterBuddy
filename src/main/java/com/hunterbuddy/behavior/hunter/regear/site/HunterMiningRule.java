package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.hunter.regear.session.HunterRegear;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public final class HunterMiningRule {
    private final HunterRoute route;

    public HunterMiningRule(HunterRoute route) { this.route = route; }

    public boolean allows(BlockPos pos) {
        if (pos == null || !route.world().available()) return false;
        if (supportsPlayer(route.world(), pos) && !takeoffWalk()) return false;
        if (route.world().state(pos).is(Blocks.OBSIDIAN) || route.world().state(pos).is(Blocks.NETHER_PORTAL)) return false;
        HunterRegear regear = route.regear();
        if (!regear.inCurrentDimension()) return true;
        if (regear.box().floor().contains(pos)) return false;
        if (regear.service().placed() && pos.equals(regear.service().pos()) && regear.service().present(route.world())) return false;
        if (regear.spare().placed() && pos.equals(regear.spare().pos()) && regear.spare().present(route.world())) return false;
        return regear.supply().shulker() == null || !pos.equals(regear.supply().shulker().pos()) || !regear.supply().standing();
    }

    private boolean takeoffWalk() {
        var player = route.world().client().player;
        return route.baritone().elytraActive() && player != null && player.onGround() && !player.isFallFlying();
    }

    static boolean supportsPlayer(WorldReader world, BlockPos pos) {
        return world.available() && pos.equals(BlockPos.containing(world.client().player.getX(),
            Math.nextDown(world.client().player.getY()), world.client().player.getZ()));
    }
}
