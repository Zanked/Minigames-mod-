package com.example.miniconsole.fps.core.mesh;

import com.example.miniconsole.fps.core.world.Material;

/** Примитивы low-poly: коробки (в т.ч. со скосом), призмы/цилиндры, конусы, сферы, клинья. */
public final class Shapes {
    private Shapes() {}

    public static final int TOP = 1, BOTTOM = 2, NORTH = 4, SOUTH = 8, WEST = 16, EAST = 32, ALL = 63;

    /** Коробка. Грани: north = -Z, south = +Z, west = -X, east = +X. */
    public static void box(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, Material mat, int faces) {
        if ((faces & TOP) != 0) m.quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, rgb, mat);
        if ((faces & BOTTOM) != 0) m.quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, rgb, mat);
        if ((faces & NORTH) != 0) m.quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, rgb, mat);
        if ((faces & SOUTH) != 0) m.quad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, rgb, mat);
        if ((faces & WEST) != 0) m.quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, rgb, mat);
        if ((faces & EAST) != 0) m.quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, rgb, mat);
    }

    public static void box(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, Material mat) {
        box(m, x0, y0, z0, x1, y1, z1, rgb, mat, ALL);
    }

    /** Коробка по центру и размерам. */
    public static void cbox(Mesh m, float cx, float cy, float cz, float w, float h, float d, int rgb, Material mat) {
        box(m, cx - w / 2, cy - h / 2, cz - d / 2, cx + w / 2, cy + h / 2, cz + d / 2, rgb, mat, ALL);
    }

    /** Коробка со скошенными вертикальными рёбрами (выглядит мягче, «мило»). */
    public static void bevelBox(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, float bev, int rgb, Material mat) {
        float b = Math.min(bev, Math.min((x1 - x0), (z1 - z0)) * 0.45f);
        float bt = Math.min(bev, (y1 - y0) * 0.45f);
        // восьмиугольная призма + скошенный верх
        float[] xs = {x0 + b, x1 - b, x1, x1, x1 - b, x0 + b, x0, x0};
        float[] zs = {z0, z0, z0 + b, z1 - b, z1, z1, z1 - b, z0 + b};
        float yt = y1 - bt;
        float ix0 = x0 + b, ix1 = x1 - b, iz0 = z0 + b, iz1 = z1 - b;
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            m.quad(xs[i], y0, zs[i], xs[i], yt, zs[i], xs[j], yt, zs[j], xs[j], y0, zs[j], rgb, mat);
        }
        // верхняя фаска: внешний 8-угольник на yt -> внутренний прямоугольник на y1
        float[] ixs = {ix0, ix1, ix1, ix1, ix1, ix0, ix0, ix0};
        float[] izs = {iz0, iz0, iz0, iz1, iz1, iz1, iz1, iz0};
        for (int i = 0; i < 8; i++) {
            int j = (i + 1) % 8;
            m.quad(xs[i], yt, zs[i], ixs[i], y1, izs[i], ixs[j], y1, izs[j], xs[j], yt, zs[j], rgb, mat);
        }
        m.quad(ix0, y1, iz0, ix0, y1, iz1, ix1, y1, iz1, ix1, y1, iz0, rgb, mat);
        // дно
        for (int i = 1; i < 7; i++) m.tri(xs[0], y0, zs[0], xs[i], y0, zs[i], xs[i + 1], y0, zs[i + 1], rgb, mat);
    }

    /** Призма/усечённый конус по оси Y: радиусы снизу и сверху, n сторон. */
    public static void cylinder(Mesh m, float cx, float y0, float cz, float r0, float r1, float h, int n, int rgb, Material mat, boolean caps) {
        float y1 = y0 + h;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            if (r1 > 1e-4f) {
                m.quad(cx + c0 * r0, y0, cz + s0 * r0, cx + c0 * r1, y1, cz + s0 * r1, cx + c1 * r1, y1, cz + s1 * r1,
                        cx + c1 * r0, y0, cz + s1 * r0, rgb, mat);
            } else {
                m.tri(cx + c0 * r0, y0, cz + s0 * r0, cx, y1, cz, cx + c1 * r0, y0, cz + s1 * r0, rgb, mat);
            }
            if (caps) {
                if (r1 > 1e-4f) m.tri(cx, y1, cz, cx + c1 * r1, y1, cz + s1 * r1, cx + c0 * r1, y1, cz + s0 * r1, rgb, mat);
                m.tri(cx, y0, cz, cx + c0 * r0, y0, cz + s0 * r0, cx + c1 * r0, y0, cz + s1 * r0, rgb, mat);
            }
        }
    }

    /** Цилиндр вдоль оси Z (для стволов, бочек на боку и т.п.). */
    public static void tubeZ(Mesh m, float cx, float cy, float z0, float z1, float r, int n, int rgb, Material mat) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            float c0 = (float) Math.cos(a0) * r, s0 = (float) Math.sin(a0) * r, c1 = (float) Math.cos(a1) * r, s1 = (float) Math.sin(a1) * r;
            m.quad(cx + c0, cy + s0, z0, cx + c1, cy + s1, z0, cx + c1, cy + s1, z1, cx + c0, cy + s0, z1, rgb, mat);
            m.tri(cx, cy, z0, cx + c1, cy + s1, z0, cx + c0, cy + s0, z0, rgb, mat);
            m.tri(cx, cy, z1, cx + c0, cy + s0, z1, cx + c1, cy + s1, z1, rgb, mat);
        }
    }

    /** Икосфера (уровень детализации 0 или 1), со сжатием по осям. */
    public static void sphere(Mesh m, float cx, float cy, float cz, float rx, float ry, float rz, int detail, int rgb, Material mat) {
        float t = (float) ((1 + Math.sqrt(5)) / 2);
        float[][] vs = {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
                {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        int[][] fs = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
                {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        for (float[] v : vs) {
            float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            v[0] /= l; v[1] /= l; v[2] /= l;
        }
        for (int[] f : fs) {
            if (detail <= 0) {
                emit(m, vs[f[0]], vs[f[1]], vs[f[2]], cx, cy, cz, rx, ry, rz, rgb, mat);
            } else {
                float[] a = vs[f[0]], b = vs[f[1]], c = vs[f[2]];
                float[] ab = mid(a, b), bc = mid(b, c), ca = mid(c, a);
                emit(m, a, ab, ca, cx, cy, cz, rx, ry, rz, rgb, mat);
                emit(m, b, bc, ab, cx, cy, cz, rx, ry, rz, rgb, mat);
                emit(m, c, ca, bc, cx, cy, cz, rx, ry, rz, rgb, mat);
                emit(m, ab, bc, ca, cx, cy, cz, rx, ry, rz, rgb, mat);
            }
        }
    }

    private static float[] mid(float[] a, float[] b) {
        float x = a[0] + b[0], y = a[1] + b[1], z = a[2] + b[2];
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    private static void emit(Mesh m, float[] a, float[] b, float[] c, float cx, float cy, float cz, float rx, float ry, float rz, int rgb, Material mat) {
        m.tri(cx + a[0] * rx, cy + a[1] * ry, cz + a[2] * rz, cx + b[0] * rx, cy + b[1] * ry, cz + b[2] * rz,
                cx + c[0] * rx, cy + c[1] * ry, cz + c[2] * rz, rgb, mat);
    }

    /** Клин: прямоугольное основание, верх поднимается вдоль Z от y0 (z0) до y1 (z1). */
    public static void wedgeZ(Mesh m, float x0, float z0, float x1, float z1, float base, float y0, float y1, int rgb, Material mat) {
        m.quad(x0, y0, z0, x0, y1, z1, x1, y1, z1, x1, y0, z0, rgb, mat); // верх
        m.quad(x1, base, z1, x1, y1, z1, x0, y1, z1, x0, base, z1, rgb, mat); // высокий торец
        if (y0 > base + 1e-3f) m.quad(x0, base, z0, x0, y0, z0, x1, y0, z0, x1, base, z0, rgb, mat);
        m.quad(x0, base, z1, x0, y1, z1, x0, y0, z0, x0, base, z0, rgb, mat); // запад
        m.quad(x1, base, z0, x1, y0, z0, x1, y1, z1, x1, base, z1, rgb, mat); // восток
    }

    /** Клин вдоль X: верх от y0 (x0) до y1 (x1). */
    public static void wedgeX(Mesh m, float x0, float z0, float x1, float z1, float base, float y0, float y1, int rgb, Material mat) {
        m.quad(x0, y0, z1, x1, y1, z1, x1, y1, z0, x0, y0, z0, rgb, mat);
        m.quad(x1, base, z0, x1, y1, z0, x1, y1, z1, x1, base, z1, rgb, mat);
        if (y0 > base + 1e-3f) m.quad(x0, base, z1, x0, y0, z1, x0, y0, z0, x0, base, z0, rgb, mat);
        m.quad(x0, base, z0, x0, y0, z0, x1, y1, z0, x1, base, z0, rgb, mat);
        m.quad(x1, base, z1, x1, y1, z1, x0, y0, z1, x0, base, z1, rgb, mat);
    }

    /** Двускатная крыша вдоль X (конёк параллелен X). */
    public static void gableX(Mesh m, float x0, float z0, float x1, float z1, float y0, float h, int rgb, Material mat) {
        float zm = (z0 + z1) / 2;
        m.quad(x0, y0, z0, x0, y0 + h, zm, x1, y0 + h, zm, x1, y0, z0, rgb, mat);
        m.quad(x1, y0, z1, x1, y0 + h, zm, x0, y0 + h, zm, x0, y0, z1, rgb, mat);
        m.tri(x0, y0, z1, x0, y0 + h, zm, x0, y0, z0, rgb, mat);
        m.tri(x1, y0, z0, x1, y0 + h, zm, x1, y0, z1, rgb, mat);
    }

    /** Купол: полусфера из колец. */
    public static void dome(Mesh m, float cx, float y0, float cz, float r, int seg, int rings, int rgb, Material mat) {
        for (int j = 0; j < rings; j++) {
            double p0 = Math.PI / 2 * j / rings, p1 = Math.PI / 2 * (j + 1) / rings;
            float r0 = (float) Math.cos(p0) * r, r1 = (float) Math.cos(p1) * r;
            float h0 = (float) Math.sin(p0) * r, h1 = (float) Math.sin(p1) * r;
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                if (j == rings - 1) {
                    m.tri(cx + c0 * r0, y0 + h0, cz + s0 * r0, cx, y0 + r, cz, cx + c1 * r0, y0 + h0, cz + s1 * r0, rgb, mat);
                } else {
                    m.quad(cx + c0 * r0, y0 + h0, cz + s0 * r0, cx + c0 * r1, y0 + h1, cz + s0 * r1,
                            cx + c1 * r1, y0 + h1, cz + s1 * r1, cx + c1 * r0, y0 + h0, cz + s1 * r0, rgb, mat);
                }
            }
        }
    }
}
