package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;

public final class HunterCheckCandidates {
    private final HunterRoute route;
    private final Set<String> attempted = new HashSet<>();
    private final Map<String,String> refusals = new HashMap<>();

    public HunterCheckCandidates(HunterRoute route) { this.route = route; }

    public HunterCheckContext pick() {
        if (!route.settings.portalCheck() || route.runtime.regions().memory() == null) return null;
        var grids = route.runtime.regions().memory().server(route.runtime.world().server());
        var candidates = grids.values().stream().flatMap(grid -> grid.nodes.values().stream()).filter(node -> node.decision.equals("WOULD_CHECK") && !attempted.contains(node.dimension + ":" + node.id))
            .sorted(Comparator.comparingDouble((HunterNode node) -> -node.score)).limit(route.settings.integer("node-budget")).toList();
        for (HunterNode node : candidates) {
            String id = node.dimension + ":" + node.id;
            double scale = node.dimension == HunterDimension.OVERWORLD ? .125 : 1;
            HunterCheckPoint point = new HunterCheckPoint(node.x() * scale, Math.clamp(route.world.feet().getY(), 32, 110), node.z() * scale);
            if (Math.hypot(point.x() - route.world.feet().getX(), point.z() - route.world.feet().getZ()) > route.settings.integer("portal-candidate-range")) continue;
            String refusal = refusal();
            if (refusal == null && !route.runtime.regions().checkAreaReady(point)) continue;
            if (refusal == null) refusal = coverage(route, point, null);
            if (refusal != null) {
                if (!refusal.equals(refusals.put(id, refusal))) {
                    route.runtime.regions().grid(HunterDimension.NETHER).checkStats.refused++;
                    route.runtime.log("CHECK_REFUSED node=" + id + " reason=" + refusal);
                }
                continue;
            }
            attempted.add(id);
            return new HunterCheckContext(route, node, point);
        }
        return null;
    }

    public static String coverage(HunterRoute route, HunterCheckPoint point, HunterPortalShape source) {
        HunterGrid nether = route.runtime.regions().grid(HunterDimension.NETHER);
        if (nether.checks.values().stream().anyMatch(check -> check.flags().contains("COVERED") && check.nether().chebyshev(point) < 32)) return "previous check within 32 Nether blocks";
        var grids = route.runtime.regions().memory().server(route.runtime.world().server());
        for (var entry : grids.entrySet()) for (HunterPortal portal : entry.getValue().portals.values()) {
            if (portal.source() == HunterPortal.Source.INFERRED) continue;
            if (source != null && entry.getKey() == HunterDimension.NETHER
                && source.contains(new HunterCheckPoint(portal.x(), portal.y(), portal.z()).block())) continue;
            double scale = entry.getKey() == HunterDimension.NETHER ? 8 : 1;
            if (Math.max(Math.abs(portal.x() * scale - point.x() * 8), Math.abs(portal.z() * scale - point.z() * 8)) < 128) return "known portal within 128 Overworld blocks";
        }
        return null;
    }

    private String refusal() {
        if (route.runtime.world().dimension() != HunterDimension.NETHER) return "checks depart only from the Nether";
        if (route.world.feet().getY() >= 128) return "check requires access below the Nether roof";
        if (route.runtime.presence().playerCooldown()) return "recent nearby player";
        String mining = route.outputs.mining().refusal();
        if (mining != null) return mining;
        if (route.baritone.settings().blocksToDisallowBreaking.value.contains(Blocks.OBSIDIAN)) return "obsidian is protected by Baritone mining settings";
        HunterCheckStats stats = route.runtime.regions().grid(HunterDimension.NETHER).checkStats;
        if (stats.performed >= 1 + (long) (stats.trailBlocks / route.settings.decimal("portal-trail-blocks"))) return "check budget per followed trail distance reached";
        if (route.world.count(Items.OBSIDIAN) < 14 + route.settings.integer("portal-obsidian-reserve")) return "fourteen obsidian plus reserve required";
        if (route.world.countMatching(stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse()) == 0) return "usable flint and steel required";
        if (route.world.countMatching(stack -> stack.isIn(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamage() > 10
            && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState())) == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
