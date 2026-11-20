package com.hunterbuddy.mcp.inventory;

public final class McpClickGuard {
    private boolean unconfirmed;
    public void require() { if (unconfirmed) throw new IllegalArgumentException("unconfirmed: read inventory or screen_state before another click"); }
    public void timeout() { unconfirmed = true; }
    public void observed() { unconfirmed = false; }
}
