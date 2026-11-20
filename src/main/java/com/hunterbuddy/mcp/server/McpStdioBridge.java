package com.hunterbuddy.mcp.server;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public final class McpStdioBridge {
    private McpStdioBridge() {}

    public static void main(String[] args) throws Exception {
        String token = System.getenv("HUNTERBUDDY_MCP_TOKEN");
        if (args.length != 1 || token == null || token.isBlank()) throw new IllegalArgumentException("URL argument and HUNTERBUDDY_MCP_TOKEN required");
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        PrintWriter output = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        for (String line = input.readLine(); line != null; line = input.readLine()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(args[0])).timeout(Duration.ofSeconds(12))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(line, StandardCharsets.UTF_8)).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 202) continue;
            if (response.statusCode() != 200) throw new IllegalStateException("MCP HTTP status " + response.statusCode());
            output.println(response.body());
        }
    }
}
