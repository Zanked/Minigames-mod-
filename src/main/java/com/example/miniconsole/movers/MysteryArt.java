package com.example.miniconsole.movers;

import java.util.Random;

/**
 * Модели особняка: стены с обоями, панелями и бордюрами, полы (паркет, плитка, мрамор, ковры, трава), окна, двери,
 * лестницы с перилами, ~40 видов мебели, фасад и крыша. Свет ламп, каминов и фонарей запекается в цвет вершин по
 * комнатам (сквозь стены не просачивается), у пола и в углах — мягкое затенение. Каждый кусок 4x4 клетки на каждом
 * этаже — отдельный запечённый набор треугольников для отсечения и PVS.
 */
final class MysteryArt {
    final MysteryMap map;
    /** Наборы кусков: [уровень][tz * TW + tx]. */
    final MMesh[][] tiles = new MMesh[MysteryMap.LV][MysteryMap.TW * MysteryMap.TD];
    /** Крыша и верх фасада: видно со двора. */
    final MMesh exterior = new MMesh();

    private MMesh cur;
    private int curRoom;
    private int curLvl;
    private boolean curOut;
    private final Random rnd = new Random(1987);

    // палитры стилей: обои A, обои B, панель низа, бордюр, потолок, пол A, пол B
    private static final int[][] PAL = {
            {0x2E5A4A, 0x345F50, 0x4A2E22, 0xC8A048, 0xD8CCB8, 0xE8DCC8, 0x4A3A4A},   // холл: мрамор
            {0xE8D8A0, 0xE8D8A0, 0xE8DCC0, 0x8FB8C8, 0xF0E8D8, 0xEDE6DA, 0x3A3442},   // кухня: плитка
            {0x6A2A3A, 0x742F40, 0x4A2E22, 0xC8A048, 0xD0C0B0, 0x8A5A3A, 0x7A4E32},   // столовая: паркет
            {0x5A3A28, 0x553624, 0x3E2618, 0xB08A40, 0x6A4A34, 0x5A3A2A, 0x4E3224},   // библиотека
            {0xB89A78, 0xC0A07E, 0x6A4430, 0xE8D8B8, 0xE0D4C0, 0x9A6A44, 0x8C5E3C},   // гостиная
            {0x9AA8A0, 0x9AA8A0, 0x7A8A80, 0xE0E8E0, 0xC8D8D0, 0x9AA89A, 0x8A988A},   // оранжерея
            {0xE8B8C8, 0xF0C4D2, 0xFFFFFF, 0xFFE0EA, 0xF8EEF2, 0xC890A8, 0xC090A0},   // спальня
            {0x4A4A7A, 0x52528A, 0x2E2E4A, 0xC8A048, 0xC8C0D8, 0x6A4A7A, 0x624470},   // хозяин
            {0xE8F0F4, 0xD8E4EC, 0x8FB8D8, 0xFFFFFF, 0xF4F8FA, 0xF0F4F8, 0x6FA8D8},   // ванная
            {0xF2D878, 0x8FD0F0, 0xF08AB4, 0xFFFFFF, 0xFFF4D8, 0xF7A8C4, 0x9FE0B8},   // игровая
            {0x6A5A48, 0x655544, 0x584A3A, 0x7A6A54, 0x5A4C3E, 0x7A6A5A, 0x726252},   // чердак
            {0x7A2A2A, 0x833030, 0x4A2E22, 0xC8A048, 0xD8CCB8, 0x8A5A3A, 0x6A2A2A},   // галерея
            {0x5A5060, 0x544A5A, 0x4A4250, 0x6A6070, 0x3E3644, 0x6A6070, 0x625868},   // погреб
            {0x5A5A62, 0x55555D, 0x4A4A52, 0x7A7A82, 0x3A3A42, 0x4A4A52, 0x424249},   // котельная
            {0x6A6070, 0x655B6A, 0x52485A, 0x7A7080, 0x40384A, 0x6A6070, 0x625868},   // кладовая
            {0x4A3A5A, 0x52405F, 0x3A2E48, 0x8A6AC8, 0x2E2440, 0x4A3A5A, 0x423452},   // тайная
            {0x6A3A34, 0x723E38, 0x4A2A26, 0xE8E0D8, 0x000000, 0x3A6A3A, 0x34603A},   // двор / фасад
            {0x8A8070, 0x807868, 0x6A6458, 0xB8A888, 0x000000, 0xD8C08A, 0xCDB37C},   // песок
            {0x6A4A30, 0x60442C, 0x4A3424, 0x8A6A48, 0x000000, 0x8E6E4A, 0x7E6040},   // причал
            {0x6A5A48, 0x625444, 0x4A3E32, 0x8A7A60, 0x000000, 0x4C7C40, 0x447436},   // луг
            {0x6A6470, 0x625C68, 0x4A4450, 0x7A7480, 0x000000, 0x50804A, 0x487842},   // утёс
            {0x8A5A3A, 0x845436, 0x5A3A24, 0xC89A58, 0x6A4A30, 0x9A6A44, 0x8C603C},   // таверна
            {0x7A8A9A, 0x72828F, 0x4A5A6A, 0xE8E0D0, 0x8A9AA8, 0x8A6A4A, 0x806246},   // рыбацкий домик
            {0xD8C8A0, 0xD0C098, 0x6A8A5A, 0xFFFFFF, 0xE8E0D0, 0x9A7A5A, 0x907252},   // лавка
            {0xE8E4DC, 0xE0DCD4, 0xB83A3A, 0x3A3A44, 0xD8D4CC, 0x8A8A94, 0x80808A},   // маяк
            {0x5A5258, 0x524A50, 0x4A4248, 0x6A6268, 0x3A343A, 0x5A5258, 0x524C50},   // пещера
            {0xC8A07A, 0xC09872, 0x6A4430, 0xE8D8B8, 0xD8C8A8, 0x9A6A44, 0x8C5E3C},   // комнаты таверны
            {0x6A6470, 0x625C68, 0x4A4450, 0x7A7480, 0x40384A, 0x6A6470, 0x625868},   // подвал маяка
            {0x7A5A3E, 0x72543A, 0x4A3424, 0xA88A5A, 0x5A4430, 0x7A5C3E, 0x6E5236}};  // лодочный сарай

    MysteryArt(MysteryMap map) {
        this.map = map;
        for (int l = 0; l < MysteryMap.LV; l++) {
            for (int t = 0; t < tiles[l].length; t++) {
                tiles[l][t] = new MMesh();
            }
        }
        for (int l = 0; l < MysteryMap.LV; l++) {
            for (int z = 0; z < MysteryMap.D; z++) {
                for (int x = 0; x < MysteryMap.W; x++) {
                    cell(l, x, z);
                }
            }
        }
        furniture();
        lockedDoors();
        lamps();
        roof();
        for (MMesh[] lv : tiles) {
            for (MMesh m : lv) {
                m.finish();
            }
        }
        exterior.finish();
        // свет в каждой клетке (для котиков и предметов)
        for (int l = 0; l < MysteryMap.LV; l++) {
            for (int z = 0; z < MysteryMap.D; z++) {
                for (int x = 0; x < MysteryMap.W; x++) {
                    int c = MysteryMap.idx(l, x, z);
                    curLvl = l;
                    curOut = map.outdoor[c];
                    curRoom = map.room[c] >= 0 ? map.room[c] : neighbourRoom(l, x, z);
                    light(x + 0.5F, MysteryMap.base(l) + 0.7F, z + 0.5F, 0, 0.7F, 0.7F);
                    cellLight[c] = (lc[0] + lc[1] + lc[2]) / 3;
                }
            }
        }
    }

    /** Яркость клетки (0.25 — темно, 1+ — под лампой). */
    final float[] cellLight = new float[MysteryMap.LV * MysteryMap.W * MysteryMap.D];

    float lightAt(int l, float x, float z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        if (l < 0 || l >= MysteryMap.LV || !MysteryMap.inside(xi, zi)) {
            return 0.4F;
        }
        return cellLight[MysteryMap.idx(l, xi, zi)];
    }

    private void begin(int l, float x, float z, int room, boolean out) {
        int tx = Math.max(0, Math.min(MysteryMap.TW - 1, (int) Math.floor(x) / MysteryMap.TILE));
        int tz = Math.max(0, Math.min(MysteryMap.TD - 1, (int) Math.floor(z) / MysteryMap.TILE));
        cur = tiles[l][tz * MysteryMap.TW + tx];
        curTile = l * MysteryMap.TW * MysteryMap.TD + tz * MysteryMap.TW + tx;
        curLvl = l;
        curRoom = room;
        curOut = out;
        anchor(l, (int) Math.floor(x), (int) Math.floor(z));
    }

    /** Какие клетки «держат» геометрию каждого куска: кусок рисуется, если видна хоть одна его клетка. */
    final java.util.BitSet[] anchors = new java.util.BitSet[MysteryMap.LV * MysteryMap.TW * MysteryMap.TD];
    private int curTile;

    private void anchor(int l, int x, int z) {
        if (!MysteryMap.inside(x, z) || l < 0 || l >= MysteryMap.LV) {
            return;
        }
        if (anchors[curTile] == null) {
            anchors[curTile] = new java.util.BitSet();
        }
        anchors[curTile].set(MysteryMap.idx(l, x, z));
    }

    // ------------------------------------------------------------------ примитивы со светом
    /** Четырёхугольник лицом к нормали (nx, ny, nz). */
    private void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                      float nx, float ny, float nz, int col, boolean glow) {
        float ux = bx - ax;
        float uy = by - ay;
        float uz = bz - az;
        float vx = cx - ax;
        float vy = cy - ay;
        float vz = cz - az;
        float cxn = uy * vz - uz * vy;
        float cyn = uz * vx - ux * vz;
        float czn = ux * vy - uy * vx;
        int from = cur.count;
        if (cxn * nx + cyn * ny + czn * nz >= 0) {
            cur.tri(ax, ay, az, bx, by, bz, cx, cy, cz, col, 0);
            cur.tri(ax, ay, az, cx, cy, cz, dx, dy, dz, col, 0);
        } else {
            cur.tri(ax, ay, az, cx, cy, cz, bx, by, bz, col, 0);
            cur.tri(ax, ay, az, dx, dy, dz, cx, cy, cz, col, 0);
        }
        lit(cur, from, glow);
    }

    private void box(float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        int from = cur.count;
        float lo = Math.min(y0, y1);
        // стоит на полу — нижняя грань никогда не видна
        int skip = Math.abs(lo - MysteryMap.base(curLvl)) < 0.01F ? MMesh.NO_BOTTOM : 0;
        cur.box(Math.min(x0, x1), lo, Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), col, 0, skip);
        lit(cur, from, false);
    }

    /** Плоская грань предмета, смотрит «вперёд» (от стены) — для корешков книг. */
    private void lfront(float u0, float y0, float u1, float y1, float v, int col) {
        float[] a = local(u0, v);
        float[] b = local(u1, v);
        float[] n0 = local(u0, v + 1);
        float nx = n0[0] - a[0];
        float nz = n0[1] - a[1];
        quad(a[0], fb + y0, a[1], b[0], fb + y0, b[1], b[0], fb + y1, b[1], a[0], fb + y1, a[1], nx, 0, nz, col, false);
    }

    private void glowBox(float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        int from = cur.count;
        cur.box(Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), col, 0);
        lit(cur, from, true);
    }

    private final float[] lc = new float[3];

    /** Запечь свет в вершины треугольников from..count. */
    private void lit(MMesh m, int from, boolean glow) {
        for (int i = from; i < m.count; i++) {
            float nx = m.n[i * 3];
            float ny = m.n[i * 3 + 1];
            float nz = m.n[i * 3 + 2];
            int o = i * 24;
            float minY = Math.min(m.d[o + 1], Math.min(m.d[o + 9], m.d[o + 17]));
            boolean vertical = Math.abs(ny) < 0.5F;
            for (int k = 0; k < 3; k++) {
                int p = o + k * 8;
                if (glow) {
                    m.d[p + 5] = Math.min(255, m.d[p + 5] * 1.05F);
                    m.d[p + 6] = Math.min(255, m.d[p + 6] * 1.05F);
                    m.d[p + 7] = Math.min(255, m.d[p + 7] * 1.05F);
                    continue;
                }
                float x = m.d[p];
                float y = m.d[p + 1];
                float z = m.d[p + 2];
                light(x, y, z, nx, ny, nz);
                float ao = 1.0F;
                float floorY = MysteryMap.base(curLvl);
                if (vertical && y - floorY < 0.05F && y - minY < 0.01F) {
                    ao = 0.72F;
                } else if (ny > 0.5F && Math.abs(y - floorY) < 0.05F && nearWall(x, z)) {
                    ao = 0.8F;
                }
                m.d[p + 5] = Math.min(255, m.d[p + 5] * lc[0] * ao);
                m.d[p + 6] = Math.min(255, m.d[p + 6] * lc[1] * ao);
                m.d[p + 7] = Math.min(255, m.d[p + 7] * lc[2] * ao);
            }
        }
    }

    private boolean nearWall(float x, float z) {
        for (int d = 0; d < 4; d++) {
            float px = x + (d == 0 ? 0.08F : d == 1 ? -0.08F : 0);
            float pz = z + (d == 2 ? 0.08F : d == 3 ? -0.08F : 0);
            int xi = (int) Math.floor(px);
            int zi = (int) Math.floor(pz);
            if (MysteryMap.inside(xi, zi)) {
                byte k = map.kind[MysteryMap.idx(curLvl, xi, zi)];
                if (k == MysteryMap.WALL || k == MysteryMap.WINDOW) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Свет в точке: тёмная ночь, лампы своей комнаты (или видимые напрямую), луна во дворе. */
    private void light(float x, float y, float z, float nx, float ny, float nz) {
        float r;
        float g;
        float b;
        if (curOut) {
            r = 0.3F;
            g = 0.34F;
            b = 0.5F;
            float moon = Math.max(0, -0.35F * nx + 0.8F * ny + 0.45F * nz);
            r += moon * 0.18F;
            g += moon * 0.22F;
            b += moon * 0.34F;
        } else {
            r = 0.26F;
            g = 0.24F;
            b = 0.32F;
        }
        for (MysteryMap.Light lg : map.lights) {
            if (lg.lvl != curLvl) {
                continue;
            }
            float dx = lg.x - x;
            float dy = lg.y - y;
            float dz = lg.z - z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d >= lg.rad) {
                continue;
            }
            if (!map.sameSpace(lg.room, curRoom) && (curRoom >= 0 && lg.room >= 0 || !map.line(curLvl, lg.x, lg.z, x - nx * 0.05F, z - nz * 0.05F, true))) {
                continue;
            }
            float att = 1.0F - d / lg.rad;
            att *= att;
            float ndl = d < 1.0E-3F ? 1 : (nx * dx + ny * dy + nz * dz) / d;
            float k = Math.max(0.18F, ndl) * att * 1.7F;
            r += lg.r * k;
            g += lg.g * k;
            b += lg.b * k;
        }
        lc[0] = Math.min(1.45F, r);
        lc[1] = Math.min(1.45F, g);
        lc[2] = Math.min(1.45F, b);
    }

    private int shade(int col, float k) {
        int r = Math.min(255, (int) (((col >> 16) & 255) * k));
        int g = Math.min(255, (int) (((col >> 8) & 255) * k));
        int b = Math.min(255, (int) ((col & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    private int jitter(int col, float amount) {
        return shade(col, 1.0F + (rnd.nextFloat() - 0.5F) * amount);
    }

    // ------------------------------------------------------------------ клетки: пол, потолок, стены
    private boolean open(int l, int x, int z) {
        if (!MysteryMap.inside(x, z)) {
            return false;
        }
        int c = MysteryMap.idx(l, x, z);
        byte k = map.kind[c];
        return k == MysteryMap.FLOOR || k == MysteryMap.GRASS || k == MysteryMap.SOLID || k == MysteryMap.TALL || k == MysteryMap.STAIR
                || k == MysteryMap.FENCE || k == MysteryMap.WATER || k == MysteryMap.VOID && map.stairId[c] >= 0;
    }

    private boolean isPath(int x, int z) {
        if (map.id != 0) {
            return map.path[MysteryMap.idx(1, x, z)];
        }
        boolean lane = x >= 22 && x <= 25 && z >= 28 && z <= 34;
        boolean ring = Math.abs(x - 23.5F) <= 2.6F && Math.abs(z - 31.5F) <= 2.6F;
        boolean side = z == 28 && x >= 5 && x <= 42;
        return lane || ring || side;
    }

    private void cell(int l, int x, int z) {
        int c = MysteryMap.idx(l, x, z);
        byte k = map.kind[c];
        float b0 = MysteryMap.base(l);
        boolean out = map.outdoor[c];
        int st = map.style[c];
        int[] p = PAL[Math.max(0, Math.min(PAL.length - 1, st))];
        if (k == MysteryMap.WALL || k == MysteryMap.WINDOW) {
            walls(l, x, z, k == MysteryMap.WINDOW);
            return;
        }
        if (map.door[c] && !out && (p[4] & 0xFFFFFF) == 0) {
            // порог двери на улицу: пол и потолок как в комнате, а не трава двора
            int ns = neighbourStyle(l, x, z);
            if ((PAL[ns][4] & 0xFFFFFF) != 0) {
                st = ns;
                p = PAL[ns];
            }
        }
        if (k == MysteryMap.VOID) {
            if (map.stairId[c] >= 0) {
                railings(l, x, z);
                // потолок над проёмом лестницы (под открытым небом — нет)
                if (map.outdoor[c]) {
                    return;
                }
                begin(l, x + 0.5F, z + 0.5F, neighbourRoom(l, x, z), false);
                int nr = neighbourStyle(l, x, z);
                float cy = b0 + MysteryMap.CEIL;
                quad(x, cy, z, x + 1, cy, z, x + 1, cy, z + 1, x, cy, z + 1, 0, -1, 0, PAL[nr][4], false);
            }
            return;
        }
        begin(l, x + 0.5F, z + 0.5F, map.room[c] >= 0 ? map.room[c] : neighbourRoom(l, x, z), out);
        if (k == MysteryMap.WATER) {
            water(l, x, z);
            return;
        }
        // пол
        if (k == MysteryMap.STAIR) {
            stairCell(l, x, z);
        } else if (out && map.id != 0) {
            islandGround(l, x, z, st, p, b0, k);
        } else if (out) {
            int col = isPath(x, z) ? jitter(((x + z) & 1) == 0 ? 0x8A8494 : 0x7E788A, 0.12F) : jitter(((x * 7 + z * 3) & 1) == 0 ? p[5] : p[6], 0.25F);
            quad(x, b0, z, x + 1, b0, z, x + 1, b0, z + 1, x, b0, z + 1, 0, 1, 0, col, false);
            if (!isPath(x, z) && rnd.nextFloat() < 0.1F && k == MysteryMap.GRASS && map.furn[c] == MysteryMap.F_NONE) {
                // травинки и цветочки
                float fx = x + 0.2F + rnd.nextFloat() * 0.6F;
                float fz = z + 0.2F + rnd.nextFloat() * 0.6F;
                int fc = rnd.nextFloat() < 0.3F ? (rnd.nextBoolean() ? 0xE8C860 : 0xD8A0C8) : 0x4A8A4A;
                box(fx - 0.04F, b0, fz - 0.04F, fx + 0.04F, b0 + 0.12F + rnd.nextFloat() * 0.1F, fz + 0.04F, fc);
            }
        } else {
            floor(l, x, z, st, p, b0, map.door[c]);
            // потолок
            boolean hole = l + 1 < MysteryMap.LV && map.kind[MysteryMap.idx(l + 1, x, z)] == MysteryMap.VOID
                    && map.stairId[MysteryMap.idx(l + 1, x, z)] >= 0;
            if (!hole) {
                int cc = p[4];
                if ((cc & 0xFFFFFF) == 0) {
                    cc = roofColorNear(l, x, z);   // проём на улицу: потолок как у комнаты, а не чёрный
                }
                if ((st == MysteryMap.S_LIBRARY || st == MysteryMap.S_ATTIC || st == MysteryMap.S_CELLAR) && x % 3 == 0) {
                    // балки
                    begin(l, x + 0.5F, z + 0.5F, curRoom, false);
                    box(x + 0.35F, b0 + MysteryMap.CEIL - 0.2F, z, x + 0.65F, b0 + MysteryMap.CEIL, z + 1, shade(cc, 0.7F));
                }
                quad(x, b0 + MysteryMap.CEIL, z, x + 1, b0 + MysteryMap.CEIL, z, x + 1, b0 + MysteryMap.CEIL, z + 1, x, b0 + MysteryMap.CEIL, z + 1,
                        0, -1, 0, cc, false);
            }
        }
        if (map.door[c]) {
            doorway(l, x, z, st, p);
        }
        if (map.puddle[c]) {
            quad(x + 0.15F, b0 + 0.03F, z + 0.2F, x + 0.85F, b0 + 0.03F, z + 0.2F, x + 0.85F, b0 + 0.03F, z + 0.8F, x + 0.15F, b0 + 0.03F, z + 0.8F,
                    0, 1, 0, 0x7CC8F0, true);
        }
    }

    /** Цвет потолка ближайшего помещения (для проёмов, у которых свой стиль уличный). */
    private int roofColorNear(int l, int x, int z) {
        for (int r = 1; r <= 2; r++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (!MysteryMap.inside(x + dx, z + dz)) {
                        continue;
                    }
                    int n = MysteryMap.idx(l, x + dx, z + dz);
                    byte k = map.kind[n];
                    int cc = PAL[Math.max(0, Math.min(PAL.length - 1, map.style[n]))][4];
                    if (k != MysteryMap.WALL && k != MysteryMap.VOID && !map.outdoor[n] && (cc & 0xFFFFFF) != 0) {
                        return cc;
                    }
                }
            }
        }
        return 0x3A343A;
    }

    private int neighbourStyle(int l, int x, int z) {
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (!MysteryMap.inside(nx, nz)) {
                continue;
            }
            int n = MysteryMap.idx(l, nx, nz);
            byte k = map.kind[n];
            // стиль соседнего пола в том же помещении (не окна и не улицы за стеной — у них нет потолка)
            if (k != MysteryMap.VOID && k != MysteryMap.WALL && k != MysteryMap.WINDOW && !map.outdoor[n]) {
                return Math.max(0, Math.min(PAL.length - 1, map.style[n]));
            }
        }
        int c = MysteryMap.idx(l, x, z);
        return map.room[c] >= 0 && map.room[c] < map.rooms.size() ? Math.max(0, Math.min(PAL.length - 1, map.rooms.get(map.room[c]).style))
                : Math.max(0, Math.min(PAL.length - 1, map.style[c]));
    }

    private int neighbourRoom(int l, int x, int z) {
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (MysteryMap.inside(nx, nz) && map.room[MysteryMap.idx(l, nx, nz)] >= 0) {
                return map.room[MysteryMap.idx(l, nx, nz)];
            }
        }
        return -1;
    }

    private void floor(int l, int x, int z, int st, int[] p, float y, boolean isDoor) {
        switch (st) {
            case MysteryMap.S_HALL, MysteryMap.S_KITCHEN, MysteryMap.S_BATH, MysteryMap.S_GREEN -> {
                int col = ((x + z) & 1) == 0 ? p[5] : p[6];
                quad(x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, jitter(col, 0.05F), false);
            }
            case MysteryMap.S_BED, MysteryMap.S_MASTER -> quad(x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, jitter(p[5], 0.04F), false);
            case MysteryMap.S_PLAY -> {
                int[] mats = {0xF7A8C4, 0x9FE0B8, 0xF7D774, 0x9CC8F0};
                quad(x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, mats[(x * 3 + z) & 3], false);
            }
            case MysteryMap.S_CAVE, MysteryMap.S_LCELLAR -> {
                // неровный камень: плиты разного оттенка
                for (int s = 0; s < 2; s++) {
                    float x0 = x + s * 0.5F;
                    quad(x0, y, z, x0 + 0.5F, y, z, x0 + 0.5F, y, z + 1, x0, y, z + 1, 0, 1, 0, jitter(((x + z + s) & 1) == 0 ? p[5] : p[6], 0.3F), false);
                }
            }
            case MysteryMap.S_LIGHT -> {
                int col = ((x + z) & 1) == 0 ? p[5] : p[6];
                quad(x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, jitter(col, 0.06F), false);
            }
            case MysteryMap.S_CELLAR, MysteryMap.S_STORE, MysteryMap.S_SECRET, MysteryMap.S_BOILER -> {
                quad(x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1, 0, 1, 0, jitter(((x * 5 + z * 3) & 1) == 0 ? p[5] : p[6], 0.18F), false);
            }
            default -> {
                // паркет: две доски на клетку разных оттенков
                for (int s = 0; s < 2; s++) {
                    float z0 = z + s * 0.5F;
                    int col = jitter(((x + s + z * 2) & 1) == 0 ? p[5] : p[6], 0.14F);
                    quad(x, y, z0, x + 1, y, z0, x + 1, y, z0 + 0.5F, x, y, z0 + 0.5F, 0, 1, 0, col, false);
                }
            }
        }
        // ковры и дорожки
        boolean runner = st == MysteryMap.S_GALLERY && x >= 22 && x <= 24
                || st == MysteryMap.S_HALL && (x >= 23 && x <= 24 && z >= 24 || z >= 19 && z <= 21 && x >= 19 && x <= 25);
        boolean rug = st == MysteryMap.S_LIVING && x >= 7 && x <= 11 && z >= 19 && z <= 22
                || st == MysteryMap.S_LIBRARY && x >= 35 && x <= 38 && z >= 6 && z <= 8
                || st == MysteryMap.S_MASTER && x >= 21 && x <= 25 && z >= 8 && z <= 10
                || st == MysteryMap.S_BED && x >= 9 && x <= 12 && (z >= 8 && z <= 10 || z >= 18 && z <= 21);
        if (runner || rug) {
            int rc = runner ? 0x8A1E2A : st == MysteryMap.S_BED ? 0xF0D8E8 : 0x6A2A4A;
            int border = runner ? 0xC8A048 : 0xE8C878;
            quad(x, y + 0.015F, z, x + 1, y + 0.015F, z, x + 1, y + 0.015F, z + 1, x, y + 0.015F, z + 1, 0, 1, 0, ((x + z) & 1) == 0 ? rc : shade(rc, 0.9F), false);
            if (((x * 3 + z) % 4) == 0) {
                quad(x + 0.4F, y + 0.03F, z + 0.4F, x + 0.6F, y + 0.03F, z + 0.4F, x + 0.6F, y + 0.03F, z + 0.6F, x + 0.4F, y + 0.03F, z + 0.6F, 0, 1, 0, border, false);
            }
        }
    }

    /** Стены вокруг клетки-стены: грани к соседним открытым клеткам. */
    private void walls(int l, int x, int z, boolean win) {
        float b0 = MysteryMap.base(l);
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            // на острове у верхних этажей снаружи — воздух: фасад второго этажа всё равно нужен
            boolean air = map.id != 0 && l >= 1 && MysteryMap.inside(nx, nz) && map.kind[MysteryMap.idx(l, nx, nz)] == MysteryMap.VOID
                    && map.outdoor[MysteryMap.idx(l, nx, nz)] && map.kind[MysteryMap.idx(l, x, z)] != MysteryMap.VOID;
            if (!open(l, nx, nz) && !air) {
                continue;
            }
            int nc = MysteryMap.idx(l, nx, nz);
            boolean out = map.outdoor[nc];
            int st = out ? MysteryMap.S_YARD : map.style[nc];
            int[] p = PAL[st];
            int rm = map.room[nc] >= 0 ? map.room[nc] : neighbourRoom(l, nx, nz);
            // грань на краю клетки, смотрит в сторону соседа
            float fx = d == 0 ? x + 1 : d == 1 ? x : 0;
            float fz = d == 2 ? z + 1 : d == 3 ? z : 0;
            float nxn = d == 0 ? 1 : d == 1 ? -1 : 0;
            float nzn = d == 2 ? 1 : d == 3 ? -1 : 0;
            begin(l, nx + 0.5F, nz + 0.5F, rm, out);
            float top = out && l == 1 ? 2 * MysteryMap.H : MysteryMap.CEIL;
            if (map.id != 0) {
                int wc = MysteryMap.idx(l, x, z);
                byte mat = map.wallMat[wc];
                boolean water = map.kind[nc] == MysteryMap.WATER;
                if (out) {
                    top = islandTop(l, x, z);
                    st = map.style[nc];
                    p = PAL[Math.max(0, Math.min(PAL.length - 1, st))];
                    if (mat == MysteryMap.M_TOWER) {
                        continue;   // снаружи маяк — круглая башня (рисуется отдельно)
                    }
                    if (mat == MysteryMap.M_ROCK) {
                        rockFace(d, x, z, fx, fz, b0, water ? -0.6F : -0.04F, top, nxn, nzn, 0x6E6672);
                        continue;
                    }
                    // доски домика; окна — со стеклом и рамой
                    if (win) {
                        planks(d, x, z, fx, fz, b0, -0.04F, 0.9F, nxn, nzn, wc);
                        planks(d, x, z, fx, fz, b0, 2.3F, top, nxn, nzn, wc);
                        windowFace(d, x, z, fx, fz, b0, nxn, nzn, true, l);
                    } else {
                        planks(d, x, z, fx, fz, b0, -0.04F, top, nxn, nzn, wc);
                    }
                    continue;
                }
                if (st == MysteryMap.S_CAVE || st == MysteryMap.S_LCELLAR) {
                    rockFace(d, x, z, fx, fz, b0, water ? -0.6F : -0.04F, MysteryMap.CEIL + 0.04F, nxn, nzn, st == MysteryMap.S_CAVE ? 0x5E565E : 0x6A6470);
                    if (win) {
                        windowFace(d, x, z, fx, fz, b0, nxn, nzn, false, l);
                    }
                    continue;
                }
                if (st == MysteryMap.S_TAVERN || st == MysteryMap.S_HUT || st == MysteryMap.S_BOATHOUSE || st == MysteryMap.S_LIGHT) {
                    // деревянная обшивка (у маяка — побелка с красной полосой)
                    if (st == MysteryMap.S_LIGHT) {
                        wallPart(d, x, z, fx, fz, b0, 0.0F, 0.9F, nxn, nzn, p[2], 0);
                        wallPart(d, x, z, fx, fz, b0, 0.9F, MysteryMap.CEIL, nxn, nzn, ((x + z) & 1) == 0 ? p[0] : p[1], 0);
                    } else {
                        for (int row = 0; row < 12; row++) {
                            float y0 = row * 0.25F;
                            wallPart(d, x, z, fx, fz, b0, y0, Math.min(MysteryMap.CEIL, y0 + 0.25F), nxn, nzn, ((row + x * 3 + z) % 3) == 0 ? p[1] : p[0], 0);
                        }
                        wallPart(d, x, z, fx, fz, b0, 0.0F, 0.18F, nxn, nzn, p[2], 0.02F);
                    }
                    wallPart(d, x, z, fx, fz, b0, 2.85F, 3.0F, nxn, nzn, p[3], 0.03F);
                    if (win) {
                        windowFace(d, x, z, fx, fz, b0, nxn, nzn, false, l);
                    }
                    continue;
                }
            }
            if (win) {
                wallPart(d, x, z, fx, fz, b0, 0.0F, 0.9F, nxn, nzn, out ? p[0] : p[2], 0);
                if (!out) {
                    wallPart(d, x, z, fx, fz, b0, 0.9F, 0.98F, nxn, nzn, p[3], 0.025F);
                }
                wallPart(d, x, z, fx, fz, b0, 2.3F, top, nxn, nzn, out ? p[1] : p[0], 0);
                windowFace(d, x, z, fx, fz, b0, nxn, nzn, out, l);
                if (out && l == 1) {
                    upperFacade(d, x, z, fx, fz, nxn, nzn, p);
                }
                continue;
            }
            if (out) {
                // кирпич: ряды разного оттенка
                for (int row = 0; row < 8; row++) {
                    float y0 = row * 0.8F;
                    if (y0 >= top) {
                        break;
                    }
                    wallPart(d, x, z, fx, fz, b0, y0, Math.min(top, y0 + 0.8F), nxn, nzn, ((row + x + z) & 1) == 0 ? p[0] : p[1], 0);
                }
                if (l == 1) {
                    upperFacade(d, x, z, fx, fz, nxn, nzn, p);
                }
                continue;
            }
            wallPart(d, x, z, fx, fz, b0, 0.0F, 0.9F, nxn, nzn, p[2], 0);
            wallPart(d, x, z, fx, fz, b0, 0.9F, 0.98F, nxn, nzn, p[3], 0.025F);
            boolean stripes = st != MysteryMap.S_LIBRARY && st != MysteryMap.S_CELLAR && st != MysteryMap.S_BOILER && st != MysteryMap.S_STORE;
            if (stripes) {
                wallHalf(d, x, z, fx, fz, b0, 0.98F, 2.85F, nxn, nzn, p[0], p[1]);
            } else {
                wallPart(d, x, z, fx, fz, b0, 0.98F, 2.85F, nxn, nzn, ((x + z) & 1) == 0 ? p[0] : p[1], 0);
            }
            wallPart(d, x, z, fx, fz, b0, 2.85F, 3.0F, nxn, nzn, p[3], 0.03F);
            // картины в жилых комнатах
            if (stripes && st != MysteryMap.S_KITCHEN && st != MysteryMap.S_BATH && st != MysteryMap.S_GREEN && ((x * 13 + z * 7 + d) % 5) == 0
                    && !map.locked[MysteryMap.idx(l, x, z)]) {
                painting(d, x, z, fx, fz, b0, nxn, nzn);
            }
        }
    }

    /** Высота наружной стены на острове: под утёсом и у двухэтажного дома — до следующего уровня, иначе до крыши. */
    private float islandTop(int l, int x, int z) {
        if (l + 1 < MysteryMap.LV) {
            byte up = map.kind[MysteryMap.idx(l + 1, x, z)];
            if (up == MysteryMap.WALL || up == MysteryMap.WINDOW || up == MysteryMap.GRASS || up == MysteryMap.FLOOR || up == MysteryMap.SOLID
                    || up == MysteryMap.TALL || up == MysteryMap.FENCE) {
                return MysteryMap.H + 0.02F;
            }
        }
        return MysteryMap.CEIL + 0.06F;
    }

    /** Скала: неровные каменные пласты разных оттенков и выступы. */
    private void rockFace(int d, int x, int z, float fx, float fz, float b0, float y0, float y1, float nx, float nz, int base) {
        int seed = x * 73 + z * 31 + d * 7;
        float y = y0;
        int row = 0;
        while (y < y1 - 0.01F) {
            float h = 0.35F + ((seed + row * 13) % 5) * 0.09F;
            float ya = y;
            float yb = Math.min(y1, y + h);
            float k = 0.82F + ((seed * 7 + row * 29) % 9) * 0.045F;
            wallPart(d, x, z, fx, fz, b0, ya, yb, nx, nz, jitter(shade(base, k), 0.08F), 0);
            // выступ камня
            if (((seed + row * 17) % 7) == 0 && yb - ya > 0.3F) {
                float a = 0.1F + ((seed + row) % 5) * 0.12F;
                frameBar(d, x, z, fx, fz, nx, nz, a, Math.min(0.95F, a + 0.35F), b0 + ya + 0.05F, b0 + yb - 0.05F, 0.08F + (row % 3) * 0.04F,
                        shade(base, k * 1.08F));
            }
            y = yb;
            row++;
        }
        // мох у подножия
        if (y0 > -0.1F && y0 < 0.1F) {
            wallPart(d, x, z, fx, fz, b0, y0, Math.min(y1, 0.12F), nx, nz, 0x3E5A38, 0.01F);
        }
    }

    /** Наружная обшивка домика: горизонтальные доски цвета крыши-соседа, белые наличники углов. */
    private void planks(int d, int x, int z, float fx, float fz, float b0, float y0, float y1, float nx, float nz, int wc) {
        int col = 0x9A7A5A;
        for (int[] bld : map.buildings) {
            if (x >= bld[0] && x <= bld[2] && z >= bld[1] && z <= bld[3]) {
                col = shade(bld[5], 1.45F);
            }
        }
        float y = y0;
        int row = 0;
        while (y < y1 - 0.01F) {
            float yb = Math.min(y1, (float) Math.floor(y / 0.3F + 1.001F) * 0.3F);
            if (yb - y < 0.02F) {
                yb = Math.min(y1, y + 0.3F);
            }
            wallPart(d, x, z, fx, fz, b0, y, yb, nx, nz, ((row + x + z) & 1) == 0 ? col : shade(col, 0.9F), 0);
            y = yb;
            row++;
        }
        if (y0 < 0.2F) {
            wallPart(d, x, z, fx, fz, b0, y0, Math.min(y1, 0.25F), nx, nz, 0x5A4A42, 0.015F);
        }
    }

    /** Вода: тёмная гладь чуть ниже берега, у берега — пена и песчаный откос. */
    private void water(int l, int x, int z) {
        float b0 = MysteryMap.base(l);
        float wy = b0 - 0.3F;
        int shore = 0;
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (MysteryMap.inside(nx, nz) && map.kind[MysteryMap.idx(l, nx, nz)] != MysteryMap.WATER && map.kind[MysteryMap.idx(l, nx, nz)] != MysteryMap.WALL) {
                shore++;
            }
        }
        int deep = l == 0 ? 0x16303E : 0x173048;
        int shallow = l == 0 ? 0x1E4858 : 0x245272;
        int col = jitter(shore > 0 ? shallow : deep, 0.08F);
        quad(x, wy, z, x + 1, wy, z, x + 1, wy, z + 1, x, wy, z + 1, 0, 1, 0, col, false);
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (!MysteryMap.inside(nx, nz)) {
                continue;
            }
            int n = MysteryMap.idx(l, nx, nz);
            byte nk = map.kind[n];
            if (nk == MysteryMap.WATER || nk == MysteryMap.WALL || nk == MysteryMap.VOID) {
                continue;
            }
            // откос берега (или борт причала) — смотрит в воду
            float fx = d == 0 ? x + 1 : d == 1 ? x : 0;
            float fz = d == 2 ? z + 1 : d == 3 ? z : 0;
            float nxn = d == 0 ? -1 : d == 1 ? 1 : 0;
            float nzn = d == 2 ? -1 : d == 3 ? 1 : 0;
            boolean pier = map.style[n] == MysteryMap.S_PIER;
            int bank = pier ? 0x4A3424 : map.style[n] == MysteryMap.S_SAND ? 0xB89E6E : 0x6A5A44;
            if (d <= 1) {
                quad(fx, wy - 0.1F, z, fx, wy - 0.1F, z + 1, fx, b0 + 0.01F, z + 1, fx, b0 + 0.01F, z, nxn, 0, 0, bank, false);
            } else {
                quad(x, wy - 0.1F, fz, x + 1, wy - 0.1F, fz, x + 1, b0 + 0.01F, fz, x, b0 + 0.01F, fz, 0, 0, nzn, bank, false);
            }
            // пена прибоя полоской у берега
            float a = 0.18F;
            float fy = wy + 0.01F;
            int foam = 0x8AB0C8;
            switch (d) {
                case 0 -> quad(x + 1 - a, fy, z, x + 1, fy, z, x + 1, fy, z + 1, x + 1 - a, fy, z + 1, 0, 1, 0, foam, false);
                case 1 -> quad(x, fy, z, x + a, fy, z, x + a, fy, z + 1, x, fy, z + 1, 0, 1, 0, foam, false);
                case 2 -> quad(x, fy, z + 1 - a, x + 1, fy, z + 1 - a, x + 1, fy, z + 1, x, fy, z + 1, 0, 1, 0, foam, false);
                default -> quad(x, fy, z, x + 1, fy, z, x + 1, fy, z + a, x, fy, z + a, 0, 1, 0, foam, false);
            }
            if (pier) {
                // сваи причала
                float px = d <= 1 ? fx + nxn * -0.1F : x + 0.45F;
                float pz = d <= 1 ? z + 0.45F : fz + nzn * -0.1F;
                box(px - 0.09F, wy - 0.1F, pz - 0.09F, px + 0.09F, b0 + 0.02F, pz + 0.09F, 0x3A2A1E);
            }
        }
    }

    /** Земля острова: трава, песок (мокрый в полосе прилива), доски причала, мощёные дорожки; ракушки и цветы. */
    private void islandGround(int l, int x, int z, int st, int[] p, float b0, byte k) {
        int c = MysteryMap.idx(l, x, z);
        if (st == MysteryMap.S_PIER) {
            for (int s = 0; s < 3; s++) {
                float x0 = x + s / 3.0F;
                int col = jitter(((x * 3 + s + z) & 1) == 0 ? p[5] : p[6], 0.12F);
                quad(x0 + 0.01F, b0, z, x0 + 1 / 3.0F - 0.01F, b0, z, x0 + 1 / 3.0F - 0.01F, b0, z + 1, x0 + 0.01F, b0, z + 1, 0, 1, 0, col, false);
                quad(x0, b0 - 0.02F, z, x0 + 1 / 3.0F, b0 - 0.02F, z, x0 + 1 / 3.0F, b0 - 0.02F, z + 1, x0, b0 - 0.02F, z + 1, 0, 1, 0, 0x2A1E16, false);
            }
            return;
        }
        int col;
        if (map.path[c]) {
            col = jitter(((x * 5 + z * 3) & 3) == 0 ? 0x8A8290 : ((x + z) & 1) == 0 ? 0x9A929E : 0x8E8694, 0.1F);
        } else {
            col = jitter(((x * 7 + z * 3) & 1) == 0 ? p[5] : p[6], st == MysteryMap.S_SAND ? 0.1F : 0.22F);
            if (map.tide[c]) {
                col = shade(col, 0.82F);
            }
        }
        quad(x, b0, z, x + 1, b0, z, x + 1, b0, z + 1, x, b0, z + 1, 0, 1, 0, col, false);
        if (map.path[c] && ((x + z) & 1) == 0) {
            // булыжники
            quad(x + 0.15F, b0 + 0.012F, z + 0.15F, x + 0.5F, b0 + 0.012F, z + 0.15F, x + 0.5F, b0 + 0.012F, z + 0.45F, x + 0.15F, b0 + 0.012F, z + 0.45F,
                    0, 1, 0, shade(col, 1.12F), false);
        }
        if (map.furn[c] != MysteryMap.F_NONE || map.path[c]) {
            return;
        }
        float r = rnd.nextFloat();
        float fx = x + 0.2F + rnd.nextFloat() * 0.6F;
        float fz = z + 0.2F + rnd.nextFloat() * 0.6F;
        if (st == MysteryMap.S_SAND) {
            if (r < 0.1F) {
                // ракушка или морская звезда (плоская)
                int sc = rnd.nextFloat() < 0.5F ? 0xF0D8D0 : 0xE89070;
                float yy = b0 + 0.01F;
                quad(fx - 0.06F, yy, fz - 0.04F, fx + 0.06F, yy, fz - 0.04F, fx + 0.06F, yy, fz + 0.04F, fx - 0.06F, yy, fz + 0.04F, 0, 1, 0, sc, false);
            }
        } else if (r < 0.1F) {
            // кустик травы или цветок: два перекрещённых листка
            int fc = rnd.nextFloat() < 0.35F ? (rnd.nextBoolean() ? 0xF0D060 : rnd.nextBoolean() ? 0xE8A0C8 : 0xF0F0F0) : 0x5A9A4A;
            float h = 0.14F + rnd.nextFloat() * 0.12F;
            quad(fx - 0.07F, b0, fz, fx + 0.07F, b0, fz, fx + 0.07F, b0 + h, fz, fx - 0.07F, b0 + h, fz, 0, 0, 1, fc, false);
            quad(fx - 0.07F, b0, fz, fx + 0.07F, b0, fz, fx + 0.07F, b0 + h, fz, fx - 0.07F, b0 + h, fz, 0, 0, -1, fc, false);
        }
    }

    /** Полоса стены по высоте y0..y1 на грани (на всю ширину клетки), out — вынос от стены (бордюры). */
    private void wallPart(int d, int x, int z, float fx, float fz, float b0, float y0, float y1, float nx, float nz, int col, float out) {
        // заходим чуть под пол и за потолок: на стыках не остаётся щелей
        if (y0 <= 0.001F) {
            y0 = -0.04F;
        }
        if (Math.abs(y1 - MysteryMap.CEIL) < 0.001F) {
            y1 = MysteryMap.CEIL + 0.04F;
        }
        if (d <= 1) {
            float px = fx + nx * out;
            quad(px, b0 + y0, z, px, b0 + y0, z + 1, px, b0 + y1, z + 1, px, b0 + y1, z, nx, 0, 0, col, false);
            if (out > 0) {
                // торцы выступа (карниз, плинтус): иначе сквозь щель в 3 см видно пустоту за стеной
                float lo = Math.min(fx, px);
                float hi = Math.max(fx, px);
                quad(lo, b0 + y1, z, hi, b0 + y1, z, hi, b0 + y1, z + 1, lo, b0 + y1, z + 1, 0, 1, 0, shade(col, 1.08F), false);
                quad(lo, b0 + y0, z, hi, b0 + y0, z, hi, b0 + y0, z + 1, lo, b0 + y0, z + 1, 0, -1, 0, shade(col, 0.8F), false);
            }
        } else {
            float pz = fz + nz * out;
            quad(x, b0 + y0, pz, x + 1, b0 + y0, pz, x + 1, b0 + y1, pz, x, b0 + y1, pz, 0, 0, nz, col, false);
            if (out > 0) {
                float lo = Math.min(fz, pz);
                float hi = Math.max(fz, pz);
                quad(x, b0 + y1, lo, x + 1, b0 + y1, lo, x + 1, b0 + y1, hi, x, b0 + y1, hi, 0, 1, 0, shade(col, 1.08F), false);
                quad(x, b0 + y0, lo, x + 1, b0 + y0, lo, x + 1, b0 + y0, hi, x, b0 + y0, hi, 0, -1, 0, shade(col, 0.8F), false);
            }
        }
    }

    /** Обои: две вертикальные полосы на клетку, по высоте в два яруса (для света). */
    private void wallHalf(int d, int x, int z, float fx, float fz, float b0, float y0, float y1, float nx, float nz, int a, int b) {
        for (int s = 0; s < 2; s++) {
            int col = s == 0 ? a : b;
            for (int h = 0; h < 1; h++) {
                float ya = y0;
                float yb = y1;
                if (d <= 1) {
                    quad(fx, b0 + ya, z + s * 0.5F, fx, b0 + ya, z + s * 0.5F + 0.5F, fx, b0 + yb, z + s * 0.5F + 0.5F, fx, b0 + yb, z + s * 0.5F, nx, 0, 0, col, false);
                } else {
                    quad(x + s * 0.5F, b0 + ya, fz, x + s * 0.5F + 0.5F, b0 + ya, fz, x + s * 0.5F + 0.5F, b0 + yb, fz, x + s * 0.5F, b0 + yb, fz, 0, 0, nz, col, false);
                }
            }
        }
    }

    /**
     * Окно в плоскости стены: стекло (изнутри — ночное, тёмно-синее с бликом, снаружи — тёплый свет или темнота),
     * рама с подоконником и переплётом. Без сквозной «норы» в толще стены.
     */
    private void windowFace(int d, int x, int z, float fx, float fz, float b0, float nx, float nz, boolean out, int l) {
        int frame = out ? 0xE8E0D8 : 0x5A3A28;
        boolean litWin = out && ((x * 7 + z * 5 + l) % 3) != 0;
        int glassLo = out ? (litWin ? 0xF2C878 : 0x262640) : 0x161C38;
        int glassHi = out ? (litWin ? 0xFFDC96 : 0x30304C) : 0x243058;
        float y0 = b0 + 0.9F;
        float y1 = b0 + 2.3F;
        float ym = b0 + 1.6F;
        // стекло чуть утоплено, рама выступает
        float g = 0.004F;
        pane(d, x, z, fx, fz, nx, nz, g, y0, ym, 0.0F, 1.0F, glassLo);
        pane(d, x, z, fx, fz, nx, nz, g, ym, y1, 0.0F, 1.0F, glassHi);
        if (!out) {
            // блик луны по диагонали
            pane(d, x, z, fx, fz, nx, nz, g + 0.002F, ym + 0.15F, ym + 0.45F, 0.2F, 0.32F, 0x3C4A7A);
            pane(d, x, z, fx, fz, nx, nz, g + 0.002F, ym - 0.35F, ym - 0.05F, 0.62F, 0.7F, 0x34406C);
        }
        float t = 0.06F;
        frameBar(d, x, z, fx, fz, nx, nz, 0.0F, 0.06F, y0, y1, t, frame);
        frameBar(d, x, z, fx, fz, nx, nz, 0.94F, 1.0F, y0, y1, t, frame);
        frameBar(d, x, z, fx, fz, nx, nz, 0.0F, 1.0F, y1 - 0.07F, y1, t, frame);
        frameBar(d, x, z, fx, fz, nx, nz, -0.04F, 1.04F, y0 - 0.04F, y0 + 0.04F, 0.12F, shade(frame, 1.1F));
        frameBar(d, x, z, fx, fz, nx, nz, 0.475F, 0.525F, y0, y1, 0.04F, frame);
        frameBar(d, x, z, fx, fz, nx, nz, 0.0F, 1.0F, ym - 0.025F, ym + 0.025F, 0.04F, frame);
    }

    /** Плоский кусок в плоскости грани: вдоль стены от a до b (доли клетки), по высоте y0..y1. */
    private void pane(int d, int x, int z, float fx, float fz, float nx, float nz, float off, float y0, float y1, float a, float b, int col) {
        if (d <= 1) {
            float px = fx + nx * off;
            quad(px, y0, z + a, px, y0, z + b, px, y1, z + b, px, y1, z + a, nx, 0, 0, col, true);
        } else {
            float pz = fz + nz * off;
            quad(x + a, y0, pz, x + b, y0, pz, x + b, y1, pz, x + a, y1, pz, 0, 0, nz, col, true);
        }
    }

    /** Брусок рамы, выступающий из стены на depth. */
    private void frameBar(int d, int x, int z, float fx, float fz, float nx, float nz, float a, float b, float y0, float y1, float depth, int col) {
        if (d <= 1) {
            float p0 = fx;
            float p1 = fx + nx * depth;
            box(Math.min(p0, p1), y0, z + a, Math.max(p0, p1), y1, z + b, col);
        } else {
            float p0 = fz;
            float p1 = fz + nz * depth;
            box(x + a, y0, Math.min(p0, p1), x + b, y1, Math.max(p0, p1), col);
        }
    }

    /** Верх фасада (второй этаж снаружи) над стеной первого этажа: кирпич, светящиеся окна, карниз. */
    private void upperFacade(int d, int x, int z, float fx, float fz, float nx, float nz, int[] p) {
        int up = MysteryMap.idx(2, x, z);
        boolean win = map.kind[up] == MysteryMap.WINDOW;
        float b = MysteryMap.H;
        if (win) {
            boolean litWin = ((x * 7 + z * 5) % 3) != 0;
            int glass = litWin ? 0xFFD890 : 0x2A2A44;
            if (d <= 1) {
                float px = fx + nx * 0.02F;
                quad(px, b + 0.9F, z + 0.15F, px, b + 0.9F, z + 0.85F, px, b + 2.3F, z + 0.85F, px, b + 2.3F, z + 0.15F, nx, 0, 0, glass, litWin);
            } else {
                float pz = fz + nz * 0.02F;
                quad(x + 0.15F, b + 0.9F, pz, x + 0.85F, b + 0.9F, pz, x + 0.85F, b + 2.3F, pz, x + 0.15F, b + 2.3F, pz, 0, 0, nz, glass, litWin);
            }
        }
        // межэтажный пояс и карниз
        wallPart(d, x, z, fx, fz, 0, MysteryMap.H - 0.12F, MysteryMap.H + 0.05F, nx, nz, p[3], 0.06F);
        wallPart(d, x, z, fx, fz, 0, 2 * MysteryMap.H - 0.15F, 2 * MysteryMap.H, nx, nz, p[3], 0.1F);
    }

    private void painting(int d, int x, int z, float fx, float fz, float b0, float nx, float nz) {
        int[] canvas = {0x4A6A8A, 0x8A5A3A, 0x6A8A4A, 0x3A2E48, 0xA86A4A, 0x5A4A7A};
        int frame = 0xC8A048;
        int art = canvas[(x * 3 + z) % canvas.length];
        float o = 0.03F;
        if (d <= 1) {
            float px = fx + nx * o;
            box(px - nx * 0.02F, b0 + 1.35F, z + 0.18F, px + nx * 0.02F, b0 + 2.25F, z + 0.82F, frame);
            float pi = fx + nx * (o + 0.035F);
            quad(pi, b0 + 1.45F, z + 0.28F, pi, b0 + 1.45F, z + 0.72F, pi, b0 + 2.15F, z + 0.72F, pi, b0 + 2.15F, z + 0.28F, nx, 0, 0, art, false);
            quad(pi + nx * 0.012F, b0 + 1.7F, z + 0.42F, pi + nx * 0.012F, b0 + 1.7F, z + 0.58F, pi + nx * 0.012F, b0 + 1.95F, z + 0.58F,
                    pi + nx * 0.012F, b0 + 1.95F, z + 0.42F, nx, 0, 0, 0xE8D8B8, false);
        } else {
            float pz = fz + nz * o;
            box(x + 0.18F, b0 + 1.35F, pz - nz * 0.02F, x + 0.82F, b0 + 2.25F, pz + nz * 0.02F, frame);
            float pi = fz + nz * (o + 0.035F);
            quad(x + 0.28F, b0 + 1.45F, pi, x + 0.72F, b0 + 1.45F, pi, x + 0.72F, b0 + 2.15F, pi, x + 0.28F, b0 + 2.15F, pi, 0, 0, nz, art, false);
            quad(x + 0.42F, b0 + 1.7F, pi + nz * 0.012F, x + 0.58F, b0 + 1.7F, pi + nz * 0.012F, x + 0.58F, b0 + 1.95F, pi + nz * 0.012F,
                    x + 0.42F, b0 + 1.95F, pi + nz * 0.012F, 0, 0, nz, 0xE8D8B8, false);
        }
    }

    /** Запертые двери на улицу: дубовая дверь с наличником, ручкой и тяжёлым засовом (изнутри дома). */
    private void lockedDoors() {
        for (int c = 0; c < map.locked.length; c++) {
            if (!map.locked[c]) {
                continue;
            }
            int l = MysteryMap.lvlOf(c);
            int x = MysteryMap.xOf(c);
            int z = MysteryMap.zOf(c);
            for (int d = 0; d < 4; d++) {
                int dx = d == 0 ? 1 : d == 1 ? -1 : 0;
                int dz = d == 2 ? 1 : d == 3 ? -1 : 0;
                int nx = x + dx;
                int nz = z + dz;
                if (!MysteryMap.inside(nx, nz)) {
                    continue;
                }
                int n = MysteryMap.idx(l, nx, nz);
                if (map.outdoor[n] || map.kind[n] != MysteryMap.FLOOR) {
                    continue;
                }
                float b0 = MysteryMap.base(l);
                begin(l, nx + 0.5F, nz + 0.5F, map.room[n], false);
                // соседняя запертая клетка — общая двустворчатая дверь без щели посередине
                boolean prevL = dz != 0 ? map.locked[MysteryMap.idx(l, x - 1, z)] : map.locked[MysteryMap.idx(l, x, z - 1)];
                boolean nextL = dz != 0 ? map.locked[MysteryMap.idx(l, x + 1, z)] : map.locked[MysteryMap.idx(l, x, z + 1)];
                float a0 = prevL ? 0.0F : 0.12F;
                float a1 = nextL ? 1.0F : 0.88F;
                int wood = 0x6A3E26;
                int dark = 0x4A2A1A;
                int trim = 0x5A3A28;
                int metal = 0xC8A048;
                // плоскость стены со стороны комнаты
                float face = dz == -1 || dx == -1 ? 0 : 1;
                float s = dz != 0 ? -dz : -dx;   // от стены в комнату: -1 или +1 по оси нормали
                float w0 = (dz != 0 ? z : x) + face;
                // (u, y, depth) -> мир
                float[][] parts = {
                        {a0 - 0.06F, 0, a1 + 0.06F, 2.38F, 0.0F, 0.03F, trim},
                        {a0, 0, a1, 2.28F, 0.03F, 0.06F, wood},
                        {a0 + 0.06F, 1.25F, a1 - 0.06F, 2.15F, 0.06F, 0.075F, dark},
                        {a0 + 0.06F, 0.12F, a1 - 0.06F, 1.1F, 0.06F, 0.075F, dark},
                        {a0, 1.02F, a1, 1.16F, 0.06F, 0.11F, 0x3A3A44},
                        {a0 + (nextL ? 0.8F : 0.62F), 1.0F, a0 + (nextL ? 0.88F : 0.7F), 1.18F, 0.11F, 0.15F, metal}};
                for (float[] q : parts) {
                    float u0 = q[0];
                    float u1 = q[2];
                    float d0 = w0 - s * q[4];
                    float d1 = w0 - s * q[5];
                    if (dz != 0) {
                        box(x + u0, b0 + q[1], Math.min(d0, d1), x + u1, b0 + q[3], Math.max(d0, d1), (int) q[6]);
                    } else {
                        box(Math.min(d0, d1), b0 + q[1], z + u0, Math.max(d0, d1), b0 + q[3], z + u1, (int) q[6]);
                    }
                }
            }
        }
    }

    /** Дверной проём: перемычка сверху и наличники. */
    private void doorway(int l, int x, int z, int st, int[] p) {
        float b0 = MysteryMap.base(l);
        boolean alongX = !open(l, x - 1, z) || !open(l, x + 1, z);
        int trim = 0x5A3A28;
        // у двери маяка наружная стена — сама башня: перемычку чуть утопить, чтобы не спорила с ней (мерцание)
        boolean towerDoor = map.id != 0 && (map.wallMat[MysteryMap.idx(l, Math.max(0, x - 1), z)] == MysteryMap.M_TOWER
                || map.wallMat[MysteryMap.idx(l, Math.min(MysteryMap.W - 1, x + 1), z)] == MysteryMap.M_TOWER);
        float inset = towerDoor ? 0.06F : 0;
        if (alongX) {
            // стена идёт вдоль x: проход по z
            box(x, b0 + 2.3F, z + inset, x + 1, b0 + MysteryMap.CEIL, z + 1 - inset, map.id != 0 ? 0x7A5A3E : p[2]);
            box(x, b0 + 2.2F, z - 0.03F, x + 1, b0 + 2.32F, z + 1.03F, trim);
            for (int s = 0; s < 2; s++) {
                if (!open(l, x + (s == 0 ? -1 : 1), z)) {
                    float xx = s == 0 ? x : x + 1;
                    box(xx - (s == 0 ? 0 : 0.08F), b0, z - 0.03F, xx + (s == 0 ? 0.08F : 0), b0 + 2.3F, z + 1.03F, trim);
                }
            }
        } else {
            box(x, b0 + 2.3F, z, x + 1, b0 + MysteryMap.CEIL, z + 1, map.id != 0 ? 0x7A5A3E : p[2]);
            box(x - 0.03F, b0 + 2.2F, z, x + 1.03F, b0 + 2.32F, z + 1, trim);
            for (int s = 0; s < 2; s++) {
                if (!open(l, x, z + (s == 0 ? -1 : 1))) {
                    float zz = s == 0 ? z : z + 1;
                    box(x - 0.03F, b0, zz - (s == 0 ? 0 : 0.08F), x + 1.03F, b0 + 2.3F, zz + (s == 0 ? 0.08F : 0), trim);
                }
            }
        }
        // входная дверь: фасад над проёмом (иначе снаружи над дверью дыра до крыши)
        if (map.id != 0) {
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (!MysteryMap.inside(nx, nz) || !map.outdoor[MysteryMap.idx(l, nx, nz)] || !open(l, nx, nz)) {
                    continue;
                }
                float fx = d == 0 ? x + 1 : d == 1 ? x : 0;
                float fz = d == 2 ? z + 1 : d == 3 ? z : 0;
                float nxn = d == 0 ? 1 : d == 1 ? -1 : 0;
                float nzn = d == 2 ? 1 : d == 3 ? -1 : 0;
                begin(l, nx + 0.5F, nz + 0.5F, map.room[MysteryMap.idx(l, nx, nz)], true);
                float top = islandTop(l, x, z);
                // над перемычкой двери — стена до верха (скала у тоннеля, доски у домов)
                int side = MysteryMap.idx(l, x + (d <= 1 ? 0 : 1), z + (d <= 1 ? 1 : 0));
                if (top > MysteryMap.CEIL + 0.01F) {
                    if (map.wallMat[side] == MysteryMap.M_ROCK || map.wallMat[MysteryMap.idx(l, x, z)] == MysteryMap.M_ROCK) {
                        rockFace(d, x, z, fx, fz, b0, MysteryMap.CEIL - 0.02F, top, nxn, nzn, 0x6E6672);
                    } else if (map.wallMat[MysteryMap.idx(l, x, z)] != MysteryMap.M_TOWER) {
                        planks(d, x, z, fx, fz, b0, MysteryMap.CEIL - 0.02F, top, nxn, nzn, MysteryMap.idx(l, x, z));
                    }
                }
                // фонарь над дверью — один на проём из двух клеток
                int prevDoor = d <= 1 ? MysteryMap.idx(l, x, Math.max(0, z - 1)) : MysteryMap.idx(l, Math.max(0, x - 1), z);
                if (map.door[prevDoor] || map.wallMat[side] == MysteryMap.M_TOWER || map.wallMat[MysteryMap.idx(l, x, z)] == MysteryMap.M_TOWER
                        || map.wallMat[prevDoor] == MysteryMap.M_TOWER) {
                    continue;   // у круглой башни маяка стена не в плоскости клетки — фонарь утонул бы в ней
                }
                float lx = d <= 1 ? fx + nxn * 0.12F : x + 0.5F;
                float lz = d <= 1 ? z + 0.5F : fz + nzn * 0.12F;
                box(lx - 0.13F, b0 + 2.38F, lz - 0.13F, lx + 0.13F, b0 + 2.44F, lz + 0.13F, 0x2A2A32);
                glowBox(lx - 0.09F, b0 + 2.44F, lz - 0.09F, lx + 0.09F, b0 + 2.68F, lz + 0.09F, 0xFFD070);
            }
            return;
        }
        if (l == 1) {
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (!MysteryMap.inside(nx, nz) || !map.outdoor[MysteryMap.idx(1, nx, nz)]) {
                    continue;
                }
                float fx = d == 0 ? x + 1 : d == 1 ? x : 0;
                float fz = d == 2 ? z + 1 : d == 3 ? z : 0;
                float nxn = d == 0 ? 1 : d == 1 ? -1 : 0;
                float nzn = d == 2 ? 1 : d == 3 ? -1 : 0;
                int[] yard = PAL[MysteryMap.S_YARD];
                begin(1, nx + 0.5F, nz + 0.5F, map.rooms.size(), true);
                for (int row = 3; row < 8; row++) {
                    float y0 = row * 0.8F;
                    wallPart(d, x, z, fx, fz, 0, Math.max(2.3F, y0), Math.min(2 * MysteryMap.H, y0 + 0.8F), nxn, nzn, ((row + x + z) & 1) == 0 ? yard[0] : yard[1], 0);
                }
                upperFacade(d, x, z, fx, fz, nxn, nzn, yard);
            }
        }
        if (map.outdoor[MysteryMap.idx(l, x, Math.min(MysteryMap.D - 1, z + 1))] && l == 1) {
            // над входной дверью — фонарь
            begin(l, x + 0.5F, z + 1.2F, map.room[MysteryMap.idx(1, x, Math.min(MysteryMap.D - 1, z + 1))], true);
            glowBox(x + 0.4F, 2.45F, z + 1.05F, x + 0.6F, 2.7F, z + 1.2F, 0xFFD070);
        }
    }

    // ------------------------------------------------------------------ лестницы и перила
    private void stairCell(int l, int x, int z) {
        int c = MysteryMap.idx(l, x, z);
        MysteryMap.Stair s = map.stairs.get(map.stairId[c]);
        float b0 = MysteryMap.base(l);
        boolean stone = map.id != 0 && (map.outdoor[c] || map.style[c] == MysteryMap.S_CAVE || map.style[c] == MysteryMap.S_LCELLAR);
        int wood = stone ? 0x7A747E : 0x6A4430;
        int carpet = stone ? 0x86808A : 0x8A1E2A;
        for (int h = 0; h < 2; h++) {
            // ступень: проступь на высоте конца ступени
            float z0 = z + h * 0.5F;
            float z1 = z0 + 0.5F;
            float tStart = ((s.dir > 0 ? z0 : z1) - s.zEdge) * s.dir / s.len;
            float tEnd = ((s.dir > 0 ? z1 : z0) - s.zEdge) * s.dir / s.len;
            float y = b0 + Math.max(0, Math.min(1, tEnd)) * MysteryMap.H;
            float yPrev = b0 + Math.max(0, Math.min(1, tStart)) * MysteryMap.H;
            int col = (x == s.x0 || x == s.x1) && s.x0 != s.x1 ? carpet : wood;
            quad(x, y, z0, x + 1, y, z0, x + 1, y, z1, x, y, z1, 0, 1, 0, col, false);
            // подступёнок (вертикаль) со стороны спуска
            float rz = s.dir > 0 ? z0 : z1;
            quad(x, yPrev, rz, x + 1, yPrev, rz, x + 1, y, rz, x, y, rz, 0, 0, -s.dir, shade(wood, 0.85F), false);
            // бок лестницы: у стены — просто торец, на открытой стороне — сплошная деревянная стенка с поручнем
            for (int sd = 0; sd < 2; sd++) {
                int ox = sd == 0 ? x - 1 : x + 1;
                if (!MysteryMap.inside(ox, z)) {
                    continue;
                }
                byte nk = map.kind[MysteryMap.idx(l, ox, z)];
                if (nk == MysteryMap.STAIR) {
                    continue;
                }
                float xx = sd == 0 ? x : x + 1;
                float out = sd == 0 ? -1 : 1;
                if (nk == MysteryMap.WALL || nk == MysteryMap.WINDOW) {
                    quad(xx, b0, z0, xx, b0, z1, xx, y, z1, xx, y, z0, out, 0, 0, shade(wood, 0.7F), false);
                    continue;
                }
                float top = MysteryMap.base(l + 1);
                float ya = Math.min(top, b0 + Math.max(0, Math.min(1, (z0 - s.zEdge) * s.dir / (float) s.len)) * MysteryMap.H + 0.9F);
                float yb = Math.min(top, b0 + Math.max(0, Math.min(1, (z1 - s.zEdge) * s.dir / (float) s.len)) * MysteryMap.H + 0.9F);
                float xi = xx - out * 0.1F;
                int panel = stone ? 0x6A6470 : 0x5A3A28;
                // наружная сторона (от пола до верха стенки)
                quad(xx, b0, z0, xx, b0, z1, xx, yb, z1, xx, ya, z0, out, 0, 0, shade(panel, 0.85F), false);
                // внутренняя сторона (над ступенью)
                quad(xi, y, z0, xi, y, z1, xi, yb, z1, xi, ya, z0, -out, 0, 0, panel, false);
                // поручень сверху
                quad(Math.min(xx, xi), ya, z0, Math.max(xx, xi), ya, z0, Math.max(xx, xi), yb, z1, Math.min(xx, xi), yb, z1, 0, 1, 0, 0x7A5038, false);
                // торцы стенки на концах марша
                for (int e = 0; e < 2; e++) {
                    float ze = e == 0 ? z0 : z1;
                    float ye = e == 0 ? ya : yb;
                    int nzc = e == 0 ? z - 1 : z + 1;
                    boolean end = h == e && (!MysteryMap.inside(x, nzc) || map.kind[MysteryMap.idx(l, x, nzc)] != MysteryMap.STAIR);
                    if (end) {
                        quad(Math.min(xx, xi), b0, ze, Math.max(xx, xi), b0, ze, Math.max(xx, xi), ye, ze, Math.min(xx, xi), ye, ze, 0, 0, e == 0 ? -1 : 1,
                                shade(panel, 0.9F), false);
                    }
                }
            }
        }
        // верхний конец марша: если за ним на этом этаже пол (под перекрытием), закрыть пространство под лестницей стенкой
        int nzTop = z + s.dir;
        if (MysteryMap.inside(x, nzTop) && map.kind[MysteryMap.idx(l, x, nzTop)] != MysteryMap.STAIR) {
            byte nk = map.kind[MysteryMap.idx(l, x, nzTop)];
            if (nk != MysteryMap.WALL && nk != MysteryMap.WINDOW) {
                float ze = s.dir > 0 ? z + 1 : z;
                float yTop = MysteryMap.base(l + 1);
                quad(x, b0, ze, x + 1, b0, ze, x + 1, yTop, ze, x, yTop, ze, 0, 0, s.dir, shade(wood, 0.6F), false);
            }
        }
    }


    /** Перила вокруг проёма лестницы на верхнем этаже. */
    private void railings(int l, int x, int z) {
        int c = MysteryMap.idx(l, x, z);
        MysteryMap.Stair s = map.stairs.get(map.stairId[c]);
        float b0 = MysteryMap.base(l);
        int topZ = s.dir > 0 ? s.zEdge + s.len - 1 : s.zEdge - s.len;
        begin(l, x + 0.5F, z + 0.5F, neighbourRoom(l, x, z), false);
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (!MysteryMap.inside(nx, nz)) {
                continue;
            }
            byte nk = map.kind[MysteryMap.idx(l, nx, nz)];
            boolean neighbourHole = nk == MysteryMap.VOID && map.stairId[MysteryMap.idx(l, nx, nz)] >= 0;
            if (neighbourHole || nk == MysteryMap.WALL || nk == MysteryMap.WINDOW || nk == MysteryMap.VOID || nk == MysteryMap.WATER
                    || nk == MysteryMap.SOLID && map.id != 0) {
                continue;   // перила только со стороны пола (не в воздухе над обрывом и не поверх каменной стенки)
            }
            // выход с лестницы наверху — без перил
            if (z == topZ && nz == topZ + s.dir && nx == x) {
                continue;
            }
            float ex = d == 0 ? x + 0.95F : d == 1 ? x + 0.05F : x;
            float ez = d == 2 ? z + 0.95F : d == 3 ? z + 0.05F : z;
            if (d <= 1) {
                box(ex - 0.06F, b0 + 0.9F, z, ex + 0.06F, b0 + 1.0F, z + 1, 0x5A3A28);
                for (int k = 0; k < 4; k++) {
                    box(ex - 0.03F, b0, z + 0.12F + k * 0.25F, ex + 0.03F, b0 + 0.9F, z + 0.17F + k * 0.25F, 0xE8E0D0);
                }
            } else {
                box(x, b0 + 0.9F, ez - 0.06F, x + 1, b0 + 1.0F, ez + 0.06F, 0x5A3A28);
                for (int k = 0; k < 4; k++) {
                    box(x + 0.12F + k * 0.25F, b0, ez - 0.03F, x + 0.17F + k * 0.25F, b0 + 0.9F, ez + 0.03F, 0xE8E0D0);
                }
            }
            // торец перекрытия
            float y0 = b0 - 0.2F;
            if (d <= 1) {
                quad(x + (d == 0 ? 1 : 0), y0, z, x + (d == 0 ? 1 : 0), y0, z + 1, x + (d == 0 ? 1 : 0), b0, z + 1, x + (d == 0 ? 1 : 0), b0, z, d == 0 ? -1 : 1, 0, 0, 0xD8CCB8, false);
            } else {
                quad(x, y0, z + (d == 2 ? 1 : 0), x + 1, y0, z + (d == 2 ? 1 : 0), x + 1, b0, z + (d == 2 ? 1 : 0), x, b0, z + (d == 2 ? 1 : 0), 0, 0, d == 2 ? -1 : 1, 0xD8CCB8, false);
            }
        }
    }

    // ------------------------------------------------------------------ мебель
    private int rx0;
    private int rz0;
    private int rx1;
    private int rz1;
    private int rr;
    private int furnNow;
    private int furnCell;
    private float fb;

    /** Коробка в местной системе предмета: u — вдоль стены, v — от стены вперёд. */
    /** Коробки мебели (мир, для проверок столкновений): x0, y0, z0, x1, y1, z1, уровень. */
    final java.util.List<float[]> furnBoxes = new java.util.ArrayList<>();

    private void lb(float u0, float y0, float v0, float u1, float y1, float v1, int col) {
        float[] a = local(u0, v0);
        float ax = a[0];
        float az = a[1];
        float[] b = local(u1, v1);
        box(ax, fb + y0, az, b[0], fb + y1, b[1], col);
        furnBoxes.add(new float[]{Math.min(ax, b[0]), fb + Math.min(y0, y1), Math.min(az, b[1]), Math.max(ax, b[0]), fb + Math.max(y0, y1),
                Math.max(az, b[1]), curLvl, furnNow});
    }

    private void lg(float u0, float y0, float v0, float u1, float y1, float v1, int col) {
        float[] a = local(u0, v0);
        float ax = a[0];
        float az = a[1];
        float[] b = local(u1, v1);
        glowBox(ax, fb + y0, az, b[0], fb + y1, b[1], col);
    }

    private float[] local(float u, float v) {
        float[] o = new float[2];
        switch (rr) {
            case 1 -> {
                o[0] = rx0 + v;
                o[1] = rz1 + 1 - u;
            }
            case 2 -> {
                o[0] = rx1 + 1 - u;
                o[1] = rz1 + 1 - v;
            }
            case 3 -> {
                o[0] = rx1 + 1 - v;
                o[1] = rz0 + u;
            }
            default -> {
                o[0] = rx0 + u;
                o[1] = rz0 + v;
            }
        }
        return o;
    }

    /** Ширина вдоль стены (U) и глубина (V) прямоугольника предмета. */
    private float lu() {
        return rr % 2 == 0 ? rx1 + 1 - rx0 : rz1 + 1 - rz0;
    }

    private float lv() {
        return rr % 2 == 0 ? rz1 + 1 - rz0 : rx1 + 1 - rx0;
    }

    private void furniture() {
        boolean[] done = new boolean[map.furn.length];
        for (int l = 0; l < MysteryMap.LV; l++) {
            for (int z = 0; z < MysteryMap.D; z++) {
                for (int x = 0; x < MysteryMap.W; x++) {
                    int c = MysteryMap.idx(l, x, z);
                    int f = map.furn[c];
                    if (f == MysteryMap.F_NONE || done[c]) {
                        continue;
                    }
                    // прямоугольник одинаковой мебели
                    int x1 = x;
                    while (x1 + 1 < MysteryMap.W && sameF(l, x1 + 1, z, c) && !done[MysteryMap.idx(l, x1 + 1, z)] && groups(f)) {
                        x1++;
                    }
                    int z1 = z;
                    boolean grow = groups(f);
                    while (grow && z1 + 1 < MysteryMap.D) {
                        boolean row = true;
                        for (int xx = x; xx <= x1; xx++) {
                            row &= sameF(l, xx, z1 + 1, c) && !done[MysteryMap.idx(l, xx, z1 + 1)];
                        }
                        if (!row) {
                            break;
                        }
                        z1++;
                    }
                    for (int zz = z; zz <= z1; zz++) {
                        for (int xx = x; xx <= x1; xx++) {
                            done[MysteryMap.idx(l, xx, zz)] = true;
                        }
                    }
                    rx0 = x;
                    rz0 = z;
                    rx1 = x1;
                    rz1 = z1;
                    rr = map.rot[c];
                    fb = MysteryMap.base(l) - (map.kind[c] == MysteryMap.WATER ? 0.34F : 0);
                    furnCell = c;
                    int rm = map.room[c] >= 0 ? map.room[c] : neighbourRoom(l, x, z);
                    begin(l, (x + x1 + 1) / 2.0F, (z + z1 + 1) / 2.0F, rm, map.outdoor[c]);
                    for (int zz = z; zz <= z1; zz++) {
                        for (int xx = x; xx <= x1; xx++) {
                            anchor(l, xx, zz);
                        }
                    }
                    furnNow = f;
                    item(f);
                }
            }
        }
    }

    private boolean sameF(int l, int x, int z, int c) {
        int o = MysteryMap.idx(l, x, z);
        return map.furn[o] == map.furn[c] && map.rot[o] == map.rot[c];
    }

    /** Какую мебель склеивать в один предмет. */
    private static boolean groups(int f) {
        return switch (f) {
            case MysteryMap.F_COUNTER, MysteryMap.F_ISLAND, MysteryMap.F_TABLE, MysteryMap.F_SIDEBOARD, MysteryMap.F_SHELF, MysteryMap.F_DESK,
                 MysteryMap.F_SOFA, MysteryMap.F_COFFEE, MysteryMap.F_PIANO, MysteryMap.F_BED, MysteryMap.F_BATH, MysteryMap.F_BALLPIT,
                 MysteryMap.F_FOUNTAIN, MysteryMap.F_HEDGE, MysteryMap.F_BARREL, MysteryMap.F_BOILER -> true;
            default -> false;
        };
    }

    private void item(int f) {
        float U = lu();
        float V = lv();
        switch (f) {
            case MysteryMap.F_COUNTER -> {
                lb(0.02F, 0, 0.0F, U - 0.02F, 0.86F, 0.62F, 0xF0EAE0);
                lb(0.0F, 0.86F, 0.0F, U, 0.94F, 0.68F, 0x5A6A7A);
                for (float u = 0.25F; u < U; u += 0.5F) {
                    lb(u - 0.2F, 0.12F, 0.62F, u + 0.2F, 0.78F, 0.64F, 0xE0D8CC);
                    lb(u - 0.04F, 0.6F, 0.64F, u + 0.04F, 0.66F, 0.67F, 0xC8A048);
                }
                // шкафчики над столешницей
                lb(0.0F, 1.7F, 0.0F, U, 2.4F, 0.4F, 0xE8E0D4);
                lb(0.15F, 1.0F, 0.05F, 0.45F, 1.2F, 0.3F, 0x8FB8C8);
            }
            case MysteryMap.F_STOVE -> {
                lb(0.02F, 0, 0, 0.98F, 0.88F, 0.64F, 0x3A3A44);
                lb(0.0F, 0.88F, 0, 1.0F, 0.94F, 0.68F, 0x2A2A30);
                lg(0.15F, 0.94F, 0.15F, 0.42F, 0.96F, 0.42F, 0xFF6A30);
                lg(0.58F, 0.94F, 0.3F, 0.85F, 0.96F, 0.56F, 0xFF8A40);
                lb(0.1F, 0.2F, 0.64F, 0.9F, 0.7F, 0.66F, 0x22222A);
                lb(0.55F, 0.96F, 0.1F, 0.9F, 1.15F, 0.35F, 0x8A8A9A);
            }
            case MysteryMap.F_SINK -> {
                lb(0.02F, 0, 0, 0.98F, 0.86F, 0.62F, 0xF0EAE0);
                lb(0.0F, 0.86F, 0, 1.0F, 0.94F, 0.68F, 0x5A6A7A);
                lb(0.2F, 0.88F, 0.12F, 0.8F, 0.95F, 0.5F, 0xC8D8E8);
                lb(0.47F, 0.94F, 0.05F, 0.53F, 1.25F, 0.12F, 0xC8C8D0);
                lb(0.47F, 1.2F, 0.05F, 0.53F, 1.25F, 0.3F, 0xC8C8D0);
            }
            case MysteryMap.F_FRIDGE -> {
                lb(0.05F, 0, 0.02F, 0.95F, 2.1F, 0.8F, 0xE8EEF2);
                lb(0.05F, 1.35F, 0.8F, 0.95F, 1.38F, 0.82F, 0xA8B0B8);
                lb(0.8F, 0.5F, 0.8F, 0.86F, 1.25F, 0.85F, 0xA8B0B8);
                lb(0.8F, 1.5F, 0.8F, 0.86F, 1.9F, 0.85F, 0xA8B0B8);
                lb(0.2F, 1.6F, 0.8F, 0.32F, 1.72F, 0.82F, 0xF08AB4);
            }
            case MysteryMap.F_ISLAND -> {
                lb(0.1F, 0, 0.1F, U - 0.1F, 0.86F, V - 0.1F, 0x8A6A4A);
                lb(0.0F, 0.86F, 0.0F, U, 0.94F, V, 0xE8E0D8);
                lb(0.4F, 0.94F, 0.5F, 0.8F, 1.0F, 0.9F, 0x8A5A3A);
                lb(U - 1.0F, 0.94F, 0.3F, U - 0.7F, 1.2F, 0.6F, 0xF7D774);
                lb(1.2F, 0.94F, V - 0.6F, 1.5F, 1.04F, V - 0.3F, 0xE2554F);
            }
            case MysteryMap.F_TABLE -> {
                // длинный стол со скатертью, свечи и стулья вокруг
                lb(0.0F, 0.72F, 0.05F, U, 0.8F, V - 0.05F, 0x5A3A28);
                lb(0.0F, 0.8F, 0.15F, U, 0.81F, V - 0.15F, 0xF2ECE0);
                for (float u : new float[]{0.15F, U - 0.25F}) {
                    lb(u, 0, 0.15F, u + 0.1F, 0.72F, 0.25F, 0x4A2E22);
                    lb(u, 0, V - 0.25F, u + 0.1F, 0.72F, V - 0.15F, 0x4A2E22);
                }
                for (float u = 1.0F; u < U - 0.5F; u += 2.0F) {
                    lb(u - 0.04F, 0.81F, V / 2 - 0.04F, u + 0.04F, 1.08F, V / 2 + 0.04F, 0xF2ECE0);
                    lg(u - 0.025F, 1.08F, V / 2 - 0.025F, u + 0.025F, 1.14F, V / 2 + 0.025F, 0xFFD070);
                    lb(u + 0.4F, 0.81F, V / 2 - 0.2F, u + 0.75F, 0.84F, V / 2 + 0.15F, 0xE8E8F0);
                }
                // стулья задвинуты под стол (не торчат в проход)
                for (float u = 0.5F; u < U; u += 1.0F) {
                    chair(u, 0.25F, 0);
                    chair(u, V - 0.25F, 2);
                }
            }
            case MysteryMap.F_SIDEBOARD -> {
                lb(0.02F, 0, 0, U - 0.02F, 0.9F, 0.5F, 0x5A3A28);
                lb(0.0F, 0.9F, 0, U, 0.96F, 0.55F, 0x4A2E22);
                for (float u = 0.5F; u < U; u += 1.0F) {
                    lb(u - 0.35F, 0.15F, 0.5F, u + 0.35F, 0.75F, 0.52F, 0x6A4430);
                    lb(u - 0.1F, 0.96F, 0.15F, u + 0.1F, 1.3F, 0.35F, ((int) (u * 3)) % 2 == 0 ? 0x4A8AC8 : 0xE8E0D0);
                }
            }
            case MysteryMap.F_SHELF -> {
                int wood = 0x4A2E22;
                lb(0.0F, 0, 0.0F, U, 2.4F, 0.08F, wood);
                lb(0.0F, 0, 0.0F, 0.06F, 2.4F, 0.55F, wood);
                lb(U - 0.06F, 0, 0.0F, U, 2.4F, 0.55F, wood);
                lb(0.0F, 2.34F, 0.0F, U, 2.42F, 0.58F, shade(wood, 1.1F));
                int[] books = {0x8A1E2A, 0x2A4A7A, 0x2E6A4A, 0xC8A048, 0x6A3A8A, 0xD87A3A, 0x3A3A44};
                for (int sh = 0; sh < 5; sh++) {
                    float y = 0.05F + sh * 0.46F;
                    lb(0.06F, y, 0.08F, U - 0.06F, y + 0.04F, 0.55F, shade(wood, 1.15F));
                    // задник полки и корешки книг — плоские грани (книг сотни: коробками было бы слишком тяжело)
                    lfront(0.06F, y + 0.04F, U - 0.06F, y + 0.46F, 0.1F, shade(wood, 0.6F));
                    float u = 0.08F;
                    while (u < U - 0.12F) {
                        float bw = 0.06F + rnd.nextFloat() * 0.09F;
                        float bh = 0.26F + rnd.nextFloat() * 0.14F;
                        if (rnd.nextFloat() < 0.9F) {
                            lfront(u, y + 0.04F, Math.min(U - 0.08F, u + bw), y + 0.04F + bh, 0.5F, books[rnd.nextInt(books.length)]);
                        }
                        u += bw + 0.006F;
                    }
                }
            }
            case MysteryMap.F_FIREPLACE -> {
                lb(0.0F, 0, 0, 1.0F, 1.3F, 0.55F, 0x8A7A70);
                lb(-0.1F, 1.3F, 0, 1.1F, 1.42F, 0.65F, 0x5A3A28);
                lb(0.15F, 0, 0.3F, 0.85F, 0.95F, 0.56F, 0x1A1418);
                lg(0.25F, 0.05F, 0.35F, 0.75F, 0.35F, 0.5F, 0xFF7A30);
                lg(0.35F, 0.2F, 0.4F, 0.65F, 0.55F, 0.48F, 0xFFC040);
                lb(0.2F, 0.0F, 0.38F, 0.8F, 0.08F, 0.52F, 0x4A2E22);
                lb(0.3F, 1.42F, 0.15F, 0.42F, 1.65F, 0.3F, 0xC8A048);
                lb(0.6F, 1.42F, 0.15F, 0.72F, 1.7F, 0.3F, 0xE8E0D0);
                lb(0.1F, 1.42F, 0.05F, 0.9F, 2.4F, 0.1F, 0x6A4430);
            }
            case MysteryMap.F_DESK -> {
                lb(0.0F, 0.72F, 0.0F, U, 0.8F, V, 0x5A3A28);
                lb(0.05F, 0, 0.05F, 0.15F, 0.72F, 0.15F, 0x4A2E22);
                lb(U - 0.15F, 0, V - 0.15F, U - 0.05F, 0.72F, V - 0.05F, 0x4A2E22);
                lb(0.05F, 0, V - 0.15F, 0.15F, 0.72F, V - 0.05F, 0x4A2E22);
                lb(U - 0.15F, 0, 0.05F, U - 0.05F, 0.72F, 0.15F, 0x4A2E22);
                lb(0.3F, 0.8F, 0.3F, 0.7F, 0.86F, 0.6F, 0xE8E0D0);
                lb(0.8F, 0.8F, 0.4F, 0.86F, 1.1F, 0.46F, 0x2A2A30);
                lg(0.72F, 1.06F, 0.3F, 0.95F, 1.18F, 0.56F, 0xFFD890);
            }
            case MysteryMap.F_SOFA -> {
                int fab = 0x6A2A4A;
                lb(0.0F, 0, 0.05F, U, 0.42F, 0.95F, fab);
                lb(0.0F, 0.42F, 0.05F, U, 1.0F, 0.32F, shade(fab, 0.9F));
                lb(0.0F, 0.42F, 0.05F, 0.22F, 0.68F, 0.95F, shade(fab, 0.85F));
                lb(U - 0.22F, 0.42F, 0.05F, U, 0.68F, 0.95F, shade(fab, 0.85F));
                for (float u = 0.25F; u < U - 0.3F; u += (U - 0.5F) / 3) {
                    lb(u + 0.02F, 0.42F, 0.32F, u + (U - 0.5F) / 3 - 0.02F, 0.52F, 0.92F, shade(fab, 1.12F));
                }
                lb(0.5F, 0.52F, 0.3F, 0.85F, 0.8F, 0.45F, 0xF2C94C);
                lb(U - 0.85F, 0.52F, 0.3F, U - 0.5F, 0.8F, 0.45F, 0x9FE0B8);
            }
            case MysteryMap.F_COFFEE -> {
                lb(0.1F, 0.35F, 0.1F, U - 0.1F, 0.42F, V - 0.1F, 0x6A4430);
                lb(0.2F, 0, 0.2F, U - 0.2F, 0.35F, V - 0.2F, 0x4A2E22);
                lb(0.4F, 0.42F, 0.3F, 0.55F, 0.52F, 0.45F, 0xE8E0D0);
                lb(U - 0.6F, 0.42F, 0.35F, U - 0.3F, 0.46F, 0.6F, 0x4A8AC8);
            }
            case MysteryMap.F_PIANO -> {
                lb(0.0F, 0.0F, 0.0F, U, 1.25F, 0.6F, 0x1E1A22);
                lb(0.0F, 0.7F, 0.6F, U, 0.78F, 0.95F, 0x1E1A22);
                lb(0.05F, 0.78F, 0.62F, U - 0.05F, 0.82F, 0.92F, 0xF8F8F8);
                for (float u = 0.15F; u < U - 0.1F; u += 0.12F) {
                    lb(u, 0.82F, 0.62F, u + 0.05F, 0.85F, 0.8F, 0x101014);
                }
                lb(0.2F, 0, 0.6F, 0.3F, 0.7F, 0.7F, 0x1E1A22);
                lb(U - 0.3F, 0, 0.6F, U - 0.2F, 0.7F, 0.7F, 0x1E1A22);
                lg(U / 2 - 0.05F, 1.25F, 0.2F, U / 2 + 0.05F, 1.45F, 0.3F, 0xFFD070);
                lb(0.4F, 0, 1.3F, 1.2F, 0.48F, 1.6F, 0x4A2E22);
            }
            case MysteryMap.F_POT -> {
                lb(0.3F, 0, 0.3F, 0.7F, 0.45F, 0.7F, 0xB0704A);
                lb(0.25F, 0.4F, 0.25F, 0.75F, 0.48F, 0.75F, 0xC8845A);
                lb(0.2F, 0.48F, 0.2F, 0.8F, 1.1F, 0.8F, 0x3E7A4A);
                lb(0.3F, 1.1F, 0.3F, 0.7F, 1.45F, 0.7F, 0x4A8A54);
            }
            case MysteryMap.F_PLANT -> {
                lb(0.25F, 0, 0.25F, 0.75F, 0.5F, 0.75F, 0x8A8A9A);
                lb(0.1F, 0.5F, 0.1F, 0.9F, 1.3F, 0.9F, 0x3A7A44);
                lb(0.25F, 1.3F, 0.25F, 0.75F, 1.9F, 0.75F, 0x4A8A54);
                lb(0.4F, 1.9F, 0.4F, 0.6F, 2.2F, 0.6F, 0x5A9A64);
                lb(0.15F, 1.0F, 0.6F, 0.3F, 1.15F, 0.75F, 0xF08AB4);
            }
            case MysteryMap.F_CLOCK -> {
                lb(0.2F, 0, 0.05F, 0.8F, 2.3F, 0.7F, 0x5A3A28);
                lb(0.15F, 2.3F, 0.0F, 0.85F, 2.45F, 0.75F, 0x4A2E22);
                lb(0.15F, 0, 0.0F, 0.85F, 0.12F, 0.75F, 0x4A2E22);
                lb(0.3F, 1.65F, 0.7F, 0.7F, 2.05F, 0.72F, 0xF2ECE0);
                lb(0.49F, 1.75F, 0.72F, 0.51F, 1.95F, 0.73F, 0x101014);
                lb(0.34F, 0.5F, 0.7F, 0.66F, 1.4F, 0.71F, 0x2A2A30);
                lb(0.46F, 0.65F, 0.71F, 0.54F, 0.85F, 0.72F, 0xC8A048);
            }
            case MysteryMap.F_STATUE -> {
                lb(0.15F, 0, 0.15F, 0.85F, 0.6F, 0.85F, 0xC8C0B8);
                lb(0.3F, 0.6F, 0.35F, 0.7F, 1.3F, 0.65F, 0xE0D8D0);
                lb(0.36F, 1.3F, 0.38F, 0.64F, 1.6F, 0.62F, 0xE0D8D0);
                lb(0.36F, 1.6F, 0.38F, 0.44F, 1.72F, 0.46F, 0xE0D8D0);
                lb(0.56F, 1.6F, 0.38F, 0.64F, 1.72F, 0.46F, 0xE0D8D0);
                lb(0.22F, 0.95F, 0.45F, 0.3F, 1.25F, 0.55F, 0xE0D8D0);
            }
            case MysteryMap.F_BED -> {
                int sheet = rr == 1 ? 0x9CC8F0 : map.style[MysteryMap.idx(curLvl, rx0, rz0)] == MysteryMap.S_MASTER ? 0x6A4A9A : 0xF0B8D0;
                lb(0.0F, 0, 0.0F, U, 0.5F, V, 0x5A3A28);
                lb(0.05F, 0.5F, 0.05F, U - 0.05F, 0.7F, V - 0.05F, 0xF8F4F0);
                lb(0.02F, 0.6F, 0.9F, U - 0.02F, 0.78F, V - 0.02F, sheet);
                lb(0.2F, 0.7F, 0.15F, U / 2 - 0.05F, 0.88F, 0.6F, 0xFFFFFF);
                lb(U / 2 + 0.05F, 0.7F, 0.15F, U - 0.2F, 0.88F, 0.6F, 0xFFFFFF);
                lb(0.0F, 0, 0.0F, U, 1.3F, 0.08F, 0x4A2E22);
                lb(0.0F, 0, V - 0.08F, U, 0.8F, V, 0x4A2E22);
            }
            case MysteryMap.F_WARDROBE -> {
                lb(0.05F, 0, 0.02F, 0.95F, 2.3F, 0.65F, 0x6A4430);
                lb(0.0F, 2.3F, 0.0F, 1.0F, 2.42F, 0.7F, 0x5A3A28);
                lb(0.07F, 0.1F, 0.65F, 0.49F, 2.2F, 0.67F, 0x7A5038);
                lb(0.51F, 0.1F, 0.65F, 0.93F, 2.2F, 0.67F, 0x7A5038);
                lb(0.42F, 1.1F, 0.67F, 0.46F, 1.3F, 0.7F, 0xC8A048);
                lb(0.54F, 1.1F, 0.67F, 0.58F, 1.3F, 0.7F, 0xC8A048);
            }
            case MysteryMap.F_DRESSER, MysteryMap.F_NIGHTSTAND -> {
                float h = f == MysteryMap.F_DRESSER ? 0.95F : 0.55F;
                lb(0.1F, 0, 0.05F, 0.9F, h, 0.55F, 0x6A4430);
                for (float y = 0.12F; y < h - 0.1F; y += 0.28F) {
                    lb(0.15F, y, 0.55F, 0.85F, y + 0.2F, 0.57F, 0x7A5038);
                    lb(0.46F, y + 0.08F, 0.57F, 0.54F, y + 0.12F, 0.6F, 0xC8A048);
                }
                lb(0.3F, h, 0.2F, 0.42F, h + 0.25F, 0.32F, 0xE8E0D0);
                lg(0.25F, h + 0.25F, 0.15F, 0.47F, h + 0.4F, 0.37F, 0xFFD890);
            }
            case MysteryMap.F_ARMCHAIR -> {
                int fab = 0x2A4A6A;
                lb(0.1F, 0, 0.1F, 0.9F, 0.45F, 0.9F, fab);
                lb(0.1F, 0.45F, 0.1F, 0.9F, 1.05F, 0.3F, shade(fab, 0.9F));
                lb(0.1F, 0.45F, 0.1F, 0.25F, 0.7F, 0.9F, shade(fab, 0.85F));
                lb(0.75F, 0.45F, 0.1F, 0.9F, 0.7F, 0.9F, shade(fab, 0.85F));
            }
            case MysteryMap.F_BATH -> {
                lb(0.0F, 0, 0.0F, U, 0.6F, V, 0xF4F8FA);
                lb(0.1F, 0.45F, 0.1F, U - 0.1F, 0.58F, V - 0.1F, 0x8FC8E8);
                lb(0.1F, 0.58F, 0.2F, 0.5F, 0.7F, 0.6F, 0xFFFFFF);
                lb(U - 0.35F, 0.6F, 0.05F, U - 0.25F, 1.1F, 0.15F, 0xC8C8D0);
                lb(0.6F, 0.58F, V - 0.5F, 0.8F, 0.68F, V - 0.3F, 0xF7D774);
            }
            case MysteryMap.F_TOYS -> {
                int[] c = {0xF08AB4, 0x9FE0B8, 0xF7D774, 0x9CC8F0};
                for (int k = 0; k < 5; k++) {
                    float u = 0.15F + (k % 3) * 0.28F;
                    float v = 0.15F + (k / 3) * 0.35F;
                    float y = k == 4 ? 0.25F : 0;
                    lb(u, y, v, u + 0.25F, y + 0.25F, v + 0.25F, c[k % 4]);
                }
                lb(0.55F, 0, 0.55F, 0.85F, 0.3F, 0.85F, 0xE2554F);
            }
            case MysteryMap.F_HORSE -> {
                lb(0.15F, 0, 0.2F, 0.85F, 0.08F, 0.8F, 0x8A5A3A);
                lb(0.25F, 0.3F, 0.35F, 0.75F, 0.6F, 0.65F, 0xF2C94C);
                lb(0.3F, 0.08F, 0.4F, 0.36F, 0.3F, 0.46F, 0xF2C94C);
                lb(0.64F, 0.08F, 0.4F, 0.7F, 0.3F, 0.46F, 0xF2C94C);
                lb(0.7F, 0.55F, 0.4F, 0.9F, 0.85F, 0.6F, 0xF2C94C);
                lb(0.85F, 0.8F, 0.42F, 0.95F, 0.9F, 0.58F, 0xE2554F);
            }
            case MysteryMap.F_BALLPIT -> {
                lb(0.0F, 0, 0.0F, U, 0.55F, 0.12F, 0x9CC8F0);
                lb(0.0F, 0, V - 0.12F, U, 0.55F, V, 0x9CC8F0);
                lb(0.0F, 0, 0.0F, 0.12F, 0.55F, V, 0x9CC8F0);
                lb(U - 0.12F, 0, 0.0F, U, 0.55F, V, 0x9CC8F0);
                int[] c = {0xF08AB4, 0x9FE0B8, 0xF7D774, 0xE2554F, 0x9A6AC8, 0x8CC8F0};
                // плотный слой шариков: пёстрая «поверхность»
                float g = 0.2F;
                for (float u = 0.12F; u < U - 0.12F - 0.01F; u += g) {
                    for (float v = 0.12F; v < V - 0.12F - 0.01F; v += g) {
                        float[] a = local(u, v);
                        float[] b = local(Math.min(U - 0.12F, u + g), Math.min(V - 0.12F, v + g));
                        float y = fb + 0.4F + rnd.nextFloat() * 0.03F;
                        quad(a[0], y, a[1], b[0], y, a[1], b[0], y, b[1], a[0], y, b[1], 0, 1, 0, c[rnd.nextInt(c.length)], false);
                    }
                }
                // шарики сверху: круглые (крест из двух брусков)
                for (int k = 0; k < 22; k++) {
                    float u = 0.25F + rnd.nextFloat() * (U - 0.5F);
                    float v = 0.25F + rnd.nextFloat() * (V - 0.5F);
                    float y = 0.42F;
                    int col = c[k % c.length];
                    lb(u - 0.08F, y, v - 0.05F, u + 0.08F, y + 0.14F, v + 0.05F, col);
                    lb(u - 0.05F, y - 0.02F, v - 0.08F, u + 0.05F, y + 0.16F, v + 0.08F, col);
                }
            }
            case MysteryMap.F_BOXES -> {
                lb(0.05F, 0, 0.05F, 0.6F, 0.5F, 0.6F, 0xB08A5A);
                lb(0.4F, 0, 0.35F, 0.95F, 0.45F, 0.95F, 0xA07A4A);
                lb(0.15F, 0.5F, 0.15F, 0.55F, 0.85F, 0.55F, 0xC09A6A);
                lb(0.05F, 0.49F, 0.3F, 0.6F, 0.52F, 0.36F, 0xE8D8A8);
            }
            case MysteryMap.F_CRATE -> {
                lb(0.08F, 0, 0.08F, 0.92F, 0.8F, 0.92F, 0x9A7048);
                lb(0.06F, 0.36F, 0.06F, 0.94F, 0.44F, 0.94F, 0x6A4A30);
                lb(0.46F, 0, 0.06F, 0.54F, 0.82F, 0.94F, 0x6A4A30);
            }
            case MysteryMap.F_BARREL -> {
                // бочки лёжа: по одной на каждую клетку, в два яруса
                for (float u = 0.5F; u < U; u += 1.0F) {
                    for (float v = 0.5F; v < V; v += 1.0F) {
                        for (int k = 0; k < 2; k++) {
                            float y = k * 0.85F;
                            lb(u - 0.42F, y, v - 0.4F, u + 0.42F, y + 0.82F, v + 0.4F, 0x7A4A2E);
                            lb(u - 0.45F, y + 0.15F, v - 0.43F, u + 0.45F, y + 0.22F, v + 0.43F, 0x3A3A42);
                            lb(u - 0.45F, y + 0.6F, v - 0.43F, u + 0.45F, y + 0.67F, v + 0.43F, 0x3A3A42);
                            lb(u - 0.2F, y + 0.25F, v + 0.4F, u + 0.2F, y + 0.55F, v + 0.42F, 0x5A3420);
                        }
                    }
                }
            }
            case MysteryMap.F_BOILER -> {
                lb(0.1F, 0, 0.1F, U - 0.1F, 2.2F, 0.95F, 0x5A5A66);
                lb(0.05F, 0.2F, 0.05F, U - 0.05F, 0.35F, 1.0F, 0x8A6A3A);
                lb(0.05F, 1.6F, 0.05F, U - 0.05F, 1.75F, 1.0F, 0x8A6A3A);
                lg(U / 2 - 0.35F, 0.45F, 0.95F, U / 2 + 0.35F, 0.85F, 0.97F, 0xFF6A30);
                lb(U / 2 - 0.15F, 2.2F, 0.4F, U / 2 + 0.15F, 3.0F, 0.7F, 0x6A6A76);
                lg(U / 2 + 0.5F, 1.2F, 0.97F, U / 2 + 0.7F, 1.4F, 0.99F, 0x60FF80);
            }
            case MysteryMap.F_FOUNTAIN -> {
                float cu = U / 2;
                float cv = V / 2;
                lb(0.0F, 0, 0.0F, U, 0.5F, V, 0xA8A0B0);
                lb(0.12F, 0.3F, 0.12F, U - 0.12F, 0.45F, V - 0.12F, 0x3A6A9A);
                lg(0.2F, 0.44F, 0.2F, U - 0.2F, 0.46F, V - 0.2F, 0x5A8AC8);
                lb(cu - 0.15F, 0.45F, cv - 0.15F, cu + 0.15F, 1.3F, cv + 0.15F, 0xC8C0D0);
                lb(cu - 0.4F, 1.1F, cv - 0.4F, cu + 0.4F, 1.2F, cv + 0.4F, 0xB8B0C0);
                lg(cu - 0.05F, 1.3F, cv - 0.05F, cu + 0.05F, 1.55F, cv + 0.05F, 0x9CD8FF);
            }
            case MysteryMap.F_BUSH -> {
                int g = curOut ? 0x2E5A34 : 0x3A7A44;
                // круглый куст: крест из брусков и шапка
                lb(0.18F, 0, 0.05F, 0.82F, 0.72F, 0.95F, g);
                lb(0.05F, 0, 0.18F, 0.95F, 0.72F, 0.82F, shade(g, 0.92F));
                lb(0.25F, 0.66F, 0.15F, 0.75F, 0.95F, 0.85F, shade(g, 1.12F));
                lb(0.15F, 0.66F, 0.25F, 0.85F, 0.95F, 0.75F, shade(g, 1.05F));
                lb(0.32F, 0.9F, 0.32F, 0.68F, 1.08F, 0.68F, shade(g, 1.2F));
                lb(0.28F, 0.88F, 0.12F, 0.4F, 1.0F, 0.18F, 0xE8A0C8);
                lb(0.7F, 0.6F, 0.9F, 0.8F, 0.7F, 0.97F, 0xF7D774);
            }
            case MysteryMap.F_HEDGE -> {
                lb(0.0F, 0, 0.15F, U, 1.25F, 0.85F, 0x24482A);
                lb(0.05F, 1.2F, 0.2F, U - 0.05F, 1.4F, 0.8F, 0x2E5A34);
            }
            case MysteryMap.F_TREE -> {
                lb(0.36F, 0, 0.36F, 0.64F, 2.1F, 0.64F, 0x4A3226);
                lb(0.6F, 1.2F, 0.44F, 1.1F, 1.32F, 0.56F, 0x4A3226);
                // крона ярусами, каждый ярус — крест (выглядит круглее куба)
                float[][] tiers = {{1.8F, 2.8F, 1.0F}, {2.7F, 3.6F, 0.8F}, {3.5F, 4.3F, 0.55F}, {4.2F, 4.7F, 0.3F}};
                int[] cols = {0x1E3E26, 0x24482C, 0x2A5232, 0x30603A};
                for (int k = 0; k < tiers.length; k++) {
                    float r0 = tiers[k][2];
                    lb(0.5F - r0, tiers[k][0], 0.5F - r0 * 0.6F, 0.5F + r0, tiers[k][1], 0.5F + r0 * 0.6F, cols[k]);
                    lb(0.5F - r0 * 0.6F, tiers[k][0], 0.5F - r0, 0.5F + r0 * 0.6F, tiers[k][1], 0.5F + r0, shade(cols[k], 0.9F));
                }
            }
            case MysteryMap.F_LAMPPOST -> {
                lb(0.42F, 0, 0.42F, 0.58F, 2.2F, 0.58F, 0x2A2A32);
                lb(0.35F, 0, 0.35F, 0.65F, 0.2F, 0.65F, 0x2A2A32);
                lb(0.32F, 2.2F, 0.32F, 0.68F, 2.28F, 0.68F, 0x2A2A32);
                lg(0.36F, 2.28F, 0.36F, 0.64F, 2.6F, 0.64F, 0xFFD070);
                lb(0.3F, 2.6F, 0.3F, 0.7F, 2.68F, 0.7F, 0x2A2A32);
            }
            case MysteryMap.F_BENCH -> {
                lb(0.05F, 0.4F, 0.2F, 0.95F, 0.46F, 0.75F, 0x6A4430);
                lb(0.05F, 0.46F, 0.18F, 0.95F, 0.9F, 0.24F, 0x6A4430);
                lb(0.08F, 0, 0.25F, 0.16F, 0.4F, 0.7F, 0x2A2A32);
                lb(0.84F, 0, 0.25F, 0.92F, 0.4F, 0.7F, 0x2A2A32);
            }
            case MysteryMap.F_GRAVE -> {
                lb(0.25F, 0, 0.4F, 0.75F, 0.9F, 0.55F, 0x8A8494);
                lb(0.3F, 0.9F, 0.4F, 0.7F, 1.0F, 0.55F, 0x8A8494);
                lb(0.45F, 0.45F, 0.55F, 0.55F, 0.75F, 0.56F, 0x5A5464);
                lb(0.38F, 0.6F, 0.55F, 0.62F, 0.66F, 0.56F, 0x5A5464);
                lb(0.2F, 0, 0.55F, 0.8F, 0.08F, 0.95F, 0x3A5A34);
            }
            case MysteryMap.F_CURTAIN -> {
                // тяжёлые шторы у окна: за ними можно спрятаться
                int fab = 0x8A1E2A;
                lb(0.0F, 0, 0.0F, 0.45F, 2.75F, 0.25F, fab);
                lb(0.55F, 0, 0.0F, 1.0F, 2.75F, 0.25F, shade(fab, 0.92F));
                lb(0.0F, 2.75F, 0.0F, 1.0F, 2.85F, 0.3F, 0xC8A048);
                lb(0.0F, 0.9F, 0.25F, 0.12F, 1.0F, 0.32F, 0xC8A048);
                lb(0.88F, 0.9F, 0.25F, 1.0F, 1.0F, 0.32F, 0xC8A048);
            }
            case MysteryMap.F_PALM -> {
                // изогнутый ствол кольцами, листья веером, кокосы
                float lean = ((furnCell * 7) % 3 - 1) * 0.06F;
                float u = 0.5F;
                for (int k = 0; k < 6; k++) {
                    float y = k * 0.63F;
                    float w = 0.15F - k * 0.008F;
                    u += lean * 1.5F + k * 0.009F;
                    lb(u - w, y, 0.5F - w, u + w, y + 0.66F, 0.5F + w, (k & 1) == 0 ? 0x8A6A44 : 0x7A5C3A);
                }
                float ty = 3.8F;
                lb(u - 0.2F, ty - 0.1F, 0.3F, u + 0.2F, ty + 0.12F, 0.7F, 0x5A8A3A);
                int[] lc = {0x3E8A3A, 0x4A9A42, 0x367A34};
                for (int k = 0; k < 6; k++) {
                    double a = k * Math.PI / 3 + 0.3;
                    float dx = (float) Math.cos(a);
                    float dz = (float) Math.sin(a);
                    for (int s = 0; s < 2; s++) {
                        float r0 = 0.15F + s * 0.6F;
                        float r1 = r0 + 0.66F;
                        float y = ty + 0.05F - s * s * 0.3F;
                        float cu0 = u + dx * r0;
                        float cv0 = 0.5F + dz * r0;
                        float cu1 = u + dx * r1;
                        float cv1 = 0.5F + dz * r1;
                        float wv = 0.16F - s * 0.03F;
                        lb(Math.min(cu0, cu1) - wv * Math.abs(dz), y, Math.min(cv0, cv1) - wv * Math.abs(dx), Math.max(cu0, cu1) + wv * Math.abs(dz), y + 0.06F,
                                Math.max(cv0, cv1) + wv * Math.abs(dx), lc[(k + s) % 3]);
                    }
                }
                lb(u - 0.14F, ty - 0.3F, 0.38F, u - 0.02F, ty - 0.12F, 0.5F, 0x5A3A22);
                lb(u + 0.02F, ty - 0.32F, 0.5F, u + 0.14F, ty - 0.14F, 0.62F, 0x5A3A22);
            }
            case MysteryMap.F_UMBRELLA -> {
                lb(0.47F, 0, 0.47F, 0.53F, 2.0F, 0.53F, 0xE8E0D8);
                int[] cols = {0xE84A4A, 0xF8F0E8};
                for (int k = 0; k < 4; k++) {
                    float r0 = 1.0F - k * 0.22F;
                    float y = 1.9F + k * 0.12F;
                    lb(0.5F - r0, y, 0.5F - r0 * 0.4F, 0.5F + r0, y + 0.12F, 0.5F + r0 * 0.4F, cols[k & 1]);
                    lb(0.5F - r0 * 0.4F, y, 0.5F - r0, 0.5F + r0 * 0.4F, y + 0.12F, 0.5F + r0, cols[(k + 1) & 1]);
                }
                lb(0.44F, 2.38F, 0.44F, 0.56F, 2.5F, 0.56F, 0xE84A4A);
            }
            case MysteryMap.F_DECKCHAIR -> {
                lb(0.15F, 0, 0.1F, 0.2F, 0.3F, 0.9F, 0xC8A070);
                lb(0.8F, 0, 0.1F, 0.85F, 0.3F, 0.9F, 0xC8A070);
                lb(0.18F, 0.25F, 0.35F, 0.82F, 0.3F, 0.9F, 0x4A8ACA);
                lb(0.18F, 0.3F, 0.1F, 0.82F, 0.5F, 0.35F, 0x4A8ACA);
                lb(0.18F, 0.5F, 0.05F, 0.82F, 0.75F, 0.15F, 0xF8F0E8);
                lb(0.3F, 0.31F, 0.5F, 0.7F, 0.33F, 0.8F, 0xF8F0E8);
            }
            case MysteryMap.F_CASTLE -> {
                int sd = 0xD8BE88;
                lb(0.1F, 0, 0.1F, 0.9F, 0.25F, 0.9F, sd);
                lb(0.1F, 0.25F, 0.1F, 0.35F, 0.6F, 0.35F, shade(sd, 0.95F));
                lb(0.65F, 0.25F, 0.1F, 0.9F, 0.6F, 0.35F, shade(sd, 0.95F));
                lb(0.1F, 0.25F, 0.65F, 0.35F, 0.6F, 0.9F, shade(sd, 0.95F));
                lb(0.65F, 0.25F, 0.65F, 0.9F, 0.6F, 0.9F, shade(sd, 0.95F));
                lb(0.38F, 0.25F, 0.38F, 0.62F, 0.85F, 0.62F, shade(sd, 1.05F));
                lb(0.48F, 0.85F, 0.48F, 0.52F, 1.1F, 0.52F, 0x6A4A30);
                lb(0.52F, 1.0F, 0.49F, 0.7F, 1.1F, 0.51F, 0xE84A4A);
                lb(0.4F, 0.25F, 0.9F, 0.6F, 0.45F, 0.92F, 0x6A5A40);
            }
            case MysteryMap.F_ROCK -> {
                int rc = 0x7A7480;
                float o = rr * 0.07F;
                lb(0.1F + o, 0, 0.15F, 0.85F, 0.45F, 0.85F - o, rc);
                lb(0.2F, 0.4F, 0.25F + o, 0.7F - o, 0.7F, 0.7F, shade(rc, 1.1F));
                lb(0.55F, 0, 0.05F, 0.95F, 0.3F, 0.45F, shade(rc, 0.9F));
                lb(0.12F + o, 0.0F, 0.75F, 0.35F, 0.15F, 0.95F, 0x3E5A38);
            }
            case MysteryMap.F_BOAT -> {
                // вёсельная лодка вдоль длинной стороны
                float L0 = 0.1F;
                float L1 = U - 0.1F;
                float w = Math.min(V, 1.6F);
                float c0 = (V - w) / 2;
                int hull = 0xA8603A;
                int hullD = 0x7A4428;
                lb(L0 + 0.35F, 0.05F, c0 + 0.25F, L1 - 0.35F, 0.25F, c0 + w - 0.25F, hullD);
                lb(L0 + 0.1F, 0.2F, c0 + 0.08F, L1 - 0.1F, 0.62F, c0 + 0.2F, hull);
                lb(L0 + 0.1F, 0.2F, c0 + w - 0.2F, L1 - 0.1F, 0.62F, c0 + w - 0.08F, hull);
                lb(L0, 0.25F, c0 + 0.2F, L0 + 0.18F, 0.7F, c0 + w - 0.2F, hull);
                lb(L1 - 0.3F, 0.25F, c0 + 0.3F, L1, 0.8F, c0 + w - 0.3F, hull);
                lb(L0 + 0.1F, 0.6F, c0 + 0.06F, L1 - 0.1F, 0.66F, c0 + 0.22F, 0xF0E8D8);
                lb(L0 + 0.1F, 0.6F, c0 + w - 0.22F, L1 - 0.1F, 0.66F, c0 + w - 0.06F, 0xF0E8D8);
                lb(U / 2 - 0.15F, 0.4F, c0 + 0.2F, U / 2 + 0.15F, 0.46F, c0 + w - 0.2F, 0x8A6A48);
                lb(L0 + 0.5F, 0.4F, c0 + 0.2F, L0 + 0.8F, 0.46F, c0 + w - 0.2F, 0x8A6A48);
                lb(U / 2 - 0.6F, 0.62F, c0 - 0.15F, U / 2 + 0.7F, 0.66F, c0 - 0.07F, 0xC8A878);
            }
            case MysteryMap.F_WELL -> {
                int st = 0x8A8494;
                lb(0.05F, 0, 0.05F, 0.95F, 0.75F, 0.2F, st);
                lb(0.05F, 0, 0.8F, 0.95F, 0.75F, 0.95F, st);
                lb(0.05F, 0, 0.2F, 0.2F, 0.75F, 0.8F, shade(st, 0.95F));
                lb(0.8F, 0, 0.2F, 0.95F, 0.75F, 0.8F, shade(st, 0.95F));
                lb(0.2F, 0.4F, 0.2F, 0.8F, 0.45F, 0.8F, 0x1A2A3A);
                lb(0.08F, 0.75F, 0.42F, 0.16F, 1.85F, 0.58F, 0x5A3A28);
                lb(0.84F, 0.75F, 0.42F, 0.92F, 1.85F, 0.58F, 0x5A3A28);
                lb(0.1F, 1.4F, 0.47F, 0.9F, 1.46F, 0.53F, 0x6A4430);
                lb(0.0F, 1.85F, 0.25F, 1.0F, 1.95F, 0.5F, 0x8A3A2E);
                lb(0.0F, 1.85F, 0.5F, 1.0F, 1.95F, 0.75F, 0x7A3428);
                lb(0.0F, 1.95F, 0.4F, 1.0F, 2.05F, 0.6F, 0x9A4436);
                lb(0.42F, 0.95F, 0.42F, 0.58F, 1.15F, 0.58F, 0x7A5A3A);
                lb(0.49F, 1.15F, 0.49F, 0.51F, 1.4F, 0.51F, 0xC8B898);
            }
            case MysteryMap.F_NET -> {
                // сеть на стене (или на полу у стены) с поплавками
                for (int k = 0; k <= 4; k++) {
                    lb(0.05F + k * 0.22F, 0.4F, 0.02F, 0.08F + k * 0.22F, 1.9F, 0.05F, 0xB8A880);
                    lb(0.05F, 0.4F + k * 0.37F, 0.02F, 0.95F, 0.43F + k * 0.37F, 0.05F, 0xB8A880);
                }
                lb(0.2F, 1.6F, 0.03F, 0.3F, 1.7F, 0.1F, 0xE84A4A);
                lb(0.6F, 1.1F, 0.03F, 0.7F, 1.2F, 0.1F, 0xF8F0E8);
                lb(0.4F, 0.6F, 0.03F, 0.5F, 0.7F, 0.1F, 0xE84A4A);
            }
            case MysteryMap.F_CHEST -> {
                lb(0.15F, 0, 0.2F, 0.85F, 0.45F, 0.8F, 0x7A4A2E);
                lb(0.15F, 0.45F, 0.2F, 0.85F, 0.62F, 0.8F, 0x8A5634);
                lb(0.13F, 0.1F, 0.18F, 0.87F, 0.16F, 0.82F, 0x3A3A42);
                lb(0.13F, 0.5F, 0.18F, 0.87F, 0.56F, 0.82F, 0x3A3A42);
                lb(0.45F, 0.3F, 0.8F, 0.55F, 0.48F, 0.84F, 0xE8C048);
                lg(0.25F, 0.62F, 0.3F, 0.75F, 0.66F, 0.7F, 0xF7D060);
            }
            case MysteryMap.F_CANNON -> {
                lb(0.15F, 0, 0.1F, 0.25F, 0.45F, 0.5F, 0x5A3A28);
                lb(0.75F, 0, 0.1F, 0.85F, 0.45F, 0.5F, 0x5A3A28);
                lb(0.22F, 0.15F, 0.05F, 0.78F, 0.3F, 0.6F, 0x6A4430);
                lb(0.33F, 0.3F, 0.0F, 0.67F, 0.62F, 1.0F, 0x2A2A32);
                lb(0.3F, 0.28F, 0.85F, 0.7F, 0.66F, 1.0F, 0x3A3A44);
                lb(0.4F, 0.38F, 0.99F, 0.6F, 0.54F, 1.0F, 0x0A0A0E);
                lb(0.75F, 0, 0.7F, 0.95F, 0.18F, 0.9F, 0x2A2A32);
                lb(0.8F, 0.16F, 0.75F, 0.9F, 0.32F, 0.85F, 0x2A2A32);
            }
            case MysteryMap.F_TELESCOPE -> {
                lb(0.25F, 0, 0.3F, 0.31F, 1.2F, 0.36F, 0x5A3A28);
                lb(0.69F, 0, 0.3F, 0.75F, 1.2F, 0.36F, 0x5A3A28);
                lb(0.47F, 0, 0.7F, 0.53F, 1.2F, 0.76F, 0x5A3A28);
                lb(0.4F, 1.15F, 0.2F, 0.6F, 1.35F, 0.95F, 0xC8A048);
                lb(0.43F, 1.3F, 0.85F, 0.57F, 1.45F, 1.05F, 0xC8A048);
                lb(0.45F, 1.2F, 0.1F, 0.55F, 1.3F, 0.22F, 0x2A2A32);
            }
            case MysteryMap.F_CAMPFIRE -> {
                for (int k = 0; k < 8; k++) {
                    double a = k * Math.PI / 4;
                    float px = 0.5F + (float) Math.cos(a) * 0.38F;
                    float pz = 0.5F + (float) Math.sin(a) * 0.38F;
                    lb(px - 0.08F, 0, pz - 0.08F, px + 0.08F, 0.14F, pz + 0.08F, 0x6A6470);
                }
                lb(0.25F, 0.02F, 0.45F, 0.75F, 0.12F, 0.55F, 0x5A3A22);
                lb(0.45F, 0.02F, 0.25F, 0.55F, 0.12F, 0.75F, 0x4A3020);
                lg(0.35F, 0.1F, 0.35F, 0.65F, 0.45F, 0.65F, 0xFF8A30);
                lg(0.41F, 0.4F, 0.41F, 0.59F, 0.7F, 0.59F, 0xFFC850);
                lg(0.46F, 0.65F, 0.46F, 0.54F, 0.85F, 0.54F, 0xFFF0A0);
            }
            case MysteryMap.F_BOLLARD -> {
                lb(0.35F, 0, 0.35F, 0.65F, 0.55F, 0.65F, 0x3A3A42);
                lb(0.3F, 0.5F, 0.3F, 0.7F, 0.6F, 0.7F, 0x2A2A32);
                lb(0.32F, 0.25F, 0.32F, 0.68F, 0.35F, 0.68F, 0xC8A878);
            }
            case MysteryMap.F_TORCH -> {
                lb(0.46F, 0, 0.46F, 0.54F, 1.2F, 0.54F, 0x5A3A22);
                lb(0.42F, 1.15F, 0.42F, 0.58F, 1.25F, 0.58F, 0x3A3A42);
                lg(0.43F, 1.25F, 0.43F, 0.57F, 1.45F, 0.57F, 0xFF9A30);
                lg(0.46F, 1.42F, 0.46F, 0.54F, 1.58F, 0.54F, 0xFFE070);
            }
            case MysteryMap.F_STALL -> {
                lb(0.05F, 0.7F, 0.1F, 0.95F, 0.8F, 0.9F, 0x8A6A48);
                lb(0.05F, 0, 0.1F, 0.95F, 0.7F, 0.3F, 0x7A5C3E);
                lb(0.08F, 0, 0.12F, 0.14F, 2.0F, 0.18F, 0x5A3A28);
                lb(0.86F, 0, 0.12F, 0.92F, 2.0F, 0.18F, 0x5A3A28);
                for (int k = 0; k < 4; k++) {
                    lb(0.0F + k * 0.25F, 1.95F, 0.0F, 0.25F + k * 0.25F, 2.05F, 1.0F, (k & 1) == 0 ? 0xE8A040 : 0xF8F0E8);
                }
                int[] fr = {0xE84A4A, 0xF0C040, 0x6AB04A, 0xE88A30};
                for (int k = 0; k < 6; k++) {
                    float fu = 0.15F + (k % 3) * 0.25F;
                    float fv = 0.35F + (k / 3) * 0.25F;
                    lb(fu, 0.8F, fv, fu + 0.16F, 0.94F, fv + 0.16F, fr[k % 4]);
                }
            }
            case MysteryMap.F_ANCHOR -> {
                lb(0.45F, 0, 0.4F, 0.55F, 1.4F, 0.5F, 0x3A3A44);
                lb(0.3F, 1.2F, 0.4F, 0.7F, 1.28F, 0.5F, 0x3A3A44);
                lb(0.4F, 1.4F, 0.4F, 0.6F, 1.55F, 0.5F, 0x3A3A44);
                lb(0.15F, 0, 0.4F, 0.85F, 0.12F, 0.5F, 0x3A3A44);
                lb(0.1F, 0.1F, 0.4F, 0.2F, 0.35F, 0.5F, 0x3A3A44);
                lb(0.8F, 0.1F, 0.4F, 0.9F, 0.35F, 0.5F, 0x3A3A44);
            }
            case MysteryMap.F_PARAPET -> {
                // низкая каменная стенка по краю утёса (со стороны обрыва)
                int stc = 0x6A6472;
                int l2 = MysteryMap.lvlOf(furnCell);
                int px = MysteryMap.xOf(furnCell);
                int pz = MysteryMap.zOf(furnCell);
                boolean any = false;
                for (int d = 0; d < 4; d++) {
                    int nx = px + (d == 0 ? 1 : d == 1 ? -1 : 0);
                    int nz = pz + (d == 2 ? 1 : d == 3 ? -1 : 0);
                    boolean drop = !MysteryMap.inside(nx, nz) || map.kind[MysteryMap.idx(l2, nx, nz)] == MysteryMap.VOID
                            && map.stairId[MysteryMap.idx(l2, nx, nz)] < 0;
                    if (!drop) {
                        continue;
                    }
                    any = true;
                    float x0 = d == 0 ? px + 0.62F : px;
                    float x1 = d == 1 ? px + 0.38F : px + 1;
                    float z0 = d == 2 ? pz + 0.62F : pz;
                    float z1 = d == 3 ? pz + 0.38F : pz + 1;
                    wallBox(x0, fb, z0, x1, fb + 0.8F, z1, jitter(stc, 0.1F));
                    wallBox(x0 - 0.03F, fb + 0.8F, z0 - 0.03F, x1 + 0.03F, fb + 0.92F, z1 + 0.03F, 0x8A8494);
                }
                if (!any) {
                    // угол: столбик
                    wallBox(px + 0.3F, fb, pz + 0.3F, px + 0.7F, fb + 0.92F, pz + 0.7F, stc);
                }
            }
            case MysteryMap.F_STALAG -> {
                int rc = 0x6A626A;
                lb(0.2F, 0, 0.2F, 0.8F, 0.6F, 0.8F, rc);
                lb(0.3F, 0.6F, 0.3F, 0.7F, 1.3F, 0.7F, shade(rc, 1.06F));
                lb(0.38F, 1.3F, 0.38F, 0.62F, 1.8F, 0.62F, shade(rc, 1.12F));
                lb(0.45F, 1.8F, 0.45F, 0.55F, 2.1F, 0.55F, shade(rc, 1.18F));
                // сосулька с потолка над ним
                lb(0.4F, 2.55F, 0.4F, 0.6F, 3.0F, 0.6F, shade(rc, 0.9F));
                lb(0.46F, 2.3F, 0.46F, 0.54F, 2.55F, 0.54F, shade(rc, 0.95F));
            }
            default -> lb(0.2F, 0, 0.2F, 0.8F, 0.6F, 0.8F, 0x8A7A70);
        }
    }

    /** Коробка в мировых координатах для мебели (с записью контура столкновений). */
    private void wallBox(float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        box(x0, y0, z0, x1, y1, z1, col);
        furnBoxes.add(new float[]{Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1), curLvl, furnNow});
    }

    // ------------------------------------------------------------------ остров: море, крыши, маяк
    private void islandExterior() {
        MMesh keep = cur;
        cur = exterior;
        curLvl = 1;
        curRoom = -1;
        curOut = true;
        // открытое море до горизонта (за краем сетки)
        float sy = -0.3F;
        float far = 110;
        int sea = 0x152C44;
        float W = MysteryMap.W;
        float D = MysteryMap.D;
        quad(-far, sy, -far, W + far, sy, -far, W + far, sy, 0, -far, sy, 0, 0, 1, 0, sea, false);
        quad(-far, sy, D, W + far, sy, D, W + far, sy, D + far, -far, sy, D + far, 0, 1, 0, sea, false);
        quad(-far, sy, 0, 0, sy, 0, 0, sy, D, -far, sy, D, 0, 1, 0, sea, false);
        quad(W, sy, 0, W + far, sy, 0, W + far, sy, D, W, sy, D, 0, 1, 0, sea, false);
        // далёкие скалы-островки на горизонте
        float[][] isles = {{-30, -24, 9, 4}, {80, -18, 12, 6}, {-26, 62, 10, 3.5F}, {86, 58, 14, 5}};
        for (float[] is : isles) {
            box(is[0] - is[2], sy, is[1] - is[2] * 0.5F, is[0] + is[2], sy + is[3], is[1] + is[2] * 0.5F, 0x1E2A36);
            box(is[0] - is[2] * 0.5F, sy + is[3], is[1] - is[2] * 0.3F, is[0] + is[2] * 0.4F, sy + is[3] * 1.5F, is[1] + is[2] * 0.3F, 0x1A2430);
        }
        // крыши домов
        for (int[] b : map.buildings) {
            gableRoof(b[0], b[1], b[2] + 1, b[3] + 1, MysteryMap.base(b[4]) + MysteryMap.CEIL + 0.06F, b[5], b[4] == 2);
        }
        if (map.lampY > 0) {
            tower();
        }
        cur = keep;
    }

    /** Двускатная крыша над домом (x0..x1, z0..z1 — внешний контур стен), с черепицей полосами и фронтонами. */
    private void gableRoof(float x0, float z0, float x1, float z1, float y0, int col, boolean chimney) {
        float o = 0.35F;
        boolean alongX = x1 - x0 >= z1 - z0;
        float span = alongX ? z1 - z0 : x1 - x0;
        float ridge = y0 + span * 0.42F;
        int strips = 5;
        for (int k = 0; k < strips; k++) {
            float t0 = k / (float) strips;
            float t1 = (k + 1) / (float) strips;
            int c = (k & 1) == 0 ? col : shade(col, 0.88F);
            float ya = y0 - o * 0.4F + (ridge - y0 + o * 0.4F) * t0;
            float yb = y0 - o * 0.4F + (ridge - y0 + o * 0.4F) * t1;
            if (alongX) {
                float zm = (z0 + z1) / 2;
                float za = z0 - o + (zm - z0 + o) * t0;
                float zb = z0 - o + (zm - z0 + o) * t1;
                quad(x0 - o, ya, za, x1 + o, ya, za, x1 + o, yb, zb, x0 - o, yb, zb, 0, 0.9F, -0.45F, c, false);
                float zc = z1 + o - (z1 + o - zm) * t0;
                float zd = z1 + o - (z1 + o - zm) * t1;
                quad(x0 - o, ya, zc, x1 + o, ya, zc, x1 + o, yb, zd, x0 - o, yb, zd, 0, 0.9F, 0.45F, c, false);
            } else {
                float xm = (x0 + x1) / 2;
                float xa = x0 - o + (xm - x0 + o) * t0;
                float xb = x0 - o + (xm - x0 + o) * t1;
                quad(xa, ya, z0 - o, xa, ya, z1 + o, xb, yb, z1 + o, xb, yb, z0 - o, -0.45F, 0.9F, 0, c, false);
                float xc = x1 + o - (x1 + o - xm) * t0;
                float xd = x1 + o - (x1 + o - xm) * t1;
                quad(xc, ya, z0 - o, xc, ya, z1 + o, xd, yb, z1 + o, xd, yb, z0 - o, 0.45F, 0.9F, 0, c, false);
            }
        }
        // конёк
        int rcol = shade(col, 0.7F);
        if (alongX) {
            float zm = (z0 + z1) / 2;
            box(x0 - o, ridge - 0.05F, zm - 0.12F, x1 + o, ridge + 0.12F, zm + 0.12F, rcol);
        } else {
            float xm = (x0 + x1) / 2;
            box(xm - 0.12F, ridge - 0.05F, z0 - o, xm + 0.12F, ridge + 0.12F, z1 + o, rcol);
        }
        // фронтоны (треугольники стены под скатами)
        int gable = 0xC8B898;
        for (int e = 0; e < 2; e++) {
            if (alongX) {
                float x = e == 0 ? x0 : x1;
                float zm = (z0 + z1) / 2;
                quad(x, y0, z0, x, y0, z1, x, ridge - 0.05F, zm, x, ridge - 0.05F, zm, e == 0 ? -1 : 1, 0, 0, gable, false);
                // круглое окошко
                glowBox(x - 0.04F, y0 + 0.35F, zm - 0.25F, x + 0.04F, y0 + 0.8F, zm + 0.25F, 0xFFC870);
            } else {
                float z = e == 0 ? z0 : z1;
                float xm = (x0 + x1) / 2;
                quad(x0, y0, z, x1, y0, z, xm, ridge - 0.05F, z, xm, ridge - 0.05F, z, 0, 0, e == 0 ? -1 : 1, gable, false);
                glowBox(xm - 0.25F, y0 + 0.35F, z - 0.04F, xm + 0.25F, y0 + 0.8F, z + 0.04F, 0xFFC870);
            }
        }
        if (chimney) {
            float cx = alongX ? x0 + 1.5F : (x0 + x1) / 2 + 0.8F;
            float cz = alongX ? (z0 + z1) / 2 + 0.8F : z0 + 1.5F;
            box(cx - 0.35F, y0, cz - 0.35F, cx + 0.35F, ridge + 0.9F, cz + 0.35F, 0x6A4A44);
            box(cx - 0.42F, ridge + 0.9F, cz - 0.42F, cx + 0.42F, ridge + 1.05F, cz + 0.42F, 0x5A3A34);
        }
    }

    /** Маяк: восьмигранная башня в бело-красную полоску, галерея, фонарь со стеклом и красный купол. */
    private void tower() {
        curLvl = 2;
        float cx = map.lampX;
        float cz = map.lampZ;
        // контур башни повторяет клетки стен (угловые клетки срезаны)
        float[][] base = {{33, 5}, {39, 5}, {40, 6}, {40, 12}, {39, 13}, {33, 13}, {32, 12}, {32, 6}};
        float y0 = MysteryMap.base(2);
        float yTop = 10.4F;
        float[] bands = {y0 - 0.04F, 6.2F, 7.2F, 8.2F, 9.2F, yTop};
        for (int b = 0; b < bands.length - 1; b++) {
            float ya = bands[b];
            float yb = bands[b + 1];
            int col = (b & 1) == 0 ? 0xF2EEE6 : 0xC83A3A;
            float sa = towerScale(ya);
            float sb = towerScale(yb);
            for (int k = 0; k < 8; k++) {
                float[] p0 = base[k];
                float[] p1 = base[(k + 1) % 8];
                float ax = cx + (p0[0] - cx) * sa;
                float az = cz + (p0[1] - cz) * sa;
                float bx = cx + (p1[0] - cx) * sa;
                float bz = cz + (p1[1] - cz) * sa;
                float cxx = cx + (p1[0] - cx) * sb;
                float czz = cz + (p1[1] - cz) * sb;
                float dx = cx + (p0[0] - cx) * sb;
                float dz = cz + (p0[1] - cz) * sb;
                float nx = (p0[1] - p1[1]);
                float nz = (p1[0] - p0[0]);
                // нормаль наружу (обход по часовой при взгляде сверху)
                float mx = (p0[0] + p1[0]) / 2 - cx;
                float mz = (p0[1] + p1[1]) / 2 - cz;
                if (nx * mx + nz * mz < 0) {
                    nx = -nx;
                    nz = -nz;
                }
                boolean door = b == 0 && k == 4;
                if (door) {
                    // южная грань с дверью: проём x 35..37 до высоты 2.3
                    float dy = y0 + 2.3F;
                    quad(39, ya, 13, 37, ya, 13, 37, yb, 13, 39, yb, 13, nx, 0, nz, col, false);
                    quad(35, ya, 13, 33, ya, 13, 33, yb, 13, 35, yb, 13, nx, 0, nz, col, false);
                    quad(37, dy, 13, 35, dy, 13, 35, yb, 13, 37, yb, 13, nx, 0, nz, col, false);
                    box(34.85F, y0, 12.98F, 35.0F, dy + 0.1F, 13.12F, 0x5A3A28);
                    box(37.0F, y0, 12.98F, 37.15F, dy + 0.1F, 13.12F, 0x5A3A28);
                    box(34.85F, dy, 12.98F, 37.15F, dy + 0.15F, 13.12F, 0x5A3A28);
                    glowBox(35.85F, dy + 0.25F, 13.05F, 36.15F, dy + 0.55F, 13.25F, 0xFFD070);
                    continue;
                }
                quad(ax, ya, az, bx, ya, bz, cxx, yb, czz, dx, yb, dz, nx, 0.1F * (sa - sb) * 10, nz, col, false);
            }
        }
        // окошки по высоте башни
        float[][] wins = {{36, 5, 4.2F}, {32, 9, 4.2F}, {40, 9, 4.2F}, {36, 13, 7.6F}, {36, 5, 8.6F}, {40, 9, 9.6F}};
        for (float[] w : wins) {
            float s = towerScale(w[2] + 0.4F);
            float wx = cx + (w[0] - cx) * s;
            float wz = cz + (w[1] - cz) * s;
            boolean alongZ = w[0] == 32 || w[0] == 40;
            float ox = alongZ ? Math.signum(w[0] - cx) * 0.03F : 0;
            float oz = alongZ ? 0 : Math.signum(w[1] - cz) * 0.03F;
            if (alongZ) {
                box(wx - 0.05F + ox, w[2] - 0.05F, wz - 0.35F, wx + 0.05F + ox, w[2] + 0.95F, wz + 0.35F, 0x3A3A44);
                glowBox(wx - 0.06F + ox * 1.5F, w[2], wz - 0.28F, wx + 0.06F + ox * 1.5F, w[2] + 0.88F, wz + 0.28F, 0xFFD890);
            } else {
                box(wx - 0.35F, w[2] - 0.05F, wz - 0.05F + oz, wx + 0.35F, w[2] + 0.95F, wz + 0.05F + oz, 0x3A3A44);
                glowBox(wx - 0.28F, w[2], wz - 0.06F + oz * 1.5F, wx + 0.28F, w[2] + 0.88F, wz + 0.06F + oz * 1.5F, 0xFFD890);
            }
        }
        // галерея с перилами
        float gs = towerScale(yTop) * 1.25F;
        float[][] gal = new float[8][2];
        for (int k = 0; k < 8; k++) {
            gal[k][0] = cx + (base[k][0] - cx) * gs;
            gal[k][1] = cz + (base[k][1] - cz) * gs;
        }
        float gx0 = cx - 4.2F * gs;
        float gx1 = cx + 4.2F * gs;
        box(gx0, yTop - 0.05F, cz - 3.6F * gs, gx1, yTop + 0.15F, cz + 3.6F * gs, 0x3A3A44);
        box(cx - 3.6F * gs, yTop - 0.05F, cz - 4.2F * gs, cx + 3.6F * gs, yTop + 0.15F, cz + 4.2F * gs, 0x3A3A44);
        for (int k = 0; k < 8; k++) {
            float px = gal[k][0];
            float pz = gal[k][1];
            box(px - 0.05F, yTop + 0.15F, pz - 0.05F, px + 0.05F, yTop + 1.0F, pz + 0.05F, 0x2A2A32);
            float qx = gal[(k + 1) % 8][0];
            float qz = gal[(k + 1) % 8][1];
            box(Math.min(px, qx) - 0.03F, yTop + 0.95F, Math.min(pz, qz) - 0.03F, Math.max(px, qx) + 0.03F, yTop + 1.03F, Math.max(pz, qz) + 0.03F, 0x2A2A32);
        }
        // фонарь: стекло со светом, переплёт, купол
        float lr = 1.6F;
        float ly0 = yTop + 0.15F;
        float ly1 = ly0 + 1.6F;
        for (int k = 0; k < 8; k++) {
            double a0 = k * Math.PI / 4 + Math.PI / 8;
            double a1 = (k + 1) * Math.PI / 4 + Math.PI / 8;
            float ax = cx + (float) Math.cos(a0) * lr;
            float az = cz + (float) Math.sin(a0) * lr;
            float bx = cx + (float) Math.cos(a1) * lr;
            float bz = cz + (float) Math.sin(a1) * lr;
            float nx = (float) Math.cos((a0 + a1) / 2);
            float nz = (float) Math.sin((a0 + a1) / 2);
            quad(ax, ly0, az, bx, ly0, bz, bx, ly1, bz, ax, ly1, az, nx, 0, nz, 0xFFE8A0, true);
            box(ax - 0.05F, ly0, az - 0.05F, ax + 0.05F, ly1, az + 0.05F, 0x2A2A32);
        }
        glowBox(cx - 0.6F, ly0 + 0.3F, cz - 0.6F, cx + 0.6F, ly1 - 0.3F, cz + 0.6F, 0xFFFFE0);
        float apex = ly1 + 1.5F;
        float rr0 = lr + 0.35F;
        for (int k = 0; k < 8; k++) {
            double a0 = k * Math.PI / 4 + Math.PI / 8;
            double a1 = (k + 1) * Math.PI / 4 + Math.PI / 8;
            float ax = cx + (float) Math.cos(a0) * rr0;
            float az = cz + (float) Math.sin(a0) * rr0;
            float bx = cx + (float) Math.cos(a1) * rr0;
            float bz = cz + (float) Math.sin(a1) * rr0;
            float nx = (float) Math.cos((a0 + a1) / 2);
            float nz = (float) Math.sin((a0 + a1) / 2);
            quad(ax, ly1, az, bx, ly1, bz, cx, apex, cz, cx, apex, cz, nx, 0.7F, nz, (k & 1) == 0 ? 0xB83232 : 0xA82C2C, false);
        }
        box(cx - 0.15F, apex - 0.05F, cz - 0.15F, cx + 0.15F, apex + 0.3F, cz + 0.15F, 0x2A2A32);
        box(cx - 0.03F, apex + 0.3F, cz - 0.03F, cx + 0.03F, apex + 0.9F, cz + 0.03F, 0x2A2A32);
        curLvl = 1;
    }

    /** Башня сужается кверху (выше крыши комнаты смотрителя). */
    private static float towerScale(float y) {
        return y <= 6.2F ? 1.0F : 1.0F - 0.2F * Math.min(1, (y - 6.2F) / (10.4F - 6.2F));
    }

    /** Стул у стола: v — расстояние от края стола (за пределами), face — куда смотрит спинка. */
    private void chair(float u, float v, int face) {
        float vb = face == 0 ? v - 0.2F : v + 0.2F;
        lb(u - 0.2F, 0.42F, Math.min(v, vb) - 0.0F, u + 0.2F, 0.48F, Math.max(v, vb), 0x6A4430);
        float back = face == 0 ? Math.min(v, vb) : Math.max(v, vb) - 0.05F;
        lb(u - 0.2F, 0.48F, back, u + 0.2F, 1.0F, back + 0.05F, 0x5A3A28);
        lb(u - 0.18F, 0, Math.min(v, vb), u - 0.13F, 0.42F, Math.min(v, vb) + 0.05F, 0x4A2E22);
        lb(u + 0.13F, 0, Math.max(v, vb) - 0.05F, u + 0.18F, 0.42F, Math.max(v, vb), 0x4A2E22);
        lb(u - 0.15F, 0.48F, Math.min(v, vb) + 0.03F, u + 0.15F, 0.52F, Math.max(v, vb) - 0.03F, 0x8A1E2A);
    }

    // ------------------------------------------------------------------ люстры и крыша
    private void lamps() {
        for (MysteryMap.Light lg : map.lights) {
            float b0 = MysteryMap.base(lg.lvl);
            if (lg.y - b0 < 2.0F) {
                continue;
            }
            int c = MysteryMap.idx(lg.lvl, Math.max(0, Math.min(MysteryMap.W - 1, (int) lg.x)), Math.max(0, Math.min(MysteryMap.D - 1, (int) lg.z)));
            if (map.outdoor[c]) {
                continue;
            }
            begin(lg.lvl, lg.x, lg.z, lg.room, false);
            float top = b0 + MysteryMap.CEIL;
            int col = ((int) (lg.r * 255) << 16) | ((int) (lg.g * 255) << 8) | (int) (lg.b * 255);
            box(lg.x - 0.02F, lg.y + 0.2F, lg.z - 0.02F, lg.x + 0.02F, top, lg.z + 0.02F, 0x2A2A32);
            if (lg.rad > 8.0F) {
                // большая люстра: кольцо со свечами
                box(lg.x - 0.6F, lg.y + 0.1F, lg.z - 0.6F, lg.x + 0.6F, lg.y + 0.16F, lg.z + 0.6F, 0xC8A048);
                for (int k = 0; k < 8; k++) {
                    double a = k * Math.PI / 4;
                    float px = lg.x + (float) Math.cos(a) * 0.55F;
                    float pz = lg.z + (float) Math.sin(a) * 0.55F;
                    box(px - 0.03F, lg.y + 0.16F, pz - 0.03F, px + 0.03F, lg.y + 0.3F, pz + 0.03F, 0xF2ECE0);
                    glowBox(px - 0.025F, lg.y + 0.3F, pz - 0.025F, px + 0.025F, lg.y + 0.38F, pz + 0.025F, 0xFFD070);
                }
                glowBox(lg.x - 0.12F, lg.y - 0.1F, lg.z - 0.12F, lg.x + 0.12F, lg.y + 0.1F, lg.z + 0.12F, col);
            } else {
                box(lg.x - 0.28F, lg.y + 0.1F, lg.z - 0.28F, lg.x + 0.28F, lg.y + 0.22F, lg.z + 0.28F, 0xE8D8B8);
                glowBox(lg.x - 0.12F, lg.y - 0.02F, lg.z - 0.12F, lg.x + 0.12F, lg.y + 0.1F, lg.z + 0.12F, col);
            }
        }
    }

    private void roof() {
        if (map.id != 0) {
            islandExterior();
            return;
        }
        MMesh keep = cur;
        cur = exterior;
        curLvl = 1;
        curRoom = map.rooms.size();
        curOut = true;
        float y0 = 2 * MysteryMap.H;
        float ridge = y0 + 3.6F;
        float x0 = 3.6F;
        float x1 = 44.4F;
        float z0 = 3.6F;
        float z1 = 28.4F;
        float zm = (z0 + z1) / 2;
        int roofA = 0x3A2E48;
        int roofB = 0x342A42;
        // скаты полосами (черепица)
        for (int k = 0; k < 6; k++) {
            float t0 = k / 6.0F;
            float t1 = (k + 1) / 6.0F;
            int col = (k & 1) == 0 ? roofA : roofB;
            quad(x0, y0 + (ridge - y0) * t0, z0 + (zm - z0) * t0, x1, y0 + (ridge - y0) * t0, z0 + (zm - z0) * t0,
                    x1, y0 + (ridge - y0) * t1, z0 + (zm - z0) * t1, x0, y0 + (ridge - y0) * t1, z0 + (zm - z0) * t1, 0, 0.9F, -0.4F, col, false);
            quad(x0, y0 + (ridge - y0) * t0, z1 - (z1 - zm) * t0, x1, y0 + (ridge - y0) * t0, z1 - (z1 - zm) * t0,
                    x1, y0 + (ridge - y0) * t1, z1 - (z1 - zm) * t1, x0, y0 + (ridge - y0) * t1, z1 - (z1 - zm) * t1, 0, 0.9F, 0.4F, col, false);
        }
        // фронтоны
        for (int s = 0; s < 2; s++) {
            float x = s == 0 ? x0 : x1;
            int from = exterior.count;
            if (s == 0) {
                exterior.tri(x, y0, z1, x, y0, z0, x, ridge, zm, 0x6A3A34, 0);
            } else {
                exterior.tri(x, y0, z0, x, y0, z1, x, ridge, zm, 0x6A3A34, 0);
            }
            lit(exterior, from, false);
            // круглое окошко фронтона
            glowBox(x - 0.05F, y0 + 1.2F, zm - 0.5F, x + 0.05F, y0 + 2.2F, zm + 0.5F, 0xFFC870);
        }
        // трубы
        box(10, ridge - 1.6F, zm - 4, 11.4F, ridge + 1.2F, zm - 2.6F, 0x5A3430);
        box(36, ridge - 1.6F, zm + 2.6F, 37.4F, ridge + 1.2F, zm + 4, 0x5A3430);
        // карниз по периметру
        box(x0, y0 - 0.1F, z0, x1, y0 + 0.1F, z0 + 0.4F, 0xE8E0D8);
        box(x0, y0 - 0.1F, z1 - 0.4F, x1, y0 + 0.1F, z1, 0xE8E0D8);
        cur = keep;
    }
}
