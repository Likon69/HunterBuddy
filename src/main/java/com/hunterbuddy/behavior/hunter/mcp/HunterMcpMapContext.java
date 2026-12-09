package com.hunterbuddy.behavior.hunter.mcp;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.mcp.game.McpCoords;
import com.hunterbuddy.mcp.hunter.McpIds;

record HunterMcpMapContext(McpCoords coords, McpIds ids, HunterDimension dimension, String server, HunterAtlas atlas, HunterGrid grid, HunterMcpMapRequest request) {
    String scope() { return server + "|" + dimension; }
}
