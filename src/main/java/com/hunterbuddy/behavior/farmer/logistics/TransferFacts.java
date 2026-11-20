package com.hunterbuddy.behavior.farmer.logistics;

import com.hunterbuddy.behavior.mc.inventory.InventoryTransaction;
import com.hunterbuddy.behavior.mc.inventory.InventoryBridge;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.List;

public final class TransferFacts {
    private boolean pending;
    private boolean deposit;
    private String container = "";
    private String role = "";
    private String purpose = "";
    private String stack = "";
    private String player = "";
    private String contents = "";

    public void beginLogisticsTransfer(LogisticsTransferReceipt intent, InventoryTransaction transaction) {
        LogisticsContext logistics = intent.logistics();
        stack = LogisticsInventory.encode(List.of(logistics.outputs().inventory().sourceStack(transaction)), logistics.world());
        deposit = logistics.outputs().inventory().playerSource(transaction);
        player = LogisticsInventory.encode(LogisticsInventory.player(logistics.world()), logistics.world());
        contents = LogisticsInventory.encode(logistics.outputs().inventory().containerContents(), logistics.world());
        container = intent.container();
        role = intent.role();
        purpose = intent.purpose();
        pending = true;
    }

    public void beginBaseTransfer(InventoryBridge inventory,
                                  WorldReader world,
                                  InventoryTransaction transaction, String intent) {
        stack = LogisticsInventory.encode(List.of(inventory.sourceStack(transaction)), world);
        deposit = inventory.playerSource(transaction);
        player = LogisticsInventory.encode(LogisticsInventory.player(world), world);
        contents = LogisticsInventory.encode(inventory.containerContents(), world);
        purpose = intent;
        pending = true;
    }

    public void closeTransfer() { pending = false; }

    public boolean pending() { return pending; }
    public boolean deposit() { return deposit; }
    public String container() { return container; }
    public String role() { return role; }
    public String purpose() { return purpose; }
    public String stack() { return stack; }
    public String player() { return player; }
    public String contents() { return contents; }
}
