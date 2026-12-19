package com.hunterbuddy.behavior.nodes.world;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.resource.Outputs;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

public final class PlaceBlock extends Action {
    private final Key<BlockPos> posKey;
    private final Predicate<ItemStack> filter;
    private final boolean strict;
    private final boolean againstAir;
    private final boolean box;
    private final WorldReader world;
    private final Outputs outputs;
    private Stage stage;

    public PlaceBlock(Key<BlockPos> posKey, Predicate<ItemStack> filter, boolean strict, WorldReader world, Outputs outputs) {
        this(posKey, filter, strict, world, outputs, false, false);
    }

    private PlaceBlock(Key<BlockPos> posKey, Predicate<ItemStack> filter, boolean strict, WorldReader world, Outputs outputs,
                       boolean againstAir, boolean box) {
        super("place-block");
        this.posKey = Objects.requireNonNull(posKey);
        this.filter = Objects.requireNonNull(filter);
        this.strict = strict;
        this.againstAir = againstAir;
        this.box = box;
        this.world = Objects.requireNonNull(world);
        this.outputs = Objects.requireNonNull(outputs);
        limit(100);
    }

    public static PlaceBlock againstAir(Key<BlockPos> posKey, Predicate<ItemStack> filter, WorldReader world, Outputs outputs) {
        return new PlaceBlock(posKey, filter, false, world, outputs, true, false);
    }

    public static PlaceBlock box(Key<BlockPos> posKey, Predicate<ItemStack> filter, boolean strict, WorldReader world, Outputs outputs) {
        return new PlaceBlock(posKey, filter, strict, world, outputs, false, true);
    }

    public static PlaceBlock boxAgainstAir(Key<BlockPos> posKey, Predicate<ItemStack> filter, WorldReader world, Outputs outputs) {
        return new PlaceBlock(posKey, filter, false, world, outputs, true, true);
    }

    @Override
    protected String target(TickContext ctx) {
        return ctx.bb().get(ctx.owner(), posKey).map(Object::toString).orElse("missing-block");
    }

    @Override
    protected void onActionStart(TickContext ctx) {
        stage = Stage.READY;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        BlockPos pos = ctx.bb().get(ctx.owner(), posKey).orElse(null);
        if (pos == null) return fail(FailureCode.NO_OPTION, "placement position is missing");
        if (!world.inBounds(pos) || !world.loaded(pos)) return fail(FailureCode.UNREACHABLE, "placement outside loaded world");
        if (!world.state(pos).canBeReplaced()) {
            if (stage == Stage.CONFIRMING) return outputs.placement().confirmed(pos) ? Success.INSTANCE : new Running("waiting for server placement confirmation");
            if (filter.test(new ItemStack(world.state(pos).getBlock().asItem()))) return Success.INSTANCE;
            return fail(FailureCode.REFUSED, "placement is occupied by another block");
        }
        NodeResult result = emit(ctx, pos);
        if (result instanceof Success) stage = Stage.CONFIRMING;
        return result instanceof Success ? new Running("waiting for placed block at Pre") : result;
    }

    private NodeResult emit(TickContext ctx, BlockPos pos) {
        if (againstAir) {
            return box ? outputs.placement().placeBoxAgainstAir(ctx, pos, filter) : outputs.placement().placeAgainstAir(ctx, pos, filter);
        }
        return box ? outputs.placement().placeBox(ctx, pos, filter, strict) : outputs.placement().place(ctx, pos, filter, strict);
    }

    private enum Stage {
        READY, CONFIRMING
    }
}
