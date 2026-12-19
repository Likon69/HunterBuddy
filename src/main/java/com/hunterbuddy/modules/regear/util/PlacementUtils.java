package com.hunterbuddy.modules.regear.util;

import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public class PlacementUtils {
    public static final double DEFAULT_REACH = 4.5;

    private static final int LAST_PEARL_SLOT = 44;
    private static final float FULL_TURN = 360.0f;
    private static final float OCTANT = 45.0f;
    private static final float HALF_OCTANT = 22.5f;
    private static final int OCTANTS = 8;
    private static final double HALF_BLOCK = 0.5;
    private static final double AIR_PLACE_DROP = 0.001;
    private static final Item[] RESISTANT_BLOCKS = {
        Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.ENDER_CHEST, Items.RESPAWN_ANCHOR, Items.ENCHANTING_TABLE, Items.ANVIL
    };

    private static Minecraft client() {
        return Minecraft.getInstance();
    }

    public static int grimSequenceId() {
        LocalPlayer player = client().player;
        return player == null ? 0 : player.containerMenu.getStateId() + 2;
    }

    public static void grimPlace(BlockHitResult hit) {
        LocalPlayer player = client().player;
        if (player == null) return;
        ServerboundPlayerActionPacket swap = new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN);
        player.connection.send(swap);
        player.connection.send(new ServerboundUseItemOnPacket(InteractionHand.OFF_HAND, hit, grimSequenceId()));
        player.connection.send(swap);
    }

    public static int grimPlacePredicted(BlockHitResult hit, BlockState state) {
        Minecraft mc = client();
        if (mc.player == null || mc.level == null || mc.gameMode == null) return -1;
        int[] prediction = {-1};
        ServerboundPlayerActionPacket swap = new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN);
        mc.player.connection.send(swap);
        try {
            mc.gameMode.startPrediction(mc.level, sequence -> {
                prediction[0] = sequence;
                mc.level.setBlock(hit.getBlockPos(), state, Block.UPDATE_ALL);
                return new ServerboundUseItemOnPacket(InteractionHand.OFF_HAND, hit, sequence);
            });
        } finally {
            mc.player.connection.send(swap);
        }
        return prediction[0];
    }

    public static boolean placeHit(BlockHitResult hit, InteractionHand hand, boolean swing) {
        Minecraft mc = client();
        if (mc.player == null || mc.gameMode == null) return false;
        if (hit.isInside()) {
            grimPlace(hit);
        } else {
            mc.gameMode.useItemOn(mc.player, hand, hit);
        }
        if (swing) {
            if (hand == InteractionHand.MAIN_HAND) {
                mc.player.swing(hand);
            } else {
                mc.player.connection.send(new ServerboundSwingPacket(hand));
            }
        }
        return true;
    }

    public static Direction getPlaceSide(BlockPos pos) {
        Level world = client().level;
        if (world == null) return null;
        if (!world.getBlockState(pos.below()).canBeReplaced()) return Direction.DOWN;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!world.getBlockState(pos.relative(side)).canBeReplaced()) return side;
        }
        if (!world.getBlockState(pos.above()).canBeReplaced()) return Direction.UP;
        return null;
    }

    public static BlockHitResult resolvePlaceHit(BlockPos pos, double reach) {
        Direction side = getPlaceSide(pos);
        if (side == null) return getAirPlaceHit(pos, reach);
        BlockPos neighbour = pos.relative(side);
        Direction face = side.getOpposite();
        Vec3 point = Vec3.atCenterOf(neighbour).add(face.getStepX() * HALF_BLOCK, face.getStepY() * HALF_BLOCK, face.getStepZ() * HALF_BLOCK);
        return new BlockHitResult(point, face, neighbour, false);
    }

    public static BlockHitResult getAirPlaceHit(BlockPos pos, double reach) {
        Minecraft mc = client();
        if (mc.player == null || mc.level == null) return null;
        return AirPlaceGeometry.nearestFaceHit(pos, mc.player.getEyePosition(), reach);
    }

    public static BlockHitResult getGrimDirectionalHit(BlockPos pos, Direction direction) {
        return new BlockHitResult(Vec3.atCenterOf(pos).subtract(0.0, AIR_PLACE_DROP, 0.0), direction, pos, true);
    }

    public static float[] rotationsForHit(BlockHitResult hit) {
        LocalPlayer player = client().player;
        if (player == null) return new float[]{0.0f, 0.0f};
        return RotationUtils.getRotationsTo(player.getEyePosition(), hit.getLocation());
    }

    public static boolean requestRotationForHit(BlockHitResult hit, boolean syncMovement) {
        float[] angles = rotationsForHit(hit);
        RotationUtils rotations = RotationUtils.getInstance();
        if (syncMovement) {
            rotations.setRotationFull(angles[0], angles[1]);
        } else {
            rotations.setRotationSilent(angles[0], angles[1]);
        }
        return rotations.isAligned();
    }

    public static boolean canPlace(BlockPos pos, boolean strictDirection) {
        Minecraft mc = client();
        if (mc.player == null || mc.level == null) return false;
        BlockState state = mc.level.getBlockState(pos);
        if (!state.canBeReplaced()) return false;
        if (!mc.level.isUnobstructed(Blocks.OBSIDIAN.defaultBlockState(), pos, CollisionContext.empty())) return false;
        for (Entity entity : mc.level.getEntities(null, AABB.unitCubeFromLowerCorner(Vec3.atCenterOf(pos)))) {
            if (entity instanceof LivingEntity && !entity.isSpectator()) return false;
        }
        return !strictDirection || getPlaceSide(pos) != null;
    }

    public static boolean placeAt(BlockPos pos, FindItemResult block, boolean rotate, boolean swing, boolean strictDirection) {
        return placeAt(pos, block, rotate, swing, strictDirection, DEFAULT_REACH);
    }

    public static boolean placeAt(BlockPos pos, FindItemResult block, boolean rotate, boolean swing, boolean strictDirection, double reach) {
        if (!block.found() || !canPlace(pos, strictDirection)) return false;
        BlockHitResult hit = resolvePlaceHit(pos, reach);
        if (hit == null) return false;
        if (rotate) {
            requestRotationForHit(hit, false);
        }
        InteractionHand hand = block.getHand();
        if (hand == null) {
            if (!InvUtils.swap(block.slot(), false)) return false;
            hand = InteractionHand.MAIN_HAND;
        }
        return placeHit(hit, hand, swing);
    }

    public static FindItemResult findResistantBlock() {
        for (Item item : RESISTANT_BLOCKS) {
            FindItemResult result = InvUtils.findInHotbar(item);
            if (result.found()) return result;
        }
        return new FindItemResult(-1, 0);
    }

    public static boolean placeBlock(BlockPos pos, boolean rotate, boolean swing, boolean strictDirection) {
        FindItemResult block = findResistantBlock();
        return block.found() && placeAt(pos, block, rotate, swing, strictDirection);
    }

    public static boolean placeBlock(BlockPos pos, FindItemResult block, boolean rotate, boolean swing, boolean strictDirection) {
        return placeAt(pos, block, rotate, swing, strictDirection);
    }

    public static BlockPos getDirectionalPlacement(float yaw, BlockPos basePos) {
        float angle = ((yaw % FULL_TURN) + FULL_TURN) % FULL_TURN;
        int octant = (int) ((angle + HALF_OCTANT) / OCTANT) % OCTANTS;
        return switch (octant) {
            case 1 -> basePos.south().west();
            case 2 -> basePos.west();
            case 3 -> basePos.north().west();
            case 4 -> basePos.north();
            case 5 -> basePos.north().east();
            case 6 -> basePos.east();
            case 7 -> basePos.south().east();
            default -> basePos.south();
        };
    }

    public static boolean isPhasing() {
        return PhaseChecks.isInsideBlocks();
    }

    public static boolean isPhased() {
        return isPhasing();
    }

    public static boolean isDoublePhased() {
        return PhaseChecks.isFeetAndHeadBlocked();
    }

    public static int getEnderPearlSlot() {
        LocalPlayer player = client().player;
        if (player == null) return -1;
        for (int slot = 0; slot <= LAST_PEARL_SLOT; slot++) {
            if (player.inventoryMenu.getSlot(slot).getItem().is(Items.ENDER_PEARL)) return slot;
        }
        return -1;
    }

    public static void clickSlot(int slot, ContainerInput type) {
        Minecraft mc = client();
        if (mc.gameMode == null || mc.player == null) return;
        mc.gameMode.handleContainerInput(0, slot, 0, type, mc.player);
    }
}
