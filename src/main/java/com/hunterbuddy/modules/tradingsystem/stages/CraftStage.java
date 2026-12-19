package com.hunterbuddy.modules.tradingsystem.stages;

import com.hunterbuddy.util.QuietClicks;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.hunterbuddy.modules.tradingsystem.ExperienceTraderModule;
import com.hunterbuddy.modules.tradingsystem.utilites.Stage;
import org.lwjgl.glfw.GLFW;

public class CraftStage extends Stage {
    private boolean isFilled = false;
    private long timing = 0;
    private long waitTime = 0;

    public CraftStage(ExperienceTraderModule main) {
        super(main);
    }

    @Override
    public boolean work() {
        if (!super.mainModule.isTimeToClear()) return true;

        if (System.currentTimeMillis() - this.timing < super.mainModule.stealAndDumpDelay.get()) {
            return false;
        } else {
            this.timing = System.currentTimeMillis();
        }

        if (client.gui.screen() == null) {
            client.gui.setScreen(new InventoryScreen(getPlayer()));
            return false;
        }

        if (client.gui.screen() instanceof InventoryScreen screen) {
            if (!this.isFilled) {
                if (!QuietClicks.readyOrSettle()) return false;

                if (processFillCraftInput(screen)) {
                    super.mainModule.setTimeToClear(false);
                    screen.onClose();
                    return true;
                }
                else this.isFilled = true;
                return false;
            }
            else {
                if (screen.getMenu().getSlot(0).getItem().getItem().equals(Items.EMERALD)) {
                    if (!QuietClicks.readyOrSettle()) return false;

                    processGettingResult(screen);
                    reset();
                    return false;
                } else if (!screen.getMenu().getSlot(0).getItem().getItem().equals(Items.AIR)) {
                    throw new RuntimeException("Got invalid craft.");
                } else {
                    if (this.waitTime >= super.mainModule.maxServerTimeout.get() * 1000) {
                        super.mainModule.toggle();
                        super.mainModule.error("Craft output timed out.");
                    }

                    this.waitTime += super.mainModule.stealAndDumpDelay.get();
                }
            }
        } else {
            throw new RuntimeException("Invalid screen");
        }

        return false;
    }

    private boolean processFillCraftInput(InventoryScreen screen) {
        FindItemResult result = InvUtils.find(Items.EMERALD_BLOCK);

        if (result.slot() == -1) return true;

        int slot = result.isHotbar() ? result.slot() + 36 : result.slot();
        ItemStack copied = screen.getMenu().getSlot(slot).getItem().copy();

        requireNonNull(client.gameMode).handleContainerInput(
            screen.getMenu().containerId,
            slot,
            GLFW.GLFW_MOUSE_BUTTON_LEFT,
            ContainerInput.PICKUP,
            getPlayer()
        );
        requireNonNull(client.gameMode).handleContainerInput(
            screen.getMenu().containerId,
            1,
            GLFW.GLFW_MOUSE_BUTTON_LEFT,
            ContainerInput.PICKUP,
            getPlayer()
        );

        screen.getMenu().getSlot(slot).setByPlayer(ItemStack.EMPTY);
        screen.getMenu().getSlot(1).setByPlayer(copied.copy());

        return false;
    }

    private void processGettingResult(InventoryScreen screen) {
        requireNonNull(client.gameMode).handleContainerInput(
            screen.getMenu().containerId,
            0,
            GLFW.GLFW_MOUSE_BUTTON_LEFT,
            ContainerInput.QUICK_MOVE,
            getPlayer()
        );

    }

    @Override
    public void reset() {
        this.isFilled = false;
        this.waitTime = 0;
        this.timing = 0;
    }
}
