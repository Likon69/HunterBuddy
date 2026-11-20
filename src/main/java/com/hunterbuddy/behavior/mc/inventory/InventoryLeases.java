package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.resource.Lease;
import com.hunterbuddy.behavior.resource.LeaseState;
import com.hunterbuddy.behavior.resource.Resource;

final class InventoryLeases {
    private InventoryLeases() {
    }

    static void require(Lease lease, Resource resource) {
        if (lease == null || lease.state() != LeaseState.GRANTED || !lease.resources().contains(resource)) {
            throw new IllegalStateException("inventory action without " + resource + " lease");
        }
    }
}
