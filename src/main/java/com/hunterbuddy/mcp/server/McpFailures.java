package com.hunterbuddy.mcp.server;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

public final class McpFailures {
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final UnaryOperator<String> sanitize;
    private final Consumer<String> log;

    public McpFailures(UnaryOperator<String> sanitize, Consumer<String> log) {
        this.sanitize = sanitize;
        this.log = log;
    }

    public String report(String tool, Throwable failure) {
        Throwable cause = cause(failure);
        String location = location(cause);
        String key = tool + "|" + cause.getClass().getName() + "|" + location;
        if (reported.add(key)) log.accept(sanitize.apply("HunterMcp TOOL_ERROR tool=" + tool + " exception=" + describe(cause) + " message="
            + String.valueOf(cause.getMessage()).replaceAll("[\\r\\n]+", " ")));
        String detail = cause instanceof IllegalArgumentException ? String.valueOf(cause.getMessage()) + ": " : "tool failed: ";
        return sanitize.apply(detail + describe(cause));
    }

    public static String describe(Throwable failure) {
        Throwable cause = cause(failure);
        return cause.getClass().getSimpleName() + " " + location(cause);
    }

    private static Throwable cause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null && (cause instanceof java.util.concurrent.CompletionException
            || cause instanceof java.util.concurrent.ExecutionException
            || cause instanceof IllegalStateException && "client action failed".equals(cause.getMessage()))) cause = cause.getCause();
        return cause;
    }

    private static String location(Throwable cause) {
        for (StackTraceElement frame : cause.getStackTrace()) {
            if (frame.getClassName().startsWith("com.hunterbuddy.")) return frame.getFileName() + ":" + frame.getLineNumber();
        }
        return "unknown:0";
    }
}
