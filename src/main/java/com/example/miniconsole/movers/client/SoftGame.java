package com.example.miniconsole.movers.client;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.movers.FCanvas;
import com.example.miniconsole.movers.MAudio;
import com.example.miniconsole.movers.MSoft;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Связка игр на программном 3D-движке («Лапки прочь!», «Хлопушки») с Minecraft. Кадр рисуется в полном разрешении окна
 * (пиксель кадра = пиксель экрана, без пикселизации); если компьютер не успевает, разрешение плавно снижается и кадр
 * растягивается со сглаживанием. Интерфейс — шрифтом Minecraft, длинный текст обрезается «...» и переносится.
 */
public abstract class SoftGame {
    protected MSoft ui;
    private long lastMs;
    private boolean prevMouse;
    private boolean grabbed;
    private final float[] md = new float[2];

    private DynamicTexture tex;
    private ResourceLocation texId;
    private int texW;
    private int texH;
    private int[] rowBuf = new int[1024];

    private Loop music;
    private String musicId = "";
    private volatile long lastFrameWall;

    /** Доля полного разрешения (0.5..1): подстраивается под скорость компьютера. */
    private float quality = 1.0F;
    private float frameMs = 8.0F;

    protected abstract MSoft make(MAudio audio, String playerName);

    protected abstract Map<String, ? extends Supplier<SoundEvent>> sounds();

    protected abstract boolean soundOn();

    protected abstract boolean musicOn();

    protected abstract void onOpen();

    protected abstract void save();

    protected abstract void addPlayMs(long ms);

    protected abstract String slotName();

    boolean exitRequested() {
        boolean e = ui != null && ui.exitRequested();
        if (e) {
            stopMusic();
        }
        return e;
    }

    void opened(long nowMs) {
        onOpen();
        lastMs = nowMs;
        if (ui == null) {
            Minecraft mc = Minecraft.getInstance();
            String name = mc.player != null ? mc.player.getGameProfile().getName() : "";
            ui = make(new MAudio() {
                @Override
                public void sfx(String id, float pitch, float vol) {
                    playSfx(id, pitch, vol);
                }

                @Override
                public void music(String id) {
                    playMusic(id);
                }
            }, name);
        }
    }

    void closed() {
        if (grabbed) {
            grabbed = false;
            com.example.miniconsole.diner.BunnyMouse.release();
        }
        if (ui != null) {
            ui.closed();
        }
        stopMusic();
        save();
        if (tex != null) {
            Minecraft.getInstance().getTextureManager().release(texId);
            tex = null;
        }
    }

    void render(GuiGraphics g, int w, int h, int mouseX, int mouseY, long nowMs) {
        if (ui == null) {
            opened(nowMs);
        }
        lastFrameWall = Util.getMillis();
        float dt = Math.min(0.1F, Math.max(0.0F, (nowMs - lastMs) / 1000.0F));
        lastMs = nowMs;
        long win = Minecraft.getInstance().getWindow().getWindow();
        boolean mouse = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (ui.wantsKeys()) {
            // WASD и стрелки — одно и то же
            ui.keys(down(win, 87) || down(win, 265), down(win, 65) || down(win, 263),
                    down(win, 83) || down(win, 264), down(win, 68) || down(win, 262),
                    down(win, 340) || down(win, 344));
        } else {
            ui.keys(false, false, false, false, false);
        }
        // игра от первого лица: курсор спрятан, мышь крутит взгляд, ЛКМ — действие
        if (ui.mouseLook()) {
            if (!com.example.miniconsole.diner.BunnyMouse.captured()) {
                com.example.miniconsole.diner.BunnyMouse.capture(w / 2.0, h / 2.0);
            }
            com.example.miniconsole.diner.BunnyMouse.delta(md);
            ui.look(md[0], md[1]);
            ui.space(down(win, 32));
            if (mouse && !prevMouse) {
                ui.mouseGrab();
            }
            grabbed = true;
        } else if (grabbed) {
            grabbed = false;
            ui.space(false);
            com.example.miniconsole.diner.BunnyMouse.release();
        }
        prevMouse = mouse;
        float gs = (float) Minecraft.getInstance().getWindow().getGuiScale();
        ui.pixelScale(gs * quality);
        RenderSystem.enableBlend();
        g.fill(0, 0, w, h, 0xFF2A2440);
        long t0 = System.nanoTime();
        ui.frame(new Canvas(g, w, h, mouseX, mouseY, mouse), dt);
        adapt((System.nanoTime() - t0) / 1.0E6F);
        if (ui.inMatch()) {
            addPlayMs((long) (dt * 1000.0F));
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Кадр дольше ~14 мс — чуть меньше пикселей; быстро — понемногу обратно к полному разрешению. */
    private void adapt(float ms) {
        frameMs += (ms - frameMs) * 0.1F;
        if (frameMs > 14.0F && quality > 0.4F) {
            quality = Math.max(0.4F, quality - (frameMs > 22.0F ? 0.1F : 0.05F));
            frameMs = 10.0F;
        } else if (frameMs < 7.0F && quality < 1.0F) {
            quality = Math.min(1.0F, quality + 0.01F);
        }
    }

    private static boolean down(long win, int key) {
        return InputConstants.isKeyDown(win, key);
    }

    void scrolled(double dy) {
        if (ui != null) {
            ui.scrolled(dy);
        }
    }

    void typed(char ch) {
        if (ui != null) {
            ui.typed(ch);
        }
    }

    void key(int keyCode) {
        if (ui != null) {
            ui.key(keyCode);
        }
    }

    // ------------------------------------------------------------------ холст
    private static Font fnt() {
        return Minecraft.getInstance().font;
    }

    static String ell(String s, int maxW) {
        Font f = fnt();
        if (f.width(s) <= maxW) {
            return s;
        }
        return f.plainSubstrByWidth(s, Math.max(0, maxW - f.width("..."))) + "...";
    }

    static List<String> wrapLines(String text, int maxW) {
        Font font = fnt();
        List<String> out = new ArrayList<>();
        for (String para : text.split("\\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String tryLine = line.length() == 0 ? word : line + " " + word;
                if (font.width(tryLine) <= maxW) {
                    line = new StringBuilder(tryLine);
                    continue;
                }
                if (line.length() > 0) {
                    out.add(line.toString());
                    line = new StringBuilder();
                }
                String rest = word;
                while (font.width(rest) > maxW && rest.length() > 1) {
                    String part = font.plainSubstrByWidth(rest, maxW);
                    if (part.isEmpty()) {
                        break;
                    }
                    out.add(part);
                    rest = rest.substring(part.length());
                }
                line = new StringBuilder(rest);
            }
            out.add(line.toString());
        }
        return out;
    }

    private final class Canvas implements FCanvas {
        private final GuiGraphics g;
        private final int w;
        private final int h;
        private final int mx;
        private final int my;
        private final boolean md;

        Canvas(GuiGraphics g, int w, int h, int mx, int my, boolean md) {
            this.g = g;
            this.w = w;
            this.h = h;
            this.mx = mx;
            this.my = my;
            this.md = md;
        }

        @Override
        public int w() {
            return w;
        }

        @Override
        public int h() {
            return h;
        }

        @Override
        public void fill(int x, int y, int fw, int fh, int argb) {
            if (fw > 0 && fh > 0) {
                g.fill(x, y, x + fw, y + fh, argb);
            }
        }

        @Override
        public void text(String s, int x, int y, int argb) {
            g.drawString(fnt(), s, x, y, argb, false);
        }

        @Override
        public void shade(String s, int x, int y, int argb) {
            g.drawString(fnt(), s, x, y, argb, true);
        }

        @Override
        public int tw(String s) {
            return fnt().width(s);
        }

        @Override
        public String ell(String s, int maxW) {
            return SoftGame.ell(s, maxW);
        }

        @Override
        public List<String> wrap(String s, int maxW) {
            return wrapLines(s, maxW);
        }

        @Override
        public void big(String s, int cx, int y, float k, int argb) {
            g.pose().pushPose();
            g.pose().translate(cx, y, 0.0F);
            g.pose().scale(k, k, 1.0F);
            g.drawString(fnt(), s, -fnt().width(s) / 2, 0, argb, false);
            g.pose().popPose();
        }

        @Override
        public void pixels(int slot, int[] px, int pw, int ph, int x, int y, int dw, int dh) {
            if (slot != 0 || pw <= 0 || ph <= 0) {
                return;
            }
            upload(px, pw, ph);
            if (tex != null) {
                g.blit(texId, x, y, dw, dh, 0.0F, 0.0F, pw, ph, texW, texH);
            }
        }

        @Override
        public void sprite(int[] px, int sw, int sh, int x, int y, int scale) {
            for (int yy = 0; yy < sh; yy++) {
                for (int xx = 0; xx < sw; xx++) {
                    int c = px[yy * sw + xx];
                    if (c != 0) {
                        g.fill(x + xx * scale, y + yy * scale, x + (xx + 1) * scale, y + (yy + 1) * scale, c);
                    }
                }
            }
        }

        @Override
        public int mx() {
            return mx;
        }

        @Override
        public int my() {
            return my;
        }

        @Override
        public boolean down() {
            return md;
        }
    }

    // ------------------------------------------------------------------ кадр в видеокарту
    private void upload(int[] px, int pw, int ph) {
        // текстура с запасом (кратно 256), пересоздаётся только если окно стало больше
        if (tex == null || pw + 1 > texW || ph + 1 > texH) {
            Minecraft mc = Minecraft.getInstance();
            if (tex != null) {
                mc.getTextureManager().release(texId);
            }
            texW = Math.max(256, ((pw + 1 + 255) / 256) * 256);
            texH = Math.max(256, ((ph + 1 + 255) / 256) * 256);
            tex = new DynamicTexture(new NativeImage(texW, texH, false));
            texId = ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, slotName() + "_frame");
            mc.getTextureManager().register(texId, tex);
            tex.setFilter(true, false);
        }
        NativeImage img = tex.getPixels();
        if (img == null) {
            return;
        }
        int w = pw;
        int h = ph;
        // повтор последнего столбца/строки, чтобы сглаживание не тянуло чёрный с края
        int cw = Math.min(texW, w + 1);
        int ch = Math.min(texH, h + 1);
        if (rowBuf.length < texW) {
            rowBuf = new int[texW];
        }
        long ptr = pointer(img);
        java.nio.IntBuffer mem = ptr != 0L ? org.lwjgl.system.MemoryUtil.memIntBuffer(ptr, texW * texH) : null;
        int[] rb = rowBuf;
        for (int y = 0; y < ch; y++) {
            int row = Math.min(y, h - 1) * pw;
            for (int x = 0; x < w; x++) {
                int p = px[row + x];
                // ARGB → ABGR (порядок NativeImage), кадр всегда непрозрачный
                rb[x] = 0xFF000000 | (p & 0x0000FF00) | ((p & 0xFF) << 16) | ((p >> 16) & 0xFF);
            }
            rb[w] = rb[w - 1];
            if (mem != null) {
                mem.position(y * texW);
                mem.put(rb, 0, cw);
            } else {
                for (int x = 0; x < cw; x++) {
                    img.setPixelRGBA(x, y, rb[x]);
                }
            }
        }
        if (!uploadPart(img, cw, ch)) {
            tex.upload();
        }
    }

    private static java.lang.reflect.Field PIXELS;
    private static java.lang.reflect.Method UPLOAD9;
    private static boolean looked;

    private static void look() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            java.lang.reflect.Field f = NativeImage.class.getDeclaredField("pixels");
            if (f.getType() == long.class) {
                f.setAccessible(true);
                PIXELS = f;
            }
        } catch (Throwable ignored) {
            PIXELS = null;
        }
        try {
            UPLOAD9 = NativeImage.class.getMethod("upload", int.class, int.class, int.class, int.class, int.class, int.class, int.class,
                    boolean.class, boolean.class);
        } catch (Throwable ignored) {
            UPLOAD9 = null;
        }
    }

    private static long pointer(NativeImage img) {
        look();
        if (PIXELS == null) {
            return 0L;
        }
        try {
            return PIXELS.getLong(img);
        } catch (Throwable e) {
            PIXELS = null;
            return 0L;
        }
    }

    /** В видеокарту — только занятый кусок текстуры. */
    private boolean uploadPart(NativeImage img, int w, int h) {
        look();
        if (UPLOAD9 == null) {
            return false;
        }
        try {
            tex.bind();
            UPLOAD9.invoke(img, 0, 0, 0, 0, 0, w, h, false, false);
            tex.setFilter(true, false);
            return true;
        } catch (Throwable e) {
            UPLOAD9 = null;
            return false;
        }
    }

    // ------------------------------------------------------------------ звук
    private void playSfx(String id, float pitch, float vol) {
        if (!soundOn() || vol <= 0.01F) {
            return;
        }
        Supplier<SoundEvent> h = sounds().get(id);
        if (h != null) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(h.get(),
                    Math.max(0.5F, Math.min(2.0F, pitch)), Math.min(1.0F, vol)));
        }
    }

    private void playMusic(String id) {
        if (id == null) {
            id = "";
        }
        if (!musicOn() || id.isEmpty()) {
            if (music != null) {
                music.target = 0.0F;
            }
            musicId = "";
            return;
        }
        if (id.equals(musicId) && music != null && !music.isStopped()) {
            music.target = 0.28F;
            return;
        }
        stopMusic();
        Supplier<SoundEvent> h = sounds().get(id);
        if (h == null) {
            return;
        }
        music = new Loop(h.get());
        music.target = 0.28F;
        musicId = id;
        Minecraft.getInstance().getSoundManager().play(music);
    }

    private void stopMusic() {
        if (music != null) {
            music.halt();
            Minecraft.getInstance().getSoundManager().stop(music);
            music = null;
        }
        musicId = "";
    }

    /** Петля музыки: плавно меняет громкость и гаснет сама, если игра перестала рисоваться. */
    private final class Loop extends AbstractTickableSoundInstance {
        float target;

        Loop(SoundEvent ev) {
            super(ev, SoundSource.MASTER, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            float t = Util.getMillis() - lastFrameWall > 500L ? 0.0F : target;
            volume += (t - volume) * 0.1F;
            if (t == 0.0F && volume < 0.01F) {
                stop();
            }
        }

        void halt() {
            stop();
        }
    }
}
