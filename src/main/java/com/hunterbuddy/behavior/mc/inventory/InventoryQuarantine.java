package com.hunterbuddy.behavior.mc.inventory;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import java.util.function.Consumer;
import net.minecraft.world.inventory.AbstractContainerMenu;

final class InventoryQuarantine {
    private final WorldReader world;
    private final Consumer<String> alert;
    private final InventoryScreenSession session;
    private final InventoryTickets tickets;
    private String quarantine;
    private AbstractContainerMenu disowned;

    InventoryQuarantine(WorldReader world, Consumer<String> alert, InventoryScreenSession session, InventoryTickets tickets) {
        this.world = world;
        this.alert = alert;
        this.session = session;
        this.tickets = tickets;
    }

    String cause() {
        return quarantine;
    }

    void disown(AbstractContainerMenu handler) {
        disowned = handler;
    }

    void forgetDisowned() {
        disowned = null;
    }

    void quarantine(String cause) {
        if (tickets.current() != null) tickets.current().quarantined();
        if (quarantine == null) alert.accept("Inventory quarantined: " + cause + "; finish the cursor manually");
        quarantine = cause;
        session.cancelRequest();
    }

    void advance() {
        if (quarantine != null && world.available() && world.client().player.containerMenu.getCarried().isEmpty()) {
            quarantine = null;
            tickets.clear();
            session.forgetScreen();
        }
        if (disowned != null && (!world.available() || world.client().player.containerMenu != disowned)) disowned = null;
        if (disowned != null && quarantine == null && disowned.getCarried().isEmpty()) {
            world.client().player.closeContainer();
            disowned = null;
        }
    }
}
