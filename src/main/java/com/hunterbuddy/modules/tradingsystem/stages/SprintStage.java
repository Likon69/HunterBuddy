package com.hunterbuddy.modules.tradingsystem.stages;

import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;
import com.hunterbuddy.modules.tradingsystem.utilites.TraderUtils;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public class SprintStage extends Stage {
    private BlockPos targetPosition;
    private long waitTicks = 0;

    public SprintStage(ExperienceTraderModule main) {
        super(main);
    }

    @Override
    public boolean work() {
        if (client.gui.screen() instanceof AbstractContainerScreen<?>) {
            client.player.closeContainer();
            return false;
        }
        if (super.mainModule.getTarget() == null) {
            super.mainModule.setTarget(TraderUtils.getNearestCleric(getPlayer(), super.mainModule.blocked, super.mainModule.searchingRadius.get()));

            if (super.mainModule.getTarget() == null) {
                super.mainModule.info("Trading finished.");
                super.mainModule.toggle();
                reset();
                return false;
            }

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Villager found at: " + super.mainModule.getTarget().blockPosition().toShortString());
            }
        }

        if (this.targetPosition == null) {
            this.targetPosition = findStandingSpot();
            if (this.targetPosition == null) {
                super.mainModule.nextRound("no standing spot next to the villager");
                return false;
            }

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Target set to: " + this.targetPosition.toShortString());
            }
        }

        boolean isAlreadyWithin = targetPosition.closerToCenterThan(
            getPlayer().position(),
            super.mainModule.baritoneStopDistance.get()
        );

        if (isAlreadyWithin) {
            if (this.waitTicks == 0) this.waitTicks = System.currentTimeMillis();

            if (System.currentTimeMillis() - this.waitTicks >= 200) {
                BlockPos lookAtOffset = super.mainModule.lookAtOffset.get();

                getPlayer().lookAt(
                    EntityAnchorArgument.Anchor.EYES,
                    Vec3.atCenterOf(super.mainModule.getTarget().blockPosition()).add(new Vec3(lookAtOffset.getX(), lookAtOffset.getY(), lookAtOffset.getZ()))
                );

                reset();

                if (super.mainModule.doOutput()) {
                    super.mainModule.info("Reached target.");
                }

                return true;
            }

            getGoalProcess().setGoalAndPath(null);
        }

        if ((!getGoalProcess().isActive() || getGoalProcess().getGoal() == null) && this.waitTicks == 0) {
            getGoalProcess().setGoalAndPath(new GoalBlock(this.targetPosition));

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Baritone goal set.");
            }
        }

        return false;
    }

    private BlockPos findStandingSpot() {
        var target = super.mainModule.getTarget();
        BlockPos origin = target.blockPosition();
        var world = client.level;
        var box = target.getBoundingBox();
        Vec3 playerPosition = getPlayer().position();
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (x == 0 && z == 0) continue;
                for (int y = origin.getY() + 1; y <= origin.getY() + 5; y++) {
                    BlockPos pos = new BlockPos(origin.getX() + x, y, origin.getZ() + z);
                    BlockPos below = pos.below();
                    BlockPos above = pos.above();
                    if (!world.getBlockState(below).isFaceSturdy(world, below, Direction.UP)
                        || !world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()
                        || !world.getBlockState(above).getCollisionShape(world, above).isEmpty()) continue;
                    Vec3 eye = new Vec3(pos.getX() + 0.5, y + 1.62, pos.getZ() + 0.5);
                    Vec3 closestPoint = new Vec3(
                        Mth.clamp(eye.x, box.minX, box.maxX),
                        Mth.clamp(eye.y, box.minY, box.maxY),
                        Mth.clamp(eye.z, box.minZ, box.maxZ)
                    );
                    if (eye.distanceToSqr(closestPoint) <= 2.8 * 2.8) {
                        double distance = playerPosition.distanceToSqr(Vec3.atBottomCenterOf(pos));
                        if (distance < bestDistance) {
                            best = pos;
                            bestDistance = distance;
                        }
                    }
                    break;
                }
            }
        }
        return best;
    }

    public void reset() {
        this.targetPosition = null;
        this.waitTicks = 0;
        getGoalProcess().setGoalAndPath(null);
    }
}
