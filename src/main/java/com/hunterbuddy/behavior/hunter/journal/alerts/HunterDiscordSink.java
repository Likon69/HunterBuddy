package com.hunterbuddy.behavior.hunter.journal.alerts;

import com.hunterbuddy.modules.regear.util.Utils;
import java.util.function.Supplier;

public final class HunterDiscordSink implements HunterAlertSink {
    static final int QUEUE_CAPACITY = 8;
    private static final String SENDER = "HunterBot";
    private static final HunterSendQueue QUEUE = new HunterSendQueue(QUEUE_CAPACITY);
    private final Supplier<String> webhook;

    public HunterDiscordSink(Supplier<String> webhook) { this.webhook = webhook; }

    @Override
    public void send(String title, String body) {
        String url = webhook.get().trim();
        if (url.isEmpty()) return;
        QUEUE.offer(() -> Utils.sendWebhook(url, title, body, null, SENDER));
    }
}
