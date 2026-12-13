package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.Predicate;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import net.minecraft.util.math.BlockPos;

public final class HunterChooseBox extends Action {
    public static final int PORTAL_CLEARANCE = 2;

    public static boolean nearPortal(WorldReader world, BlockPos center) { return HunterRegearBox.portalNear(world, center, PORTAL_CLEARANCE); }
    private final HunterRoute route;
    private final HunterBoxSiteReport report = new HunterBoxSiteReport();

    public HunterChooseBox(HunterRoute route) {
        super("choose-box-here");
        this.route = route;
    }

    public static BlockPos firstClear(BlockPos ground, Predicate<BlockPos> rejected, Predicate<BlockPos> nearPortal, Predicate<BlockPos> fits, Runnable noteRefused) {
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                BlockPos candidate = ground.add(-dx, 0, -dz);
                if (rejected.test(candidate)) continue;
                if (nearPortal.test(candidate)) {
                    noteRefused.run();
                    continue;
                }
                if (fits.test(candidate)) return candidate;
            }
        }
        return null;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            BlockPos ground = route.world().feet().down();
            int[] refusals = new int[1];
            int[] rejected = new int[1], doesNotFit = new int[1];
            BlockPos candidate = firstClear(ground, pos -> {
                    boolean known = route.regear().rejectedBoxes().contains(pos);
                    if (known) rejected[0]++;
                    return known;
                },
                pos -> nearPortal(route.world(), pos), pos -> {
                    boolean fits = route.navigation().areaTargets().platform(pos) && HunterRegearBox.fits(route.world(), pos);
                    if (!fits) doesNotFit[0]++;
                    return fits;
                },
                () -> {
                    refusals[0]++;
                    route.runtime().log("REGEAR_BOX_REFUSED reason=portal-near radius=" + PORTAL_CLEARANCE);
                });
            route.regear().portalExit().noteBoxRefusal(candidate == null && refusals[0] > 0);
            if (candidate != null) {
                report.found();
                route.regear().box().locate(candidate.toImmutable());
                route.runtime().log("REGEAR_BOX_SITE center=" + candidate.toShortString());
                route.regear().save(ctx, "box-site");
                return Success.INSTANCE;
            }
            String line = report.failed(ground.toShortString(), rejected[0], refusals[0], doesNotFit[0]);
            if (line != null) route.runtime().log(line);
            return fail(FailureCode.UNREACHABLE, "no 2x2 box placement holds around " + ground.toShortString());
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
