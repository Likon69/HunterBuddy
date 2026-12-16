package com.hunterbuddy.modules.mixin;

import net.minecraft.client.render.RenderLayer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import meteordevelopment.meteorclient.addons.AddonManager;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.utils.player.TitleScreenCredits;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TitleScreenCredits.class, remap = false)
public abstract class TitleScreenCreditsMixin {
    @Unique private static final Identifier HUNTER_BUDDY$BEE = Identifier.of("hunterbuddy", "textures/gui/bee.png");
    @Unique private static final int HUNTER_BUDDY$BEE_SOURCE_SIZE = 112;

    @WrapOperation(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)I",
            remap = true
        )
    )
    private static int hunterBuddy$beeBeforeLine(DrawContext context, TextRenderer renderer, Text text, int x, int y, int color, Operation<Integer> original) {
        if (hunterBuddy$isOwnLine(text)) {
            int size = 2 * renderer.fontHeight + 2;
            context.drawTexture(RenderLayer::getGuiTextured, HUNTER_BUDDY$BEE, x - size - 2, y, 0.0F, 0.0F, size, size,
                HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE, HUNTER_BUDDY$BEE_SOURCE_SIZE);
        }
        return original.call(context, renderer, text, x, y, color);
    }

    @Unique
    private static boolean hunterBuddy$isOwnLine(Text text) {
        for (MeteorAddon addon : AddonManager.ADDONS) {
            if (addon instanceof com.hunterbuddy.HunterBuddyAddon) {
                return text.getString().startsWith(addon.name + " by ");
            }
        }
        return false;
    }
}
