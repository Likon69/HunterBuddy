package com.hunterbuddy.behavior.farmer.base;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsFacts;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsRoles;
import com.hunterbuddy.behavior.farmer.logistics.ShulkerCycleFacts;
import com.hunterbuddy.behavior.farmer.logistics.TransferFacts;
import com.hunterbuddy.behavior.farmer.logistics.TransferPurposes;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsInventory;
import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import com.hunterbuddy.behavior.mc.inventory.TemporaryEquipment;

public final class BaseTransferReceipt {
    private final BaseVisitContext visit;
    private final BlockPos position;
    private final String purpose;

    public BaseTransferReceipt(BaseVisitContext visit, BlockPos position, String purpose) {
        this.visit = visit;
        this.position = position;
        this.purpose = purpose;
    }

    public void before(TickContext ctx, InventoryTransaction transaction) {
        BaseTransferFacts facts = visit.facts().transfer();
        TransferFacts receipt = facts.receipt();
        InventoryBridge inventory = visit.logistics().outputs().inventory();
        if (receipt.pending() || !inventory.at(position)) {
            throw new IllegalStateException("base transfer already pending");
        }
        receipt.beginBaseTransfer(inventory, visit.logistics().world(), transaction, purpose);
        facts.recordDestination(LogisticsFacts.coordinates(position), () -> inventory.containerContents().size(),
            () -> visit.logistics().mission().delivered(ctx, visit.facts().step()));
        visit.save(ctx, "intent " + purpose + " to " + position.toShortString());
    }

    public static void accept(TickContext ctx, BaseVisitContext visit) {
        BaseTransferFacts facts = visit.facts().transfer();
        TransferFacts receipt = facts.receipt();
        InventoryBridge inventory = visit.logistics().outputs().inventory();
        if (!receipt.pending() || !inventory.at(visit.position(facts.position()))) {
            throw new IllegalStateException("confirmation without intent or matching chest");
        }
        List<ItemStack> beforePlayer = LogisticsInventory.decode(receipt.player(), 36, visit.logistics().world());
        List<ItemStack> before = LogisticsInventory.decode(receipt.contents(), facts.size(), visit.logistics().world());
        List<ItemStack> after = inventory.containerContents();
        ItemStack expected = LogisticsInventory.decode(receipt.stack(), 1, visit.logistics().world()).getFirst();
        if (!LogisticsInventory.authorizedTransfer(beforePlayer, before, LogisticsInventory.player(visit.logistics().world()),
            after, expected, receipt.deposit())) {
            throw new OperationFailure(FailureCode.MISSION_STOP, "ambiguous transfer " + receipt.purpose() + ": exact conservation cannot be confirmed");
        }
        if (receipt.purpose().equals(TransferPurposes.DELIVER)) validateDelivery(ctx, visit, facts, expected);
        if (receipt.purpose().startsWith(TransferPurposes.TAKE_PREFIX)) {
            if (receipt.deposit() || !visit.facts().cargo().isEmpty()) {
                throw new OperationFailure(FailureCode.MISSION_STOP, "ambiguous base cargo transfer");
            }
            visit.facts().noteTakenCargo(receipt, () -> count(beforePlayer, expected));
        }
        if (receipt.purpose().equals(TransferPurposes.RETURN_RESERVE)) {
            visit.facts().noteReserveReturned(receipt.stack());
            visit.logistics().mission().equipment(ctx, "logistics-reserve", "");
            visit.logistics().mission().equipment(ctx, "logistics-reserve-slot", "");
            resetRole(ctx, visit, LogisticsRoles.RESERVE);
        }
        if (receipt.purpose().equals(TransferPurposes.STORE_RESERVE) || receipt.purpose().equals(TransferPurposes.STORE_MISCELLANEOUS)) {
            String role = receipt.purpose().equals(TransferPurposes.STORE_RESERVE) ? LogisticsRoles.RESERVE : LogisticsRoles.MISCELLANEOUS;
            ShulkerSignature signature = ShulkerSignature.of(expected, visit.logistics().world());
            int slot = receiver(before, after, signature);
            visit.logistics().mission().equipment(ctx, "logistics-" + role, signature.encoded());
            visit.logistics().mission().equipment(ctx, "logistics-" + role + "-slot", Integer.toString(slot));
            if (role.equals(LogisticsRoles.RESERVE)) visit.facts().noteReserveSupplied(signature.encoded());
            resetRole(ctx, visit, role);
        }
        reconcileCargo(visit, receipt, expected);
        BlockPos pos = visit.position(facts.position());
        confirmPlacedShulker(ctx, visit, receipt, new PlacedReceipt(pos, inventory));
        if (pos.equals(visit.logistics().facts().chest())) visit.observe(ctx);
        if (receipt.purpose().equals(TransferPurposes.DELIVER)) {
            visit.logistics().mission().delivered(ctx, visit.facts().step(), facts.deliveredBefore() + 1);
        }
        receipt.closeTransfer();
        visit.save(ctx, "transfer confirmed " + receipt.purpose());
    }



    private static void resetRole(TickContext ctx, BaseVisitContext visit, String role) {
        if (role.equals(LogisticsRoles.RESERVE)) visit.logistics().facts().continueReserveCycle(new ShulkerCycleFacts());
        if (role.equals(LogisticsRoles.MISCELLANEOUS)) visit.logistics().facts().continueMiscellaneousCycle(new ShulkerCycleFacts());
        visit.logistics().forget(role);
        visit.logistics().mission().equipment(ctx, visit.logistics().equipmentName(role), "");
    }

    private static int count(List<ItemStack> stacks, ItemStack expected) {
        return stacks.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, expected))
            .mapToInt(ItemStack::getCount).sum();
    }

    private static int receiver(List<ItemStack> before, List<ItemStack> after, ShulkerSignature signature) {
        int slot = -1;
        for (int i = 0; i < after.size(); i++) {
            if (!before.get(i).isEmpty() || !signature.matches(after.get(i))) continue;
            if (slot >= 0) {
                throw new OperationFailure(FailureCode.MISSION_STOP, "several slots received the role shulker");
            }
            slot = i;
        }
        if (slot < 0) {
            throw new OperationFailure(FailureCode.MISSION_STOP, "shulker receiving slot cannot be confirmed");
        }
        return slot;
    }

    private static void validateDelivery(TickContext ctx, BaseVisitContext visit, BaseTransferFacts facts, ItemStack expected) {
        TransferFacts receipt = facts.receipt();
        if (!receipt.deposit() || expected.getCount() != 1 || !ShulkerSignature.isShulker(expected)
            || !LogisticsInventory.full(ShulkerSignature.of(expected, visit.logistics().world()), visit.logistics().profile())
            || !visit.position(facts.position()).equals(visit.position(visit.facts().delivery()))
            || !visit.logistics().world().loaded(visit.position(facts.position()))
            || !(visit.logistics().world().state(visit.position(facts.position())).getBlock() instanceof ChestBlock)
            || visit.logistics().mission().delivered(ctx, visit.facts().step()) != facts.deliveredBefore()) {
            throw new OperationFailure(FailureCode.MISSION_STOP, "delivery has no unique evidence for the profile, chest and counter");
        }


    }

    private static void reconcileCargo(BaseVisitContext visit, TransferFacts receipt, ItemStack expected) {
        if (receipt.deposit() && !visit.facts().cargo().isEmpty()) {
            ItemStack cargo = LogisticsInventory.decode(visit.facts().cargo(), 1, visit.logistics().world()).getFirst();
            int remaining = count(LogisticsInventory.player(visit.logistics().world()), cargo);
            boolean partial = visit.facts().cargoRole().equals(LogisticsRoles.MISCELLANEOUS_CONTENTS);
            if (!ItemStack.isSameItemSameComponents(expected, cargo)
                || remaining < visit.facts().cargoBaseline() || !partial && remaining != visit.facts().cargoBaseline()) {
                throw new OperationFailure(FailureCode.MISSION_STOP, "cargo receipt cannot be reconciled with the actual chest");
            }
            if (remaining == visit.facts().cargoBaseline()) {
                visit.facts().clearCargo();
            } else {
                ItemStack rest = cargo.copy();
                rest.setCount(remaining - visit.facts().cargoBaseline());
                visit.facts().noteRemainingCargo(LogisticsInventory.encode(List.of(rest), visit.logistics().world()));
            }
        }
    }

    private static void confirmPlacedShulker(TickContext ctx, BaseVisitContext visit, TransferFacts receipt, PlacedReceipt placed) {
        BlockPos pos = placed.position();
        if (pos.equals(visit.logistics().facts().shulker())) {
            if (!receipt.purpose().equals(TransferPurposes.TAKE_MISCELLANEOUS_CONTENTS)) {
                throw new IllegalStateException("transfer without a confirmed role in the placed shulker");
            }
            TemporaryEquipment equipment = visit.logistics().equipment(LogisticsRoles.MISCELLANEOUS);
            equipment.contents(ctx, placed.inventory());
            visit.logistics().facts().divers().confirmSignature(equipment.signature().encoded());
        }
    }

    private record PlacedReceipt(BlockPos position, InventoryBridge inventory) {}

}
