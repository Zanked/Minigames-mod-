package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.game.Projectiles;
import com.example.miniconsole.fps.core.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Расчёт броска гранаты, как «раскидки» у игроков: перебираем углы и проигрываем полёт с отскоками,
 * выбираем бросок, который ляжет ближе всего к цели. Результаты кэшируются.
 */
public final class Throws {
    private final World w;
    private final World.Hit hit = new World.Hit();
    private final Map<Long, float[]> cache = new HashMap<>();

    public Throws(World w) {
        this.w = w;
    }

    /** Возвращает {yaw, pitch, strength, error} или null. */
    public float[] solve(float fx, float fy, float fz, float tx, float ty, float tz, boolean airburst) {
        long key = ((long) Math.round(fx) * 73856093L) ^ ((long) Math.round(fz) * 19349663L) ^ ((long) Math.round(tx) * 83492791L)
                ^ ((long) Math.round(tz) * 2654435761L) ^ (airburst ? 1 : 0);
        float[] c = cache.get(key);
        if (c != null) return c[3] < 3.5f ? c : null;
        float baseYaw = MathUtil.yawOf(tx - fx, tz - fz);
        float[] best = null;
        float bestErr = 1e9f;
        float[] strengths = {1f, 0.7f, 0.42f};
        for (float s : strengths) {
            for (int dy = -1; dy <= 1; dy++) {
                float yaw = baseYaw + dy * 0.03f;
                for (int pi = 0; pi < 15; pi++) {
                    float pitch = -1.25f + pi * 0.15f;
                    float err = simulate(fx, fy, fz, yaw, pitch, s, tx, ty, tz, airburst);
                    if (err < bestErr) {
                        bestErr = err;
                        best = new float[]{yaw, pitch, s, err};
                    }
                }
            }
            if (bestErr < 1.2f) break;
        }
        if (best == null) best = new float[]{baseYaw, -0.4f, 1f, 1e9f};
        cache.put(key, best);
        return best[3] < 3.5f ? best : null;
    }

    private float simulate(float x, float y, float z, float yaw, float pitch, float strength, float tx, float ty, float tz, boolean airburst) {
        float pt = pitch - 0.12f * (1 - Math.abs(pitch));
        float speed = 6f + 13.5f * strength;
        float vx = MathUtil.dirX(yaw, pt) * speed, vy = MathUtil.dirY(pt) * speed + 1.2f, vz = MathUtil.dirZ(yaw, pt) * speed;
        x += MathUtil.dirX(yaw, pt) * 0.4f;
        z += MathUtil.dirZ(yaw, pt) * 0.4f;
        float dt = 1f / 64f / 2f;
        float best = 1e9f;
        for (int i = 0; i < 64 * 2 * 4; i++) {
            vy -= Projectiles.G * dt;
            float sp = MathUtil.len(vx, vy, vz);
            if (sp > 1e-4f) {
                float dx = vx / sp, dyy = vy / sp, dz = vz / sp;
                if (w.raycast(x, y, z, dx, dyy, dz, sp * dt + 0.06f, hit, false)) {
                    float t = Math.max(0, hit.t - 0.05f);
                    x += dx * t;
                    y += dyy * t;
                    z += dz * t;
                    float vn = vx * hit.nx + vy * hit.ny + vz * hit.nz;
                    vx -= 1.45f * vn * hit.nx;
                    vy -= 1.45f * vn * hit.ny;
                    vz -= 1.45f * vn * hit.nz;
                    vx *= 0.65f;
                    vz *= 0.65f;
                    vy *= 0.55f;
                } else {
                    x += vx * dt;
                    y += vy * dt;
                    z += vz * dt;
                }
            }
            float tSec = i * dt;
            if (airburst && tSec >= 1.55f) return MathUtil.dist(x, y, z, tx, ty, tz);
            if (!airburst && sp < 0.6f && tSec > 0.6f) return MathUtil.dist(x, y, z, tx, ty, tz);
            if (y < -10) return 1e9f;
        }
        return MathUtil.dist(x, y, z, tx, ty, tz) + 2f;
    }
}
