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
            {0x6A3A34, 0x723E38, 0x4A2A26, 0xE8E0D8, 0x000000, 0x3A6A3A, 0x34603A}};  // двор / фасад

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
            if (lg.room != curRoom && (curRoom >= 0 && lg.room >= 0 || !map.line(curLvl, lg.x, lg.z, x - nx * 0.05F, z - nz * 0.05F, true))) {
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
                || k == MysteryMap.FENCE || k == MysteryMap.VOID && map.stairId[c] >= 0;
    }

    private boolean isPath(int x, int z) {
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
        if (k == MysteryMap.VOID) {
            if (map.stairId[c] >= 0) {
                railings(l, x, z);
                // потолок над проёмом лестницы
                begin(l, x + 0.5F, z + 0.5F, neighbourRoom(l, x, z), false);
                int nr = neighbourStyle(l, x, z);
                float cy = b0 + MysteryMap.CEIL;
                quad(x, cy, z, x + 1, cy, z, x + 1, cy, z + 1, x, cy, z + 1, 0, -1, 0, PAL[nr][4], false);
            }
            return;
        }
        begin(l, x + 0.5F, z + 0.5F, map.room[c] >= 0 ? map.room[c] : neighbourRoom(l, x, z), out);
        // пол
        if (k == MysteryMap.STAIR) {
            stairCell(l, x, z);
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

    private int neighbourStyle(int l, int x, int z) {
        for (int d = 0; d < 4; d++) {
            int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0);
            int nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
            if (MysteryMap.inside(nx, nz) && map.kind[MysteryMap.idx(l, nx, nz)] != MysteryMap.VOID && map.kind[MysteryMap.idx(l, nx, nz)] != MysteryMap.WALL) {
                return Math.max(0, Math.min(PAL.length - 1, map.style[MysteryMap.idx(l, nx, nz)]));
            }
        }
        return 0;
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
            if (!open(l, nx, nz)) {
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
        } else {
            float pz = fz + nz * out;
            quad(x, b0 + y0, pz, x + 1, b0 + y0, pz, x + 1, b0 + y1, pz, x, b0 + y1, pz, 0, 0, nz, col, false);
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
        if (alongX) {
            // стена идёт вдоль x: проход по z
            box(x, b0 + 2.3F, z, x + 1, b0 + MysteryMap.CEIL, z + 1, p[2]);
            box(x, b0 + 2.2F, z - 0.03F, x + 1, b0 + 2.32F, z + 1.03F, trim);
            for (int s = 0; s < 2; s++) {
                if (!open(l, x + (s == 0 ? -1 : 1), z)) {
                    float xx = s == 0 ? x : x + 1;
                    box(xx - (s == 0 ? 0 : 0.08F), b0, z - 0.03F, xx + (s == 0 ? 0.08F : 0), b0 + 2.3F, z + 1.03F, trim);
                }
            }
        } else {
            box(x, b0 + 2.3F, z, x + 1, b0 + MysteryMap.CEIL, z + 1, p[2]);
            box(x - 0.03F, b0 + 2.2F, z, x + 1.03F, b0 + 2.32F, z + 1, trim);
            for (int s = 0; s < 2; s++) {
                if (!open(l, x, z + (s == 0 ? -1 : 1))) {
                    float zz = s == 0 ? z : z + 1;
                    box(x - 0.03F, b0, zz - (s == 0 ? 0 : 0.08F), x + 1.03F, b0 + 2.3F, zz + (s == 0 ? 0.08F : 0), trim);
                }
            }
        }
        // входная дверь: фасад над проёмом (иначе снаружи над дверью дыра до крыши)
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
        int wood = 0x6A4430;
        int carpet = 0x8A1E2A;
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
                int panel = 0x5A3A28;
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
            if (neighbourHole || nk == MysteryMap.WALL || nk == MysteryMap.WINDOW) {
                continue;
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
                    fb = MysteryMap.base(l);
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
            default -> lb(0.2F, 0, 0.2F, 0.8F, 0.6F, 0.8F, 0x8A7A70);
        }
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
