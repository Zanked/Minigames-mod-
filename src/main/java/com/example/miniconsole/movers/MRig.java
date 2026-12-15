package com.example.miniconsole.movers;

/** Отрисовка зверька из 6 частей с позами, мягкие тени-пятна и частицы-квадратики. Общее для кафе и курьера. */
final class MRig {
    static final int STAND = 0;
    static final int CARRY = 1;
    static final int CHEER = 2;
    static final int SIT = 3;
    static final int WAVE = 4;
    static final int EAT = 5;
    static final int RIDE = 6;
    static final int SNEAK = 7;

    private static final float[] M = new float[9];
    private static final float[] P = new float[9];
    private static final float[] MM = new float[9];
    private static final float[] O = new float[3];
    private static final float[] T = new float[24];
    private static final float[][] PIV = {{0, 0, 0}, {0, 0.58F, 0}, {-0.26F, 0.54F, 0}, {0.26F, 0.54F, 0}, {-0.11F, 0.24F, 0}, {0.11F, 0.24F, 0}};

    /** Яркость зверька (свет вокруг): 1 — как днём. */
    static float tint = 1.0F;

    private MRig() {
    }

    /** roll — кувырок (бок), pitch — наклон вперёд, scale — размер. */
    static void draw(MRaster r, MMesh[] parts, float x, float y, float z, float yaw, float walk, float amp, int pose, float t,
                     float roll, float scale) {
        if (!r.sphere(x, y + 0.6F * scale, z, 0.9F * scale)) {
            return;
        }
        float swing = (float) Math.sin(walk) * 0.75F * amp;
        float bob = Math.abs((float) Math.sin(walk)) * 0.05F * amp;
        float lean = 0.05F * amp;
        float armL;
        float armR;
        float legL = -swing;
        float legR = swing;
        float hop = 0.0F;
        switch (pose) {
            case CARRY -> {
                armL = -1.45F;
                armR = -1.45F;
            }
            case CHEER -> {
                armL = -2.7F + (float) Math.sin(t * 9.0F) * 0.3F;
                armR = -2.7F - (float) Math.sin(t * 9.0F) * 0.3F;
                hop = Math.abs((float) Math.sin(t * 6.0F)) * 0.15F;
            }
            case SIT, EAT -> {
                legL = -1.5F;
                legR = -1.5F;
                armL = pose == EAT ? -1.2F - Math.abs((float) Math.sin(t * 7.0F)) * 0.6F : -0.3F;
                armR = pose == EAT ? -1.2F - Math.abs((float) Math.cos(t * 7.0F)) * 0.6F : -0.3F;
                bob = 0.0F;
                lean = 0.0F;
            }
            case WAVE -> {
                armL = swing;
                armR = -2.3F + (float) Math.sin(t * 10.0F) * 0.4F;
            }
            case RIDE -> {
                armL = -1.25F;
                armR = -1.25F;
                legL = -0.15F;
                legR = 0.15F;
                bob = 0.0F;
                lean = 0.12F;
            }
            case SNEAK -> {
                armL = -0.9F + swing * 0.4F;
                armR = -0.9F - swing * 0.4F;
                lean = 0.35F;
            }
            default -> {
                armL = swing;
                armR = -swing;
            }
        }
        float headTilt = (float) Math.sin(t * 2.0F + x) * 0.04F;
        MMesh.rotYXZ(M, yaw, lean, roll);
        float[] rots = {0.0F, headTilt, armL, armR, legL, legR};
        for (int i = 0; i < 6; i++) {
            float side = (i == 2 ? 1 : i == 3 ? -1 : 0) * 0.1F;
            MMesh.rotYXZ(P, 0.0F, rots[i], side);
            MMesh.mul(M, P, MM);
            float py = PIV[i][1] + (i >= 4 ? 0.0F : bob);
            MMesh.apply(M, PIV[i][0] * scale, py * scale, PIV[i][2] * scale, O);
            parts[i].draw(r, MM, x + O[0], y + hop + O[1], z + O[2], scale, scale, scale, tint, MRaster.CULL);
        }
    }

    /** Мягкая тень-эллипс (умножение кадра). */
    static void shadow(MRaster r, float x, float y, float z, float ax, float az, float yaw, float strength) {
        if (!r.sphere(x, y, z, Math.max(ax, az) + 0.1F)) {
            return;
        }
        float k = 1.0F - 0.28F * strength;
        float mr = k * 0.97F;
        float mg = k * 0.95F;
        float mb = Math.min(1.0F, k * 1.04F);
        float c = (float) Math.cos(yaw);
        float s = (float) Math.sin(yaw);
        int seg = 12;
        float yy = y + 0.025F;
        for (int i = 0; i < seg; i++) {
            float a0 = (float) (i * Math.PI * 2 / seg);
            float a1 = (float) ((i + 1) * Math.PI * 2 / seg);
            float lx0 = (float) Math.cos(a0) * ax;
            float lz0 = (float) Math.sin(a0) * az;
            float lx1 = (float) Math.cos(a1) * ax;
            float lz1 = (float) Math.sin(a1) * az;
            put(0, x, yy, z, mr, mg, mb);
            put(8, x + lx0 * c + lz0 * s, yy, z - lx0 * s + lz0 * c, mr, mg, mb);
            put(16, x + lx1 * c + lz1 * s, yy, z - lx1 * s + lz1 * c, mr, mg, mb);
            r.tri(T, 0, 0, MRaster.MUL);
        }
    }

    /** Лужа: неровное голубоватое пятно, которое затемняет пол под собой (как мокрое), и блик. */
    static void puddle(MRaster r, float x, float y, float z, float rad, int seed) {
        if (!r.sphere(x, y, z, rad + 0.1F)) {
            return;
        }
        int seg = 14;
        float yy = y + 0.02F;
        float prev = 0;
        float first = 0;
        for (int i = 0; i <= seg; i++) {
            float a = (float) (i * Math.PI * 2 / seg);
            float k = i == seg ? first : rad * (0.78F + 0.22F * (float) Math.sin(a * 3 + seed * 1.7F) * (float) Math.cos(a * 2 + seed));
            if (i == 0) {
                first = k;
            }
            if (i > 0) {
                float a0 = (float) ((i - 1) * Math.PI * 2 / seg);
                put(0, x, yy, z, 0.5F, 0.62F, 0.9F);
                put(8, x + (float) Math.cos(a0) * prev, yy, z + (float) Math.sin(a0) * prev, 0.72F, 0.8F, 0.98F);
                put(16, x + (float) Math.cos(a) * k, yy, z + (float) Math.sin(a) * k, 0.72F, 0.8F, 0.98F);
                r.tri(T, 0, 0, MRaster.MUL);
            }
            prev = k;
        }
        // блик
        float hx = x - rad * 0.25F;
        float hz = z - rad * 0.2F;
        put(0, hx - 0.12F, yy + 0.003F, hz, 200, 225, 255);
        put(8, hx + 0.12F, yy + 0.003F, hz - 0.03F, 200, 225, 255);
        put(16, hx + 0.1F, yy + 0.003F, hz + 0.03F, 200, 225, 255);
        r.tri(T, 0, 0, 0);
    }

    /** Квадратик-частица, повёрнутый к камере (rx, rz — «вправо» камеры). */
    static void dot(MRaster r, float x, float y, float z, float s, int col, float rx, float rz) {
        float cr = (col >> 16) & 255;
        float cg = (col >> 8) & 255;
        float cb = col & 255;
        put(0, x - rx * s, y - s, z - rz * s, cr, cg, cb);
        put(8, x + rx * s, y - s, z + rz * s, cr, cg, cb);
        put(16, x + rx * s, y + s, z + rz * s, cr, cg, cb);
        r.tri(T, 0, 0, MRaster.NOFOG);
        put(0, x - rx * s, y - s, z - rz * s, cr, cg, cb);
        put(8, x + rx * s, y + s, z + rz * s, cr, cg, cb);
        put(16, x - rx * s, y + s, z - rz * s, cr, cg, cb);
        r.tri(T, 0, 0, MRaster.NOFOG);
    }

    private static void put(int o, float x, float y, float z, float cr, float cg, float cb) {
        T[o] = x;
        T[o + 1] = y;
        T[o + 2] = z;
        T[o + 3] = 0;
        T[o + 4] = 0;
        T[o + 5] = cr;
        T[o + 6] = cg;
        T[o + 7] = cb;
    }

    private static final float[] R = new float[9];

    /** Предмет-меш с поворотом вокруг y. */
    static void item(MRaster r, MMesh m, float x, float y, float z, float yaw, float scale, float tint) {
        MMesh.rotYXZ(R, yaw, 0.0F, 0.0F);
        m.draw(r, R, x, y, z, scale, scale, scale, tint, MRaster.CULL);
    }
}
