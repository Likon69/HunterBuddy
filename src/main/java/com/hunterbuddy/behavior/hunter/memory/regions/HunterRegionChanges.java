package com.hunterbuddy.behavior.hunter.memory.regions;


public final class HunterRegionChanges {

    private long revision;
    private long savedRevision;

    public void noteChanged() { revision++; }
    void noteSavedRevision(long value) { savedRevision = value; }
    public long revision() { return revision; }
    long savedRevision() { return savedRevision; }
}
