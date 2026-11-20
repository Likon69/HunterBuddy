package com.hunterbuddy.mcp.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.HexFormat;

final class McpToken {
    private final Path file;
    private String value;

    McpToken(Path directory) { file = directory.resolve("hunterbuddy-mcp-token.txt"); }

    synchronized String get() throws IOException {
        if (value != null) return value;
        if (!Files.exists(file)) return regenerate();
        String loaded = Files.readString(file, StandardCharsets.US_ASCII);
        if (!loaded.matches("[0-9a-f]{64}")) throw new IOException("invalid token file");
        value = loaded;
        return value;
    }

    synchronized String regenerate() throws IOException {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String next = HexFormat.of().formatHex(bytes);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "hunterbuddy-mcp-token-", ".tmp");
        Files.writeString(temporary, next, StandardCharsets.US_ASCII);
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        value = next;
        return value;
    }
}
