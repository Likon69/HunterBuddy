package com.hunterbuddy.modules.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import meteordevelopment.meteorclient.addons.AddonManager;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.utils.player.TitleScreenCredits;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TitleScreenCredits.class, remap = false)
public abstract class TitleScreenCreditsMixin {
    @Unique private static final Identifier HUNTER_BUDDY$BEE = Identifier.fromNamespaceAndPath("hunterbuddy", "textures/gui/bee.png");
    @Unique private static final int HUNTER_BUDDY$BEE_SOURCE_SIZE = 112;

    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V",
            remap = true
        )
    )
    private static void hunterBuddy$beeBeforeLine(GuiGraphicsExtractor context, Font renderer, Component text, int x, int y, int color, Operation<Void> original) {
        if (hunterBuddy$isOwnLine(text)) {
            int size = 2 * renderer.lineHeight + 2;
            context.blit(RenderPipelines.GUI_TEXTURED, HUNTER_BUDDY$BEE, x - size - 2, y, 0.0F, 0.0F, size, size,
                HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE);
        }
        original.call(context, renderer, text, x, y, color);
    }

    @Unique
    private static boolean hunterBuddy$isOwnLine(Component text) {
        for (MeteorAddon addon : AddonManager.ADDONS) {
            if (addon instanceof com.hunterbuddy.HunterBuddyAddon) {
                return text.getString().startsWith(addon.name + " by ");
            }
        }
        return false;
    }
}
