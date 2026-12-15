package com.example.miniconsole.movers;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Картинка «Лапки прочь!»: куски дороги с декорациями повторяются вдоль пути, препятствия и призы расставляются по
 * дорожке, за котиком гонится робот-пылесос. Четыре места: депо на закате, неоновый город, конфетный парк, зима.
 */
final class RunView {
    static final int MAPS = 4;
    private static final float CHUNK = 12.0F;
    private static final int VARIANTS = 5;
    // небо верх, небо низ, туман, земля по бокам, насыпь, шпалы, рельсы
    private static final int[][] PAL = {
            {0x6F6AC8, 0xF7A6A0, 0xF4B79C, 0xC9906E, 0x8E7280, 0x6A5262, 0xE6DCE4},
            {0x120F33, 0x4A2A7A, 0x3A2468, 0x1E1844, 0x2C2760, 0x3C3680, 0x5FE8F0},
            {0x8FCBF5, 0xFFE0EC, 0xFBE0EA, 0x9FDDA8, 0xF2C4D4, 0xD98FA8, 0xFFFFFF},
            {0x6E8FC8, 0xD8E8F8, 0xCFDFF2, 0xF2F8FF, 0xB8C8DE, 0x8E7A74, 0xE8F0F8}};

    final MRaster r = new MRaster();
    /** Насколько камера отстаёт от котика (обложка Steam берёт общий план). */
    float back = 4.7F;
    private final MMesh[] chunks = new MMesh[VARIANTS];
    private final MMesh[][] trains = new MMesh[4][4];
    private final MMesh[] props = new MMesh[3];
    private MMesh pile;
    private MMesh roller;
    private MMesh dust;
    private MMesh gate;
    private MMesh sock;
    private MMesh skate;
    private MMesh goldFish;
    private MMesh chest;
    /** Цвета следа за котиком: 0 — нет следа. */
    static final int[][] TRAIL = {{}, {0xFFE060, 0xFFF4B0}, {0xFF7A2A, 0xFFC040, 0xFFF080},
            {0xFF6FA8, 0xFFB0D0}, {0xFFFFFF, 0xCFE8FF}, {0x5FE8F0, 0xFF5CC8}, {0xA8E8FF, 0xFFFFFF}, {0xFFE27A, 0xFFFFFF, 0xC8A0FF},
            {0xFF5C5C, 0xFFB03C, 0xFFF05C, 0x5CE07C, 0x5CB4FF, 0xB07CFF}};
    int trail;
    private MMesh ramp;
    private MMesh fishMesh;
    private final MMesh[] bonus = new MMesh[11];
    private MMesh vacuum;
    private MMesh brush;
    private int map = -1;
    float t;
    float camX;
    float camY = 3.2F;
    float camZ;
    private final MMesh[][] cats = new MMesh[4][];
    private final int[] catKey = {-1, -1, -1, -1};

    private static final class Bit {
        float x;
        float y;
        float z;
        float vx;
        float vy;
        float vz;
        float life;
        int col;
    }

    private final List<Bit> bits = new ArrayList<>();
    private final Random rnd = new Random(3);

    /** Другой участник гонки. */
    static final class Ghost {
        float x;
        float y;
        float z;
        boolean slide;
        boolean air;
        boolean out;
        int slot;
        String name;
    }

    final List<Ghost> ghosts = new ArrayList<>();
    private static final float[] I = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    private static final float[] R = new float[9];

    private void light() {
        MMesh.sun(-0.5F, 0.75F, -0.35F);
        float a = map == 1 ? 0.78F : 0.74F;
        MMesh.ambR = a;
        MMesh.ambG = a - (map == 0 ? 0.03F : 0.0F);
        MMesh.ambB = a + (map == 1 || map == 3 ? 0.1F : 0.05F);
        MMesh.sunR = map == 0 ? 0.42F : 0.32F;
        MMesh.sunG = 0.3F;
        MMesh.sunB = map == 0 ? 0.18F : 0.26F;
    }

    private static void flat(MMesh m, float x0, float z0, float x1, float z1, float y, int col) {
        m.quad(x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0, col, 0);
    }

    private void build(int to) {
        if (map == to) {
            return;
        }
        map = to;
        int[] p = PAL[map];
        for (int v = 0; v < VARIANTS; v++) {
            MMesh m = new MMesh();
            Random d = new Random(100 + v * 17 + map);
            // земля режется на куски: большие треугольники у самой камеры дрожали бы
            for (int k = 0; k < 4; k++) {
                float z0 = k * 3.0F;
                float z1 = z0 + 3.02F;
                flat(m, -22, z0, -2.6F, z1, -0.12F, p[3]);
                flat(m, 2.6F, z0, 22, z1, -0.12F, p[3]);
                flat(m, -2.6F, z0, 2.6F, z1, -0.06F, k % 2 == 0 ? p[4] : MArt.mixc(p[4], 0xFFFFFF, 0.05F));
            }
            for (int l = 0; l < 3; l++) {
                float cx = RunTrack.laneX(l);
                for (float z = 0.2F; z < CHUNK; z += 1.5F) {
                    flat(m, cx - 0.62F, z, cx + 0.62F, z + 0.34F, -0.035F, p[5]);
                }
                for (int s = -1; s <= 1; s += 2) {
                    m.box(cx + s * 0.42F - 0.04F, -0.05F, 0, cx + s * 0.42F + 0.04F, 0.02F, CHUNK, p[6], 0, MMesh.NO_BOTTOM);
                }
            }
            for (int side = -1; side <= 1; side += 2) {
                decorate(m, d, side, v);
            }
            m.finish();
            chunks[v] = m;
        }
        int[][] col = {{0xE2705C, 0x5C8FD9, 0x59B98A, 0xE8B44A}, {0xD94FA0, 0x4F8CE8, 0x38C0B0, 0x9A62E0},
                {0xF08AB4, 0x8FD0F0, 0xB8E08A, 0xF7D774}, {0xC85A68, 0x4C7AB0, 0x5C9A80, 0xD89050}};
        for (int c = 0; c < 4; c++) {
            for (int n = 0; n < 4; n++) {
                trains[c][n] = train(7.0F + n * 3.5F, col[map][c]);
            }
        }
        // препятствия
        MMesh b = new MMesh();
        int red = map == 1 ? 0xFF4FA8 : map == 2 ? 0xE86A8C : 0xE2554F;
        for (int s = -1; s <= 1; s += 2) {
            b.box(s * 0.62F - 0.06F, 0, 0.1F, s * 0.62F + 0.06F, 0.55F, 0.4F, 0x6A6888, 0);
        }
        for (int k = 0; k < 5; k++) {
            b.box(-0.72F + k * 0.288F, 0.34F, 0.14F, -0.72F + (k + 1) * 0.288F, 0.68F, 0.36F, k % 2 == 0 ? red : 0xFFFFFF, 0);
        }
        b.finish();
        props[0] = b;
        MMesh h = new MMesh();
        for (int s = -1; s <= 1; s += 2) {
            h.box(s * 0.74F - 0.06F, 0, 0.18F, s * 0.74F + 0.06F, 2.25F, 0.32F, 0x6A6888, 0);
        }
        for (int k = 0; k < 6; k++) {
            h.box(-0.68F + k * 0.227F, 0.92F, 0.12F, -0.68F + (k + 1) * 0.227F, 1.75F, 0.38F, k % 2 == 0 ? 0xF7C948 : 0x3A3450, 0);
        }
        h.box(-0.2F, 1.75F, 0.2F, 0.2F, 1.95F, 0.3F, 0xFFF4C0, 0);
        h.finish();
        props[1] = h;
        MMesh k = new MMesh();
        int box = map == 2 ? 0xB48ADE : map == 1 ? 0x5648A8 : 0x7AA05A;
        k.box(-0.7F, 0, 0, 0.7F, 1.9F, 1.35F, box, 0, MMesh.NO_BOTTOM);
        k.box(-0.74F, 1.9F, -0.04F, 0.74F, 2.08F, 1.39F, MArt.mixc(box, 0, 0.25F), 0);
        k.box(-0.55F, 0.35F, -0.03F, 0.55F, 1.55F, 0.0F, MArt.mixc(box, 0xFFFFFF, 0.2F), 0);
        k.box(-0.4F, 0.9F, -0.05F, 0.4F, 1.02F, -0.02F, 0xFFFFFF, 0);
        k.box(-0.06F, 0.55F, -0.05F, 0.06F, 1.35F, -0.02F, 0xFFFFFF, 0);
        k.finish();
        props[2] = k;
        ramp = new MMesh();
        float L = RunTrack.RAMP;
        float H = RunTrack.ROOF;
        ramp.quad(-0.7F, 0.0F, 0, -0.7F, H, L, 0.7F, H, L, 0.7F, 0.0F, 0, 0xF2B24C, 0);
        ramp.tri(-0.7F, 0, 0, -0.7F, 0, L, -0.7F, H, L, 0xC98A34, 0);
        ramp.tri(0.7F, 0, 0, 0.7F, H, L, 0.7F, 0, L, 0xC98A34, 0);
        for (int s = 1; s < 5; s++) {
            float z = s * L / 5;
            float y = H * z / L + 0.015F;
            ramp.quad(-0.62F, y, z, -0.62F, y + H * 0.14F / L, z + 0.14F, 0.62F, y + H * 0.14F / L, z + 0.14F, 0.62F, y, z, 0xFFF0C8, 0);
        }
        ramp.finish();
        fishMesh = new MMesh();
        fishMesh.box(-0.17F, -0.1F, -0.05F, 0.1F, 0.1F, 0.05F, 0xFFC93C, 0);
        fishMesh.tri(0.08F, 0, -0.01F, 0.25F, 0.14F, -0.01F, 0.25F, -0.14F, -0.01F, 0xF59A2A, 0);
        fishMesh.tri(0.08F, 0, 0.01F, 0.25F, -0.14F, 0.01F, 0.25F, 0.14F, 0.01F, 0xF59A2A, 0);
        fishMesh.box(-0.12F, 0.01F, -0.065F, -0.07F, 0.06F, 0.065F, 0x3A3034, 0);
        fishMesh.finish();
        bonus[RunTrack.MAGNET] = bonusMesh(0xE2554F, new float[][]{{-0.2F, -0.18F, -0.08F, 0.2F}, {0.08F, -0.18F, 0.2F, 0.2F}, {-0.2F, -0.18F, 0.2F, -0.05F}});
        bonus[RunTrack.SHIELD] = bonusMesh(0x3CC08A, new float[][]{{-0.18F, -0.02F, 0.18F, 0.2F}, {-0.1F, -0.2F, 0.1F, -0.02F}});
        bonus[RunTrack.ROCKET] = bonusMesh(0x5C7AE8, new float[][]{{-0.07F, -0.14F, 0.07F, 0.16F}, {-0.03F, 0.16F, 0.03F, 0.23F}, {-0.17F, -0.2F, -0.07F, -0.04F}, {0.07F, -0.2F, 0.17F, -0.04F}});
        bonus[RunTrack.DOUBLE] = bonusMesh(0xA05CD8, new float[][]{{-0.2F, 0.06F, -0.02F, 0.18F}, {0.02F, 0.06F, 0.2F, 0.18F}, {-0.2F, -0.18F, -0.02F, -0.06F}, {0.02F, -0.18F, 0.2F, -0.06F}});
        bonus[RunTrack.SOCK] = bonusMesh(0xF08AB4, new float[][]{{-0.1F, -0.04F, 0.06F, 0.22F}, {-0.1F, -0.18F, 0.18F, -0.04F}});
        bonus[RunTrack.BOARD] = bonusMesh(0x3CB4A0, new float[][]{{-0.22F, -0.04F, 0.22F, 0.06F}, {-0.16F, -0.14F, -0.08F, -0.06F}, {0.08F, -0.14F, 0.16F, -0.06F}});
        bonus[RunTrack.YARN] = bonusMesh(0xE0609A, new float[][]{{-0.14F, -0.14F, 0.14F, 0.14F}, {0.12F, -0.22F, 0.2F, -0.12F}});
        bonus[RunTrack.SLOWMO] = bonusMesh(0x4FA8E8, new float[][]{{-0.03F, -0.02F, 0.03F, 0.18F}, {-0.03F, -0.02F, 0.15F, 0.04F}, {-0.2F, -0.22F, 0.2F, -0.18F}});
        // препятствия босса и арка
        pile = new MMesh();
        int[] sockCol = {0xF08AB4, 0x7CC8F0, 0xF7D774, 0x9FE0B8, 0xFFFFFF};
        Random pr = new Random(7);
        for (int i = 0; i < 9; i++) {
            float px = -0.55F + pr.nextFloat() * 1.1F;
            float pz = 0.05F + pr.nextFloat() * 0.5F;
            float py = i < 5 ? 0 : 0.18F;
            int c = sockCol[i % sockCol.length];
            pile.box(px - 0.18F, py, pz - 0.08F, px + 0.18F, py + 0.22F, pz + 0.08F, c, 0);
            pile.box(px + 0.1F, py, pz - 0.08F, px + 0.22F, py + 0.12F, pz + 0.2F, MArt.mixc(c, 0, 0.15F), 0);
        }
        pile.finish();
        roller = new MMesh();
        roller.box(-0.36F, 0.0F, -0.2F, 0.36F, 0.72F, 0.2F, 0xE0609A, 0);
        roller.box(-0.36F, 0.16F, -0.36F, 0.36F, 0.56F, 0.36F, 0xE0609A, 0);
        roller.box(-0.2F, 0.0F, -0.36F, 0.2F, 0.72F, 0.36F, 0xE0609A, 0);
        roller.box(-0.38F, 0.3F, -0.38F, 0.38F, 0.36F, 0.38F, 0xFFB0D0, 0);
        roller.box(-0.03F, 0.0F, -0.38F, 0.03F, 0.74F, 0.38F, 0xFFB0D0, 0);
        roller.finish();
        dust = new MMesh();
        for (int i = 0; i < 7; i++) {
            float dx = -0.66F + i * 0.22F;
            float dh = 1.9F + (i % 3) * 0.3F;
            dust.box(dx - 0.13F, 0, 0.1F + (i % 2) * 0.12F, dx + 0.13F, dh, 0.5F + (i % 2) * 0.12F, i % 2 == 0 ? 0xB8AEC4 : 0xA49AB4, 0);
        }
        dust.box(-0.7F, 0.6F, 0.2F, 0.7F, 1.4F, 0.45F, 0x9A90AA, 0);
        dust.finish();
        gate = new MMesh();
        int gc = 0xF2C94C;
        for (int sd = -1; sd <= 1; sd += 2) {
            gate.box(sd * 0.78F - 0.1F, 0, 0, sd * 0.78F + 0.1F, 2.2F, 0.25F, gc, 0);
            gate.box(sd * 0.78F - 0.14F, 0, -0.04F, sd * 0.78F + 0.14F, 0.2F, 0.29F, MArt.mixc(gc, 0, 0.3F), 0);
        }
        gate.box(-0.9F, 2.2F, -0.02F, 0.9F, 2.45F, 0.27F, gc, 0);
        gate.box(-0.45F, 2.45F, 0.02F, 0.45F, 2.95F, 0.22F, 0x6A3E9A, 0);
        gate.box(-0.08F, 2.52F, 0.0F, 0.08F, 2.88F, 0.03F, 0xFFF4B0, 0);
        gate.box(-0.2F, 2.78F, 0.0F, 0.2F, 2.86F, 0.03F, 0xFFF4B0, 0);
        gate.box(-0.68F, 0.02F, 0.05F, 0.68F, 2.18F, 0.2F, 0x8A5CE0, 0);
        gate.finish();
        sock = new MMesh();
        sock.box(-0.12F, -0.2F, -0.08F, 0.12F, 0.2F, 0.08F, 0xF08AB4, 0);
        sock.box(-0.12F, -0.2F, 0.08F, 0.12F, -0.04F, 0.3F, 0xF08AB4, 0);
        sock.box(-0.13F, 0.12F, -0.09F, 0.13F, 0.2F, 0.09F, 0xFFFFFF, 0);
        sock.finish();
        skate = new MMesh();
        skate.box(-0.24F, 0.08F, -0.48F, 0.24F, 0.13F, 0.48F, 0x3CB4A0, 0);
        skate.box(-0.2F, 0.13F, -0.4F, 0.2F, 0.14F, 0.4F, 0x2A2440, 0);
        for (int sz = -1; sz <= 1; sz += 2) {
            skate.box(-0.22F, 0.0F, sz * 0.3F - 0.05F, -0.14F, 0.08F, sz * 0.3F + 0.05F, 0xFFF4B0, 0);
            skate.box(0.14F, 0.0F, sz * 0.3F - 0.05F, 0.22F, 0.08F, sz * 0.3F + 0.05F, 0xFFF4B0, 0);
        }
        skate.finish();
        goldFish = new MMesh();
        goldFish.box(-0.2F, -0.12F, -0.06F, 0.12F, 0.12F, 0.06F, 0xFFD23F, 0);
        goldFish.tri(0.1F, 0, -0.01F, 0.3F, 0.17F, -0.01F, 0.3F, -0.17F, -0.01F, 0xFFF4B0, 0);
        goldFish.tri(0.1F, 0, 0.01F, 0.3F, -0.17F, 0.01F, 0.3F, 0.17F, 0.01F, 0xFFF4B0, 0);
        goldFish.box(-0.14F, 0.01F, -0.075F, -0.08F, 0.07F, 0.075F, 0x3A3034, 0);
        goldFish.finish();
        chest = new MMesh();
        chest.box(-0.32F, -0.22F, -0.22F, 0.32F, 0.1F, 0.22F, 0xA8693A, 0);
        chest.box(-0.34F, 0.1F, -0.24F, 0.34F, 0.26F, 0.24F, 0x7A4A2A, 0);
        chest.box(-0.35F, 0.04F, -0.25F, 0.35F, 0.12F, 0.25F, 0xF2C94C, 0);
        chest.box(-0.07F, -0.06F, -0.26F, 0.07F, 0.12F, -0.23F, 0xFFF4B0, 0);
        chest.finish();
        buildVacuum();
    }

    private static MMesh bonusMesh(int col, float[][] icon) {
        MMesh m = new MMesh();
        m.box(-0.3F, -0.3F, -0.1F, 0.3F, 0.3F, 0.1F, col, 0);
        m.box(-0.36F, -0.22F, -0.07F, 0.36F, 0.22F, 0.07F, col, 0);
        for (float[] q : icon) {
            m.box(q[0], q[1], -0.125F, q[2], q[3], -0.1F, 0xFFFFFF, 0);
        }
        m.finish();
        return m;
    }

    private void buildVacuum() {
        vacuum = new MMesh();
        int body = 0x4A3C6E;
        // круглый корпус из трёх перекрещенных брусков
        vacuum.box(-1.05F, 0.18F, -0.55F, 1.05F, 0.68F, 0.55F, body, 0);
        vacuum.box(-0.55F, 0.18F, -1.0F, 0.55F, 0.68F, 1.0F, body, 0);
        vacuum.box(-0.84F, 0.19F, -0.8F, 0.84F, 0.67F, 0.8F, body, 0);
        vacuum.box(-0.75F, 0.68F, -0.65F, 0.75F, 0.82F, 0.65F, 0x6A589C, 0);
        vacuum.box(-0.3F, 0.82F, -0.3F, 0.3F, 0.9F, 0.3F, 0x2C2444, 0);
        vacuum.box(-0.1F, 0.9F, -0.1F, 0.1F, 1.0F, 0.1F, 0xFF4040, 0);
        // злые глазки на крышке смотрят вперёд и назад: камера видит спину
        for (int s = -1; s <= 1; s += 2) {
            vacuum.box(s * 0.4F - 0.2F, 0.46F, -1.03F, s * 0.4F + 0.2F, 0.62F, -0.99F, 0xFFD23F, 0);
            vacuum.box(s * 0.4F - 0.06F, 0.46F, -1.05F, s * 0.4F + 0.06F, 0.57F, -1.03F, 0xB02020, 0);
            vacuum.box(s * 0.4F - 0.24F, 0.62F, -1.06F, s * 0.4F + 0.02F * s, 0.68F, -1.0F, 0x1C1430, 0);
        }
        // зубастая щётка спереди
        vacuum.box(-0.62F, 0.14F, 0.92F, 0.62F, 0.34F, 1.06F, 0x1C1430, 0);
        for (int k = 0; k < 6; k++) {
            vacuum.box(-0.56F + k * 0.2F, 0.22F, 1.06F, -0.46F + k * 0.2F, 0.34F, 1.08F, 0xFFFFFF, 0);
        }
        vacuum.finish();
        brush = new MMesh();
        brush.box(-0.5F, 0.0F, -0.04F, 0.5F, 0.07F, 0.04F, 0xF7C948, 0);
        brush.box(-0.04F, 0.0F, -0.5F, 0.04F, 0.07F, 0.5F, 0xF7C948, 0);
        brush.finish();
    }

    private static MMesh train(float len, int col) {
        MMesh m = new MMesh();
        float h = RunTrack.ROOF;
        int dark = MArt.mixc(col, 0, 0.3F);
        int seg = Math.max(2, Math.round(len / 3.5F));
        float s = len / seg;
        for (int i = 0; i < seg; i++) {
            float a = i * s;
            float b = a + s;
            m.box(-0.7F, 0.28F, a, 0.7F, h - 0.1F, b, col, 0, MMesh.NO_BOTTOM);
            m.box(-0.62F, h - 0.1F, a, 0.62F, h, b, MArt.mixc(col, 0xFFFFFF, 0.45F), 0, MMesh.NO_BOTTOM);
            for (int side = -1; side <= 1; side += 2) {
                m.box(side * 0.71F - 0.012F, 0.82F, a + 0.4F, side * 0.71F + 0.012F, 1.2F, b - 0.4F, 0xBFE6FF, 0);
                m.box(side * 0.705F - 0.01F, 0.5F, a, side * 0.705F + 0.01F, 0.62F, b, 0xFFF0C8, 0);
                m.box(side * 0.55F - 0.12F, 0.0F, a + 0.5F, side * 0.55F + 0.12F, 0.3F, a + 1.1F, 0x2E2A40, 0);
                m.box(side * 0.55F - 0.12F, 0.0F, b - 1.1F, side * 0.55F + 0.12F, 0.3F, b - 0.5F, 0x2E2A40, 0);
            }
        }
        // лобовая часть
        m.box(-0.52F, 0.78F, -0.03F, 0.52F, 1.24F, 0.0F, 0x2E3858, 0);
        m.box(-0.58F, 0.4F, -0.05F, -0.34F, 0.58F, -0.02F, 0xFFF4B0, 0);
        m.box(0.34F, 0.4F, -0.05F, 0.58F, 0.58F, -0.02F, 0xFFF4B0, 0);
        m.box(-0.72F, 0.24F, -0.06F, 0.72F, 0.34F, 0.0F, dark, 0);
        m.finish();
        return m;
    }

    private void decorate(MMesh m, Random d, int side, int variant) {
        float s = side;
        switch (map) {
            case 0 -> {   // депо: забор, склады, краны, ёлки
                for (float z = 0; z < CHUNK; z += 2) {
                    m.box(s * 3.2F - 0.05F, -0.1F, z, s * 3.2F + 0.05F, 0.6F, z + 0.12F, 0x7A5646, 0, MMesh.NO_BOTTOM);
                }
                m.box(s * 3.2F - 0.03F, 0.35F, 0, s * 3.2F + 0.03F, 0.45F, CHUNK, 0xA07868, 0);
                for (int i = 0; i < 2; i++) {
                    float z = 0.8F + i * 6;
                    float x = s * (5.4F + d.nextFloat() * 2);
                    int c = new int[]{0xD98A6A, 0xB06A7A, 0x8A7AA8, 0xC9A070}[d.nextInt(4)];
                    float h = 1.4F + d.nextFloat() * 2.2F;
                    m.box(x - 1.2F, -0.1F, z, x + 1.2F, h, z + 3.6F, c, 0, MMesh.NO_BOTTOM);
                    m.box(x - 1.35F, h, z - 0.15F, x + 1.35F, h + 0.22F, z + 3.75F, MArt.mixc(c, 0, 0.3F), 0);
                    for (int w = 0; w < 3; w++) {
                        m.box(x - s * 1.23F - 0.02F, h * 0.45F, z + 0.4F + w * 1.1F, x - s * 1.23F + 0.02F, h * 0.75F, z + 1.0F + w * 1.1F, 0xFFE49A, 0);
                    }
                }
                if (variant == 2) {
                    m.box(s * 4.0F - 0.12F, -0.1F, 5, s * 4.0F + 0.12F, 4.2F, 5.25F, 0xE8B44A, 0);
                    m.box(Math.min(s * 4.0F, s * 1.8F), 4.0F, 5, Math.max(s * 4.0F, s * 1.8F), 4.2F, 5.25F, 0xE8B44A, 0);
                }
                MArt.pine(m, s * (9 + d.nextFloat() * 6), -0.12F, d.nextFloat() * CHUNK, 1.4F, 0x5C7A6A);
            }
            case 1 -> {   // неон: небоскрёбы с окнами и вывески
                for (int i = 0; i < 3; i++) {
                    float z = i * 4.0F + 0.3F;
                    float x = s * (5.0F + d.nextFloat() * 3);
                    float h = 3.0F + d.nextFloat() * 6;
                    int c = new int[]{0x2A2460, 0x342A74, 0x221C52}[d.nextInt(3)];
                    m.box(x - 1.3F, -0.1F, z, x + 1.3F, h, z + 3.1F, c, 0, MMesh.NO_BOTTOM);
                    int glow = new int[]{0x5FE8F0, 0xFF5CC8, 0xFFE27A, 0x9CFF8A}[d.nextInt(4)];
                    for (float y = 0.8F; y < h - 0.4F; y += 1.1F) {
                        for (int w = 0; w < 3; w++) {
                            if (d.nextFloat() < 0.6F) {
                                m.box(x - s * 1.32F - 0.02F, y, z + 0.35F + w * 0.9F, x - s * 1.32F + 0.02F, y + 0.45F, z + 0.85F + w * 0.9F, glow, 0);
                            }
                        }
                    }
                    m.box(x - 1.34F, h, z - 0.03F, x + 1.34F, h + 0.08F, z + 3.13F, glow, 0);
                }
                for (float z = 1; z < CHUNK; z += 4) {
                    m.box(s * 3.1F - 0.05F, -0.1F, z, s * 3.1F + 0.05F, 1.7F, z + 0.1F, 0x6A5AB8, 0);
                    m.box(s * 3.1F - 0.2F, 1.7F, z - 0.15F, s * 3.1F + 0.2F, 1.9F, z + 0.25F, side < 0 ? 0x5FE8F0 : 0xFF5CC8, 0);
                }
            }
            case 2 -> {   // конфетный парк: деревья, леденцы, домики
                for (int i = 0; i < 3; i++) {
                    float z = i * 4.0F + d.nextFloat() * 2;
                    float x = s * (3.7F + d.nextFloat() * 2.2F);
                    if (d.nextBoolean()) {
                        MArt.roundTree(m, x, -0.12F, z, 1.0F + d.nextFloat() * 0.5F, d.nextBoolean() ? 0xF7A8C4 : 0x8FD89A);
                    } else {
                        m.box(x - 0.08F, -0.1F, z, x + 0.08F, 1.6F, z + 0.16F, 0xFFFFFF, 0);
                        int c = new int[]{0xF08AB4, 0x8FD0F0, 0xF7D774}[d.nextInt(3)];
                        m.box(x - 0.65F, 1.6F, z - 0.05F, x + 0.65F, 2.6F, z + 0.2F, c, 0);
                        m.box(x - 0.35F, 1.85F, z - 0.09F, x + 0.35F, 2.35F, z + 0.24F, 0xFFFFFF, 0);
                    }
                }
                MArt.farHouse(m, s * (10 + d.nextFloat() * 4), -0.12F, 3 + d.nextFloat() * 6, 3.4F, 3.4F, 2.6F, 0xFFE6D4, 0xE8809C);
                for (float z = 0.4F; z < CHUNK; z += 0.9F) {
                    m.box(s * 2.95F - 0.07F, -0.1F, z, s * 2.95F + 0.07F, 0.4F, z + 0.35F, ((int) (z * 10 / 9)) % 2 == 0 ? 0xF08AB4 : 0xFFFFFF, 0);
                }
            }
            default -> {   // зима: ели в снегу, домики с огоньками
                for (int i = 0; i < 4; i++) {
                    float z = i * 3.0F + d.nextFloat() * 2;
                    float x = s * (3.6F + d.nextFloat() * 4);
                    float k = 0.8F + d.nextFloat() * 0.8F;
                    MArt.pine(m, x, -0.12F, z, k, 0x4C8A7A);
                    MArt.snowCap(m, x, -0.12F, z, k);
                }
                if (variant % 2 == 0) {
                    MArt.farHouse(m, s * (10 + d.nextFloat() * 3), -0.12F, 6, 3.6F, 3.6F, 2.8F, 0xB0705C, 0xF4FAFF);
                }
                for (float z = 0; z < CHUNK; z += 1.6F) {
                    m.box(s * 3.0F - 0.2F, -0.12F, z, s * 3.0F + 0.2F, 0.14F + 0.1F * (float) Math.sin(z * 3), z + 1.2F, 0xFFFFFF, 0, MMesh.NO_BOTTOM);
                }
            }
        }
    }

    private MMesh[] cat(int slot, int fur, int hat) {
        int key = fur * 64 + hat;
        if (catKey[slot] != key) {
            catKey[slot] = key;
            cats[slot] = KArt.animal(KArt.CAT, KArt.furOf(KArt.CAT, fur), hat, KArt.BACKPACK, RunColors.PLAYER[slot] & 0xFFFFFF);
        }
        return cats[slot];
    }

    void burst(float x, float y, float z, int n, int col) {
        for (int i = 0; i < n && bits.size() < 160; i++) {
            Bit b = new Bit();
            b.x = x;
            b.y = y;
            b.z = z;
            b.vx = (rnd.nextFloat() - 0.5F) * 4;
            b.vy = rnd.nextFloat() * 3;
            b.vz = rnd.nextFloat() * 5;
            b.life = 0.3F + rnd.nextFloat() * 0.5F;
            b.col = col;
            bits.add(b);
        }
    }

    private void drawAt(MMesh m, float x, float y, float z) {
        m.draw(r, I, x, y, z, 1, 1, 1, 1.0F, MRaster.CULL);
    }

    /** slot — цвет игрока; menu — камера смотрит на котика сбоку. */
    void render(RunGame g, int mapId, int w, int h, float dt, int slot, int fur, int hat, boolean menu) {
        t += dt;
        int old = map;
        if (old != mapId) {
            map = mapId;
            light();
            map = old;
        }
        build(mapId);
        light();
        float k = Math.min(1.0F, dt * 7.0F);
        camX += (g.x * 0.55F - camX) * k;
        float wantY = 3.15F + g.y * 0.75F;
        camY += (wantY - camY) * Math.min(1.0F, dt * 5.0F);
        camZ = g.z - back;
        int[] p = PAL[map];
        r.skyTop = p[0];
        r.skyMid = p[1];
        r.fogC = p[2];
        r.fogStart = 28;
        r.fogEnd = 66;
        if (g.inSecret(g.z + 6)) {
            // в секретном проходе — фиолетово-золотое небо и туман ближе
            r.skyTop = 0x1E1040;
            r.skyMid = 0x6A3E9A;
            r.fogC = 0x4A2C78;
            r.fogStart = 18;
            r.fogEnd = 52;
        } else if (g.bossT > 0) {
            r.skyMid = MArt.mixc(p[1], 0xFF4040, 0.25F + 0.1F * (float) Math.sin(t * 4));
        }
        r.far = 70;
        float fov = (h > w * 0.75F ? 80 : 66) + (g.turboT > 0 || g.rocket > 0 ? 9 : 0);
        float yaw = menu ? -0.12F : -camX * 0.03F;
        float sh = g.stumble > 0 ? (float) Math.sin(t * 60) * g.stumble * 0.12F : 0;
        r.begin(w, h, camX + sh, camY, camZ, yaw, menu ? 0.28F : 0.33F, fov);
        int first = (int) Math.floor((camZ - 2) / CHUNK);
        for (int c = first; c < first + 8; c++) {
            if (r.sphere(0, 1, c * CHUNK + CHUNK / 2, 26)) {
                int v = Math.floorMod(c * 7 + (c >> 2), VARIANTS);
                drawAt(chunks[v], 0, 0, c * CHUNK);
            }
        }
        // дальние горы и светило едут вместе с камерой
        for (int i = -4; i <= 4; i++) {
            if (i != 0) {
                float x = i * 9.0F + (i < 0 ? -4 : 4);
                float zz = camZ + 62;
                float hh = 6 + Math.floorMod(i * 37, 7);
                MRig.dot(r, x, hh * 0.1F, zz, hh * 0.45F, MArt.mixc(p[2], p[0], 0.28F), 1, 0);
            }
        }
        for (RunTrack.Obstacle o : g.track.obstacles) {
            float s = o.start(g.z);
            if (g.smashed(o) || s + o.len < camZ || s - RunTrack.RAMP > camZ + 66) {
                continue;
            }
            float x = RunTrack.laneX(o.lane);
            if (o.kind == RunTrack.TRAIN) {
                int n = Math.max(0, Math.min(3, Math.round((o.len - 7.0F) / 3.5F)));
                drawAt(trains[o.color][n], x, 0, s);
                if (o.ramp) {
                    drawAt(ramp, x, 0, s - RunTrack.RAMP);
                }
                if (o.moving) {
                    // мигающий сигнал: вагон едет навстречу
                    if (((int) (t * 6) & 1) == 0) {
                        MRig.dot(r, x, RunTrack.ROOF + 0.35F, s + 0.2F, 0.17F, 0xFF3838, 1, 0);
                    }
                    MRig.dot(r, x - 0.46F, 0.49F, s - 0.1F, 0.14F, 0xFFFFFF, 1, 0);
                    MRig.dot(r, x + 0.46F, 0.49F, s - 0.1F, 0.14F, 0xFFFFFF, 1, 0);
                }
            } else if (o.kind == RunTrack.PILE) {
                drawAt(pile, x, 0, s);
            } else if (o.kind == RunTrack.ROLLER) {
                MMesh.rotYXZ(R, 0, -t * 9, 0);
                roller.draw(r, R, x, 0.0F, s + 0.3F, 1, 1, 1, 1.0F, MRaster.CULL);
            } else if (o.kind == RunTrack.DUSTWALL) {
                MMesh.rotYXZ(R, (float) Math.sin(t * 3 + s) * 0.05F, 0, 0);
                dust.draw(r, R, x, 0, s, 1.0F + 0.04F * (float) Math.sin(t * 7 + s), 1, 1, 1.0F, MRaster.CULL);
                if (rnd.nextFloat() < dt * 12) {
                    burst(x + (rnd.nextFloat() - 0.5F) * 1.2F, 1.0F + rnd.nextFloat(), s, 1, 0xC8BED6);
                }
            } else if (o.kind == RunTrack.GATE) {
                drawAt(gate, x, 0, s);
                for (int q = 0; q < 8; q++) {
                    float a = t * 2 + q * 0.785F;
                    MRig.dot(r, x + (float) Math.cos(a) * 0.6F, 1.1F + (float) Math.sin(a) * 0.9F, s + 0.15F, 0.05F, 0xFFF4B0, 1, 0);
                }
            } else {
                drawAt(props[o.kind], x, 0, s);
            }
        }
        // снаряды босса: носок летит дугой от пылесоса, на земле мигает метка
        for (RunGame.Shot bs : g.shots) {
            float fk = 1.0F - bs.t / bs.total;
            for (int ln = 0; ln < 2; ln++) {
                int l = ln == 0 ? bs.lane : bs.lane2;
                if (l < 0) {
                    continue;
                }
                float tx = RunTrack.laneX(l);
                boolean on = ((int) (t * 10) & 1) == 0;
                float rr = 0.35F + 0.35F * fk;
                for (int q = 0; q < 14; q++) {
                    float a = q * 0.449F + t * 2;
                    MRig.dot(r, tx + (float) Math.cos(a) * rr, 0.05F, bs.z + 0.3F + (float) Math.sin(a) * rr, 0.1F, on ? 0xFF3030 : 0xFFE060, 1, 0);
                }
                // красный луч над местом падения
                for (int q = 0; q < 9; q++) {
                    MRig.dot(r, tx, 0.3F + q * 0.45F, bs.z + 0.3F, 0.07F + 0.05F * fk, on ? 0xFF4040 : 0xFF9090, 1, 0);
                }
                if (bs.kind != RunTrack.DUSTWALL) {
                    float sx0 = g.x * 0.7F;
                    float sz0 = g.z - g.vacuumGap;
                    float px = sx0 + (tx - sx0) * fk;
                    float pz = sz0 + (bs.z - sz0) * fk;
                    float py = 1.0F + (float) Math.sin(fk * Math.PI) * 6.0F;
                    MMesh.rotYXZ(R, t * 6, t * 9, 0);
                    sock.draw(r, R, px, py, pz, 2.4F, 2.4F, 2.4F, 1.1F, MRaster.CULL);
                    if (rnd.nextFloat() < dt * 40) {
                        burst(px, py, pz - 0.4F, 1, 0xFFB0D0);
                    }
                } else if (fk > 0.3F) {
                    // стена пыли поднимается
                    for (int q = 0; q < 6; q++) {
                        MRig.dot(r, tx + (q - 2.5F) * 0.25F, fk * 2.0F * ((q * 37 % 10) / 10.0F), bs.z + 0.3F, 0.12F, 0xB8AEC4, 1, 0);
                    }
                }
            }
        }
        // секретный проход: тоннель с фонариками
        if (g.secretFrom >= 0) {
            float a0 = Math.max(g.secretFrom, camZ - 2);
            float a1 = Math.min(g.secretTo + 4, camZ + 60);
            for (float zz = (float) Math.ceil(a0 / 3.0F) * 3.0F; zz < a1; zz += 3.0F) {
                int arch = ((int) (zz / 3)) % 2 == 0 ? 0x6A3E9A : 0x4A2C78;
                drawAt(tunnelSeg(arch), 0, 0, zz);
                boolean lamp = ((int) (zz / 3)) % 2 == 0;
                if (lamp) {
                    MRig.dot(r, -2.4F, 3.3F, zz + 0.2F, 0.16F, ((int) (t * 3 + zz) % 4) == 0 ? 0xFFFFFF : 0xFFD86A, 1, 0);
                    MRig.dot(r, 2.4F, 3.3F, zz + 0.2F, 0.16F, 0xFFD86A, 1, 0);
                }
            }
        }
        for (RunTrack.Item c : g.track.items) {
            if (g.taken(c) || c.z < camZ + 1 || c.z > camZ + 55) {
                continue;
            }
            float x = RunTrack.laneX(c.lane);
            if (c.kind == RunTrack.COIN) {
                MRig.item(r, fishMesh, x, c.y + 0.07F * (float) Math.sin(t * 5 + c.z), c.z, t * 3.5F + c.z * 0.4F, 1.0F, 1.25F);
            } else if (c.kind == RunTrack.GOLD) {
                MRig.item(r, goldFish, x, c.y + 0.1F * (float) Math.sin(t * 5 + c.z), c.z, t * 4.5F + c.z * 0.4F, 1.35F, 1.4F);
                if (((int) (t * 8 + c.z) & 3) == 0) {
                    MRig.dot(r, x + (float) Math.sin(t * 9 + c.z) * 0.3F, c.y + 0.3F, c.z, 0.04F, 0xFFFFFF, 1, 0);
                }
            } else if (c.kind == RunTrack.CHEST) {
                MRig.item(r, chest, x, c.y + 0.1F * (float) Math.sin(t * 3), c.z, (float) Math.sin(t * 2) * 0.4F, 1.4F, 1.3F);
                for (int q = 0; q < 8; q++) {
                    float a = t * 2.5F + q * 0.785F;
                    MRig.dot(r, x + (float) Math.cos(a) * 0.7F, c.y + (float) Math.sin(a) * 0.7F, c.z, 0.05F, 0xFFD23F, 1, 0);
                }
            } else {
                float yy = c.y + 0.12F * (float) Math.sin(t * 4);
                MRig.item(r, bonus[c.kind], x, yy, c.z, (float) Math.sin(t * 2.5F) * 0.5F, 1.1F, 1.2F);
                for (int q = 0; q < 6; q++) {
                    float a = t * 3 + q * 1.047F;
                    MRig.dot(r, x + (float) Math.cos(a) * 0.55F, yy + (float) Math.sin(a) * 0.55F, c.z, 0.035F, 0xFFFFFF, 1, 0);
                }
            }
        }
        if (g.mode == RunGame.RACE) {
            float f = RunGame.RACE_LENGTH + 0.5F;
            if (f > camZ && f < camZ + 66) {
                for (int i = 0; i < 12; i++) {
                    float x = -2.4F + i * 0.4F + 0.2F;
                    for (int j = 0; j < 2; j++) {
                        MRig.dot(r, x, 2.7F + j * 0.4F, f, 0.2F, (i + j) % 2 == 0 ? 0xFFFFFF : 0x302840, 1, 0);
                    }
                }
                for (int s = -1; s <= 1; s += 2) {
                    for (float y = 0; y < 2.6F; y += 0.3F) {
                        MRig.dot(r, s * 2.55F, y, f, 0.12F, 0xF2C94C, 1, 0);
                    }
                }
            }
        }
        for (Ghost o : ghosts) {
            if (o.z < camZ + 0.6F || o.z > camZ + 55 || o.out) {
                continue;
            }
            runner(cat(o.slot, o.slot + 1, 0), o.x, o.y, o.z, o.slide, o.air, 0, 0.92F, false);
        }
        // котик
        boolean blink = g.invuln > 0 && !g.over && ((int) (t * 14) & 1) == 0;
        float shadowY = g.floorAt(g.lane, g.z, g.y);
        MRig.shadow(r, g.x, shadowY, g.z, 0.38F, 0.44F, 0, Math.max(0.2F, 1.0F - (g.y - shadowY) * 0.35F));
        if (!blink && !(g.caught && g.vacuumGap < 0.3F)) {
            if (g.rocket > 0) {
                // коробка-ракета
                MRig.item(r, bonus[RunTrack.ROCKET], g.x, g.y + 0.2F, g.z - 0.1F, 0, 1.2F, 1.2F);
                burst(g.x, g.y, g.z - 0.5F, 1, ((int) (t * 20) & 1) == 0 ? 0xFFB030 : 0xFFF080);
            }
            float lift = g.board > 0 && g.slide <= 0 ? 0.14F : 0.0F;
            if (lift > 0) {
                MMesh.rotYXZ(R, 0, 0, (RunTrack.laneX(g.lane) - g.x) * -0.2F);
                skate.draw(r, R, g.x, g.y, g.z, 1, 1, 1, 1.0F, MRaster.CULL);
            }
            runner(cat(slot, fur, hat), g.x, g.y + lift, g.z, g.slide > 0, !g.grounded && g.rocket <= 0,
                    g.stumble > 0 ? (float) Math.sin(t * 25) * 0.4F : (RunTrack.laneX(g.lane) - g.x) * -0.12F, 1.08F, g.over && g.success);
        }
        // след за котиком
        if (trail > 0 && trail < TRAIL.length && !g.over && g.countdown <= 0 && rnd.nextFloat() < dt * 40) {
            int[] tc = TRAIL[trail];
            burst(g.x + (rnd.nextFloat() - 0.5F) * 0.3F, g.y + 0.25F, g.z - 0.4F, 1, tc[rnd.nextInt(tc.length)]);
        }
        if (g.yarnT > 0) {
            // клубок укатился, пылесос гонится за ним
            float yz = g.z - 9.0F;
            MMesh.rotYXZ(R, 0, t * 8, 0);
            roller.draw(r, R, (float) Math.sin(t * 2) * 2.0F, 0.0F, yz, 0.6F, 0.6F, 0.6F, 1.0F, MRaster.CULL);
        }
        if (g.shield) {
            for (int q = 0; q < 14; q++) {
                float a = t * 2.5F + q * 0.449F;
                MRig.dot(r, g.x + (float) Math.cos(a) * 0.62F, g.y + 0.6F + 0.5F * (float) Math.sin(a * 2), g.z + (float) Math.sin(a) * 0.5F, 0.04F, 0x9CFFD0, 1, 0);
            }
        }
        if (g.magnet > 0) {
            for (int q = 0; q < 8; q++) {
                float a = -t * 4 + q * 0.785F;
                MRig.dot(r, g.x + (float) Math.cos(a) * 0.8F, g.y + 0.5F, g.z + (float) Math.sin(a) * 0.8F, 0.045F, 0xFF7068, 1, 0);
            }
        }
        // пылесос: догоняет снизу кадра
        float gap = g.vacuumGap;
        if (gap < 4.2F) {
            float vz = g.z - gap - 0.25F;
            float vx = g.x * 0.7F + (float) Math.sin(t * 4) * 0.25F + (gap > 1.2F ? 0.95F * (g.x > 0.3F ? -1 : 1) : 0);
            boolean angry = g.bossT > 0;
            float s = angry ? 1.05F + 0.04F * (float) Math.sin(t * 14) : 0.82F;
            MMesh.rotYXZ(R, (float) Math.sin(t * 6) * 0.1F, 0, (float) Math.sin(t * 11) * 0.04F);
            vacuum.draw(r, R, vx, 0.02F, vz, s, s, s, angry ? 1.25F : 1.0F, MRaster.CULL);
            if (angry) {
                // красные глаза и пар
                for (int q = -1; q <= 1; q += 2) {
                    MRig.dot(r, vx + q * 0.42F, 0.62F * s, vz - 1.0F * s, 0.1F, ((int) (t * 8) & 1) == 0 ? 0xFF2020 : 0xFF8080, 1, 0);
                }
                if (rnd.nextFloat() < dt * 30) {
                    burst(vx + (rnd.nextFloat() - 0.5F), 1.0F, vz, 1, 0xFF6060);
                }
            }
            for (int q = -1; q <= 1; q += 2) {
                MRig.item(r, brush, vx + q * 0.82F, 0.05F, vz + 0.6F, t * 18 * q, 0.8F, 1.0F);
            }
            if (rnd.nextFloat() < dt * 25) {
                burst(vx, 0.2F, vz + 0.4F, 1, 0xD8D0E0);
            }
        }
        if (g.turboT > 0 || g.rocket > 0) {
            for (int i = 0; i < 12; i++) {
                float a = (t * 3.2F + i * 0.29F) % 1.0F;
                float x = (float) Math.sin(i * 2.4) * 2.6F;
                MRig.dot(r, x, 0.4F + (i % 5) * 0.55F, g.z + 12 - a * 15, 0.025F, 0xFFFFFF, 1, 0);
            }
        }
        if (map == 3) {
            for (int i = 0; i < 70; i++) {
                float x = (i * 1.73F + (float) Math.sin(t + i)) % 14 - 7;
                float y = 6 - ((t * (0.7F + (i % 5) * 0.12F) + i * 0.41F) % 6);
                float z = camZ + 2 + Math.floorMod((int) (i * 7.7F - g.z * 3), 240) / 10.0F;
                MRig.dot(r, x, y, z, 0.028F, 0xFFFFFF, 1, 0);
            }
        }
        for (int i = bits.size() - 1; i >= 0; i--) {
            Bit b = bits.get(i);
            b.life -= dt;
            b.vy -= 6 * dt;
            b.x += b.vx * dt;
            b.y = Math.max(0, b.y + b.vy * dt);
            b.z += b.vz * dt;
            if (b.life <= 0) {
                bits.remove(i);
            } else {
                MRig.dot(r, b.x, b.y, b.z, 0.055F * Math.min(1, b.life * 3), b.col, 1, 0);
            }
        }
    }

    private final MMesh[] tunnel = new MMesh[2];
    private final int[] tunnelCol = {-1, -1};

    private MMesh tunnelSeg(int col) {
        int k = col == 0x6A3E9A ? 0 : 1;
        if (tunnelCol[k] != col) {
            tunnelCol[k] = col;
            MMesh m = new MMesh();
            int dark = MArt.mixc(col, 0, 0.35F);
            for (int sd = -1; sd <= 1; sd += 2) {
                // стена, золотой плинтус и арка-колонна в начале сегмента
                m.box(sd * 2.9F - 0.2F, -0.1F, 0, sd * 2.9F + 0.2F, 5.4F, 3.02F, dark, 0);
                m.box(sd * 2.7F - 0.05F, -0.1F, 0, sd * 2.7F + 0.05F, 0.25F, 3.02F, 0xF2C94C, 0);
                m.box(sd * 2.62F - 0.16F, -0.1F, 0, sd * 2.62F + 0.16F, 5.0F, 0.35F, col, 0);
                // кристаллы на стене
                for (int q = 0; q < 2; q++) {
                    float cz = 0.9F + q * 1.2F;
                    float cy = 1.2F + ((k + q) % 2) * 1.4F;
                    m.box(sd * 2.68F - 0.04F, cy, cz, sd * 2.68F + 0.04F, cy + 0.5F, cz + 0.3F, q == 0 ? 0x7CF0FF : 0xFF7AD8, 0);
                }
            }
            m.box(-2.9F, 5.0F, 0, 2.9F, 5.3F, 0.35F, col, 0);
            m.box(-1.0F, 4.7F, 0.05F, 1.0F, 5.0F, 0.3F, 0xF2C94C, 0);
            m.box(-3.1F, 5.4F, 0, 3.1F, 5.6F, 3.02F, MArt.mixc(dark, 0, 0.3F), 0);
            m.finish();
            tunnel[k] = m;
        }
        return tunnel[k];
    }

    private void runner(MMesh[] parts, float x, float y, float z, boolean slide, boolean air, float roll, float scale, boolean cheer) {
        if (slide) {
            // подкат: котик ложится на спину и скользит лапами вперёд
            MMesh.rotYXZ(R, 0, -1.25F, 0);
            parts[0].draw(r, R, x, y + 0.32F, z + 0.1F, scale, scale, scale, 1.0F, MRaster.CULL);
            MMesh.rotYXZ(R, 0, -0.25F, 0);
            parts[1].draw(r, R, x, y + 0.2F, z - 0.55F, scale, scale, scale, 1.0F, MRaster.CULL);
            MMesh.rotYXZ(R, 0, -1.5F, 0);
            for (int s = -1; s <= 1; s += 2) {
                parts[s < 0 ? 4 : 5].draw(r, R, x + s * 0.13F, y + 0.18F, z + 0.45F, scale, scale, scale, 1.0F, MRaster.CULL);
            }
            return;
        }
        int pose = cheer ? MRig.CHEER : air ? MRig.CHEER : MRig.STAND;
        MRig.draw(r, parts, x, y, z, 0, z * 3.1F, air || cheer ? 0 : 1.15F, pose, t, roll, scale);
    }
}
