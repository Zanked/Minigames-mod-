package com.example.miniconsole.diner;

/**
 * Программный растеризатор в духе PS1: маленький кадр (до 400x228), но без «болезней» PS1 — вершины с подпикселной
 * точностью (не дрожат), текстуры с перспективной коррекцией (не плывут), цвет вершин по Гуро, туман по глубине, упорядоченный дизеринг 4x4 и
 * 15-битный цвет. Прозрачность — только «сито» (пиксели через один по матрице Байера), как делали на старых приставках.
 * <p>
 * Не зависит от Minecraft: кадр лежит в {@link #px} (ARGB), его заливает в текстуру OsBunnyGame или превью в PNG.
 */
final class Raster {
    static final int MAXW = 400;
    static final int MAXH = 228;

    static final int CULL = 1;
    static final int CUTOUT = 2;
    static final int NOFOG = 4;
    static final int HALFFOG = 8;

    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    private static final int[] DITH = new int[16];

    static {
        for (int i = 0; i < 16; i++) {
            DITH[i] = (BAYER[i] >> 1) - 4;   // -4..+3: как у PS1 перед отбрасыванием младших бит
        }
    }

    final int[] px = new int[MAXW * MAXH];
    private final float[] zb = new float[MAXW * MAXH];
    int w = 320;
    int h = 180;

    // камера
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
    static final float NEAR = 0.06F;
    float far = 24.0F;
    float fogStart = 5.0F;
    float fogEnd = 16.0F;
    int fogC = 0x0A0810;
    /** Сколько треугольников дошло до растеризации в этом кадре (для проверок скорости). */
    int drawn;

    // ---- рабочие массивы клиппера (без мусора в кадре)
    private final float[] vx = new float[3];
    private final float[] vy = new float[3];
    private final float[] vz = new float[3];
    private final float[] pa = new float[4 * 8];   // многоугольник после отсечения: x, y, z, u, v, r, g, b
    private final float[] sx = new float[4];
    private final float[] syy = new float[4];
    private final float[] siz = new float[4];
    private final float[] sfog = new float[4];

    void begin(int w, int h, float camX, float camY, float camZ, float yaw, float pitch, float fovDeg) {
        this.w = Math.max(16, Math.min(MAXW, w));
        this.h = Math.max(16, Math.min(MAXH, h));
        this.ex = camX;
        this.ey = camY;
        this.ez = camZ;
        this.sy = (float) Math.sin(yaw);
        this.cy = (float) Math.cos(yaw);
        this.sp = (float) Math.sin(pitch);
        this.cp = (float) Math.cos(pitch);
        this.focal = (this.h * 0.5F) / (float) Math.tan(Math.toRadians(fovDeg) * 0.5);
        this.ccx = this.w * 0.5F;
        this.ccy = this.h * 0.5F;
        this.drawn = 0;
        int n = this.w * this.h;
        int c = 0xFF000000 | fogC;
        for (int i = 0; i < n; i++) {
            px[i] = c;
            zb[i] = 0.0F;
        }
    }

    /** Точка мира в координатах камеры: {x, y, z}; z > 0 — перед камерой. */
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

    /** Видна ли точка (по пирамиде камеры, без учёта стен): для «он двигается, только когда не смотришь». */
    boolean inView(float x, float y, float z, float margin) {
        float dx = x - ex;
        float dy = y - ey;
        float dz = z - ez;
        float x1 = dx * cy - dz * sy;
        float z1 = dx * sy + dz * cy;
        float vY = dy * cp + z1 * sp;
        float vZ = -dy * sp + z1 * cp;
        if (vZ < 0.2F) {
            return false;
        }
        float px0 = ccx + x1 / vZ * focal;
        float py0 = ccy - vY / vZ * focal;
        return px0 > -margin && px0 < w + margin && py0 > -margin && py0 < h + margin;
    }

    /**
     * Треугольник в координатах мира. v — 24 числа: три вершины по (x, y, z, u, v, r, g, b), где u, v в текселях, а r, g, b —
     * множители цвета текстуры (1 — как есть, 2 — вдвое ярче). alpha16: 16 — сплошной, меньше — «сито».
     */
    void tri(Tex t, int flags, int alpha16, float[] v) {
        // в координаты камеры
        boolean anyFront = false;
        boolean anyNear = false;
        for (int i = 0; i < 3; i++) {
            int o = i * 8;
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
        // грубое отсечение по бокам: все вершины за одной боковой плоскостью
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
                put(i, vx[i], vy[i], vz[i], v, i * 8);
            }
            n = 3;
        } else {
            n = 0;
            for (int i = 0; i < 3; i++) {
                int j = (i + 1) % 3;
                boolean inI = vz[i] >= NEAR;
                boolean inJ = vz[j] >= NEAR;
                if (inI) {
                    put(n++, vx[i], vy[i], vz[i], v, i * 8);
                }
                if (inI != inJ) {
                    // всегда от вершины перед камерой к вершине за ней: у соседних треугольников общая точка
                    // получается бит в бит одинаковой, и по краю не бегают «искры»-щели
                    int a0 = inI ? i : j;
                    int b0 = inI ? j : i;
                    float k = (NEAR - vz[a0]) / (vz[b0] - vz[a0]);
                    int o = n * 8;
                    pa[o] = vx[a0] + (vx[b0] - vx[a0]) * k;
                    pa[o + 1] = vy[a0] + (vy[b0] - vy[a0]) * k;
                    pa[o + 2] = NEAR;
                    for (int a = 3; a < 8; a++) {
                        pa[o + a] = v[a0 * 8 + a] + (v[b0 * 8 + a] - v[a0 * 8 + a]) * k;
                    }
                    n++;
                }
            }
            if (n < 3) {
                return;
            }
        }
        float fogK = (flags & NOFOG) != 0 ? 0.0F : ((flags & HALFFOG) != 0 ? 0.5F : 1.0F);
        float fr = 1.0F / (fogEnd - fogStart);
        for (int i = 0; i < n; i++) {
            int o = i * 8;
            float z = pa[o + 2];
            float iz = 1.0F / z;
            // подпиксельные координаты без обрезки: обрезка по ±8192 искажала большие стены и пол вплотную к камере
            sx[i] = ccx + pa[o] * iz * focal;
            syy[i] = ccy - pa[o + 1] * iz * focal;
            siz[i] = iz;
            sfog[i] = Math.max(0.0F, Math.min(1.0F, (z - fogStart) * fr)) * fogK;
        }
        rasterTri(t, flags, alpha16, 0, 1, 2);
        if (n == 4) {
            rasterTri(t, flags, alpha16, 0, 2, 3);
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

    private void rasterTri(Tex t, int flags, int alpha16, int i0, int i1, int i2) {
        double x0 = sx[i0];
        double y0 = syy[i0];
        double x1 = sx[i1];
        double y1 = syy[i1];
        double x2 = sx[i2];
        double y2 = syy[i2];
        double area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (area == 0.0) {
            return;
        }
        if (area < 0.0) {
            if ((flags & CULL) != 0) {
                return;
            }
            int tmp = i1;
            i1 = i2;
            i2 = tmp;
            x1 = sx[i1];
            y1 = syy[i1];
            x2 = sx[i2];
            y2 = syy[i2];
            area = -area;
        }
        int minX = (int) Math.max(0, Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = (int) Math.min(w - 1, Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = (int) Math.max(0, Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = (int) Math.min(h - 1, Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) {
            return;
        }
        drawn++;
        double inv = 1.0 / area;
        int p0 = i0 * 8;
        int p1 = i1 * 8;
        int p2 = i2 * 8;
        // градиенты атрибутов по экрану (аффинно, как на PS1)
        double dx1 = x1 - x0;
        double dy1 = y1 - y0;
        double dx2 = x2 - x0;
        double dy2 = y2 - y0;
        double zA = siz[i0];
        double zX = ((siz[i1] - zA) * dy2 - (siz[i2] - zA) * dy1) * inv;
        double zY = ((siz[i2] - zA) * dx1 - (siz[i1] - zA) * dx2) * inv;
        // перспективная коррекция: по экрану линейны attr/z и 1/z, а не сами attr
        double w0 = siz[i0];
        double w1 = siz[i1];
        double w2 = siz[i2];
        double uA = pa[p0 + 3] * w0;
        double uX = ((pa[p1 + 3] * w1 - uA) * dy2 - (pa[p2 + 3] * w2 - uA) * dy1) * inv;
        double uY = ((pa[p2 + 3] * w2 - uA) * dx1 - (pa[p1 + 3] * w1 - uA) * dx2) * inv;
        double vA = pa[p0 + 4] * w0;
        double vX = ((pa[p1 + 4] * w1 - vA) * dy2 - (pa[p2 + 4] * w2 - vA) * dy1) * inv;
        double vY = ((pa[p2 + 4] * w2 - vA) * dx1 - (pa[p1 + 4] * w1 - vA) * dx2) * inv;
        double rA = pa[p0 + 5] * w0;
        double rX = ((pa[p1 + 5] * w1 - rA) * dy2 - (pa[p2 + 5] * w2 - rA) * dy1) * inv;
        double rY = ((pa[p2 + 5] * w2 - rA) * dx1 - (pa[p1 + 5] * w1 - rA) * dx2) * inv;
        double gA = pa[p0 + 6] * w0;
        double gX = ((pa[p1 + 6] * w1 - gA) * dy2 - (pa[p2 + 6] * w2 - gA) * dy1) * inv;
        double gY = ((pa[p2 + 6] * w2 - gA) * dx1 - (pa[p1 + 6] * w1 - gA) * dx2) * inv;
        double bA = pa[p0 + 7] * w0;
        double bX = ((pa[p1 + 7] * w1 - bA) * dy2 - (pa[p2 + 7] * w2 - bA) * dy1) * inv;
        double bY = ((pa[p2 + 7] * w2 - bA) * dx1 - (pa[p1 + 7] * w1 - bA) * dx2) * inv;
        // пределы текстурных координат треугольника: на самом краю округление не выскочит за них
        double uMin = Math.min(pa[p0 + 3], Math.min(pa[p1 + 3], pa[p2 + 3]));
        double uMax = Math.max(pa[p0 + 3], Math.max(pa[p1 + 3], pa[p2 + 3])) - 1e-3;
        double vMin = Math.min(pa[p0 + 4], Math.min(pa[p1 + 4], pa[p2 + 4]));
        double vMax = Math.max(pa[p0 + 4], Math.max(pa[p1 + 4], pa[p2 + 4])) - 1e-3;
        double fA = sfog[i0] * w0;
        double fX = ((sfog[i1] * w1 - fA) * dy2 - (sfog[i2] * w2 - fA) * dy1) * inv;
        double fY = ((sfog[i2] * w2 - fA) * dx1 - (sfog[i1] * w1 - fA) * dx2) * inv;

        // рёбра: e(x, y) >= 0 внутри
        double a0 = y1 - y2;
        double b0 = x2 - x1;
        double c0 = x1 * y2 - x2 * y1;
        double a1 = y2 - y0;
        double b1 = x0 - x2;
        double c1 = x2 * y0 - x0 * y2;
        double a2 = y0 - y1;
        double b2 = x1 - x0;
        double c2 = x0 * y1 - x1 * y0;

        final int[] tp0 = t.level(0);
        final int[] tp1 = t.level(1);
        final int[] tp2 = t.level(2);
        final int[] tp3 = t.level(3);
        final int tw0 = t.wm;
        final int th0 = t.hm;
        final int ts0 = t.shift;
        final boolean cut = (flags & CUTOUT) != 0;
        final boolean sieve = alpha16 < 16;
        final int fr0 = (fogC >> 16) & 255;
        final int fg0 = (fogC >> 8) & 255;
        final int fb0 = fogC & 255;
        final int W = w;

        for (int y = minY; y <= maxY; y++) {
            double py = y + 0.5;
            double pxs = minX + 0.5;
            double e0 = a0 * pxs + b0 * py + c0;
            double e1 = a1 * pxs + b1 * py + c1;
            double e2 = a2 * pxs + b2 * py + c2;
            double ox = pxs - x0;
            double oy = py - y0;
            double z = zA + zX * ox + zY * oy;
            double u = uA + uX * ox + uY * oy;
            double vv = vA + vX * ox + vY * oy;
            double r = rA + rX * ox + rY * oy;
            double g = gA + gX * ox + gY * oy;
            double b = bA + bX * ox + bY * oy;
            double f = fA + fX * ox + fY * oy;
            int row = y * W;
            int dRow = (y & 3) << 2;
            for (int x = minX; x <= maxX; x++) {
                if (e0 >= 0.0 && e1 >= 0.0 && e2 >= 0.0) {
                    int idx = row + x;
                    float zf = (float) z;
                    if (zf > zb[idx] && (!sieve || BAYER[dRow | (x & 3)] < alpha16)) {
                        double pz = 1.0 / z;
                        double uu = u * pz;
                        double vq = vv * pz;
                        uu = uu < uMin ? uMin : (uu > uMax ? uMax : uu);
                        vq = vq < vMin ? vMin : (vq > vMax ? vMax : vq);
                        // сколько текселей приходится на пиксель экрана -> уровень уменьшенной копии
                        double dux = (uX - uu * zX) * pz;
                        double dvx = (vX - vq * zX) * pz;
                        double duy = (uY - uu * zY) * pz;
                        double dvy = (vY - vq * zY) * pz;
                        double rho = Math.max(dux * dux + dvx * dvx, duy * duy + dvy * dvy);
                        int iu = (int) Math.floor(uu);
                        int iv = (int) Math.floor(vq);
                        int tc;
                        if (rho < 1.0) {
                            tc = tp0[((iv & th0) << ts0) | (iu & tw0)];
                        } else {
                            int lv = rho < 4.0 ? 1 : (rho < 16.0 ? 2 : 3);
                            int[] tl = lv == 1 ? tp1 : (lv == 2 ? tp2 : tp3);
                            tc = tl[(((iv >> lv) & t.levelHm(lv)) << t.levelShift(lv)) | ((iu >> lv) & t.levelWm(lv))];
                        }
                        if (!cut || (tc >>> 24) >= 128) {
                            int cr = (int) (((tc >> 16) & 255) * (r * pz));
                            int cg = (int) (((tc >> 8) & 255) * (g * pz));
                            int cb = (int) ((tc & 255) * (b * pz));
                            double fz = f * pz;
                            if (fz > 0.0) {
                                float ff = (float) Math.min(1.0, fz);
                                cr += (int) ((fr0 - cr) * ff);
                                cg += (int) ((fg0 - cg) * ff);
                                cb += (int) ((fb0 - cb) * ff);
                            }
                            int d = DITH[dRow | (x & 3)];
                            cr += d;
                            cg += d;
                            cb += d;
                            cr = cr < 0 ? 0 : (cr > 255 ? 255 : cr) & 0xF8;
                            cg = cg < 0 ? 0 : (cg > 255 ? 255 : cg) & 0xF8;
                            cb = cb < 0 ? 0 : (cb > 255 ? 255 : cb) & 0xF8;
                            px[idx] = 0xFF000000 | (cr << 16) | (cg << 8) | cb;
                            zb[idx] = zf;
                        }
                    }
                }
                e0 += a0;
                e1 += a1;
                e2 += a2;
                z += zX;
                u += uX;
                vv += vX;
                r += rX;
                g += gX;
                b += bX;
                f += fX;
            }
        }
    }

    // ------------------------------------------------------------------ пост-эффекты кадра
    private float[] vig = new float[0];
    private int vigW;
    private int vigH;

    /**
     * Виньетка, лёгкое зерно и эффекты испуга (красный оттенок, помехи, затемнение). dark: 0 — как есть, 1 — чёрный кадр.
     */
    void post(float red, float noise, float dark, int seed) {
        if (vigW != w || vigH != h) {
            vigW = w;
            vigH = h;
            vig = new float[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float nx = (x + 0.5F) / w * 2.0F - 1.0F;
                    float ny = (y + 0.5F) / h * 2.0F - 1.0F;
                    float d = nx * nx * 0.55F + ny * ny * 0.75F;
                    vig[y * w + x] = Math.max(0.35F, 1.0F - d * 0.42F);
                }
            }
        }
        int n = w * h;
        int s = seed * 0x9E3779B1 + 7;
        float keep = 1.0F - Math.max(0.0F, Math.min(1.0F, dark));
        for (int i = 0; i < n; i++) {
            int c = px[i];
            float k = vig[i] * keep;
            int r = (int) (((c >> 16) & 255) * k);
            int g = (int) (((c >> 8) & 255) * k);
            int b = (int) ((c & 255) * k);
            if (red > 0.0F) {
                r = (int) (r + (Math.min(255, r + 70) - r) * red);
                g = (int) (g * (1.0F - red * 0.55F));
                b = (int) (b * (1.0F - red * 0.55F));
            }
            if (noise > 0.0F) {
                s = s * 1103515245 + 12345;
                int nz = (int) (((s >>> 16) & 255) - 128) ;
                int add = (int) (nz * noise);
                r += add;
                g += add;
                b += add;
            }
            r = r < 0 ? 0 : (r > 255 ? 255 : r);
            g = g < 0 ? 0 : (g > 255 ? 255 : g);
            b = b < 0 ? 0 : (b > 255 ? 255 : b);
            px[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
    }

    // ------------------------------------------------------------------ 2D поверх кадра (заголовок, иконки над головами)
    /** Текст пиксельным шрифтом прямо в кадр (только латиница и цифры). */
    void text(String s, int x, int y, int sc, int argb) {
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String[] g = Textures.glyph(s.charAt(i));
            for (int gy = 0; gy < 7; gy++) {
                for (int gx = 0; gx < 5; gx++) {
                    if (g[gy].charAt(gx) == '#') {
                        rect(cx + gx * sc, y + gy * sc, sc, sc, argb);
                    }
                }
            }
            cx += 6 * sc;
        }
    }

    void rect(int x, int y, int rw, int rh, int argb) {
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(w, x + rw);
        int y1 = Math.min(h, y + rh);
        for (int yy = y0; yy < y1; yy++) {
            int row = yy * w;
            for (int xx = x0; xx < x1; xx++) {
                px[row + xx] = argb;
            }
        }
    }

    /** Экранная точка мира {sx, sy, z}, или null, если она за камерой. */
    boolean project(float x, float y, float z, float[] out) {
        toView(x, y, z, out);
        if (out[2] < 0.2F) {
            return false;
        }
        float iz = 1.0F / out[2];
        float sxx = ccx + out[0] * iz * focal;
        float syv = ccy - out[1] * iz * focal;
        out[0] = sxx;
        out[1] = syv;
        return true;
    }
}
