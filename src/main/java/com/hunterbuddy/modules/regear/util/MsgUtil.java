package com.hunterbuddy.modules.regear.util;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class MsgUtil {
    private static final String RAW_PREFIX = "[HunterBuddy]";
    private static final String SPARKLE = "✨";

    private static final Map<String, String> MODULE_COLORS = new HashMap<>();

    private MsgUtil() {
    }

    public static String getRawPrefix() {
        return RAW_PREFIX;
    }

    public static String getRawPrefix(String module) {
        return "[" + module + "]";
    }

    public static void sendMsg(String msg) {
        deliver(randomPrefix(), msg, Style.EMPTY);
    }

    public static void sendMsg(String msg, Style style) {
        deliver(randomPrefix(), msg, style);
    }

    public static void sendModuleMsg(String msg, String module) {
        deliver(modulePrefix(module), msg, Style.EMPTY);
    }

    private static String randomPrefix() {
        return ChatFormatting.DARK_GRAY + "<" + Utils.rCC() + ChatFormatting.ITALIC + SPARKLE + ChatFormatting.DARK_GRAY + ">";
    }

    private static String modulePrefix(String module) {
        String title = meteordevelopment.meteorclient.utils.Utils.nameToTitle(module);
        return ChatFormatting.DARK_GRAY + "[" + MODULE_COLORS.computeIfAbsent(module, name -> Utils.rCC()) + ChatFormatting.ITALIC + title + ChatFormatting.DARK_GRAY + "]";
    }

    private static void deliver(String prefix, String msg, Style style) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        try {
            Component text = Component.literal(prefix + " " + ChatFormatting.GRAY + msg).setStyle(style);
            mc.gui.hud.getChat().addClientSystemMessage(text);
        } catch (Exception ignored) {
        }
    }
}
