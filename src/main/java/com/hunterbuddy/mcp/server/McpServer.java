package com.hunterbuddy.mcp.server;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class McpServer implements AutoCloseable {
    private static final int MAX_BODY = 1024 * 1024;
    private final ServerSocket listener;
    private final ThreadPoolExecutor workers;
    private final ThreadPoolExecutor controls;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final Set<String> reported = ConcurrentHashMap.newKeySet();
    private final Consumer<String> log;
    private final McpRpc rpc;
    private final byte[] authorization;
    private volatile boolean closed;

    public McpServer(String host, int port, String token, McpRpc rpc, Consumer<String> log) throws IOException {
        if (token == null || token.isBlank()) throw new IllegalArgumentException("token required");
        this.rpc = rpc;
        this.log = log;
        authorization = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        workers = pool(2, "hunter-mcp-request");
        controls = pool(1, "hunter-mcp-control");
        listener = new ServerSocket();
        try {
            listener.setReuseAddress(true);
            listener.bind(new InetSocketAddress(host, port));
        } catch (IOException | RuntimeException error) {
            listener.close();
            workers.shutdownNow();
            controls.shutdownNow();
            throw error;
        }
        Thread acceptor = new Thread(this::accept, "hunter-mcp-listener");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    public int port() { return listener.getLocalPort(); }

    private static ThreadPoolExecutor pool(int count, String name) {
        return new ThreadPoolExecutor(count, count, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8), task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    private void accept() {
        while (!closed) {
            Socket socket = null;
            try {
                socket = listener.accept();
                if (!McpNetwork.local(socket.getInetAddress())) { socket.close(); note("remote address refused"); continue; }
                sockets.add(socket);
                String body = read(socket, System.nanoTime() + TimeUnit.SECONDS.toNanos(5));
                if (body == null) { release(socket); continue; }
                Socket accepted = socket;
                ThreadPoolExecutor pool = rpc.control(body) ? controls : workers;
                try { pool.execute(() -> execute(accepted, body, pool)); }
                catch (RejectedExecutionException error) { release(socket); note("request queue full"); }
            } catch (IOException | RuntimeException error) {
                if (socket != null) release(socket);
                if (!closed) note("request read failed: " + error.getClass().getSimpleName());
            }
        }
    }

    private String read(Socket socket, long deadline) throws IOException {
            InputStream input = socket.getInputStream();
            String[] start = line(input, socket, deadline).split(" ", -1);
            if (start.length != 3 || !"HTTP/1.1".equals(start[2])) { respond(socket, 400, ""); return null; }
            Map<String, String> headers = new HashMap<>();
            int headerSize = 0;
            for (String line = line(input, socket, deadline); !line.isEmpty(); line = line(input, socket, deadline)) {
                headerSize += line.length();
                int colon = line.indexOf(':');
                if (headerSize > 16384 || colon <= 0) { respond(socket, 400, ""); return null; }
                String name = line.substring(0, colon).toLowerCase(java.util.Locale.ROOT);
                if (!name.matches("[a-z0-9-]+") || headers.putIfAbsent(name, line.substring(colon + 1).trim()) != null) { respond(socket, 400, ""); return null; }
            }
            byte[] supplied = headers.getOrDefault("authorization", "").getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(authorization, supplied)) { respond(socket, 401, ""); note("authentication refused"); return null; }
            if (headers.containsKey("origin") && !McpNetwork.origin(headers.get("origin"))) { respond(socket, 403, ""); note("origin refused"); return null; }
            if (!"/mcp".equals(start[1])) { respond(socket, 404, ""); return null; }
            if (!"POST".equals(start[0])) { respond(socket, 405, ""); return null; }
            String version = headers.get("mcp-protocol-version");
            if (version != null && !McpRpc.supported(version)) { respond(socket, 400, ""); return null; }
            if (headers.containsKey("transfer-encoding")) { respond(socket, 400, ""); return null; }
            String length = headers.getOrDefault("content-length", "");
            if (!length.matches("[0-9]{1,10}")) { respond(socket, 411, ""); return null; }
            long size = Long.parseLong(length);
            if (size > MAX_BODY) { respond(socket, 413, ""); return null; }
            if (!headers.getOrDefault("content-type", "").split(";", 2)[0].trim().equalsIgnoreCase("application/json")) { respond(socket, 415, ""); return null; }
            byte[] body = new byte[(int) size];
            int offset = 0;
            while (offset < body.length) {
                timeout(socket, deadline);
                int count = input.read(body, offset, body.length - offset);
                if (count < 0) throw new IOException("incomplete body");
                offset += count;
            }
            return new String(body, StandardCharsets.UTF_8);
    }

    private void execute(Socket socket, String body, ThreadPoolExecutor pool) {
        try {
            rpc.handleAsync(body).whenComplete((response, failure) -> scheduleResponse(socket, pool, response, failure));
        } catch (RuntimeException error) { release(socket); note("RPC dispatch failed"); }
    }

    private void scheduleResponse(Socket socket, ThreadPoolExecutor pool, String response, Throwable failure) {
        try {
            pool.execute(() -> writeResponse(socket, response, failure));
        } catch (RejectedExecutionException error) { release(socket); }
    }

    private void writeResponse(Socket socket, String response, Throwable failure) {
        try (socket) {
            if (failure != null) { note("RPC response failed"); respond(socket, 500, ""); }
            else respond(socket, response == null ? 202 : 200, response == null ? "" : response);
        } catch (IOException | RuntimeException error) {
            if (!closed) note("response failed: " + error.getClass().getSimpleName());
        } finally { sockets.remove(socket); }
    }



    private static void timeout(Socket socket, long deadline) throws IOException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new java.net.SocketTimeoutException();
        socket.setSoTimeout((int) Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining)));
    }

    private static String line(InputStream input, Socket socket, long deadline) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        while (bytes.size() <= 8192) {
            timeout(socket, deadline);
            int value = input.read();
            if (value < 0) throw new IOException("incomplete headers");
            if (value == '\n') {
                byte[] data = bytes.toByteArray();
                if (data.length == 0 || data[data.length - 1] != '\r') throw new IOException("invalid line ending");
                return new String(data, 0, data.length - 1, StandardCharsets.US_ASCII);
            }
            bytes.write(value);
        }
        throw new IOException("header too long");
    }

    private static void respond(Socket socket, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String reason = switch (status) {
            case 200 -> "OK";
            case 202 -> "Accepted";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 411 -> "Length Required";
            case 413 -> "Content Too Large";
            case 415 -> "Unsupported Media Type";
            case 500 -> "Internal Server Error";
            default -> "Bad Request";
        };
        String headers = "HTTP/1.1 " + status + " " + reason + "\r\nContent-Type: application/json\r\nContent-Length: " + bytes.length
            + "\r\nConnection: close\r\nCache-Control: no-store\r\n" + (status == 405 ? "Allow: POST\r\n" : "") + "\r\n";
        socket.getOutputStream().write(headers.getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().write(bytes);
        socket.getOutputStream().flush();
    }

    private void note(String reason) { if (reported.add(reason)) log.accept("HunterMcp " + reason); }

    private void release(Socket socket) {
        sockets.remove(socket);
        try { socket.close(); } catch (IOException error) { note("socket close failed"); }
    }

    @Override
    public void close() {
        closed = true;
        try { listener.close(); } catch (IOException error) { note("listener close failed"); }
        sockets.forEach(this::release);
        workers.shutdownNow();
        controls.shutdownNow();
    }
}
