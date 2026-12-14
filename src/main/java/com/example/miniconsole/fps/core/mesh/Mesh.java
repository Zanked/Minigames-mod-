package com.example.miniconsole.fps.core.mesh;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.world.Material;

import java.util.Arrays;

/**
 * Треугольная сетка с плоским затенением (у каждой грани свои нормали — классический low-poly).
 * Вершина: позиция, цвет (альбедо), ветер (0..1, сила покачивания), нормаль, материал, AO, свет ламп.
 * Есть текущая матрица преобразования (перенос/поворот/масштаб) для удобной сборки моделей.
 */
public final class Mesh {
    public static final int STRIDE = 12; // x y z r g b wind nx ny nz mat|ao packed? -> mat, ao, lamp ниже
    // раскладка: 0 x,1 y,2 z,3 r,4 g,5 b,6 wind,7 nx,8 ny,9 nz,10 mat,11 ao ; lamp хранится отдельно
    public float[] v = new float[STRIDE * 3 * 256];
    public float[] lamp = new float[3 * 256];
    public int count; // вершин

    // текущая матрица 3x4
    private final float[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    private final float[][] stack = new float[16][12];
    private int sp;
    public float jitter = 0.035f; // разброс оттенка по граням
    public float wind;

    public void reset() {
        count = 0;
        identity();
        sp = 0;
        wind = 0;
    }

    public Mesh identity() {
        m[0] = 1; m[1] = 0; m[2] = 0; m[3] = 0;
        m[4] = 0; m[5] = 1; m[6] = 0; m[7] = 0;
        m[8] = 0; m[9] = 0; m[10] = 1; m[11] = 0;
        return this;
    }

    public Mesh push() {
        System.arraycopy(m, 0, stack[sp++], 0, 12);
        return this;
    }

    public Mesh pop() {
        System.arraycopy(stack[--sp], 0, m, 0, 12);
        return this;
    }

    public Mesh translate(float x, float y, float z) {
        m[3] += m[0] * x + m[1] * y + m[2] * z;
        m[7] += m[4] * x + m[5] * y + m[6] * z;
        m[11] += m[8] * x + m[9] * y + m[10] * z;
        return this;
    }

    public Mesh scale(float sx, float sy, float sz) {
        m[0] *= sx; m[4] *= sx; m[8] *= sx;
        m[1] *= sy; m[5] *= sy; m[9] *= sy;
        m[2] *= sz; m[6] *= sz; m[10] *= sz;
        return this;
    }

    /** Поворот вокруг Y (радианы). */
    public Mesh rotY(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float a0 = m[r * 4], a2 = m[r * 4 + 2];
            m[r * 4] = a0 * c - a2 * s;
            m[r * 4 + 2] = a0 * s + a2 * c;
        }
        return this;
    }

    public Mesh rotX(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float a1 = m[r * 4 + 1], a2 = m[r * 4 + 2];
            m[r * 4 + 1] = a1 * c + a2 * s;
            m[r * 4 + 2] = -a1 * s + a2 * c;
        }
        return this;
    }

    public Mesh rotZ(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float a0 = m[r * 4], a1 = m[r * 4 + 1];
            m[r * 4] = a0 * c + a1 * s;
            m[r * 4 + 1] = -a0 * s + a1 * c;
        }
        return this;
    }

    private void ensure(int more) {
        if ((count + more) * STRIDE > v.length) {
            int n = Math.max(v.length * 2, (count + more) * STRIDE);
            v = Arrays.copyOf(v, n);
            lamp = Arrays.copyOf(lamp, n / STRIDE);
        }
    }

    private final float[] p = new float[9];

    /** Треугольник (в локальных координатах; нормаль считается по грани после преобразования). */
    public void tri(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, int rgb, Material mat) {
        xf(ax, ay, az, 0);
        xf(bx, by, bz, 3);
        xf(cx, cy, cz, 6);
        float ux = p[3] - p[0], uy = p[4] - p[1], uz = p[5] - p[2];
        float wx = p[6] - p[0], wy = p[7] - p[1], wz = p[8] - p[2];
        float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9f) return;
        nx /= l; ny /= l; nz /= l;
        float j = Float.isNaN(fixedJitter)
                ? 1f + (MathUtil.hash((p[0] + p[3] + p[6]) * 0.33f, (p[1] + p[4] + p[7]) * 0.33f, (p[2] + p[5] + p[8]) * 0.33f) - 0.5f) * 2f * jitter
                : fixedJitter;
        float r = ((rgb >> 16) & 255) / 255f * j, g = ((rgb >> 8) & 255) / 255f * j, b = (rgb & 255) / 255f * j;
        ensure(3);
        for (int k = 0; k < 3; k++) {
            int o = count * STRIDE;
            v[o] = p[k * 3];
            v[o + 1] = p[k * 3 + 1];
            v[o + 2] = p[k * 3 + 2];
            v[o + 3] = Math.min(1, r);
            v[o + 4] = Math.min(1, g);
            v[o + 5] = Math.min(1, b);
            v[o + 6] = wind;
            v[o + 7] = nx;
            v[o + 8] = ny;
            v[o + 9] = nz;
            v[o + 10] = mat.shader;
            v[o + 11] = 1f;
            lamp[count] = 0;
            count++;
        }
    }

    private void xf(float x, float y, float z, int o) {
        p[o] = m[0] * x + m[1] * y + m[2] * z + m[3];
        p[o + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
        p[o + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
    }

    private float fixedJitter = Float.NaN;

    public void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                     float dx, float dy, float dz, int rgb, Material mat) {
        // один оттенок на весь четырёхугольник (иначе видна «шахматка» из треугольников)
        xf((ax + cx) * 0.5f, (ay + cy) * 0.5f, (az + cz) * 0.5f, 0);
        fixedJitter = 1f + (MathUtil.hash(p[0] * 0.5f, p[1] * 0.5f, p[2] * 0.5f) - 0.5f) * 2f * jitter;
        tri(ax, ay, az, bx, by, bz, cx, cy, cz, rgb, mat);
        tri(ax, ay, az, cx, cy, cz, dx, dy, dz, rgb, mat);
        fixedJitter = Float.NaN;
    }

    /** Прямоугольник в плоскости z (лицом к +Z): от (x0,y0) до (x1,y1). */
    public void faceZ(float x0, float y0, float x1, float y1, float z, int rgb, Material mat) {
        quad(x1, y0, z, x1, y1, z, x0, y1, z, x0, y0, z, rgb, mat);
    }

    /** Скопировать одну готовую вершину из массива другой сетки. */
    public void appendVertex(float[] src, int off, float lampValue) {
        ensure(1);
        System.arraycopy(src, off, v, count * STRIDE, STRIDE);
        lamp[count] = lampValue;
        count++;
    }

    /** Добавить сетку src, преобразовав текущей матрицей (поворот + равномерный масштаб + перенос). */
    public void appendXf(Mesh src) {
        ensure(src.count);
        float sc = (float) Math.sqrt(m[0] * m[0] + m[4] * m[4] + m[8] * m[8]);
        float inv = sc > 1e-6f ? 1f / sc : 1f;
        float[] sv = src.v;
        for (int i = 0; i < src.count; i++) {
            int so = i * STRIDE, o = count * STRIDE;
            float x = sv[so], y = sv[so + 1], z = sv[so + 2];
            v[o] = m[0] * x + m[1] * y + m[2] * z + m[3];
            v[o + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
            v[o + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
            v[o + 3] = sv[so + 3];
            v[o + 4] = sv[so + 4];
            v[o + 5] = sv[so + 5];
            v[o + 6] = sv[so + 6];
            float nx = sv[so + 7], ny = sv[so + 8], nz = sv[so + 9];
            v[o + 7] = (m[0] * nx + m[1] * ny + m[2] * nz) * inv;
            v[o + 8] = (m[4] * nx + m[5] * ny + m[6] * nz) * inv;
            v[o + 9] = (m[8] * nx + m[9] * ny + m[10] * nz) * inv;
            v[o + 10] = sv[so + 10];
            v[o + 11] = sv[so + 11];
            lamp[count] = src.lamp[i];
            count++;
        }
    }

    /** Текущая матрица (для привязки предметов к костям). */
    public float[] matrix() {
        return m;
    }

    public void setMatrix(float[] src) {
        System.arraycopy(src, 0, m, 0, 12);
    }

    public void append(Mesh o) {
        ensure(o.count);
        System.arraycopy(o.v, 0, v, count * STRIDE, o.count * STRIDE);
        System.arraycopy(o.lamp, 0, lamp, count, o.count);
        count += o.count;
    }
}
