package com.example.miniconsole.fps.core.world;

/**
 * Твёрдое тело карты: параллелепипед по осям или пандус (параллелепипед, срезанный наклонной плоскостью сверху).
 * У пандуса верх поднимается от y0 до y1 вдоль оси {@code axis} (0 — X, 2 — Z) в сторону {@code sign}.
 */
public class Solid {
    public final float x0, y0, z0, x1, y1, z1;
    public final boolean ramp;
    public final int axis, sign;
    public final Material mat;
    /** Только для пуль и зрения (например, тонкая ткань не держит игрока, но...) — здесь: участвует ли в движении. */
    public final boolean blocksMove;
    public final boolean blocksBullets;
    public int stamp; // для обхода сетки без повторов

    public Solid(float x0, float y0, float z0, float x1, float y1, float z1, Material mat) {
        this(x0, y0, z0, x1, y1, z1, mat, false, 0, 0, true, true);
    }

    public Solid(float x0, float y0, float z0, float x1, float y1, float z1, Material mat,
                 boolean ramp, int axis, int sign, boolean blocksMove, boolean blocksBullets) {
        this.x0 = Math.min(x0, x1);
        this.y0 = Math.min(y0, y1);
        this.z0 = Math.min(z0, z1);
        this.x1 = Math.max(x0, x1);
        this.y1 = Math.max(y0, y1);
        this.z1 = Math.max(z0, z1);
        this.mat = mat;
        this.ramp = ramp;
        this.axis = axis;
        this.sign = sign;
        this.blocksMove = blocksMove;
        this.blocksBullets = blocksBullets;
    }

    public static Solid ramp(float x0, float z0, float x1, float z1, float base, float low, float high, int axis, int sign, Material m) {
        // низ пандуса — base, верх линейно растёт от low к high; храним y0=base, y1=high, а low — через долю
        return new RampSolid(x0, base, z0, x1, high, z1, m, axis, sign, low);
    }

    /** Высота верхней поверхности в точке (x, z). */
    public float topAt(float x, float z) {
        return y1;
    }

    /** Наибольшая высота верха над прямоугольником [ax0,ax1]x[az0,az1] (пересечённым с телом). */
    public float maxTop(float ax0, float az0, float ax1, float az1) {
        return y1;
    }

    public boolean overlapsXZ(float ax0, float az0, float ax1, float az1) {
        return ax1 > x0 && ax0 < x1 && az1 > z0 && az0 < z1;
    }

    /** Пересекается ли с коробкой (для движения). */
    public boolean intersects(float bx0, float by0, float bz0, float bx1, float by1, float bz1) {
        if (!overlapsXZ(bx0, bz0, bx1, bz1)) return false;
        if (by1 <= y0) return false;
        return by0 < maxTop(bx0, bz0, bx1, bz1) - 1e-4f;
    }

    /**
     * Луч (o + d*t). Возвращает t входа или -1. В {@code n} пишет нормаль входа.
     */
    public float raycast(float ox, float oy, float oz, float dx, float dy, float dz, float maxT, float[] n) {
        float tmin = 0f, tmax = maxT;
        int axisHit = -1;
        float sgn = 0;
        // X
        if (Math.abs(dx) < 1e-9f) {
            if (ox < x0 || ox > x1) return -1;
        } else {
            float inv = 1f / dx;
            float t0 = (x0 - ox) * inv, t1 = (x1 - ox) * inv;
            float s = -1;
            if (t0 > t1) { float tt = t0; t0 = t1; t1 = tt; s = 1; }
            if (t0 > tmin) { tmin = t0; axisHit = 0; sgn = s; }
            if (t1 < tmax) tmax = t1;
            if (tmin > tmax) return -1;
        }
        if (Math.abs(dy) < 1e-9f) {
            if (oy < y0 || oy > y1) return -1;
        } else {
            float inv = 1f / dy;
            float t0 = (y0 - oy) * inv, t1 = (y1 - oy) * inv;
            float s = -1;
            if (t0 > t1) { float tt = t0; t0 = t1; t1 = tt; s = 1; }
            if (t0 > tmin) { tmin = t0; axisHit = 1; sgn = s; }
            if (t1 < tmax) tmax = t1;
            if (tmin > tmax) return -1;
        }
        if (Math.abs(dz) < 1e-9f) {
            if (oz < z0 || oz > z1) return -1;
        } else {
            float inv = 1f / dz;
            float t0 = (z0 - oz) * inv, t1 = (z1 - oz) * inv;
            float s = -1;
            if (t0 > t1) { float tt = t0; t0 = t1; t1 = tt; s = 1; }
            if (t0 > tmin) { tmin = t0; axisHit = 2; sgn = s; }
            if (t1 < tmax) tmax = t1;
            if (tmin > tmax) return -1;
        }
        if (axisHit < 0) return -1; // луч начинается внутри тела — его не считаем (запекание света у реквизита)
        n[0] = axisHit == 0 ? sgn : 0;
        n[1] = axisHit == 1 ? sgn : 0;
        n[2] = axisHit == 2 ? sgn : 0;
        return tmin;
    }

    public float cx() { return (x0 + x1) * 0.5f; }
    public float cz() { return (z0 + z1) * 0.5f; }

    /** Пандус. */
    public static final class RampSolid extends Solid {
        public final float low;

        RampSolid(float x0, float y0, float z0, float x1, float y1, float z1, Material m, int axis, int sign, float low) {
            super(x0, y0, z0, x1, y1, z1, m, true, axis, sign, true, true);
            this.low = low;
        }

        private float frac(float x, float z) {
            float t = axis == 0 ? (x - x0) / (x1 - x0) : (z - z0) / (z1 - z0);
            if (t < 0) t = 0;
            if (t > 1) t = 1;
            return sign > 0 ? t : 1 - t;
        }

        @Override
        public float topAt(float x, float z) {
            return low + (y1 - low) * frac(x, z);
        }

        @Override
        public float maxTop(float ax0, float az0, float ax1, float az1) {
            float ix0 = Math.max(ax0, x0), ix1 = Math.min(ax1, x1), iz0 = Math.max(az0, z0), iz1 = Math.min(az1, z1);
            float hx = axis == 0 ? (sign > 0 ? ix1 : ix0) : (ix0 + ix1) * 0.5f;
            float hz = axis == 2 ? (sign > 0 ? iz1 : iz0) : (iz0 + iz1) * 0.5f;
            return topAt(hx, hz);
        }

        @Override
        public float raycast(float ox, float oy, float oz, float dx, float dy, float dz, float maxT, float[] n) {
            float t = super.raycast(ox, oy, oz, dx, dy, dz, maxT, n);
            if (t < 0) return -1;
            // плоскость: y = low + k * (u - u0) (u = x или z), внутри: y <= plane
            float len = axis == 0 ? (x1 - x0) : (z1 - z0);
            float k = (y1 - low) / len * (sign > 0 ? 1 : -1);
            float u0 = axis == 0 ? (sign > 0 ? x0 : x1) : (sign > 0 ? z0 : z1);
            float ou = axis == 0 ? ox : oz, du = axis == 0 ? dx : dz;
            // f(t) = oy + dy t - low - k (ou + du t - u0) ; внутри при f <= 0
            float a = dy - k * du;
            float b = oy - low - k * (ou - u0);
            float fEnter = a * t + b;
            if (fEnter <= 1e-4f) return t; // вход через грань коробки ниже плоскости
            if (a >= 0) return -1; // уходит выше
            float tp = -b / a;
            // выход из коробки
            float[] tmp = TMP.get();
            float tExit = exitT(ox, oy, oz, dx, dy, dz);
            if (tp < t || tp > tExit || tp > maxT) return -1;
            float nx = axis == 0 ? -k : 0, nz = axis == 2 ? -k : 0, ny = 1;
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            n[0] = nx / l;
            n[1] = ny / l;
            n[2] = nz / l;
            return tp;
        }

        private static final ThreadLocal<float[]> TMP = ThreadLocal.withInitial(() -> new float[3]);

        private float exitT(float ox, float oy, float oz, float dx, float dy, float dz) {
            float tmax = Float.MAX_VALUE;
            if (Math.abs(dx) > 1e-9f) tmax = Math.min(tmax, Math.max((x0 - ox) / dx, (x1 - ox) / dx));
            if (Math.abs(dy) > 1e-9f) tmax = Math.min(tmax, Math.max((y0 - oy) / dy, (y1 - oy) / dy));
            if (Math.abs(dz) > 1e-9f) tmax = Math.min(tmax, Math.max((z0 - oz) / dz, (z1 - oz) / dz));
            return tmax;
        }
    }
}
