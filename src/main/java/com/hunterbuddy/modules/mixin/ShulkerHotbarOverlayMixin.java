package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.ShulkerPeek;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class ShulkerHotbarOverlayMixin {
    @Inject(method = "extractItemHotbar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"))
    private void hunterBuddy$drawHotbarShulkerOverlay(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        Modules modules = Modules.get();
        if (modules == null) return;

        ShulkerPeek overview = modules.get(ShulkerPeek.class);
        if (overview == null || !overview.isActive()) return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        int center = context.guiWidth() / 2;
        int row = context.guiHeight() - 19;

        for (int i = 0; i < 9; i++) {
            overview.drawOverlay(context, center - 90 + i * 20 + 2, row, player.getInventory().getItem(i));
        }

        ItemStack offHand = player.getOffhandItem();
        if (!offHand.isEmpty()) {
            int x = player.getMainArm() == HumanoidArm.RIGHT ? center - 91 - 26 : center + 91 + 10;
            overview.drawOverlay(context, x, row, offHand);
        }
    }
}
