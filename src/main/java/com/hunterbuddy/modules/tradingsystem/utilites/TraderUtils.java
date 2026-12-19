package com.hunterbuddy.modules.tradingsystem.utilites;

import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public class TraderUtils {
    public static Villager getNearestCleric(Player player, List<Integer> blocked, int range) {
        return player.level().getEntitiesOfClass(
                Villager.class,
                new AABB(player.blockPosition()).inflate(range),
                (villager) -> {
                    if (blocked.contains(villager.getId())) {
                        return false;
                    }

                    return villager.getVillagerData().profession().is(VillagerProfession.CLERIC);
                }
            )
            .parallelStream()
            .min(Comparator.comparingDouble(villager -> villager.distanceTo(player)))
            .orElse(null);
    }
}
