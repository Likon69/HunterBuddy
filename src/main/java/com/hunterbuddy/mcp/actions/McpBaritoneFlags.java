package com.hunterbuddy.mcp.actions;

import com.hunterbuddy.mcp.server.McpPermissions;

public final class McpBaritoneFlags {
    public interface Access { boolean get(String name); void set(String name, boolean value); }
    private final Access access;
    private Boolean breaking;
    private boolean placing;
    public McpBaritoneFlags(Access access) { this.access = access; }
    public void begin(boolean allowBreak, boolean allowPlace, boolean confirm) {
        McpPermissions.confirm(allowBreak || allowPlace, confirm);
        if (breaking == null) { breaking = access.get("allowBreak"); placing = access.get("allowPlace"); }
        try { access.set("allowBreak", allowBreak); access.set("allowPlace", allowPlace); }
        catch (RuntimeException error) { restore(); throw error; }
    }
    public void restore() {
        if (breaking == null) return;
        access.set("allowBreak", breaking);
        access.set("allowPlace", placing);
        breaking = null;
    }
}
