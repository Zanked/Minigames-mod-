package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.anim.AnimalModel;
import com.example.miniconsole.fps.core.anim.GunModels;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Projectiles;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

/**
 * Собирает кадр: зверьки (с отсечением вне поля зрения), выпавшее оружие, гранаты, бомба, птицы, дым и огонь,
 * частицы, а также оружие в руках от первого лица с анимациями (покачивание при ходьбе, инерция взгляда,
 * отдача, перезарядка, смена, прицеливание, бег, нож, гранаты, бомба).
 */
public final class SceneBuilder {
    private float adsBlend, sprintBlend, lastSwitch;
    private final float[] base = new float[12];
    private static final Mesh FLASH = flashMesh();
    private static final float[] TMP = new float[3];

    // ================================================================== мир

    public void build(Frame f, Session s, Settings st, float dt) {
        f.reset();
        s.camera(f, st.fov);
        Match m = s.m;
        float fx = MathUtil.dirX(f.yaw, f.pitch), fy = MathUtil.dirY(f.pitch), fz = MathUtil.dirZ(f.yaw, f.pitch);
        float cosLimit = (float) Math.cos(Math.toRadians(f.fov * 0.5f * 1.45f) + 0.25f);
        Player viewer = s.viewer();
        boolean firstPerson = f.drawViewmodel;
        Mesh out = f.actors;
        for (Player p : m.players) {
            if (p == viewer && firstPerson && p.alive) continue;
            if (!p.alive && p.deathTime > 12f) continue;
            float x = s.ix(p), y = s.iy(p), z = s.iz(p);
            float dx = x - f.x, dy = y + 0.9f - f.y, dz = z - f.z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 4 && (dx * fx + dy * fy + dz * fz) / d < cosLimit) continue;
            if (d > 160) continue;
            float ox = p.x, oy = p.y, oz = p.z;
            p.x = x;
            p.y = y;
            p.z = z;
            AnimalModel.draw(out, p, s.renderTime, skinOf(s, p));
            p.x = ox;
            p.y = oy;
            p.z = oz;
            if (p.alive && p.animShoot > 0.8f && p.weapon().gun()) {
                float[] mz = thirdPersonMuzzle(p, p.weapon());
                out.identity().translate(mz[0], mz[1], mz[2]).rotY(-p.yaw).rotX(-p.pitch).scale(0.6f, 0.6f, 0.6f);
                out.appendXf(FLASH);
            }
        }
        // выпавшее оружие
        for (Match.Drop d : m.drops) {
            if (!d.active) continue;
            out.identity().translate(d.x, d.y + 0.06f, d.z).rotY(d.yaw).rotZ(MathUtil.PI / 2);
            out.appendXf(GunModels.get(d.w, 0));
        }
        // гранаты в полёте
        for (Projectiles.Nade n : m.nades.nades) {
            if (!n.active) continue;
            out.identity().translate(n.x, n.y, n.z).rotY(n.spin).rotX(n.spin * 1.3f);
            out.appendXf(GunModels.get(n.type, 0));
        }
        // заложенная бомба
        if (m.bombPlanted && !m.bombExploded) {
            out.identity().translate(m.bombX, m.bombY + 0.02f, m.bombZ).rotY(0.4f).rotX(-MathUtil.PI / 2 * 0.0f);
            out.appendXf(GunModels.get(Weapon.BOMB, 0));
            float blink = m.bombDefused ? 0 : (float) Math.pow(Math.max(0, Math.sin(s.renderTime * (m.bombTimer < 10 ? 16 : 7))), 6);
            if (blink > 0.05f) glowDot(f, m.bombX, m.bombY + 0.16f, m.bombZ, 0.22f, 1f, 0.25f, 0.2f, blink, f.yaw, f.pitch);
        }
        birds(out, s.renderTime);
        // дым
        for (Projectiles.Smoke sm : m.nades.smokes) {
            if (sm == null || !sm.active) continue;
            smoke(f, sm, s.renderTime);
        }
        // частицы
        s.fx.enabled = st.particles;
        s.fx.emit(f, f.x, f.y, f.z, f.yaw, f.pitch, s.renderTime);
        // оружие в руках
        if (f.drawViewmodel && viewer != null && viewer.alive) viewmodel(f, s, viewer, dt);
        else {
            adsBlend = 0;
            s.vmMuzzle[0] = f.x;
            s.vmMuzzle[1] = f.y - 0.1f;
            s.vmMuzzle[2] = f.z;
        }
    }

    private static int skinOf(Session s, Player p) {
        if (s.human == p) return s.app.settings.skin(p.weapon());
        return (p.id * 7 + p.furVariant) % 3 == 0 ? (p.id % 7) + 1 : 0;
    }

    /** Примерное положение дула у зверька (вид от третьего лица). */
    public static float[] thirdPersonMuzzle(Player p, Weapon w) {
        float fx = MathUtil.dirX(p.yaw, p.pitch), fy = MathUtil.dirY(p.pitch), fz = MathUtil.dirZ(p.yaw, p.pitch);
        float rx = (float) Math.cos(p.yaw), rz = (float) Math.sin(p.yaw);
        float len = w == null ? 0.5f : -GunModels.muzzle(w)[2] + 0.25f;
        float eye = p.eyeY();
        return new float[]{p.x + fx * len + rx * 0.2f, eye - 0.32f + fy * len, p.z + fz * len + rz * 0.2f};
    }

    /** Дуло оружия от первого лица в мировых координатах (для трассеров). */
    public static float[] viewMuzzleWorld(Session s) {
        return s.vmMuzzle.clone();
    }

    private void glowDot(Frame f, float x, float y, float z, float size, float r, float g, float b, float a, float yaw, float pitch) {
        float rx = (float) Math.cos(yaw), rz = (float) Math.sin(yaw);
        float sp = (float) Math.sin(pitch), cp = (float) Math.cos(pitch);
        float ux = (float) Math.sin(yaw) * sp, uy = cp, uz = -(float) Math.cos(yaw) * sp;
        for (int k = 0; k < 8; k++) {
            float a0 = k * MathUtil.PI / 4, a1 = (k + 1) * MathUtil.PI / 4;
            float c0 = (float) Math.cos(a0) * size, s0 = (float) Math.sin(a0) * size, c1 = (float) Math.cos(a1) * size, s1 = (float) Math.sin(a1) * size;
            f.glowVertex(x, y, z, r, g, b, a);
            f.glowVertex(x + rx * c0 + ux * s0, y + uy * s0, z + rz * c0 + uz * s0, r, g, b, 0);
            f.glowVertex(x + rx * c1 + ux * s1, y + uy * s1, z + rz * c1 + uz * s1, r, g, b, 0);
        }
    }

    /** Облако дыма: набор мягких клубов, медленно клубящихся. */
    private void smoke(Frame f, Projectiles.Smoke sm, float time) {
        float r = sm.radius(), dens = sm.density();
        if (dens <= 0.01f) return;
        float rx = (float) Math.cos(f.yaw), rz = (float) Math.sin(f.yaw);
        float sp = (float) Math.sin(f.pitch), cp = (float) Math.cos(f.pitch);
        float ux = (float) Math.sin(f.yaw) * sp, uy = cp, uz = -(float) Math.cos(f.yaw) * sp;
        int n = 34;
        for (int i = 0; i < n; i++) {
            float h1 = MathUtil.hash(i, 3, (int) sm.x), h2 = MathUtil.hash(i, 7, (int) sm.z), h3 = MathUtil.hash(i, 11, 5);
            float ang = h1 * MathUtil.PI * 2 + time * 0.05f * (h3 - 0.5f);
            float rad = (float) Math.sqrt(h2) * r * 0.85f;
            float px = sm.x + (float) Math.cos(ang) * rad, pz = sm.z + (float) Math.sin(ang) * rad;
            float py = sm.y + 0.4f + h3 * Math.min(2.6f, r * 0.75f) + (float) Math.sin(time * 0.3f + i) * 0.1f;
            float size = 1.1f + h1 * 0.9f;
            float shade = 0.8f + h3 * 0.15f;
            float a = 0.62f * dens;
            int seg = 8;
            for (int k = 0; k < seg; k++) {
                float a0 = k * MathUtil.PI * 2 / seg, a1 = (k + 1) * MathUtil.PI * 2 / seg;
                float c0 = (float) Math.cos(a0) * size, s0 = (float) Math.sin(a0) * size, c1 = (float) Math.cos(a1) * size, s1 = (float) Math.sin(a1) * size;
                f.fxVertex(px, py, pz, shade, shade * 0.98f, shade * 0.95f, a);
                f.fxVertex(px + rx * c0 + ux * s0, py + uy * s0, pz + rz * c0 + uz * s0, shade, shade, shade, 0);
                f.fxVertex(px + rx * c1 + ux * s1, py + uy * s1, pz + rz * c1 + uz * s1, shade, shade, shade, 0);
            }
        }
    }

    /** Стайка птиц над городом. */
    private void birds(Mesh out, float time) {
        for (int i = 0; i < 7; i++) {
            float ang = time * 0.12f + i * 0.9f;
            float rad = 34 + (i % 3) * 6;
            float x = 58 + (float) Math.cos(ang) * rad, z = 62 + (float) Math.sin(ang) * rad;
            float y = 26 + (i % 4) * 2.5f + (float) Math.sin(time * 0.5f + i) * 1.5f;
            float flap = (float) Math.sin(time * 9 + i * 1.7f) * 0.7f;
            out.identity().translate(x, y, z).rotY(-ang);
            Shapes.box(out, -0.06f, -0.05f, -0.22f, 0.06f, 0.05f, 0.2f, 0x3E3A36, Material.FABRIC, Shapes.ALL);
            for (int sd = -1; sd <= 1; sd += 2) {
                out.push().translate(sd * 0.05f, 0, 0).rotZ(sd * flap);
                out.tri(0, 0, -0.12f, sd * 0.5f, 0, 0.05f, 0, 0, 0.12f, 0x4A453F, Material.FABRIC);
                out.tri(0, 0, 0.12f, sd * 0.5f, 0, 0.05f, 0, 0, -0.12f, 0x4A453F, Material.FABRIC);
                out.pop();
            }
        }
    }

    // ================================================================== оружие в руках

    private void viewmodel(Frame f, Session s, Player p, float dt) {
        Weapon w = p.weapon();
        Mesh out = f.viewmodel;
        float t = s.renderTime;
        boolean ads = p.ads;
        adsBlend += ((ads ? 1 : 0) - adsBlend) * Math.min(1, dt * 14);
        float spd = MathUtil.clamp(p.speedNow / 5.5f, 0, 1.2f) * (p.onGround ? 1 : 0.25f);
        boolean sprint = p.speedNow > Math.max(4.5f, p.speedLimit() * 0.93f) && p.onGround && !ads && p.nextAttack < 0.1f && w.gun();
        sprintBlend += ((sprint ? 1 : 0) - sprintBlend) * Math.min(1, dt * 8);
        float ph = p.walkPhase;
        float bobK = 1 - adsBlend * 0.85f;
        float bobX = (float) Math.sin(ph) * 0.014f * spd * bobK;
        float bobY = -(float) Math.abs(Math.cos(ph)) * 0.013f * spd * bobK + (float) Math.sin(t * 1.7f) * 0.0025f * bobK;
        float kick = p.animShoot;
        float recoilK = w.cat == Weapon.Category.SNIPER || w == Weapon.DEAGLE || w == Weapon.REVOLVER || w.cat == Weapon.Category.SHOTGUN ? 1.8f : 1f;
        float sw = w.gun() ? MathUtil.clamp(p.switchLeft / 0.45f, 0, 1) : MathUtil.clamp(p.switchLeft / 0.4f, 0, 1);
        float rl = p.reloadLeft > 0 && w.reload > 0 ? MathUtil.clamp(1 - p.reloadLeft / w.reload, 0, 1) : 0;
        float rc = p.reloadLeft > 0 ? (float) Math.sin(rl * MathUtil.PI) : 0;
        if (w.cat == Weapon.Category.SHOTGUN && p.reloadLeft > 0) rc = 0.6f;
        boolean pistol = w.cat == Weapon.Category.PISTOL;

        // камера
        out.identity().translate(f.x, f.y, f.z).rotY(-f.yaw).rotX(-f.pitch);
        System.arraycopy(out.matrix(), 0, base, 0, 12);
        float vx = pistol ? 0.11f : 0.16f, vy = pistol ? -0.125f : -0.185f, vz = pistol ? -0.37f : -0.5f;
        // прицеливание: оружие к центру
        float ax = 0f, ay = pistol ? -0.1f : -0.108f, az = pistol ? -0.34f : -0.36f;
        vx = MathUtil.lerp(vx, ax, adsBlend);
        vy = MathUtil.lerp(vy, ay, adsBlend);
        vz = MathUtil.lerp(vz, az, adsBlend);
        vx += bobX + s.vmSwayX * (1 - adsBlend * 0.7f);
        vy += bobY + s.vmSwayY * (1 - adsBlend * 0.7f) - sw * 0.28f - rc * 0.05f - p.animLand * 0.03f - p.crouch * 0.008f;
        vz += kick * 0.04f * recoilK;
        out.translate(vx, vy, vz);
        // ствол чуть к центру и вверх: приклад уходит за край экрана
        if (!pistol && w.gun()) out.rotY(0.07f * (1 - adsBlend)).rotX(0.05f * (1 - adsBlend));
        out.rotY(sprintBlend * 0.55f).rotX(-sprintBlend * 0.25f);
        out.translate(0, -sprintBlend * 0.05f, 0);
        out.rotX(kick * 0.09f * recoilK - sw * 0.7f - rc * 0.28f);
        out.rotZ(rc * 0.55f + p.crouch * 0.04f * (1 - adsBlend));

        int skin = s.app.settings.skin(w);
        int sleeve = p.squad.color, fur = AnimalModel.furColor(p, 0), paw = AnimalModel.furColor(p, 1);
        float[] gun = out.matrix().clone();
        if (w == Weapon.KNIFE) {
            float k = p.animKnife;
            float swing = (float) Math.sin(Math.min(1, (1 - k)) * MathUtil.PI) * (k > 0 ? 1 : 0);
            out.rotY(-swing * 1.1f).rotX(-0.3f + swing * 0.3f).translate(-swing * 0.1f, 0, -swing * 0.05f);
            out.push().rotX(0.25f).rotZ(-0.3f);
            out.appendXf(GunModels.get(w, skin));
            out.pop();
            gun = out.matrix().clone();
            hand(out, gun, 0, -0.03f, 0.04f, TMP);
            limb(out, 0.3f, -0.5f, 0.12f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
        } else if (w.cat == Weapon.Category.GRENADE) {
            float hold = MathUtil.clamp(p.throwHold / 0.3f, 0, 1);
            float th = p.animThrow;
            out.translate(0, 0.04f * hold + th * 0.08f, 0.08f * hold - th * 0.25f).rotX(-hold * 0.4f + th * 0.6f);
            out.appendXf(GunModels.get(w, 0));
            gun = out.matrix().clone();
            hand(out, gun, 0, -0.04f, 0.02f, TMP);
            limb(out, 0.3f, -0.5f, 0.12f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
            out.setMatrix(base);
            limb(out, -0.28f, -0.52f, 0.1f, -0.16f + hold * 0.05f, -0.26f + hold * 0.06f, -0.34f, sleeve, fur, paw);
        } else if (w == Weapon.BOMB) {
            float pl = MathUtil.clamp(p.plantProgress / Match.PLANT_TIME, 0, 1);
            out.translate(-0.12f, -0.03f - pl * 0.15f, 0.02f - pl * 0.1f).rotX(-0.2f - pl * 0.5f);
            out.appendXf(GunModels.get(w, 0));
            gun = out.matrix().clone();
            hand(out, gun, 0.13f, -0.02f, 0.0f, TMP);
            limb(out, 0.3f, -0.5f, 0.12f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
            hand(out, gun, -0.13f, -0.02f, 0.0f, TMP);
            out.setMatrix(base);
            limb(out, -0.28f, -0.52f, 0.1f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
        } else {
            out.appendXf(GunModels.get(w, skin));
            // вспышка у дула
            float[] mz = GunModels.muzzle(w);
            hand(out, gun, mz[0], mz[1], mz[2], s.vmMuzzle);
            projectToWorld(f, s.vmMuzzle);
            if (kick > 0.78f && p.lastShot > s.m.time - 0.06f) {
                out.push().translate(mz[0], mz[1], mz[2] - 0.05f);
                float sc = (w == Weapon.USP ? 0.35f : 1f) * (0.8f + (float) Math.sin(t * 97) * 0.2f);
                out.scale(sc, sc, sc).rotZ(t * 37 % 6.28f);
                out.appendXf(FLASH);
                out.pop();
            }
            // правая лапа на рукояти
            hand(out, gun, 0, -0.06f, 0.06f, TMP);
            out.setMatrix(base);
            limb(out, 0.25f, -0.44f, 0.06f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
            // левая: цевьё / поддержка пистолета / магазин при перезарядке
            float lz = pistol ? 0.07f : mz[2] * 0.52f, ly = pistol ? -0.08f : -0.0f, lx = pistol ? -0.03f : 0f;
            if (w == Weapon.PUMP) lz += Math.max(0, kick - 0.2f) * 0.1f;
            if (p.reloadLeft > 0 && w.cat != Weapon.Category.SHOTGUN) {
                float k2 = (float) Math.sin(rl * MathUtil.PI);
                ly -= 0.12f * k2;
                lz = MathUtil.lerp(lz, -0.12f, k2);
                lx -= 0.04f * k2;
            }
            hand(out, gun, lx, ly, lz, TMP);
            out.setMatrix(base);
            limb(out, -0.2f, -0.46f, 0.03f, TMP[0], TMP[1], TMP[2], sleeve, fur, paw);
        }
        lastSwitch = p.switchLeft;
    }

    /** Точка в локальных координатах матрицы mat → координаты камеры (через base⁻¹ не нужно: мир). */
    private static void hand(Mesh out, float[] mat, float x, float y, float z, float[] dst) {
        dst[0] = mat[0] * x + mat[1] * y + mat[2] * z + mat[3];
        dst[1] = mat[4] * x + mat[5] * y + mat[6] * z + mat[7];
        dst[2] = mat[8] * x + mat[9] * y + mat[10] * z + mat[11];
    }

    /**
     * Сдвинуть точку оружия так, чтобы при обычной перспективе она попала туда же на экране, что и при узкой
     * перспективе оружия (иначе трассер «отрывается» от ствола).
     */
    private static void projectToWorld(Frame f, float[] p) {
        float dx = p[0] - f.x, dy = p[1] - f.y, dz = p[2] - f.z;
        float fx = MathUtil.dirX(f.yaw, f.pitch), fy = MathUtil.dirY(f.pitch), fz = MathUtil.dirZ(f.yaw, f.pitch);
        float rx = (float) Math.cos(f.yaw), rz = (float) Math.sin(f.yaw);
        float sp = (float) Math.sin(f.pitch), cp = (float) Math.cos(f.pitch);
        float ux = (float) Math.sin(f.yaw) * sp, uy = cp, uz = -(float) Math.cos(f.yaw) * sp;
        float cf = dx * fx + dy * fy + dz * fz, cr = dx * rx + dz * rz, cu = dx * ux + dy * uy + dz * uz;
        float k = (float) (Math.tan(Math.toRadians(f.fov / 2)) / Math.tan(Math.toRadians(f.vmFov / 2)));
        cr *= k;
        cu *= k;
        p[0] = f.x + fx * cf + rx * cr + ux * cu;
        p[1] = f.y + fy * cf + uy * cu;
        p[2] = f.z + fz * cf + rz * cr + uz * cu;
    }

    /** Рука от плеча (координаты камеры) до точки лапы (мир): рукав команды, мех, подушечка лапы. */
    private void limb(Mesh out, float sx, float sy, float sz, float hx, float hy, float hz, int sleeve, int fur, int paw) {
        out.setMatrix(base);
        out.translate(sx, sy, sz);
        float[] m = out.matrix();
        float ax = m[3], ay = m[7], az = m[11];
        float dx = hx - ax, dy = hy - ay, dz = hz - az;
        float L = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (L < 0.05f) return;
        out.identity().translate(ax, ay, az);
        float a = (float) Math.acos(MathUtil.clamp(-dy / L, -1, 1));
        float b = (float) Math.atan2(-dx, -dz);
        out.rotY(b).rotX(a);
        float sl = L * 0.6f;
        Shapes.bevelBox(out, -0.062f, -sl, -0.062f, 0.062f, 0.06f, 0.062f, 0.03f, sleeve, Material.FABRIC);
        Shapes.bevelBox(out, -0.068f, -sl - 0.035f, -0.068f, 0.068f, -sl + 0.01f, 0.068f, 0.02f, MapShade.shade(sleeve, 0.8f), Material.FABRIC);
        Shapes.bevelBox(out, -0.047f, -L + 0.03f, -0.047f, 0.047f, -sl, 0.047f, 0.022f, fur, Material.FABRIC);
        Shapes.sphere(out, 0, -L, 0, 0.05f, 0.046f, 0.054f, 1, paw, Material.FABRIC);
    }

    /** Мультяшная вспышка выстрела: звезда из светящихся треугольников. */
    private static Mesh flashMesh() {
        Mesh m = new Mesh();
        m.jitter = 0;
        int c = 0xFFD66B, c2 = 0xFFF4C8;
        Material L = Material.LAMP;
        for (int plane = 0; plane < 2; plane++) {
            for (int k = 0; k < 6; k++) {
                float a0 = k * MathUtil.PI / 3, a1 = a0 + MathUtil.PI / 6, a2 = a0 + MathUtil.PI / 3;
                float r0 = 0.03f, r1 = k % 2 == 0 ? 0.13f : 0.09f;
                float x0 = (float) Math.cos(a0) * r0, y0 = (float) Math.sin(a0) * r0;
                float x1 = (float) Math.cos(a1) * r1, y1 = (float) Math.sin(a1) * r1;
                float x2 = (float) Math.cos(a2) * r0, y2 = (float) Math.sin(a2) * r0;
                if (plane == 0) {
                    m.tri(0, 0, 0, x0, y0, 0, x1, y1, 0, c2, L);
                    m.tri(0, 0, 0, x1, y1, 0, x0, y0, 0, c2, L);
                    m.tri(0, 0, 0, x1, y1, 0, x2, y2, 0, c, L);
                    m.tri(0, 0, 0, x2, y2, 0, x1, y1, 0, c, L);
                } else {
                    // лепестки вдоль ствола
                    m.tri(0, 0, 0, x1 * 0.6f, y1 * 0.6f, -0.02f, 0, 0, -0.22f, c, L);
                    m.tri(0, 0, 0, 0, 0, -0.22f, x1 * 0.6f, y1 * 0.6f, -0.02f, c, L);
                }
            }
        }
        return m;
    }

    /** Затемнение цвета без зависимости от MapBuilder. */
    private static final class MapShade {
        static int shade(int c, float k) {
            int r = Math.min(255, (int) (((c >> 16) & 255) * k)), g = Math.min(255, (int) (((c >> 8) & 255) * k)), b = Math.min(255, (int) ((c & 255) * k));
            return (r << 16) | (g << 8) | b;
        }
    }
}
