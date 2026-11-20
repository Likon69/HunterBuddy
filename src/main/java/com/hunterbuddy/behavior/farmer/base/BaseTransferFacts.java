package com.hunterbuddy.behavior.farmer.base;

import com.hunterbuddy.behavior.farmer.logistics.TransferFacts;

public final class BaseTransferFacts {
    public TransferFacts receipt = new TransferFacts();
    public int[] position;
    public int size;
    public long deliveredBefore;
}
