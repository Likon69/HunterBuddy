package com.hunterbuddy.modules;

import com.hunterbuddy.util.QuietClicks;
import com.hunterbuddy.HunterBuddyAddon;
import java.util.List;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class InventoryCleaner extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgScreens = settings.createGroup("Screens");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Whitelist throws everything not in the list below. Blacklist throws only what is in the list.")
        .defaultValue(Mode.Whitelist)
        .build()
    );

    private final Setting<List<Item>> whitelist = sgGeneral.add(new ItemListSetting.Builder()
        .name("whitelist")
        .description("The item list the mode above checks against.")
        .defaultValue(
            Items.EXPERIENCE_BOTTLE, Items.SHULKER_BOX, Items.DYED_SHULKER_BOX.white(), Items.DYED_SHULKER_BOX.orange(),
            Items.DYED_SHULKER_BOX.magenta(), Items.DYED_SHULKER_BOX.lightBlue(), Items.DYED_SHULKER_BOX.yellow(), Items.DYED_SHULKER_BOX.lime(),
            Items.DYED_SHULKER_BOX.pink(), Items.DYED_SHULKER_BOX.gray(), Items.DYED_SHULKER_BOX.lightGray(), Items.DYED_SHULKER_BOX.cyan(),
            Items.DYED_SHULKER_BOX.purple(), Items.DYED_SHULKER_BOX.blue(), Items.DYED_SHULKER_BOX.brown(), Items.DYED_SHULKER_BOX.green(),
            Items.DYED_SHULKER_BOX.red(), Items.DYED_SHULKER_BOX.black(), Items.CRAFTING_TABLE, Items.CRYING_OBSIDIAN,
            Items.DIAMOND_CHESTPLATE, Items.DIAMOND_PICKAXE, Items.ELYTRA, Items.ENCHANTED_GOLDEN_APPLE,
            Items.ENDER_CHEST, Items.FIREWORK_ROCKET, Items.FIREWORK_STAR, Items.FLINT_AND_STEEL, Items.GLOWSTONE,
            Items.GOLDEN_CARROT, Items.JUNGLE_SIGN, Items.NETHERITE_AXE, Items.NETHERITE_CHESTPLATE,
            Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_SWORD, Items.OBSIDIAN,
            Items.RESPAWN_ANCHOR, Items.TOTEM_OF_UNDYING
        )
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks to wait between two throws.")
        .defaultValue(2)
        .min(0)
        .sliderRange(0, 20)
        .build()
    );

    private final Setting<Boolean> hotbar = sgGeneral.add(new BoolSetting.Builder()
        .name("hotbar")
        .description("Also clean the hotbar. The main inventory is always cleaned.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> inventoryScreen = sgScreens.add(new BoolSetting.Builder()
        .name("inventory")
        .description("Clean while no screen or the player inventory is open.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> craftingTableScreen = sgScreens.add(new BoolSetting.Builder()
        .name("crafting-table")
        .description("Clean while a crafting table is open.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> containersScreen = sgScreens.add(new BoolSetting.Builder()
        .name("containers")
        .description("Clean while a chest, shulker box or other container screen is open.")
        .defaultValue(false)
        .build()
    );

    private int ticksLeft;

    public InventoryCleaner() {
        super(HunterBuddyAddon.UTILITY_CATEGORY, "inventory-cleaner", "Throws items out of your inventory that match, or don't match, a list.");
    }

    @Override
    public void onActivate() {
        ticksLeft = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (!screenAllowed()) return;
        if (!mc.player.containerMenu.getCarried().isEmpty()) return;

        if (ticksLeft > 0) {
            ticksLeft--;
            return;
        }

        int slot = findSlotToThrow();
        if (slot == -1) return;
        if (!QuietClicks.readyOrSettle()) return;

        InvUtils.drop().slot(slot);
        ticksLeft = delay.get();
    }

    private boolean screenAllowed() {
        if (mc.gui.screen() == null) return inventoryScreen.get();
        if (mc.gui.screen() instanceof InventoryScreen) return inventoryScreen.get();
        if (mc.gui.screen() instanceof CraftingScreen) return craftingTableScreen.get();
        if (mc.gui.screen() instanceof AbstractContainerScreen) return containersScreen.get();
        return false;
    }

    private int findSlotToThrow() {
        int start = hotbar.get() ? 0 : 9;
        for (int i = start; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            if (shouldThrow(stack)) return i;
        }
        return -1;
    }

    private boolean shouldThrow(ItemStack stack) {
        boolean listed = whitelist.get().contains(stack.getItem());
        return mode.get() == Mode.Whitelist ? !listed : listed;
    }

    public enum Mode {
        Whitelist,
        Blacklist
    }
}
