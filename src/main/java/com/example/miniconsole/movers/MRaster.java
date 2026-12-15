package com.example.miniconsole.movers;

/**
 * Программный растеризатор «Медвежат-грузчиков»: маленький кадр (до 448x252), чистый low poly — плоский свет граней,
 * мягкие градиенты вершин, мелкие пиксельные текстуры-«узоры» с перспективной коррекцией, туман в цвет неба и
 * пятна-тени (умножение кадра без записи глубины). Строки треугольника считаются отрезками (без перебора пустых
 * пикселей), поэтому кадр стоит 2–4 мс даже на слабом процессоре.
 * <p>
 * Не зависит от Minecraft: кадр лежит в {@link #px} (ARGB).
 */
final class MRaster {
    /** Кадр рисуется в полном разрешении окна (без пикселизации), но не больше 2560x1440. */
    static final int MAXW = 2560;
    static final int MAXH = 1440;

    static final int CULL = 1;
    static final int NOFOG = 2;
    /** Тень: умножает кадр на цвет вершины (0..1), глубину не пишет. */
    static final int MUL = 4;

    // буферы растут по размеру окна, а не занимают сразу 2560x1440
    private int[] buf = new int[384 * 216];
    private float[] zb = new float[384 * 216];

    // ---- отложенная отрисовка: треугольники копятся списком и рисуются полосами строк на нескольких ядрах
    private static final int CS = 25;
    private float[] cf = new float[CS * 4096];
    private int[] ci = new int[3 * 4096];
    private int cn;
    private boolean pending;
    private float horY;
    private int fcR;
    private int fcG;
    private int fcB;
    private float fStart;
    private float fRange;
    private int skyA;
    private int skyB;
    private int skyC;
    int w = 384;
    int h = 216;

    private float ex;
    private float ey;
    private float ez;
    private float sy;
    private float cy;
    private float sp;
    private float cp;
    private float focal;
    private float ccx;
    private float ccy;
    static final float NEAR = 0.08F;
    float far = 60.0F;
    float fogStart = 14.0F;
    float fogEnd = 46.0F;
    int fogC = 0xB9B4DA;
    int skyTop = 0x9C9AD8;
    int skyMid = 0xC6BCE6;
    int drawn;

    private final float[] vx = new float[3];
    private final float[] vy = new float[3];
    private final float[] vz = new float[3];
    private final float[] pa = new float[5 * 8];
    private final float[] sx = new float[5];
    private final float[] syy = new float[5];
    private final float[] siz = new float[5];
    private final float[] sfog = new float[5];

    void begin(int w, int h, float camX, float camY, float camZ, float yaw, float pitch, float fovDeg) {
        this.w = Math.max(16, Math.min(MAXW, w));
        this.h = Math.max(16, Math.min(MAXH, h));
        if (buf.length < this.w * this.h) {
            buf = new int[this.w * this.h];
            zb = new float[this.w * this.h];
        }
        ex = camX;
        ey = camY;
        ez = camZ;
        sy = (float) Math.sin(yaw);
        cy = (float) Math.cos(yaw);
        sp = (float) Math.sin(pitch);
        cp = (float) Math.cos(pitch);
        focal = (this.h * 0.5F) / (float) Math.tan(Math.toRadians(fovDeg) * 0.5);
        ccx = this.w * 0.5F;
        ccy = this.h * 0.5F;
        drawn = 0;
        // небо и очистка глубины — тоже полосами, в flush()
        horY = ccy - (sp / Math.max(0.05F, cp)) * focal;
        skyA = skyTop;
        skyB = skyMid;
        skyC = fogC;
        fcR = (fogC >> 16) & 255;
        fcG = (fogC >> 8) & 255;
        fcB = fogC & 255;
        fStart = fogStart;
        fRange = 1.0F / (fogEnd - fogStart);
        cn = 0;
        pending = true;
    }

    /** Готовый кадр (ARGB): дорисовывает всё накопленное. */
    int[] px() {
        flush();
        return buf;
    }

    static int lerp(int a, int b, float k) {
        k = Math.max(0.0F, Math.min(1.0F, k));
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * k);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * k);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return (r << 16) | (g << 8) | bl;
    }

    /** Точка в координатах камеры {x, y, z}. */
    void toView(float x, float y, float z, float[] out) {
        float dx = x - ex;
        float dy = y - ey;
        float dz = z - ez;
        float x1 = dx * cy - dz * sy;
        float z1 = dx * sy + dz * cy;
        out[0] = x1;
        out[1] = dy * cp + z1 * sp;
        out[2] = -dy * sp + z1 * cp;
    }

    /** Экранная точка {sx, sy, z}; false — точка за камерой. */
    boolean project(float x, float y, float z, float[] out) {
        toView(x, y, z, out);
        if (out[2] < 0.2F) {
            return false;
        }
        float iz = 1.0F / out[2];
        out[0] = ccx + out[0] * iz * focal;
        out[1] = ccy - out[1] * iz * focal;
        return true;
    }

    /** Попадает ли шар в пирамиду камеры (грубо): для отсечения целых кусков мира и предметов. */
    boolean sphere(float x, float y, float z, float r) {
        float dx = x - ex;
        float dy = y - ey;
        float dz = z - ez;
        float x1 = dx * cy - dz * sy;
        float z1 = dx * sy + dz * cy;
        float vY = dy * cp + z1 * sp;
        float vZ = -dy * sp + z1 * cp;
        if (vZ < -r || vZ - r > far) {
            return false;
        }
        float kx = ccx / focal;
        float ky = ccy / focal;
        float nx = (float) Math.sqrt(1.0F + kx * kx);
        float ny = (float) Math.sqrt(1.0F + ky * ky);
        return x1 - vZ * kx <= r * nx && -x1 - vZ * kx <= r * nx && vY - vZ * ky <= r * ny && -vY - vZ * ky <= r * ny;
    }

    /**
     * Треугольник в координатах мира. v — 24 числа: три вершины по (x, y, z, u, v, r, g, b); u, v — в текселях,
     * r, g, b — цвет 0..255 (для MUL — множитель 0..1). tex — узор из {@link MTex} (0 — без узора).
     */
    void tri(float[] v, int tex, int flags) {
        tri(v, 0, tex, flags);
    }

    void tri(float[] v, int off, int tex, int flags) {
        boolean anyFront = false;
        boolean anyNear = false;
        for (int i = 0; i < 3; i++) {
            int o = off + i * 8;
            float dx = v[o] - ex;
            float dy = v[o + 1] - ey;
            float dz = v[o + 2] - ez;
            float x1 = dx * cy - dz * sy;
            float z1 = dx * sy + dz * cy;
            vx[i] = x1;
            vy[i] = dy * cp + z1 * sp;
            vz[i] = -dy * sp + z1 * cp;
            if (vz[i] >= NEAR) {
                anyFront = true;
            } else {
                anyNear = true;
            }
        }
        if (!anyFront || (vz[0] > far && vz[1] > far && vz[2] > far)) {
            return;
        }
        float kx = ccx / focal + 0.02F;
        float ky = ccy / focal + 0.02F;
        if ((vx[0] > vz[0] * kx && vx[1] > vz[1] * kx && vx[2] > vz[2] * kx)
                || (vx[0] < -vz[0] * kx && vx[1] < -vz[1] * kx && vx[2] < -vz[2] * kx)
                || (vy[0] > vz[0] * ky && vy[1] > vz[1] * ky && vy[2] > vz[2] * ky)
                || (vy[0] < -vz[0] * ky && vy[1] < -vz[1] * ky && vy[2] < -vz[2] * ky)) {
            return;
        }
        int n;
        if (!anyNear) {
            for (int i = 0; i < 3; i++) {
                put(i, vx[i], vy[i], vz[i], v, off + i * 8);
            }
            n = 3;
        } else {
            n = 0;
            for (int i = 0; i < 3; i++) {
                int j = (i + 1) % 3;
                boolean inI = vz[i] >= NEAR;
                boolean inJ = vz[j] >= NEAR;
                if (inI) {
                    put(n++, vx[i], vy[i], vz[i], v, off + i * 8);
                }
                if (inI != inJ) {
                    float k = (NEAR - vz[i]) / (vz[j] - vz[i]);
                    int o = n * 8;
                    pa[o] = vx[i] + (vx[j] - vx[i]) * k;
                    pa[o + 1] = vy[i] + (vy[j] - vy[i]) * k;
                    pa[o + 2] = NEAR;
                    for (int a = 3; a < 8; a++) {
                        pa[o + a] = v[off + i * 8 + a] + (v[off + j * 8 + a] - v[off + i * 8 + a]) * k;
                    }
                    n++;
                }
            }
            if (n < 3) {
                return;
            }
        }
        boolean fog = (flags & (NOFOG | MUL)) == 0;
        float fr = 1.0F / (fogEnd - fogStart);
        for (int i = 0; i < n; i++) {
            int o = i * 8;
            float z = pa[o + 2];
            float iz = 1.0F / z;
            sx[i] = Math.max(-1.0E6F, Math.min(1.0E6F, ccx + pa[o] * iz * focal));
            syy[i] = Math.max(-1.0E6F, Math.min(1.0E6F, ccy - pa[o + 1] * iz * focal));
            siz[i] = iz;
            sfog[i] = fog ? Math.max(0.0F, Math.min(1.0F, (z - fogStart) * fr)) : 0.0F;
        }
        for (int i = 1; i + 1 < n; i++) {
            rasterTri(tex, flags, 0, i, i + 1);
        }
    }

    private void put(int i, float x, float y, float z, float[] v, int o) {
        int p = i * 8;
        pa[p] = x;
        pa[p + 1] = y;
        pa[p + 2] = z;
        pa[p + 3] = v[o + 3];
        pa[p + 4] = v[o + 4];
        pa[p + 5] = v[o + 5];
        pa[p + 6] = v[o + 6];
        pa[p + 7] = v[o + 7];
    }

    private void rasterTri(int tex, int flags, int i0, int i1, int i2) {
        float x0 = sx[i0];
        float y0 = syy[i0];
        float x1 = sx[i1];
        float y1 = syy[i1];
        float x2 = sx[i2];
        float y2 = syy[i2];
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (area > -1.0E-4F && area < 1.0E-4F) {
            return;
        }
        if (area < 0.0F) {
            if ((flags & CULL) != 0) {
                return;
            }
            int t = i1;
            i1 = i2;
            i2 = t;
            x1 = sx[i1];
            y1 = syy[i1];
            x2 = sx[i2];
            y2 = syy[i2];
            area = -area;
        }
        int minY = (int) Math.max(0, Math.ceil(Math.min(y0, Math.min(y1, y2)) - 0.5F));
        int maxY = (int) Math.min(h - 1, Math.floor(Math.max(y0, Math.max(y1, y2)) - 0.5F));
        if (minY > maxY) {
            return;
        }
        float minXf = Math.min(x0, Math.min(x1, x2));
        float maxXf = Math.max(x0, Math.max(x1, x2));
        if (maxXf < 0.0F || minXf > w) {
            return;
        }
        drawn++;
        float inv = 1.0F / area;
        int p0 = i0 * 8;
        int p1 = i1 * 8;
        int p2 = i2 * 8;
        float dx1 = x1 - x0;
        float dy1 = y1 - y0;
        float dx2 = x2 - x0;
        float dy2 = y2 - y0;
        float zA = siz[i0];
        float zX = ((siz[i1] - zA) * dy2 - (siz[i2] - zA) * dy1) * inv;
        float zY = ((siz[i2] - zA) * dx1 - (siz[i1] - zA) * dx2) * inv;
        float rA = pa[p0 + 5];
        float rX = ((pa[p1 + 5] - rA) * dy2 - (pa[p2 + 5] - rA) * dy1) * inv;
        float rY = ((pa[p2 + 5] - rA) * dx1 - (pa[p1 + 5] - rA) * dx2) * inv;
        float gA = pa[p0 + 6];
        float gX = ((pa[p1 + 6] - gA) * dy2 - (pa[p2 + 6] - gA) * dy1) * inv;
        float gY = ((pa[p2 + 6] - gA) * dx1 - (pa[p1 + 6] - gA) * dx2) * inv;
        float bA = pa[p0 + 7];
        float bX = ((pa[p1 + 7] - bA) * dy2 - (pa[p2 + 7] - bA) * dy1) * inv;
        float bY = ((pa[p2 + 7] - bA) * dx1 - (pa[p1 + 7] - bA) * dx2) * inv;

        // рёбра e(x, y) = a·x + b·y + c >= 0 внутри
        float a0 = y1 - y2;
        float b0 = x2 - x1;
        float c0 = x1 * y2 - x2 * y1;
        float a1 = y2 - y0;
        float b1 = x0 - x2;
        float c1 = x2 * y0 - x0 * y2;
        float a2 = y0 - y1;
        float b2 = x1 - x0;
        float c2 = x0 * y1 - x1 * y0;

        // туман считаем только если треугольник хоть краем заходит в туман (иначе — без деления в пикселе)
        float minIz = Math.min(siz[i0], Math.min(siz[i1], siz[i2]));
        boolean fogOn = (flags & (NOFOG | MUL)) == 0 && minIz < 1.0F / fogStart;
        if (cn * CS + CS > cf.length) {
            cf = java.util.Arrays.copyOf(cf, cf.length * 2);
            ci = java.util.Arrays.copyOf(ci, ci.length * 2);
        }
        int o = cn * CS;
        float[] f = cf;
        f[o] = x0;
        f[o + 1] = y0;
        f[o + 2] = zA;
        f[o + 3] = zX;
        f[o + 4] = zY;
        f[o + 5] = rA;
        f[o + 6] = rX;
        f[o + 7] = rY;
        f[o + 8] = gA;
        f[o + 9] = gX;
        f[o + 10] = gY;
        f[o + 11] = bA;
        f[o + 12] = bX;
        f[o + 13] = bY;
        f[o + 14] = a0;
        f[o + 15] = b0;
        f[o + 16] = c0;
        f[o + 17] = a1;
        f[o + 18] = b1;
        f[o + 19] = c1;
        f[o + 20] = a2;
        f[o + 21] = b2;
        f[o + 22] = c2;
        int q = cn * 3;
        ci[q] = minY;
        ci[q + 1] = maxY;
        // множитель только осветляет (луч света): экранная интерполяция за краем кадра не должна уводить его ниже 1
        boolean up = (flags & MUL) != 0 && Math.min(Math.min(pa[p0 + 5], pa[p1 + 5]), pa[p2 + 5]) >= 1.0F
                && Math.min(Math.min(pa[p0 + 6], pa[p1 + 6]), pa[p2 + 6]) >= 1.0F && Math.min(Math.min(pa[p0 + 7], pa[p1 + 7]), pa[p2 + 7]) >= 1.0F;
        ci[q + 2] = ((flags & MUL) != 0 ? 1 : 0) | (fogOn ? 2 : 0) | (up ? 4 : 0);
        cn++;
    }

    // ------------------------------------------------------------------ полосы строк на ядрах
    private static final int STRIPE = 8;
    private static final int THREADS = Integer.getInteger("pixelpc.rasterThreads",
            Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)));
    private static final java.util.concurrent.ExecutorService POOL = THREADS <= 1 ? null
            : java.util.concurrent.Executors.newFixedThreadPool(THREADS - 1, r -> {
                Thread t = new Thread(r, "PixelPc-raster");
                t.setDaemon(true);
                return t;
            });
    @SuppressWarnings("unchecked")
    private final java.util.concurrent.Future<?>[] futs = new java.util.concurrent.Future[Math.max(1, THREADS)];

    /** Нарисовать всё накопленное (кадр выходит тем же, что и при рисовании по одному). */
    void flush() {
        if (!pending && cn == 0) {
            return;
        }
        int n = THREADS;
        if (POOL == null || (long) w * h < 60000L) {
            n = 1;
        }
        if (n == 1) {
            band(0, 1);
        } else {
            final int nn = n;
            for (int k = 1; k < n; k++) {
                final int kk = k;
                futs[k] = POOL.submit(() -> band(kk, nn));
            }
            band(0, n);
            for (int k = 1; k < n; k++) {
                try {
                    futs[k].get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException e) {
                    throw new RuntimeException(e.getCause());
                }
            }
        }
        pending = false;
        cn = 0;
    }

    /** Строки y, у которых (y / STRIPE) % n == k. */
    private void band(int k, int n) {
        final int W = w;
        final int H = h;
        final int[] px = buf;
        final float[] zbuf = zb;
        if (pending) {
            float hor = horY;
            for (int y = 0; y < H; y++) {
                if ((y / STRIPE) % n != k) {
                    continue;
                }
                float kk = hor <= 1.0F ? 1.0F : Math.max(0.0F, Math.min(1.0F, (y + 4.0F) / hor));
                int c;
                if (kk < 0.7F) {
                    c = lerp(skyA, skyB, kk / 0.7F);
                } else {
                    c = lerp(skyB, skyC, (kk - 0.7F) / 0.3F);
                }
                if (y > hor) {
                    c = skyC;
                }
                int row = y * W;
                c |= 0xFF000000;
                java.util.Arrays.fill(px, row, row + W, c);
                java.util.Arrays.fill(zbuf, row, row + W, 0.0F);
            }
        }
        final float wx = W - 1;
        final int fr0 = fcR;
        final int fg0 = fcG;
        final int fb0 = fcB;
        final float fs = fStart;
        final float fr = fRange;
        final float[] f = cf;
        final int[] ii = ci;
        final int count = cn;
        for (int t = 0; t < count; t++) {
            int q = t * 3;
            int minY = ii[q];
            int maxY = ii[q + 1];
            // первая строка этой полосы не раньше minY
            int y = minY;
            int s0 = (y / STRIPE) % n;
            if (s0 != k) {
                int stripe = y / STRIPE;
                int add = (k - s0 + n) % n;
                y = (stripe + add) * STRIPE;
            }
            if (y > maxY) {
                continue;
            }
            int o = t * CS;
            final float x0 = f[o];
            final float y0 = f[o + 1];
            final float zA = f[o + 2];
            final float zX = f[o + 3];
            final float zY = f[o + 4];
            final float rA = f[o + 5];
            final float rX = f[o + 6];
            final float rY = f[o + 7];
            final float gA = f[o + 8];
            final float gX = f[o + 9];
            final float gY = f[o + 10];
            final float bA = f[o + 11];
            final float bX = f[o + 12];
            final float bY = f[o + 13];
            final float a0 = f[o + 14];
            final float b0 = f[o + 15];
            final float c0 = f[o + 16];
            final float a1 = f[o + 17];
            final float b1 = f[o + 18];
            final float c1 = f[o + 19];
            final float a2 = f[o + 20];
            final float b2 = f[o + 21];
            final float c2 = f[o + 22];
            final boolean mul = (ii[q + 2] & 1) != 0;
            final float mulLo = (ii[q + 2] & 4) != 0 ? 1.0F : 0.0F;
            final boolean fogOn = (ii[q + 2] & 2) != 0;
            while (y <= maxY) {
                int stripe = y / STRIPE;
                int stripeEnd = Math.min(maxY, stripe * STRIPE + STRIPE - 1);
                for (; y <= stripeEnd; y++) {
                    float py = y + 0.5F;
                    float lo = 0.0F;
                    float hi = wx;
                    float r0 = b0 * py + c0;
                    if (a0 > 0.0F) {
                        lo = Math.max(lo, -r0 / a0 - 0.5F);
                    } else if (a0 < 0.0F) {
                        hi = Math.min(hi, -r0 / a0 - 0.5F);
                    } else if (r0 < 0.0F) {
                        continue;
                    }
                    float r1 = b1 * py + c1;
                    if (a1 > 0.0F) {
                        lo = Math.max(lo, -r1 / a1 - 0.5F);
                    } else if (a1 < 0.0F) {
                        hi = Math.min(hi, -r1 / a1 - 0.5F);
                    } else if (r1 < 0.0F) {
                        continue;
                    }
                    float r2 = b2 * py + c2;
                    if (a2 > 0.0F) {
                        lo = Math.max(lo, -r2 / a2 - 0.5F);
                    } else if (a2 < 0.0F) {
                        hi = Math.min(hi, -r2 / a2 - 0.5F);
                    } else if (r2 < 0.0F) {
                        continue;
                    }
                    int xs = (int) Math.ceil(lo);
                    int xe = (int) Math.floor(hi);
                    if (xs > xe) {
                        continue;
                    }
                    float ox = xs + 0.5F - x0;
                    float oy = py - y0;
                    float z = zA + zX * ox + zY * oy;
                    float r = rA + rX * ox + rY * oy;
                    float g = gA + gX * ox + gY * oy;
                    float b = bA + bX * ox + bY * oy;
                    int row = y * W;
                    if (mul) {
                        for (int x = xs; x <= xe; x++) {
                            int idx = row + x;
                            if (z > zbuf[idx]) {
                                int c = px[idx];
                                int cr = Math.min(255, (int) (((c >> 16) & 255) * Math.max(mulLo, r)));
                                int cg = Math.min(255, (int) (((c >> 8) & 255) * Math.max(mulLo, g)));
                                int cb = Math.min(255, (int) ((c & 255) * Math.max(mulLo, b)));
                                px[idx] = 0xFF000000 | (cr << 16) | (cg << 8) | cb;
                            }
                            z += zX;
                            r += rX;
                            g += gX;
                            b += bX;
                        }
                    } else if (fogOn) {
                        for (int x = xs; x <= xe; x++) {
                            int idx = row + x;
                            if (z > zbuf[idx]) {
                                float cr = r;
                                float cg = g;
                                float cb = b;
                                float fz = (1.0F / z - fs) * fr;
                                if (fz > 0.0F) {
                                    float ff = fz > 1.0F ? 1.0F : fz;
                                    cr += (fr0 - cr) * ff;
                                    cg += (fg0 - cg) * ff;
                                    cb += (fb0 - cb) * ff;
                                }
                                int ir = (int) cr;
                                int ig = (int) cg;
                                int ib = (int) cb;
                                ir = ir < 0 ? 0 : (ir > 255 ? 255 : ir);
                                ig = ig < 0 ? 0 : (ig > 255 ? 255 : ig);
                                ib = ib < 0 ? 0 : (ib > 255 ? 255 : ib);
                                px[idx] = 0xFF000000 | (ir << 16) | (ig << 8) | ib;
                                zbuf[idx] = z;
                            }
                            z += zX;
                            r += rX;
                            g += gX;
                            b += bX;
                        }
                    } else {
                        for (int x = xs; x <= xe; x++) {
                            int idx = row + x;
                            if (z > zbuf[idx]) {
                                int ir = (int) r;
                                int ig = (int) g;
                                int ib = (int) b;
                                ir = ir < 0 ? 0 : (ir > 255 ? 255 : ir);
                                ig = ig < 0 ? 0 : (ig > 255 ? 255 : ig);
                                ib = ib < 0 ? 0 : (ib > 255 ? 255 : ib);
                                px[idx] = 0xFF000000 | (ir << 16) | (ig << 8) | ib;
                                zbuf[idx] = z;
                            }
                            z += zX;
                            r += rX;
                            g += gX;
                            b += bX;
                        }
                    }
                }
                // к следующей своей полосе
                y = (stripe + n) * STRIPE;
            }
        }
    }
}
