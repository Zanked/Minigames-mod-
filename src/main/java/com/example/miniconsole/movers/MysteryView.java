package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;

import java.util.ArrayList;
import java.util.List;

/**
 * Картинка «Тайны особняка» от первого лица: особняк кусками по таблице видимости, котики со светом той клетки,
 * где стоят, подушка и водомёт в лапах, монетки, капли, перья, дождь за окном, вспышки молний.
 */
final class MysteryView {
    private static MysteryMap MAP;
    private static MysteryArt ART;

    static MysteryMap map() {
        if (MAP == null) {
            MAP = new MysteryMap();
        }
        return MAP;
    }

    static MysteryArt art() {
        if (ART == null) {
            ART = new MysteryArt(map());
        }
        return ART;
    }

    /** Подпись над котиком: экранные координаты (в долях кадра), имя, цвет, реплика. */
    static final class Tag {
        float x;
        float y;
        float dist;
        int who;
        String bubble;
    }

    final MRaster r = new MRaster();
    final List<Tag> tags = new ArrayList<>();
    private final MMesh[][] cats = new MMesh[MysteryGame.MAX][];
    private final int[] catKey = new int[MysteryGame.MAX];
    private final MMesh pillow = new MMesh();
    private final MMesh gun = new MMesh();
    private final MMesh smallGun = new MMesh();
    private final MMesh coin = new MMesh();
    private final MMesh paw = new MMesh();
    private final float[] m = new float[9];
    private final float[] o = new float[3];
    float t;
    /** Покачивание камеры при ходьбе. */
    private float bob;
    private int myFur = -1;
    /** Куда смотрит прицел (для подсказок): игрок под прицелом или -1. */
    int aimed = -1;
    /** Камера (для звуков и подсказок). */
    float camX;
    float camY;
    float camZ;
    boolean outdoors;

    /** Камера заставки меню (me < 0). */
    float tourX = 23.5F;
    float tourY = 1.2F;
    float tourZ = 25.5F;
    float tourYaw = (float) Math.PI;
    float tourPitch = 0.05F;
    private static final MysteryGame.Player TOURIST = new MysteryGame.Player();

    /** Перья по стилю: белые, розовые, золотые, радужные, звёздные. */
    static final int[][] FEATHERS = {{0xFFFFFF, 0xFFC8DC}, {0xFF9AC4, 0xFFD6E6}, {0xFFD23F, 0xFFF4B0}, {0xFF6A6A, 0xFFD24A, 0x7CE08A, 0x6AB8FF, 0xC88AFF},
            {0xFFFFFF, 0xFFF0A0, 0xBFE8FF}};

    MysteryView() {
        java.util.Arrays.fill(catKey, -1);
        // подушка: пухлая, с уголками-кисточками
        pillow.box(-0.24F, -0.06F, -0.17F, 0.24F, 0.06F, 0.17F, 0xFFF8FA, 0);
        pillow.box(-0.2F, -0.08F, -0.13F, 0.2F, 0.08F, 0.13F, 0xFFFFFF, 0);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                pillow.box(sx * 0.24F - 0.03F, -0.03F, sz * 0.17F - 0.03F, sx * 0.24F + 0.03F, 0.03F, sz * 0.17F + 0.03F, 0xF08AB4, 0);
            }
        }
        pillow.box(-0.05F, 0.075F, -0.04F, 0.05F, 0.085F, 0.04F, 0xF08AB4, 0);
        pillow.finish();
        pillow.bake();
        // водомёт: игрушечный, оранжевый с бирюзовым баком
        toyGun(gun, 0xF2994A, 0x4FC3D9, 1.0F);
        toyGun(smallGun, 0xF08AB4, 0x9FE0B8, 0.8F);
        // монетка: ребристый кружок со звездой
        for (int k = 0; k < 4; k++) {
            float a = (float) (k * Math.PI / 4);
            float c = (float) Math.cos(a) * 0.14F;
            float s = (float) Math.sin(a) * 0.14F;
            coin.box(-Math.abs(c) - 0.03F, -Math.abs(s) - 0.03F, -0.025F, Math.abs(c) + 0.03F, Math.abs(s) + 0.03F, 0.025F, 0xF2C94C, 0);
        }
        coin.box(-0.06F, -0.06F, -0.032F, 0.06F, 0.06F, 0.032F, 0xFFF0A0, 0);
        coin.finish();
        coin.bake();
    }

    private static void toyGun(MMesh g, int body, int tank, float k) {
        g.box(-0.05F * k, -0.05F * k, -0.08F * k, 0.05F * k, 0.05F * k, 0.24F * k, body, 0);
        g.box(-0.035F * k, -0.2F * k, -0.06F * k, 0.035F * k, -0.04F * k, 0.02F * k, body, 0);
        g.box(-0.065F * k, 0.05F * k, -0.05F * k, 0.065F * k, 0.15F * k, 0.12F * k, tank, 0);
        g.box(-0.02F * k, -0.02F * k, 0.24F * k, 0.02F * k, 0.02F * k, 0.32F * k, 0xFFFFFF, 0);
        g.box(-0.012F * k, -0.14F * k, 0.02F * k, 0.012F * k, -0.08F * k, 0.06F * k, 0xF7D774, 0);
        g.finish();
        g.bake();
    }

    private MMesh[] cat(MysteryGame.Player p, int i) {
        int key = p.fur * 64 + p.hat;
        if (cats[i] == null || catKey[i] != key) {
            cats[i] = KArt.animal(KArt.CAT, KArt.furOf(KArt.CAT, p.fur), p.hat, 0, 0);
            catKey[i] = key;
        }
        return cats[i];
    }

    private void buildPaw(int fur) {
        if (myFur == fur) {
            return;
        }
        myFur = fur;
        int[] f = KArt.furOf(KArt.CAT, fur);
        paw.count = 0;
        paw.box(-0.05F, -0.05F, -0.3F, 0.05F, 0.05F, 0.0F, f[0], 0);
        paw.box(-0.055F, -0.055F, 0.0F, 0.055F, 0.055F, 0.07F, f[1], 0);
        paw.box(-0.03F, -0.058F, 0.03F, 0.03F, -0.05F, 0.06F, 0xF7A8C4, 0);
        paw.finish();
        paw.bake();
    }

    // ------------------------------------------------------------------ кадр
    void render(MysteryGame g, int me, int w, int h, float dt) {
        t += dt;
        MysteryMap map = g.map;
        MysteryArt art = art();
        MysteryGame.Player my = me >= 0 ? g.players[me] : TOURIST;
        tags.clear();
        aimed = -1;
        // ---- камера
        float ex;
        float ey;
        float ez;
        float yaw = my.yaw;
        float pitch = my.pitch;
        int lvl;
        if (me < 0) {
            ex = tourX;
            ey = tourY;
            ez = tourZ;
            yaw = tourYaw;
            pitch = tourPitch;
            lvl = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(ey / MysteryMap.H) + 1));
        } else if (!my.alive && !my.spirit) {
            // падаем от подушки: взгляд кувырком вверх
            float k = Math.min(1, my.knockT / 0.6F);
            ex = my.dx;
            ez = my.dz;
            ey = my.dy + 0.82F - 0.62F * k;
            pitch = -0.9F * k;
            yaw = my.dyaw + k * 0.8F;
            lvl = my.dl;
        } else if (my.spirit) {
            ex = my.b.x;
            ey = my.spiritY;
            ez = my.b.z;
            lvl = my.b.lvl;
        } else {
            float speed = (float) Math.hypot(my.vx, my.vz);
            bob += dt * speed * 3.2F;
            float b = my.moving && my.jy <= 0.01F ? (float) Math.sin(bob) * 0.025F : 0;
            ex = my.b.x;
            ey = my.eyeY() + b;
            ez = my.b.z;
            lvl = my.b.lvl;
            if (my.slipT > 0) {
                pitch = -0.6F * Math.min(1, my.slipT * 2);
            }
        }
        camX = ex;
        camY = ey;
        camZ = ez;
        int xi = (int) Math.floor(ex);
        int zi = (int) Math.floor(ez);
        boolean inside = MysteryMap.inside(xi, zi);
        int eyeL = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(ey / MysteryMap.H) + 1));
        outdoors = !inside || map.outdoor[MysteryMap.idx(1, xi, zi)] && eyeL == 1 || ey > 2 * MysteryMap.H || my.spirit && !roomy(map, eyeL, xi, zi);
        // ---- небо, туман, вспышка
        boolean flash = g.flashT > 0 && ((int) (g.flashT * 20) & 1) == 0;
        boolean dark = g.blackoutT > 0;
        r.skyTop = flash ? 0x9A9AD8 : 0x0A0A20;
        r.skyMid = flash ? 0xC8C8F0 : 0x1C1A3A;
        r.fogC = flash ? 0x5A5A80 : dark ? 0x020206 : 0x0C0A18;
        r.fogStart = dark ? 2 : 14;
        r.fogEnd = dark ? 7 : 32;
        r.far = 34;
        r.begin(w, h, ex, ey, ez, yaw, pitch, 74);
        // луна: круглый диск в небе
        if (outdoors || windowNear(map, xi, zi) || my.spirit) {
            float lx = -0.5F;
            float ly = 0.5F;
            float lz = 0.7F;
            float ln = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            disc(ex + lx / ln * 30, ey + ly / ln * 30, ez + lz / ln * 30, 1.8F, 0xE8E4FF, rx0(yaw), rz0(yaw));
            disc(ex + lx / ln * 29.9F + 0.4F, ey + ly / ln * 29.9F + 0.5F, ez + lz / ln * 29.9F, 0.45F, 0xCFC8EE, rx0(yaw), rz0(yaw));
        }
        // ---- особняк
        boolean all = my.spirit && (!inside || outdoors || !roomy(map, eyeL, xi, zi));
        int tile = MysteryMap.tileOf(eyeL, ex, ez);
        float far2 = (r.far + 4) * (r.far + 4);
        nVis = 0;
        if (all || !inside || NO_PVS) {
            for (int l = 0; l < MysteryMap.LV; l++) {
                for (MMesh mm : art.tiles[l]) {
                    collect(mm, ex, ez, far2);
                }
            }
        } else {
            for (int v : map.pvs[tile]) {
                int l = v / (MysteryMap.TW * MysteryMap.TD);
                int tt = v % (MysteryMap.TW * MysteryMap.TD);
                collect(art.tiles[l][tt], ex, ez, far2);
            }
        }
        // ближние куски первыми: дальние пиксели отбрасываются проверкой глубины
        for (int i = 1; i < nVis; i++) {
            MMesh m0 = vis[i];
            float d0 = visD[i];
            int j = i - 1;
            while (j >= 0 && visD[j] > d0) {
                vis[j + 1] = vis[j];
                visD[j + 1] = visD[j];
                j--;
            }
            vis[j + 1] = m0;
            visD[j + 1] = d0;
        }
        for (int i = 0; i < nVis; i++) {
            vis[i].drawStatic(r, MRaster.CULL);
        }
        if ((outdoors || all || eyeL == 1 && windowNear(map, xi, zi)) && r.sphere(art.exterior.bx, art.exterior.by, art.exterior.bz, art.exterior.br)) {
            art.exterior.drawStatic(r, MRaster.CULL);
        }
        float rx = (float) Math.cos(yaw);
        float rz = -(float) Math.sin(yaw);
        // ---- монетки
        for (int c : g.coins) {
            if (c < 0) {
                continue;
            }
            int cl = MysteryMap.lvlOf(c);
            float cx = MysteryMap.xOf(c) + 0.5F;
            float cz = MysteryMap.zOf(c) + 0.5F;
            float cy = MysteryMap.base(cl) + 0.32F + (float) Math.sin(t * 3 + c) * 0.05F;
            if (Math.abs(cx - ex) + Math.abs(cz - ez) > 26 || !r.sphere(cx, cy, cz, 0.3F)) {
                continue;
            }
            MRig.item(r, coin, cx, cy, cz, t * 2.5F + c, 1.0F, 1.25F);
            if (((int) (t * 4 + c) & 7) == 0) {
                MRig.dot(r, cx + 0.12F, cy + 0.15F, cz, 0.025F, 0xFFF6C0, rx, rz);
            }
        }
        // ---- выпавший водомёт
        if (g.gunDropped) {
            float gy = g.gy + 0.35F + (float) Math.sin(t * 2) * 0.06F;
            MRig.tint = 1.3F;
            MRig.item(r, gun, g.gx, gy, g.gz, t * 1.5F, 1.6F, 1.3F);
            MRig.tint = 1.0F;
            for (int k = 0; k < 6; k++) {
                float a = t * 2 + k * 1.05F;
                MRig.dot(r, g.gx + (float) Math.cos(a) * 0.4F, gy + 0.1F * (float) Math.sin(a * 2), g.gz + (float) Math.sin(a) * 0.4F, 0.03F, 0x9CE8FF, rx, rz);
            }
        }
        // ---- подушка (летит или лежит)
        if (g.pillowState != 0) {
            float spin = g.pillowState == 1 ? t * 14 : 0.4F;
            MMesh.rotYXZ(m, spin, g.pillowState == 1 ? t * 9 : 0, 0);
            pillow.draw(r, m, g.px, g.py + (g.pillowState == 2 ? 0.09F : 0), g.pz, 1.2F, 1.2F, 1.2F,
                    Math.max(0.5F, art.lightAt(g.pillowLvl, g.px, g.pz) * 1.3F), MRaster.CULL);
        }
        // ---- капли воды
        for (MysteryGame.Shot sh : g.shots) {
            MRig.dot(r, sh.x, sh.y, sh.z, 0.07F, 0x7CD4FF, rx, rz);
            float l = (float) Math.sqrt(sh.vx * sh.vx + sh.vy * sh.vy + sh.vz * sh.vz);
            for (int k = 1; k < 5; k++) {
                float back = k * 0.12F / Math.max(1, l) * 24;
                MRig.dot(r, sh.x - sh.vx / l * back, sh.y - sh.vy / l * back, sh.z - sh.vz / l * back, 0.05F - k * 0.008F, 0xBFEFFF, rx, rz);
            }
        }
        // ---- котики
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player p = g.players[i];
            if (!p.here || i == me && (p.alive || p.spirit)) {
                continue;
            }
            drawCat(g, art, p, i, me, my, ex, ey, ez, rx, rz);
        }
        // ---- эффекты
        effects(g, ex, ey, ez, rx, rz);
        weather(g, map, ex, ey, ez, rx, rz, eyeL, xi, zi);
        // ---- в лапах
        if (my.alive && me >= 0) {
            viewModel(g, art, my, ex, ey, ez, yaw, pitch);
        }
        if (!my.alive && !my.spirit) {
            // звёздочки перед глазами
            for (int k = 0; k < 5; k++) {
                float a = t * 3 + k * 1.25F;
                float fx = (float) Math.sin(yaw) * 0.6F;
                float fz = (float) Math.cos(yaw) * 0.6F;
                MRig.dot(r, ex + fx + (float) Math.cos(a) * 0.18F * rx, ey + 0.25F + (float) Math.sin(a) * 0.06F, ez + fz + (float) Math.cos(a) * 0.18F * rz,
                        0.03F, (k & 1) == 0 ? 0xFFE27A : 0xFFFFFF, rx, rz);
            }
        }
        aimed = me >= 0 && my.alive ? g.lookTarget(me, 25) : -1;
    }

    private static float rx0(float yaw) {
        return (float) Math.cos(yaw);
    }

    private static float rz0(float yaw) {
        return -(float) Math.sin(yaw);
    }

    private final float[] dv = new float[24];

    /** Круглый диск лицом к камере (без тумана). */
    private void disc(float x, float y, float z, float rad, int col, float rx, float rz) {
        float cr = (col >> 16) & 255;
        float cg = (col >> 8) & 255;
        float cb = col & 255;
        int seg = 16;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg;
            double a1 = (i + 1) * Math.PI * 2 / seg;
            put(0, x, y, z, cr, cg, cb);
            put(8, x + rx * rad * (float) Math.cos(a0), y + rad * (float) Math.sin(a0), z + rz * rad * (float) Math.cos(a0), cr, cg, cb);
            put(16, x + rx * rad * (float) Math.cos(a1), y + rad * (float) Math.sin(a1), z + rz * rad * (float) Math.cos(a1), cr, cg, cb);
            r.tri(dv, 0, MRaster.NOFOG);
        }
    }

    private void put(int o0, float x, float y, float z, float cr, float cg, float cb) {
        dv[o0] = x;
        dv[o0 + 1] = y;
        dv[o0 + 2] = z;
        dv[o0 + 3] = 0;
        dv[o0 + 4] = 0;
        dv[o0 + 5] = cr;
        dv[o0 + 6] = cg;
        dv[o0 + 7] = cb;
    }

    /** Частица (не ближе полуметра к глазу — иначе огромный квадрат на весь экран). */
    private void dot(float x, float y, float z, float s, int col, float rx, float rz) {
        float dx = x - camX;
        float dy = y - camY;
        float dz = z - camZ;
        if (dx * dx + dy * dy + dz * dz < 0.3F) {
            return;
        }
        MRig.dot(r, x, y, z, s, col, rx, rz);
    }

    private static boolean roomy(MysteryMap map, int l, int x, int z) {
        if (!MysteryMap.inside(x, z)) {
            return false;
        }
        byte k = map.kind[MysteryMap.idx(l, x, z)];
        return k == MysteryMap.FLOOR || k == MysteryMap.GRASS || k == MysteryMap.STAIR || k == MysteryMap.SOLID;
    }

    private static boolean windowNear(MysteryMap map, int x, int z) {
        for (int dz = -6; dz <= 6; dz += 2) {
            for (int dx = -6; dx <= 6; dx += 2) {
                int xx = x + dx;
                int zz = z + dz;
                if (MysteryMap.inside(xx, zz) && map.kind[MysteryMap.idx(1, xx, zz)] == MysteryMap.WINDOW) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Для проверок: рисовать всё без таблицы видимости. */
    static boolean NO_PVS;
    private final MMesh[] vis = new MMesh[MysteryMap.LV * MysteryMap.TW * MysteryMap.TD];
    private final float[] visD = new float[MysteryMap.LV * MysteryMap.TW * MysteryMap.TD];
    private int nVis;

    private void collect(MMesh mm, float ex, float ez, float far2) {
        if (mm.count == 0) {
            return;
        }
        float dx = mm.bx - ex;
        float dz = mm.bz - ez;
        float lim = (float) Math.sqrt(far2) + mm.br;
        float d2 = dx * dx + dz * dz;
        if (d2 > lim * lim || !r.sphere(mm.bx, mm.by, mm.bz, mm.br)) {
            return;
        }
        vis[nVis] = mm;
        visD[nVis++] = d2;
    }

    private void drawCat(MysteryGame g, MysteryArt art, MysteryGame.Player p, int i, int me, MysteryGame.Player my, float ex, float ey, float ez,
                         float rx, float rz) {
        boolean viewerSpirit = my.spirit || !my.alive;
        MMesh[] parts = cat(p, i);
        float light = Math.max(0.42F, Math.min(1.3F, art.lightAt(p.b.lvl, p.b.x, p.b.z) * 1.35F));
        if (g.blackoutT > 0) {
            light = 0.3F;
        }
        if (g.flashT > 0) {
            light = Math.max(light, 1.1F);
        }
        if (p.spirit) {
            if (!viewerSpirit) {
                return;
            }
            // дух: поменьше, парит и чуть светится
            MRig.tint = 1.1F;
            float fy = p.spiritY - 0.75F + (float) Math.sin(t * 2 + i) * 0.08F;
            MRig.draw(r, parts, p.b.x, fy, p.b.z, p.yaw, t * 3, 0.15F, p.emote == 1 ? MRig.CHEER : MRig.STAND, t, 0.0F, 0.7F);
            MRig.tint = 1.0F;
            for (int k = 0; k < 3; k++) {
                float a = t * 1.5F + k * 2.1F + i;
                MRig.dot(r, p.b.x + (float) Math.cos(a) * 0.35F, fy + 0.2F + k * 0.2F, p.b.z + (float) Math.sin(a) * 0.35F, 0.03F, 0xCFE8FF, rx, rz);
            }
            tag(p, i, p.b.x, fy + 0.95F, p.b.z, ex, ey, ez);
            return;
        }
        if (!p.alive) {
            // выбитый котик: лежит на боку, вокруг кружатся звёздочки (водой — сидит мокрый)
            float k = Math.min(1, p.knockT / 0.5F);
            MRig.tint = light;
            if (p.cause == MysteryGame.C_PILLOW) {
                MRig.draw(r, parts, p.dx, p.dy + 0.12F * k, p.dz, p.dyaw + k * 2.2F, 0, 0, MRig.STAND, t, k * 1.5F, 1.0F);
            } else {
                MRig.draw(r, parts, p.dx, p.dy, p.dz, p.dyaw, 0, 0, MRig.SIT, t, 0.0F, 1.0F);
                if (((int) (t * 6 + i) & 3) == 0) {
                    MRig.dot(r, p.dx + 0.1F, p.dy + 0.7F - (t * 2 % 0.6F), p.dz, 0.03F, 0x8CD8FF, rx, rz);
                }
            }
            MRig.tint = 1.0F;
            MRig.shadow(r, p.dx, p.dy, p.dz, 0.38F, 0.38F, 0, 0.8F);
            if (p.knockT < 6) {
                for (int s = 0; s < 3; s++) {
                    float a = t * 4 + s * 2.1F;
                    MRig.dot(r, p.dx + (float) Math.cos(a) * 0.3F, p.dy + 0.55F, p.dz + (float) Math.sin(a) * 0.3F, 0.035F, 0xFFE27A, rx, rz);
                }
            }
            return;
        }
        float dx = p.b.x - ex;
        float dz = p.b.z - ez;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        boolean seeHidden = viewerSpirit || d < 1.3F;
        if (p.hidden && !seeHidden) {
            return;
        }
        float y = p.b.y + p.jy;
        int pose = p.emote == 0 ? MRig.WAVE : p.emote == 1 ? MRig.CHEER : p.emote == 2 ? MRig.SIT : p.emote == 3 ? MRig.WAVE
                : p.sneak ? MRig.SNEAK : p.gun || p.oneShot || p.swingT > 0 ? MRig.CARRY : MRig.STAND;
        float roll = p.slipT > 0 ? (float) Math.sin(t * 20) * 0.6F : 0;
        MRig.tint = light * (p.hidden ? 0.7F : 1.0F);
        MRig.draw(r, parts, p.b.x, y, p.b.z, p.yaw, p.walk, p.moving ? 1.0F : 0.0F, pose, t + i, roll, 1.0F);
        MRig.tint = 1.0F;
        MRig.shadow(r, p.b.x, p.b.y, p.b.z, 0.3F, 0.3F, 0, 0.7F);
        // в лапах: водомёт виден всем, подушка — только на замахе
        float fx = (float) Math.sin(p.yaw);
        float fz = (float) Math.cos(p.yaw);
        float hx = p.b.x + fx * 0.32F + fz * 0.18F;
        float hz = p.b.z + fz * 0.32F - fx * 0.18F;
        if (p.gun || p.oneShot) {
            MMesh.rotYXZ(m, p.yaw, p.pitch * 0.5F, 0);
            (p.gun ? gun : smallGun).draw(r, m, hx, y + 0.5F, hz, 1.1F, 1.1F, 1.1F, light, MRaster.CULL);
        }
        if (p.swingT > 0 && p.pillow || p.swingT > 0 && g.pillowState == 1 && i == g.killer) {
            float sw = 1 - p.swingT / 0.4F;
            MMesh.rotYXZ(m, p.yaw + 0.4F - sw * 1.6F, -0.6F + sw * 1.2F, 0.3F);
            pillow.draw(r, m, p.b.x + fx * 0.45F, y + 0.75F - sw * 0.2F, p.b.z + fz * 0.45F, 1.15F, 1.15F, 1.15F, light, MRaster.CULL);
        }
        // имя и реплика
        if (d < 14 && (g.blackoutT <= 0 || d < 3) && g.clear(ex, ey, ez, p.b.x, y + 0.9F, p.b.z)) {
            tag(p, i, p.b.x, y + 1.2F, p.b.z, ex, ey, ez);
        }
    }

    private void tag(MysteryGame.Player p, int i, float x, float y, float z, float ex, float ey, float ez) {
        if (r.project(x, y, z, o) && o[0] > 0 && o[0] < r.w && o[1] > 0 && o[1] < r.h) {
            Tag tg = new Tag();
            tg.x = o[0] / r.w;
            tg.y = o[1] / r.h;
            tg.dist = (float) Math.sqrt((x - ex) * (x - ex) + (y - ey) * (y - ey) + (z - ez) * (z - ez));
            tg.who = i;
            tg.bubble = p.emote >= 0 ? Tr.t(MysteryGame.EMOTES[Math.min(3, p.emote)]) : null;
            tags.add(tg);
        }
    }

    private void effects(MysteryGame g, float ex, float ey, float ez, float rx, float rz) {
        for (MysteryGame.Fx f : g.fx) {
            if (Math.abs(f.x - ex) + Math.abs(f.z - ez) > 30) {
                continue;
            }
            switch (f.type) {
                case MysteryGame.X_FEATHERS -> {
                    // облако перьев: густое в начале, потом медленно оседает
                    if (f.t > 3) {
                        break;
                    }
                    int n = f.t < 1.2F ? 46 : 26;
                    for (int k = 0; k < n; k++) {
                        float h1 = hash(f.id * 131 + k);
                        float h2 = hash(f.id * 71 + k * 3);
                        float h3 = hash(f.id * 17 + k * 7);
                        float spread = Math.min(1, f.t * 3.5F) * (0.6F + h1 * 1.6F);
                        float a = h2 * 6.283F;
                        float px = f.x + (float) Math.cos(a) * spread + (float) Math.sin(t * 2 + k) * 0.08F;
                        float pz = f.z + (float) Math.sin(a) * spread;
                        float py = f.y + (h3 - 0.3F) * 1.2F * Math.min(1, f.t * 4) - f.t * 0.25F;
                        py = Math.max(f.y - 0.55F, py);
                        float s = (0.045F + h3 * 0.035F) * (f.t > 2.2F ? (3 - f.t) / 0.8F : 1);
                        int st = f.who >= 0 && f.who < MysteryGame.MAX ? Math.floorMod(g.players[f.who].style, FEATHERS.length) : 0;
                        int[] pal = FEATHERS[st];
                        dot(px, py, pz, s, pal[k % pal.length], rx, rz);
                    }
                }
                case MysteryGame.X_SPLASH -> {
                    if (f.t > 0.7F) {
                        break;
                    }
                    for (int k = 0; k < 14; k++) {
                        float a = hash(f.id * 31 + k) * 6.283F;
                        float sp = 0.6F + hash(f.id * 7 + k) * 1.2F;
                        float px = f.x + (float) Math.cos(a) * sp * f.t;
                        float pz = f.z + (float) Math.sin(a) * sp * f.t;
                        float py = f.y + 1.6F * f.t - 5 * f.t * f.t;
                        dot(px, py, pz, 0.035F, (k & 1) == 0 ? 0x7CD4FF : 0xDFF6FF, rx, rz);
                    }
                }
                case MysteryGame.X_POOF -> {
                    if (f.t > 1.0F) {
                        break;
                    }
                    for (int k = 0; k < 16; k++) {
                        float a = hash(f.id * 13 + k) * 6.283F;
                        float rad = 0.2F + f.t * 0.9F;
                        dot(f.x + (float) Math.cos(a) * rad, f.y + hash(f.id + k * 5) * 0.8F, f.z + (float) Math.sin(a) * rad,
                                0.06F * (1 - f.t), (k & 1) == 0 ? 0xC8A0FF : 0xFFFFFF, rx, rz);
                    }
                }
                case MysteryGame.X_SLIP -> {
                    if (f.t > 1.2F) {
                        break;
                    }
                    for (int k = 0; k < 8; k++) {
                        float a = t * 5 + k * 0.8F;
                        dot(f.x + (float) Math.cos(a) * 0.4F, f.y + 0.9F, f.z + (float) Math.sin(a) * 0.4F, 0.035F,
                                (k & 1) == 0 ? 0xFFE27A : 0x8CD8FF, rx, rz);
                    }
                }
                default -> {
                }
            }
        }
    }

    private void weather(MysteryGame g, MysteryMap map, float ex, float ey, float ez, float rx, float rz, int eyeL, int xi, int zi) {
        // дождь вокруг камеры (только под открытым небом)
        for (int k = 0; k < 90; k++) {
            float h1 = hash(k * 7 + 1);
            float h2 = hash(k * 13 + 5);
            float px = ex + (h1 - 0.5F) * 16;
            float pz = ez + (h2 - 0.5F) * 16;
            int cx = (int) Math.floor(px);
            int cz = (int) Math.floor(pz);
            if (!MysteryMap.inside(cx, cz) || !map.outdoor[MysteryMap.idx(1, cx, cz)]) {
                continue;
            }
            float fall = (t * 9 + hash(k * 3) * 7) % 7;
            float py = ey + 4 - fall;
            if (py < 0.02F) {
                continue;
            }
            dot(px, py, pz, 0.012F, 0x8A96C8, rx, rz);
            dot(px, py + 0.06F, pz, 0.012F, 0x6A76A8, rx, rz);
        }
        // дождевальник в оранжерее
        if (g.sprinklerOn > 0 && g.greenRoom >= 0) {
            MysteryMap.Room room = map.rooms.get(g.greenRoom);
            if (Math.abs(room.x0 + 6 - ex) < 20 && eyeL == room.lvl) {
                for (int k = 0; k < 70; k++) {
                    float px = room.x0 + 0.5F + hash(k * 11) * (room.x1 - room.x0);
                    float pz = room.z0 + 0.5F + hash(k * 17 + 3) * (room.z1 - room.z0);
                    float fall = (t * 5 + hash(k) * 3) % 2.8F;
                    dot(px, MysteryMap.base(room.lvl) + 2.9F - fall, pz, 0.02F, 0x9CD8FF, rx, rz);
                }
            }
        }
    }

    private void viewModel(MysteryGame g, MysteryArt art, MysteryGame.Player my, float ex, float ey, float ez, float yaw, float pitch) {
        buildPaw(my.fur);
        float light = Math.max(0.55F, Math.min(1.25F, art.lightAt(my.b.lvl, my.b.x, my.b.z) * 1.4F));
        if (g.blackoutT > 0) {
            light = 0.35F;
        }
        float sway = my.moving ? (float) Math.sin(bob * 0.5F) * 0.012F : (float) Math.sin(t * 1.5F) * 0.004F;
        // предмет держим в пределах тела (не влезает в стены)
        float fwd = 0.22F;
        float right = 0.095F;
        float down = -0.095F + sway;
        float kick = 0;
        boolean hasPillow = my.role == MysteryGame.KILLER && my.pillow;
        if (my.shotT > 0) {
            kick = my.shotT / 0.3F * 0.04F;
        }
        float swing = 0;
        if (my.swingT > 0) {
            swing = (float) Math.sin((1 - my.swingT / 0.4F) * Math.PI);
        }
        MMesh.rotYXZ(m, yaw - 0.12F - swing * 0.9F, pitch + 0.05F - kick * 3 - swing * 0.5F, swing * 0.4F);
        MMesh.apply(m, right - swing * 0.1F, down + swing * 0.05F, fwd + swing * 0.05F - kick, o);
        float hx = ex + o[0];
        float hy = ey + o[1];
        float hz = ez + o[2];
        MRig.tint = 1.0F;
        if (my.gun || my.oneShot) {
            paw.draw(r, m, hx, hy - 0.018F, hz - 0.0F, 0.28F, 0.28F, 0.28F, light, MRaster.CULL);
            (my.gun ? gun : smallGun).draw(r, m, hx, hy + 0.006F, hz, 0.26F, 0.26F, 0.26F, light * 1.05F, MRaster.CULL);
        } else if (hasPillow) {
            paw.draw(r, m, hx, hy - 0.02F, hz, 0.28F, 0.28F, 0.28F, light, MRaster.CULL);
            MMesh.rotYXZ(m, yaw - 0.5F - swing * 1.2F, pitch - 0.35F - swing * 0.8F, 0.6F + swing * 0.5F);
            pillow.draw(r, m, hx, hy + 0.015F, hz, 0.15F, 0.15F, 0.15F, light * 1.05F, MRaster.CULL);
        }
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        int v = n * (n * n * 15731 + 789221) + 1376312589;
        return (v & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }
}
