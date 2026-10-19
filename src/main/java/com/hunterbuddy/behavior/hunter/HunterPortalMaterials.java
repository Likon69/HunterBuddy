package com.hunterbuddy.behavior.hunter;

import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;

public final class HunterPortalMaterials {
    private HunterPortalMaterials() {}

    static String refusal(HunterRoute route) {
        if (route.world.count(Items.OBSIDIAN) < 14 + route.settings.integer("portal-obsidian-reserve")) return "fourteen obsidian plus reserve required";
        return toolsRefusal(route);
    }

    static String toolsRefusal(HunterRoute route) {
        if (route.world.countMatching(stack -> stack.isOf(Items.FLINT_AND_STEEL) && !stack.willBreakNextUse()) == 0) return "usable flint and steel required";
        if (route.world.countMatching(stack -> stack.isIn(ItemTags.PICKAXES) && stack.getMaxDamage() - stack.getDamage() > 10
            && stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState())) == 0) return "obsidian-harvesting pickaxe with ten-block durability required";
        return null;
    }
}
