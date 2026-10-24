package com.hunterbuddy.behavior.hunter;

public record HunterCarry(HunterBlockFacts block, HunterEndermanWatch.Presence presence) {
    public static HunterCarry none() { return new HunterCarry(null, HunterEndermanWatch.Presence.NOT_CARRYING); }
    public boolean carrying() { return block != null; }
    public boolean excluded() { return presence.excludes(); }
}
