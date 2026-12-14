package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;

/** Гранаты в полёте и их последствия: дым, огонь, ослепление, взрыв. Объекты переиспользуются (пул). */
public final class Projectiles {
    public static final float G = 8.5f;

    public static final class Nade {
        public Weapon type;
        public int owner;
        public float x, y, z, vx, vy, vz, age, still;
        public boolean active;
        public float spin;
    }

    public static final class Smoke {
        public float x, y, z, age, life = 18f;
        public boolean active;

        public float radius() {
            if (!active) return 0;
            float grow = MathUtil.clamp(age / 1.2f, 0f, 1f);
            float fade = MathUtil.clamp((life - age) / 2.5f, 0f, 1f);
            return 4.3f * (0.35f + 0.65f * grow) * (0.4f + 0.6f * fade);
        }

        public float density() {
            if (!active) return 0;
            return MathUtil.clamp((life - age) / 2.5f, 0f, 1f) * MathUtil.clamp(age / 0.6f, 0f, 1f);
        }
    }

    public static final class Fire {
        public float x, y, z, age, life = 7f;
        public int owner;
        public Weapon type;
        public boolean active;

        public float radius() {
            return active ? 3.2f * MathUtil.clamp(age / 0.6f, 0.2f, 1f) * MathUtil.clamp((life - age) / 0.8f, 0f, 1f) : 0;
        }
    }

    public final List<Nade> nades = new ArrayList<>();
    public final Smoke[] smokes = new Smoke[12];
    public final Fire[] fires = new Fire[12];
    private final Match m;
    private final World.Hit hit = new World.Hit();

    public Projectiles(Match m) {
        this.m = m;
        for (int i = 0; i < smokes.length; i++) smokes[i] = new Smoke();
        for (int i = 0; i < fires.length; i++) fires[i] = new Fire();
    }

    public void clear() {
        for (Nade n : nades) n.active = false;
        for (Smoke s : smokes) s.active = false;
        for (Fire f : fires) f.active = false;
    }

    /** Бросок: strength 1 — сильно (ЛКМ), 0.45 — под ноги (ПКМ). */
    public void launch(Player p, Weapon type, float strength) {
        Nade n = null;
        for (Nade o : nades) if (!o.active) { n = o; break; }
        if (n == null) {
            n = new Nade();
            nades.add(n);
        }
        float pitch = p.pitch - 0.12f * (1 - Math.abs(p.pitch));
        float speed = 6f + 13.5f * strength;
        n.type = type;
        n.owner = p.id;
        n.x = p.x + MathUtil.dirX(p.yaw, pitch) * 0.4f;
        n.y = p.eyeY() - 0.1f;
        n.z = p.z + MathUtil.dirZ(p.yaw, pitch) * 0.4f;
        n.vx = MathUtil.dirX(p.yaw, pitch) * speed + p.vx * 0.9f;
        n.vy = MathUtil.dirY(pitch) * speed + p.vy * 0.6f + 1.2f;
        n.vz = MathUtil.dirZ(p.yaw, pitch) * speed + p.vz * 0.9f;
        n.age = 0;
        n.still = 0;
        n.active = true;
        m.event(GameEvent.Type.GRENADE_THROW, n.x, n.y, n.z, p.id).weapon = type;
    }

    public void tick(float dt) {
        for (Nade n : nades) if (n.active) step(n, dt);
        for (Smoke s : smokes) {
            if (!s.active) continue;
            s.age += dt;
            if (s.age >= s.life) s.active = false;
        }
        for (Fire f : fires) {
            if (!f.active) continue;
            f.age += dt;
            if (f.age >= f.life) {
                f.active = false;
                continue;
            }
            // дым тушит огонь
            for (Smoke s : smokes) {
                if (s.active && MathUtil.dist(s.x, s.y, s.z, f.x, f.y, f.z) < s.radius() + f.radius() * 0.5f) f.age = Math.max(f.age, f.life - 0.5f);
            }
            float r = f.radius();
            for (Player p : m.players) {
                if (!p.alive) continue;
                if (MathUtil.dist2(p.x, p.z, f.x, f.z) < r && Math.abs(p.y - f.y) < 1.3f) {
                    p.inFireTime += dt;
                    if (p.inFireTime >= 0.25f) {
                        p.inFireTime = 0;
                        Player owner = m.byId(f.owner);
                        m.damage(p, owner, f.type, 9f, Combat.STOMACH, p.x, p.y + 0.5f, p.z, 0, 0);
                    }
                }
            }
        }
    }

    private void step(Nade n, float dt) {
        n.age += dt;
        n.spin += dt * 12f;
        // подшаги для надёжных отскоков
        int sub = 4;
        float h = dt / sub;
        for (int i = 0; i < sub && n.active; i++) {
            n.vy -= G * h;
            float sp = MathUtil.len(n.vx, n.vy, n.vz);
            if (sp > 1e-4f) {
                float dx = n.vx / sp, dy = n.vy / sp, dz = n.vz / sp;
                float dist = sp * h;
                if (m.map.world.raycast(n.x, n.y, n.z, dx, dy, dz, dist + 0.06f, hit, false)) {
                    float t = Math.max(0, hit.t - 0.05f);
                    n.x += dx * t;
                    n.y += dy * t;
                    n.z += dz * t;
                    float vn = n.vx * hit.nx + n.vy * hit.ny + n.vz * hit.nz;
                    n.vx -= 1.45f * vn * hit.nx;
                    n.vy -= 1.45f * vn * hit.ny;
                    n.vz -= 1.45f * vn * hit.nz;
                    n.vx *= 0.65f;
                    n.vz *= 0.65f;
                    n.vy *= 0.55f;
                    if (Math.abs(vn) > 1.5f) m.event(GameEvent.Type.GRENADE_BOUNCE, n.x, n.y, n.z, n.owner).weapon = n.type;
                    if ((n.type == Weapon.MOLOTOV || n.type == Weapon.INCENDIARY) && hit.ny > 0.7f) {
                        detonate(n);
                        return;
                    }
                } else {
                    n.x += n.vx * h;
                    n.y += n.vy * h;
                    n.z += n.vz * h;
                }
            }
        }
        float speed = MathUtil.len(n.vx, n.vy, n.vz);
        if (speed < 0.4f) n.still += dt;
        else n.still = 0;
        if (n.y < -20) n.active = false;
        switch (n.type) {
            case HE, FLASH -> {
                if (n.age >= 1.6f) detonate(n);
            }
            case SMOKE -> {
                if (n.age >= 1.4f && n.still > 0.35f || n.age > 6f) detonate(n);
            }
            default -> {
                if (n.age >= 2.2f) detonate(n); // молотов в воздухе гаснет — но пусть поджигает где упал
            }
        }
    }

    private void detonate(Nade n) {
        n.active = false;
        switch (n.type) {
            case HE -> {
                m.event(GameEvent.Type.HE_BLAST, n.x, n.y, n.z, n.owner);
                Player owner = m.byId(n.owner);
                for (Player p : m.players) {
                    if (!p.alive) continue;
                    float d = MathUtil.dist(p.x, p.y + 0.9f, p.z, n.x, n.y, n.z);
                    if (d > 8.5f) continue;
                    if (!m.map.world.clear(n.x, n.y + 0.2f, n.z, p.x, p.y + 0.9f, p.z, hit) &&
                            !m.map.world.clear(n.x, n.y + 0.2f, n.z, p.x, p.eyeY(), p.z, hit)) continue;
                    float dmg = 98f * (1f - d / 8.5f);
                    if (dmg > 1) m.damage(p, owner, Weapon.HE, dmg, Combat.STOMACH, p.x, p.y + 0.9f, p.z, p.x - n.x, p.z - n.z);
                }
            }
            case FLASH -> {
                m.event(GameEvent.Type.FLASH_POP, n.x, n.y, n.z, n.owner);
                for (Player p : m.players) {
                    if (!p.alive) continue;
                    float ex = p.x, ey = p.eyeY(), ez = p.z;
                    float d = MathUtil.dist(ex, ey, ez, n.x, n.y, n.z);
                    if (d > 32f) continue;
                    if (!m.map.world.clear(ex, ey, ez, n.x, n.y, n.z, hit)) continue;
                    if (m.smokeBlocks(ex, ey, ez, n.x, n.y, n.z)) continue;
                    float vx = MathUtil.dirX(p.yaw, p.pitch), vy = MathUtil.dirY(p.pitch), vz = MathUtil.dirZ(p.yaw, p.pitch);
                    float dot = ((n.x - ex) * vx + (n.y - ey) * vy + (n.z - ez) * vz) / Math.max(0.1f, d);
                    float facing = dot > 0.5f ? 1f : dot > -0.1f ? 0.55f : 0.18f;
                    float amount = facing * MathUtil.clamp(1.25f - d / 28f, 0.1f, 1f) * 4.2f;
                    p.flashAmount = Math.max(p.flashAmount, Math.min(4.2f, amount));
                }
            }
            case SMOKE -> {
                m.event(GameEvent.Type.SMOKE_POP, n.x, n.y, n.z, n.owner);
                Smoke s = null;
                for (Smoke o : smokes) if (!o.active) { s = o; break; }
                if (s == null) s = smokes[0];
                s.x = n.x;
                s.y = n.y + 0.4f;
                s.z = n.z;
                s.age = 0;
                s.active = true;
                for (Fire f : fires) if (f.active && MathUtil.dist(f.x, f.y, f.z, s.x, s.y, s.z) < 5f) f.age = f.life - 0.4f;
            }
            default -> {
                // огонь на полу под точкой
                float floor = m.map.world.floorBelow(n.x, n.z, n.y + 0.3f);
                if (floor < n.y - 3f) {
                    m.event(GameEvent.Type.IMPACT, n.x, n.y, n.z, n.owner);
                    return;
                }
                for (Smoke s : smokes) if (s.active && MathUtil.dist(n.x, floor, n.z, s.x, s.y, s.z) < s.radius()) return;
                Fire f = null;
                for (Fire o : fires) if (!o.active) { f = o; break; }
                if (f == null) f = fires[0];
                f.x = n.x;
                f.y = floor;
                f.z = n.z;
                f.age = 0;
                f.owner = n.owner;
                f.type = n.type;
                f.active = true;
                m.event(GameEvent.Type.FIRE_START, f.x, f.y, f.z, n.owner);
            }
        }
    }
}
