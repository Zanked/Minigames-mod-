package com.example.miniconsole.diner;

/**
 * Маленькая текстура для программного рендера BUNNY'S DINER: ARGB, стороны — степени двойки (повтор через маску).
 * Альфа 0 у пикселя — «дырка» для режима вырезки (неон, решётки).
 */
final class Tex {
    final int w;
    final int h;
    final int wm;
    final int hm;
    final int shift;
    final int[] p;

    Tex(int w, int h) {
        if (Integer.bitCount(w) != 1 || Integer.bitCount(h) != 1) {
            throw new IllegalArgumentException("texture size must be a power of two: " + w + "x" + h);
        }
        this.w = w;
        this.h = h;
        this.wm = w - 1;
        this.hm = h - 1;
        this.shift = Integer.numberOfTrailingZeros(w);
        this.p = new int[w * h];
    }

    /** Сколько уменьшенных копий держим (1/2, 1/4, 1/8): вдали текстура не рябит и не «искрит». */
    static final int LEVELS = 4;
    private int[][] mp;
    private int[] ms;
    private int[] mw;
    private int[] mh;
    private boolean dirty = true;

    /** Пиксели уровня L (0 — сама текстура). Уровни собираются при первом обращении и после правок. */
    int[] level(int l) {
        if (dirty || mp == null) {
            buildMips();
        }
        return mp[l];
    }

    int levelShift(int l) {
        return ms[l];
    }

    int levelWm(int l) {
        return mw[l];
    }

    int levelHm(int l) {
        return mh[l];
    }

    private void buildMips() {
        mp = new int[LEVELS][];
        ms = new int[LEVELS];
        mw = new int[LEVELS];
        mh = new int[LEVELS];
        mp[0] = p;
        ms[0] = shift;
        mw[0] = wm;
        mh[0] = hm;
        int cw = w;
        int ch = h;
        for (int l = 1; l < LEVELS; l++) {
            int[] src = mp[l - 1];
            int sw = cw;
            int sh = ch;
            int sshift = ms[l - 1];
            cw = Math.max(1, cw >> 1);
            ch = Math.max(1, ch >> 1);
            int[] dst = new int[cw * ch];
            int dshift = Integer.numberOfTrailingZeros(cw);
            for (int y = 0; y < ch; y++) {
                for (int x = 0; x < cw; x++) {
                    int a = 0;
                    int r = 0;
                    int g = 0;
                    int b = 0;
                    for (int k = 0; k < 4; k++) {
                        int sx = Math.min(sw - 1, x * 2 + (k & 1));
                        int sy = Math.min(sh - 1, y * 2 + (k >> 1));
                        int c = src[(sy << sshift) | sx];
                        int ca = c >>> 24;
                        a += ca;
                        // цвет взвешиваем по альфе, чтобы у вырезанных краёв не было тёмной каймы
                        r += ((c >> 16) & 255) * ca;
                        g += ((c >> 8) & 255) * ca;
                        b += (c & 255) * ca;
                    }
                    int oc;
                    if (a == 0) {
                        oc = 0;
                    } else {
                        oc = ((a >> 2) << 24) | ((r / a) << 16) | ((g / a) << 8) | (b / a);
                    }
                    dst[(y << dshift) | x] = oc;
                }
            }
            mp[l] = dst;
            ms[l] = dshift;
            mw[l] = cw - 1;
            mh[l] = ch - 1;
        }
        dirty = false;
    }

    int get(int u, int v) {
        return p[((v & hm) << shift) | (u & wm)];
    }

    void set(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < w && y < h) {
            p[(y << shift) | x] = c;
            dirty = true;
        }
    }

    void fill(int c) {
        java.util.Arrays.fill(p, c);
        dirty = true;
    }

    void rect(int x, int y, int rw, int rh, int c) {
        for (int yy = y; yy < y + rh; yy++) {
            for (int xx = x; xx < x + rw; xx++) {
                set(xx, yy, c);
            }
        }
    }
}
