package com.hunterbuddy.behavior.core.engine;

import com.hunterbuddy.behavior.core.runtime.TickContext;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.RootState;
import com.hunterbuddy.behavior.hooks.TreeHooks;
import com.hunterbuddy.behavior.trace.Kind;

final class EngineConnection {
    private enum ConnectionPhase { CONNECTED, DISCONNECTED }

    private final TickContext ctx;
    private final TreeHooks hooks;
    private final EngineBotSlot botSlot;
    private final EnginePersistence persistence;
    private final EngineRoutines routines;
    private final EnginePending pending;
    private final EngineBotLifecycle lifecycle;
    private ConnectionPhase connectionPhase = ConnectionPhase.CONNECTED;

    EngineConnection(TickContext ctx, TreeHooks hooks, EngineBotSlot botSlot, EnginePersistence persistence, EngineRoutines routines,
                     EnginePending pending, EngineBotLifecycle lifecycle) {
        this.ctx = ctx;
        this.hooks = hooks;
        this.botSlot = botSlot;
        this.persistence = persistence;
        this.routines = routines;
        this.pending = pending;
        this.lifecycle = lifecycle;
    }

    boolean connected() {
        return connectionPhase == ConnectionPhase.CONNECTED;
    }

    void disconnected() {
        if (lifecycle.suspended() || botSlot.bot() == null || !lifecycle.running()) return;
        if (!botSlot.bot().config().resumeAfterReconnect()) { lifecycle.stopBot(ExitReason.DISCONNECTED, "Game session ended"); return; }
        pending.clear();
        persistence.persist();
        lifecycle.root().suspendSession();
        if (lifecycle.root().state() == RootState.STOPPED) {
            lifecycle.finishStop();
            return;
        }
        connectionPhase = ConnectionPhase.DISCONNECTED;
        ctx.bb().removeOwner(botSlot.botOwner());
        routines.session().worldLost();
        persistence.reloadMemory(botSlot.botOwner());
        ctx.event(hooks.build(), Kind.BOT, null, "suspended", "disconnected; all outputs released");
        ctx.end();
    }

    void joined() { if (lifecycle.suspended()) { connectionPhase = ConnectionPhase.CONNECTED; routines.session().worldLost(); } }
}
