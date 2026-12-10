package com.hunterbuddy.mcp.hunter;

import com.google.gson.JsonObject;
import com.hunterbuddy.behavior.hunter.say.HunterSayLine;
import com.hunterbuddy.mcp.server.McpInputs;
import com.hunterbuddy.mcp.server.McpTool;

public final class HunterSayTool implements McpTool {
    public String name() { return "hunter_say"; }
    public String description() { return "Show a one-line answer to a chat viewer on the HunterBot HUD label. kind is hi, accepted, refused, busy, forbidden or unknown; name is the viewer name (letters, digits, underscore, 25 at most; required by hi, accepted and unknown); reason (refused only) is no-trail, not-nether, no-obsidian, order-running, too-soon, bad-cell, not-trail-in-cell, no-point-in-cell (takes cell), too-far or zoom-in-first; what (accepted only) is open_map, close_map, zoom, look, pan, point, unpoint, go_point, portal_here, land, start, show_nether or show_overworld; cell (A1 to H5) only with what look, zoom, point or unpoint, or with reason no-point-in-cell; n only with go_point. The text is composed from fixed phrases, never free text."; }
    public JsonObject inputSchema() {
        return McpInputs.schema("{\"kind\":{\"type\":\"string\",\"enum\":[\"hi\",\"accepted\",\"refused\",\"busy\",\"forbidden\",\"unknown\"]},\"name\":{\"type\":\"string\",\"maxLength\":25},\"reason\":{\"type\":\"string\"},\"what\":{\"type\":\"string\"},\"cell\":{\"type\":\"string\"},\"n\":{\"type\":\"integer\",\"minimum\":1}}");
    }
    public String call(JsonObject args) {
        McpInputs.only(args, "kind", "name", "reason", "what", "cell", "n");
        String kind = McpInputs.text(args, "kind", null);
        String name = args.has("name") ? McpInputs.text(args, "name", null) : null;
        String reason = args.has("reason") ? McpInputs.text(args, "reason", null) : null;
        String what = args.has("what") ? McpInputs.text(args, "what", null) : null;
        String cell = args.has("cell") ? McpInputs.text(args, "cell", null) : null;
        Integer number = args.has("n") ? (int) McpInputs.integer(args, "n", 0, 1, 100000) : null;
        if (reason != null && !kind.equals("refused")) throw new IllegalArgumentException("reason is accepted only by refused");
        if (what != null && !kind.equals("accepted")) throw new IllegalArgumentException("what is accepted only by accepted");
        HunterSayLine.say(kind, name, reason, what, cell, number);
        JsonObject result = new JsonObject();
        result.addProperty("said", true);
        return result.toString();
    }
}
