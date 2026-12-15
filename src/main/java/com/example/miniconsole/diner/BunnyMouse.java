package com.example.miniconsole.diner;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Захват мыши для BUNNY'S DINER: пока идёт смена, курсор спрятан и мышь крутит камеру (как в обычной 3D-игре).
 * Курсор каждый кадр возвращается в центр окна игры, поэтому случайный клик не попадёт в кнопки Мяу OS.
 * Если игра перестала рисоваться (окно свернули, экран ПК закрыли), {@link #watchdog()} из тика клиента отпускает курсор.
 */
public final class BunnyMouse {
    private static boolean captured;
    private static long lastFrame;
    private static double cx;
    private static double cy;
    private static final double[] XS = new double[1];
    private static final double[] YS = new double[1];

    private BunnyMouse() {
    }

    public static boolean captured() {
        return captured;
    }

    /** Спрятать курсор и держать его в точке (guiX, guiY) — центр окна игры в координатах интерфейса. */
    public static void capture(double guiX, double guiY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isWindowActive()) {
            return;
        }
        Window w = mc.getWindow();
        long h = w.getWindow();
        cx = guiX * w.getScreenWidth() / Math.max(1, w.getGuiScaledWidth());
        cy = guiY * w.getScreenHeight() / Math.max(1, w.getGuiScaledHeight());
        GLFW.glfwSetInputMode(h, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
        GLFW.glfwSetCursorPos(h, cx, cy);
        captured = true;
        lastFrame = Util.getMillis();
    }

    /** Сдвиг мыши с прошлого кадра в пикселях окна {dx, dy}; курсор снова в центре. */
    public static void delta(float[] out) {
        out[0] = 0.0F;
        out[1] = 0.0F;
        lastFrame = Util.getMillis();
        if (!captured) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isWindowActive()) {
            release();
            return;
        }
        long h = mc.getWindow().getWindow();
        GLFW.glfwGetCursorPos(h, XS, YS);
        double dx = XS[0] - cx;
        double dy = YS[0] - cy;
        if (Math.abs(dx) > 400.0 || Math.abs(dy) > 400.0) {   // первый кадр после захвата или скачок окна
            dx = 0.0;
            dy = 0.0;
        }
        out[0] = (float) dx;
        out[1] = (float) dy;
        GLFW.glfwSetCursorPos(h, cx, cy);
    }

    /** Вернуть обычный курсор (в центр окна игры). */
    public static void release() {
        if (!captured) {
            return;
        }
        captured = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        if (mc.screen == null) {
            return;   // экран ПК уже закрыт: мышью снова управляет сам Minecraft
        }
        long h = mc.getWindow().getWindow();
        GLFW.glfwSetInputMode(h, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        GLFW.glfwSetCursorPos(h, cx, cy);
    }

    /** Вызывается каждый тик клиента: игра не рисовалась 0,3 с — курсор отпускается. */
    public static void watchdog() {
        if (captured && Util.getMillis() - lastFrame > 300L) {
            release();
        }
    }
}
