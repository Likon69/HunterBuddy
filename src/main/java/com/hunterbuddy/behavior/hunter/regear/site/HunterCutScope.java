package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.runtime.Decorator;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import java.util.function.BooleanSupplier;
import net.minecraft.util.math.BlockPos;

public final class HunterCutScope extends Decorator {
    private final HunterRegearPortalExit exit;
    private final BlockPos box;
    private final BooleanSupplier contact;

    public HunterCutScope(HunterRegearPortalExit exit, BlockPos box, BooleanSupplier contact, Node child) {
        super("cut-by-portal-contact-scope", child);
        this.exit = exit;
        this.box = box;
        this.contact = contact;
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        return child().execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        if (reason == ExitReason.PREEMPTED && contact.getAsBoolean()) exit.noteCut(box);
    }
}
