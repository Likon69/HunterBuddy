package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.mc.inventory.ShulkerSignature;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class ShulkerCycleFacts {
    private String signature = "";
    private int sourceSlot = -1;
    private int takeBaseline;
    private String takenContents = "";
    private String workedContents = "";
    private int storageSlot = -1;
    private String storedContents = "";
    private String unavailable = "";
    private String secondaryStack = "";
    private int secondaryBaseline;

    public void identify(ShulkerSignature chosen, int slot, IntSupplier baseline) {
        signature = chosen.encoded();
        sourceSlot = slot;
        takeBaseline = baseline.getAsInt();
    }

    public void confirmStorage(int slot, Supplier<String> contents) {
        storageSlot = slot;
        storedContents = contents.get();
    }

    public void beginOffhandMove(String stack, IntSupplier baseline) {
        secondaryStack = stack;
        secondaryBaseline = baseline.getAsInt();
    }

    public void confirmOffhandMove() { secondaryStack = ""; }
    public void clearUnavailability() { unavailable = ""; }
    public void noteUnavailable(String reason) { unavailable = reason; }
    public void confirmSignature(String confirmed) { signature = confirmed; }
    public void confirmTakenContents(String contents) { takenContents = contents; }
    public void confirmWorkedContents(String contents) { workedContents = contents; }

    public String signature() { return signature; }
    public int sourceSlot() { return sourceSlot; }
    public int takeBaseline() { return takeBaseline; }
    public String takenContents() { return takenContents; }
    public String workedContents() { return workedContents; }
    public int storageSlot() { return storageSlot; }
    public String storedContents() { return storedContents; }
    public String unavailable() { return unavailable; }
    public String secondaryStack() { return secondaryStack; }
    public int secondaryBaseline() { return secondaryBaseline; }
}
