package com.hunterbuddy.util;

import static meteordevelopment.meteorclient.MeteorClient.mc;

import meteordevelopment.meteorclient.mixininterface.IClientPlayerInteractionManager;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerInput;

public final class ActionSwap {
    private static boolean active;

    private ActionSwap() {}

    public static boolean active() {
        return active;
    }

    public static boolean canSwapInventory() {
        return mc.player != null && mc.gui.screen() == null
            && mc.player.containerMenu == mc.player.inventoryMenu
            && mc.player.inventoryMenu.getCarried().isEmpty();
    }

    public static void run(int slot, boolean inventorySwap, Runnable action) {
        LocalPlayer player = mc.player;
        MultiPlayerGameMode manager = mc.gameMode;
        if (player == null || manager == null || mc.getConnection() == null || slot < 0 || slot > 8) return;

        int origin = player.getInventory().getSelectedSlot();
        if (slot == origin) {
            action.run();
            return;
        }

        if (inventorySwap && canSwapInventory()) {
            int syncId = player.inventoryMenu.containerId;
            Runnable swap = () -> manager.handleContainerInput(syncId, 36 + slot, origin, ContainerInput.SWAP, player);
            perform(swap, action, swap);
        } else {
            perform(() -> select(player, manager, slot), action, () -> select(player, manager, origin));
        }
    }

    static void perform(Runnable equip, Runnable action, Runnable restore) {
        boolean previous = active;
        active = true;
        try {
            equip.run();
            action.run();
        } finally {
            try {
                restore.run();
            } finally {
                active = previous;
            }
        }
    }

    private static void select(LocalPlayer player, MultiPlayerGameMode manager, int slot) {
        player.getInventory().setSelectedSlot(slot);
        ((IClientPlayerInteractionManager) manager).meteor$syncSelected();
    }
}
