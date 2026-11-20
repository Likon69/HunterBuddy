package com.hunterbuddy.behavior.farmer.base;

import com.hunterbuddy.behavior.farmer.logistics.TransferPurposes;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsFacts;
import com.hunterbuddy.behavior.farmer.logistics.TransferFacts;
import com.hunterbuddy.behavior.mc.flight.FlightBudget;
import java.util.function.IntSupplier;

public final class BaseVisitFacts {
    private String world;
    private int step;
    private String profile;
    private int target;
    private int[] departure;
    private int[] delivery;
    private int[] returns;
    private int[] empties;
    private int[] supply;
    private String cargo = "";
    private String cargoRole = "";
    private int cargoBaseline;
    private String miscEmptied = "";
    private String reserveReturned = "";
    private String reserveSupplied = "";
    private int rocketBudget;
    private int wearBudget;
    private int emptyTarget;
    private int[] recoveredAt;
    private BaseTransferFacts transfer = new BaseTransferFacts();

    public void captureVisit(BaseVisitContext visit) {
        world = visit.logistics().world().storageKey();
        step = visit.step().index() - 1;
        profile = visit.logistics().profile().key();
        target = visit.step().shulkerTarget();
        departure = LogisticsFacts.coordinates(visit.logistics().world().feet());
        delivery = LogisticsFacts.coordinates(visit.step().deliveryChest());
        returns = LogisticsFacts.coordinates(visit.settings().returnChest());
        empties = LogisticsFacts.coordinates(visit.settings().emptyShulkersChest());
        supply = LogisticsFacts.coordinates(visit.settings().resupplyChest());
    }

    public void measureFlightBudget(FlightBudget budget, double distance) {
        rocketBudget = budget.departureRockets(distance);
        wearBudget = budget.departureWear(distance);
    }

    public void noteTakenCargo(TransferFacts receipt, IntSupplier baseline) {
        cargo = receipt.stack();
        cargoRole = receipt.purpose().substring(TransferPurposes.TAKE_PREFIX.length());
        cargoBaseline = baseline.getAsInt();
    }

    public void clearCargo() { cargo = ""; cargoRole = ""; }
    public void noteRemainingCargo(String contents) { cargo = contents; }
    public void noteMiscellaneousEmptied(String signature) { miscEmptied = signature; }
    public void noteReserveReturned(String signature) { reserveReturned = signature; }
    public void noteReserveSupplied(String signature) { reserveSupplied = signature; }
    public void planEmptyShulkers(int count) { emptyTarget = count; }
    public void confirmEquipmentRecovered(int[] position) { recoveredAt = position; }

    public String world() { return world; }
    public int step() { return step; }
    public String profile() { return profile; }
    public int target() { return target; }
    public int[] departure() { return departure; }
    public int[] delivery() { return delivery; }
    public int[] returns() { return returns; }
    public int[] empties() { return empties; }
    public int[] supply() { return supply; }
    public String cargo() { return cargo; }
    public String cargoRole() { return cargoRole; }
    public int cargoBaseline() { return cargoBaseline; }
    public int rocketBudget() { return rocketBudget; }
    public int wearBudget() { return wearBudget; }
    public int emptyTarget() { return emptyTarget; }
    public int[] recoveredAt() { return recoveredAt; }
    public BaseTransferFacts transfer() { return transfer; }
}
