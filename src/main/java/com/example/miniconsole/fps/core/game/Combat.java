package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.world.Solid;
import com.example.miniconsole.fps.core.world.World;

import java.util.List;
import java.util.Random;

/**
 * Стрельба лучом: разброс от движения/прыжка/приседа, отдача по шаблону, хитбоксы (голова, грудь, живот, ноги),
 * прострел тонких материалов, падение урона с дистанцией, броня и шлем, ножевые удары в спину.
 */
public final class Combat {
    public static final int HEAD = 0, CHEST = 1, STOMACH = 2, LEGS = 3;
    public static final float[] MULT = {4f, 1f, 1.25f, 0.75f};

    private final Match m;
    private final World w;
    private final World.Hit hit = new World.Hit();
    private final float[] box = new float[6];

    public Combat(Match m) {
        this.m = m;
        this.w = m.map.world;
    }

    /** Коробка хитбокса части тела. */
    public void hitbox(Player p, int part, float[] b) {
        float h = p.height();
        float hw;
        float y0, y1;
        switch (part) {
            case HEAD -> {
                hw = 0.22f;
                y0 = p.y + h - 0.44f;
                y1 = p.y + h;
            }
            case CHEST -> {
                hw = 0.3f;
                y0 = p.y + h * 0.53f;
                y1 = p.y + h - 0.44f;
            }
            case STOMACH -> {
                hw = 0.25f;
                y0 = p.y + h * 0.4f;
                y1 = p.y + h * 0.53f;
            }
            default -> {
                hw = 0.22f;
                y0 = p.y;
                y1 = p.y + h * 0.4f;
            }
        }
        b[0] = p.x - hw;
        b[1] = y0;
        b[2] = p.z - hw;
        b[3] = p.x + hw;
        b[4] = y1;
        b[5] = p.z + hw;
    }

    static float rayBox(float ox, float oy, float oz, float dx, float dy, float dz, float[] b, float maxT) {
        float tmin = 0, tmax = maxT;
        for (int a = 0; a < 3; a++) {
            float o = a == 0 ? ox : a == 1 ? oy : oz, d = a == 0 ? dx : a == 1 ? dy : dz;
            float lo = b[a], hi = b[a + 3];
            if (Math.abs(d) < 1e-9f) {
                if (o < lo || o > hi) return -1;
            } else {
                float t0 = (lo - o) / d, t1 = (hi - o) / d;
                if (t0 > t1) { float t = t0; t0 = t1; t1 = t; }
                tmin = Math.max(tmin, t0);
                tmax = Math.min(tmax, t1);
                if (tmin > tmax) return -1;
            }
        }
        return tmin;
    }

    /** Ближайший игрок на луче. out: [0] — дистанция, [1] — часть тела. */
    public Player rayPlayers(Player shooter, float ox, float oy, float oz, float dx, float dy, float dz, float maxT, float[] out) {
        Player best = null;
        float bestT = maxT;
        int bestPart = -1;
        for (Player p : m.players) {
            if (p == shooter || !p.alive) continue;
            // быстрый отсев по сфере
            float cx = p.x - ox, cy = p.y + 0.9f - oy, cz = p.z - oz;
            float proj = cx * dx + cy * dy + cz * dz;
            if (proj < -1 || proj > bestT + 1) continue;
            float d2 = cx * cx + cy * cy + cz * cz - proj * proj;
            if (d2 > 1.6f) continue;
            for (int part = 0; part < 4; part++) {
                hitbox(p, part, box);
                float t = rayBox(ox, oy, oz, dx, dy, dz, box, bestT);
                if (t >= 0 && t < bestT) {
                    bestT = t;
                    best = p;
                    bestPart = part;
                }
            }
        }
        out[0] = bestT;
        out[1] = bestPart;
        return best;
    }

    /** Текущий разброс оружия (радианы). */
    public float spread(Player p) {
        Weapon wpn = p.weapon();
        float s = wpn.spread;
        float frac = MathUtil.clamp(p.speedNow / Math.max(1f, wpn.speed), 0f, 1.2f);
        s += wpn.moveSpread * frac * frac;
        if (!p.onGround) s += 0.09f;
        if (p.crouch > 0.6f) s *= 0.72f;
        if (wpn.scope > 0) {
            if (p.zoom == 0) s += 0.06f;
            else s *= 0.4f;
        }
        if (p.ads) s = s * 0.8f - (wpn.moveSpread * frac * frac) * 0.15f;
        if (p.flashAmount > 0.6f) s += 0.02f;
        return s;
    }

    private final float[] tmpOut = new float[2];

    /** Выстрел (с учётом пелетов у дробовиков). */
    public void fire(Player p, Random rng) {
        Weapon wpn = p.weapon();
        float ex = p.x, ey = p.eyeY(), ez = p.z;
        float sp = spread(p);
        // направление с отдачей: прицел «уходит» за отдачей вдвое сильнее, чем камера
        float aimPitch = p.pitch - p.punchPitch * 2f * MathUtil.DEG;
        float aimYaw = p.yaw + p.punchYaw * 2f * MathUtil.DEG;
        for (int i = 0; i < wpn.pellets; i++) {
            float ang = rng.nextFloat() * MathUtil.PI * 2;
            float mag = wpn.pellets > 1 ? sp * (0.35f + rng.nextFloat() * 0.65f) : sp * (float) Math.sqrt(rng.nextFloat());
            float yaw = aimYaw + (float) Math.cos(ang) * mag;
            float pitch = aimPitch + (float) Math.sin(ang) * mag;
            float dx = MathUtil.dirX(yaw, pitch), dy = MathUtil.dirY(pitch), dz = MathUtil.dirZ(yaw, pitch);
            trace(p, wpn, ex, ey, ez, dx, dy, dz, 1f, 0);
        }
    }

    private void trace(Player shooter, Weapon wpn, float ox, float oy, float oz, float dx, float dy, float dz, float dmgMul, int depth) {
        float maxRange = wpn.cat == Weapon.Category.SHOTGUN ? 40f : 220f;
        boolean wall = w.raycast(ox, oy, oz, dx, dy, dz, maxRange, hit, false);
        float wallT = wall ? hit.t : maxRange;
        Player victim = rayPlayers(shooter, ox, oy, oz, dx, dy, dz, wallT, tmpOut);
        if (depth == 0) {
            float t = victim != null ? tmpOut[0] : wallT;
            GameEvent tr = m.event(GameEvent.Type.TRACER, ox, oy, oz, shooter.id);
            tr.x2 = ox + dx * t;
            tr.y2 = oy + dy * t;
            tr.z2 = oz + dz * t;
            tr.weapon = wpn;
        }
        if (victim != null) {
            float dist = tmpOut[0] + (depth > 0 ? 0 : 0);
            float hx = ox + dx * dist, hy = oy + dy * dist, hz = oz + dz * dist;
            float distTotal = MathUtil.dist(shooter.x, shooter.eyeY(), shooter.z, hx, hy, hz);
            float dmg = wpn.damage * (float) Math.pow(wpn.falloff, distTotal / 12.7f) * dmgMul;
            m.damage(victim, shooter, wpn, dmg, (int) tmpOut[1], hx, hy, hz, dx, dz);
            return;
        }
        if (!wall) return;
        Solid s = hit.solid;
        float hx = ox + dx * hit.t, hy = oy + dy * hit.t, hz = oz + dz * hit.t;
        m.impact(hx, hy, hz, hit.nx, hit.ny, hit.nz, s.mat.ordinal());
        // прострел тонкого материала
        if (depth == 0 && s.mat.pen > 0) {
            float exitT = exit(s, hx, hy, hz, dx, dy, dz);
            float limit = 0.25f + wpn.armorPen * 0.45f;
            if (exitT >= 0 && exitT <= limit) {
                float nx = hx + dx * (exitT + 0.02f), ny = hy + dy * (exitT + 0.02f), nz = hz + dz * (exitT + 0.02f);
                trace(shooter, wpn, nx, ny, nz, dx, dy, dz, dmgMul * s.mat.pen * (1f - exitT / limit * 0.6f), 1);
            }
        }
    }

    /** Толщина тела вдоль луча от точки входа. */
    private static float exit(Solid s, float x, float y, float z, float dx, float dy, float dz) {
        float t = Float.MAX_VALUE;
        if (Math.abs(dx) > 1e-6f) t = Math.min(t, Math.max((s.x0 - x) / dx, (s.x1 - x) / dx));
        if (Math.abs(dy) > 1e-6f) t = Math.min(t, Math.max((s.y0 - y) / dy, (s.y1 - y) / dy));
        if (Math.abs(dz) > 1e-6f) t = Math.min(t, Math.max((s.z0 - z) / dz, (s.z1 - z) / dz));
        return t == Float.MAX_VALUE ? -1 : t;
    }

    /** Удар ножом. heavy — сильный (ПКМ). */
    public void knife(Player p, boolean heavy) {
        float ex = p.x, ey = p.eyeY() - 0.15f, ez = p.z;
        float dx = MathUtil.dirX(p.yaw, p.pitch), dy = MathUtil.dirY(p.pitch), dz = MathUtil.dirZ(p.yaw, p.pitch);
        float range = 1.7f;
        boolean wall = w.raycast(ex, ey, ez, dx, dy, dz, range, hit, false);
        float lim = wall ? hit.t : range;
        Player best = null;
        float bestD = lim + 0.01f;
        for (Player o : m.players) {
            if (o == p || !o.alive || !p.enemyOf(o)) continue;
            float ox = o.x - ex, oz = o.z - ez, oy = (o.y + o.height() * 0.6f) - ey;
            float d = (float) Math.sqrt(ox * ox + oz * oz + oy * oy);
            if (d > range + 0.35f) continue;
            float dot = (ox * dx + oy * dy + oz * dz) / Math.max(0.01f, d);
            if (dot < 0.78f) continue;
            if (d < bestD) {
                bestD = d;
                best = o;
            }
        }
        if (best == null) {
            if (wall) m.impact(ex + dx * hit.t, ey + dy * hit.t, ez + dz * hit.t, hit.nx, hit.ny, hit.nz, hit.solid.mat.ordinal());
            return;
        }
        float back = MathUtil.wrap(best.yaw - MathUtil.yawOf(best.x - p.x, best.z - p.z));
        boolean backstab = Math.abs(back) < 1.0f;
        float dmg = heavy ? (backstab ? 180 : 65) : (backstab ? 90 : 40);
        m.damage(best, p, Weapon.KNIFE, dmg, CHEST, best.x, best.y + 1.1f, best.z, dx, dz);
    }

    public static float distance(Player a, Player b) {
        return MathUtil.dist(a.x, a.y, a.z, b.x, b.y, b.z);
    }

    public List<Player> players() {
        return m.players;
    }
}
