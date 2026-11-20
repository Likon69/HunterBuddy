package com.hunterbuddy.mcp.server;

import com.google.common.net.HostAndPort;
import com.google.common.net.InetAddresses;
import java.net.IDN;
import java.util.Locale;
import java.util.Set;
import java.util.function.LongSupplier;

public final class McpConnectPolicy {
    private final LongSupplier clock;
    private boolean attempted;
    private long lastAttempt;
    public McpConnectPolicy(LongSupplier clock) { this.clock = clock; }
    public synchronized String authorize(String address, String allowed, String screen, boolean worldOpen) {
        if (worldOpen) throw new IllegalArgumentException("world is open");
        if (!Set.of("title", "multiplayer", "disconnected").contains(screen)) throw new IllegalArgumentException("not at server menu");
        String target = canonical(address);
        String listed = null;
        for (String entry : allowed.split(",")) if (!entry.isBlank() && canonical(entry).equals(target)) { listed = entry; break; }
        if (listed == null) throw new IllegalArgumentException("server not allowed");
        long now = clock.getAsLong();
        if (attempted && now - lastAttempt < java.util.concurrent.TimeUnit.SECONDS.toNanos(60)) throw new IllegalArgumentException("server connection cooldown: 60 seconds");
        attempted = true; lastAttempt = now;
        return listed;
    }
    static String canonical(String address) {
        try {
            HostAndPort parsed = HostAndPort.fromString(address.trim()).withDefaultPort(25565).requireBracketsForIPv6();
            String host = parsed.getHost();
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            host = host.contains(":") ? InetAddresses.toAddrString(InetAddresses.forString(host)) : IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if (host.isEmpty() || parsed.getPort() < 1) throw new IllegalArgumentException();
            return HostAndPort.fromParts(host, parsed.getPort()).toString();
        } catch (RuntimeException error) { throw new IllegalArgumentException("invalid server address"); }
    }
}
