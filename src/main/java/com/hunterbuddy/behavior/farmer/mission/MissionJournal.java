package com.hunterbuddy.behavior.farmer.mission;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.BlackboardEquipmentJournal;
import com.hunterbuddy.behavior.mc.inventory.EquipmentJournal;
import java.util.ArrayList;
import java.util.List;

public final class MissionJournal implements EquipmentJournal {
    private static final Key<Integer> STEP = new Key<>("farmer-step", Integer.class, Scope.WORLD, true);
    private final String owner;
    private final BlackboardEquipmentJournal equipmentJournal;
    private final List<Key<Long>> delivered;
    private final List<Key<Long>> carried;
    private final List<Key<Long>> inProgress;

    public MissionJournal(int maxSteps) {
        this(maxSteps, null);
    }

    public MissionJournal(int maxSteps, String owner) {
        this.owner = owner;
        equipmentJournal = new BlackboardEquipmentJournal("farmer", owner);
        delivered = perStep(maxSteps, "farmer-delivered-");
        carried = perStep(maxSteps, "farmer-carried-");
        inProgress = perStep(maxSteps, "farmer-in-progress-");
    }

    public String owner(TickContext ctx) {
        return owner == null ? ctx.owner() : owner;
    }

    private static List<Key<Long>> perStep(int maxSteps, String prefix) {
        List<Key<Long>> keys = new ArrayList<>(maxSteps);
        for (int i = 0; i < maxSteps; i++) keys.add(new Key<>(prefix + i, Long.class, Scope.WORLD, true));
        return List.copyOf(keys);
    }

    public int currentStep(TickContext ctx) {
        return currentStep(ctx, owner(ctx));
    }

    public int currentStep(TickContext ctx, String owner) {
        return ctx.bb().get(owner == null ? owner(ctx) : owner, STEP).orElse(0);
    }

    public void currentStep(TickContext ctx, int stepIndex) {
        ctx.bb().set(owner(ctx), STEP, stepIndex);
    }

    public long delivered(TickContext ctx, int stepIndex) {
        return ctx.bb().get(owner(ctx), delivered.get(stepIndex)).orElse(0L);
    }

    public void delivered(TickContext ctx, int stepIndex, long value) {
        ctx.bb().set(owner(ctx), delivered.get(stepIndex), value);
    }

    public long carried(TickContext ctx, int stepIndex) {
        return ctx.bb().get(owner(ctx), carried.get(stepIndex)).orElse(0L);
    }

    public void carried(TickContext ctx, int stepIndex, long value) {
        ctx.bb().set(owner(ctx), carried.get(stepIndex), value);
    }

    public long inProgress(TickContext ctx, int stepIndex) {
        return ctx.bb().get(owner(ctx), inProgress.get(stepIndex)).orElse(0L);
    }

    public void inProgress(TickContext ctx, int stepIndex, long value) {
        ctx.bb().set(owner(ctx), inProgress.get(stepIndex), value);
    }

    @Override
    public void milestone(TickContext ctx, String label) {
        equipmentJournal.milestone(ctx, label);
    }

    @Override
    public void milestone(TickContext ctx, String owner, String label) {
        equipmentJournal.milestone(ctx, owner, label);
    }

    @Override
    public void equipment(TickContext ctx, String name, String state) {
        equipmentJournal.equipment(ctx, name, state);
    }

    public void equipment(TickContext ctx, String owner, String name, String state) {
        equipmentJournal.equipment(ctx, owner, name, state);
    }

    @Override
    public String equipment(TickContext ctx, String name) {
        return equipmentJournal.equipment(ctx, name);
    }

    public static void clear(TickContext ctx, String owner) {
        ctx.bb().durable(owner).keySet().stream().filter(key -> key.name().startsWith("farmer-"))
            .toList().forEach(key -> ctx.bb().remove(owner, key));
    }
}
