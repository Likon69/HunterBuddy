package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;

public final class BlackboardEquipmentJournal implements EquipmentJournal {
    private final String prefix;
    private final String owner;
    private final Key<String> milestone;

    public BlackboardEquipmentJournal(String prefix, String owner) {
        this.prefix = prefix;
        this.owner = owner;
        milestone = new Key<>(prefix + "-milestone", String.class, Scope.WORLD, true);
    }

    @Override
    public void milestone(TickContext ctx, String label) {
        milestone(ctx, owner(ctx), label);
    }

    @Override
    public void milestone(TickContext ctx, String owner, String label) {
        String target = this.owner == null ? owner : this.owner;
        ctx.bb().set(target, milestone, label);
        ctx.checkpoint(target);
    }

    @Override
    public String equipment(TickContext ctx, String name) {
        return ctx.bb().get(owner(ctx), equipmentKey(name)).orElse("");
    }

    @Override
    public void equipment(TickContext ctx, String name, String state) {
        equipment(ctx, owner(ctx), name, state);
    }

    public void equipment(TickContext ctx, String owner, String name, String state) {
        ctx.bb().set(this.owner == null ? owner : this.owner, equipmentKey(name), state);
    }

    private String owner(TickContext ctx) {
        return owner == null ? ctx.owner() : owner;
    }

    private Key<String> equipmentKey(String name) {
        return new Key<>(prefix + "-equipment-" + name, String.class, Scope.WORLD, true);
    }
}
