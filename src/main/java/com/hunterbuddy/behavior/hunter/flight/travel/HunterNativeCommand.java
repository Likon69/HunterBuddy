package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterNativePathTrace;
import java.util.function.Supplier;
import net.minecraft.util.math.BlockPos;

public final class HunterNativeCommand {
    private Supplier<String> sendNote = () -> "";
    private BlockPos commanded;
    private double commandedHeading;
    private String pendingReason;
    private int pendingTicks;
    private HunterNativePathTrace pendingTrace = new HunterNativePathTrace(Double.NaN, Double.NaN, Double.NaN, "none");

    void aim(HunterNativeCourse course, BlockPos desired, double heading) {
        pendingTrace = HunterNativePathTrace.capture(course, heading);
        commanded = desired.toImmutable();
        commandedHeading = heading;
        pendingReason = "INITIAL";
    }
    void retarget(HunterNativeCourse course, BlockPos desired, double heading, String reason) {
        pendingTrace = HunterNativePathTrace.capture(course, heading);
        commanded = desired.toImmutable();
        commandedHeading = heading;
        pendingReason = reason;
        pendingTicks = 0;
    }
    int advancePendingTick() { return pendingTicks++; }
    void confirmCommand() { pendingReason = null; pendingTicks = 0; }
    public void trackSendNote(Supplier<String> note) { sendNote = note; }

    public BlockPos commanded() { return commanded; }

    public double commandedHeading() { return commandedHeading; }

    String pendingReason() { return pendingReason; }

    HunterNativePathTrace pendingTrace() { return pendingTrace; }

    Supplier<String> sendNote() { return sendNote; }
}
