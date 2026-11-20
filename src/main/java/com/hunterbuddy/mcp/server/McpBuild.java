package com.hunterbuddy.mcp.server;

import com.google.gson.JsonObject;
import java.io.InputStream;
import java.util.Properties;

public final class McpBuild {
    private final String version;
    private final Properties properties = new Properties();

    public McpBuild(String version) {
        this.version = version;
        try (InputStream stream = McpBuild.class.getResourceAsStream("/hunterbuddy-mcp-build.properties")) {
            if (stream != null) properties.load(stream);
        } catch (Exception error) { throw new IllegalStateException("build metadata unavailable"); }
    }

    public JsonObject json() {
        JsonObject result = new JsonObject();
        result.addProperty("version", version);
        result.addProperty("commit", properties.getProperty("commit", "unknown"));
        result.addProperty("dirty", Boolean.parseBoolean(properties.getProperty("dirty", "true")));
        return result;
    }
}
