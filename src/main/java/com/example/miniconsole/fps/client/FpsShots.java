package com.example.miniconsole.fps.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.slf4j.Logger;

import java.util.Base64;

/** Снимки экрана для проверки в CI: уменьшаются и печатаются в лог кусками base64. */
public final class FpsShots {
    private FpsShots() {}

    private static final Logger LOG = LogUtils.getLogger();

    public static boolean enabled() {
        return "shots".equals(System.getProperty("miniconsole.fpstest"));
    }

    public static void capture(String name) {
        try (NativeImage full = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            int w = 800, h = Math.round(800f * full.getHeight() / full.getWidth());
            try (NativeImage small = new NativeImage(w, h, false)) {
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        float fx = (x + 0.5f) * full.getWidth() / w, fy = (y + 0.5f) * full.getHeight() / h;
                        int r = 0, g = 0, b = 0;
                        for (int k = 0; k < 4; k++) {
                            int sx = Math.min(full.getWidth() - 1, (int) (fx + (k % 2 == 0 ? -0.4f : 0.4f)));
                            int sy = Math.min(full.getHeight() - 1, (int) (fy + (k < 2 ? -0.4f : 0.4f)));
                            int c = full.getPixelRGBA(sx, sy);
                            r += c & 255;
                            g += (c >> 8) & 255;
                            b += (c >> 16) & 255;
                        }
                        // квантуем до 6 бит на канал — PNG становится заметно меньше
                        r = (r / 4) & 0xFC;
                        g = (g / 4) & 0xFC;
                        b = (b / 4) & 0xFC;
                        small.setPixelRGBA(x, y, 0xFF000000 | (b << 16) | (g << 8) | r);
                    }
                }
                byte[] png = small.asByteArray();
                String s = Base64.getEncoder().encodeToString(png);
                int chunk = 6000, n = (s.length() + chunk - 1) / chunk;
                for (int i = 0; i < n; i++) {
                    LOG.info("FPSSHOT {} {}/{} {}", name, i + 1, n, s.substring(i * chunk, Math.min(s.length(), (i + 1) * chunk)));
                }
                LOG.info("FPSSHOT-DONE {} bytes={}", name, png.length);
            }
        } catch (Exception e) {
            LOG.error("FPSSHOT failed", e);
        }
    }
}
