package com.hunterbuddy.mcp;

import java.util.List;

public final class McpGameTools {
    private McpGameTools() {}
    public static List<McpTool> create(McpClientThread client, McpGame game) {
        return create(client, game, game.control);
    }
    public static List<McpTool> create(McpClientThread client, McpGame game, McpControl control) {
        return List.of(new ControlTakeTool(client, game, control), new ControlReleaseTool(client, game, control), new BaritoneTool(client, game, control),
            new LookTool(client, game, control), new MoveTool(client, game, control), new HotbarTool(client, game, control), new UseTool(client, game, control), new AttackTool(client, game, control), new SwapOffhandTool(client, game, control),
            new InventoryTool(client, game, control), new ScreenStateTool(client, game, control), new ContainerOpenTool(client, game, control), new SlotClickTool(client, game, control), new ScreenCloseTool(client, game, control),
            new WorldBlockTool(client, game, control), new WorldScanTool(client, game, control), new NearbyEntitiesTool(client, game, control), new ChatReadTool(client, game, control),
            new HunterSettingsGetTool(client, game, control), new HunterSettingsSetTool(client, game, control), new ServerConnectTool(client, game, control), new ServerDisconnectTool(client, game, control));
    }
}
