package com.hunterbuddy.mcp.server;

import com.hunterbuddy.HunterBuddyAddon;
import java.util.List;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.gui.widgets.containers.WVerticalList;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import com.hunterbuddy.mcp.game.BootStatusTool;
import com.hunterbuddy.mcp.hunter.HunterPauseTool;
import com.hunterbuddy.mcp.hunter.HunterResumeTool;
import com.hunterbuddy.mcp.hunter.HunterStatusTool;
import com.hunterbuddy.mcp.hunter.HunterResetTool;
import com.hunterbuddy.mcp.hunter.HunterToggleTool;
import com.hunterbuddy.mcp.game.LogTailTool;
import com.hunterbuddy.mcp.hunter.MapDataTool;
import com.hunterbuddy.mcp.hunter.MapOrderTool;
import com.hunterbuddy.mcp.hunter.MapImageTool;
import com.hunterbuddy.mcp.hunter.MapScreenTool;
import com.hunterbuddy.mcp.hunter.MapSelectTool;
import com.hunterbuddy.mcp.hunter.MapXaeroTool;
import com.hunterbuddy.mcp.game.McpConnection;
import com.hunterbuddy.mcp.game.McpDimension;
import com.hunterbuddy.mcp.hunter.McpIds;
import com.hunterbuddy.mcp.tests.McpWaits;
import com.hunterbuddy.mcp.game.PlayerStateTool;
import com.hunterbuddy.mcp.tests.TestBeginTool;
import com.hunterbuddy.mcp.tests.TestEndTool;
import com.hunterbuddy.mcp.tests.TestListTool;
import com.hunterbuddy.mcp.tests.WaitCancelTool;
import com.hunterbuddy.mcp.tests.WaitResultTool;
import com.hunterbuddy.mcp.tests.WaitStartTool;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.tests.McpTests;

public final class HunterMcp extends Module {
    private final McpCoords coords = new McpCoords();
    private final SettingGroup general = settings.getDefaultGroup();
    private final Setting<String> host = general.add(new StringSetting.Builder().name("host").description(
        "Listen on this PC only by default; change this address yourself to allow local network access.").defaultValue("127.0.0.1").build());
    private final Setting<Integer> port = general.add(new IntSetting.Builder().name("port").description("MCP HTTP port.").defaultValue(38870).range(1,
        65535).sliderRange(1024, 65535).build());
    private final Setting<Boolean> autoEnable = general.add(new BoolSetting.Builder().name("auto-enable").description(
        "Enable MCP when the Minecraft client starts.").defaultValue(false).build());
    private final Setting<String> allowedServers = general.add(new StringSetting.Builder().name("allowed-servers").description(
        "Servers permitted for manual MCP connection requests; change this list in the module UI only.").defaultValue("2b2t.org,connect.2b2t.org").build());
    private final McpConnectPolicy connectPolicy = new McpConnectPolicy(System::nanoTime);
    private final McpToken token = new McpToken(FabricLoader.getInstance().getConfigDir());
    private final Setting<Boolean> raw = general.add(new BoolSetting.Builder().name("raw-coordinates").description(
        "Expose absolute coordinates instead of relative coordinates.").defaultValue(false).onChanged(value -> coords.raw(value)).build());
    private final Setting<Integer> mapRadius = general.add(new IntSetting.Builder().name("map-screen-max-radius").description(
        "Largest radius in chunks the map_screen tool may show around the bot.").defaultValue(5200).range(8, 8000).sliderRange(60, 8000).build());
    private McpServer server;
    private McpClientThread client;
    private String failure;
    private McpWaits waits;
    private McpGame game;
    private final McpTickGuard tickGuard = new McpTickGuard(reason -> HunterBuddyAddon.LOG.warn("HunterMcp {}", coords.relativeCopy().text(reason, "unknown")));

    public HunterMcp() {
        super(HunterBuddyAddon.UTILITY_CATEGORY, "hunter-mcp", "Observe and control HunterBot over authenticated local MCP HTTP.");
        runInMainMenu = true;
        ClientLifecycleEvents.CLIENT_STOPPING.register(ignored -> stop());
        ClientLifecycleEvents.CLIENT_STARTED.register(ignored -> { if (autoEnable.get() && !isActive()) toggle(); });
    }

    @Override
    public void onActivate() {
        stop();
        failure = null;
        try { start(); }
        catch (Exception error) { stop(); failed("server start failed: " + error.getClass().getSimpleName()); }
    }

    private void start() throws Exception {
        coords.clear();
        coords.raw(raw.get());
        captureOrigin();
        client = new McpClientThread();
        waits = new McpWaits();
        McpIds ids = new McpIds();
        String secret = token.get();
        String version = FabricLoader.getInstance().getModContainer("hunterbuddy").orElseThrow().getMetadata().getVersion().getFriendlyString();
        java.nio.file.Path jar = FabricLoader.getInstance().getModContainer("hunterbuddy").orElseThrow().getOrigin().getPaths().stream()
            .filter(path -> path.toString().endsWith(".jar")).findFirst().orElse(null);
        McpBuild build = new McpBuild(version, jar);
        McpTests tests = new McpTests(mc.gameDirectory.toPath(), build, coords);
        game = new McpGame(coords, tests, text -> text.replace(secret, "[token hidden]"), connectPolicy, allowedServers::get);
        List<McpTool> tools = new java.util.ArrayList<>(List.of(new HunterStatusTool(client, coords), new PlayerStateTool(client, coords), new LogTailTool(coords),
            new HunterToggleTool(client, coords), new HunterPauseTool(client, coords), new HunterResumeTool(client, coords), new HunterResetTool(client),
            new BootStatusTool(client, build, coords), new MapDataTool(client, coords, ids), new MapImageTool(client, coords, ids), new MapSelectTool(client, ids), new MapScreenTool(client, ids, mapRadius::get), new com.hunterbuddy.mcp.hunter.HunterSayTool(), new MapOrderTool(client, coords, ids), new MapXaeroTool(client),
            new WaitStartTool(client, waits), new WaitResultTool(waits), new WaitCancelTool(waits),
            new TestBeginTool(client, tests, game.settings::values), new TestEndTool(client, tests), new TestListTool(tests)));
        tools.addAll(McpGameTools.create(client, game));
        tools = tools.stream().map(tool -> (McpTool) new McpObservedTool(tool, game, client)).toList();
        McpFailures failures = new McpFailures(text -> coords.relativeCopy().text(text.replace(secret, "[token hidden]"), "unknown"), HunterBuddyAddon.LOG::warn);
        McpRpc rpc = new McpRpc(version, tools, text -> text.replace(secret, "[token hidden]"), failures);
        rpc.activity(game.control::touch);
        server = new McpServer(host.get(), port.get(), secret, rpc, HunterBuddyAddon.LOG::info);
    }

    @Override
    public void onDeactivate() { stop(); }

    @EventHandler
    private void disconnected(GameLeftEvent event) {
        if (game != null) tickGuard.run(game::disconnected);
        if (waits != null) waits.close();
        com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.releaseAtlas();
        com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.clearOrders();
    }

    @EventHandler
    private void tick(TickEvent.Post event) {
        tickGuard.run(() -> {
            if (failure != null) { toggle(); return; }
            captureOrigin();
            if (game != null) game.tick();
            com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.pumpAtlas();
            com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.sampleOrders();
            if (waits != null && waits.pending()) waits.tick(com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.waitSample(coords), coords);
        });
    }

    private void captureOrigin() {
        if (mc.player == null || mc.level == null) return;
        coords.origin(McpDimension.key(mc.level.dimension().identifier().toString()), mc.player.getX(), mc.player.getY(), mc.player.getZ());
    }

    private void failed(String reason) {
        failure = reason;
        HunterBuddyAddon.LOG.warn("HunterMcp {}", reason);
    }

    private void stop() {
        if (game != null) { try { tickGuard.run(game::close); } finally { game = null; } }
        com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.releaseAtlas();
        com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge.clearOrders();
        if (waits != null) waits.close();
        if (client != null) client.close();
        if (server != null) server.close();
        client = null;
        server = null;
        waits = null;
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WVerticalList list = theme.verticalList();
        var label = list.add(theme.label("Token is stored in a separate config file")).widget();
        WButton copy = list.add(theme.button("Copy token")).widget();
        copy.action = () -> {
            try { mc.keyboardHandler.setClipboard(token.get()); label.set("token copied"); }
            catch (Exception error) { label.set("token copy failed"); }
        };
        WButton button = list.add(theme.button("Regenerate token")).widget();
        button.action = () -> {
            boolean restart = server != null;
            try {
                token.regenerate();
                if (restart) onActivate();
                label.set("token regenerated");
            } catch (Exception error) { label.set("token regeneration failed"); }
        };
        WButton claude = list.add(theme.button("Copy Claude command")).widget();
        claude.action = () -> {
            try { mc.keyboardHandler.setClipboard(McpConnection.claude(port.get(), token.get())); label.set("copied"); }
            catch (Exception error) { label.set("copy failed"); }
        };
        WButton codex = list.add(theme.button("Copy Codex config")).widget();
        codex.action = () -> {
            try { mc.keyboardHandler.setClipboard(McpConnection.codex(port.get(), token.get())); label.set("copied"); }
            catch (Exception error) { label.set("copy failed"); }
        };
        return list;
    }
}
