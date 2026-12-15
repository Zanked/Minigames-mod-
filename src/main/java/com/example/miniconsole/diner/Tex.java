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

    int get(int u, int v) {
        return p[((v & hm) << shift) | (u & wm)];
    }

    void set(int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < w && y < h) {
            p[(y << shift) | x] = c;
        }
    }

    void fill(int c) {
        java.util.Arrays.fill(p, c);
    }

    void rect(int x, int y, int rw, int rh, int c) {
        for (int yy = y; yy < y + rh; yy++) {
            for (int xx = x; xx < x + rw; xx++) {
                set(xx, yy, c);
            }
        }
    }
}
