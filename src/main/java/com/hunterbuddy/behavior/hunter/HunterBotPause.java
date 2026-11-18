package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.modules.TreeJava;
import meteordevelopment.meteorclient.systems.modules.Modules;

final class HunterBotPause {
    private static final long NOTICE_MILLIS = 3000;
    private static String notice;
    private static long noticeAt;

    private HunterBotPause() {}

    private static TreeJava module() { return Modules.get().get(TreeJava.class); }

    static boolean available() {
        TreeJava module = module();
        return module != null && (module.userPaused() || module.pauseAvailable());
    }

    static boolean paused() {
        TreeJava module = module();
        return module != null && module.userPaused();
    }

    static String label() {
        if (notice != null && System.currentTimeMillis() - noticeAt < NOTICE_MILLIS) return notice;
        return paused() ? "Resume" : "Pause";
    }

    static void toggle() {
        TreeJava module = module();
        if (module == null) return;
        if (module.userPaused()) {
            module.resumeFromUser();
            return;
        }
        String refusal = module.pauseRefusal();
        if (refusal == null) {
            module.pauseByUser();
            return;
        }
        notice = refusal;
        noticeAt = System.currentTimeMillis();
    }
}
