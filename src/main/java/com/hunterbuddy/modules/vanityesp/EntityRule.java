package com.hunterbuddy.modules.vanityesp;

import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

record EntityRule(Predicate<Entity> matches, Function<Entity, AABB> boxOf, Function<Entity, Vec3> tracerTarget) {
}
