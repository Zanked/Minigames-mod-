package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.world.Material;

import java.util.Random;

/**
 * Частицы и следы: трассеры, вспышки выстрелов, пыль и искры от попаданий, «пух» при попадании в зверька,
 * следы пуль, взрывы, дым, огонь, пылинки в воздухе. Все данные в плоских массивах (без мусора для GC),
 * ограниченный пул — старые частицы вытесняются.
 */
public final class Effects {
    public static final int MAX = 2400, DECALS = 160;
    // тип: 0 — пух/пыль (мягкий круг), 1 — свечение (аддитивно), 2 — трассер (свечение-линия), 3 — искра (линия по скорости)
    private final int[] type = new int[MAX];
    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] life = new float[MAX], max = new float[MAX], size = new float[MAX], grow = new float[MAX];
    private final float[] r = new float[MAX], g = new float[MAX], b = new float[MAX], a = new float[MAX];
    private final float[] grav = new float[MAX], drag = new float[MAX];
    private final float[] x2 = new float[MAX], y2 = new float[MAX], z2 = new float[MAX];
    private int count;
    private int next;
    // следы пуль
    private final float[] dx = new float[DECALS], dy = new float[DECALS], dz = new float[DECALS];
    private final float[] dnx = new float[DECALS], dny = new float[DECALS], dnz = new float[DECALS], dage = new float[DECALS], dsize = new float[DECALS];
    private final int[] dcol = new int[DECALS];
    private int decalNext;
    private final Random rng = new Random(5);
    public boolean enabled = true;
    // пылинки в воздухе вокруг камеры
    private final float[] mote = new float[3 * 70];
    private boolean motesInit;

    public void clear() {
        count = 0;
        for (int i = 0; i < DECALS; i++) dage[i] = 999;
    }

    private int alloc() {
        int i;
        if (count < MAX) i = count++;
        else {
            i = next;
            next = (next + 1) % MAX;
        }
        grav[i] = 0;
        drag[i] = 0;
        grow[i] = 0;
        vx[i] = vy[i] = vz[i] = 0;
        return i;
    }

    private float rnd() {
        return rng.nextFloat() * 2 - 1;
    }

    private void color(int i, int rgb, float alpha) {
        r[i] = ((rgb >> 16) & 255) / 255f;
        g[i] = ((rgb >> 8) & 255) / 255f;
        b[i] = (rgb & 255) / 255f;
        a[i] = alpha;
    }

    // ---------------------------------------------------------------- источники

    public void tracer(float sx, float sy, float sz, float ex, float ey, float ez, boolean own) {
        int i = alloc();
        type[i] = 2;
        x[i] = sx; y[i] = sy; z[i] = sz;
        x2[i] = ex; y2[i] = ey; z2[i] = ez;
        life[i] = max[i] = own ? 0.06f : 0.09f;
        size[i] = own ? 0.012f : 0.02f;
        color(i, 0xFFE7A0, own ? 0.55f : 0.8f);
    }

    public void muzzle(float px, float py, float pz, float s) {
        if (!enabled && s < 0.5f) return;
        int i = alloc();
        type[i] = 1;
        x[i] = px; y[i] = py; z[i] = pz;
        life[i] = max[i] = 0.055f;
        size[i] = 0.16f * s;
        grow[i] = 1.5f;
        color(i, 0xFFC860, 1f);
        int j = alloc();
        type[j] = 1;
        x[j] = px; y[j] = py; z[j] = pz;
        life[j] = max[j] = 0.035f;
        size[j] = 0.08f * s;
        color(j, 0xFFF6D8, 1f);
    }

    public void impact(float px, float py, float pz, float nx, float ny, float nz, int matOrd) {
        Material m = Material.values()[Math.max(0, Math.min(Material.values().length - 1, matOrd))];
        int col = m.color;
        int n = enabled ? 6 : 2;
        for (int k = 0; k < n; k++) {
            int i = alloc();
            type[i] = 0;
            x[i] = px + nx * 0.03f; y[i] = py + ny * 0.03f; z[i] = pz + nz * 0.03f;
            float sp = 0.6f + rng.nextFloat() * 1.6f;
            vx[i] = (nx + rnd() * 0.6f) * sp; vy[i] = (ny + rnd() * 0.6f + 0.3f) * sp; vz[i] = (nz + rnd() * 0.6f) * sp;
            life[i] = max[i] = 0.45f + rng.nextFloat() * 0.5f;
            size[i] = 0.05f + rng.nextFloat() * 0.06f;
            grow[i] = 0.35f;
            grav[i] = 2.5f;
            drag[i] = 2.5f;
            color(i, mixc(col, 0xEDE3D0, 0.35f), 0.75f);
        }
        if (m.step == Material.Step.METAL || m == Material.ROCK || m == Material.BLOCK || m == Material.TILE) {
            for (int k = 0; k < (enabled ? 4 : 1); k++) {
                int i = alloc();
                type[i] = 3;
                x[i] = px; y[i] = py; z[i] = pz;
                float sp = 3 + rng.nextFloat() * 4;
                vx[i] = (nx + rnd() * 0.8f) * sp; vy[i] = (ny + rnd() * 0.8f + 0.4f) * sp; vz[i] = (nz + rnd() * 0.8f) * sp;
                life[i] = max[i] = 0.18f + rng.nextFloat() * 0.15f;
                size[i] = 0.012f;
                grav[i] = 9;
                color(i, 0xFFD27A, 1f);
            }
        }
        // след
        int d = decalNext;
        decalNext = (decalNext + 1) % DECALS;
        dx[d] = px + nx * 0.012f; dy[d] = py + ny * 0.012f; dz[d] = pz + nz * 0.012f;
        dnx[d] = nx; dny[d] = ny; dnz[d] = nz;
        dage[d] = 0;
        dsize[d] = 0.035f + rng.nextFloat() * 0.015f;
        dcol[d] = mixc(m.color, 0x2A2420, 0.72f);
    }

    /** Попадание в зверька: облачко пуха и звёздочки (без крови — игра милая). */
    public void fluff(float px, float py, float pz, int fur, boolean head) {
        int n = enabled ? (head ? 12 : 7) : 3;
        for (int k = 0; k < n; k++) {
            int i = alloc();
            type[i] = 0;
            x[i] = px; y[i] = py; z[i] = pz;
            float sp = 0.8f + rng.nextFloat() * 1.8f;
            vx[i] = rnd() * sp; vy[i] = (rng.nextFloat() * 0.8f + 0.2f) * sp; vz[i] = rnd() * sp;
            life[i] = max[i] = 0.5f + rng.nextFloat() * 0.6f;
            size[i] = 0.04f + rng.nextFloat() * 0.05f;
            grow[i] = 0.15f;
            grav[i] = 1.2f;
            drag[i] = 3f;
            color(i, k % 3 == 0 ? 0xFFFFFF : fur, 0.95f);
        }
        if (head) {
            for (int k = 0; k < 5; k++) {
                int i = alloc();
                type[i] = 1;
                x[i] = px; y[i] = py + 0.1f; z[i] = pz;
                float ang = k / 5f * MathUtil.PI * 2;
                vx[i] = (float) Math.cos(ang) * 1.2f; vy[i] = 0.6f; vz[i] = (float) Math.sin(ang) * 1.2f;
                life[i] = max[i] = 0.5f;
                size[i] = 0.05f;
                drag[i] = 2;
                color(i, 0xFFE066, 1f);
            }
        }
    }

    public void explosion(float px, float py, float pz) {
        int i = alloc();
        type[i] = 1;
        x[i] = px; y[i] = py + 0.3f; z[i] = pz;
        life[i] = max[i] = 0.35f;
        size[i] = 1.2f;
        grow[i] = 9f;
        color(i, 0xFFB050, 1f);
        int n = enabled ? 26 : 10;
        for (int k = 0; k < n; k++) {
            int j = alloc();
            type[j] = 0;
            x[j] = px; y[j] = py + 0.2f; z[j] = pz;
            float sp = 2 + rng.nextFloat() * 5;
            vx[j] = rnd() * sp; vy[j] = rng.nextFloat() * sp * 0.8f; vz[j] = rnd() * sp;
            life[j] = max[j] = 1.2f + rng.nextFloat() * 1.3f;
            size[j] = 0.35f + rng.nextFloat() * 0.4f;
            grow[j] = 1.1f;
            drag[j] = 2.2f;
            grav[j] = -0.3f;
            color(j, k % 4 == 0 ? 0x5A5046 : 0xB8A890, 0.7f);
        }
        for (int k = 0; k < (enabled ? 14 : 4); k++) {
            int j = alloc();
            type[j] = 3;
            x[j] = px; y[j] = py + 0.2f; z[j] = pz;
            float sp = 6 + rng.nextFloat() * 8;
            vx[j] = rnd() * sp; vy[j] = rng.nextFloat() * sp; vz[j] = rnd() * sp;
            life[j] = max[j] = 0.4f + rng.nextFloat() * 0.4f;
            size[j] = 0.02f;
            grav[j] = 12;
            color(j, 0xFFC060, 1f);
        }
    }

    public void flashPop(float px, float py, float pz) {
        int i = alloc();
        type[i] = 1;
        x[i] = px; y[i] = py; z[i] = pz;
        life[i] = max[i] = 0.25f;
        size[i] = 0.8f;
        grow[i] = 10;
        color(i, 0xFFFFFF, 1f);
    }

    public void puff(float px, float py, float pz, int rgb, float s, float alpha) {
        if (!enabled) return;
        int i = alloc();
        type[i] = 0;
        x[i] = px; y[i] = py; z[i] = pz;
        vx[i] = rnd() * 0.3f; vy[i] = 0.3f + rng.nextFloat() * 0.3f; vz[i] = rnd() * 0.3f;
        life[i] = max[i] = 0.6f + rng.nextFloat() * 0.4f;
        size[i] = s;
        grow[i] = s * 1.5f;
        drag[i] = 2;
        color(i, rgb, alpha);
    }

    /** Языки пламени (вызывать каждый кадр для каждого очага). */
    public void flame(float px, float py, float pz, float radius, float dt) {
        int n = Math.max(1, (int) (radius * radius * (enabled ? 9 : 3) * dt * 10));
        for (int k = 0; k < n; k++) {
            float ang = rng.nextFloat() * MathUtil.PI * 2, d = (float) Math.sqrt(rng.nextFloat()) * radius;
            int i = alloc();
            type[i] = 1;
            x[i] = px + (float) Math.cos(ang) * d; y[i] = py + 0.05f; z[i] = pz + (float) Math.sin(ang) * d;
            vy[i] = 1.2f + rng.nextFloat() * 1.2f;
            vx[i] = rnd() * 0.2f; vz[i] = rnd() * 0.2f;
            life[i] = max[i] = 0.35f + rng.nextFloat() * 0.35f;
            size[i] = 0.18f + rng.nextFloat() * 0.16f;
            grow[i] = -0.3f;
            color(i, rng.nextFloat() < 0.3f ? 0xFFD36A : 0xFF7A2E, 0.85f);
        }
        if (enabled && rng.nextFloat() < dt * 6) puff(px + rnd() * radius * 0.6f, py + 1.2f, pz + rnd() * radius * 0.6f, 0x4A4440, 0.4f, 0.35f);
    }

    public void update(float dt) {
        for (int i = 0; i < count; i++) {
            if (life[i] <= 0) continue;
            life[i] -= dt;
            if (type[i] == 2) continue;
            float d = 1f / (1f + drag[i] * dt);
            vx[i] *= d;
            vy[i] = vy[i] * d - grav[i] * dt;
            vz[i] *= d;
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            z[i] += vz[i] * dt;
            size[i] = Math.max(0.005f, size[i] + grow[i] * dt);
        }
        // сжать массив, когда много мёртвых
        if (count == MAX && next == 0) {
            int w = 0;
            for (int i = 0; i < count; i++) if (life[i] > 0) copy(i, w++);
            count = w;
        } else {
            while (count > 0 && life[count - 1] <= 0) count--;
        }
        for (int i = 0; i < DECALS; i++) dage[i] += dt;
    }

    private void copy(int s, int d) {
        if (s == d) return;
        type[d] = type[s]; x[d] = x[s]; y[d] = y[s]; z[d] = z[s]; vx[d] = vx[s]; vy[d] = vy[s]; vz[d] = vz[s];
        life[d] = life[s]; max[d] = max[s]; size[d] = size[s]; grow[d] = grow[s]; r[d] = r[s]; g[d] = g[s]; b[d] = b[s]; a[d] = a[s];
        grav[d] = grav[s]; drag[d] = drag[s]; x2[d] = x2[s]; y2[d] = y2[s]; z2[d] = z2[s];
    }

    // ---------------------------------------------------------------- отрисовка

    /** Выдать геометрию в кадр. rx.. — вектор «вправо» камеры, ux.. — «вверх». */
    public void emit(Frame f, float cx, float cy, float cz, float yaw, float pitch, float time) {
        // базис камеры: вправо (cos yaw, 0, sin yaw), вверх (sin yaw sin p, cos p, -cos yaw sin p)
        float rxv = (float) Math.cos(yaw), rzv = (float) Math.sin(yaw);
        float sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        float uxv = (float) Math.sin(yaw) * sp, uyv = cp, uzv = -(float) Math.cos(yaw) * sp;
        float fx = MathUtil.dirX(yaw, pitch), fy = MathUtil.dirY(pitch), fz = MathUtil.dirZ(yaw, pitch);
        for (int i = 0; i < count; i++) {
            if (life[i] <= 0) continue;
            float k = life[i] / max[i];
            // отсечение позади камеры
            float ox = x[i] - cx, oy = y[i] - cy, oz = z[i] - cz;
            if (type[i] != 2 && ox * fx + oy * fy + oz * fz < -1f) continue;
            switch (type[i]) {
                case 0 -> soft(f, false, x[i], y[i], z[i], size[i], r[i], g[i], b[i], a[i] * Math.min(1, k * 2.2f), rxv, uxv, uyv, uzv, rzv);
                case 1 -> soft(f, true, x[i], y[i], z[i], size[i], r[i], g[i], b[i], a[i] * k, rxv, uxv, uyv, uzv, rzv);
                case 2 -> beam(f, x[i], y[i], z[i], x2[i], y2[i], z2[i], size[i], r[i], g[i], b[i], a[i] * k, cx, cy, cz);
                case 3 -> beam(f, x[i], y[i], z[i], x[i] - vx[i] * 0.03f, y[i] - vy[i] * 0.03f, z[i] - vz[i] * 0.03f, size[i], r[i], g[i], b[i], a[i] * k, cx, cy, cz);
                default -> {
                }
            }
        }
        // следы пуль
        for (int i = 0; i < DECALS; i++) {
            if (dage[i] > 30) continue;
            float al = dage[i] > 24 ? (30 - dage[i]) / 6f : 1f;
            float ox = dx[i] - cx, oy = dy[i] - cy, oz = dz[i] - cz;
            if (ox * ox + oy * oy + oz * oz > 1600) continue;
            decal(f, i, al);
        }
        // пылинки
        if (enabled) motes(f, cx, cy, cz, time, rxv, uxv, uyv, uzv, rzv);
    }

    private void decal(Frame f, int i, float al) {
        float nx = dnx[i], ny = dny[i], nz = dnz[i];
        // базис на поверхности
        float tx, ty, tz;
        if (Math.abs(ny) > 0.8f) { tx = 1; ty = 0; tz = 0; } else { tx = -nz; ty = 0; tz = nx; }
        float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        tx /= tl; ty /= tl; tz /= tl;
        float bx = ny * tz - nz * ty, by = nz * tx - nx * tz, bz = nx * ty - ny * tx;
        float s = dsize[i];
        float cr = ((dcol[i] >> 16) & 255) / 255f, cg = ((dcol[i] >> 8) & 255) / 255f, cb = (dcol[i] & 255) / 255f;
        int seg = 6;
        for (int k = 0; k < seg; k++) {
            float a0 = k * MathUtil.PI * 2 / seg, a1 = (k + 1) * MathUtil.PI * 2 / seg;
            float c0 = (float) Math.cos(a0) * s, s0 = (float) Math.sin(a0) * s, c1 = (float) Math.cos(a1) * s, s1 = (float) Math.sin(a1) * s;
            f.fxVertex(dx[i], dy[i], dz[i], cr, cg, cb, 0.9f * al);
            f.fxVertex(dx[i] + tx * c0 + bx * s0, dy[i] + ty * c0 + by * s0, dz[i] + tz * c0 + bz * s0, cr, cg, cb, 0.2f * al);
            f.fxVertex(dx[i] + tx * c1 + bx * s1, dy[i] + ty * c1 + by * s1, dz[i] + tz * c1 + bz * s1, cr, cg, cb, 0.2f * al);
        }
    }

    /** Мягкий круг-билборд: центр непрозрачный, край прозрачный (веер треугольников). */
    private void soft(Frame f, boolean glow, float px, float py, float pz, float s, float cr, float cg, float cb, float al,
                      float rx, float ux, float uy, float uz, float rz) {
        if (al <= 0.01f) return;
        int seg = s > 0.3f ? 8 : 6;
        for (int k = 0; k < seg; k++) {
            float a0 = k * MathUtil.PI * 2 / seg, a1 = (k + 1) * MathUtil.PI * 2 / seg;
            float c0 = (float) Math.cos(a0) * s, s0 = (float) Math.sin(a0) * s, c1 = (float) Math.cos(a1) * s, s1 = (float) Math.sin(a1) * s;
            float ax = px + rx * c0 + ux * s0, ay = py + uy * s0, az = pz + rz * c0 + uz * s0;
            float bx = px + rx * c1 + ux * s1, by = py + uy * s1, bz = pz + rz * c1 + uz * s1;
            if (glow) {
                f.glowVertex(px, py, pz, cr, cg, cb, al);
                f.glowVertex(ax, ay, az, cr, cg, cb, 0);
                f.glowVertex(bx, by, bz, cr, cg, cb, 0);
            } else {
                f.fxVertex(px, py, pz, cr, cg, cb, al);
                f.fxVertex(ax, ay, az, cr, cg, cb, 0);
                f.fxVertex(bx, by, bz, cr, cg, cb, 0);
            }
        }
    }

    /** Светящаяся полоса от a до b, развёрнутая к камере. */
    private void beam(Frame f, float ax, float ay, float az, float bx, float by, float bz, float w, float cr, float cg, float cb, float al,
                      float cx, float cy, float cz) {
        float lx = bx - ax, ly = by - ay, lz = bz - az;
        float mx = (ax + bx) / 2 - cx, my = (ay + by) / 2 - cy, mz = (az + bz) / 2 - cz;
        float sx = ly * mz - lz * my, sy = lz * mx - lx * mz, sz = lx * my - ly * mx;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1e-6f) return;
        float dist = (float) Math.sqrt(mx * mx + my * my + mz * mz);
        float ww = w * (1 + dist * 0.08f);
        sx = sx / sl * ww; sy = sy / sl * ww; sz = sz / sl * ww;
        f.glowVertex(ax - sx, ay - sy, az - sz, cr, cg, cb, al * 0.4f);
        f.glowVertex(ax + sx, ay + sy, az + sz, cr, cg, cb, al * 0.4f);
        f.glowVertex(bx + sx, by + sy, bz + sz, cr, cg, cb, al);
        f.glowVertex(ax - sx, ay - sy, az - sz, cr, cg, cb, al * 0.4f);
        f.glowVertex(bx + sx, by + sy, bz + sz, cr, cg, cb, al);
        f.glowVertex(bx - sx, by - sy, bz - sz, cr, cg, cb, al);
    }

    private void motes(Frame f, float cx, float cy, float cz, float time, float rx, float ux, float uy, float uz, float rz) {
        int n = mote.length / 3;
        if (!motesInit) {
            for (int i = 0; i < n; i++) {
                mote[i * 3] = rng.nextFloat() * 16;
                mote[i * 3 + 1] = rng.nextFloat() * 6;
                mote[i * 3 + 2] = rng.nextFloat() * 16;
            }
            motesInit = true;
        }
        for (int i = 0; i < n; i++) {
            // каждая пылинка живёт в кубе 16 м, который «следует» за камерой
            float px = wrapTo(mote[i * 3] + time * 0.25f + (float) Math.sin(time * 0.6f + i) * 0.3f, cx, 16);
            float py = wrapTo(mote[i * 3 + 1] + (float) Math.sin(time * 0.4f + i * 1.7f) * 0.4f, cy + 1, 6);
            float pz = wrapTo(mote[i * 3 + 2] + time * 0.12f, cz, 16);
            float tw = 0.5f + 0.5f * (float) Math.sin(time * 1.3f + i * 2.1f);
            soft(f, true, px, py, pz, 0.025f, 1f, 0.95f, 0.8f, 0.18f * tw, rx, ux, uy, uz, rz);
        }
    }

    private static float wrapTo(float v, float center, float size) {
        float d = v - center + size / 2;
        d = d - (float) Math.floor(d / size) * size;
        return center - size / 2 + d;
    }

    static int mixc(int a, int b, float t) {
        int r1 = (a >> 16) & 255, g1 = (a >> 8) & 255, b1 = a & 255;
        int r2 = (b >> 16) & 255, g2 = (b >> 8) & 255, b2 = b & 255;
        return ((int) (r1 + (r2 - r1) * t) << 16) | ((int) (g1 + (g2 - g1) * t) << 8) | (int) (b1 + (b2 - b1) * t);
    }
}
