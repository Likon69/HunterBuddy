package com.hunterbuddy.modules.tradingsystem.stages;

import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.EntityHitResult;


public class OpenTradeMenu extends Stage {
    private int waitTicks = 0;
    private boolean isPacketSent = false;

    public OpenTradeMenu(ExperienceTraderModule main) {
        super(main);
    }

    @Override
    public boolean work() {
        if (!this.isPacketSent) {
            if (client.gui.screen() instanceof AbstractContainerScreen<?>) {
                client.player.closeContainer();
                return false;
            }
            var player = getPlayer();
            var target = requireNonNull(super.mainModule.getTarget());
            var interactionManager = requireNonNull(client.gameMode);
            Input input = player.input.keyPresses;
            player.input.keyPresses = new Input(input.forward(), input.backward(), input.left(), input.right(), input.jump(), false, input.sprint());
            try {
                interactionManager.interactAt(player, target, new EntityHitResult(target, target.getBoundingBox().getCenter()), InteractionHand.MAIN_HAND);
                interactionManager.interact(player, target, InteractionHand.MAIN_HAND);
            } finally {
                player.input.keyPresses = input;
            }

            this.isPacketSent = true;

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Trade interaction sent.");
            }
        } else {
            this.waitTicks += 1;

            if (super.mainModule.maxServerTimeout.get() * 20 <= this.waitTicks) {
                super.mainModule.nextRound("Trade screen timed out.");
                reset();
                return false;
            }
        }

        boolean isComplete = client.gui.screen() != null && client.gui.screen().getClass().equals(MerchantScreen.class);

        if (isComplete) {
            reset();

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Trade screen opened.");
            }
        }

        return isComplete;
    }

    public void reset() {
        this.waitTicks = 0;
        this.isPacketSent = false;
    }
}
