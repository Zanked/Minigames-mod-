package com.example.miniconsole.movers;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 3D-арена «Хлопушек»: пол и украшения запечены один раз, стены, коробки, призы и котики рисуются каждый кадр. */
final class BoomView {
    /** Палитра карты: пол (две клетки), стены (бок и верх), коробка (бок и ремень), земля вокруг, небо. */
    private static final int[][] PAL = {
            {0xA9DB86, 0x9CD27C, 0xC9C3D9, 0xEDEAF6, 0xDDA66A, 0xB97B48, 0x7DBB70, 0x8FC3F2},
            {0xDCEEFA, 0xD0E6F6, 0x8FB4E0, 0xFFFFFF, 0xE8B48A, 0xC4805E, 0xB9D3EA, 0x7FA6D8},
            {0xA9A6BC, 0x9E9BB2, 0x6E6A8C, 0xF2C94C, 0xC98B5E, 0x7A5646, 0x57536E, 0x6A668A},
            {0x514A86, 0x484179, 0x8E7BD6, 0xC9B8FF, 0xE27CB0, 0xA94E86, 0x2C2752, 0x1E1A40},
            {0xFFE3C4, 0xF9D3B4, 0xB9745C, 0xFFF4E4, 0xF2A0BE, 0xD66B92, 0xE9B9A0, 0xF7C9D6},
            {0x4E7A56, 0x46704E, 0x5A5470, 0x8A84A8, 0x9A7A56, 0x6A4A32, 0x24382A, 0x10162A},
            {0xB8B4C4, 0xAEAABC, 0x5E5A74, 0x9A96B0, 0xC98B5E, 0x7A5646, 0x45415C, 0x5A5A7A},
            {0xFFE8A8, 0xF8DC98, 0x7CC4E2, 0xD8F2FF, 0xF2A0BE, 0xD66B92, 0x9FDDA8, 0x9CD8F8}};
    /** Конфетти моих взрывов по стилю (0 — обычное, последний — легендарное «Золото»). */
    static final int[][] STYLE = {{}, {0xFF5A1F, 0xFF9A2A, 0xFFD23F}, {0xA8E8FF, 0xFFFFFF, 0x6FB8FF}, {0xFF5C9A, 0xFF9AC4, 0xFFFFFF},
            {0x5FE8F0, 0xFF5CC8, 0x9CFF8A}, {0xFFE27A, 0xFFFFFF, 0xC8A0FF}, {0xFFD23F, 0xFFF4B0, 0xE8A020}};
    int myStyle;
    int myHat;
    private static final int[] FUR = {0, 1, 2, 3};
    private static final float PITCH = 1.02F;

    final MRaster r = new MRaster();
    private final MMesh ground = new MMesh();
    private MMesh wall;
    private MMesh crate;
    private MMesh bomb;
    private MMesh crown;
    private MMesh ringMark;
    private final MMesh[] items = new MMesh[BoomGame.ITEMS];
    private MMesh bombSticky;
    private MMesh pistonBlock;
    private MMesh spring;
    private final MMesh[] vacs = new MMesh[5];
    private int catHat = -1;
    private final MMesh[][] cats = new MMesh[4][];
    private int builtMap = -1;
    private BoomGame builtFor;
    private int catSkin = -1;
    float t;
    private float camX;
    private float camY;
    private float camZ;
    private int fitW;
    private int fitH;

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
    private final Random rnd = new Random(5);
    private final byte[] lastGrid = new byte[BoomGame.N];
    private final boolean[] lastFlame = new boolean[BoomGame.N];
    private final boolean[] lastAlive = new boolean[4];
    float shake;

    private static void light() {
        MMesh.sun(-0.4F, 0.82F, -0.4F);
        MMesh.ambR = 0.74F;
        MMesh.ambG = 0.73F;
        MMesh.ambB = 0.8F;
        MMesh.sunR = 0.36F;
        MMesh.sunG = 0.33F;
        MMesh.sunB = 0.26F;
    }

    static int floorColor(int map) {
        return PAL[map][0];
    }

    static int wallColor(int map) {
        return PAL[map][2];
    }

    private void build(BoomGame g, int mySkin) {
        light();
        if (builtFor != g || catSkin != mySkin || catHat != myHat) {
            builtFor = g;
            catSkin = mySkin;
            catHat = myHat;
            for (int i = 0; i < 4; i++) {
                int fur = Math.floorMod(FUR[i] + mySkin, KArt.CAT_FUR.length);
                int hat = i == meSlot ? Math.max(0, Math.min(MArt.HAT_NAME.length - 1, myHat)) : 0;
                cats[i] = KArt.animal(KArt.CAT, KArt.furOf(KArt.CAT, fur), hat, KArt.BACKPACK, RunColors.PLAYER[i] & 0xFFFFFF);
            }
            System.arraycopy(g.grid, 0, lastGrid, 0, BoomGame.N);
            bits.clear();
            builtMap = -1;
        }
        if (builtMap == g.map) {
            return;
        }
        builtMap = g.map;
        int[] p = PAL[g.map];
        ground.count = 0;
        ground.quad(-14, -0.32F, -12, -14, -0.32F, 24, 29, -0.32F, 24, 29, -0.32F, -12, p[6], 0);
        ground.box(-0.15F, -0.32F, -0.15F, BoomGame.W + 0.15F, -0.02F, BoomGame.H + 0.15F, p[2], 0, MMesh.NO_BOTTOM);
        for (int z = 0; z < BoomGame.H; z++) {
            for (int x = 0; x < BoomGame.W; x++) {
                int c = g.grid[BoomGame.idx(x, z)];
                int col = p[(x + z) & 1];
                if (c == BoomGame.ICE) {
                    col = (x + z) % 2 == 0 ? 0xA8E0FF : 0x9AD4FA;
                } else if (c >= BoomGame.BELT_L && c <= BoomGame.BELT_D) {
                    col = 0x4E4A66;
                }
                flat(x, z, x + 1, z + 1, 0.0F, col);
                if (c == BoomGame.ICE && (x * 7 + z * 3) % 4 == 0) {
                    flat(x + 0.2F, z + 0.6F, x + 0.55F, z + 0.68F, 0.004F, 0xFFFFFF);
                }
                if (c == BoomGame.PORTAL) {
                    flat(x + 0.08F, z + 0.08F, x + 0.92F, z + 0.92F, 0.006F, 0x5FE0E8);
                    flat(x + 0.22F, z + 0.22F, x + 0.78F, z + 0.78F, 0.008F, 0x2A2060);
                }
                if (g.map == BoomGame.MAP_PISTONS && BoomGame.pistonGroup(BoomGame.idx(x, z)) >= 0) {
                    // плита поршня: жёлто-чёрные полосы по краю
                    flat(x + 0.04F, z + 0.04F, x + 0.96F, z + 0.96F, 0.004F, 0x3A3850);
                    for (int k = 0; k < 4; k++) {
                        flat(x + 0.08F + k * 0.22F, z + 0.06F, x + 0.18F + k * 0.22F, z + 0.16F, 0.006F, 0xF2C94C);
                        flat(x + 0.08F + k * 0.22F, z + 0.84F, x + 0.18F + k * 0.22F, z + 0.94F, 0.006F, 0xF2C94C);
                    }
                    flat(x + 0.3F, z + 0.3F, x + 0.7F, z + 0.7F, 0.006F, 0x8A86A8);
                }
                if (c == BoomGame.SPRING) {
                    flat(x + 0.06F, z + 0.06F, x + 0.94F, z + 0.94F, 0.004F, 0x2E2A44);
                }
                if (g.map == 0 && c == BoomGame.FLOOR && (x * 5 + z * 11) % 13 == 0) {
                    flat(x + 0.25F, z + 0.3F, x + 0.33F, z + 0.38F, 0.004F, 0xFFFFFF);
                    flat(x + 0.65F, z + 0.7F, x + 0.73F, z + 0.78F, 0.004F, 0xF7D774);
                }
            }
        }
        // украшения вокруг арены
        Random d = new Random(11 + g.map);
        for (int i = 0; i < 46; i++) {
            float x = -5.0F + d.nextFloat() * (BoomGame.W + 10);
            float z = -3.0F + d.nextFloat() * (BoomGame.H + 9);
            if (x > -1.3F && x < BoomGame.W + 1.3F && z > -1.3F && z < BoomGame.H + 1.3F) {
                continue;
            }
            float k = z < 0 ? 0.55F : 0.8F + d.nextFloat() * 0.5F;
            switch (g.map) {
                case 0 -> MArt.roundTree(ground, x, -0.32F, z, k, i % 2 == 0 ? 0x6FB874 : 0x8FD08A);
                case 1 -> {
                    MArt.pine(ground, x, -0.32F, z, k, 0x5C9A8C);
                    MArt.snowCap(ground, x, -0.32F, z, k);
                }
                case 2 -> {
                    ground.box(x - 0.5F * k, -0.32F, z - 0.5F * k, x + 0.5F * k, 0.5F * k, z + 0.5F * k, i % 2 == 0 ? 0x8A86A8 : 0xC98B5E, 0, MMesh.NO_BOTTOM);
                    ground.box(x - 0.15F, 0.5F * k, z - 0.15F, x + 0.15F, 1.1F * k, z + 0.15F, 0xF2C94C, 0, MMesh.NO_BOTTOM);
                }
                case 3 -> {
                    float h = 0.4F + d.nextFloat() * 1.2F;
                    ground.pyramid(x, -0.32F, z, 0.35F * k, h, i % 2 == 0 ? 0x8E7BD6 : 0x5FE0E8, 0);
                }
                case BoomGame.MAP_DARK -> {
                    MArt.roundTree(ground, x, -0.32F, z, k, i % 2 == 0 ? 0x2E5A3A : 0x3A6A46);
                    if (i % 5 == 0) {
                        ground.box(x - 0.05F, 1.6F * k, z - 0.05F, x + 0.05F, 1.7F * k, z + 0.05F, 0xFFF4A0, 0);
                    }
                }
                case BoomGame.MAP_PISTONS -> {
                    ground.box(x - 0.5F * k, -0.32F, z - 0.5F * k, x + 0.5F * k, 0.6F * k, z + 0.5F * k, i % 2 == 0 ? 0x6E6A8C : 0x8A86A8, 0, MMesh.NO_BOTTOM);
                    ground.box(x - 0.2F, 0.6F * k, z - 0.2F, x + 0.2F, 0.7F * k, z + 0.2F, 0xF2C94C, 0, MMesh.NO_BOTTOM);
                    ground.box(x - 0.08F, 0.7F * k, z - 0.08F, x + 0.08F, 1.6F * k, z + 0.08F, 0x5E5A74, 0, MMesh.NO_BOTTOM);
                }
                case BoomGame.MAP_SPRINGS -> {
                    // воздушные шарики
                    int c = i % 3 == 0 ? 0xF08AB4 : i % 3 == 1 ? 0x7CC4E2 : 0xF7D774;
                    ground.box(x - 0.01F, -0.32F, z - 0.01F, x + 0.01F, 1.4F * k, z + 0.01F, 0xFFFFFF, 0);
                    ground.box(x - 0.3F * k, 1.4F * k, z - 0.3F * k, x + 0.3F * k, 2.1F * k, z + 0.3F * k, c, 0);
                }
                default -> {
                    // леденцы на палочках
                    ground.box(x - 0.06F, -0.32F, z - 0.06F, x + 0.06F, 0.8F * k, z + 0.06F, 0xFFFFFF, 0, MMesh.NO_BOTTOM);
                    int c = i % 3 == 0 ? 0xF08AB4 : i % 3 == 1 ? 0x9FE0B8 : 0xF7D774;
                    ground.box(x - 0.42F * k, 0.8F * k, z - 0.12F, x + 0.42F * k, 1.5F * k, z + 0.12F, c, 0);
                    ground.box(x - 0.24F * k, 0.98F * k, z - 0.14F, x + 0.24F * k, 1.32F * k, z + 0.14F, 0xFFFFFF, 0);
                }
            }
        }
        ground.finish();
        ground.bake();

        wall = new MMesh();
        wall.box(-0.5F, 0.0F, -0.5F, 0.5F, 0.55F, 0.5F, p[2], 0, MMesh.NO_BOTTOM);
        wall.box(-0.4F, 0.55F, -0.4F, 0.4F, 0.66F, 0.4F, p[3], 0, MMesh.NO_BOTTOM);
        wall.finish();
        crate = new MMesh();
        crate.box(-0.42F, 0.0F, -0.42F, 0.42F, 0.62F, 0.42F, p[4], 0, MMesh.NO_BOTTOM);
        crate.box(-0.44F, 0.24F, -0.44F, 0.44F, 0.36F, 0.44F, p[5], 0, MMesh.NO_BOTTOM);
        crate.box(-0.07F, 0.0F, -0.445F, 0.07F, 0.64F, 0.445F, p[5], 0, MMesh.NO_BOTTOM);
        crate.finish();

        // хлопушка: пузатая бутылочка с бантиком и фитилём
        bomb = new MMesh();
        bomb.box(-0.24F, 0.04F, -0.24F, 0.24F, 0.46F, 0.24F, 0xE8508A, 0);
        bomb.box(-0.3F, 0.12F, -0.18F, 0.3F, 0.38F, 0.18F, 0xE8508A, 0);
        bomb.box(-0.18F, 0.12F, -0.3F, 0.18F, 0.38F, 0.3F, 0xE8508A, 0);
        bomb.box(-0.31F, 0.21F, -0.31F, 0.31F, 0.29F, 0.31F, 0xFFE27A, 0);
        bomb.box(-0.12F, 0.46F, -0.12F, 0.12F, 0.56F, 0.12F, 0x6C5AA8, 0);
        bomb.box(-0.025F, 0.56F, -0.025F, 0.025F, 0.72F, 0.025F, 0xFFFFFF, 0);
        bomb.finish();
        crown = new MMesh();
        crown.box(-0.2F, 0.0F, -0.2F, 0.2F, 0.12F, 0.2F, 0xF7C948, 0);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                crown.pyramid(sx * 0.14F, 0.12F, sz * 0.14F, 0.06F, 0.18F, 0xF7C948, 0);
            }
        }
        crown.box(-0.05F, 0.03F, -0.22F, 0.05F, 0.1F, -0.2F, 0xE2554F, 0);
        crown.finish();
        ringMark = new MMesh();
        for (int i = 0; i < 12; i++) {
            float a0 = (float) (i * Math.PI / 6);
            float a1 = (float) ((i + 1) * Math.PI / 6);
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            ringMark.quad(c0 * 0.34F, 0, s0 * 0.34F, c1 * 0.34F, 0, s1 * 0.34F, c1 * 0.46F, 0, s1 * 0.46F, c0 * 0.46F, 0, s0 * 0.46F, 0xFFFFFF, 0);
        }
        ringMark.finish();
        int[] ic = {0, 0xE8508A, 0xF5923B, 0x4FB8F0, 0x9A6AC8, 0x59C98A, 0xE8E8F8, 0xF7C948, 0x7BD84A, 0xE2554F, 0xF0A040, 0xB8D8F0};
        for (int i = 1; i < BoomGame.ITEMS; i++) {
            items[i] = itemMesh(i, ic[i]);
        }
        bombSticky = new MMesh();
        bombSticky.box(-0.24F, 0.04F, -0.24F, 0.24F, 0.46F, 0.24F, 0x6CC84A, 0);
        bombSticky.box(-0.3F, 0.12F, -0.18F, 0.3F, 0.38F, 0.18F, 0x6CC84A, 0);
        bombSticky.box(-0.18F, 0.12F, -0.3F, 0.18F, 0.38F, 0.3F, 0x6CC84A, 0);
        bombSticky.box(-0.31F, 0.21F, -0.31F, 0.31F, 0.29F, 0.31F, 0xC8FF8A, 0);
        bombSticky.box(-0.12F, 0.46F, -0.12F, 0.12F, 0.56F, 0.12F, 0x3A7A2A, 0);
        bombSticky.box(-0.025F, 0.56F, -0.025F, 0.025F, 0.72F, 0.025F, 0xFFFFFF, 0);
        bombSticky.box(0.18F, 0.0F, -0.1F, 0.34F, 0.06F, 0.08F, 0x8AE85A, 0);
        bombSticky.finish();
        pistonBlock = new MMesh();
        pistonBlock.box(-0.48F, 0.0F, -0.48F, 0.48F, 0.6F, 0.48F, 0x5E5A74, 0, MMesh.NO_BOTTOM);
        pistonBlock.box(-0.4F, 0.6F, -0.4F, 0.4F, 0.7F, 0.4F, 0xF2C94C, 0, MMesh.NO_BOTTOM);
        pistonBlock.box(-0.2F, 0.7F, -0.2F, 0.2F, 0.74F, 0.2F, 0x3A3850, 0, MMesh.NO_BOTTOM);
        pistonBlock.finish();
        spring = new MMesh();
        for (int k = 0; k < 3; k++) {
            spring.box(-0.3F, 0.05F + k * 0.1F, -0.3F, 0.3F, 0.09F + k * 0.1F, 0.3F, 0xC9C3D9, 0);
        }
        spring.box(-0.38F, 0.32F, -0.38F, 0.38F, 0.4F, 0.38F, 0xFF6FA8, 0);
        spring.box(-0.2F, 0.4F, -0.2F, 0.2F, 0.42F, 0.2F, 0xFFFFFF, 0);
        spring.finish();
        int[] vc = {0x6A589C, 0xD84A5A, 0x8A8AA0, 0x4A9A5A, 0xE8B43A};
        for (int t = 0; t < 5; t++) {
            vacs[t] = vacuumMesh(t, vc[t]);
        }
    }

    /** Робот-пылесос «Волн»: круглый корпус, глаза, у толстяка броня, у бомбардира хлопушка, у короля — корона. */
    private static MMesh vacuumMesh(int type, int col) {
        MMesh m = new MMesh();
        float s = type == BoomGame.EN_FAT ? 1.25F : type == BoomGame.EN_BOSS ? 1.6F : type == BoomGame.EN_FAST ? 0.85F : 1.0F;
        m.box(-0.36F * s, 0.04F, -0.2F * s, 0.36F * s, 0.3F * s, 0.2F * s, col, 0);
        m.box(-0.2F * s, 0.04F, -0.36F * s, 0.2F * s, 0.3F * s, 0.36F * s, col, 0);
        m.box(-0.3F * s, 0.05F, -0.3F * s, 0.3F * s, 0.29F * s, 0.3F * s, col, 0);
        m.box(-0.26F * s, 0.3F * s, -0.26F * s, 0.26F * s, 0.36F * s, 0.26F * s, MArt.mixc(col, 0xFFFFFF, 0.3F), 0);
        // злые глазки смотрят вперёд (+z)
        for (int q = -1; q <= 1; q += 2) {
            m.box(q * 0.12F * s - 0.06F * s, 0.16F * s, 0.33F * s, q * 0.12F * s + 0.06F * s, 0.24F * s, 0.37F * s, 0xFFE060, 0);
            m.box(q * 0.12F * s - 0.03F * s, 0.17F * s, 0.37F * s, q * 0.12F * s + 0.03F * s, 0.22F * s, 0.38F * s, 0x701010, 0);
        }
        m.box(-0.18F * s, 0.05F, 0.36F * s, 0.18F * s, 0.1F * s, 0.4F * s, 0x1C1430, 0);
        if (type == BoomGame.EN_FAT) {
            m.box(-0.38F * s, 0.12F, -0.38F * s, 0.38F * s, 0.18F, 0.38F * s, 0xC9C3D9, 0);
        } else if (type == BoomGame.EN_BOMBER) {
            m.box(-0.1F, 0.36F * s, -0.1F, 0.1F, 0.56F * s, 0.1F, 0xE8508A, 0);
            m.box(-0.02F, 0.56F * s, -0.02F, 0.02F, 0.66F * s, 0.02F, 0xFFFFFF, 0);
        } else if (type == BoomGame.EN_BOSS) {
            m.box(-0.18F * s, 0.36F * s, -0.18F * s, 0.18F * s, 0.44F * s, 0.18F * s, 0xF7C948, 0);
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sz = -1; sz <= 1; sz += 2) {
                    m.pyramid(sx * 0.13F * s, 0.44F * s, sz * 0.13F * s, 0.05F * s, 0.14F * s, 0xF7C948, 0);
                }
            }
        } else if (type == BoomGame.EN_FAST) {
            m.box(-0.04F, 0.36F * s, -0.3F * s, 0.04F, 0.46F * s, 0.0F, 0xFFFFFF, 0);
        } else {
            m.box(-0.04F, 0.36F * s, -0.04F, 0.04F, 0.44F * s, 0.04F, 0xFF4040, 0);
        }
        m.finish();
        return m;
    }

    /** Плоский квадрат лицом вверх. */
    private void flat(float x0, float z0, float x1, float z1, float y, int col) {
        ground.quad(x0, y, z0, x0, y, z1, x1, y, z1, x1, y, z0, col, 0);
    }

    private static MMesh itemMesh(int kind, int col) {
        MMesh m = new MMesh();
        if (kind == BoomGame.I_COIN) {
            m.box(-0.2F, 0.05F, -0.06F, 0.2F, 0.45F, 0.06F, col, 0);
            m.box(-0.26F, 0.13F, -0.05F, 0.26F, 0.37F, 0.05F, col, 0);
            m.box(-0.07F, 0.14F, -0.075F, 0.07F, 0.36F, 0.075F, 0xFFF0B0, 0);
            m.finish();
            return m;
        }
        m.box(-0.28F, 0.0F, -0.28F, 0.28F, 0.12F, 0.28F, col, 0);
        int w = 0xFFFFFF;
        // значок сверху виден камере: рисуем плоскими брусками
        switch (kind) {
            case BoomGame.I_BOMB -> {
                bar(m, -0.14F, -0.16F, 0.14F, 0.08F, w);
                bar(m, -0.04F, 0.08F, 0.04F, 0.2F, w);
            }
            case BoomGame.I_FIRE -> {
                bar(m, -0.05F, -0.2F, 0.05F, 0.2F, w);
                bar(m, -0.2F, -0.05F, 0.2F, 0.05F, w);
            }
            case BoomGame.I_SPEED -> {
                bar(m, -0.18F, -0.14F, -0.08F, 0.14F, w);
                bar(m, -0.08F, -0.06F, 0.02F, 0.06F, w);
                bar(m, 0.04F, -0.14F, 0.12F, 0.14F, w);
                bar(m, 0.12F, -0.06F, 0.2F, 0.06F, w);
            }
            case BoomGame.I_KICK -> {
                bar(m, -0.12F, -0.12F, 0.2F, -0.01F, w);
                bar(m, -0.12F, -0.01F, 0.01F, 0.18F, w);
            }
            case BoomGame.I_SHIELD -> {
                bar(m, -0.16F, -0.02F, 0.16F, 0.18F, w);
                bar(m, -0.09F, -0.18F, 0.09F, -0.02F, w);
            }
            case BoomGame.I_STICKY -> {
                // капля
                bar(m, -0.04F, 0.08F, 0.04F, 0.2F, w);
                bar(m, -0.1F, -0.04F, 0.1F, 0.08F, w);
                bar(m, -0.14F, -0.18F, 0.14F, -0.04F, w);
            }
            case BoomGame.I_REMOTE -> {
                // пульт с антенной
                bar(m, -0.1F, -0.18F, 0.1F, 0.08F, w);
                bar(m, 0.02F, 0.08F, 0.06F, 0.22F, w);
                m.box(-0.04F, 0.125F, -0.1F, 0.04F, 0.16F, -0.02F, 0xFF3030, 0);
            }
            case BoomGame.I_GLOVE -> {
                bar(m, -0.14F, -0.18F, 0.12F, 0.06F, w);
                bar(m, -0.14F, 0.06F, -0.08F, 0.2F, w);
                bar(m, -0.05F, 0.06F, 0.01F, 0.22F, w);
                bar(m, 0.04F, 0.06F, 0.1F, 0.2F, w);
                bar(m, 0.12F, -0.1F, 0.2F, 0.02F, w);
            }
            case BoomGame.I_MIRROR -> {
                bar(m, -0.04F, -0.2F, 0.04F, 0.2F, w);
                bar(m, -0.12F, -0.12F, 0.12F, 0.12F, 0xDDEEFF);
                bar(m, -0.2F, -0.04F, 0.2F, 0.04F, w);
            }
            default -> {
                bar(m, -0.15F, -0.18F, 0.15F, 0.14F, w);
                bar(m, -0.09F, 0.14F, 0.09F, 0.2F, w);
                m.box(-0.09F, 0.125F, 0.0F, -0.03F, 0.15F, 0.07F, 0x403060, 0);
                m.box(0.03F, 0.125F, 0.0F, 0.09F, 0.15F, 0.07F, 0x403060, 0);
            }
        }
        m.finish();
        return m;
    }

    private static void bar(MMesh m, float x0, float z0, float x1, float z1, int col) {
        m.box(x0, 0.12F, z0, x1, 0.145F, z1, col, 0, MMesh.NO_BOTTOM);
    }

    /** Отодвигает камеру ровно настолько, чтобы вся арена помещалась в кадр любой формы. */
    private void fit(int w, int h) {
        if (w == fitW && h == fitH) {
            return;
        }
        fitW = w;
        fitH = h;
        float lo = 6.0F;
        float hi = 70.0F;
        float cx = BoomGame.W / 2.0F;
        float cz = BoomGame.H / 2.0F - 0.25F;
        float[] o = new float[3];
        for (int it = 0; it < 18; it++) {
            float d = (lo + hi) / 2;
            r.begin(w, h, cx, (float) Math.sin(PITCH) * d, cz - (float) Math.cos(PITCH) * d, 0, PITCH, 40);
            boolean ok = true;
            for (int k = 0; k < 8 && ok; k++) {
                float x = (k & 1) == 0 ? 0.1F : BoomGame.W - 0.1F;
                float z = (k & 2) == 0 ? 0.0F : BoomGame.H;
                float y = (k & 4) == 0 ? 0.0F : 0.75F;
                ok = r.project(x, y, z, o) && o[0] >= 1 && o[0] <= r.w - 1 && o[1] >= 1 && o[1] <= r.h - 1;
            }
            if (ok) {
                hi = d;
            } else {
                lo = d;
            }
        }
        camX = cx;
        camY = (float) Math.sin(PITCH) * hi;
        camZ = cz - (float) Math.cos(PITCH) * hi;
    }

    private void burst(float x, float y, float z, int n, int col, float power) {
        for (int i = 0; i < n && bits.size() < 220; i++) {
            Bit b = new Bit();
            b.x = x;
            b.y = y;
            b.z = z;
            b.vx = (rnd.nextFloat() - 0.5F) * power;
            b.vy = rnd.nextFloat() * power + 0.8F;
            b.vz = (rnd.nextFloat() - 0.5F) * power;
            b.life = 0.45F + rnd.nextFloat() * 0.5F;
            b.col = col != 0 ? col : CONFETTI[rnd.nextInt(CONFETTI.length)];
            bits.add(b);
        }
    }

    private static final int[] CONFETTI = {0xFF5C9A, 0xFFD23F, 0x4FD8F0, 0x8CE86A, 0xB98CFF, 0xFFFFFF};

    private void effects(BoomGame g, float dt) {
        for (int i = 0; i < BoomGame.N; i++) {
            float x = i % BoomGame.W + 0.5F;
            float z = i / BoomGame.W + 0.5F;
            boolean f = g.flame[i] > 0;
            if (f && !lastFlame[i]) {
                int[] st = g.flameBy[i] == meSlot && myStyle > 0 && myStyle < STYLE.length ? STYLE[myStyle] : null;
                burst(x, 0.3F, z, 4, st != null ? st[rnd.nextInt(st.length)] : 0, 3.0F);
                shake = Math.min(1.0F, shake + 0.12F);
            }
            lastFlame[i] = f;
            if (lastGrid[i] == BoomGame.CRATE && g.grid[i] != BoomGame.CRATE) {
                burst(x, 0.4F, z, 8, PAL[g.map][4], 3.2F);
            } else if (lastGrid[i] != BoomGame.WALL && g.grid[i] == BoomGame.WALL) {
                burst(x, 0.2F, z, 8, 0xE8E2F0, 3.0F);
                shake = Math.min(1.0F, shake + 0.3F);
            }
            lastGrid[i] = g.grid[i];
        }
        for (int i = 0; i < 4; i++) {
            BoomGame.Player p = g.players[i];
            if (lastAlive[i] && !p.alive) {
                burst(p.x, 0.5F, p.z, 22, RunColors.PLAYER[i] & 0xFFFFFF, 3.6F);
            }
            lastAlive[i] = p.alive;
        }
        for (int k = bits.size() - 1; k >= 0; k--) {
            Bit b = bits.get(k);
            b.life -= dt;
            b.vy -= 9.0F * dt;
            b.x += b.vx * dt;
            b.y = Math.max(0.04F, b.y + b.vy * dt);
            b.z += b.vz * dt;
            if (b.life <= 0) {
                bits.remove(k);
            }
        }
        shake = Math.max(0, shake - dt * 2.4F);
    }

    private int meSlot = -1;

    void render(BoomGame g, int w, int h, float dt, int mySkin, int me) {
        t += dt;
        if (meSlot != me) {
            meSlot = me;
            builtFor = null;
        }
        build(g, mySkin);
        light();
        effects(g, dt);
        fit(w, h);
        int[] p = PAL[g.map];
        r.skyTop = p[7];
        r.skyMid = MArt.mixc(p[7], 0xFFFFFF, 0.35F);
        r.fogC = p[6];
        r.fogStart = 60;
        r.fogEnd = 110;
        r.far = 120;
        float sx = (float) Math.sin(t * 57) * shake * 0.09F;
        float sy = (float) Math.cos(t * 49) * shake * 0.07F;
        r.begin(w, h, camX + sx, camY + sy, camZ, 0, PITCH, 40);
        lighting(g);
        ground.drawStatic(r, MRaster.CULL);
        // стрелки конвейеров бегут по ходу ленты
        for (int z = 1; z < BoomGame.H - 1; z++) {
            for (int x = 1; x < BoomGame.W - 1; x++) {
                int c = g.grid[BoomGame.idx(x, z)];
                if (c >= BoomGame.BELT_L && c <= BoomGame.BELT_D) {
                    int d = c - BoomGame.BELT_L + 1;
                    for (int k = 0; k < 2; k++) {
                        float u = (t * 1.3F + k * 0.5F) % 1.0F - 0.5F;
                        MRig.dot(r, x + 0.5F + BoomGame.DX[d] * u, 0.05F, z + 0.5F + BoomGame.DZ[d] * u, 0.07F, 0xF2C94C, 1, 0);
                    }
                } else if (c == BoomGame.PORTAL) {
                    for (int k = 0; k < 4; k++) {
                        float a = t * 3 + k * 1.57F;
                        MRig.dot(r, x + 0.5F + (float) Math.cos(a) * 0.32F, 0.12F + 0.08F * (float) Math.sin(a * 2), z + 0.5F + (float) Math.sin(a) * 0.32F, 0.05F, 0xBFFBFF, 1, 0);
                    }
                }
            }
        }
        for (int z = 0; z < BoomGame.H; z++) {
            for (int x = 0; x < BoomGame.W; x++) {
                int i = BoomGame.idx(x, z);
                int c = g.grid[i];
                float lit = Math.max(0.25F, light[i]);
                if (c == BoomGame.WALL && g.piston(i)) {
                    // поршень выезжает из пола
                    float up = Math.min(1.0F, (g.pistonT % BoomGame.PISTON_CYCLE) * 6.0F + 0.15F);
                    MMesh.rotYXZ(R, 0, 0, 0);
                    pistonBlock.draw(r, R, x + 0.5F, 0, z + 0.5F, 1, up, 1, lit, MRaster.CULL);
                } else if (c == BoomGame.WALL) {
                    // передняя кромка ниже, чтобы не заслоняла первый ряд
                    boolean front = z == 0;
                    MMesh.rotYXZ(R, 0, 0, 0);
                    wall.draw(r, R, x + 0.5F, 0, z + 0.5F, 1, front ? 0.5F : 1, 1, lit, MRaster.CULL);
                } else if (c == BoomGame.CRATE) {
                    MRig.item(r, crate, x + 0.5F, 0, z + 0.5F, 0, 1, lit);
                } else if (g.item[i] != 0 && g.item[i] < BoomGame.ITEMS && light[i] > 0.45F) {
                    float bob = 0.08F + 0.05F * (float) Math.sin(t * 4 + i);
                    MRig.item(r, items[g.item[i]], x + 0.5F, bob, z + 0.5F, g.item[i] == BoomGame.I_COIN ? t * 3 : 0, 1.05F, 1.1F * lit);
                }
                if (c == BoomGame.SPRING) {
                    float sq = 1.0F + 0.08F * (float) Math.sin(t * 6 + i);
                    MMesh.rotYXZ(R, 0, 0, 0);
                    spring.draw(r, R, x + 0.5F, 0, z + 0.5F, 1, sq, 1, lit, MRaster.CULL);
                }
                if (c == BoomGame.PISTON && g.map == BoomGame.MAP_PISTONS) {
                    // предупреждение: эта плита скоро выедет
                    int next = g.pistonT < 0 ? 0 : (g.pistonsOut() + 1) % 2;
                    float until = g.pistonT < 0 ? -g.pistonT : BoomGame.PISTON_CYCLE - g.pistonT % BoomGame.PISTON_CYCLE;
                    if (BoomGame.pistonGroup(i) == next && until < 0.9F && ((int) (t * 10) & 1) == 0) {
                        MRig.item(r, ringMark, x + 0.5F, 0.03F, z + 0.5F, 0, 1.0F, 1.0F);
                    }
                }
                if (g.flame[i] > 0) {
                    float k = g.flame[i] / BoomGame.FLAME;
                    float s = 0.18F + 0.28F * (float) Math.sin(Math.min(1.0F, k) * 2.4F);
                    flameBox(x + 0.5F, z + 0.5F, s * 1.5F, 0.08F, k > 0.5F ? 0xFF5C9A : 0xFF9AC4);
                    flameBox(x + 0.5F, z + 0.5F, s, 0.24F, 0xFFD23F);
                    flameBox(x + 0.5F, z + 0.5F, s * 0.5F, 0.4F, 0xFFFFE8);
                }
            }
        }
        for (int k = 0; k < 3; k++) {
            int c = g.nextFall(k);
            if (c >= 0 && ((int) (t * 8) & 1) == 0) {
                MRig.item(r, ringMark, c % BoomGame.W + 0.5F, 0.05F, c / BoomGame.W + 0.5F, 0, 1.0F, 1.0F);
            }
        }
        for (BoomGame.Bomb b : g.bombs) {
            float base = b.remote ? BoomGame.REMOTE_FUSE : BoomGame.FUSE;
            float hurry = b.remote ? 0.2F : 1.0F - Math.min(1.0F, Math.max(0.0F, b.fuse / base));
            float pulse = 1.0F + 0.12F * (float) Math.sin((base - b.fuse) * (7.0F + hurry * 12.0F));
            float by = 0;
            float bs = 1.0F;
            if (b.fly > 0) {
                float k = 1.0F - b.fly / BoomGame.THROW_TIME;
                by = (float) Math.sin(k * Math.PI) * 1.6F;
            } else if (b.stuck >= 0) {
                by = 1.15F;
                bs = 0.7F;
            }
            int bc = BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, (int) b.x)), Math.max(0, Math.min(BoomGame.H - 1, (int) b.z)));
            boolean seen = light[bc] > 0.45F || b.owner == meSlot;
            if (seen) {
                MRig.shadow(r, b.x, 0, b.z, 0.34F * bs, 0.34F * bs, 0, 0.9F);
                MMesh.rotYXZ(R, 0.4F + (b.fly > 0 ? t * 12 : 0), 0, 0);
                (b.sticky ? bombSticky : bomb).draw(r, R, b.x, by, b.z, pulse * bs, (2.0F - pulse) * bs, pulse * bs,
                        b.fuse < 0.6F && ((int) (t * 12) & 1) == 0 ? 1.5F : 1.0F, MRaster.CULL);
                if (b.remote) {
                    // антенна с мигающим огоньком вместо фитиля
                    MRig.dot(r, b.x, by + 0.82F * bs, b.z, 0.06F, ((int) (t * 5) & 1) == 0 ? 0xFF3030 : 0x601010, 1, 0);
                    MRig.dot(r, b.x, by + 0.68F * bs, b.z, 0.03F, 0xD0D0E0, 1, 0);
                }
            }
            if (!b.remote) {
                // искра фитиля видна даже в темноте
                MRig.dot(r, b.x + (float) Math.sin(t * 30) * 0.05F, by + 0.76F * (2.0F - pulse) * bs, b.z, 0.07F, ((int) (t * 16) & 1) == 0 ? 0xFFE060 : 0xFF7040, 1, 0);
            }
        }
        // пылесосы «Волн»
        for (BoomGame.Enemy e : g.enemies) {
            int ec = BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, (int) e.x)), Math.max(0, Math.min(BoomGame.H - 1, (int) e.z)));
            float lit = light[ec];
            if (lit < 0.45F) {
                // в темноте видны только глаза
                MRig.dot(r, e.x - 0.1F, 0.25F, e.z, 0.05F, 0xFFE060, 1, 0);
                MRig.dot(r, e.x + 0.1F, 0.25F, e.z, 0.05F, 0xFFE060, 1, 0);
                continue;
            }
            MRig.shadow(r, e.x, 0, e.z, 0.36F, 0.36F, 0, 0.8F);
            boolean flash = e.hurt > 0 && ((int) (t * 16) & 1) == 0;
            float wob = (float) Math.sin(e.t * 9) * 0.04F;
            MMesh.rotYXZ(R, e.yaw, 0, wob);
            vacs[Math.max(0, Math.min(4, e.type))].draw(r, R, e.x, 0, e.z, 1, 1, 1, flash ? 1.8F : lit, MRaster.CULL);
            if (e.type == BoomGame.EN_FAT || e.type == BoomGame.EN_BOSS) {
                for (int q = 0; q < e.hp; q++) {
                    MRig.dot(r, e.x - (e.hp - 1) * 0.07F + q * 0.14F, e.type == BoomGame.EN_BOSS ? 1.05F : 0.62F, e.z, 0.05F, 0xFF5050, 1, 0);
                }
            }
            if (rnd.nextFloat() < dt * 6) {
                burst(e.x, 0.1F, e.z, 1, 0xD8D0E0, 1.0F);
            }
        }
        if (g.crownCell >= 0) {
            float cx = g.crownCell % BoomGame.W + 0.5F;
            float cz = g.crownCell / BoomGame.W + 0.5F;
            MRig.item(r, crown, cx, 0.25F + 0.1F * (float) Math.sin(t * 3), cz, t * 2, 1.3F, 1.15F);
        }
        for (int i = 0; i < 4; i++) {
            BoomGame.Player pl = g.players[i];
            if (pl.spirit && !pl.alive) {
                // призрак: парит, светится, видно его везде
                float fy = 0.55F + 0.12F * (float) Math.sin(t * 3 + i);
                MRig.draw(r, cats[i], pl.x, fy, pl.z, pl.yaw, pl.walk, 0.3F, MRig.STAND, t, 0.0F, 0.9F);
                for (int k = 0; k < 6; k++) {
                    float a = t * 2 + k * 1.047F;
                    MRig.dot(r, pl.x + (float) Math.cos(a) * 0.35F, fy + 0.3F + (float) Math.sin(a * 2) * 0.2F, pl.z + (float) Math.sin(a) * 0.35F, 0.035F,
                            pl.blowCd <= 0 ? 0xBFFBFF : 0x8A84A4, 1, 0);
                }
                continue;
            }
            if (!pl.alive) {
                continue;
            }
            int pc = BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, (int) pl.x)), Math.max(0, Math.min(BoomGame.H - 1, (int) pl.z)));
            if (light[pc] < 0.45F && i != meSlot && !(g.mode == BoomGame.WAVES || g.mode == BoomGame.TEAMS && BoomGame.team(i) == BoomGame.team(Math.max(0, meSlot)))) {
                continue;
            }
            float jy = BoomGame.jumpHeight(pl);
            MRig.shadow(r, pl.x, 0, pl.z, 0.32F, 0.32F, 0, 0.9F);
            MMesh.rotYXZ(R, 0, 0, 0);
            int ring = RunColors.PLAYER[i] & 0xFFFFFF;
            for (int k = 0; k < (i == me ? 12 : 8); k++) {
                float a = k * 6.283F / (i == me ? 12 : 8) + t;
                MRig.dot(r, pl.x + (float) Math.cos(a) * 0.42F, 0.05F, pl.z + (float) Math.sin(a) * 0.42F, i == me ? 0.065F : 0.045F, ring, 1, 0);
            }
            boolean blink = pl.invuln > 0 && ((int) (t * 14) & 1) == 0;
            if (!blink) {
                MRig.draw(r, cats[i], pl.x, jy + (pl.ghost > 0 ? 0.18F + 0.06F * (float) Math.sin(t * 6) : 0.0F), pl.z, pl.yaw,
                        pl.walk, pl.moving ? 1.0F : 0.0F, g.phase != BoomGame.PLAY && g.phase != BoomGame.READY && (g.won(i) || g.winner == i) ? MRig.CHEER : MRig.STAND, t, 0.0F, 1.08F);
            }
            if (pl.shield) {
                for (int k = 0; k < 10; k++) {
                    float a = -t * 2 + k * 0.628F;
                    MRig.dot(r, pl.x + (float) Math.cos(a) * 0.46F, 0.45F + 0.25F * (float) Math.sin(a * 3), pl.z + (float) Math.sin(a) * 0.46F, 0.035F, 0x9CFFD0, 1, 0);
                }
            }
            if (g.crownHolder == i) {
                MRig.item(r, crown, pl.x, 1.36F, pl.z, t * 2, 0.9F, 1.15F);
            }
            if (pl.mirror) {
                for (int k = 0; k < 4; k++) {
                    float a = t * 3 + k * 1.57F;
                    MRig.dot(r, pl.x + (float) Math.cos(a) * 0.5F, 0.9F, pl.z + (float) Math.sin(a) * 0.5F, 0.05F, 0xE8F4FF, 1, 0);
                }
            }
        }
        // темнота «Тёмного сада»: пол вне света затемняется
        if (g.map == BoomGame.MAP_DARK && meSlot >= 0) {
            float[] v = flameQuad;
            for (int i = 0; i < BoomGame.N; i++) {
                float k = 0.18F + 0.82F * light[i];
                if (k >= 0.99F) {
                    continue;
                }
                int x = i % BoomGame.W;
                int z = i / BoomGame.W;
                putMul(v, 0, x, 0.02F, z, k);
                putMul(v, 8, x, 0.02F, z + 1, k);
                putMul(v, 16, x + 1, 0.02F, z + 1, k);
                r.tri(v, 0, 0, MRaster.MUL);
                putMul(v, 0, x, 0.02F, z, k);
                putMul(v, 8, x + 1, 0.02F, z + 1, k);
                putMul(v, 16, x + 1, 0.02F, z, k);
                r.tri(v, 0, 0, MRaster.MUL);
            }
            // светлячки
            for (int k = 0; k < 14; k++) {
                float fx = (k * 3.7F + (float) Math.sin(t * 0.7F + k) * 1.5F) % BoomGame.W;
                float fz = (k * 2.3F + (float) Math.cos(t * 0.5F + k * 2) * 1.2F) % BoomGame.H;
                MRig.dot(r, Math.abs(fx), 0.8F + 0.2F * (float) Math.sin(t * 2 + k), Math.abs(fz), 0.04F, ((int) (t * 2 + k) & 3) == 0 ? 0xFFFFFF : 0xFFF4A0, 1, 0);
            }
        }
        for (Bit b : bits) {
            MRig.dot(r, b.x, b.y, b.z, 0.06F * Math.min(1.0F, b.life * 3), b.col, 1, 0);
        }
    }

    private final float[] flameQuad = new float[24];

    private void flameBox(float x, float z, float s, float y, int col) {
        // светящийся квадрат без освещения и тумана
        float[] v = flameQuad;
        put(v, 0, x - s, y, z - s, col);
        put(v, 8, x - s, y, z + s, col);
        put(v, 16, x + s, y, z + s, col);
        r.tri(v, 0, 0, MRaster.NOFOG);
        put(v, 0, x - s, y, z - s, col);
        put(v, 8, x + s, y, z + s, col);
        put(v, 16, x + s, y, z - s, col);
        r.tri(v, 0, 0, MRaster.NOFOG);
    }

    private static void putMul(float[] v, int o, float x, float y, float z, float k) {
        v[o] = x;
        v[o + 1] = y;
        v[o + 2] = z;
        v[o + 3] = 0;
        v[o + 4] = 0;
        v[o + 5] = k * 0.9F;
        v[o + 6] = k * 0.9F;
        v[o + 7] = Math.min(1.0F, k * 1.15F);
    }

    /** Освещённость клеток (1 — светло). На «Тёмном саду» свет только у своего котика, огня и искр. */
    private final float[] light = new float[BoomGame.N];

    private void lighting(BoomGame g) {
        if (g.map != BoomGame.MAP_DARK || meSlot < 0) {
            java.util.Arrays.fill(light, 1.0F);
            return;
        }
        java.util.Arrays.fill(light, 0.0F);
        for (int i = 0; i < 4; i++) {
            BoomGame.Player p = g.players[i];
            boolean friend = i == meSlot || g.mode == BoomGame.WAVES || g.mode == BoomGame.TEAMS && BoomGame.team(i) == BoomGame.team(meSlot);
            if (friend && (p.alive || p.spirit)) {
                glow(p.x, p.z, i == meSlot ? 3.2F : 2.2F);
            }
        }
        for (int c = 0; c < BoomGame.N; c++) {
            if (g.flame[c] > 0) {
                glow(c % BoomGame.W + 0.5F, c / BoomGame.W + 0.5F, 1.8F);
            }
        }
        for (BoomGame.Bomb b : g.bombs) {
            glow(b.x, b.z, 1.2F);
        }
    }

    private void glow(float x, float z, float rad) {
        int x0 = Math.max(0, (int) (x - rad));
        int x1 = Math.min(BoomGame.W - 1, (int) (x + rad));
        int z0 = Math.max(0, (int) (z - rad));
        int z1 = Math.min(BoomGame.H - 1, (int) (z + rad));
        for (int cz = z0; cz <= z1; cz++) {
            for (int cx = x0; cx <= x1; cx++) {
                float dx = cx + 0.5F - x;
                float dz = cz + 0.5F - z;
                float d = (float) Math.sqrt(dx * dx + dz * dz);
                float k = Math.max(0.0F, Math.min(1.0F, (rad - d) / (rad * 0.45F)));
                int i = BoomGame.idx(cx, cz);
                light[i] = Math.max(light[i], k);
            }
        }
    }

    private static void put(float[] v, int o, float x, float y, float z, int col) {
        v[o] = x;
        v[o + 1] = y;
        v[o + 2] = z;
        v[o + 3] = 0;
        v[o + 4] = 0;
        v[o + 5] = (col >> 16) & 255;
        v[o + 6] = (col >> 8) & 255;
        v[o + 7] = col & 255;
    }

    private static final float[] R = new float[9];
}
