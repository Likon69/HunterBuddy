package com.hunterbuddy.mcp.hunter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class McpIds {
    private record Id(String scope, String value) {}
    private final Map<Id, String> encoded = new HashMap<>();
    private final Map<String, Id> decoded = new HashMap<>();

    public synchronized String encode(String scope, String value) {
        if (value == null) return null;
        Id id = new Id(scope, value);
        return encoded.computeIfAbsent(id, key -> {
            String token = "id_" + UUID.randomUUID();
            decoded.put(token, key);
            return token;
        });
    }

    public synchronized String decode(String scope, String token) {
        Id id = decoded.get(token);
        if (id == null || !id.scope().equals(scope)) throw new IllegalArgumentException("unknown map id");
        return id.value();
    }
}
