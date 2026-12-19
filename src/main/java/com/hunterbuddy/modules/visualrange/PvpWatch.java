package com.hunterbuddy.modules.visualrange;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;

public final class PvpWatch {
    private final PvpSettings settings;
    private final PvpAnnouncer announcer;
    private final Set<BlockPos> anchors = ConcurrentHashMap.newKeySet();

    public PvpWatch(PvpSettings settings, PvpAnnouncer announcer) {
        this.settings = settings;
        this.announcer = announcer;
    }

    public void clear() {
        anchors.clear();
    }

    public void onPacket(Packet<?> packet) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            for (Packet<?> inner : bundle.subPackets()) onPacket(inner);
        } else if (packet instanceof ClientboundAddEntityPacket spawn) {
            onSpawn(spawn);
        } else if (packet instanceof ClientboundRemoveEntitiesPacket destroy) {
            onDestroy(destroy);
        } else if (packet instanceof ClientboundBlockUpdatePacket update) {
            onBlockUpdate(update);
        }
    }

    public void forgetVanishedAnchors() {
        anchors.removeIf(position -> !MeteorClient.mc.level.getBlockState(position).is(Blocks.RESPAWN_ANCHOR));
    }

    private void onSpawn(ClientboundAddEntityPacket spawn) {
        if (spawn.getType() != EntityTypes.END_CRYSTAL || !settings.crystalPlace.get()) return;
        announcer.announce(PvpEvent.CRYSTAL_PLACED, new Vec3(spawn.getX(), spawn.getY(), spawn.getZ()));
    }

    private void onDestroy(ClientboundRemoveEntitiesPacket destroy) {
        if (!settings.crystalPop.get() || MeteorClient.mc.level == null) return;
        destroy.getEntityIds().forEach(id -> {
            Entity entity = MeteorClient.mc.level.getEntity(id);
            if (entity instanceof EndCrystal) announcer.announce(PvpEvent.CRYSTAL_POPPED, entity.position());
        });
    }

    private void onBlockUpdate(ClientboundBlockUpdatePacket update) {
        BlockPos position = update.getPos().immutable();
        boolean isAnchor = update.getBlockState().is(Blocks.RESPAWN_ANCHOR);
        if (isAnchor && anchors.add(position)) {
            if (settings.anchorPlace.get()) announcer.announce(PvpEvent.ANCHOR_PLACED, Vec3.atCenterOf(position));
        } else if (!isAnchor && anchors.remove(position) && settings.anchorPop.get()) {
            announcer.announce(PvpEvent.ANCHOR_POPPED, Vec3.atCenterOf(position));
        }
    }
}
