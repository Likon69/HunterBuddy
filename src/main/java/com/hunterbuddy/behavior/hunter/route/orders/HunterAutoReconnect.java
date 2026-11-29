package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.misc.AutoReconnect;

public final class HunterAutoReconnect {
    private HunterAutoReconnect() {}

    public static void forget(HunterRoute route) {
        AutoReconnect module;
        try {
            module = Modules.get().get(AutoReconnect.class);
        } catch (RuntimeException | LinkageError ex) {
            module = null;
        }
        forget(route.runtime()::log, module);
    }

    static void forget(Consumer<String> log, AutoReconnect module) {
        if (module == null) {
            log.accept("END_ACTION reconnect=unavailable");
            return;
        }
        if (!module.isActive()) {
            log.accept("END_ACTION reconnect=inactive");
            return;
        }
        module.lastServerConnection = null;
        log.accept("END_ACTION reconnect=cleared");
    }
}
