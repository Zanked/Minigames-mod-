package com.example.miniconsole.fps.core;

/** Небольшие математические помощники без аллокаций. Ядро игры не зависит от Minecraft. */
public final class MathUtil {
    private MathUtil() {}

    public static final float PI = (float) Math.PI;
    public static final float DEG = PI / 180f;

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    public static float smooth(float t) {
        t = clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Угол в диапазоне (-PI, PI]. */
    public static float wrap(float a) {
        while (a > PI) a -= 2 * PI;
        while (a <= -PI) a += 2 * PI;
        return a;
    }

    /** Плавное приближение угла: не больше maxStep за шаг. */
    public static float approachAngle(float cur, float target, float maxStep) {
        float d = wrap(target - cur);
        if (d > maxStep) d = maxStep;
        if (d < -maxStep) d = -maxStep;
        return wrap(cur + d);
    }

    public static float approach(float cur, float target, float step) {
        if (cur < target) return Math.min(target, cur + step);
        return Math.max(target, cur - step);
    }

    /** Детерминированный хеш 0..1 по целым координатам. */
    public static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    public static float hash(float x, float y, float z) {
        return hash((int) Math.floor(x * 7.31f), (int) Math.floor(y * 5.17f), (int) Math.floor(z * 3.71f));
    }

    public static float len(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public static float dist(float ax, float ay, float az, float bx, float by, float bz) {
        return len(ax - bx, ay - by, az - bz);
    }

    public static float dist2(float ax, float az, float bx, float bz) {
        float dx = ax - bx, dz = az - bz;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    /** Направление взгляда по рысканию/тангажу (рыскание 0 = -Z, по часовой при взгляде сверху = +X). */
    public static float dirX(float yaw, float pitch) {
        return (float) (Math.sin(yaw) * Math.cos(pitch));
    }

    public static float dirY(float pitch) {
        return (float) -Math.sin(pitch);
    }

    public static float dirZ(float yaw, float pitch) {
        return (float) (-Math.cos(yaw) * Math.cos(pitch));
    }

    /** Рыскание, смотрящее вдоль (dx, dz). */
    public static float yawOf(float dx, float dz) {
        return (float) Math.atan2(dx, -dz);
    }

    public static float pitchOf(float dx, float dy, float dz) {
        return (float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz));
    }
}
