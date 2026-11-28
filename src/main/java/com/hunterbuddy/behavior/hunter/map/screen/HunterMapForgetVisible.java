package com.hunterbuddy.behavior.hunter.map.screen;

import java.util.function.Consumer;
import java.util.function.Supplier;

final class HunterMapForgetVisible implements Runnable {
    private final Supplier<HunterMapVisible.Scope> scope;
    private final HunterMapConfirmations confirmations;
    private final Consumer<HunterMapVisible.Scope> forget;

    HunterMapForgetVisible(Supplier<HunterMapVisible.Scope> scope, HunterMapConfirmations confirmations, Consumer<HunterMapVisible.Scope> forget) {
        this.scope = scope;
        this.confirmations = confirmations;
        this.forget = forget;
    }

    String label() {
        return confirmations.confirmsVisible(scope.get()) ? "Confirm: forget visible points (" + confirmations.forgetVisiblePending() + ")" : "Forget visible points";
    }

    @Override public void run() {
        var current = scope.get();
        if (!confirmations.confirmsVisible(current)) {
            confirmations.askForgetVisible(current);
            return;
        }
        confirmations.clearForgetVisible();
        forget.accept(current);
    }
}
