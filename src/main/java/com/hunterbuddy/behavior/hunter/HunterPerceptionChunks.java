package com.hunterbuddy.behavior.hunter;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;

final class HunterPerceptionChunks {
    private static boolean subscribed;

    static void install() {
        if (subscribed) return;
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> HunterPerceptionLog.chunk(
            HunterPerceptionEvent.Kind.CHUNK_IN, HunterDimension.from(world.getRegistryKey().getValue().toString()), chunk.getPos().x, chunk.getPos().z));
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> HunterPerceptionLog.chunk(
            HunterPerceptionEvent.Kind.CHUNK_OUT, HunterDimension.from(world.getRegistryKey().getValue().toString()), chunk.getPos().x, chunk.getPos().z));
        subscribed = true;
    }

    private HunterPerceptionChunks() {}
}
