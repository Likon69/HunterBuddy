package com.hunterbuddy.behavior.hunter.map.atlas;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

public final class HunterAtlasTerrainTexture implements AutoCloseable {
    private static final int SIZE = 2048;
    private static final double MARGIN = 0.12;
    private static final double SCALE_TOLERANCE = 0.02;
    private static final long LIST_REBUILD_NANOS = 2_000_000_000L;
    private static final AtomicInteger SERIAL = new AtomicInteger();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "hunter-atlas-terrain-image");
        thread.setDaemon(true);
        return thread;
    });
    private final Identifier id = Identifier.of("hunterbuddy", "atlas_terrain/" + SERIAL.incrementAndGet());
    private final AtomicBoolean building = new AtomicBoolean();
    private final AtomicReference<Built> ready = new AtomicReference<>();
    private volatile boolean closed;
    private NativeImageBackedTexture texture;
    private Built shown;
    private long lastBuild;

    private record Built(NativeImage image, double originX, double originZ, double texelScale, List<HunterAtlasTerrainTile.Rect> rects) {}

    public void draw(DrawContext context, HunterAtlasCanvas.View view, List<HunterAtlasTerrainTile.Rect> rects) {
        closed = false;
        adopt();
        double halfDiagonal = Math.hypot(view.screen().maxX() - view.screen().minX(), view.screen().maxZ() - view.screen().minZ()) / 2;
        double wanted = view.scale() * Math.min(1, SIZE / 2.0 / (halfDiagonal * (1 + MARGIN)));
        boolean moved = shown == null || stale(shown, view, wanted, halfDiagonal);
        if (moved || shown.rects() != rects && System.nanoTime() - lastBuild >= LIST_REBUILD_NANOS) rebuild(view, wanted, rects);
        if (shown == null) return;
        double middleX = (view.screen().minX() + view.screen().maxX()) / 2, middleZ = (view.screen().minZ() + view.screen().maxZ()) / 2;
        double dx = (shown.originX() - view.center().x()) * view.scale(), dz = (shown.originZ() - view.center().z()) * view.scale();
        double cos = Math.cos(view.rotation()), sin = Math.sin(view.rotation());
        float zoom = (float) (view.scale() / shown.texelScale());
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        try {
            matrices.translate((float) (middleX + dx * cos - dz * sin), (float) (middleZ + dx * sin + dz * cos));
            matrices.rotate((float) view.rotation());
            matrices.scale(zoom, zoom);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, SIZE, SIZE, SIZE, SIZE);
        } finally { matrices.popMatrix(); }
    }

    @Override
    public void close() {
        closed = true;
        Built late = ready.getAndSet(null);
        if (late != null) late.image().close();
        if (texture != null) MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
        texture = null;
        shown = null;
    }

    private void adopt() {
        Built next = ready.getAndSet(null);
        if (next == null) return;
        if (texture == null) {
            texture = new NativeImageBackedTexture(() -> id.toString(), next.image());
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
        } else {
            texture.setImage(next.image());
            texture.upload();
        }
        shown = next;
    }

    private boolean stale(Built built, HunterAtlasCanvas.View view, double wanted, double halfDiagonal) {
        double reach = SIZE / 2.0 / built.texelScale();
        double need = halfDiagonal / view.scale();
        double centerX = built.originX() + reach, centerZ = built.originZ() + reach;
        boolean covered = Math.max(Math.abs(view.center().x() - centerX), Math.abs(view.center().z() - centerZ)) + need <= reach;
        return !covered || Math.abs(wanted / built.texelScale() - 1) > SCALE_TOLERANCE;
    }

    private void rebuild(HunterAtlasCanvas.View view, double texelScale, List<HunterAtlasTerrainTile.Rect> rects) {
        if (!building.compareAndSet(false, true)) return;
        lastBuild = System.nanoTime();
        double reach = SIZE / 2.0 / texelScale;
        double originX = view.center().x() - reach, originZ = view.center().z() - reach;
        WORKER.execute(() -> {
            try {
                NativeImage image = new NativeImage(SIZE, SIZE, true);
                for (HunterAtlasTerrainTile.Rect rect : rects) paint(image, rect, originX, originZ, texelScale);
                if (closed) image.close();
                else {
                    Built replaced = ready.getAndSet(new Built(image, originX, originZ, texelScale, rects));
                    if (replaced != null) replaced.image().close();
                }
            } catch (RuntimeException ignored) {
            } finally { building.set(false); }
        });
    }

    private static void paint(NativeImage image, HunterAtlasTerrainTile.Rect rect, double originX, double originZ, double texelScale) {
        int left = (int) Math.round((rect.x() - originX) * texelScale), top = (int) Math.round((rect.z() - originZ) * texelScale);
        int right = Math.max(left + 1, (int) Math.round((rect.x() + rect.width() - originX) * texelScale));
        int bottom = Math.max(top + 1, (int) Math.round((rect.z() + rect.height() - originZ) * texelScale));
        for (int y = Math.max(0, top); y < Math.min(SIZE, bottom); y++)
            for (int x = Math.max(0, left); x < Math.min(SIZE, right); x++) image.setColorArgb(x, y, rect.color());
    }
}
