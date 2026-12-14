package com.example.miniconsole.fps.client;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.fps.app.App;
import com.example.miniconsole.fps.app.Platform;
import com.example.miniconsole.fps.app.Settings;
import com.example.miniconsole.fps.app.ui.FontData;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * Полноэкранная 3D-игра «Пушистый страйк» поверх Minecraft. Экран передаёт игре ввод (клавиатура, мышь
 * с захватом курсора), рисует 3D-сцену своим рендером и интерфейс своим шейдером. Пока экран открыт,
 * мир Minecraft не рисуется (экономия видеокарты) и одиночная игра стоит на паузе.
 */
public class FpsScreen extends Screen implements Platform {
    private static final Logger LOG = LogUtils.getLogger();
    private App app;
    private FpsRenderer renderer;
    private MapData rendererMap;
    private UiGl uiGl;
    private AlSounds sounds;
    private IconAtlas icons;
    private long lastNanos;
    private double lastMx, lastMy;
    private boolean locked;
    private String error;
    final FpsAutotest test;

    private static final Icons NO_ICONS = new Icons() {
        public float[] weapon(Weapon w, int skin) { return null; }
        public float[] portrait(Player p) { return null; }
        public float[] minimap() { return null; }
        public float[] preview(int slot, Player p, Weapon w, int skin, float spin, int pxW, int pxH) { return null; }
    };

    public FpsScreen(boolean autotest) {
        super(Component.literal("Fluffy Strike"));
        test = autotest ? new FpsAutotest() : null;
    }

    @Override
    protected void init() {
        lastNanos = System.nanoTime();
        FpsClientHooks.active = true;
        if (app != null || error != null) return;
        try {
            var rm = Minecraft.getInstance().getResourceManager();
            FontData font;
            try (InputStream in = rm.getResource(rl("fps/font/ui.txt")).orElseThrow().open()) {
                font = new FontData(in);
            }
            NativeImage img;
            try (InputStream in = rm.getResource(rl("fps/font/ui.png")).orElseThrow().open()) {
                img = NativeImage.read(in);
            }
            uiGl = new UiGl(img);
            sounds = new AlSounds();
            app = new App(this, font);
            LOG.info("Fluffy Strike started");
        } catch (Throwable t) {
            error = t.toString();
            LOG.error("Fluffy Strike failed to start", t);
        }
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, path);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // фон рисует сама игра
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (error != null || app == null) {
            g.fill(0, 0, width, height, 0xFF1A2030);
            g.drawCenteredString(font, "Fluffy Strike: " + (error == null ? "..." : error), width / 2, height / 2, 0xFFFFFF);
            return;
        }
        if (!FpsShaders.ready()) {
            g.fill(0, 0, width, height, 0xFF1A2030);
            g.drawCenteredString(font, "Fluffy Strike: shaders " + (FpsShaders.error == null ? "loading" : FpsShaders.error), width / 2, height / 2, 0xFFFFFF);
            return;
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        Window win = minecraft.getWindow();
        int fbW = win.getWidth(), fbH = win.getHeight();
        if (fbW < 32 || fbH < 32) return; // окно свёрнуто
        double cx = minecraft.mouseHandler.xpos(), cy = minecraft.mouseHandler.ypos();
        if (locked) app.mouseMoved((float) (cx - lastMx), (float) (cy - lastMy));
        lastMx = cx;
        lastMy = cy;
        float kx = fbW / (float) Math.max(1, win.getScreenWidth()), ky = fbH / (float) Math.max(1, win.getScreenHeight());
        if (!locked) app.cursor((float) (cx * kx), (float) (cy * ky));
        if (!minecraft.isWindowActive() && test == null) app.focusLost();
        if (test != null) test.before(this, app);
        sounds.tick(dt);
        MapData map = app.map();
        if (map != null && rendererMap != map) {
            if (renderer != null) renderer.close();
            if (icons != null) icons.close();
            renderer = new FpsRenderer(map);
            icons = new IconAtlas(map);
            rendererMap = map;
        }
        long t0 = System.nanoTime();
        boolean want3D = app.frame(dt, fbW, fbH);
        long t1 = System.nanoTime();
        if (want3D && renderer != null) {
            Settings st = app.settings;
            renderer.setQuality(st.shadows, st.renderScale, st.fxaa);
            renderer.render(app.frame);
        } else {
            RenderSystem.clearColor(0.1f, 0.12f, 0.18f, 1f);
            RenderSystem.clear(16384, Minecraft.ON_OSX);
        }
        long t2 = System.nanoTime();
        if (icons != null) icons.flush();
        uiGl.draw(app.ui);
        app.endFrameInput();
        long t3 = System.nanoTime();
        if (test != null) test.after(this, app, (t1 - t0) / 1e6f, (t2 - t1) / 1e6f, (t3 - t2) / 1e6f);
    }

    // ================================================================== ввод

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (app != null) app.key(key, true, false);
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (app != null) app.key(key, false, false);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (app != null) app.charTyped(c);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (app != null) app.mouseButton(button, true);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (app != null) app.mouseButton(button, false);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (app != null) app.scroll((float) sy);
        return true;
    }

    @Override
    public void removed() {
        FpsClientHooks.active = false;
        if (locked) setCursorLocked(false);
        if (app != null) app.saveSettings();
        if (renderer != null) renderer.close();
        if (icons != null) icons.close();
        if (uiGl != null) uiGl.close();
        if (sounds != null) sounds.close();
        renderer = null;
        icons = null;
        uiGl = null;
        sounds = null;
        rendererMap = null;
        app = null;
    }

    // ================================================================== Platform

    @Override
    public boolean keyDown(int key) {
        if (test != null && test.keys.contains(key)) return true;
        return InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key);
    }

    @Override
    public boolean mouseDown(int button) {
        if (test != null && test.mouse[Math.max(0, Math.min(2, button))]) return true;
        return GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), button) == GLFW.GLFW_PRESS;
    }

    @Override
    public void setCursorLocked(boolean l) {
        locked = l;
        long h = minecraft.getWindow().getWindow();
        if (test == null) {
            if (l) GLFW.glfwSetInputMode(h, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
            else {
                GLFW.glfwSetInputMode(h, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
                Window w = minecraft.getWindow();
                GLFW.glfwSetCursorPos(h, w.getScreenWidth() / 2.0, w.getScreenHeight() / 2.0);
            }
        }
        lastMx = minecraft.mouseHandler.xpos();
        lastMy = minecraft.mouseHandler.ypos();
    }

    @Override
    public void exit() {
        minecraft.setScreen(null);
    }

    @Override
    public Sounds sounds() {
        return sounds;
    }

    @Override
    public Icons icons() {
        return icons != null ? icons : NO_ICONS;
    }

    @Override
    public boolean russianLocale() {
        String l = minecraft.options.languageCode;
        return l != null && (l.startsWith("ru") || l.startsWith("uk") || l.startsWith("be"));
    }

    @Override
    public String playerName() {
        return minecraft.getUser().getName();
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get().resolve("miniconsole");
    }

    @Override
    public void log(String s) {
        LOG.info(s);
    }
}
