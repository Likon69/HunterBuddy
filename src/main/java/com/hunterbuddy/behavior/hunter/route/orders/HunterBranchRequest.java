package com.hunterbuddy.behavior.hunter.route.orders;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class HunterBranchRequest {
    private static final Map<String, Request> CURRENT = new ConcurrentHashMap<>();
    private static final Map<String, Reason> REJECTED = new ConcurrentHashMap<>();
    private static final int SHORT_ID = 12;
    private static final String FOLLOWING = "FOLLOW";
    private static final String NONE = "none";
    private static final String LAST_REFUSAL = " | last refusal ";
    private static final long MILLIS_PER_TICK = 50;

    public enum State { PLACED, ENGAGED, DONE, REFUSED, CANCELLED, EXPIRED }
    public enum Reason { STALE, OTHER_DIMENSION, ALREADY_FOLLOWED, ENDED, NO_FRONTIER, NO_KNOWN_PATH, TOWARD_HIGHWAY, PORTAL_BUSY, SEARCH_ACTIVE, REGEAR_DUE,
        NOT_FOLLOWING, EXPIRED, RETRY_LATER }

    public record Intent(String server, HunterDimension dimension, String branchId, long accessCell) {}

    public static final class Request {
        private final Intent intent;
        private volatile long placedAt;
        private final long limitMillis;
        private volatile State state = State.PLACED;
        private volatile Reason reason;
        private volatile Reason waiting;

        private Request(Intent intent, int limitTicks) {
            this.intent = intent;
            placedAt = System.currentTimeMillis();
            limitMillis = (long) limitTicks * MILLIS_PER_TICK;
        }

        public Intent intent() { return intent; }
        public State state() { return state == State.PLACED && expired() ? State.EXPIRED : state; }
        Reason reason() { return state() == State.EXPIRED ? Reason.EXPIRED : reason; }
        public boolean active() { return state() == State.PLACED || state() == State.ENGAGED; }
        Reason waiting() { return waiting; }
        public void waiting(Reason why) {
            if (why != null && why != waiting) com.hunterbuddy.HunterBuddyAddon.LOG.info("HunterBot BRANCH_REQUEST state=waiting reason=" + why + " branch=" + shortId(intent.branchId()));
            if (waiting != null && why == null) placedAt = System.currentTimeMillis();
            waiting = why;
        }
        public void engage() { state = State.ENGAGED; }
        public void finish() { state = State.DONE; }
        void cancel() { state = State.CANCELLED; }

        public void refuse(Reason why) {
            reason = why;
            state = State.REFUSED;
        }

        private boolean expired() { return waiting == null && System.currentTimeMillis() - placedAt >= limitMillis; }
    }

    private HunterBranchRequest() {}

    private static String key(String server) { return String.valueOf(server); }

    private static String shortId(String id) { return id.substring(0, Math.min(SHORT_ID, id.length())); }

    public static Request current(String server) { return CURRENT.get(key(server)); }

    public static Request place(Intent intent, int limitTicks) {
        Request request = new Request(intent, limitTicks);
        com.hunterbuddy.HunterBuddyAddon.LOG.info("HunterBot BRANCH_REQUEST state=placed branch=" + shortId(intent.branchId()));
        CURRENT.put(key(intent.server()), request);
        REJECTED.remove(key(intent.server()));
        return request;
    }

    public static void reject(String server, Reason reason) { REJECTED.put(key(server), reason); }

    public static void cancel(String server) {
        Request request = current(server);
        if (request != null && request.active()) request.cancel();
    }

    public static void clear(String server) {
        CURRENT.remove(key(server));
        REJECTED.remove(key(server));
    }

    public static Reason entryRefusal(HunterAtlasData.Activity activity, String dimension, String branchId, String followed) {
        if (!activity.bot().equals(dimension)) return Reason.OTHER_DIMENSION;
        return branchId.equals(followed) ? Reason.ALREADY_FOLLOWED : null;
    }

    public static Reason entryWait(HunterAtlasData.Activity activity) { return activity.stage().equals(FOLLOWING) ? null : Reason.NOT_FOLLOWING; }

    static String describe(String server) {
        String order = orderText(current(server));
        Reason rejected = REJECTED.get(key(server));
        return rejected == null ? order : order + LAST_REFUSAL + rejected;
    }

    private static String orderText(Request request) {
        if (request == null) return NONE;
        if (request.state() == State.PLACED && request.waiting() != null) return "waiting: " + request.waiting();
        return request.state() + " " + shortId(request.intent().branchId()) + reasonSuffix(request);
    }

    private static String reasonSuffix(Request request) { return request.reason() == null ? "" : " " + request.reason(); }
}
