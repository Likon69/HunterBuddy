package com.hunterbuddy.behavior.hunter.crossing.approach;

import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterAnchorSupport;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.Resource;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.util.math.BlockPos;

public final class HunterKeepSupport extends Decorator {
    private final Function<Sensors, BlockPos> support;
    private final Consumer<String> log;
    private final HunterPlatformWalk walk;
    private Lease movement;
    private String lastState = "";

    HunterKeepSupport(Function<Sensors, BlockPos> support, Consumer<String> log, HunterPlatformWalk walk, Node main) {
        super("keep-support-between-crossing-steps", main);
        this.walk = walk;
        this.support = support;
        this.log = log;
    }

    public static Node during(HunterCheckContext check, Node main) { return new HunterKeepSupport(sensors -> support(check, sensors), check.route().runtime()::log, check.platformWalk(), main); }

    private static BlockPos support(HunterCheckContext check, Sensors sensors) {
        if (check.failed() || check.finished() || check.sourcePortalLit() || sensors.gliding()
            || HunterDimension.from(sensors.dimensionKey()) != check.originDimension()) return null;
        if (!check.platform().standing() && check.drop().cut() == null) return null;
        BlockPos feet = check.route().world().feet();
        return HunterAnchorSupport.solidSupport(check.route().world(), feet) ? feet.down() : null;
    }

    @Override protected void onStart(TickContext ctx) { movement = null; lastState = ""; activation().defer(() -> release(ctx)); }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        release(ctx);
        NodeResult result = child().execute(ctx);
        BlockPos cell = result instanceof Running && ctx.sensors().baritoneAvailable() ? support.apply(ctx.sensors()) : null;
        String refusal = cell == null ? "no-support" : ctx.leases().holder(Resource.BARITONE).isPresent() ? "baritone-held" : null;
        if (refusal == null) {
            movement = ctx.leases().request(ctx.owner(), Set.of(Resource.MOVEMENT)).orElse(null);
            if (movement == null) refusal = "movement-held";
            else ctx.outputs().movement(ctx.owner(), HunterHoldOnSupport.intent(ctx.sensors().x(), ctx.sensors().z(), cell, ctx.sensors().yaw(),
                walk.allowed(cell, ctx.sensors().setbacks())));
        }
        note(refusal, cell);
        return result;
    }

    private void note(String refusal, BlockPos cell) {
        String state = refusal == null ? "held" : "released reason=" + refusal;
        if (state.equals(lastState)) return;
        lastState = state;
        log.accept("SUPPORT_KEEP state=" + state + " support=" + (cell == null ? "none" : cell.toShortString()));
    }

    private void release(TickContext ctx) {
        if (movement != null) ctx.leases().release(movement);
        movement = null;
    }
}
