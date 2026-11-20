package com.hunterbuddy.behavior.farmer.mining;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.hunterbuddy.behavior.farmer.logistics.LogisticsFacts;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.Collections;

public final class MineSiteFacts {
    private String world;
    private String profile;
    private long site;
    private List<int[]> zone = new ArrayList<>();
    private long entrance;
    private long stand;
    private int stairDirection = -1;
    private int stairSpan;
    private List<Long> stairs = new ArrayList<>();
    private List<Long> gallery = new ArrayList<>();
    private List<Long> blocks = new ArrayList<>();
    private Set<Long> supports = new HashSet<>();
    private int mined;
    private int estimatedQuantity;
    private int excavated;
    private Set<Long> lostBlocks = new HashSet<>();
    private Long pending;
    private boolean material;
    private boolean broken;
    private Map<String, Integer> before = new LinkedHashMap<>();
    private Map<String, Integer> entities = new LinkedHashMap<>();
    private Set<String> drops = new HashSet<>();
    private Map<String, Integer> dropCounts = new LinkedHashMap<>();
    private String siteState = "observed";
    private boolean unexplored;
    private Set<String> changedChunks = new HashSet<>();
    private long receiptVersion;
    private boolean exited;
    private boolean storageNeeded;
    private String outcome = "";

    public void captureEntrance(MineSiteContext mine) {
        world = mine.world().storageKey();
        profile = mine.profile().key();
        site = mine.site().shelterId();
        estimatedQuantity = mine.site().quantity();
        zone = mine.zone().corners().stream().map(LogisticsFacts::coordinates).toList();
        entrance = mine.world().feet().asLong();
    }

    public void restoreAccess(MineSiteFacts saved) {
        stairs.addAll(saved.stairs);
        supports.addAll(saved.supports);
        stairDirection = saved.stairDirection;
        stairSpan = saved.stairSpan;
    }

    public void beginBreak(net.minecraft.util.math.BlockPos standing, net.minecraft.util.math.BlockPos point, boolean targetMaterial) {
        stand = standing.asLong();
        pending = point.asLong();
        material = targetMaterial;
    }

    public void beginReceipt(Supplier<Map<String, Integer>> inventory, LongSupplier version) {
        before = inventory.get();
        entities.clear();
        drops.clear();
        dropCounts.clear();
        receiptVersion = version.getAsLong();
    }

    public void noteDrop(String item, int count) {
        drops.add(item);
        dropCounts.merge(item, count, Math::max);
    }

    public void confirmBreak(Runnable noteStarted) {
        broken = true;
        if (material) {
            mined++;
            noteStarted.run();
        } else excavated++;
    }

    public void closeBreak() {
        pending = null;
        broken = false;
        before.clear();
        entities.clear();
        drops.clear();
        dropCounts.clear();
    }

    public void requireStorage(String reason) { storageNeeded = true; outcome = reason; }
    public void finishPatch(String state, String reason) { siteState = state; outcome = reason; }
    public void noteOutcome(String reason) { outcome = reason; }
    public void noteEstimate(int quantity) { estimatedQuantity = quantity; }
    public void chooseStairDirection(int direction) { stairDirection = direction; }
    public void chooseStairSpan(int span) { stairSpan = span; }
    public void noteReceiptVersion(long version) { receiptVersion = version; }
    public void confirmExit() { exited = true; }
    public void noteUnexplored() { unexplored = true; }
    public void rememberBlocks(List<Long> remaining) { blocks = remaining; }
    public void addStair(long point) { stairs.add(point); }
    public void addGalleryStep(long point) { gallery.add(point); }
    public void protectSupport(long point) { supports.add(point); }
    public void noteLostBlock(long point) { lostBlocks.add(point); }
    public boolean noteChangedChunk(String chunk) { return changedChunks.add(chunk); }
    public void noteExistingEntity(String entity, int count) { entities.put(entity, count); }

    public String world() { return world; }
    public String profile() { return profile; }
    public long site() { return site; }
    public List<int[]> zone() { return zone == null ? null : Collections.unmodifiableList(zone); }
    public long entrance() { return entrance; }
    public long stand() { return stand; }
    public int stairDirection() { return stairDirection; }
    public int stairSpan() { return stairSpan; }
    public List<Long> stairs() { return stairs == null ? null : Collections.unmodifiableList(stairs); }
    public List<Long> gallery() { return gallery == null ? null : Collections.unmodifiableList(gallery); }
    public List<Long> blocks() { return blocks == null ? null : Collections.unmodifiableList(blocks); }
    public Set<Long> supports() { return supports == null ? null : Collections.unmodifiableSet(supports); }
    public int mined() { return mined; }
    public int estimatedQuantity() { return estimatedQuantity; }
    public int excavated() { return excavated; }
    public Set<Long> lostBlocks() { return lostBlocks == null ? null : Collections.unmodifiableSet(lostBlocks); }
    public Long pending() { return pending; }
    public boolean material() { return material; }
    public boolean broken() { return broken; }
    public Map<String, Integer> before() { return before == null ? null : Collections.unmodifiableMap(before); }
    public Map<String, Integer> entities() { return entities == null ? null : Collections.unmodifiableMap(entities); }
    public Set<String> drops() { return drops == null ? null : Collections.unmodifiableSet(drops); }
    public Map<String, Integer> dropCounts() { return dropCounts == null ? null : Collections.unmodifiableMap(dropCounts); }
    public String siteState() { return siteState; }
    public boolean unexplored() { return unexplored; }
    public Set<String> changedChunks() { return changedChunks == null ? null : Collections.unmodifiableSet(changedChunks); }
    public long receiptVersion() { return receiptVersion; }
    public boolean exited() { return exited; }
    public boolean storageNeeded() { return storageNeeded; }
    public String outcome() { return outcome; }
}
