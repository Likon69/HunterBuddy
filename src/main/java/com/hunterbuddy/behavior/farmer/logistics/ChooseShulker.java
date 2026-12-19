package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

public final class ChooseShulker extends Node {
    private final LogisticsContext logistics;
    private final String role;
    private final boolean requireCapacity;

    public ChooseShulker(LogisticsContext logistics, String role) {
        this(logistics, role, true);
    }

    public ChooseShulker(LogisticsContext logistics, String role, boolean requireCapacity) {
        super("choose-shulker-" + role);
        this.requireCapacity = requireCapacity;
        this.logistics = logistics;
        this.role = role;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        ShulkerCycleFacts cycle = logistics.cycle(role);
        if (!cycle.signature().isEmpty() || !cycle.unavailable().isEmpty()) return Success.INSTANCE;
        List<ItemStack> contents = logistics.outputs().inventory().containerContents();
        int reserve = identifyRole(ctx, LogisticsRoles.RESERVE, contents);
        int divers = identifyRole(ctx, LogisticsRoles.MISCELLANEOUS, contents);
        recordReserveStatus(ctx, contents, reserve);
        int selected = selectShulker(contents, reserve, divers);
        if (selected < 0) {
            cycle.noteUnavailable("shulker " + role + " missing or full");
            logistics.facts().noteIncomplete(cycle.unavailable());
            if (role.equals(LogisticsRoles.RESERVE)) logistics.mission().equipment(ctx, "reserve-status", cycle.unavailable());
            logistics.save(ctx, cycle.unavailable());
            return Success.INSTANCE;
        }
        ShulkerSignature signature = ShulkerSignature.of(contents.get(selected), logistics.world());
        if (requireCapacity && !role.equals(LogisticsRoles.RESERVE) && signature.contents().stream()
            .allMatch(stack -> !stack.isEmpty() && stack.getCount() == stack.getMaxStackSize())) {
            cycle.noteUnavailable("shulker " + role + " full");
            logistics.facts().noteIncomplete(cycle.unavailable());
            logistics.save(ctx, cycle.unavailable());
            return Success.INSTANCE;
        }
        if (requireCapacity && !role.equals(LogisticsRoles.RESERVE) && !acceptsPlayer(signature)) {
            cycle.noteUnavailable("shulker " + role + " has no space for the current items");
            logistics.facts().noteIncomplete(cycle.unavailable());
            logistics.save(ctx, cycle.unavailable());
            return Success.INSTANCE;
        }
        if (logistics.layout().freeSlot() < 0) throw new IllegalStateException("no free slot for the identified shulker");
        cycle.identify(signature, selected, () -> logistics.world().countMatching(signature::matches));
        logistics.mission().equipment(ctx, logistics.equipmentName(role), "");
        logistics.forget(role);
        logistics.equipment(role).milestone(ctx, "identified");
        logistics.save(ctx, "shulker identified role=" + role + " source=" + selected);
        return Success.INSTANCE;
    }



    private int identifyRole(TickContext ctx, String name, List<ItemStack> contents) {
        String encoded = logistics.mission().equipment(ctx, "logistics-" + name);
        String slot = logistics.mission().equipment(ctx, "logistics-" + name + "-slot");
        if (!encoded.isEmpty()) {
            ShulkerSignature expected = ShulkerSignature.decode(encoded, logistics.world());
            if (!slot.isEmpty()) {
                int index = Integer.parseInt(slot);
                if (index >= 0 && index < contents.size() && expected.matches(contents.get(index))) return index;
            }
            List<Integer> matches = new ArrayList<>();
            for (int i = 0; i < contents.size(); i++) if (expected.matches(contents.get(i))) matches.add(i);
            if (matches.size() != 1) throw new IllegalStateException("known " + name + " shulker identity is ambiguous");
            return matches.getFirst();
        }
        if (!name.equals(LogisticsRoles.RESERVE)) return -1;
        List<Integer> candidates = new ArrayList<>();
        for (int i = 0; i < contents.size(); i++) {
            if (ShulkerSignature.isShulker(contents.get(i))
                && LogisticsInventory.reserve(ShulkerSignature.of(contents.get(i), logistics.world()))) candidates.add(i);
        }
        if (candidates.size() > 1) throw new IllegalStateException("several reserve shulkers match their contents");
        return candidates.isEmpty() ? -1 : candidates.getFirst();
    }

    private boolean acceptsPlayer(ShulkerSignature signature) {
        List<ItemStack> player = new ArrayList<>(LogisticsInventory.player(logistics.world()));
        player.add(logistics.world().client().player.getOffhandItem());
        for (ItemStack item : player) {
            boolean accepted = role.equals(LogisticsRoles.MATERIAL)
                ? LogisticsInventory.accepted(logistics.profile()).test(item)
                : LogisticsInventory.miscellaneous(logistics.profile()).test(item);
            if (!accepted) continue;
            for (ItemStack destination : signature.contents()) {
                if (destination.isEmpty() || ItemStack.isSameItemSameComponents(item, destination)
                    && destination.getCount() < destination.getMaxStackSize()) return true;
            }
        }
        return false;
    }

    private void recordReserveStatus(TickContext ctx, List<ItemStack> contents, int reserve) {
        if (reserve >= 0) {
            ShulkerSignature signature = ShulkerSignature.of(contents.get(reserve), logistics.world());
            logistics.mission().equipment(ctx, "logistics-reserve", signature.encoded());
            logistics.mission().equipment(ctx, "logistics-reserve-slot", Integer.toString(reserve));
            List<String> missing = LogisticsInventory.missing(logistics.world(), logistics.profile(), signature.contents());
            logistics.mission().equipment(ctx, "reserve-status", missing.isEmpty() ? "ready" : "incomplete");
        }
    }

    private int selectShulker(List<ItemStack> contents, int reserve, int divers) {
        int selected;
        if (role.equals(LogisticsRoles.RESERVE)) selected = reserve;
        else if (role.equals(LogisticsRoles.MISCELLANEOUS)) selected = divers;
        else selected = -1;
        if (role.equals(LogisticsRoles.MATERIAL)) {
            for (int i = 0; i < contents.size(); i++) {
                if (i == reserve || i == divers || !ShulkerSignature.isShulker(contents.get(i))) continue;
                ShulkerSignature signature = ShulkerSignature.of(contents.get(i), logistics.world());
                if (!signature.empty() && LogisticsInventory.pure(signature, logistics.profile())
                    && !LogisticsInventory.full(signature, logistics.profile()) && acceptsPlayer(signature)) {
                    selected = i;
                    break;
                }
            }
        }
        if (selected < 0 && !role.equals(LogisticsRoles.RESERVE)) {
            for (int i = 0; i < contents.size(); i++) {
                if (i != reserve && i != divers && ShulkerSignature.isShulker(contents.get(i))
                    && ShulkerSignature.of(contents.get(i), logistics.world()).empty()) {
                    selected = i;
                    break;
                }
            }
        }
        return selected;
    }

}
