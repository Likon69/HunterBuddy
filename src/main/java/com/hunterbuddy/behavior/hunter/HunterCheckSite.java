package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Composite;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.nodes.Deferred;
import com.hunterbuddy.behavior.trees.GroundTravel;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class HunterCheckSite extends Composite {
    private static final int SITES = 13 * 13 * 120;
    private final HunterCheckContext check;
    private int scanned;
    private int sites;
    private HunterPortalShape existing;
    private boolean selected;
    private boolean corners;

    public HunterCheckSite(HunterCheckContext check) {
        super("hunter-check-site", new Deferred("hunter-approach-frame-site", () -> GroundTravel.withoutBreaking(check.site.stand(), check.route.baritone, check.route.outputs)));
        this.check = check;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        var route = check.route;
        if (route.runtime.playerCooldown()) return fail(FailureCode.REFUSED, "nearby player during site inspection");
        BlockPos point = check.nether.block();
        int minX = (point.getX() >> 4) * 16 - 16;
        int minZ = (point.getZ() >> 4) * 16 - 16;
        int budget = route.settings.integer("portal-scan-budget");
        while (scanned < 48 * 48 * 126 && budget-- > 0) {
            int index = scanned++;
            BlockPos pos = new BlockPos(minX + index % 48, 1 + index / (48 * 48), minZ + index / 48 % 48);
            if (!HunterPortalShape.portal(route.world, pos)) continue;
            HunterPortalShape shape = HunterPortalShape.read(route.world, pos);
            if (shape != null && HunterPortalSite.dry(route.world, shape.base())
                && (existing == null || shape.base().getSquaredDistance(point) < existing.base().getSquaredDistance(point))) existing = shape;
        }
        if (scanned < 48 * 48 * 126) return new Running("inspecting existing portals in neighbouring chunks");
        if (existing != null) {
            check.sourcePortal = existing;
            check.flags.add("REUSED_SOURCE");
            return Success.INSTANCE;
        }
        if (selected) return children().getFirst().execute(ctx);
        budget = route.settings.integer("portal-site-budget");
        while (sites < SITES && budget-- > 0) {
            int index = sites++;
            int layer = index / 169;
            int dy = layer == 0 ? 0 : (layer + 1) / 2 * (layer % 2 == 1 ? 1 : -1);
            int y = Math.floorMod(point.getY() - 2 + dy, 120) + 2;
            BlockPos origin = new BlockPos(point.getX() + index % 13 - 6, y, point.getZ() + index / 13 % 13 - 6);
            for (Direction along : new Direction[] {Direction.EAST, Direction.SOUTH}) {
                Direction normal = along == Direction.EAST ? Direction.NORTH : Direction.EAST;
                for (Direction front : new Direction[] {normal, normal.getOpposite()}) {
                    HunterPortalSite site = HunterPortalSite.supported(route.world, origin, along, front, corners);
                    if (site == null) continue;
                    check.site = site;
                    if (corners) check.flags.add("SOURCE_FRAME_WITH_CORNERS");
                    selected = true;
                    return children().getFirst().execute(ctx);
                }
            }
        }
        if (sites < SITES) return new Running("inspecting supported frame sites");
        if (corners) return fail(FailureCode.UNREACHABLE, "no loaded dry supported 4 by 5 frame site with or without a wall");
        if (route.world.count(Items.OBSIDIAN) < 14 + route.settings.integer("portal-obsidian-reserve")) {
            String refusal = "fourteen obsidian plus reserve required for a frame without a wall";
            route.runtime.log("CHECK_REFUSED node=" + check.node + " reason=" + refusal);
            route.runtime.grid(HunterDimension.NETHER).checkStats.refused++;
            return fail(FailureCode.REFUSED, refusal);
        }
        corners = true;
        sites = 0;
        return new Running("no frame site against a wall; inspecting frame sites with corners");
    }
}
