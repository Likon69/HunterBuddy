package com.hunterbuddy.modules.scaffold;

import com.hunterbuddy.util.HandSwing;
import com.hunterbuddy.modules.regear.util.PlacementUtils;
import meteordevelopment.meteorclient.mixininterface.IMultiPlayerGameMode;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

final class ScaffoldPlacement {
    private final ScaffoldSettings settings;
    private final PlacedBlocks placed;
    private final PlaceDelay delay;
    private boolean sent;
    private final ScaffoldPrediction prediction = new ScaffoldPrediction();
    private final ScaffoldRotation rotation = new ScaffoldRotation();

    ScaffoldPlacement(ScaffoldSettings settings, PlacedBlocks placed, PlaceDelay delay) {
        this.settings = settings;
        this.placed = placed;
        this.delay = delay;
    }

    void reconcile() { prediction.reconcile(); }

    void reset() { cancel(); prediction.clear(); }

    void cancel() {
        rotation.reset();
    }

    void pre() {
        rotation.pre();
    }

    void post() {
        rotation.post();
    }

    void movementSent(ServerboundMovePlayerPacket packet) {
        rotation.sent(packet);
    }

    boolean place(PlacementTarget target, FindItemResult block, Runnable onPlaced) {
        if (!block.found() || !block.isOffhand() && !block.isMainHand() && !settings.autoSwitch.get()) return false;
        if (target.hit().isInside()) {
            if (!placeNow(target, block)) return false;
            if (onPlaced != null) onPlaced.run();
            return true;
        }
        return rotation.schedule(target.hit().getLocation(), settings.rotate.get(), settings.postRotate.get(), () -> {
            if (placeNow(target, block) && onPlaced != null) onPlaced.run();
        });
    }

    private boolean placeNow(PlacementTarget target, FindItemResult block) {
        sent = false;
        Minecraft mc = Minecraft.getInstance();
        if (!block.found() || mc.player == null || mc.level == null || mc.gameMode == null || mc.getConnection() == null) return false;
        if (!SupportHit.usable(target.position())) return false;
        BlockHitResult hit = target.hit();
        if (hit.isInside() && (!settings.airPlace.get() || block.isOffhand())) return false;
        if (!SupportHit.visible(hit, mc.player.getEyePosition(), SupportHit.reach(settings))) return false;
        ItemStack stack = block.isOffhand() ? mc.player.getOffhandItem() : mc.player.getInventory().getItem(block.slot());
        if (!(stack.getItem() instanceof BlockItem item) || !BlockUtils.canPlaceBlock(target.position(), true, item.getBlock())) return false;
        if (!settings.rotate.get()) {
            BlockHitResult aimed = mc.level.clip(new ClipContext(mc.player.getEyePosition(),
                mc.player.getEyePosition().add(mc.player.getViewVector(1).scale(SupportHit.reach(settings))),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            if (!hit.isInside()) {
                if (aimed.getType() != HitResult.Type.BLOCK || !aimed.getBlockPos().equals(hit.getBlockPos()) || aimed.getDirection() != hit.getDirection()) return false;
                hit = aimed;
            }
        }
        BlockHitResult click = hit;
        ScaffoldHand.run(block, settings.autoSwitch.get(), () -> send(click, block.isOffhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, item.getBlock().defaultBlockState()));
        if (sent) {
            placed.add(target.position());
            delay.reset();
        }
        return sent;
    }

    private void send(BlockHitResult hit, InteractionHand hand, BlockState state) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ((IMultiPlayerGameMode) mc.gameMode).meteor$syncSelected();
        Input input = player.input.keyPresses;
        boolean sneak = !hit.isInside() && BlockUtils.isClickable(mc.level.getBlockState(hit.getBlockPos()).getBlock()) && !input.shift();
        try {
            if (sneak) player.connection.send(new ServerboundPlayerInputPacket(new Input(
                input.forward(), input.backward(), input.left(), input.right(), input.jump(), true, input.sprint())));
            if (hit.isInside()) prediction.sent(mc.level, PlacementUtils.grimPlacePredicted(hit, state));
            else mc.gameMode.startPrediction(mc.level, sequence -> new ServerboundUseItemOnPacket(hand, hit, sequence));
            sent = true;
            HandSwing.interact(player, hand);
        } finally {
            if (sneak) player.connection.send(new ServerboundPlayerInputPacket(input));
        }
    }

}
