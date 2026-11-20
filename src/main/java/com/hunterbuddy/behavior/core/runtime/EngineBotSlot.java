package com.hunterbuddy.behavior.core.runtime;

import com.hunterbuddy.behavior.bot.Bot;
import com.hunterbuddy.behavior.bot.BotContext;
import com.hunterbuddy.behavior.bot.BotStats;

final class EngineBotSlot {
    private Bot bot;
    private Bot lifecycleBot;
    private BotContext botContext;
    private BotStats stats;
    private String botOwner;

    Bot bot() {
        return bot;
    }

    void bot(Bot bot) {
        this.bot = bot;
    }

    Bot lifecycleBot() {
        return lifecycleBot;
    }

    void lifecycleBot(Bot lifecycleBot) {
        this.lifecycleBot = lifecycleBot;
    }

    BotContext botContext() {
        return botContext;
    }

    void botContext(BotContext botContext) {
        this.botContext = botContext;
    }

    BotStats stats() {
        return stats;
    }

    void stats(BotStats stats) {
        this.stats = stats;
    }

    String botOwner() {
        return botOwner;
    }

    void botOwner(String botOwner) {
        this.botOwner = botOwner;
    }
}
