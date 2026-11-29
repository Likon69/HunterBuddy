package com.hunterbuddy.mcp.hunter;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.StringSetting;
import com.hunterbuddy.mcp.control.McpControl;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpPermissions;
import com.hunterbuddy.mcp.tests.McpTests;

public final class McpHunterSettings {
    private final McpControl control;
    private final McpTests tests;
    private final McpCoords coords;
    private final Gson gson = new Gson();
    public McpHunterSettings(McpControl control, McpTests tests, McpCoords coords) { this.control = control; this.tests = tests; this.coords = coords; }
    private boolean allowedType(Setting<?> setting) { return setting instanceof IntSetting || setting instanceof DoubleSetting
        || setting instanceof BoolSetting || setting instanceof EnumSetting || setting instanceof StringSetting && java.util.Set.of("hunter-portal-sides",
        "hunter-passage-sides").contains(setting.name); }
    public JsonObject get(JsonObject args) {
        McpInputs.only(args); JsonArray settings = new JsonArray();
        for (var group : HunterMcpBridge.settings()) for (Setting<?> setting : group) {
            if (!setting.name.startsWith("hunter-") && !group.name.equals("Bot: hunterbot") && !group.name.equals("Regear")) continue;
            JsonObject result = new JsonObject(); result.addProperty("name", setting.name); result.addProperty("description",
                coords.relativeCopy().text(setting.description, "unknown"));
            result.add("value", valueOf(setting));
            result.add("default", allowedType(setting) ? gson.toJsonTree(setting.getDefaultValue()) : com.google.gson.JsonNull.INSTANCE);
            if (setting instanceof IntSetting number) { result.addProperty("min", number.min); result.addProperty("max", number.max); }
            if (setting instanceof DoubleSetting number) { result.addProperty("min", number.min); result.addProperty("max", number.max); }
            settings.add(result);
        }
        JsonObject result = new JsonObject(); result.add("settings", settings); return result;
    }
    private JsonElement valueOf(Setting<?> setting) {
        boolean readable = allowedType(setting) && (!(setting instanceof StringSetting) || McpSideSettings.valid(setting.name, setting.get().toString()));
        return readable ? gson.toJsonTree(setting.get()) : new com.google.gson.JsonPrimitive("unavailable: unsupported or position setting");
    }
    public JsonObject values(java.util.List<String> names) {
        JsonObject result = new JsonObject();
        for (String name : names) {
            Setting<?> setting = HunterMcpBridge.settings().get(name);
            result.add(name, setting == null || !name.startsWith("hunter-") ? new com.google.gson.JsonPrimitive("unavailable: unknown setting") : valueOf(setting));
        }
        return result;
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    public JsonObject set(JsonObject args) {
        McpInputs.only(args, "name", "value");
        String name = McpInputs.text(args, "name", null); McpPermissions.hunter(name);
        var player = net.minecraft.client.MinecraftClient.getInstance().player;
        if (player != null && player.isGliding() && HunterMcpBridge.botActive() && !control.taken()) throw new IllegalArgumentException("HunterBot is flying: take control first");
        Setting setting = HunterMcpBridge.settings().get(name);
        if (setting == null || !allowedType(setting)) throw new IllegalArgumentException("Hunter setting type not allowed");
        if (!args.has("value") || !args.get("value").isJsonPrimitive()) throw new IllegalArgumentException("primitive setting value required");
        var value = args.getAsJsonPrimitive("value"); Object next;
        if (setting instanceof IntSetting number) next = (int) McpInputs.integer(args, "value", 0, number.min, number.max);
        else if (setting instanceof DoubleSetting number) {
            double numeric = McpInputs.number(args, "value", 0); if (numeric < number.min
                || numeric > number.max) throw new IllegalArgumentException("setting out of range"); next = numeric;
        } else if (setting instanceof BoolSetting) { if (!value.isBoolean()) throw new IllegalArgumentException("boolean required"); next = value.getAsBoolean(); }
        else if (setting instanceof StringSetting) {
            if (!value.isString() || !McpSideSettings.valid(name, value.getAsString())) throw new IllegalArgumentException("trail side list or range outside declared bounds");
            next = value.getAsString();
        } else {
            if (!value.isString()) throw new IllegalArgumentException("enum name required");
            next = java.util.Arrays.stream(setting.get().getClass().getEnumConstants()).filter(constant -> ((Enum<
                ?>) constant).name().equals(value.getAsString())).findFirst().orElseThrow(() -> new IllegalArgumentException("enum value not allowed"));
        }
        JsonElement before = gson.toJsonTree(setting.get());
        if (!setting.set(next)) throw new IllegalArgumentException("setting refused");
        JsonElement after = gson.toJsonTree(setting.get()); tests.settingChanged(name, before, after);
        HunterMcpBridge.testMark("MCP_SETTING name=" + name + " old=" + before + " new=" + after);
        JsonObject result = new JsonObject(); result.addProperty("name", name); result.add("old", before); result.add("new", after); return result;
    }
}
