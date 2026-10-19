package com.hunterbuddy.behavior.hunter;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.WorldSavePath;

public final class HunterWorldSession {
    private final MinecraftClient client;
    private String server = "";
    private HunterDimension dimension;
    private int worldId;
    private int connectionId;
    private int session;

    public HunterWorldSession(MinecraftClient client) { this.client = client; }

    public Binding bind() {
        if (client.world == null || client.player == null || client.getNetworkHandler() == null) {
            return new Binding(State.UNAVAILABLE, server, server, null, 0, connectionId, false);
        }
        HunterDimension next = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        if (next == null) return new Binding(State.UNSUPPORTED, server, server, null, 0, connectionId, false);
        int nextWorld = System.identityHashCode(client.world);
        int nextConnection = System.identityHashCode(client.getNetworkHandler().getConnection());
        if (nextWorld == worldId && nextConnection == connectionId) {
            return new Binding(State.UNCHANGED, server, server, dimension, worldId, connectionId, false);
        }
        String nextServer = client.getCurrentServerEntry() != null ? client.getCurrentServerEntry().address
            : client.getServer() == null ? "local" : client.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().toString();
        return new Binding(State.CHANGED, server, nextServer, next, nextWorld, nextConnection, nextConnection != connectionId);
    }

    public void apply(Binding binding) {
        if (binding.state() == State.UNAVAILABLE || binding.state() == State.UNSUPPORTED) {
            dimension = null;
            worldId = 0;
        } else if (binding.state() == State.CHANGED) {
            server = binding.server();
            dimension = binding.dimension();
            worldId = binding.worldId();
            connectionId = binding.connectionId();
            session++;
        }
    }

    public String server() { return server; }
    public HunterDimension dimension() { return dimension; }
    public int session() { return session; }

    public enum State { UNAVAILABLE, UNSUPPORTED, UNCHANGED, CHANGED }
    public record Binding(State state, String previousServer, String server, HunterDimension dimension, int worldId, int connectionId, boolean connectionChanged) {}
}
