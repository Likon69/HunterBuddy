package com.hunterbuddy.modules.tradingsystem.stages;

import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class SprintToChest extends Stage {
    private boolean isPacketSent = false;
    private boolean isFirstTick = false;
    private final NeededChest chest;
    private int waitTicks = 0;
    private int attempts = 0;

    public SprintToChest(ExperienceTraderModule main, NeededChest neededChest) {
        super(main);

        this.chest = neededChest;
    }

    @Override
    public boolean work() {
        if (!super.mainModule.isTimeToClear()) return true;


        boolean isAlreadyWithin = this.chest.getChestPosition(super.mainModule).closerToCenterThan(
            getPlayer().position(),
            super.mainModule.baritoneStopDistance.get() + 1
        );

        if (isAlreadyWithin) {
            if (this.isFirstTick) {
                if (super.mainModule.doOutput()) {
                    super.mainModule.info("Reached target.");
                }


                super.mainModule.addWaitTicks(20);

                return this.isFirstTick = false;
            } else if (!this.isPacketSent) {
                reset();

                getPlayer().lookAt(
                    EntityAnchorArgument.Anchor.EYES,
                    Vec3.atCenterOf(this.chest.getChestPosition(super.mainModule))
                );

                HitResult hitResult = getPlayer().pick(5, 0, false);

                if (!hitResult.getType().equals(HitResult.Type.BLOCK)) {
                    super.mainModule.error("Could not target the chest.");
                    super.mainModule.toggle();
                    return false;
                }

                BlockHitResult blockHitResult = (BlockHitResult) hitResult;

                requireNonNull(client.gameMode).useItemOn(
                    getPlayer(),
                    InteractionHand.MAIN_HAND,
                    blockHitResult
                );

                this.isPacketSent = true;
                this.isFirstTick = false;

                if (super.mainModule.doOutput()) {
                    super.mainModule.info("Chest interaction sent.");
                }

                return false;
            } else if (client.gui.screen() == null) {
                this.waitTicks++;

                if (waitTicks > super.mainModule.maxServerTimeout.get() * 20) {
                    super.mainModule.error("Chest screen timed out.");
                    super.mainModule.toggle();
                    return false;
                }
            } else {
                return true;
            }

            return false;
        }

        if (!getGoalProcess().isActive() || getGoalProcess().getGoal() == null) {
            if (this.attempts > 10) {
                super.mainModule.error("Could not reach chest; check coordinates: "
                    + this.chest.getChestPosition(super.mainModule).toShortString());
                super.mainModule.toggle();
                return false;
            }

            getGoalProcess().setGoalAndPath(new GoalBlock(this.chest.getChestPosition(super.mainModule).offset(0, 1, 0)));

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Chest goal set: " + this.chest + ".");
            }

            this.attempts++;
        }

        return false;
    }

    @Override
    public void reset() {
        this.isPacketSent = false;
        this.isFirstTick = true;
        this.waitTicks = 0;
        this.attempts = 0;
        getGoalProcess().setGoalAndPath(null);
    }

    @Override
    public String toShortString() {
        return this.getClass().getSimpleName() + "(%s)".formatted(this.chest);
    }

    public enum NeededChest {
        EXPERIENCE {
            @Override
            public BlockPos getChestPosition(ExperienceTraderModule module) {
                return module.experienceChestPosition.get();
            }
        },
        EMERALDS {
            @Override
            public BlockPos getChestPosition(ExperienceTraderModule module) {
                return module.emeraldChestPosition.get();
            }
        };

        public abstract BlockPos getChestPosition(ExperienceTraderModule module);
    }
}
