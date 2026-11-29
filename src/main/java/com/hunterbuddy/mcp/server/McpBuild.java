package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.io.InputStream;
import java.util.Properties;

public final class McpBuild {
    private final String version;
    private final JsonObject jar;
    private final Properties properties = new Properties();

    public McpBuild(String version, java.nio.file.Path jarFile) {
        this.version = version;
        jar = describe(jarFile);
        try (InputStream stream = McpBuild.class.getResourceAsStream("/hunterbuddy-mcp-build.properties")) {
            if (stream != null) properties.load(stream);
        } catch (Exception error) { throw new IllegalStateException("build metadata unavailable"); }
    }

    public JsonObject json() {
        JsonObject result = new JsonObject();
        result.addProperty("version", version);
        result.addProperty("commit", properties.getProperty("commit", "unknown"));
        result.addProperty("dirty", Boolean.parseBoolean(properties.getProperty("dirty", "true")));
        result.add("jar", jar.deepCopy());
        return result;
    }

    private static JsonObject describe(java.nio.file.Path file) {
        JsonObject result = new JsonObject();
        if (file == null || !java.nio.file.Files.isRegularFile(file)) return unavailable(result, "no jar file (development run)");
        try (InputStream stream = java.nio.file.Files.newInputStream(file)) {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("MD5");
            byte[] buffer = new byte[65536];
            for (int read = stream.read(buffer); read >= 0; read = stream.read(buffer)) digest.update(buffer, 0, read);
            result.addProperty("fileName", file.getFileName().toString());
            result.addProperty("md5", java.util.HexFormat.of().formatHex(digest.digest()));
            return result;
        } catch (Exception error) { return unavailable(result, "jar unreadable"); }
    }

    private static JsonObject unavailable(JsonObject result, String reason) {
        result.addProperty("provenance", "unavailable");
        result.addProperty("reason", reason);
        return result;
    }
}
