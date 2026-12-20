package com.hunterbuddy.modules;

import com.hunterbuddy.util.HandSwing;
import baritone.api.BaritoneAPI;
import baritone.api.pathing.goals.GoalBlock;
import com.hunterbuddy.HunterBuddyAddon;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auto-portal builder: places the 10 obsidian frame blocks in front of the
 * player, lights the portal with flint-and-steel, and (optionally) uses
 * Baritone to path the player into the portal center.
 *
 * <p>Frame placement logic + SWAP_ITEM_WITH_OFFHAND placement trick is from
 * meteor-stashhunting-addon's {@code AutoPortal}. The Baritone teleport
 * is the HunterBuddy extension.
 */
public class AutoPortal extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final List<BlockPos> waitingForBreak = new ArrayList<>();

    private final Setting<Integer> placeDelay = sgGeneral.add(new IntSetting.Builder()
        .name("place-delay")
        .description("Ticks between each obsidian placement.")
        .defaultValue(1)
        .sliderRange(1, 20)
        .build()
    );

    private final Setting<Integer> blocksPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("blocks-per-tick")
        .description("How many blocks to place each tick.")
        .defaultValue(1)
        .sliderRange(1, 5)
        .build()
    );

    private final Setting<Boolean> render = sgGeneral.add(new BoolSetting.Builder()
        .name("render")
        .description("Renders the portal frame as it's being placed.")
        .defaultValue(true)
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgGeneral.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the box is rendered.")
        .defaultValue(ShapeMode.Both)
        .build()
    );

    private final Setting<SettingColor> sideColor = sgGeneral.add(new ColorSetting.Builder()
        .name("side-color")
        .defaultValue(new SettingColor(100, 100, 255, 10))
        .build()
    );

    private final Setting<SettingColor> lineColor = sgGeneral.add(new ColorSetting.Builder()
        .name("line-color")
        .defaultValue(new SettingColor(100, 100, 255, 255))
        .build()
    );

    private final Setting<Boolean> interiorPreview = sgGeneral.add(new BoolSetting.Builder()
        .name("interior-preview")
        .description("Outlines the opening the portal will fill while the frame is still going up, so you can see where it lands before it exists.")
        .defaultValue(true)
        .visible(render::get)
        .build()
    );

    private final Setting<Boolean> highlightLitPortal = sgGeneral.add(new BoolSetting.Builder()
        .name("highlight-lit-portal")
        .description("Highlights the portal you lit (only yours) for render-duration seconds.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> renderDuration = sgGeneral.add(new IntSetting.Builder()
        .name("render-duration")
        .description("Seconds the lit-portal highlight stays visible after activation.")
        .defaultValue(20)
        .min(5)
        .max(60)
        .sliderRange(5, 60)
        .build()
    );

    private final Setting<SettingColor> portalSideColor = sgGeneral.add(new ColorSetting.Builder()
        .name("portal-side-color")
        .description("Fill color of the lit-portal highlight.")
        .defaultValue(new SettingColor(170, 0, 255, 80))
        .build()
    );

    private final Setting<SettingColor> portalLineColor = sgGeneral.add(new ColorSetting.Builder()
        .name("portal-line-color")
        .description("Outline color of the lit-portal highlight.")
        .defaultValue(new SettingColor(170, 0, 255, 255))
        .build()
    );

    private final Setting<Boolean> baritonePath = sgGeneral.add(new BoolSetting.Builder()
        .name("baritone-path-to-portal")
        .description("After lighting, use Baritone to pathfind the player into the portal center.")
        .defaultValue(true)
        .build()
    );

    private final List<BlockPos> portalBlocks = new ArrayList<>();
    private int delay = 0;
    private int index = 0;

    // Direction perpendicular to the player's facing at onActivate.
    // Stored so the lit-portal highlight renders the interior in the correct orientation
    // (interior width is along `right`, interior height is always +Y).
    private Direction portalRight;

    // Tracks the portals I lit: anchor (interior lower-left corner BlockPos) -> LitPortal.
    // Stores the right-direction so render works regardless of the player's facing at activation.
    // Only portals activated by THIS AutoPortal instance are stored, so no scan-all-portals logic.
    private record LitPortal(Direction right, long expiresAtMs) {}
    private final LinkedHashMap<BlockPos, LitPortal> litPortalAnchors = new LinkedHashMap<>();

    // Phase machine: BUILDING places blocks, WAITING lets the server activate
    // the portal (server needs ~2-3 ticks after the fire packet before the
    // portal block is active), DONE has either set Baritone or finished.
    // Previously the lighting packet and the Baritone goal were sent in the
    // same tick, so Baritone started pathing into an inactive portal and the
    // player could bounce off the frame.
    private enum Phase { BUILDING, WAITING, DONE }
    private Phase phase = Phase.BUILDING;
    private int waitTicksRemaining = 0;

    /** How long the lit-portal highlight spends fading out at the end of its life. */
    private static final float HIGHLIGHT_FADE_MS = 2000.0F;

    public AutoPortal() {
        super(HunterBuddyAddon.HUNT_CATEGORY, "auto-portal",
            "Builds a nether portal frame, lights it, and (optionally) paths the player into it via Baritone.");
    }

    @Override
    public void onActivate() {
        phase = Phase.BUILDING;
        waitTicksRemaining = 0;
        int obsidianCount = 0;
        boolean hasFlintAndSteel = false;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).getItem() == Items.OBSIDIAN) {
                obsidianCount += mc.player.getInventory().getItem(i).getCount();
            }
            if (mc.player.getInventory().getItem(i).getItem() == Items.FLINT_AND_STEEL) {
                hasFlintAndSteel = true;
            }
        }

        if (obsidianCount < 10) {
            error("Not enough obsidian in the hotbar (need 10).");
            toggle();
            return;
        }
        if (!hasFlintAndSteel) {
            error("No flint and steel in the hotbar.");
            toggle();
            return;
        }
        portalBlocks.clear();
        index = 0;
        delay = 0;

        Direction forward = mc.player.getDirection();
        Direction right = forward.getClockWise();
        BlockPos standingPos = mc.player.blockPosition();
        BlockPos blockBelow = standingPos.below();
        double blockHeight = mc.level.getBlockState(blockBelow).getCollisionShape(mc.level, blockBelow).max(Direction.Axis.Y);
        if (blockHeight < 1.0) {
            standingPos = standingPos.above();
        }
        BlockPos base = standingPos
            .relative(forward, 2)
            .relative(right, -1);
        this.portalRight = right;

        List<BlockPos> checkPositions = List.of(
            base.relative(right, 1), base.relative(right, 2),
            base.relative(right, 0).above(1), base.relative(right, 0).above(2), base.relative(right, 0).above(3),
            base.relative(right, 3).above(1), base.relative(right, 3).above(2), base.relative(right, 3).above(3),
            base.relative(right, 1).above(4), base.relative(right, 2).above(4)
        );

        // Interior air blocks (2 wide x 3 tall) that the portal fills and the player walks through.
        // These must be clear too, otherwise the frame ends up buried in a wall and the portal can't light.
        List<BlockPos> interiorPositions = List.of(
            base.relative(right, 1).above(1), base.relative(right, 1).above(2), base.relative(right, 1).above(3),
            base.relative(right, 2).above(1), base.relative(right, 2).above(2), base.relative(right, 2).above(3)
        );

        // Refuse to build (and refuse to render) when anything blocks the frame or the interior.
        // A frame slot that is already obsidian is NOT an obstruction (building skips it / lets us
        // resume a partial frame); a non-obsidian solid block is. The interior must be fully clear.
        // Previously this only pre-filled portalBlocks and set index = size, but onTick's
        // "retry if frame incomplete" branch reset index to 0 and force-built through the wall.
        boolean obstructed = checkPositions.stream().anyMatch(pos ->
                !mc.level.getBlockState(pos).canBeReplaced() && !mc.level.getBlockState(pos).is(Blocks.OBSIDIAN))
            || interiorPositions.stream().anyMatch(pos -> !mc.level.getBlockState(pos).canBeReplaced());
        if (obstructed) {
            error("Portal area obstructed. Move and try again.");
            toggle();
            return;
        }

        int obsidianCheck = 0;
        for (BlockPos checkPos : checkPositions) {
            if (mc.level.getBlockState(checkPos).getBlock().asItem() == Items.OBSIDIAN) {
                obsidianCheck++;
            }
        }

        if (obsidianCheck >= checkPositions.size()) {
            error("A portal already exists here!");
            toggle();
            return;
        }

        portalBlocks.add(base.relative(right, 1));
        portalBlocks.add(base.relative(right, 2));

        for (int i = 1; i <= 3; i++) {
            portalBlocks.add(base.relative(right, 0).above(i));
        }

        for (int i = 1; i <= 3; i++) {
            portalBlocks.add(base.relative(right, 3).above(i));
        }

        portalBlocks.add(base.relative(right, 1).above(4));
        portalBlocks.add(base.relative(right, 2).above(4));

        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).getItem() == Items.OBSIDIAN) {
                ((com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor)mc.player.getInventory()).setSelectedSlot(i);
                break;
            }
        }
    }

    @Override
    public void onDeactivate() {
        portalBlocks.clear();
        index = 0;
        delay = 0;
        litPortalAnchors.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        if (phase == Phase.WAITING) {
            waitTicksRemaining--;
            if (waitTicksRemaining <= 0) {
                if (!isPortalLit()) {
                    info("Portal activation was not confirmed. Checking the frame and retrying.");
                    phase = Phase.BUILDING;
                    index = 0;
                    delay = 0;
                    return;
                }

                // Register this portal as "lit by me" so onRender can highlight it.
                // NOTE: only toggle() if there is nothing to keep alive onRender for.
                // Otherwise onDeactivate() would clear litPortalAnchors immediately.
                if (highlightLitPortal.get() && portalBlocks.size() >= 10 && portalRight != null) {
                    BlockPos anchor = portalBlocks.get(0).above();
                    long expiry = System.currentTimeMillis() + renderDuration.get() * 1000L;
                    litPortalAnchors.put(anchor, new LitPortal(portalRight, expiry));
                }

                if (baritonePath.get() && portalBlocks.size() >= 10) {
                    BlockPos portalCenter = portalBlocks.get(0).above();
                    try {
                        BaritoneAPI.getProvider().getPrimaryBaritone()
                            .getCustomGoalProcess().setGoalAndPath(new GoalBlock(portalCenter));
                        info("Portal activated. Baritone pathing into portal.");
                    } catch (Throwable t) {
                        info("Portal activated. Baritone pathing failed: " + t.getMessage());
                    }
                } else {
                    info("Portal activated. AutoPortal disabled.");
                }
                phase = Phase.DONE;
                if (!highlightLitPortal.get() || litPortalAnchors.isEmpty()) {
                    toggle();
                }
            }
            return;
        }

        if (phase == Phase.DONE) {
            // Keep cleaning expired entries; auto-disable once all highlights have expired.
            long now = System.currentTimeMillis();
            Iterator<Map.Entry<BlockPos, LitPortal>> it = litPortalAnchors.entrySet().iterator();
            while (it.hasNext()) {
                if (it.next().getValue().expiresAtMs() <= now) it.remove();
            }
            if (litPortalAnchors.isEmpty()) {
                toggle();
            }
            return;
        }

        if (index >= portalBlocks.size()) {
            if (!isFrameComplete()) {
                index = 0;
                delay = 0;
            } else {
                lightPortal();
                return;
            }
        }

        if (!selectHotbarItem(Items.OBSIDIAN)) return;

        delay++;
        if (delay < placeDelay.get()) return;
        for (int i = 0; i < blocksPerTick.get() && index < portalBlocks.size(); i++) {
            BlockPos pos = portalBlocks.get(index);
            if (mc.level.getBlockState(pos).is(Blocks.OBSIDIAN)) {
                waitingForBreak.remove(pos);
                index++;
                continue;
            }

            if (!mc.level.getBlockState(pos).canBeReplaced()) {
                if (!waitingForBreak.contains(pos)) {
                    if (mc.gameMode != null) {
                        mc.gameMode.startDestroyBlock(pos, Direction.UP);
                        HandSwing.attack(mc.player, InteractionHand.MAIN_HAND);
                        waitingForBreak.add(pos);
                    }
                }
                return;
            }

            waitingForBreak.remove(pos);

            BlockHitResult bhr = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);

            mc.player.connection.send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            mc.player.connection.send(new ServerboundUseItemOnPacket(
                InteractionHand.OFF_HAND, bhr, mc.player.containerMenu.getStateId() + 2));
            mc.player.connection.send(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            HandSwing.interact(mc.player, InteractionHand.MAIN_HAND);
            index++;
        }
        delay = 0;

        if (index >= portalBlocks.size()) {
            if (!isFrameComplete()) {
                index = 0;
                delay = 0;
                return;
            }

            lightPortal();
        }
    }

    private boolean isFrameComplete() {
        return portalBlocks.size() == 10
            && portalBlocks.stream().allMatch(pos -> mc.level.getBlockState(pos).is(Blocks.OBSIDIAN));
    }

    private boolean isPortalLit() {
        if (portalBlocks.size() != 10) return false;

        BlockPos leftInterior = portalBlocks.get(0).above();
        BlockPos rightInterior = portalBlocks.get(1).above();
        for (int y = 0; y < 3; y++) {
            if (!mc.level.getBlockState(leftInterior.above(y)).is(Blocks.NETHER_PORTAL)
                || !mc.level.getBlockState(rightInterior.above(y)).is(Blocks.NETHER_PORTAL)) {
                return false;
            }
        }

        return true;
    }

    private void lightPortal() {
        if (!selectHotbarItem(Items.FLINT_AND_STEEL)) {
            error("No flint and steel in hotbar.");
            toggle();
            return;
        }

        BlockPos firePos = portalBlocks.get(0).above();
        BlockHitResult fireHit = new BlockHitResult(Vec3.atCenterOf(firePos), Direction.UP, firePos, false);

        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, fireHit);
        HandSwing.interact(mc.player, InteractionHand.MAIN_HAND);

        // The server needs a few ticks to activate the portal block after the
        // fire interaction, so do not hand control to Baritone immediately.
        phase = Phase.WAITING;
        waitTicksRemaining = 10;
        delay = 0;
    }

    private boolean selectHotbarItem(net.minecraft.world.item.Item item) {
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(item)) {
                ((com.hunterbuddy.modules.mixin.accessors.PlayerInventoryAccessor) mc.player.getInventory()).setSelectedSlot(i);
                return true;
            }
        }

        return false;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (render.get()) renderFrame(event);
        if (highlightLitPortal.get()) renderLitPortals(event);
    }

    /**
     * The frame under construction, in three weights.
     *
     * <p>One look answers three questions instead of one. The blocks already down
     * keep a thin outline, so the shape of the portal reads from the very first
     * one rather than appearing all at once at the end. What is still missing
     * stays solid. And the one going down next is drawn full size at full
     * strength while the ones behind it shrink and fade, so the order the module
     * works in is visible instead of being guessed from boxes disappearing.
     */
    private void renderFrame(Render3DEvent event) {
        if (portalBlocks.isEmpty()) return;

        // Before the frame, so the frame draws over it.
        if (interiorPreview.get() && phase == Phase.BUILDING && portalRight != null) {
            event.renderer
                .box(
                    interiorBox(portalBlocks.get(0).above(), portalRight),
                    fade(portalSideColor.get(), 0.3F),
                    fade(portalLineColor.get(), 0.4F),
                    ShapeMode.Both,
                    0
                );
        }

        for (int i = 0; i < index && i < portalBlocks.size(); i++) {
            event.renderer.box(portalBlocks.get(i), fade(sideColor.get(), 0.0F), fade(lineColor.get(), 0.3F), ShapeMode.Lines, 0);
        }

        for (int i = index; i < portalBlocks.size(); i++) {
            BlockPos pos = portalBlocks.get(i);
            boolean next = i == index;
            int rank = Math.min(i - index, 4);
            float dim = next ? 1.0F : 0.85F - 0.15F * rank;
            double inset = next ? 0.0 : 0.1 + 0.02 * rank;

            event.renderer
                .box(
                    new AABB(
                        pos.getX() + inset,
                        pos.getY() + inset,
                        pos.getZ() + inset,
                        pos.getX() + 1.0 - inset,
                        pos.getY() + 1.0 - inset,
                        pos.getZ() + 1.0 - inset
                    ),
                    fade(sideColor.get(), dim),
                    fade(lineColor.get(), dim),
                    shapeMode.get(),
                    0
                );
        }
    }

    /** Portals I lit, as one opening rather than six stacked cubes, fading out at the end. */
    private void renderLitPortals(Render3DEvent event) {
        if (litPortalAnchors.isEmpty()) return;

        long now = System.currentTimeMillis();
        Iterator<Map.Entry<BlockPos, LitPortal>> it = litPortalAnchors.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<BlockPos, LitPortal> e = it.next();
            long left = e.getValue().expiresAtMs() - now;
            if (left <= 0L) {
                it.remove();
                continue;
            }

            // Fades over its last two seconds instead of blinking out.
            float factor = left >= HIGHLIGHT_FADE_MS ? 1.0F : (float)left / HIGHLIGHT_FADE_MS;
            event.renderer
                .box(
                    interiorBox(e.getKey(), e.getValue().right()),
                    fade(portalSideColor.get(), factor),
                    fade(portalLineColor.get(), factor),
                    ShapeMode.Both,
                    0
                );
        }
    }

    /** The opening as a single box: 2 wide along {@code right}, 3 tall, from the anchor up. */
    private AABB interiorBox(BlockPos anchor, Direction right) {
        BlockPos far = anchor.relative(right, 1).above(2);

        return new AABB(
            Math.min(anchor.getX(), far.getX()),
            anchor.getY(),
            Math.min(anchor.getZ(), far.getZ()),
            Math.max(anchor.getX(), far.getX()) + 1.0,
            far.getY() + 1.0,
            Math.max(anchor.getZ(), far.getZ()) + 1.0
        );
    }

    /** The configured colour at a fraction of its own alpha, so the menu still rules. */
    private Color fade(SettingColor base, float factor) {
        return new Color(base.r, base.g, base.b, Mth.clamp(Math.round(base.a * factor), 0, 255));
    }
}
