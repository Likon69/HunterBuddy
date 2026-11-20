package com.hunterbuddy.mcp.game;

public final class McpConnection {
    private McpConnection() {}
    public static String claude(int port, String token) { return "claude mcp add --transport http hunterbuddy http://127.0.0.1:" + port
        + "/mcp --header \"Authorization: Bearer " + token + "\""; }
    public static String codex(int port, String token) { return "[mcp_servers.hunterbuddy]\nurl = \"http://127.0.0.1:" + port
        + "/mcp\"\nhttp_headers = { Authorization = \"Bearer " + token + "\" }\n"; }
}
