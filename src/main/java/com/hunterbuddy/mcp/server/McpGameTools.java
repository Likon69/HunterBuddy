package com.hunterbuddy.mcp.server;

import java.util.List;
import com.hunterbuddy.mcp.actions.AttackTool;
import com.hunterbuddy.mcp.actions.BaritoneTool;
import com.hunterbuddy.mcp.game.ChatReadTool;
import com.hunterbuddy.mcp.inventory.ContainerOpenTool;
import com.hunterbuddy.mcp.control.ControlReleaseTool;
import com.hunterbuddy.mcp.control.ControlTakeTool;
import com.hunterbuddy.mcp.inventory.HotbarTool;
import com.hunterbuddy.mcp.hunter.HunterSettingsGetTool;
import com.hunterbuddy.mcp.hunter.HunterSettingsSetTool;
import com.hunterbuddy.mcp.inventory.InventoryTool;
import com.hunterbuddy.mcp.actions.LookTool;
import com.hunterbuddy.mcp.actions.MoveTool;
import com.hunterbuddy.mcp.world.NearbyEntitiesTool;
import com.hunterbuddy.mcp.game.ScreenCloseTool;
import com.hunterbuddy.mcp.game.ScreenStateTool;
import com.hunterbuddy.mcp.game.ServerConnectTool;
import com.hunterbuddy.mcp.game.ServerDisconnectTool;
import com.hunterbuddy.mcp.inventory.SlotClickTool;
import com.hunterbuddy.mcp.inventory.SwapOffhandTool;
import com.hunterbuddy.mcp.actions.UseTool;
import com.hunterbuddy.mcp.world.WorldBlockTool;
import com.hunterbuddy.mcp.world.WorldScanTool;
import com.hunterbuddy.mcp.control.McpControl;

public final class McpGameTools {
    private McpGameTools() {}
    public static List<McpTool> create(McpClientThread client, McpGame game) {
        return create(client, game, game.control);
    }
    public static List<McpTool> create(McpClientThread client, McpGame game, McpControl control) {
        return List.of(new ControlTakeTool(client, game, control), new ControlReleaseTool(client, game, control), new BaritoneTool(client, game, control),
            new LookTool(client, game, control), new MoveTool(client, game, control), new HotbarTool(client, game, control), new UseTool(client, game,
                control), new AttackTool(client, game, control), new SwapOffhandTool(client, game, control),
            new InventoryTool(client, game, control), new ScreenStateTool(client, game, control), new ContainerOpenTool(client, game, control),
                new SlotClickTool(client, game, control), new ScreenCloseTool(client, game, control),
            new WorldBlockTool(client, game, control), new WorldScanTool(client, game, control), new NearbyEntitiesTool(client, game, control),
                new ChatReadTool(client, game, control),
            new HunterSettingsGetTool(client, game, control), new HunterSettingsSetTool(client, game, control), new ServerConnectTool(client, game, control),
                new ServerDisconnectTool(client, game, control));
    }
}
