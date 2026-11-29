package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.util.GliderSwap;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

public final class HunterEquipmentWatch {
    private record Click(String by, long tick, long worldTime, long version) {}

    private static Click pending;
    private static InventoryBridge bridge;
    private static String endedBy = "none";
    private static long endedAtWorld;

    private HunterEquipmentWatch() {}

    public static void clicked(Consumer<String> log, long tick, Sensors sensors, MinecraftClient client, InventoryBridge inventory, String by) {
        bridge = inventory;
        pending = new Click(by, tick, worldTime(client), inventory.playerVersion());
        log.accept("EQUIP_CLICK by=" + by + " tick=" + tick + " dim=" + sensors.dimensionKey() + " selClient=" + sensors.selectedSlot()
            + " selServer=" + sensors.serverSlot() + " version=" + pending.version() + " " + snapshot(client, inventory));
    }

    public static void ended(Consumer<String> log, long tick, ExitReason reason, String result, int slot, MinecraftClient client, InventoryBridge inventory) {
        Click click = pending;
        if (click == null) return;
        pending = null;
        endedBy = click.by();
        endedAtWorld = worldTime(client);
        ClientPlayerEntity player = client.player;
        log.accept("EQUIP_END by=" + click.by() + " reason=" + reason + " result=" + result + " ticks=" + (tick - click.tick())
            + " version=" + inventory.playerVersion() + " versionDelta=" + (inventory.playerVersion() - click.version())
            + " usedSlot=" + slot + " slotItem=" + (player == null || slot < 0 ? "none" : name(player.getInventory().getStack(slot)))
            + " packets=unreadable " + snapshot(client, inventory));
    }

    public static void regear(Consumer<String> log) {
        MinecraftClient client = MinecraftClient.getInstance();
        long now = worldTime(client);
        Click click = pending;
        String exchange = click != null ? "pending by=" + click.by() + " ticksSinceClick=" + (now - click.worldTime())
            : "none lastBy=" + endedBy + " ticksSinceEnd=" + (now - endedAtWorld);
        log.accept("REGEAR_CHESTPLATE_COUNT exchange=" + exchange + " " + snapshot(client, bridge));
    }

    private static long worldTime(MinecraftClient client) {
        return client.world == null ? 0 : client.world.getTime();
    }

    private static String snapshot(MinecraftClient client, InventoryBridge inventory) {
        ClientPlayerEntity player = client.player;
        if (player == null) return "player=none";
        ItemStack worn = player.getEquippedStack(EquipmentSlot.CHEST);
        int counted = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (GliderSwap.isChestPiece(player.getInventory().getStack(slot))) counted++;
        }
        return "hand=" + name(player.getMainHandStack()) + " worn=" + name(worn) + " cursor=" + name(player.currentScreenHandler.getCursorStack())
            + " screen=" + (client.currentScreen == null ? "none" : client.currentScreen.getClass().getSimpleName())
            + " handlerOpen=" + (player.currentScreenHandler != player.playerScreenHandler)
            + " confirmedChest=" + (inventory == null ? "unreadable" : String.valueOf(inventory.confirmedChest(worn)))
            + " chestplatesClient=" + counted + " chestplatesConfirmed=" + (inventory == null ? "unreadable" : String.valueOf(inventory.confirmedTotal(GliderSwap::isChestPiece)));
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "empty" : Registries.ITEM.getId(stack.getItem()).getPath() + "x" + stack.getCount();
    }
}
