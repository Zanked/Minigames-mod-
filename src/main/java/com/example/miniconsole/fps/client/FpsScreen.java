package com.example.miniconsole.fps.client;

import com.example.miniconsole.fps.core.map.DustMap;
import com.example.miniconsole.fps.core.map.MapData;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

/** Полноэкранная 3D-игра поверх Minecraft. */
public class FpsScreen extends Screen {
    private static final Logger LOG = LogUtils.getLogger();
    private static CompletableFuture<MapData> loading;
    private static MapData map;

    private FpsRenderer renderer;
    private final FpsRenderer.Frame frame = new FpsRenderer.Frame();
    private long lastNanos;
    private float time;
    private int shot = -1, shotWait;
    private final boolean showcase;

    private static final float[][] SHOTS = {
            {56, 1.7f, 95, 0, 0.02f}, {97, 1.7f, 86, 0, 0.0f}, {94, 2.7f, 33, 0.35f, 0.08f}, {24, 1.7f, 46, 0.4f, 0.05f},
            {22, 1.7f, 92, 0.0f, 0.0f}, {69, 3.9f, 62, 0.0f, 0.03f}, {60, 2.7f, 113, -0.2f, 0.05f}, {66, 1.7f, 25, 2.6f, 0.0f},
            {56, 60f, 150, 0, 0.75f}};

    public FpsScreen(boolean showcase) {
        super(Component.literal("Oasis"));
        this.showcase = showcase;
        if (map == null && loading == null) loading = CompletableFuture.supplyAsync(DustMap::build);
    }

    @Override
    protected void init() {
        lastNanos = System.nanoTime();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        time += dt;
        if (map == null && loading != null && loading.isDone()) {
            try {
                map = loading.join();
                LOG.info("FPS map ready: {} chunks", map.chunks.size());
            } catch (Exception e) {
                LOG.error("map build failed", e);
                loading = null;
            }
        }
        if (map == null || !FpsShaders.ready()) {
            g.fill(0, 0, width, height, 0xFF1E1A16);
            g.drawCenteredString(font, "Загрузка карты...", width / 2, height / 2, 0xFFFFFF);
            return;
        }
        if (renderer == null) renderer = new FpsRenderer(map);
        frame.reset();
        frame.time = time;
        if (showcase) {
            if (shot < 0) shot = 0;
            float[] s = SHOTS[Math.min(shot, SHOTS.length - 1)];
            frame.x = s[0];
            frame.y = s[1];
            frame.z = s[2];
            frame.yaw = s[3];
            frame.pitch = s[4];
        } else {
            frame.x = 56 + (float) Math.sin(time * 0.1) * 3;
            frame.y = 1.7f;
            frame.z = 95;
            frame.yaw = (float) Math.sin(time * 0.2) * 0.6f;
            frame.pitch = 0;
        }
        long t0 = System.nanoTime();
        renderer.render(frame);
        long t1 = System.nanoTime();
        g.drawString(font, String.format("%.1f ms, chunks %d", (t1 - t0) / 1e6, renderer.drawnChunks), 4, 4, 0xFFFFFF);
        if (showcase && FpsShots.enabled()) {
            if (++shotWait >= 4) {
                shotWait = 0;
                LOG.info("FPS frame {}: render {} ms, chunks {}", shot, (t1 - t0) / 1e6, renderer.drawnChunks);
                FpsShots.capture("view" + shot);
                shot++;
                if (shot >= SHOTS.length) {
                    LOG.info("FPSTEST DONE");
                    Minecraft.getInstance().stop();
                }
            }
        }
    }

    @Override
    public void removed() {
        if (renderer != null) renderer.close();
        renderer = null;
    }
}
