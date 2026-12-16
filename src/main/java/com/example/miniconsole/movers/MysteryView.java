package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;

import java.util.ArrayList;
import java.util.List;

/**
 * Картинка «Тайны особняка» от первого лица: особняк кусками по таблице видимости, котики со светом той клетки,
 * где стоят, подушка и водомёт в лапах, монетки, капли, перья, дождь за окном, вспышки молний.
 */
final class MysteryView {
    private static final MysteryMap[] MAPS = new MysteryMap[2];
    static final int MAPS_COUNT = 2;
    static final String[] MAP_NAMES = {"Особняк", "Остров с маяком"};

    /** Особняк (вместе с моделями: по ним строятся контуры мебели для столкновений). */
    static MysteryMap map() {
        return map(0);
    }

    /** Карта по номеру: 0 — особняк, 1 — остров с маяком (строится один раз). */
    static synchronized MysteryMap map(int id) {
        id = Math.max(0, Math.min(MAPS.length - 1, id));
        if (MAPS[id] == null) {
            MysteryMap m = new MysteryMap(id);
            MysteryArt a = new MysteryArt(m);
            m.setFootprints(a.furnBoxes);
            m.art = a;
            m.vis = new MysteryVis(m, a);
            MAPS[id] = m;
        }
        return MAPS[id];
    }

    static MysteryArt art() {
        return map(0).art;
    }

    /** Подпись над котиком: экранные координаты (в долях кадра), имя, цвет, реплика. */
    static final class Tag {
        float x;
        float y;
        float dist;
        int who;
        String bubble;
        /** Переодетый злодей: чьё имя показывать (-1 — своё). */
        int shownAs = -1;
        boolean chat;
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
    private final MMesh banana = new MMesh();
    private final MMesh peel = new MMesh();
    private final MMesh duck = new MMesh();
    private final MMesh box = new MMesh();
    private final MMesh cloud = new MMesh();
    private final MMesh catnip = new MMesh();
    private final MMesh catnipSmall = new MMesh();
    private final MMesh yarn = new MMesh();
    private final MMesh fish = new MMesh();
    /** Горячая подушка (оранжево-красная, с «фитилём») и предметы, в которые превращаются в прятках. */
    private final MMesh hotPillow = new MMesh();
    private final MMesh[] props = {new MMesh(), new MMesh(), new MMesh()};
    private final String[] lastChat = new String[MysteryGame.MAX];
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
    private float yawNow;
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
        hotPillow.box(-0.24F, -0.06F, -0.17F, 0.24F, 0.06F, 0.17F, 0xFF7A3A, 0);
        hotPillow.box(-0.2F, -0.08F, -0.13F, 0.2F, 0.08F, 0.13F, 0xFFA048, 0);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                hotPillow.box(sx * 0.24F - 0.03F, -0.03F, sz * 0.17F - 0.03F, sx * 0.24F + 0.03F, 0.03F, sz * 0.17F + 0.03F, 0xE83A2A, 0);
            }
        }
        hotPillow.box(-0.015F, 0.08F, -0.015F, 0.015F, 0.2F, 0.015F, 0x3A2A22, 0);   // фитиль
        hotPillow.finish();
        hotPillow.bake();
        // цветок в горшке
        MMesh pp = props[0];
        pp.box(-0.2F, 0.0F, -0.2F, 0.2F, 0.32F, 0.2F, 0xC0603A, 0);
        pp.box(-0.23F, 0.3F, -0.23F, 0.23F, 0.36F, 0.23F, 0xD8784A, 0);
        pp.box(-0.18F, 0.34F, -0.18F, 0.18F, 0.37F, 0.18F, 0x5A3A26, 0);
        pp.box(-0.04F, 0.36F, -0.04F, 0.04F, 0.7F, 0.04F, 0x3E7A3A, 0);
        pp.box(-0.26F, 0.55F, -0.1F, 0.0F, 0.6F, 0.1F, 0x4E9A48, 0);
        pp.box(0.0F, 0.62F, -0.1F, 0.26F, 0.67F, 0.1F, 0x4E9A48, 0);
        pp.box(-0.1F, 0.48F, -0.26F, 0.1F, 0.53F, 0.0F, 0x5AAE52, 0);
        pp.box(-0.09F, 0.68F, -0.09F, 0.09F, 0.82F, 0.09F, 0xF08AB4, 0);
        pp.box(-0.04F, 0.72F, -0.1F, 0.04F, 0.78F, 0.1F, 0xFFD23F, 0);
        pp.finish();
        pp.bake();
        // бочка с обручами
        MMesh pb = props[1];
        pb.box(-0.26F, 0.0F, -0.26F, 0.26F, 0.75F, 0.26F, 0x8A5A34, 0);
        pb.box(-0.29F, 0.12F, -0.29F, 0.29F, 0.18F, 0.29F, 0x4A4A52, 0);
        pb.box(-0.29F, 0.56F, -0.29F, 0.29F, 0.62F, 0.29F, 0x4A4A52, 0);
        pb.box(-0.29F, 0.3F, -0.29F, 0.29F, 0.45F, 0.29F, 0x9A6A40, 0);
        pb.box(-0.22F, 0.75F, -0.22F, 0.22F, 0.77F, 0.22F, 0x6A4428, 0);
        pb.finish();
        pb.bake();
        // большая ваза
        MMesh pv = props[2];
        pv.box(-0.14F, 0.0F, -0.14F, 0.14F, 0.08F, 0.14F, 0x2E5A9A, 0);
        pv.box(-0.22F, 0.08F, -0.22F, 0.22F, 0.45F, 0.22F, 0x3A6AB8, 0);
        pv.box(-0.23F, 0.22F, -0.23F, 0.23F, 0.28F, 0.23F, 0xF2E8D0, 0);
        pv.box(-0.12F, 0.45F, -0.12F, 0.12F, 0.68F, 0.12F, 0x3A6AB8, 0);
        pv.box(-0.16F, 0.66F, -0.16F, 0.16F, 0.72F, 0.16F, 0x2E5A9A, 0);
        pv.finish();
        pv.bake();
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
        // банан: изогнутый из трёх долек, с коричневыми кончиками
        banana.box(-0.17F, 0.05F, -0.035F, -0.08F, 0.12F, 0.035F, 0xF2D24A, 0);
        banana.box(-0.09F, 0.0F, -0.04F, 0.09F, 0.075F, 0.04F, 0xFFE066, 0);
        banana.box(0.08F, 0.05F, -0.035F, 0.17F, 0.12F, 0.035F, 0xF2D24A, 0);
        banana.box(-0.2F, 0.1F, -0.015F, -0.165F, 0.14F, 0.015F, 0x6A4A2A, 0);
        banana.box(0.165F, 0.1F, -0.015F, 0.2F, 0.14F, 0.015F, 0x7A5A2A, 0);
        banana.finish();
        banana.bake();
        // шкурка: звёздочка из четырёх лепестков
        peel.box(-0.07F, 0.0F, -0.07F, 0.07F, 0.05F, 0.07F, 0xF2D24A, 0);
        peel.box(-0.24F, 0.0F, -0.04F, -0.07F, 0.02F, 0.04F, 0xFFE066, 0);
        peel.box(0.07F, 0.0F, -0.04F, 0.24F, 0.02F, 0.04F, 0xFFE066, 0);
        peel.box(-0.04F, 0.0F, -0.24F, 0.04F, 0.02F, -0.07F, 0xF5DA55, 0);
        peel.box(-0.04F, 0.0F, 0.07F, 0.04F, 0.02F, 0.24F, 0xF5DA55, 0);
        peel.box(-0.2F, 0.021F, -0.02F, -0.17F, 0.024F, 0.01F, 0x7A5A2A, 0);
        peel.box(0.12F, 0.021F, -0.01F, 0.15F, 0.024F, 0.02F, 0x7A5A2A, 0);
        peel.box(-0.025F, 0.05F, -0.025F, 0.025F, 0.08F, 0.025F, 0x6A4A2A, 0);
        peel.finish();
        peel.bake();
        // резиновая уточка
        duck.box(-0.1F, 0.0F, -0.13F, 0.1F, 0.12F, 0.12F, 0xFFD43B, 0);
        duck.box(-0.08F, 0.1F, -0.15F, 0.08F, 0.15F, -0.08F, 0xFFC820, 0);
        duck.box(-0.065F, 0.12F, 0.0F, 0.065F, 0.25F, 0.12F, 0xFFDC50, 0);
        duck.box(-0.04F, 0.16F, 0.12F, 0.04F, 0.2F, 0.19F, 0xF28A2A, 0);
        duck.box(-0.05F, 0.2F, 0.115F, -0.025F, 0.225F, 0.125F, 0x202020, 0);
        duck.box(0.025F, 0.2F, 0.115F, 0.05F, 0.225F, 0.125F, 0x202020, 0);
        duck.box(-0.105F, 0.05F, -0.05F, -0.095F, 0.1F, 0.06F, 0xF5C21E, 0);
        duck.box(0.095F, 0.05F, -0.05F, 0.105F, 0.1F, 0.06F, 0xF5C21E, 0);
        duck.finish();
        duck.bake();
        // картонная коробка с открытыми клапанами и скотчем
        box.box(-0.36F, 0.0F, -0.36F, 0.36F, 0.62F, 0.36F, 0xC89A5E, 0);
        box.box(-0.37F, 0.56F, -0.04F, 0.37F, 0.6F, 0.04F, 0xE0C890, 0);
        box.box(-0.36F, 0.6F, -0.36F, 0.36F, 0.63F, -0.33F, 0xB8884E, 0);
        box.box(-0.36F, 0.6F, 0.33F, 0.36F, 0.63F, 0.36F, 0xB8884E, 0);
        box.box(-0.56F, 0.6F, -0.34F, -0.36F, 0.62F, 0.34F, 0xD2A468, 0);
        box.box(0.36F, 0.6F, -0.34F, 0.56F, 0.62F, 0.34F, 0xD2A468, 0);
        box.box(-0.1F, 0.25F, 0.36F, 0.1F, 0.4F, 0.365F, 0x8A6A3A, 0);
        box.box(-0.07F, 0.29F, 0.365F, 0.07F, 0.36F, 0.37F, 0xE8D8B0, 0);
        box.finish();
        box.bake();
        // тучка над промокшим (дуется)
        cloud.box(-0.16F, -0.05F, -0.08F, 0.16F, 0.06F, 0.08F, 0x8A8EA8, 0);
        cloud.box(-0.08F, 0.02F, -0.07F, 0.1F, 0.12F, 0.07F, 0x9A9EB8, 0);
        cloud.box(-0.2F, -0.03F, -0.05F, -0.1F, 0.04F, 0.05F, 0x7A7E98, 0);
        cloud.finish();
        cloud.bake();
        // кошачья мята в горшке (подросла / только сощипана)
        for (MMesh mm : new MMesh[]{catnip, catnipSmall}) {
            boolean big = mm == catnip;
            mm.box(-0.15F, 0.0F, -0.15F, 0.15F, 0.2F, 0.15F, 0xC0603A, 0);
            mm.box(-0.17F, 0.18F, -0.17F, 0.17F, 0.24F, 0.17F, 0xD0704A, 0);
            mm.box(-0.13F, 0.2F, -0.13F, 0.13F, 0.23F, 0.13F, 0x4A2E1E, 0);
            float h = big ? 0.5F : 0.3F;
            mm.box(-0.03F, 0.22F, -0.03F, 0.03F, h, 0.03F, 0x3E8A3A, 0);
            int[][] lv = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int k = 0; k < (big ? 4 : 2); k++) {
                float y = 0.3F + k * 0.06F;
                float ox = lv[k][0] * 0.07F;
                float oz = lv[k][1] * 0.07F;
                mm.box(ox - 0.06F, y, oz - 0.06F, ox + 0.06F, y + 0.03F, oz + 0.06F, k % 2 == 0 ? 0x6CC860 : 0x58B04C, 0);
            }
            if (big) {
                mm.box(-0.05F, 0.5F, -0.05F, 0.05F, 0.56F, 0.05F, 0xB8E0A8, 0);
                mm.box(-0.025F, 0.56F, -0.025F, 0.025F, 0.6F, 0.025F, 0xC8A0E8, 0);
            }
            mm.finish();
            mm.bake();
        }
        // клубок ниток: «шар» из трёх коробочек и хвостик нитки
        yarn.box(-0.11F, 0.02F, -0.11F, 0.11F, 0.22F, 0.11F, 0xE86A8A, 0);
        yarn.box(-0.13F, 0.05F, -0.08F, 0.13F, 0.19F, 0.08F, 0xF07C9A, 0);
        yarn.box(-0.08F, 0.05F, -0.13F, 0.08F, 0.19F, 0.13F, 0xF07C9A, 0);
        yarn.box(-0.08F, 0.0F, -0.08F, 0.08F, 0.24F, 0.08F, 0xF08AA6, 0);
        yarn.box(-0.115F, 0.1F, -0.02F, 0.115F, 0.12F, 0.02F, 0xFFC0D0, 0);
        yarn.box(-0.02F, 0.03F, -0.115F, 0.02F, 0.21F, 0.115F, 0xFFC0D0, 0);
        yarn.box(0.1F, 0.0F, 0.0F, 0.3F, 0.015F, 0.025F, 0xE86A8A, 0);
        yarn.finish();
        yarn.bake();
        // рыбка: тушка, хвост, плавник, глаз
        fish.box(-0.05F, 0.02F, -0.14F, 0.05F, 0.12F, 0.12F, 0x7AA8C8, 0);
        fish.box(-0.04F, 0.0F, -0.1F, 0.04F, 0.03F, 0.08F, 0xC8D8E8, 0);
        fish.box(-0.035F, 0.11F, -0.06F, 0.035F, 0.15F, 0.04F, 0x5A88A8, 0);
        fish.box(-0.015F, 0.0F, -0.26F, 0.015F, 0.14F, -0.14F, 0x5A88A8, 0);
        fish.box(-0.052F, 0.07F, 0.06F, 0.052F, 0.095F, 0.085F, 0x202020, 0);
        fish.box(-0.03F, 0.04F, 0.12F, 0.03F, 0.07F, 0.15F, 0xE8A0A0, 0);
        fish.finish();
        fish.bake();
    }

    /** Где сейчас выбитый котик: кувырком летит от удара (0.55 с), подпрыгивает, лежит. */
    static float[] flight(MysteryGame.Player p, float[] out) {
        float k = Math.min(1, p.knockT / 0.55F);
        float ease = 1 - (1 - k) * (1 - k);
        out[0] = p.sx + (p.dx - p.sx) * ease;
        out[2] = p.sz + (p.dz - p.sz) * ease;
        float arc = (float) Math.sin(Math.PI * k) * 0.75F;
        float bounce = p.knockT > 0.55F && p.knockT < 1.0F ? (float) Math.abs(Math.sin((p.knockT - 0.55F) * 14)) * 0.18F * (1.0F - (p.knockT - 0.55F) / 0.45F) : 0;
        out[1] = p.dy + (p.cause == MysteryGame.C_PILLOW ? arc + bounce : 0);
        return out;
    }

    private final float[] fl = new float[3];

    private static void toyGun(MMesh g, int body, int tank, float k) {
        g.box(-0.05F * k, -0.05F * k, -0.08F * k, 0.05F * k, 0.05F * k, 0.24F * k, body, 0);
        g.box(-0.035F * k, -0.2F * k, -0.06F * k, 0.035F * k, -0.04F * k, 0.02F * k, body, 0);
        g.box(-0.065F * k, 0.05F * k, -0.05F * k, 0.065F * k, 0.15F * k, 0.12F * k, tank, 0);
        g.box(-0.02F * k, -0.02F * k, 0.24F * k, 0.02F * k, 0.02F * k, 0.32F * k, 0xFFFFFF, 0);
        g.box(-0.012F * k, -0.14F * k, 0.02F * k, 0.012F * k, -0.08F * k, 0.06F * k, 0xF7D774, 0);
        g.finish();
        g.bake();
    }

    private MMesh[] cat(MysteryGame g, MysteryGame.Player p, int i) {
        int fur = p.fur;
        int hat = p.hat;
        if (p.disguise >= 0 && p.disguise < MysteryGame.MAX) {
            fur = g.players[p.disguise].fur;
            hat = g.players[p.disguise].hat;
        }
        int who = p.disguise >= 0 && p.disguise < MysteryGame.MAX ? p.disguise : i;
        int key = (fur * 64 + hat) * 16 + who;
        if (cats[i] == null || catKey[i] != key) {
            // шарфик цвета игрока: переодетый злодей носит и чужой шарфик
            cats[i] = KArt.animal(KArt.CAT, KArt.furOf(KArt.CAT, fur), hat, KArt.SCARF, MysteryUi.COLORS[who % MysteryUi.COLORS.length] & 0xFFFFFF);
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
        MysteryArt art = map.art != null ? map.art : art();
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
            // улетаем кувырком от подушки, потом смотрим в потолок со звёздочками
            float k = Math.min(1, my.knockT / 0.6F);
            flight(my, fl);
            ex = fl[0];
            ez = fl[2];
            ey = fl[1] + 0.82F - 0.62F * k;
            pitch = my.cause == MysteryGame.C_PILLOW ? -0.9F * k - (my.knockT < 0.55F ? (float) Math.sin(my.knockT * 11) * 0.5F : 0) : -0.15F * k;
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
        yawNow = yaw;
        camY = ey;
        camZ = ez;
        int xi = (int) Math.floor(ex);
        int zi = (int) Math.floor(ez);
        boolean inside = MysteryMap.inside(xi, zi);
        int eyeL = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(ey / MysteryMap.H) + 1));
        if (map.id != 0) {
            int ec = inside ? MysteryMap.idx(eyeL, xi, zi) : -1;
            outdoors = !inside || map.outdoor[ec] || ey > 3 * MysteryMap.H || map.vis != null && map.vis.seesOut.get(ec);
        } else {
            outdoors = !inside || map.outdoor[MysteryMap.idx(1, xi, zi)] && eyeL == 1 || ey > 2 * MysteryMap.H || my.spirit && !roomy(map, eyeL, xi, zi);
        }
        // ---- небо, туман, вспышка
        boolean flash = g.flashT > 0 && ((int) (g.flashT * 20) & 1) == 0;
        boolean dark = g.blackoutT > 0;
        boolean night = g.mode == MysteryGame.M_DARK && me >= 0 && g.phase != MysteryGame.END && !my.spirit;
        r.skyTop = flash ? 0x9A9AD8 : 0x0A0A20;
        r.skyMid = flash ? 0xC8C8F0 : 0x1C1A3A;
        r.fogC = flash ? 0x5A5A80 : dark || night ? 0x020206 : map.id != 0 ? 0x0E1628 : 0x0C0A18;
        r.fogStart = dark ? 2 : night ? 3 : 14;
        r.fogEnd = dark ? 7 : night ? 13 : 32;
        r.far = 34;
        r.begin(w, h, ex, ey, ez, yaw, pitch, 74);
        // луна: круглый диск в небе
        if (outdoors) {
            float lx = -0.5F;
            float ly = 0.5F;
            float lz = 0.7F;
            float ln = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            disc(ex + lx / ln * 30, ey + ly / ln * 30, ez + lz / ln * 30, 1.8F, 0xE8E4FF, rx0(yaw), rz0(yaw));
            disc(ex + lx / ln * 29.9F + 0.4F, ey + ly / ln * 29.9F + 0.5F, ez + lz / ln * 29.9F, 0.45F, 0xCFC8EE, rx0(yaw), rz0(yaw));
            if (map.id != 0) {
                // звёзды над морем
                for (int k = 0; k < 46; k++) {
                    float a = hash(k * 31 + 7) * 6.283F;
                    float e = 0.12F + hash(k * 17 + 3) * 0.9F;
                    float sx = (float) (Math.cos(a) * Math.cos(e));
                    float sz = (float) (Math.sin(a) * Math.cos(e));
                    float syy = (float) Math.sin(e);
                    float tw = 0.05F + 0.04F * (float) Math.sin(t * 2 + k);
                    star(ex + sx * 30, ey + syy * 30, ez + sz * 30, tw, k % 5 == 0 ? 0xFFF0C8 : 0xD8E0FF, rx0(yaw), rz0(yaw));
                }
            }
        }
        // ---- особняк
        int eyeCell = inside ? MysteryMap.idx(eyeL, xi, zi) : -1;
        int[] visTiles = eyeCell >= 0 && !NO_PVS && map.vis != null ? map.vis.tiles[eyeCell] : null;
        boolean all = visTiles == null;
        float far2 = (r.far + 4) * (r.far + 4);
        nVis = 0;
        if (all) {
            for (int l = 0; l < MysteryMap.LV; l++) {
                for (MMesh mm : art.tiles[l]) {
                    collect(mm, ex, ez, far2);
                }
            }
        } else {
            for (int v : visTiles) {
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
        if ((outdoors || all) && r.sphere(art.exterior.bx, art.exterior.by, art.exterior.bz, art.exterior.br)) {
            art.exterior.drawStatic(r, MRaster.CULL);
        }
        if (map.id != 0) {
            islandLife(g, map, ex, ey, ez, outdoors || all);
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
        // ---- подушки злодеев (летят или лежат)
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player k = g.players[i];
            if (!k.here || k.pState == 0) {
                continue;
            }
            float spin = k.pState == 1 ? t * 14 : 0.4F + i;
            MMesh.rotYXZ(m, spin, k.pState == 1 ? t * 9 : 0, 0);
            pillow.draw(r, m, k.ppx, k.ppy + (k.pState == 2 ? 0.09F : 0), k.ppz, 1.2F, 1.2F, 1.2F,
                    Math.max(0.5F, art.lightAt(k.pLvl, k.ppx, k.ppz) * 1.3F), MRaster.CULL);
        }
        // ---- лужи «тараканьих бегов»
        for (int c : g.racePuddles) {
            int cl = MysteryMap.lvlOf(c);
            float cx = MysteryMap.xOf(c) + 0.5F;
            float cz = MysteryMap.zOf(c) + 0.5F;
            if (Math.abs(cx - ex) + Math.abs(cz - ez) > 18 || Math.abs(MysteryMap.base(cl) - ey) > 3 || !r.sphere(cx, MysteryMap.base(cl), cz, 0.6F)) {
                continue;
            }
            MRig.puddle(r, cx, MysteryMap.base(cl), cz, 0.48F, c);
        }
        // ---- предметы: бананы, шкурки, уточки, коробки
        for (MysteryGame.Item it : g.items) {
            if (it.state == MysteryGame.S_WORN || Math.abs(it.x - ex) + Math.abs(it.z - ez) > 22 || !r.sphere(it.x, it.y + 0.2F, it.z, 0.6F)) {
                continue;
            }
            float li = Math.max(0.55F, art.lightAt(it.lvl, it.x, it.z) * 1.35F);
            switch (it.type) {
                case MysteryGame.I_BANANA -> {
                    if (it.state == MysteryGame.S_FLY) {
                        MMesh.rotYXZ(m, t * 12, t * 7, 0);
                        banana.draw(r, m, it.x, it.y, it.z, 1.1F, 1.1F, 1.1F, li, MRaster.CULL);
                    } else if (it.state == MysteryGame.S_PEEL) {
                        MRig.item(r, peel, it.x, it.y + 0.005F, it.z, it.id * 0.9F, 1.0F, li);
                    } else {
                        MRig.item(r, banana, it.x, it.y + 0.02F + (float) Math.sin(t * 2 + it.id) * 0.02F, it.z, it.vy + t * 0.6F, 1.0F, li * 1.1F);
                    }
                }
                case MysteryGame.I_DUCK -> {
                    float sq = it.cd > 0.8F ? 1 - (it.cd - 0.8F) * 1.2F : 1;
                    MMesh.rotYXZ(m, it.vy, 0, 0);
                    duck.draw(r, m, it.x, it.y, it.z, 1.0F / Math.max(0.6F, sq), sq, 1.0F / Math.max(0.6F, sq), li, MRaster.CULL);
                }
                case MysteryGame.I_BOX -> MRig.item(r, box, it.x, it.y, it.z, it.vy, 1.0F, li);
                case MysteryGame.I_CATNIP -> {
                    boolean ready = it.cd <= 0 && it.state == 0;
                    MRig.item(r, ready ? catnip : catnipSmall, it.x, it.y, it.z, it.vy, 1.0F, li);
                    if (ready && ((int) (t * 3 + it.id) & 3) == 0) {
                        dot(it.x + 0.08F, it.y + 0.65F + (t % 1) * 0.2F, it.z, 0.02F, 0xD8F0C8, rx, rz);
                    }
                }
                case MysteryGame.I_YARN -> {
                    MMesh.rotYXZ(m, it.vy, it.t, 0);
                    yarn.draw(r, m, it.x, it.y + 0.12F, it.z, 1.0F, 1.0F, 1.0F, li, MRaster.CULL);
                }
                case MysteryGame.I_FISH -> {
                    if (it.state == MysteryGame.S_FLY) {
                        MMesh.rotYXZ(m, t * 10, t * 6, 0);
                        fish.draw(r, m, it.x, it.y, it.z, 1.1F, 1.1F, 1.1F, li, MRaster.CULL);
                    } else {
                        // рыбка на полу подрагивает хвостиком
                        MMesh.rotYXZ(m, it.vy + (float) Math.sin(t * 9 + it.id) * 0.15F, 0, 1.5708F);
                        fish.draw(r, m, it.x, it.y + 0.05F, it.z, 1.0F, 1.0F, 1.0F, li, MRaster.CULL);
                    }
                }
                default -> {
                }
            }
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
        // ---- реплики чата над головой (свежие, читаемые этим зрителем)
        java.util.Arrays.fill(lastChat, null);
        for (MysteryGame.Chat c : g.chat) {
            if (c.t < 4.5F && c.from >= 0 && c.from < MysteryGame.MAX && !c.ghost && g.canRead(me, c)) {
                lastChat[c.from] = c.text;
            }
        }
        // ---- котики
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player p = g.players[i];
            if (!p.here || i == me && !p.spirit) {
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
        if (night && my.alive) {
            r.px();
            flashlight(r.px(), r.w, r.h);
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

    private float[] vigRow = new float[0];
    private float[] vigCol = new float[0];

    /** «Ночь без света»: всё темно, кроме круга фонарика перед носом. */
    private void flashlight(int[] px, int w, int h) {
        if (vigCol.length != w) {
            vigCol = new float[w];
        }
        if (vigRow.length != h) {
            vigRow = new float[h];
        }
        float cx = w * 0.5F;
        float cy = h * 0.55F;
        float rad = Math.min(w, h) * 0.42F;
        for (int x = 0; x < w; x++) {
            float d = (x - cx) / rad;
            vigCol[x] = d * d;
        }
        for (int y = 0; y < h; y++) {
            float d = (y - cy) / rad;
            vigRow[y] = d * d;
        }
        for (int y = 0; y < h; y++) {
            int o = y * w;
            float ry = vigRow[y];
            for (int x = 0; x < w; x++) {
                float d2 = ry + vigCol[x];
                if (d2 < 0.55F) {
                    continue;
                }
                float k = d2 > 1.25F ? 0.12F : 1.0F - (d2 - 0.55F) / 0.7F * 0.88F;
                int c = px[o + x];
                int rr = (int) (((c >> 16) & 255) * k);
                int gg = (int) (((c >> 8) & 255) * k);
                int bb = (int) ((c & 255) * k);
                px[o + x] = (c & 0xFF000000) | (rr << 16) | (gg << 8) | bb;
            }
        }
    }

    private static float rx0(float yaw) {
        return (float) Math.cos(yaw);
    }

    private static float rz0(float yaw) {
        return -(float) Math.sin(yaw);
    }

    private final float[] dv = new float[24];

    /** Круглый диск лицом к камере (без тумана). */
    /** Звёздочка: ромбик из двух треугольников (без тумана). */
    private void star(float x, float y, float z, float rad, int col, float rx, float rz) {
        float cr = (col >> 16) & 255;
        float cg = (col >> 8) & 255;
        float cb = col & 255;
        put(0, x - rx * rad, y, z - rz * rad, cr, cg, cb);
        put(8, x, y + rad, z, cr, cg, cb);
        put(16, x + rx * rad, y, z + rz * rad, cr, cg, cb);
        r.tri(dv, 0, MRaster.NOFOG);
        put(0, x - rx * rad, y, z - rz * rad, cr, cg, cb);
        put(8, x + rx * rad, y, z + rz * rad, cr, cg, cb);
        put(16, x, y - rad, z, cr, cg, cb);
        r.tri(dv, 0, MRaster.NOFOG);
    }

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
        MMesh[] parts = cat(g, p, i);
        float light = Math.max(0.42F, Math.min(1.3F, art.lightAt(p.b.lvl, p.b.x, p.b.z) * 1.35F));
        if (g.blackoutT > 0) {
            light = 0.3F;
        }
        if (g.mode == MysteryGame.M_DARK && g.phase != MysteryGame.END && !viewerSpirit) {
            light *= 0.55F;
        }
        if (g.flashT > 0) {
            light = Math.max(light, 1.1F);
        }
        if (p.alive && g.inBeam(p.b.lvl, p.b.x, p.b.z)) {
            light = Math.max(light, 1.6F);   // попал в луч маяка — виден как днём
        }
        if (!p.alive) {
            // выбитый котик: мультяшно улетает кувырком, подпрыгивает и лежит со звёздочками;
            // облитый водой — сидит мокрой тряпочкой и дуется под своей тучкой
            // тело остаётся лежать до утра (и когда котик уже стал духом): кто его найдёт — поймёт, что злодей был рядом
            float k = Math.min(1, p.knockT / 0.5F);
            float bodyLight = Math.max(0.42F, Math.min(1.3F, art.lightAt(p.dl, p.dx, p.dz) * 1.35F));
            if (g.blackoutT > 0) {
                bodyLight = 0.3F;
            } else if (g.mode == MysteryGame.M_DARK && g.phase != MysteryGame.END && !viewerSpirit) {
                bodyLight *= 0.55F;
            }
            MRig.tint = bodyLight;
            flight(p, fl);
            float bx = fl[0];
            float by = fl[1];
            float bz = fl[2];
            if (p.cause == MysteryGame.C_PILLOW) {
                float spin = p.knockT < 0.55F ? p.knockT * 16 : 1.5F;
                MRig.draw(r, parts, bx, by + 0.12F * k, bz, p.dyaw + Math.min(1, p.knockT / 0.55F) * 4.4F, 0, 0, MRig.STAND, t, spin, 1.0F);
                if (p.knockT < 0.55F) {
                    // хвост из перышек и «вжух»-полоски
                    for (int s = 0; s < 4; s++) {
                        float back = (s + 1) * 0.12F;
                        dot(bx - (p.dx - p.sx) * back * 0.4F, by + 0.4F + s * 0.03F, bz - (p.dz - p.sz) * back * 0.4F, 0.04F - s * 0.006F, 0xFFFFFF, rx, rz);
                    }
                }
            } else {
                float shiver = p.knockT < 4 && !p.spirit ? (float) Math.sin(t * 40) * 0.015F : 0;
                MRig.draw(r, parts, bx + shiver, by, bz, p.dyaw, 0, 0, MRig.SIT, t, 0.0F, 0.94F);
                if (p.spirit) {
                    // лужица под мокрым котиком
                    MRig.puddle(r, bx, p.dy, bz, 0.45F, i * 7);
                    MRig.tint = 1.0F;
                    if (!p.spirit || !viewerSpirit) {
                        return;
                    }
                } else {
                float cy = by + 1.35F + (float) Math.sin(t * 1.5F + i) * 0.04F;
                MRig.item(r, cloud, bx, cy, bz, t * 0.3F, 1.35F, 0.95F);
                for (int s = 0; s < 4; s++) {
                    float fall = (t * 1.6F + s * 0.27F) % 1.0F;
                    dot(bx - 0.15F + s * 0.1F, cy - 0.08F - fall * 0.55F, bz + (s - 1.5F) * 0.05F, 0.03F, 0x8CD8FF, rx, rz);
                }
                }
            }
            MRig.tint = 1.0F;
            MRig.shadow(r, bx, p.dy, bz, 0.38F, 0.38F, 0, 0.8F);
            if (p.cause == MysteryGame.C_PILLOW && Math.abs(bx - ex) + Math.abs(bz - ez) < 16) {
                // перья вокруг тела (цвет — перья подушки злодея)
                int st = p.knockedBy >= 0 && p.knockedBy < MysteryGame.MAX ? Math.floorMod(g.players[p.knockedBy].style, FEATHERS.length) : 0;
                int[] pal = FEATHERS[st];
                for (int s = 0; s < 9; s++) {
                    float a = hash(i * 31 + s) * 6.283F;
                    float rad = 0.25F + hash(i * 17 + s * 5) * 0.45F;
                    dot(bx + (float) Math.cos(a) * rad, p.dy + 0.03F, bz + (float) Math.sin(a) * rad, 0.03F, pal[s % pal.length], rx, rz);
                }
            }
            if (p.knockT < 6 && !p.spirit && p.cause == MysteryGame.C_PILLOW) {
                for (int s = 0; s < 4; s++) {
                    float a = t * 4 + s * 1.57F;
                    MRig.dot(r, bx + (float) Math.cos(a) * 0.3F, by + 0.55F + (float) Math.sin(a * 2) * 0.04F, bz + (float) Math.sin(a) * 0.3F, 0.04F,
                            (s & 1) == 0 ? 0xFFE27A : 0xFFFFFF, rx, rz);
                }
            }
            if (!p.spirit) {
                return;
            }
        }
        if (p.spirit) {
            if (!viewerSpirit || i == me) {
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
            tag(g, p, i, p.b.x, fy + 0.95F, p.b.z, ex, ey, ez);
            return;
        }
        float dx = p.b.x - ex;
        float dz = p.b.z - ez;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        boolean seeHidden = viewerSpirit || d < 1.3F;
        if (p.prop > 0 && p.prop <= props.length) {
            // прятки: котик-предмет — ваза, бочка или цветок; на ходу забавно подпрыгивает
            float hop = p.moving ? Math.abs((float) Math.sin(p.walk * 1.6F)) * 0.12F : 0;
            float wob = p.moving ? (float) Math.sin(p.walk * 1.6F) * 0.12F : 0;
            MMesh.rotYXZ(m, p.yaw, 0, wob);
            props[p.prop - 1].draw(r, m, p.b.x, p.b.y + p.jy + hop, p.b.z, 1.0F, 1.0F, 1.0F, light, MRaster.CULL);
            MRig.shadow(r, p.b.x, p.b.y, p.b.z, 0.26F, 0.26F, 0, 0.6F);
            if (viewerSpirit && d < 14) {
                tag(g, p, i, p.b.x, p.b.y + 1.0F, p.b.z, ex, ey, ez);
            }
            return;
        }
        if (p.hidden && !seeHidden && !p.inBox) {
            return;
        }
        float y = p.b.y + p.jy;
        if (p.inBox) {
            // котик в коробке: ползёт, коробка покачивается; стоит — из щели светятся глазки
            float wob = p.moving ? (float) Math.sin(p.walk * 2) * 0.06F : 0;
            MMesh.rotYXZ(m, p.yaw, 0, wob);
            box.draw(r, m, p.b.x, p.b.y + Math.abs(wob) * 0.3F, p.b.z, 1.0F, 1.0F, 1.0F, light, MRaster.CULL);
            if (!p.moving && d < 6 && ((int) (t * 0.7F + i) % 4) != 0) {
                float fx = (float) Math.sin(p.yaw);
                float fz = (float) Math.cos(p.yaw);
                float sx2 = fz * 0.07F;
                float sz2 = -fx * 0.07F;
                dot(p.b.x + fx * 0.375F + sx2, p.b.y + 0.33F, p.b.z + fz * 0.375F + sz2, 0.022F, 0xFFF07A, rx, rz);
                dot(p.b.x + fx * 0.375F - sx2, p.b.y + 0.33F, p.b.z + fz * 0.375F - sz2, 0.022F, 0xFFF07A, rx, rz);
            }
            if (viewerSpirit && d < 14) {
                tag(g, p, i, p.b.x, p.b.y + 1.0F, p.b.z, ex, ey, ez);
            }
            return;
        }
        int pose = p.emote == 0 ? MRig.WAVE : p.emote == 1 ? MRig.CHEER : p.emote == 2 ? MRig.SIT : p.emote == 3 ? MRig.WAVE
                : p.sneak ? MRig.SNEAK : p.gun || p.oneShot || p.swingT > 0 ? MRig.CARRY : MRig.STAND;
        float roll = p.slipT > 0 ? (float) Math.sin(t * 20) * 0.6F : 0;
        float drawYaw = p.catnipT > 0 ? p.yaw + t * 5 : p.yaw;   // под мятой — кружится
        MRig.tint = light * (p.hidden ? 0.7F : 1.0F);
        MRig.draw(r, parts, p.b.x, y, p.b.z, drawYaw, p.walk, p.moving ? 1.0F : 0.0F, p.catnipT > 0 ? MRig.CHEER : pose, t + i, roll, 1.0F);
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
        if ((p.held == MysteryGame.I_BANANA || p.held == MysteryGame.I_FISH) && p.swingT <= 0) {
            MMesh.rotYXZ(m, p.yaw + 1.2F, 0.3F, 0);
            (p.held == MysteryGame.I_FISH ? fish : banana).draw(r, m, hx, y + 0.45F, hz, 0.9F, 0.9F, 0.9F, light, MRaster.CULL);
        }
        if (p.catnipT > 0) {
            // мята: сердечки-искорки вокруг
            for (int k = 0; k < 4; k++) {
                float a = t * 3 + k * 1.57F;
                dot(p.b.x + (float) Math.cos(a) * 0.4F, y + 0.9F + (float) Math.sin(t * 4 + k) * 0.1F, p.b.z + (float) Math.sin(a) * 0.4F, 0.03F,
                        (k & 1) == 0 ? 0xFF9AC8 : 0xB8F0A8, rx, rz);
            }
        }
        if (p.fishT > 0 && p.moving) {
            dot(p.b.x - fx * 0.4F, y + 0.3F, p.b.z - fz * 0.4F, 0.03F, 0xFFFFFF, rx, rz);
        }
        if (g.mode == MysteryGame.M_DARK && g.phase != MysteryGame.END && !viewerSpirit) {
            // фонарик в лапе: яркая точка и световое пятнышко впереди
            dot(hx, y + 0.55F, hz, 0.05F, 0xFFF4C0, rx, rz);
            dot(p.b.x + fx * 1.4F, p.b.y + 0.05F, p.b.z + fz * 1.4F, 0.18F, 0x8A8060, rx, rz);
        }
        boolean hotOne = g.mode == MysteryGame.M_HOT && g.hot == i && p.alive;
        if (p.swingT > 0 && (p.pillow || hotOne) || p.swingT > 0 && p.pState == 1) {
            float sw = 1 - p.swingT / 0.4F;
            MMesh.rotYXZ(m, p.yaw + 0.4F - sw * 1.6F, -0.6F + sw * 1.2F, 0.3F);
            (hotOne ? hotPillow : pillow).draw(r, m, p.b.x + fx * 0.45F, y + 0.75F - sw * 0.2F, p.b.z + fz * 0.45F, 1.15F, 1.15F, 1.15F,
                    hotOne ? Math.max(light, 1.0F) : light, MRaster.CULL);
        } else if (g.party() && p.pillow && p.role == MysteryGame.KILLER && p.alive) {
            // в весёлых режимах подушку не прячут: держат в лапах
            // обнимает подушку перед собой (стоймя)
            float cxp = p.b.x + fx * 0.3F;
            float czp = p.b.z + fz * 0.3F;
            MMesh.rotYXZ(m, p.yaw, 1.45F, (float) Math.sin(p.walk * 0.5F) * 0.12F);
            pillow.draw(r, m, cxp, y + 0.5F, czp, 0.8F, 0.8F, 0.8F, light, MRaster.CULL);
        } else if (hotOne) {
            // горячая подушка над головой: подпрыгивает, мигает, искрит
            float k = Math.max(0, Math.min(1, g.hotT / g.hotMax));
            float rate = 5 + (1 - k) * 20;
            float glow = 1.0F + 0.45F * (0.5F + 0.5F * (float) Math.sin(t * rate));
            float bob = (float) Math.abs(Math.sin(t * (4 + (1 - k) * 6))) * 0.08F;
            MMesh.rotYXZ(m, p.yaw + t * 1.5F, 0.15F * (float) Math.sin(t * rate * 0.5F), 0);
            hotPillow.draw(r, m, p.b.x, y + 1.18F + bob, p.b.z, 1.0F, 1.0F, 1.0F, glow, MRaster.CULL);
            for (int k2 = 0; k2 < 4; k2++) {
                float a = t * 9 + k2 * 1.57F;
                float up = (t * 2.2F + k2 * 0.25F) % 1.0F;
                dot(p.b.x + (float) Math.cos(a) * 0.08F, y + 1.42F + bob + up * 0.3F, p.b.z + (float) Math.sin(a) * 0.08F, 0.025F + (1 - up) * 0.02F,
                        (k2 & 1) == 0 ? 0xFFE060 : 0xFF7A30, rx, rz);
            }
        }
        // имя и реплика
        boolean darkNow = g.blackoutT > 0 || g.mode == MysteryGame.M_DARK && g.phase != MysteryGame.END && !viewerSpirit;
        if (d < 24 && (!darkNow || d < 6) && g.clear(ex, ey, ez, p.b.x, y + 0.9F, p.b.z)) {
            tag(g, p, i, p.b.x, y + 1.2F, p.b.z, ex, ey, ez);
        }
    }

    private void tag(MysteryGame g, MysteryGame.Player p, int i, float x, float y, float z, float ex, float ey, float ez) {
        if (r.project(x, y, z, o) && o[0] > 0 && o[0] < r.w && o[1] > 0 && o[1] < r.h) {
            Tag tg = new Tag();
            tg.x = o[0] / r.w;
            tg.y = o[1] / r.h;
            tg.dist = (float) Math.sqrt((x - ex) * (x - ex) + (y - ey) * (y - ey) + (z - ez) * (z - ez));
            tg.who = i;
            tg.bubble = p.emote >= 0 ? Tr.t(MysteryGame.EMOTES[Math.min(3, p.emote)]) : null;
            if (p.sneezeT > 0 && p.alive) {
                tg.bubble = Tr.t("Апчхи!");
            } else if (g.mode == MysteryGame.M_HIDE && p.role == MysteryGame.KILLER && g.counting() && p.alive) {
                int left = (int) Math.ceil(g.phase == MysteryGame.ROLES ? MysteryGame.HIDE_TIME : MysteryGame.HIDE_TIME - g.time);
                tg.bubble = Tr.t("Считаю: ") + Math.max(1, left);
            } else if (lastChat[i] != null) {
                tg.bubble = lastChat[i];
                tg.chat = true;
            } else if (tg.bubble == null && p.chatT > 0 && p.alive) {
                tg.bubble = ((int) (t * 3) % 3 == 0 ? "." : (int) (t * 3) % 3 == 1 ? ".." : "...");
            }
            tg.shownAs = p.disguise;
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
                case MysteryGame.X_PEEL -> {
                    if (f.t > 1.0F) {
                        break;
                    }
                    // летящие ноты «ой!» — жёлтые искры кругом
                    for (int k = 0; k < 10; k++) {
                        float a = k * 0.628F + f.t * 3;
                        dot(f.x + (float) Math.cos(a) * (0.3F + f.t * 0.6F), f.y + 0.6F + f.t * 0.5F, f.z + (float) Math.sin(a) * (0.3F + f.t * 0.6F),
                                0.035F * (1 - f.t), (k & 1) == 0 ? 0xFFE066 : 0xFFFFFF, rx, rz);
                    }
                }
                case MysteryGame.X_SQUEAK -> {
                    if (f.t > 0.6F) {
                        break;
                    }
                    for (int k = 0; k < 6; k++) {
                        float a = k * 1.047F;
                        float rad = 0.15F + f.t * 0.8F;
                        dot(f.x + (float) Math.cos(a) * rad, f.y + 0.2F + f.t * 0.3F, f.z + (float) Math.sin(a) * rad, 0.025F, 0xFFF4A0, rx, rz);
                    }
                }
                case MysteryGame.X_DISGUISE -> {
                    if (f.t > 1.2F) {
                        break;
                    }
                    for (int k = 0; k < 12; k++) {
                        float a = k * 0.52F + f.t * 6;
                        dot(f.x + (float) Math.cos(a) * 0.35F, f.y - 0.4F + f.t * 1.0F + (k % 3) * 0.1F, f.z + (float) Math.sin(a) * 0.35F, 0.035F,
                                (k & 1) == 0 ? 0xC8A0FF : 0x6A5A8A, rx, rz);
                    }
                }
                default -> {
                }
            }
        }
    }

    private final MMesh gull = new MMesh();
    private final MMesh crab = new MMesh();

    {
        gull.box(-0.06F, -0.05F, -0.22F, 0.06F, 0.05F, 0.2F, 0xF2F2F2, 0);
        gull.box(-0.55F, 0.0F, -0.08F, -0.06F, 0.025F, 0.08F, 0xE8E8EE, 0);
        gull.box(0.06F, 0.0F, -0.08F, 0.55F, 0.025F, 0.08F, 0xE8E8EE, 0);
        gull.box(-0.55F, 0.0F, -0.08F, -0.4F, 0.026F, 0.08F, 0x3A3A44, 0);
        gull.box(0.4F, 0.0F, -0.08F, 0.55F, 0.026F, 0.08F, 0x3A3A44, 0);
        gull.box(-0.02F, -0.02F, 0.2F, 0.02F, 0.02F, 0.28F, 0xF0B030, 0);
        gull.finish();
        gull.bake();
        crab.box(-0.11F, 0.03F, -0.07F, 0.11F, 0.1F, 0.07F, 0xD84A2A, 0);
        crab.box(-0.18F, 0.06F, 0.06F, -0.1F, 0.12F, 0.13F, 0xE85A3A, 0);
        crab.box(0.1F, 0.06F, 0.06F, 0.18F, 0.12F, 0.13F, 0xE85A3A, 0);
        for (int k = 0; k < 3; k++) {
            float z = -0.05F + k * 0.045F;
            crab.box(-0.17F, 0.0F, z, -0.1F, 0.05F, z + 0.02F, 0xB83A22, 0);
            crab.box(0.1F, 0.0F, z, 0.17F, 0.05F, z + 0.02F, 0xB83A22, 0);
        }
        crab.box(-0.05F, 0.1F, 0.04F, -0.02F, 0.15F, 0.07F, 0x202020, 0);
        crab.box(0.02F, 0.1F, 0.04F, 0.05F, 0.15F, 0.07F, 0x202020, 0);
        crab.finish();
        crab.bake();
    }

    /** Остров живой: прилив заливает пляж, луч маяка, чайки вокруг башни, крабы на песке. */
    private void islandLife(MysteryGame g, MysteryMap map, float ex, float ey, float ez, boolean outside) {
        float rx = rx0(yawNow);
        float rz = rz0(yawNow);
        // прилив
        float tide = g.tide();
        if (tide > 0.01F && outside) {
            float wy = -0.3F + tide * 0.34F;
            for (int z = 0; z < MysteryMap.D; z++) {
                for (int x = 0; x < MysteryMap.W; x++) {
                    int c = MysteryMap.idx(1, x, z);
                    if (!map.tide[c] || Math.abs(x + 0.5F - ex) + Math.abs(z + 0.5F - ez) > 30 || !r.sphere(x + 0.5F, wy, z + 0.5F, 0.8F)) {
                        continue;
                    }
                    float wob = (float) Math.sin(t * 2 + x * 0.7F + z * 0.5F) * 0.015F;
                    int col = ((x + z) & 1) == 0 ? 0x1A3A56 : 0x183652;
                    quadH(x, z, wy + wob, col);
                    if (((x * 7 + z * 3 + (int) (t * 3)) % 9) == 0) {
                        dot(x + hash(x * 13 + z) * 0.8F + 0.1F, wy + 0.02F, z + hash(x + z * 11) * 0.8F + 0.1F, 0.04F, 0x8AA8C8, rx, rz);
                    }
                }
            }
        }
        if (map.lampY > 0 && outside) {
            // луч маяка: два крестом поставленных клина светлее неба и всего, что за ними
            float a = g.beamAngle();
            float dx = (float) Math.sin(a);
            float dz = (float) Math.cos(a);
            float px = dz;
            float pz = -dx;
            float lx = map.lampX;
            float lz = map.lampZ;
            float ly = map.lampY;
            float len = 42;
            float w0 = 0.5F;
            float w1 = 6.5F;
            float drop = 2.5F;
            float bx = lx + dx * len;
            float bz = lz + dz * len;
            float by = ly - drop;
            float k0 = 1.0F;
            float k1 = 2.1F;
            // горизонтальный клин
            beamTri(lx + px * w0, ly, lz + pz * w0, bx + px * w1, by, bz + pz * w1, bx - px * w1, by, bz - pz * w1, k1, k0);
            beamTri(lx + px * w0, ly, lz + pz * w0, bx - px * w1, by, bz - pz * w1, lx - px * w0, ly, lz - pz * w0, k1, k0);
            // вертикальный клин
            beamTri(lx, ly + w0, lz, bx, by + w1 * 0.6F, bz, bx, by - w1 * 0.6F, bz, k1, k0);
            beamTri(lx, ly + w0, lz, bx, by - w1 * 0.6F, bz, lx, ly - w0, lz, k1, k0);
            // световая дорожка на земле и воде
            for (int s = 0; s < 6; s++) {
                float d0 = 6 + s * 5;
                float d1 = d0 + 5;
                float wa = 0.9F + d0 * 0.16F;
                float wb = 0.9F + d1 * 0.16F;
                float gy = -0.27F;
                put(0, lx + dx * d0 + px * wa, gy, lz + dz * d0 + pz * wa, 1.25F, 1.22F, 1.1F);
                put(8, lx + dx * d1 + px * wb, gy, lz + dz * d1 + pz * wb, 1.25F, 1.22F, 1.1F);
                put(16, lx + dx * d1 - px * wb, gy, lz + dz * d1 - pz * wb, 1.25F, 1.22F, 1.1F);
                r.tri(dv, 0, MRaster.MUL);
                put(0, lx + dx * d0 + px * wa, gy, lz + dz * d0 + pz * wa, 1.25F, 1.22F, 1.1F);
                put(8, lx + dx * d1 - px * wb, gy, lz + dz * d1 - pz * wb, 1.25F, 1.22F, 1.1F);
                put(16, lx + dx * d0 - px * wa, gy, lz + dz * d0 - pz * wa, 1.25F, 1.22F, 1.1F);
                r.tri(dv, 0, MRaster.MUL);
            }
            // чайки кружат вокруг маяка
            for (int k = 0; k < 5; k++) {
                float ga = t * (0.35F + k * 0.04F) + k * 1.3F;
                float gr = 7 + k * 1.6F;
                float gx = lx + (float) Math.cos(ga) * gr;
                float gz = lz + (float) Math.sin(ga) * gr;
                float gy = 11.5F + k * 0.6F + (float) Math.sin(t * 0.8F + k) * 0.8F;
                if (!r.sphere(gx, gy, gz, 0.6F)) {
                    continue;
                }
                float flap = (float) Math.sin(t * 7 + k * 2) * 0.35F;
                MMesh.rotYXZ(m, -ga, 0, flap);
                gull.draw(r, m, gx, gy, gz, 1.0F, 1.0F, 1.0F, 0.9F, 0);
            }
        }
        // крабики бегают боком по пляжу
        if (outside) {
            float[][] crabs = {{30, 30}, {42, 24}, {35, 31}, {28, 26.5F}, {43, 19}};
            for (int k = 0; k < crabs.length; k++) {
                float cx = crabs[k][0] + (float) Math.sin(t * 0.6F + k * 1.7F) * 1.6F;
                float cz = crabs[k][1] + (float) Math.sin(t * 0.23F + k) * 0.4F;
                if (Math.abs(cx - ex) + Math.abs(cz - ez) > 18 || !r.sphere(cx, 0.1F, cz, 0.3F)) {
                    continue;
                }
                float hop = Math.abs((float) Math.sin(t * 9 + k)) * 0.02F;
                MMesh.rotYXZ(m, k * 0.9F, 0, (float) Math.sin(t * 9 + k) * 0.08F);
                crab.draw(r, m, cx, 0.0F + hop, cz, 1.0F, 1.0F, 1.0F, 0.8F, MRaster.CULL);
            }
        }
    }

    private void quadH(int x, int z, float y, int col) {
        float cr = (col >> 16) & 255;
        float cg = (col >> 8) & 255;
        float cb = col & 255;
        put(0, x, y, z, cr, cg, cb);
        put(8, x + 1, y, z + 1, cr, cg, cb);
        put(16, x + 1, y, z, cr, cg, cb);
        r.tri(dv, 0, 0);
        put(0, x, y, z, cr, cg, cb);
        put(8, x, y, z + 1, cr, cg, cb);
        put(16, x + 1, y, z + 1, cr, cg, cb);
        r.tri(dv, 0, 0);
    }

    /** Треугольник луча: множитель яркости у фонаря k0..на конце k1 (светлее того, что за ним). */
    private void beamTri(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float near, float farK) {
        put(0, ax, ay, az, near, near * 0.98F, near * 0.88F);
        put(8, bx, by, bz, farK, farK, farK);
        put(16, cx, cy, cz, farK, farK, farK);
        r.tri(dv, 0, MRaster.MUL);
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
        if (my.inBox || my.prop > 0) {
            return;
        }
        if ((my.held == MysteryGame.I_BANANA || my.held == MysteryGame.I_FISH) && !(my.role == MysteryGame.KILLER && my.pillow) && !my.gun && !my.oneShot) {
            paw.draw(r, m, hx, hy - 0.02F, hz, 0.28F, 0.28F, 0.28F, light, MRaster.CULL);
            MMesh.rotYXZ(m, yaw + 1.3F, pitch + 0.3F - swing, 0.4F);
            (my.held == MysteryGame.I_FISH ? fish : banana).draw(r, m, hx, hy + 0.02F, hz, 0.22F, 0.22F, 0.22F, light * 1.05F, MRaster.CULL);
            return;
        }
        if (my.gun || my.oneShot) {
            paw.draw(r, m, hx, hy - 0.018F, hz - 0.0F, 0.28F, 0.28F, 0.28F, light, MRaster.CULL);
            (my.gun ? gun : smallGun).draw(r, m, hx, hy + 0.006F, hz, 0.26F, 0.26F, 0.26F, light * 1.05F, MRaster.CULL);
        } else if (g.mode == MysteryGame.M_HOT && g.players[g.hot < 0 ? 0 : g.hot] == my && g.hot >= 0) {
            // горячая подушка в лапах: мигает тем чаще, чем ближе взрыв
            float k = Math.max(0, Math.min(1, g.hotT / g.hotMax));
            float glow = 1.0F + 0.4F * (0.5F + 0.5F * (float) Math.sin(t * (5 + (1 - k) * 20)));
            float shake = (1 - k) * 0.01F * (float) Math.sin(t * 40);
            paw.draw(r, m, hx, hy - 0.02F, hz, 0.28F, 0.28F, 0.28F, light, MRaster.CULL);
            MMesh.rotYXZ(m, yaw - 0.5F - swing * 1.2F, pitch - 0.35F - swing * 0.8F, 0.6F + swing * 0.5F + shake * 8);
            hotPillow.draw(r, m, hx + shake, hy + 0.015F, hz, 0.15F, 0.15F, 0.15F, glow, MRaster.CULL);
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
