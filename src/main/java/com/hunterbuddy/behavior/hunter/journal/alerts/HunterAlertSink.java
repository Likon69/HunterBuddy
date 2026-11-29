package com.hunterbuddy.behavior.hunter.journal.alerts;

public interface HunterAlertSink {
    void send(String title, String body);
}
