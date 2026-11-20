package com.hunterbuddy.behavior.farmer.base;

import com.hunterbuddy.behavior.farmer.logistics.TransferFacts;
import java.util.function.LongSupplier;
import java.util.function.IntSupplier;

public final class BaseTransferFacts {
    private TransferFacts receipt = new TransferFacts();
    private int[] position;
    private int size;
    private long deliveredBefore;

    public void recordDestination(int[] chest, IntSupplier capacity, LongSupplier delivered) {
        position = chest;
        size = capacity.getAsInt();
        deliveredBefore = delivered.getAsLong();
    }

    public TransferFacts receipt() { return receipt; }
    public int[] position() { return position; }
    public int size() { return size; }
    public long deliveredBefore() { return deliveredBefore; }
}
