package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

public final class HunterWorldSession {
    private final Minecraft client;
    private String server = "";
    private HunterDimension dimension;
    private int worldId;
    private int connectionId;
    private int session;
    private final HunterArrivals arrivals = new HunterArrivals();

    public HunterWorldSession(Minecraft client) { this.client = client; }

    public Binding bind() {
        if (client.level == null || client.player == null || client.getConnection() == null) {
            return new Binding(State.UNAVAILABLE, server, server, null, 0, connectionId, false);
        }
        HunterDimension next = HunterDimension.from(client.level.dimension().identifier().toString());
        if (next == null) return new Binding(State.UNSUPPORTED, server, server, null, 0, connectionId, false);
        int nextWorld = System.identityHashCode(client.level);
        int nextConnection = System.identityHashCode(client.getConnection().getConnection());
        if (nextWorld == worldId && nextConnection == connectionId) {
            return new Binding(State.UNCHANGED, server, server, dimension, worldId, connectionId, false);
        }
        return new Binding(State.CHANGED, server, serverOf(client), next, nextWorld, nextConnection, nextConnection != connectionId);
    }

    public static String serverOf(Minecraft client) {
        return client.getCurrentServer() != null ? client.getCurrentServer().ip
            : client.getSingleplayerServer() == null ? "local" : client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toString();
    }

    public void apply(Binding binding) {
        if (binding.state() == State.UNAVAILABLE || binding.state() == State.UNSUPPORTED) {
            dimension = null;
            worldId = 0;
        } else if (binding.state() == State.CHANGED) {
            noteArrival(binding);
            server = binding.server();
            dimension = binding.dimension();
            worldId = binding.worldId();
            connectionId = binding.connectionId();
            session++;
        }
    }

    private void noteArrival(Binding binding) {
        if (client.player != null) arrivals.note(binding.dimension(), binding.connectionChanged(), client.player.getX(), client.player.getZ());
    }

    public void ignoreArrivalsWhile(BooleanSupplier crossing) { arrivals.ignoreWhile(crossing); }

    public Landing arrival() { return arrivals.arrival(); }
    public String server() { return server; }
    public HunterDimension dimension() { return dimension; }
    public int session() { return session; }

    public record Landing(HunterDimension dimension, double x, double z) {}
    public enum State { UNAVAILABLE, UNSUPPORTED, UNCHANGED, CHANGED }
    public record Binding(State state, String previousServer, String server, HunterDimension dimension, int worldId, int connectionId, boolean connectionChanged) {}
}
