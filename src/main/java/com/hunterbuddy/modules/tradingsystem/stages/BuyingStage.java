package com.hunterbuddy.modules.tradingsystem.stages;

import com.hunterbuddy.util.QuietClicks;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;

import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

public class BuyingStage extends Stage {
    private MerchantOffer targetOffer;
    private Integer targetIndex;

    public BuyingStage(ExperienceTraderModule main) {
        super(main);
    }

    private int phase = 0;
    private int ignoredTicks = 0;
    @Override
    public boolean work() {
        if (!(client.gui.screen() instanceof MerchantScreen tradeScreen)) {
            super.mainModule.nextRound("trade screen closed");
            return false;
        }

        if (this.targetOffer == null) {
            this.targetOffer = findTradeOffer(tradeScreen);

            if (this.targetOffer == null) {
                super.mainModule.nextRound("No matching trades.");
                return false;
            }

            this.targetIndex = tradeScreen.getMenu().getOffers().indexOf(this.targetOffer);

            setSelectedIndex(tradeScreen, this.targetIndex);

            if (super.mainModule.doOutput()) {
                super.mainModule.info("Trade selected.");
            }
        }

        switch (this.phase) {
            case 0 -> {
                fillSellContents(tradeScreen);
                this.phase++;
                return false;
            }
            case 1 -> {
                Item sellItemType = tradeScreen.getMenu().getSlot(2).getItem().getItem();

                if (sellItemType.equals(Items.EXPERIENCE_BOTTLE)) {
                    if (!QuietClicks.readyOrSettle()) return false;

                    buyProcess(tradeScreen);
                    resetPhase();
                } else if (!sellItemType.equals(Items.AIR)) {
                    super.mainModule.nextRound("unexpected item in the trade output");
                    return false;
                } else {
                    this.ignoredTicks++;

                    if (this.ignoredTicks >= super.mainModule.maxServerTimeout.get() * 20) {
                        super.mainModule.nextRound("Trade output timed out.");
                        return false;
                    }
                }

                return this.targetOffer.isOutOfStock();
            }
            default -> throw new IndexOutOfBoundsException(phase);
        }
    }

    private void resetPhase() {
        this.ignoredTicks = 0;
        this.phase = 0;
    }

    private MerchantOffer findTradeOffer(MerchantScreen tradeScreen) {
        ArrayList<MerchantOffer> offers = tradeScreen.getMenu().getOffers();


        System.out.println("Available trade offers:");
        offers.forEach(offer -> {
            System.out.println("Sell: " + offer.assemble().getItem() +
                " First Buy: " + offer.getBaseCostA().getItem() +
                " Second Buy: " + (offer.getItemCostB().isPresent() ? offer.getItemCostB().get().toString() : "None") +
                " Disabled: " + offer.isOutOfStock());
        });

        Optional<MerchantOffer> targetOffer = offers.parallelStream()
            .filter(tradeOffer -> !tradeOffer.isOutOfStock())
            .filter(tradeOffer -> tradeOffer.assemble().getItem().equals(Items.EXPERIENCE_BOTTLE))
            .filter(tradeOffer -> tradeOffer.getBaseCostA().getItem().equals(Items.EMERALD))
            .filter(tradeOffer -> tradeOffer.getBaseCostA().getCount() <= super.mainModule.maxPrice.get())
            .filter(tradeOffer -> tradeOffer.getItemCostB().isEmpty())
            .findAny();

        if (targetOffer.isPresent()) {
            System.out.println("Target offer found: Selling EXPERIENCE_BOTTLE for EMERALDS");
        } else {
            System.out.println("No valid trade offer found for EXPERIENCE_BOTTLE.");
        }

        return targetOffer.orElse(null);
    }

    private void fillSellContents(MerchantScreen screen) {
        screen.postButtonClick();
    }

    private void setSelectedIndex(MerchantScreen screen, int index) {
        screen.shopItem = index;
    }

    private void buyProcess(MerchantScreen screen) {
        Slot slot = screen.getMenu().getSlot(2);

        if (slot.hasItem()) {
            System.out.println("Attempting to buy: " + slot.getItem().getItem());
        } else {
            System.out.println("No item in slot 2 to buy.");
        }

        try {
            screen.slotClicked(
                slot,
                -1,
                0,
                ContainerInput.QUICK_MOVE
            );
            System.out.println("Successfully executed the purchase.");
        } catch (Exception e) {
            System.err.println("Failed to execute the purchase: " + e.getMessage());
        }
    }


    public void reset() {
        this.targetOffer = null;
        this.targetIndex = null;
        this.phase = 0;
    }
}
