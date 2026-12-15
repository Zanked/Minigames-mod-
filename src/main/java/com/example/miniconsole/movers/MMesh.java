package com.example.miniconsole.movers;

/**
 * Набор треугольников: вершины (x, y, z, u, v, r, g, b), нормаль и узор на каждый треугольник. Мир «запекается» один раз
 * (свет солнца и мягкое затенение у пола вписываются в цвет вершин), а предметы и медвежата освещаются в кадре по
 * повёрнутой нормали — это всего одно скалярное произведение на треугольник.
 */
final class MMesh {
    float[] d = new float[24 * 32];
    float[] n = new float[3 * 32];
    int[] t = new int[32];
    int count;
    /** Ограничивающий шар (после {@link #finish()}). */
    float bx;
    float by;
    float bz;
    float br;

    // ---- свет сцены (меняется темой уровня)
    static float sunX = -0.42F;
    static float sunY = 0.78F;
    static float sunZ = -0.46F;
    static float ambR = 0.66F;
    static float ambG = 0.64F;
    static float ambB = 0.74F;
    static float sunR = 0.42F;
    static float sunG = 0.38F;
    static float sunB = 0.30F;

    static void sun(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        sunX = x / l;
        sunY = y / l;
        sunZ = z / l;
    }

    private void grow() {
        if (count * 24 + 24 > d.length) {
            int cap = d.length / 24 * 2;
            d = java.util.Arrays.copyOf(d, cap * 24);
            n = java.util.Arrays.copyOf(n, cap * 3);
            t = java.util.Arrays.copyOf(t, cap);
        }
    }

    /** Треугольник с цветом 0xRRGGBB; uv считаются по плоскости грани (16 текселей на метр). */
    void tri(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, int col, int tex) {
        grow();
        float ax = x1 - x0;
        float ay = y1 - y0;
        float az = z1 - z0;
        float cx = x2 - x0;
        float cy = y2 - y0;
        float cz = z2 - z0;
        float nx = ay * cz - az * cy;
        float ny = az * cx - ax * cz;
        float nz = ax * cy - ay * cx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0E-9F) {
            return;
        }
        nx /= l;
        ny /= l;
        nz /= l;
        int o = count * 24;
        float r = (col >> 16) & 255;
        float g = (col >> 8) & 255;
        float b = col & 255;
        float[] xs = {x0, x1, x2};
        float[] ys = {y0, y1, y2};
        float[] zs = {z0, z1, z2};
        float anx = Math.abs(nx);
        float any = Math.abs(ny);
        float anz = Math.abs(nz);
        for (int i = 0; i < 3; i++) {
            int p = o + i * 8;
            d[p] = xs[i];
            d[p + 1] = ys[i];
            d[p + 2] = zs[i];
            float u;
            float v;
            if (any >= anx && any >= anz) {
                u = xs[i];
                v = zs[i];
            } else if (anx >= anz) {
                u = zs[i];
                v = -ys[i];
            } else {
                u = xs[i];
                v = -ys[i];
            }
            d[p + 3] = u * 16.0F + 512.0F;
            d[p + 4] = v * 16.0F + 512.0F;
            d[p + 5] = r;
            d[p + 6] = g;
            d[p + 7] = b;
        }
        n[count * 3] = nx;
        n[count * 3 + 1] = ny;
        n[count * 3 + 2] = nz;
        t[count] = tex;
        count++;
    }

    /** Четырёхугольник p0..p3 (по кругу, наружу — против часовой при взгляде снаружи). */
    void quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
              float x3, float y3, float z3, int col, int tex) {
        tri(x0, y0, z0, x1, y1, z1, x2, y2, z2, col, tex);
        tri(x0, y0, z0, x2, y2, z2, x3, y3, z3, col, tex);
    }

    static final int NO_BOTTOM = 1;
    static final int NO_TOP = 2;

    /** Коробка; skip — какие грани не нужны (дно у стоящих на полу вещей). */
    /** Сколько коробок пришло «наизнанку» (для проверок). */
    static int flipped;

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int col, int tex, int skip) {
        // коробка с перепутанными углами вывернулась бы гранями внутрь и стала бы дырой — выправляем
        if (x0 > x1) {
            float t = x0;
            x0 = x1;
            x1 = t;
            flipped++;
        }
        if (y0 > y1) {
            float t = y0;
            y0 = y1;
            y1 = t;
            flipped++;
        }
        if (z0 > z1) {
            float t = z0;
            z0 = z1;
            z1 = t;
            flipped++;
        }
        // верх
        if ((skip & NO_TOP) == 0) {
            quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, col, tex);
        }
        if ((skip & NO_BOTTOM) == 0) {
            quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, col, tex);
        }
        // -z
        quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, col, tex);
        // +z
        quad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, col, tex);
        // -x
        quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, col, tex);
        // +x
        quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, col, tex);
    }

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int col, int tex) {
        box(x0, y0, z0, x1, y1, z1, col, tex, 0);
    }

    /** Коробка по центру и размерам. */
    void cbox(float cx, float y0, float cz, float sx, float sy, float sz, int col, int tex) {
        box(cx - sx / 2, y0, cz - sz / 2, cx + sx / 2, y0 + sy, cz + sz / 2, col, tex, 0);
    }

    /** Пирамида с квадратным основанием (ёлки, крыши-шапки). */
    void pyramid(float cx, float y0, float cz, float half, float hgt, int col, int tex) {
        float y1 = y0 + hgt;
        tri(cx - half, y0, cz - half, cx, y1, cz, cx + half, y0, cz - half, col, tex);
        tri(cx + half, y0, cz - half, cx, y1, cz, cx + half, y0, cz + half, col, tex);
        tri(cx + half, y0, cz + half, cx, y1, cz, cx - half, y0, cz + half, col, tex);
        tri(cx - half, y0, cz + half, cx, y1, cz, cx - half, y0, cz - half, col, tex);
        quad(cx - half, y0, cz - half, cx + half, y0, cz - half, cx + half, y0, cz + half, cx - half, y0, cz + half, col, tex);
    }

    /** Добавить чужие треугольники со сдвигом. */
    void add(MMesh m, float ox, float oy, float oz) {
        for (int i = 0; i < m.count; i++) {
            grow();
            int s = i * 24;
            int o = count * 24;
            System.arraycopy(m.d, s, d, o, 24);
            for (int k = 0; k < 3; k++) {
                d[o + k * 8] += ox;
                d[o + k * 8 + 1] += oy;
                d[o + k * 8 + 2] += oz;
            }
            System.arraycopy(m.n, i * 3, n, count * 3, 3);
            t[count] = m.t[i];
            count++;
        }
    }

    void finish() {
        float x0 = Float.MAX_VALUE;
        float y0 = Float.MAX_VALUE;
        float z0 = Float.MAX_VALUE;
        float x1 = -Float.MAX_VALUE;
        float y1 = -Float.MAX_VALUE;
        float z1 = -Float.MAX_VALUE;
        for (int i = 0; i < count * 3; i++) {
            int p = i * 8;
            x0 = Math.min(x0, d[p]);
            y0 = Math.min(y0, d[p + 1]);
            z0 = Math.min(z0, d[p + 2]);
            x1 = Math.max(x1, d[p]);
            y1 = Math.max(y1, d[p + 1]);
            z1 = Math.max(z1, d[p + 2]);
        }
        if (count == 0) {
            bx = by = bz = br = 0.0F;
            return;
        }
        bx = (x0 + x1) / 2;
        by = (y0 + y1) / 2;
        bz = (z0 + z1) / 2;
        br = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0)) / 2 + 0.01F;
        if (count * 24 < d.length) {
            d = java.util.Arrays.copyOf(d, count * 24);
            n = java.util.Arrays.copyOf(n, count * 3);
            t = java.util.Arrays.copyOf(t, count);
        }
    }

    static float lightR(float nx, float ny, float nz) {
        float l = Math.max(0.0F, nx * sunX + ny * sunY + nz * sunZ);
        return ambR + sunR * l + 0.06F * ny;
    }

    static float lightG(float nx, float ny, float nz) {
        float l = Math.max(0.0F, nx * sunX + ny * sunY + nz * sunZ);
        return ambG + sunG * l + 0.06F * ny;
    }

    static float lightB(float nx, float ny, float nz) {
        float l = Math.max(0.0F, nx * sunX + ny * sunY + nz * sunZ);
        return ambB + sunB * l + 0.08F * ny;
    }

    /**
     * Запечь свет в цвет вершин (для неподвижного мира). У вертикальных граней нижние вершины чуть темнее — мягкая
     * «контактная тень» у пола, как в референсе.
     */
    void bake() {
        for (int i = 0; i < count; i++) {
            float nx = n[i * 3];
            float ny = n[i * 3 + 1];
            float nz = n[i * 3 + 2];
            float lr = lightR(nx, ny, nz);
            float lg = lightG(nx, ny, nz);
            float lb = lightB(nx, ny, nz);
            int o = i * 24;
            float minY = Math.min(d[o + 1], Math.min(d[o + 9], d[o + 17]));
            float maxY = Math.max(d[o + 1], Math.max(d[o + 9], d[o + 17]));
            boolean vertical = Math.abs(ny) < 0.5F && maxY - minY > 0.3F;
            for (int k = 0; k < 3; k++) {
                int p = o + k * 8;
                float ao = 1.0F;
                if (vertical && d[p + 1] - minY < 0.01F) {
                    ao = 0.8F;
                }
                d[p + 5] *= lr * ao;
                d[p + 6] *= lg * ao;
                d[p + 7] *= lb * ao;
            }
        }
    }

    /** Нарисовать запечённый (неподвижный) набор. */
    void drawStatic(MRaster r, int flags) {
        for (int i = 0; i < count; i++) {
            r.tri(d, i * 24, t[i], flags);
        }
    }

    // ------------------------------------------------------------------ подвижные модели
    private static final float[] V = new float[24];

    /**
     * Нарисовать с поворотом m (матрица 3x3 по строкам), масштабом s и сдвигом. tint — множитель цвета (1 — как есть).
     */
    void draw(MRaster r, float[] m, float tx, float ty, float tz, float sx, float sy, float sz, float tint, int flags) {
        for (int i = 0; i < count; i++) {
            int o = i * 24;
            float nx0 = n[i * 3];
            float ny0 = n[i * 3 + 1];
            float nz0 = n[i * 3 + 2];
            float nx = m[0] * nx0 + m[1] * ny0 + m[2] * nz0;
            float ny = m[3] * nx0 + m[4] * ny0 + m[5] * nz0;
            float nz = m[6] * nx0 + m[7] * ny0 + m[8] * nz0;
            float lr = lightR(nx, ny, nz) * tint;
            float lg = lightG(nx, ny, nz) * tint;
            float lb = lightB(nx, ny, nz) * tint;
            for (int k = 0; k < 3; k++) {
                int p = o + k * 8;
                float x = d[p] * sx;
                float y = d[p + 1] * sy;
                float z = d[p + 2] * sz;
                int q = k * 8;
                V[q] = tx + m[0] * x + m[1] * y + m[2] * z;
                V[q + 1] = ty + m[3] * x + m[4] * y + m[5] * z;
                V[q + 2] = tz + m[6] * x + m[7] * y + m[8] * z;
                V[q + 3] = d[p + 3];
                V[q + 4] = d[p + 4];
                V[q + 5] = d[p + 5] * lr;
                V[q + 6] = d[p + 6] * lg;
                V[q + 7] = d[p + 7] * lb;
            }
            r.tri(V, 0, t[i], flags);
        }
    }

    // ------------------------------------------------------------------ матрицы 3x3
    private static final float[] RA = new float[9];
    private static final float[] RB = new float[9];
    private static final float[] RC = new float[9];
    private static final float[] RAB = new float[9];

    static void rotYXZ(float[] m, float yaw, float pitch, float roll) {
        float cy = (float) Math.cos(yaw);
        float sy = (float) Math.sin(yaw);
        float cp = (float) Math.cos(pitch);
        float sp = (float) Math.sin(pitch);
        float cr = (float) Math.cos(roll);
        float sr = (float) Math.sin(roll);
        // R = Ry(yaw) · Rx(pitch) · Rz(roll); локальная +z — «вперёд», при yaw даёт (sin, 0, cos)
        float[] a = RA;
        a[0] = cy; a[1] = 0; a[2] = sy; a[3] = 0; a[4] = 1; a[5] = 0; a[6] = -sy; a[7] = 0; a[8] = cy;
        float[] b = RB;
        b[0] = 1; b[1] = 0; b[2] = 0; b[3] = 0; b[4] = cp; b[5] = -sp; b[6] = 0; b[7] = sp; b[8] = cp;
        float[] c = RC;
        c[0] = cr; c[1] = -sr; c[2] = 0; c[3] = sr; c[4] = cr; c[5] = 0; c[6] = 0; c[7] = 0; c[8] = 1;
        mul(a, b, RAB);
        mul(RAB, c, m);
    }

    static void mul(float[] a, float[] b, float[] out) {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                out[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
            }
        }
    }

    /** out = m · (x, y, z). */
    static void apply(float[] m, float x, float y, float z, float[] out) {
        out[0] = m[0] * x + m[1] * y + m[2] * z;
        out[1] = m[3] * x + m[4] * y + m[5] * z;
        out[2] = m[6] * x + m[7] * y + m[8] * z;
    }
}
