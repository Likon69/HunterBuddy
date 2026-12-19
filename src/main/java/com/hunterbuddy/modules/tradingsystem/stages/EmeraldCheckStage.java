package com.hunterbuddy.modules.tradingsystem.stages;

import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;
import net.minecraft.world.item.Items;

public class EmeraldCheckStage extends Stage {
    public EmeraldCheckStage(ExperienceTraderModule main) {
        super(main);
    }

    @Override
    public boolean work() {
        int emeraldCount = getPlayer().getInventory().countItem(Items.EMERALD);

        if (emeraldCount <= super.mainModule.minEmeraldsCount.get()) {
            super.mainModule.setTimeToClear(true);
            if (super.mainModule.doOutput()) {
                super.mainModule.info("Restocking emeralds: " + emeraldCount);
            }
        }

        return true;
    }

    @Override
    public void reset() {

    }
}
