package com.example.miniconsole.movers;

import java.util.List;

/**
 * Куда рисует интерфейс «Пушистого экипажа». В игре это GuiGraphics Minecraft (один шрифт ОС на весь текст), в проверках —
 * картинка Java2D. Координаты — в пикселях интерфейса окна игры, (0, 0) — левый верхний угол.
 */
public interface FCanvas {
    int w();

    int h();

    void fill(int x, int y, int w, int h, int argb);

    /** Текст без тени (на светлых панелях), высота строки 9. */
    void text(String s, int x, int y, int argb);

    /** Текст с тенью (поверх мира и тёмных экранов). */
    void shade(String s, int x, int y, int argb);

    int tw(String s);

    /** Обрезать до ширины с «...». */
    String ell(String s, int maxW);

    List<String> wrap(String s, int maxW);

    /** Крупный текст без тени, увеличенный в k раз, по центру cx. */
    void big(String s, int cx, int y, float k, int argb);

    /** Пиксели мира/камеры, растянутые в прямоугольник. slot — какая из текстур (0 — мир, 1..4 — камеры, 5 — карта). */
    void pixels(int slot, int[] px, int pw, int ph, int x, int y, int w, int h);

    /** Спрайт (0 — прозрачно) с целым увеличением. */
    void sprite(int[] px, int sw, int sh, int x, int y, int scale);

    int mx();

    int my();

    boolean down();
}
