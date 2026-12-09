package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class HunterMotifVotes {
    private static final Set<HunterSignal.Kind> STRONG = EnumSet.of(HunterSignal.Kind.MOB_GEAR, HunterSignal.Kind.PERSISTENT_MOB,
        HunterSignal.Kind.ENDERMAN_BLOCK, HunterSignal.Kind.MOB_OUT_OF_PLACE);
    private static final Set<HunterSignal.Kind> CONCENTRATED = EnumSet.of(HunterSignal.Kind.LAVA_FLOW, HunterSignal.Kind.MOB_MASS,
        HunterSignal.Kind.ENDERMAN_CARRY);
    private static final Set<HunterSignal.Kind> PLAIN = EnumSet.of(HunterSignal.Kind.XP, HunterSignal.Kind.MOB_EQUIPPED, HunterSignal.Kind.PARALLEL,
        HunterSignal.Kind.LAVA_STOP, HunterSignal.Kind.ROOF_BLOCK);
    private static final Set<HunterSignal.Kind> NETHER_STRONG = EnumSet.of(HunterSignal.Kind.SHULKER, HunterSignal.Kind.CHEST, HunterSignal.Kind.BED,
        HunterSignal.Kind.SIGN);
    private static final Set<HunterSignal.Kind> NETHER_PLAIN = EnumSet.of(HunterSignal.Kind.FRAME, HunterSignal.Kind.ARMOR_STAND,
        HunterSignal.Kind.TAMED, HunterSignal.Kind.ROTATED_BASALT);

    private final HunterSettings settings;
    private final Consumer<String> log;
    private final Map<HunterSignal.Kind, LongSet> voted = new EnumMap<>(HunterSignal.Kind.class);

    HunterMotifVotes(HunterSettings settings, Consumer<String> log) {
        this.settings = settings;
        this.log = log;
    }

    static boolean strong(HunterSignal.Kind kind) { return STRONG.contains(kind) || NETHER_STRONG.contains(kind); }

    static boolean concentrated(HunterSignal.Kind kind) { return CONCENTRATED.contains(kind); }

    static boolean plain(HunterSignal.Kind kind) { return PLAIN.contains(kind) || NETHER_PLAIN.contains(kind); }

    boolean relevant(HunterSignal.Kind kind) { return strong(kind) || CONCENTRATED.contains(kind) || plain(kind); }

    boolean votes(HunterSignal.Kind kind, HunterDimension dimension) {
        if (kind == HunterSignal.Kind.LAVA_FLOW || kind == HunterSignal.Kind.LAVA_STOP) return settings.lavaFlowCounted();
        return relevant(kind) && (!NETHER_PLAIN.contains(kind) && !NETHER_STRONG.contains(kind) || dimension == HunterDimension.NETHER);
    }

    void note(HunterSignal signal, HunterDimension dimension) {
        if (!(NETHER_PLAIN.contains(signal.kind()) || signal.kind() == HunterSignal.Kind.PARALLEL || signal.kind() == HunterSignal.Kind.ROOF_BLOCK)) return;
        if (!voted.computeIfAbsent(signal.kind(), ignored -> new LongOpenHashSet()).add(HunterCell.key(signal.chunkX(), signal.chunkZ()))) return;
        log.accept("HunterBot MOTIF_VOTE kind=" + signal.kind() + " class=PLAIN dim=" + dimension + " chunk=" + signal.chunkX() + "," + signal.chunkZ());
    }
}
