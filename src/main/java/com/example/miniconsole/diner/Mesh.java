package com.example.miniconsole.diner;

import java.util.Arrays;

/**
 * Набор треугольников с материалами и простой сборщик геометрии из коробок и плиток. Один класс и для статичной
 * забегаловки (свет запекается в вершины один раз, в кадре только множится на «включённость» ламп), и для персонажей
 * (собираются заново каждый кадр со своей матрицей и освещаются сразу).
 */
final class Mesh {
    /** Светится сам (лампы, неон, глаза): освещение не нужно, яркость берётся от своей лампы. */
    static final int EMIT = 64;

    /** Точечный свет. zone — битовая маска зон (0 — зал и кухня, 1 — подсобка, 2 — улица), чтобы свет не проходил сквозь стены. */
    static final class Light {
        final float x;
        final float y;
        final float z;
        final float r;
        final float g;
        final float b;
        final float radius;
        final int zones;
        float on = 1.0F;

        Light(float x, float y, float z, int rgb, float power, float radius, int zones) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = ((rgb >> 16) & 255) / 255.0F * power;
            this.g = ((rgb >> 8) & 255) / 255.0F * power;
            this.b = (rgb & 255) / 255.0F * power;
            this.radius = radius;
            this.zones = zones;
        }

        /** Вклад света в вершину с нормалью n (0 — не достаёт). */
        float k(float px, float py, float pz, float nx, float ny, float nz) {
            float dx = x - px;
            float dy = y - py;
            float dz = z - pz;
            float d2 = dx * dx + dy * dy + dz * dz;
            if (d2 >= radius * radius) {
                return 0.0F;
            }
            float d = (float) Math.sqrt(d2);
            float a = 1.0F - d / radius;
            float ndl = d > 1.0E-4F ? (dx * nx + dy * ny + dz * nz) / d : 1.0F;
            return a * a * (0.3F + 0.7F * Math.max(0.0F, ndl));
        }
    }

    // ---- вершины: x, y, z, u, v, оттенок r, g, b
    float[] v = new float[8 * 3 * 256];
    int nv;
    // ---- треугольники
    Tex[] tex = new Tex[256];
    int[] flags = new int[256];
    int[] alpha = new int[256];
    int[] zone = new int[256];
    int[] lamp = new int[256];     // для EMIT: номер лампы, от которой зависит яркость (-1 — всегда горит)
    float[] nrm = new float[256 * 3];
    int nt;
    /** Готовый цвет вершин (освещённый): r, g, b на вершину. */
    float[] lit = new float[3 * 3 * 256];

    // ---- запечённый свет статики: k по каждой лампе на вершину
    private float[] baked = new float[0];
    private int bakedLights;

    // ---- текущие настройки сборщика
    Tex curTex = Textures.WHITE;
    int curFlags = Raster.CULL;
    int curAlpha = 16;
    int curZone = 0;
    int curLamp = -1;
    float tr = 1.0F;
    float tg = 1.0F;
    float tb = 1.0F;
    /** Текселей на метр для коробок и плиток с «мировыми» UV. */
    float tpm = 32.0F;

    // ---- матрица для персонажей (3x4, строки): мир = M * локальная
    private final float[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    private final float[] stack = new float[12 * 16];
    private int sp;
    private boolean ident = true;

    void clear() {
        nv = 0;
        nt = 0;
        reset();
    }

    void reset() {
        m[0] = 1;
        m[1] = 0;
        m[2] = 0;
        m[3] = 0;
        m[4] = 0;
        m[5] = 1;
        m[6] = 0;
        m[7] = 0;
        m[8] = 0;
        m[9] = 0;
        m[10] = 1;
        m[11] = 0;
        sp = 0;
        ident = true;
        curTex = Textures.WHITE;
        curFlags = Raster.CULL;
        curAlpha = 16;
        curLamp = -1;
        tint(0xFFFFFFFF);
    }

    Mesh tex(Tex t) {
        curTex = t;
        return this;
    }

    Mesh tint(int rgb) {
        tr = ((rgb >> 16) & 255) / 255.0F;
        tg = ((rgb >> 8) & 255) / 255.0F;
        tb = (rgb & 255) / 255.0F;
        return this;
    }

    Mesh tint(float r, float g, float b) {
        tr = r;
        tg = g;
        tb = b;
        return this;
    }

    Mesh flags(int f) {
        curFlags = f;
        return this;
    }

    // ------------------------------------------------------------------ матрица
    void push() {
        System.arraycopy(m, 0, stack, sp * 12, 12);
        sp++;
    }

    void pop() {
        sp--;
        System.arraycopy(stack, sp * 12, m, 0, 12);
        ident = false;
    }

    void translate(float x, float y, float z) {
        m[3] += m[0] * x + m[1] * y + m[2] * z;
        m[7] += m[4] * x + m[5] * y + m[6] * z;
        m[11] += m[8] * x + m[9] * y + m[10] * z;
        ident = false;
    }

    /** Поворот вокруг вертикали: 0 — лицом к +z. */
    void rotY(float a) {
        float c = (float) Math.cos(a);
        float s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float m0 = m[r * 4];
            float m2 = m[r * 4 + 2];
            m[r * 4] = m0 * c - m2 * s;
            m[r * 4 + 2] = m0 * s + m2 * c;
        }
        ident = false;
    }

    /** Поворот вокруг оси X (наклон вперёд/назад, взмах ногой). */
    void rotX(float a) {
        float c = (float) Math.cos(a);
        float s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float m1 = m[r * 4 + 1];
            float m2 = m[r * 4 + 2];
            m[r * 4 + 1] = m1 * c + m2 * s;
            m[r * 4 + 2] = -m1 * s + m2 * c;
        }
        ident = false;
    }

    /** Поворот вокруг оси Z (наклон вбок, ушки). */
    void rotZ(float a) {
        float c = (float) Math.cos(a);
        float s = (float) Math.sin(a);
        for (int r = 0; r < 3; r++) {
            float m0 = m[r * 4];
            float m1 = m[r * 4 + 1];
            m[r * 4] = m0 * c + m1 * s;
            m[r * 4 + 1] = -m0 * s + m1 * c;
        }
        ident = false;
    }

    void scale(float s) {
        for (int i = 0; i < 12; i++) {
            if ((i & 3) != 3) {
                m[i] *= s;
            }
        }
        ident = false;
    }

    // ------------------------------------------------------------------ примитивы
    private final float[] q = new float[12];

    /** Вершина (локальная -> мир). */
    private void vert(float x, float y, float z, float u, float vv) {
        ensureV();
        int o = nv * 8;
        if (ident) {
            v[o] = x;
            v[o + 1] = y;
            v[o + 2] = z;
        } else {
            v[o] = m[0] * x + m[1] * y + m[2] * z + m[3];
            v[o + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
            v[o + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
        }
        v[o + 3] = u;
        v[o + 4] = vv;
        v[o + 5] = tr;
        v[o + 6] = tg;
        v[o + 7] = tb;
        nv++;
    }

    private void endTri() {
        ensureT();
        int a = (nv - 3) * 8;
        int b = a + 8;
        int c = b + 8;
        float ux = v[b] - v[a];
        float uy = v[b + 1] - v[a + 1];
        float uz = v[b + 2] - v[a + 2];
        float wx = v[c] - v[a];
        float wy = v[c + 1] - v[a + 1];
        float wz = v[c + 2] - v[a + 2];
        float nx = uy * wz - uz * wy;
        float ny = uz * wx - ux * wz;
        float nz = ux * wy - uy * wx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l > 1.0E-9F) {
            nx /= l;
            ny /= l;
            nz /= l;
        }
        nrm[nt * 3] = nx;
        nrm[nt * 3 + 1] = ny;
        nrm[nt * 3 + 2] = nz;
        tex[nt] = curTex;
        flags[nt] = curFlags;
        alpha[nt] = curAlpha;
        zone[nt] = curZone;
        lamp[nt] = curLamp;
        nt++;
    }

    /** Четырёхугольник p0..p3 (порядок против часовой, если смотреть на лицевую сторону) с UV по углам. */
    void quad(float x0, float y0, float z0, float u0, float v0,
              float x1, float y1, float z1, float u1, float v1,
              float x2, float y2, float z2, float u2, float v2,
              float x3, float y3, float z3, float u3, float v3) {
        vert(x0, y0, z0, u0, v0);
        vert(x1, y1, z1, u1, v1);
        vert(x2, y2, z2, u2, v2);
        endTri();
        vert(x0, y0, z0, u0, v0);
        vert(x2, y2, z2, u2, v2);
        vert(x3, y3, z3, u3, v3);
        endTri();
    }

    static final int F_TOP = 1;
    static final int F_BOTTOM = 2;
    static final int F_NORTH = 4;   // грань z = z1 (смотрит в +z)
    static final int F_SOUTH = 8;   // грань z = z0 (смотрит в -z)
    static final int F_EAST = 16;   // грань x = x1 (смотрит в +x)
    static final int F_WEST = 32;   // грань x = x0 (смотрит в -x)
    static final int F_ALL = 63;

    /** Коробка с UV «по миру» (tpm текселей на метр): для мебели и стен. */
    void box(float x0, float y0, float z0, float x1, float y1, float z1) {
        box(x0, y0, z0, x1, y1, z1, F_ALL, null, 0);
    }

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int faces) {
        box(x0, y0, z0, x1, y1, z1, faces, null, 0);
    }

    /** Сторона клетки при нарезке больших граней коробок (метры). */
    static final float CELL = 0.5F;

    /**
     * Коробка. front/frontFace: отдельная текстура на одну грань целиком (лицо персонажа, экран, вывеска) — растягивается
     * на всю грань без «мировых» UV. Грани с «мировыми» UV длиннее {@link #CELL} режутся на клетки: на PS1-рендере без
     * перспективной коррекции большой полигон вблизи камеры сильно «плывёт».
     */
    void box(float x0, float y0, float z0, float x1, float y1, float z1, int faces, Tex front, int frontFace) {
        Tex keep = curTex;
        if ((faces & F_TOP) != 0) {
            faceTex(front, frontFace, F_TOP, keep);
            if (curTex != keep) {
                quad(x0, y1, z0, 0, curTex.h, x0, y1, z1, 0, 0, x1, y1, z1, curTex.w, 0, x1, y1, z0, curTex.w, curTex.h);
            } else {
                floor(x0, z0, x1, z1, y1, true, CELL);
            }
        }
        if ((faces & F_BOTTOM) != 0) {
            curTex = keep;
            floor(x0, z0, x1, z1, y0, false, CELL);
        }
        if ((faces & F_NORTH) != 0) {
            faceTex(front, frontFace, F_NORTH, keep);
            if (curTex != keep) {
                float tw = curTex.w;
                float th = curTex.h;
                quad(x1, y0, z1, 0, th, x1, y1, z1, 0, 0, x0, y1, z1, tw, 0, x0, y0, z1, tw, th);
            } else {
                wallZ(z1, x0, x1, y0, y1, true, CELL);
            }
        }
        if ((faces & F_SOUTH) != 0) {
            faceTex(front, frontFace, F_SOUTH, keep);
            if (curTex != keep) {
                float tw = curTex.w;
                float th = curTex.h;
                quad(x0, y0, z0, 0, th, x0, y1, z0, 0, 0, x1, y1, z0, tw, 0, x1, y0, z0, tw, th);
            } else {
                wallZ(z0, x0, x1, y0, y1, false, CELL);
            }
        }
        if ((faces & F_EAST) != 0) {
            faceTex(front, frontFace, F_EAST, keep);
            if (curTex != keep) {
                float tw = curTex.w;
                float th = curTex.h;
                quad(x1, y0, z0, 0, th, x1, y1, z0, 0, 0, x1, y1, z1, tw, 0, x1, y0, z1, tw, th);
            } else {
                wallX(x1, z0, z1, y0, y1, true, CELL);
            }
        }
        if ((faces & F_WEST) != 0) {
            faceTex(front, frontFace, F_WEST, keep);
            if (curTex != keep) {
                float tw = curTex.w;
                float th = curTex.h;
                quad(x0, y0, z1, 0, th, x0, y1, z1, 0, 0, x0, y1, z0, tw, 0, x0, y0, z0, tw, th);
            } else {
                wallX(x0, z0, z1, y0, y1, false, CELL);
            }
        }
        curTex = keep;
    }

    private void faceTex(Tex front, int frontFace, int face, Tex keep) {
        curTex = front != null && frontFace == face ? front : keep;
    }

    /** Горизонтальная плитка (пол — лицом вверх, потолок — вниз), порезанная на клетки cell метров: так меньше «плывёт» текстура. */
    void floor(float x0, float z0, float x1, float z1, float y, boolean up, float cell) {
        float k = tpm;
        for (float a = x0; a < x1 - 1.0E-4F; a += cell) {
            float b = Math.min(x1, a + cell);
            for (float c = z0; c < z1 - 1.0E-4F; c += cell) {
                float d = Math.min(z1, c + cell);
                if (up) {
                    quad(a, y, c, a * k, c * k, a, y, d, a * k, d * k, b, y, d, b * k, d * k, b, y, c, b * k, c * k);
                } else {
                    quad(a, y, c, a * k, c * k, b, y, c, b * k, c * k, b, y, d, b * k, d * k, a, y, d, a * k, d * k);
                }
            }
        }
    }

    /**
     * Стена в плоскости z = zc от x0 до x1, высота y0..y1. facePlusZ — лицом в +z (в зал, если зал с большим z).
     * vOff/vScale — текстура по высоте (для полосы-шахматки).
     */
    void wallZ(float zc, float x0, float x1, float y0, float y1, boolean facePlusZ, float cell) {
        float k = tpm;
        for (float a = x0; a < x1 - 1.0E-4F; a += cell) {
            float b = Math.min(x1, a + cell);
            for (float c = y0; c < y1 - 1.0E-4F; c += cell) {
                float d = Math.min(y1, c + cell);
                if (facePlusZ) {
                    quad(b, c, zc, -b * k, -c * k, b, d, zc, -b * k, -d * k, a, d, zc, -a * k, -d * k, a, c, zc, -a * k, -c * k);
                } else {
                    quad(a, c, zc, a * k, -c * k, a, d, zc, a * k, -d * k, b, d, zc, b * k, -d * k, b, c, zc, b * k, -c * k);
                }
            }
        }
    }

    /** Стена в плоскости x = xc от z0 до z1. facePlusX — лицом в +x. */
    void wallX(float xc, float z0, float z1, float y0, float y1, boolean facePlusX, float cell) {
        float k = tpm;
        for (float a = z0; a < z1 - 1.0E-4F; a += cell) {
            float b = Math.min(z1, a + cell);
            for (float c = y0; c < y1 - 1.0E-4F; c += cell) {
                float d = Math.min(y1, c + cell);
                if (facePlusX) {
                    quad(xc, c, a, a * k, -c * k, xc, d, a, a * k, -d * k, xc, d, b, b * k, -d * k, xc, c, b, b * k, -c * k);
                } else {
                    quad(xc, c, b, -b * k, -c * k, xc, d, b, -b * k, -d * k, xc, d, a, -a * k, -d * k, xc, c, a, -a * k, -c * k);
                }
            }
        }
    }

    /** Картинка целиком на прямоугольнике в плоскости z = zc (вывеска, меню, плакат). */
    void picZ(Tex t, float zc, float x0, float x1, float y0, float y1, boolean facePlusZ) {
        Tex keep = curTex;
        curTex = t;
        if (facePlusZ) {
            quad(x1, y0, zc, 0, t.h, x1, y1, zc, 0, 0, x0, y1, zc, t.w, 0, x0, y0, zc, t.w, t.h);
        } else {
            quad(x0, y0, zc, 0, t.h, x0, y1, zc, 0, 0, x1, y1, zc, t.w, 0, x1, y0, zc, t.w, t.h);
        }
        curTex = keep;
    }

    /** Картинка на плоскости x = xc. */
    void picX(Tex t, float xc, float z0, float z1, float y0, float y1, boolean facePlusX) {
        Tex keep = curTex;
        curTex = t;
        if (facePlusX) {
            quad(xc, y0, z0, 0, t.h, xc, y1, z0, 0, 0, xc, y1, z1, t.w, 0, xc, y0, z1, t.w, t.h);
        } else {
            quad(xc, y0, z1, 0, t.h, xc, y1, z1, 0, 0, xc, y1, z0, t.w, 0, xc, y0, z0, t.w, t.h);
        }
        curTex = keep;
    }

    // ------------------------------------------------------------------ свет
    /** Запечь вклад каждой лампы в вершины (для статики, один раз). */
    void bake(Light[] lights) {
        bakedLights = lights.length;
        baked = new float[nv * bakedLights];
        for (int t = 0; t < nt; t++) {
            if ((flags[t] & EMIT) != 0) {
                continue;
            }
            float nx = nrm[t * 3];
            float ny = nrm[t * 3 + 1];
            float nz = nrm[t * 3 + 2];
            int zb = 1 << zone[t];
            for (int c = 0; c < 3; c++) {
                int vi = t * 3 + c;
                int o = vi * 8;
                for (int l = 0; l < bakedLights; l++) {
                    Light L = lights[l];
                    baked[vi * bakedLights + l] = (L.zones & zb) != 0 ? L.k(v[o], v[o + 1], v[o + 2], nx, ny, nz) : 0.0F;
                }
            }
        }
    }

    /** Цвет вершин статики по текущей «включённости» ламп. amb — фоновый свет по зонам (r, g, b на зону). */
    void relight(Light[] lights, float[] amb) {
        ensureLit();
        for (int t = 0; t < nt; t++) {
            boolean emit = (flags[t] & EMIT) != 0;
            int zi = zone[t] * 3;
            float ar = amb[zi];
            float ag = amb[zi + 1];
            float ab = amb[zi + 2];
            float lampK = emit ? (lamp[t] < 0 ? 1.0F : 0.12F + 0.88F * lights[lamp[t]].on) : 0.0F;
            for (int c = 0; c < 3; c++) {
                int vi = t * 3 + c;
                int o = vi * 8;
                float r;
                float g;
                float b;
                if (emit) {
                    r = v[o + 5] * lampK;
                    g = v[o + 6] * lampK;
                    b = v[o + 7] * lampK;
                } else {
                    float lr = ar;
                    float lg = ag;
                    float lb = ab;
                    int base = vi * bakedLights;
                    for (int l = 0; l < bakedLights; l++) {
                        float k = baked[base + l];
                        if (k > 0.0F) {
                            Light L = lights[l];
                            float on = L.on;
                            lr += L.r * k * on;
                            lg += L.g * k * on;
                            lb += L.b * k * on;
                        }
                    }
                    r = Math.min(2.0F, v[o + 5] * lr);
                    g = Math.min(2.0F, v[o + 6] * lg);
                    b = Math.min(2.0F, v[o + 7] * lb);
                }
                lit[vi * 3] = r;
                lit[vi * 3 + 1] = g;
                lit[vi * 3 + 2] = b;
            }
        }
    }

    /** Освещение для динамики (персонажи, предметы): считается сразу по всем лампам. */
    void lightNow(Light[] lights, float[] amb) {
        ensureLit();
        for (int t = 0; t < nt; t++) {
            boolean emit = (flags[t] & EMIT) != 0;
            float nx = nrm[t * 3];
            float ny = nrm[t * 3 + 1];
            float nz = nrm[t * 3 + 2];
            int zb = 1 << zone[t];
            int zi = zone[t] * 3;
            for (int c = 0; c < 3; c++) {
                int vi = t * 3 + c;
                int o = vi * 8;
                float r;
                float g;
                float b;
                if (emit) {
                    float lampK = lamp[t] < 0 ? 1.0F : 0.12F + 0.88F * lights[lamp[t]].on;
                    r = v[o + 5] * lampK;
                    g = v[o + 6] * lampK;
                    b = v[o + 7] * lampK;
                } else {
                    float lr = amb[zi];
                    float lg = amb[zi + 1];
                    float lb = amb[zi + 2];
                    for (Light L : lights) {
                        if (L.on > 0.0F && (L.zones & zb) != 0) {
                            float k = L.k(v[o], v[o + 1], v[o + 2], nx, ny, nz) * L.on;
                            lr += L.r * k;
                            lg += L.g * k;
                            lb += L.b * k;
                        }
                    }
                    r = Math.min(2.0F, v[o + 5] * lr);
                    g = Math.min(2.0F, v[o + 6] * lg);
                    b = Math.min(2.0F, v[o + 7] * lb);
                }
                lit[vi * 3] = r;
                lit[vi * 3 + 1] = g;
                lit[vi * 3 + 2] = b;
            }
        }
    }

    private final float[] tv = new float[24];

    /** Нарисовать всё (после relight/lightNow). */
    void draw(Raster ra) {
        for (int t = 0; t < nt; t++) {
            for (int c = 0; c < 3; c++) {
                int vi = t * 3 + c;
                int o = vi * 8;
                int d = c * 8;
                tv[d] = v[o];
                tv[d + 1] = v[o + 1];
                tv[d + 2] = v[o + 2];
                tv[d + 3] = v[o + 3];
                tv[d + 4] = v[o + 4];
                tv[d + 5] = lit[vi * 3];
                tv[d + 6] = lit[vi * 3 + 1];
                tv[d + 7] = lit[vi * 3 + 2];
            }
            int f = flags[t];
            if ((f & EMIT) != 0) {
                f |= Raster.HALFFOG;
            }
            ra.tri(tex[t], f & ~EMIT, alpha[t], tv);
        }
    }

    // ------------------------------------------------------------------ рост массивов
    private void ensureV() {
        if ((nv + 1) * 8 > v.length) {
            v = Arrays.copyOf(v, v.length * 2);
        }
    }

    private void ensureT() {
        if (nt + 1 > tex.length) {
            int n = tex.length * 2;
            tex = Arrays.copyOf(tex, n);
            flags = Arrays.copyOf(flags, n);
            alpha = Arrays.copyOf(alpha, n);
            zone = Arrays.copyOf(zone, n);
            lamp = Arrays.copyOf(lamp, n);
            nrm = Arrays.copyOf(nrm, n * 3);
        }
    }

    private void ensureLit() {
        if (lit.length < nt * 9) {
            lit = new float[Math.max(nt * 9, lit.length * 2)];
        }
    }
}
