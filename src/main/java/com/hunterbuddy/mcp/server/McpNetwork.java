package com.hunterbuddy.mcp.server;

import java.net.InetAddress;
import java.net.URI;

final class McpNetwork {
    private McpNetwork() {}

    static boolean local(InetAddress address) {
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 255;
        if (bytes.length == 4) return first == 127 || first == 10 || first == 172 && (bytes[1] & 240) == 16 || first == 192 && (bytes[1] & 255) == 168;
        return address.isLoopbackAddress() || (first & 254) == 252 || first == 254 && (bytes[1] & 192) == 128;
    }

    static boolean origin(String value) {
        try {
            URI uri = URI.create(value);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getUserInfo() != null || uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || uri.getPath() != null && !uri.getPath().isEmpty()) return false;
            String host = uri.getHost();
            if ("localhost".equalsIgnoreCase(host)) return true;
            if (!host.matches("[0-9.]+") && !host.contains(":")) return false;
            return local(InetAddress.getByName(host));
        } catch (Exception error) { return false; }
    }
}
