package com.example.miniconsole.movers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Особняк «Тайны особняка»: три уровня (подвал, первый этаж с двором, второй этаж) на сетке 48x36 клеток по 1 м.
 * Здесь планировка, лестницы, тайные ходы, коллизии, навигация ботов, лучи (видимость и выстрелы) и заранее посчитанная
 * видимость кусков карты (PVS) для быстрой отрисовки. Не знает про Minecraft и одинаков у всех игроков.
 */
final class MysteryMap {
    static final int W = 48;
    static final int D = 36;
    static final int LV = 3;
    /** Высота этажа и потолка. */
    static final float H = 3.2F;
    static final float CEIL = 3.0F;
    static final int TILE = 4;
    static final int TW = W / TILE;
    static final int TD = D / TILE;

    // ---- клетки
    static final byte VOID = 0;
    static final byte FLOOR = 1;
    static final byte WALL = 2;
    static final byte WINDOW = 3;
    /** Мебель по пояс: не пройти, но видно поверх. */
    static final byte SOLID = 4;
    /** Высокая мебель: шкафы, полки — не видно насквозь. */
    static final byte TALL = 5;
    static final byte STAIR = 6;
    static final byte GRASS = 7;
    /** Забор и живая изгородь: не пройти, видно насквозь. */
    static final byte FENCE = 8;
    /** Вода (море, подземное озеро): не пройти, видно и простреливается насквозь. */
    static final byte WATER = 9;

    // ---- стили комнат
    static final int S_HALL = 0;
    static final int S_KITCHEN = 1;
    static final int S_DINING = 2;
    static final int S_LIBRARY = 3;
    static final int S_LIVING = 4;
    static final int S_GREEN = 5;
    static final int S_BED = 6;
    static final int S_MASTER = 7;
    static final int S_BATH = 8;
    static final int S_PLAY = 9;
    static final int S_ATTIC = 10;
    static final int S_GALLERY = 11;
    static final int S_CELLAR = 12;
    static final int S_BOILER = 13;
    static final int S_STORE = 14;
    static final int S_SECRET = 15;
    static final int S_YARD = 16;
    // ---- остров с маяком
    static final int S_SAND = 17;
    static final int S_PIER = 18;
    static final int S_MEADOW = 19;
    static final int S_CLIFF = 20;
    static final int S_TAVERN = 21;
    static final int S_HUT = 22;
    static final int S_SHOP = 23;
    static final int S_LIGHT = 24;
    static final int S_CAVE = 25;
    static final int S_INN = 26;
    static final int S_LCELLAR = 27;
    static final int S_BOATHOUSE = 28;

    /** Материал наружной стороны стены: 0 — кирпич особняка, 1 — скала, 2 — доски, 3 — маяк (белый с красным). */
    static final byte M_BRICK = 0;
    static final byte M_ROCK = 1;
    static final byte M_WOOD = 2;
    static final byte M_TOWER = 3;

    /** Мебель и украшения (что рисовать в клетке). */
    static final int F_NONE = 0;
    static final int F_COUNTER = 1;
    static final int F_STOVE = 2;
    static final int F_FRIDGE = 3;
    static final int F_ISLAND = 4;
    static final int F_TABLE = 5;
    static final int F_SIDEBOARD = 6;
    static final int F_SHELF = 7;
    static final int F_FIREPLACE = 8;
    static final int F_DESK = 9;
    static final int F_SOFA = 10;
    static final int F_COFFEE = 11;
    static final int F_PIANO = 12;
    static final int F_POT = 13;
    static final int F_CLOCK = 14;
    static final int F_STATUE = 15;
    static final int F_BED = 16;
    static final int F_WARDROBE = 17;
    static final int F_BATH = 18;
    static final int F_TOYS = 19;
    static final int F_BOXES = 20;
    static final int F_BARREL = 21;
    static final int F_BOILER = 22;
    static final int F_CRATE = 23;
    static final int F_FOUNTAIN = 24;
    static final int F_BUSH = 25;
    static final int F_TREE = 26;
    static final int F_LAMPPOST = 27;
    static final int F_HEDGE = 28;
    static final int F_BENCH = 29;
    static final int F_CURTAIN = 30;
    static final int F_BALLPIT = 31;
    static final int F_PLANT = 32;
    static final int F_SINK = 33;
    static final int F_GRAVE = 34;
    static final int F_ARMCHAIR = 35;
    static final int F_NIGHTSTAND = 36;
    static final int F_HORSE = 37;
    static final int F_DRESSER = 38;
    static final int F_PALM = 39;
    static final int F_UMBRELLA = 40;
    static final int F_DECKCHAIR = 41;
    static final int F_CASTLE = 42;
    static final int F_ROCK = 43;
    static final int F_BOAT = 44;
    static final int F_WELL = 45;
    static final int F_NET = 46;
    static final int F_CHEST = 47;
    static final int F_CANNON = 48;
    static final int F_TELESCOPE = 49;
    static final int F_CAMPFIRE = 50;
    static final int F_BOLLARD = 51;
    static final int F_TORCH = 52;
    static final int F_STALL = 53;
    static final int F_ANCHOR = 54;
    static final int F_PARAPET = 55;
    static final int F_STALAG = 56;
    static final int F_LAMPROOM = 57;

    static final class Stair {
        int lvl;
        int x0;
        int x1;
        /** Нижняя граница первой ступени (координата z края) и направление подъёма по z (+1/-1). */
        int zEdge;
        int dir;
        int len;
    }

    static final class Light {
        float x;
        float y;
        float z;
        float rad;
        float r;
        float g;
        float b;
        int room;
        int lvl;
    }

    static final class Room {
        int lvl;
        int x0;
        int z0;
        int x1;
        int z1;
        int style;
        String name;
    }

    final byte[] kind = new byte[LV * W * D];
    final byte[] furn = new byte[LV * W * D];
    /** Поворот мебели: 0 — лицом на +z, 1 — на +x, 2 — на -z, 3 — на -x. */
    final byte[] rot = new byte[LV * W * D];
    final byte[] style = new byte[LV * W * D];
    final short[] room = new short[LV * W * D];
    /** С этого номера комнаты — открытые зоны (деревня, пляж…): свет фонарей между ними не обрывается. */
    int zoneFrom = Integer.MAX_VALUE;

    /** Одно ли это помещение для света (все уличные зоны — одно). */
    boolean sameSpace(int a, int b) {
        return a == b || a >= zoneFrom && b >= zoneFrom;
    }
    final boolean[] door = new boolean[LV * W * D];
    final boolean[] hide = new boolean[LV * W * D];
    final boolean[] puddle = new boolean[LV * W * D];
    /** Запертые двери на улицу (стена с нарисованной дверью): из дома не выйти. */
    final boolean[] locked = new boolean[LV * W * D];
    final boolean[] outdoor = new boolean[LV * W * D];
    /** Материал наружных стен (см. M_*). */
    final byte[] wallMat = new byte[LV * W * D];
    /** Мощёная дорожка (рисуется камнем). */
    final boolean[] path = new boolean[LV * W * D];
    /** Полоса прилива: в прилив залита водой (скользко). */
    final boolean[] tide = new boolean[LV * W * D];
    /** Какая карта: 0 — особняк, 1 — остров с маяком. */
    final int id;
    /** Где могут летать духи (прямоугольник). */
    float minX = 4.6F;
    float maxX = 43.4F;
    float minZ = 4.6F;
    float maxZ = 27.4F;
    float maxY = base(2) + CEIL - 0.3F;
    /** Маяк: центр башни и высота лампы (для луча); lampY < 0 — маяка нет. */
    float lampX;
    float lampZ;
    float lampY = -1;
    /** Дома для крыш: x0, z0, x1, z1 (включая стены), уровень потолка, цвет крыши. */
    final List<int[]> buildings = new ArrayList<>();
    /** Модели и видимость этой карты (строятся вместе с ней в MysteryView.map). */
    MysteryArt art;
    MysteryVis vis;
    /** Название «двора» (открытая часть карты без своей зоны). */
    String outsideName = "Двор";
    /** Тайный ход: клетка-выход (индекс) или -1. */
    final int[] secret = new int[LV * W * D];
    final float[] secretYaw = new float[LV * W * D];
    final byte[] stairId = new byte[LV * W * D];
    final List<Stair> stairs = new ArrayList<>();
    final List<Light> lights = new ArrayList<>();
    final List<Room> rooms = new ArrayList<>();
    /** Где появляются котики в начале раунда. */
    final List<float[]> spawns = new ArrayList<>();
    /** Где могут лежать монетки. */
    int[] coinCells = new int[0];
    /** Видимость кусков: для куска (уровень, tx, tz) — список видимых кусков (уровень * TW * TD + tz * TW + tx). */

    static int idx(int l, int x, int z) {
        return (l * D + z) * W + x;
    }

    static int lvlOf(int c) {
        return c / (W * D);
    }

    static int xOf(int c) {
        return c % W;
    }

    static int zOf(int c) {
        return c / W % D;
    }

    static float base(int l) {
        return (l - 1) * H;
    }

    static boolean inside(int x, int z) {
        return x >= 0 && z >= 0 && x < W && z < D;
    }

    MysteryMap() {
        this(0);
    }

    MysteryMap(int id) {
        this.id = id;
        Arrays.fill(secret, -1);
        Arrays.fill(stairId, (byte) -1);
        if (id == 1) {
            MysteryIsland.build(this);
            roomsIsland();
        } else {
            build();
            rooms();
        }
        doorStyles();
        coins();
    }

    // ------------------------------------------------------------------ планировка
    void set(int l, int x0, int z0, int x1, int z1, byte k) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                kind[idx(l, x, z)] = k;
            }
        }
    }

    void styleRect(int l, int x0, int z0, int x1, int z1, int st, String name) {
        Room r = new Room();
        r.lvl = l;
        r.x0 = x0;
        r.z0 = z0;
        r.x1 = x1;
        r.z1 = z1;
        r.style = st;
        r.name = name;
        rooms.add(r);
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                kind[idx(l, x, z)] = FLOOR;
                style[idx(l, x, z)] = (byte) st;
            }
        }
    }

    void doorAt(int l, int x, int z) {
        int c = idx(l, x, z);
        kind[c] = FLOOR;
        door[c] = true;
    }

    void window(int l, int x, int z) {
        kind[idx(l, x, z)] = WINDOW;
    }

    /** Мебель: kind SOLID/TALL (или FLOOR для украшений), тип и поворот. */
    void put(int l, int x, int z, int f, int r, byte k) {
        int c = idx(l, x, z);
        furn[c] = (byte) f;
        rot[c] = (byte) r;
        kind[c] = k;
    }

    void putRect(int l, int x0, int z0, int x1, int z1, int f, int r, byte k) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                put(l, x, z, f, r, k);
            }
        }
    }

    void light(int l, float x, float z, float y, float rad, int col) {
        Light g = new Light();
        g.lvl = l;
        g.x = x;
        g.z = z;
        g.y = base(l) + y;
        g.rad = rad;
        g.r = ((col >> 16) & 255) / 255.0F;
        g.g = ((col >> 8) & 255) / 255.0F;
        g.b = (col & 255) / 255.0F;
        lights.add(g);
    }

    void stair(int l, int x0, int x1, int zFirst, int dir, int len) {
        Stair s = new Stair();
        s.lvl = l;
        s.x0 = x0;
        s.x1 = x1;
        s.dir = dir;
        s.len = len;
        s.zEdge = dir > 0 ? zFirst : zFirst + 1;
        stairs.add(s);
    }

    /** Лестницы прорезаются в самом конце, когда все этажи уже построены. */
    void carveStairs() {
        for (int id = 0; id < stairs.size(); id++) {
            Stair s = stairs.get(id);
            int zFirst = s.dir > 0 ? s.zEdge : s.zEdge - 1;
            for (int k = 0; k < s.len; k++) {
                int z = zFirst + k * s.dir;
                for (int x = s.x0; x <= s.x1; x++) {
                    int c = idx(s.lvl, x, z);
                    kind[c] = STAIR;
                    furn[c] = F_NONE;
                    stairId[c] = (byte) id;
                    // над лестницей — проём с перилами
                    int u = idx(s.lvl + 1, x, z);
                    kind[u] = VOID;
                    furn[u] = F_NONE;
                    stairId[u] = (byte) id;
                }
            }
        }
    }

    /** Самопроверка карты: у каждой лестницы есть вход внизу и площадка наверху. */
    String check() {
        StringBuilder sb = new StringBuilder();
        for (Stair s : stairs) {
            int zFirst = s.dir > 0 ? s.zEdge : s.zEdge - 1;
            int below = zFirst - s.dir;
            int above = zFirst + s.len * s.dir;
            for (int x = s.x0; x <= s.x1; x++) {
                if (!walkable(s.lvl, x, below)) {
                    sb.append("stair entry blocked ").append(x).append(',').append(below).append('\n');
                }
                if (!walkable(s.lvl + 1, x, above)) {
                    sb.append("stair landing blocked ").append(x).append(',').append(above).append('\n');
                }
            }
        }
        for (int c = 0; c < secret.length; c++) {
            if (secret[c] >= 0 && !walkable(lvlOf(secret[c]), xOf(secret[c]), zOf(secret[c]))) {
                sb.append("secret target blocked ").append(c).append('\n');
            }
        }
        return sb.toString();
    }

    void secretPair(int l0, int x0, int z0, int l1, int x1, int z1, float yaw1) {
        secret[idx(l0, x0, z0)] = idx(l1, x1, z1);
        secretYaw[idx(l0, x0, z0)] = yaw1;
    }

    private void build() {
        // ================= первый этаж (уровень 1) и двор
        int L = 1;
        set(L, 0, 0, W - 1, D - 1, GRASS);
        for (int c = idx(L, 0, 0); c < idx(L + 1, 0, 0); c++) {
            outdoor[c] = true;
            style[c] = S_YARD;
        }
        set(L, 0, 0, W - 1, 0, FENCE);
        set(L, 0, D - 1, W - 1, D - 1, FENCE);
        set(L, 0, 0, 0, D - 1, FENCE);
        set(L, W - 1, 0, W - 1, D - 1, FENCE);
        // дом
        set(L, 4, 4, 43, 27, WALL);
        for (int z = 4; z <= 27; z++) {
            for (int x = 4; x <= 43; x++) {
                outdoor[idx(L, x, z)] = false;
            }
        }
        styleRect(L, 5, 5, 13, 12, S_KITCHEN, "Кухня");
        styleRect(L, 15, 5, 28, 12, S_DINING, "Столовая");
        styleRect(L, 30, 5, 42, 14, S_LIBRARY, "Библиотека");
        styleRect(L, 5, 14, 16, 26, S_LIVING, "Гостиная");
        styleRect(L, 18, 14, 28, 26, S_HALL, "Холл");
        styleRect(L, 30, 16, 42, 26, S_GREEN, "Оранжерея");
        // на улицу не выйти: входная дверь и чёрный ход на кухне заперты (гроза!)
        locked[idx(L, 23, 27)] = true;
        locked[idx(L, 24, 27)] = true;
        locked[idx(L, 4, 8)] = true;
        doorAt(L, 14, 8);
        doorAt(L, 14, 9);
        doorAt(L, 9, 13);
        doorAt(L, 22, 13);
        doorAt(L, 23, 13);
        doorAt(L, 17, 19);
        doorAt(L, 17, 20);
        doorAt(L, 29, 14);
        doorAt(L, 29, 8);
        doorAt(L, 29, 21);
        doorAt(L, 29, 22);
        doorAt(L, 36, 15);
        doorAt(L, 36, 27);
        for (int x : new int[]{7, 10, 18, 22, 26, 33, 39}) {
            window(L, x, 4);
        }
        for (int z : new int[]{7, 11}) {
            window(L, 43, z);
        }
        for (int z : new int[]{17, 21, 25}) {
            window(L, 4, z);
        }
        for (int x : new int[]{8, 12, 20, 27}) {
            window(L, x, 27);
        }
        // оранжерея — стеклянная
        for (int z = 16; z <= 26; z++) {
            window(L, 43, z);
        }
        for (int x = 30; x <= 42; x++) {
            if (x != 36) {
                window(L, x, 27);
            }
        }
        // кухня
        putRect(L, 5, 5, 10, 5, F_COUNTER, 0, SOLID);
        put(L, 7, 5, F_STOVE, 0, SOLID);
        put(L, 9, 5, F_SINK, 0, SOLID);
        put(L, 13, 5, F_FRIDGE, 0, TALL);
        putRect(L, 7, 8, 9, 9, F_ISLAND, 0, SOLID);
        puddle[idx(L, 6, 11)] = true;
        puddle[idx(L, 7, 11)] = true;
        puddle[idx(L, 6, 10)] = true;
        light(L, 9, 8.5F, 2.6F, 7.5F, 0xFFE2A8);
        light(L, 7.5F, 5.6F, 1.3F, 3.0F, 0xFF8A40);
        // столовая
        putRect(L, 18, 8, 25, 9, F_TABLE, 1, SOLID);
        putRect(L, 16, 5, 18, 5, F_SIDEBOARD, 0, SOLID);
        putRect(L, 25, 5, 27, 5, F_SIDEBOARD, 0, SOLID);
        put(L, 15, 12, F_POT, 0, SOLID);
        put(L, 28, 12, F_POT, 0, SOLID);
        light(L, 19.5F, 8.5F, 2.5F, 7.0F, 0xFFD890);
        light(L, 24.5F, 8.5F, 2.5F, 7.0F, 0xFFD890);
        // библиотека
        putRect(L, 30, 5, 35, 5, F_SHELF, 0, TALL);
        putRect(L, 37, 5, 42, 5, F_SHELF, 0, TALL);
        put(L, 36, 5, F_FIREPLACE, 0, TALL);
        putRect(L, 31, 9, 34, 9, F_SHELF, 0, TALL);
        putRect(L, 31, 12, 34, 12, F_SHELF, 2, TALL);
        putRect(L, 38, 9, 41, 9, F_SHELF, 0, TALL);
        putRect(L, 38, 12, 41, 12, F_SHELF, 2, TALL);
        putRect(L, 36, 11, 36, 12, F_DESK, 1, SOLID);
        put(L, 35, 7, F_ARMCHAIR, 0, SOLID);
        put(L, 37, 7, F_ARMCHAIR, 0, SOLID);
        light(L, 36, 6.0F, 1.0F, 6.5F, 0xFF7A30);
        light(L, 33, 11, 2.5F, 6.0F, 0xFFD890);
        light(L, 40, 11, 2.5F, 6.0F, 0xFFD890);
        // гостиная
        putRect(L, 7, 18, 10, 18, F_SOFA, 0, SOLID);
        putRect(L, 8, 20, 9, 20, F_COFFEE, 0, SOLID);
        putRect(L, 14, 23, 15, 24, F_PIANO, 3, SOLID);
        putRect(L, 11, 14, 14, 14, F_SHELF, 0, TALL);
        put(L, 6, 22, F_ARMCHAIR, 1, SOLID);
        put(L, 16, 14, F_POT, 0, SOLID);
        for (int z : new int[]{17, 21, 25}) {
            put(L, 5, z, F_CURTAIN, 1, FLOOR);
            hide[idx(L, 5, z)] = true;
        }
        light(L, 9, 20, 2.6F, 7.5F, 0xFFC880);
        light(L, 14, 24, 2.4F, 5.0F, 0xFFD890);
        // холл: парадная лестница наверх
        stair(L, 26, 27, 23, -1, 6);
        put(L, 18, 14, F_CLOCK, 0, TALL);
        put(L, 19, 25, F_STATUE, 0, SOLID);
        put(L, 28, 26, F_POT, 0, SOLID);
        put(L, 21, 18, F_BENCH, 1, SOLID);
        put(L, 21, 21, F_BENCH, 1, SOLID);
        light(L, 23, 20, 2.7F, 9.0F, 0xFFE0A0);
        light(L, 23, 15, 2.5F, 5.0F, 0xFFD890);
        // оранжерея
        for (int[] q : new int[][]{{31, 17}, {34, 19}, {38, 17}, {41, 20}, {31, 24}, {38, 25}, {35, 23}}) {
            put(L, q[0], q[1], F_PLANT, 0, SOLID);
        }
        put(L, 32, 22, F_BUSH, 0, FLOOR);
        hide[idx(L, 32, 22)] = true;
        put(L, 40, 23, F_BUSH, 0, FLOOR);
        hide[idx(L, 40, 23)] = true;
        put(L, 36, 20, F_FOUNTAIN, 0, SOLID);
        light(L, 36, 21, 2.6F, 9.0F, 0xA8D8FF);
        // подвал: спуск из кухни
        stair(0, 11, 12, 6, 1, 6);
        // двор
        putRect(L, 23, 31, 24, 32, F_FOUNTAIN, 0, SOLID);
        for (int[] q : new int[][]{{2, 2}, {45, 2}, {2, 33}, {45, 33}, {2, 15}, {45, 15}, {10, 32}, {37, 32}}) {
            put(L, q[0], q[1], F_TREE, 0, TALL);
        }
        for (int x = 6; x <= 19; x += 3) {
            put(L, x, 30, F_BUSH, 0, SOLID);
            put(L, x + 22, 30, F_BUSH, 0, SOLID);
        }
        for (int x = 3; x <= 20; x++) {
            if (x % 6 != 0) {
                put(L, x, 33, F_HEDGE, 0, FENCE);
                put(L, x + 24, 33, F_HEDGE, 0, FENCE);
            }
        }
        put(L, 15, 32, F_BUSH, 0, FLOOR);
        hide[idx(L, 15, 32)] = true;
        put(L, 33, 32, F_BUSH, 0, FLOOR);
        hide[idx(L, 33, 32)] = true;
        put(L, 20, 29, F_BENCH, 0, SOLID);
        put(L, 27, 29, F_BENCH, 0, SOLID);
        for (int[] q : new int[][]{{3, 6}, {3, 24}, {44, 8}, {44, 22}}) {
            put(L, q[0], q[1], F_GRAVE, 0, SOLID);
        }
        for (int[] q : new int[][]{{21, 29}, {26, 29}, {8, 29}, {39, 29}, {2, 9}, {45, 28}, {24, 1}}) {
            put(L, q[0], q[1], F_LAMPPOST, 0, SOLID);
            light(L, q[0] + 0.5F, q[1] + 0.5F, 2.4F, 6.5F, 0xFFC870);
        }

        // ================= второй этаж (уровень 2)
        L = 2;
        set(L, 4, 4, 43, 27, WALL);
        styleRect(L, 5, 5, 16, 12, S_BED, "Детская спальня");
        styleRect(L, 18, 5, 28, 12, S_MASTER, "Спальня хозяина");
        styleRect(L, 30, 5, 42, 11, S_BATH, "Ванная");
        styleRect(L, 5, 14, 16, 26, S_BED, "Гостевая спальня");
        styleRect(L, 18, 14, 28, 26, S_GALLERY, "Галерея");
        styleRect(L, 30, 13, 42, 19, S_PLAY, "Игровая");
        styleRect(L, 30, 21, 42, 26, S_ATTIC, "Чердак");
        doorAt(L, 10, 13);
        doorAt(L, 23, 13);
        doorAt(L, 24, 13);
        doorAt(L, 17, 20);
        doorAt(L, 17, 21);
        doorAt(L, 29, 16);
        doorAt(L, 29, 8);
        doorAt(L, 36, 12);
        for (int x : new int[]{7, 11, 15, 20, 26, 33, 39}) {
            window(L, x, 4);
        }
        for (int x : new int[]{8, 13, 20, 27, 33, 39}) {
            window(L, x, 27);
        }
        for (int z : new int[]{8, 17, 23}) {
            window(L, 4, z);
            window(L, 43, z);
        }
        // спальни
        putRect(L, 6, 6, 7, 8, F_BED, 0, SOLID);
        putRect(L, 13, 6, 14, 8, F_BED, 0, SOLID);
        put(L, 10, 5, F_TOYS, 0, SOLID);
        put(L, 16, 9, F_WARDROBE, 3, TALL);
        light(L, 10, 9, 2.6F, 7.5F, 0xFFC8D8);
        putRect(L, 22, 5, 24, 7, F_BED, 0, SOLID);
        put(L, 21, 5, F_NIGHTSTAND, 0, SOLID);
        put(L, 25, 5, F_NIGHTSTAND, 0, SOLID);
        put(L, 18, 5, F_WARDROBE, 0, TALL);
        put(L, 28, 10, F_DRESSER, 3, SOLID);
        light(L, 23, 8, 2.6F, 7.5F, 0xFFD8A0);
        putRect(L, 6, 22, 8, 24, F_BED, 1, SOLID);
        put(L, 5, 26, F_WARDROBE, 1, TALL);
        put(L, 12, 14, F_DRESSER, 0, SOLID);
        put(L, 5, 17, F_CURTAIN, 1, FLOOR);
        hide[idx(L, 5, 17)] = true;
        light(L, 10, 20, 2.6F, 7.5F, 0xFFD0A0);
        // ванная
        putRect(L, 39, 5, 41, 6, F_BATH, 0, SOLID);
        put(L, 31, 5, F_SINK, 0, SOLID);
        put(L, 33, 5, F_SINK, 0, SOLID);
        puddle[idx(L, 38, 8)] = true;
        puddle[idx(L, 39, 8)] = true;
        light(L, 36, 8, 2.6F, 7.0F, 0xE0F0FF);
        // игровая: бассейн с шариками — отличное укрытие
        putRect(L, 38, 15, 40, 17, F_BALLPIT, 0, FLOOR);
        for (int z = 15; z <= 17; z++) {
            for (int x = 38; x <= 40; x++) {
                hide[idx(L, x, z)] = true;
            }
        }
        put(L, 32, 14, F_HORSE, 1, SOLID);
        put(L, 31, 18, F_TOYS, 0, SOLID);
        put(L, 35, 13, F_TOYS, 0, SOLID);
        light(L, 36, 16, 2.6F, 8.0F, 0xFFB0E0);
        // галерея: проём лестницы, картины, статуи
        put(L, 19, 25, F_STATUE, 0, SOLID);
        put(L, 21, 14, F_POT, 0, SOLID);
        put(L, 19, 18, F_BENCH, 1, SOLID);
        light(L, 23, 19, 2.6F, 8.5F, 0xFFD890);
        light(L, 23, 25, 2.5F, 5.0F, 0xFFD890);
        // чердак: только через тайные шкафы
        putRect(L, 31, 21, 33, 21, F_BOXES, 0, SOLID);
        put(L, 41, 25, F_BOXES, 0, SOLID);
        put(L, 34, 26, F_BOXES, 0, FLOOR);
        hide[idx(L, 34, 26)] = true;
        put(L, 30, 26, F_WARDROBE, 1, TALL);
        light(L, 36, 23.5F, 2.4F, 6.5F, 0xC8A070);

        // ================= подвал (уровень 0)
        L = 0;
        set(L, 4, 4, 28, 21, WALL);
        styleRect(L, 5, 5, 16, 12, S_CELLAR, "Винный погреб");
        styleRect(L, 18, 5, 27, 12, S_BOILER, "Котельная");
        styleRect(L, 5, 14, 16, 20, S_STORE, "Кладовая");
        styleRect(L, 18, 14, 27, 20, S_SECRET, "Тайная комната");
        doorAt(L, 17, 9);
        doorAt(L, 8, 13);
        doorAt(L, 17, 17);
        doorAt(L, 24, 13);
        for (int z = 6; z <= 11; z += 2) {
            putRect(L, 6, z, 8, z, F_BARREL, 1, TALL);
        }
        putRect(L, 14, 6, 15, 6, F_BARREL, 0, TALL);
        putRect(L, 14, 9, 15, 9, F_BARREL, 0, TALL);
        light(L, 10, 8, 2.4F, 7.0F, 0xFFB060);
        put(L, 23, 6, F_BOILER, 0, TALL);
        put(L, 24, 6, F_BOILER, 0, TALL);
        putRect(L, 19, 11, 20, 12, F_CRATE, 0, SOLID);
        light(L, 23.5F, 7.5F, 1.4F, 6.0F, 0xFF6A30);
        light(L, 23, 10, 2.4F, 6.0F, 0xFFB060);
        for (int[] q : new int[][]{{6, 15}, {7, 15}, {6, 16}, {12, 19}, {13, 19}, {15, 15}, {10, 17}}) {
            put(L, q[0], q[1], F_CRATE, 0, SOLID);
        }
        put(L, 15, 20, F_BOXES, 0, FLOOR);
        hide[idx(L, 15, 20)] = true;
        light(L, 10, 17, 2.4F, 6.5F, 0xFFB060);
        put(L, 21, 15, F_DESK, 0, SOLID);
        put(L, 27, 14, F_FIREPLACE, 1, TALL);
        putRect(L, 25, 20, 26, 20, F_SHELF, 2, TALL);
        light(L, 22, 17, 2.4F, 6.5F, 0xC890FF);

        // ================= тайные ходы (E рядом)
        // камин в библиотеке ↔ тайная комната подвала
        secretPair(1, 36, 5, 0, 26, 14, (float) Math.PI * 1.5F);
        secretPair(0, 27, 14, 1, 36, 6, 0.0F);
        // шкаф хозяина ↔ чердак, шкаф гостевой ↔ чердак
        secretPair(2, 18, 5, 2, 31, 26, (float) Math.PI * 0.5F);
        secretPair(2, 5, 26, 2, 31, 25, (float) Math.PI * 0.5F);
        secretPair(2, 30, 26, 2, 19, 6, 0.0F);
        // детская: шкаф ведёт в ванную (короткий путь)
        secretPair(2, 16, 9, 2, 32, 8, (float) Math.PI * 0.5F);

        carveStairs();
        // старт: холл и двор
        for (int i = 0; i < 8; i++) {
            float sx = i < 4 ? 19.5F + i * 2.2F : 19.5F + (i - 4) * 2.2F;
            float sz = i < 4 ? 16.5F : 24.5F;
            spawns.add(new float[]{1, sx, sz});
        }
    }

    /** Номера комнат: заливка от клеток каждой комнаты (двери в комнату не входят). */
    private void rooms() {
        Arrays.fill(room, (short) -1);
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            for (int z = r.z0; z <= r.z1; z++) {
                for (int x = r.x0; x <= r.x1; x++) {
                    room[idx(r.lvl, x, z)] = (short) i;
                }
            }
        }
        // двор — общая «комната» уровня 1
        for (int c = idx(1, 0, 0); c < idx(2, 0, 0); c++) {
            if (outdoor[c]) {
                room[c] = (short) rooms.size();
            }
        }
        for (Light g : lights) {
            int c = idx(g.lvl, Math.max(0, Math.min(W - 1, (int) g.x)), Math.max(0, Math.min(D - 1, (int) g.z)));
            g.room = room[c];
            if (g.room < 0) {
                // лампа над мебелью у стены: ищем комнату рядом
                for (int d = 0; d < 9 && g.room < 0; d++) {
                    int x = (int) g.x + d % 3 - 1;
                    int z = (int) g.z + d / 3 - 1;
                    if (inside(x, z)) {
                        g.room = room[idx(g.lvl, x, z)];
                    }
                }
            }
        }
    }

    /** Остров: зоны уже размечены строителем (room[] и rooms), остаётся привязать лампы к зонам. */
    private void roomsIsland() {
        for (Light g : lights) {
            int c = idx(g.lvl, Math.max(0, Math.min(W - 1, (int) g.x)), Math.max(0, Math.min(D - 1, (int) g.z)));
            g.room = room[c];
            for (int d = 0; d < 9 && g.room < 0; d++) {
                int x = (int) g.x + d % 3 - 1;
                int z = (int) g.z + d / 3 - 1;
                if (inside(x, z)) {
                    g.room = room[idx(g.lvl, x, z)];
                }
            }
        }
    }

    /** Проём двери выглядит как одна из комнат, которые он соединяет (а не трава двора или плитка холла). */
    private void doorStyles() {
        int[][] d = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int c = 0; c < kind.length; c++) {
            if (!door[c]) {
                continue;
            }
            int l = lvlOf(c);
            int x = xOf(c);
            int z = zOf(c);
            int first = -1;
            boolean match = false;
            for (int[] q : d) {
                int nx = x + q[0];
                int nz = z + q[1];
                if (!inside(nx, nz)) {
                    continue;
                }
                int n = idx(l, nx, nz);
                if (door[n] || outdoor[n] || kind[n] != FLOOR && kind[n] != SOLID && kind[n] != TALL && kind[n] != STAIR) {
                    continue;
                }
                match |= style[n] == style[c];
                if (first < 0) {
                    first = style[n];
                }
            }
            if (!match && first >= 0) {
                style[c] = (byte) first;
            }
        }
    }

    private void coins() {
        List<Integer> l = new ArrayList<>();
        for (int c = 0; c < kind.length; c++) {
            byte k = kind[c];
            if (outdoor[c] && id == 0) {
                hide[c] = false;   // во двор особняка не попасть: ни монеток, ни укрытий там нет
                continue;
            }
            if ((k == FLOOR || k == GRASS) && !door[c] && furn[c] == F_NONE && !puddle[c]) {
                l.add(c);
            }
        }
        // только клетки, куда можно дойти от места появления (уголки за лестничным проёмом и т. п. — мимо)
        if (!spawns.isEmpty()) {
            float[] s0 = spawns.get(0);
            path(idx((int) s0[0], (int) s0[1], (int) s0[2]), c -> false, true);
            l.removeIf(c -> navDist[c] < 0);
            for (int c = 0; c < hide.length; c++) {
                if (hide[c] && navDist[c] < 0 && (kind[c] == FLOOR || kind[c] == GRASS)) {
                    hide[c] = false;
                }
            }
        }
        coinCells = l.stream().mapToInt(Integer::intValue).toArray();
    }

    // ------------------------------------------------------------------ высота и проходимость
    /** Поверхность клетки на высоте: высота пола/ступени в точке (px, pz) или NaN, если там не стоять. */
    float surface(int l, int x, int z, float px, float pz) {
        if (l < 0 || l >= LV || !inside(x, z)) {
            return Float.NaN;
        }
        int c = idx(l, x, z);
        byte k = kind[c];
        if (k == FLOOR || k == GRASS) {
            return base(l);
        }
        if ((k == SOLID || k == TALL) && !Float.isNaN(fp[c * 4]) && !inFurniture(c, px, pz)) {
            return base(l);
        }
        if (k == STAIR) {
            Stair s = stairs.get(stairId[c]);
            float t = (pz - s.zEdge) * s.dir / s.len;
            return base(l) + Math.max(0.0F, Math.min(1.0F, t)) * H;
        }
        return Float.NaN;
    }

    /** Уровень, на чьей поверхности можно стоять в точке при высоте ног y (-1 — нельзя). */
    int standLevel(int l, float px, float pz, float y) {
        int x = (int) Math.floor(px);
        int z = (int) Math.floor(pz);
        for (int d = 0; d < 3; d++) {
            int ll = d == 0 ? l : d == 1 ? l + 1 : l - 1;
            float s = surface(ll, x, z, px, pz);
            if (!Float.isNaN(s) && Math.abs(s - y) < 0.72F) {
                return ll;
            }
        }
        return -1;
    }

    /** Настоящий контур мебели в клетке (x0, z0, x1, z1 в долях клетки); NaN — вся клетка. */
    final float[] fp = new float[LV * W * D * 4];

    {
        java.util.Arrays.fill(fp, Float.NaN);
    }

    /**
     * Контуры мебели по её модели: столкновения совпадают с тем, что видно (ствол дерева, фонарь, часы, пианино).
     * Коробки: x0, y0, z0, x1, y1, z1, уровень (мировые координаты).
     */
    void setFootprints(java.util.List<float[]> boxes) {
        for (int c = 0; c < kind.length; c++) {
            if (kind[c] != SOLID && kind[c] != TALL || furn[c] == F_NONE) {
                continue;
            }
            int l = lvlOf(c);
            int x = xOf(c);
            int z = zOf(c);
            float fb = base(l);
            float ax = 9;
            float az = 9;
            float bx = -9;
            float bz = -9;
            for (float[] b : boxes) {
                if (b[6] != l || b[1] > fb + 1.0F || b[4] < fb + 0.08F) {
                    continue;
                }
                float x0 = Math.max(x, b[0]);
                float z0 = Math.max(z, b[2]);
                float x1 = Math.min(x + 1, b[3]);
                float z1 = Math.min(z + 1, b[5]);
                if (x1 - x0 < 0.01F || z1 - z0 < 0.01F) {
                    continue;
                }
                ax = Math.min(ax, x0 - x);
                az = Math.min(az, z0 - z);
                bx = Math.max(bx, x1 - x);
                bz = Math.max(bz, z1 - z);
            }
            if (bx <= ax || bz <= az) {
                continue;
            }
            // крошечный зазор у края клетки не оставляем: в щель шириной в пару сантиметров всё равно не пройти
            fp[c * 4] = ax < 0.12F ? 0 : ax;
            fp[c * 4 + 1] = az < 0.12F ? 0 : az;
            fp[c * 4 + 2] = bx > 0.88F ? 1 : bx;
            fp[c * 4 + 3] = bz > 0.88F ? 1 : bz;
        }
    }

    /** Ступени или проём над ними (у марша по бокам стенки и перила). */
    private boolean stairy(int c) {
        return kind[c] == STAIR || kind[c] == VOID && stairId[c] >= 0;
    }

    /** Точка внутри мебели клетки (с учётом контура). */
    boolean inFurniture(int c, float px, float pz) {
        if (Float.isNaN(fp[c * 4])) {
            return true;
        }
        float lx = px - xOf(c);
        float lz = pz - zOf(c);
        return lx >= fp[c * 4] && lx <= fp[c * 4 + 2] && lz >= fp[c * 4 + 1] && lz <= fp[c * 4 + 3];
    }

    /** Тело для движения: игроки и боты. */
    static final class Body {
        float x;
        float z;
        float y;
        int lvl = 1;
        float r = 0.3F;
    }

    /**
     * Сдвинуть тело на (dx, dz) со скольжением вдоль стен. Переход на другой этаж — по лестнице, сам собой.
     * Возвращает true, если тело упёрлось.
     */
    boolean move(Body b, float dx, float dz) {
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        int steps = Math.max(1, (int) Math.ceil(len / 0.15F));
        boolean hit = false;
        for (int s = 0; s < steps; s++) {
            boolean hx = step(b, dx / steps, 0);
            boolean hz = step(b, 0, dz / steps);
            if (hx && hz && dx != 0 && dz != 0) {
                // упёрлись в «клин» (угол стены и ствол дерева): по осям не выйти, а наискосок можно
                hx = step(b, dx / steps, dz / steps);
                hz = hx;
            }
            hit |= hx || hz;
        }
        return hit;
    }

    private boolean step(Body b, float dx, float dz) {
        float nx = b.x + dx;
        float nz = b.z + dz;
        if (blocked(b, nx, nz)) {
            return true;
        }
        int l = standLevel(b.lvl, nx, nz, b.y);
        if (l < 0) {
            return true;
        }
        b.x = nx;
        b.z = nz;
        b.lvl = l;
        float s = surface(l, (int) Math.floor(nx), (int) Math.floor(nz), nx, nz);
        if (!Float.isNaN(s)) {
            b.y = s;
        }
        return false;
    }

    /** Задевает ли круг тела непроходимые клетки (с учётом лестниц и высоты). */
    boolean blocked(Body b, float px, float pz) {
        int x0 = (int) Math.floor(px - b.r);
        int x1 = (int) Math.floor(px + b.r);
        int z0 = (int) Math.floor(pz - b.r);
        int z1 = (int) Math.floor(pz + b.r);
        // лестница огорожена с боков стенкой: круг тела не может пересечь границу «ступени | пол» по x
        if (b.lvl >= 0 && b.lvl < LV) {
            for (int z = z0; z <= z1; z++) {
                float dz = pz < z ? z - pz : pz > z + 1 ? pz - z - 1 : 0;
                for (int x = x0; x < x1; x++) {
                    float dx = px - (x + 1);
                    if (dx * dx + dz * dz >= b.r * b.r || !inside(x, z) || !inside(x + 1, z)) {
                        continue;
                    }
                    if (stairy(idx(b.lvl, x, z)) != stairy(idx(b.lvl, x + 1, z))) {
                        return true;
                    }
                }
            }
        }
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                // ближайшая к центру точка клетки (у мебели — её настоящего контура)
                float cx0 = x;
                float cz0 = z;
                float cx1 = x + 1;
                float cz1 = z + 1;
                if (inside(x, z) && b.lvl >= 0 && b.lvl < LV) {
                    int c = idx(b.lvl, x, z);
                    if ((kind[c] == SOLID || kind[c] == TALL) && !Float.isNaN(fp[c * 4])) {
                        cx0 = x + fp[c * 4];
                        cz0 = z + fp[c * 4 + 1];
                        cx1 = x + fp[c * 4 + 2];
                        cz1 = z + fp[c * 4 + 3];
                    }
                }
                float qx = Math.max(cx0, Math.min(cx1, px));
                float qz = Math.max(cz0, Math.min(cz1, pz));
                float ddx = px - qx;
                float ddz = pz - qz;
                if (ddx * ddx + ddz * ddz >= b.r * b.r) {
                    continue;
                }

                if (standLevel(b.lvl, Math.max(x + 0.01F, Math.min(x + 0.99F, qx)), Math.max(z + 0.01F, Math.min(z + 0.99F, qz)), b.y) < 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Пройти можно (центр клетки) с уровня l на высоте y. */
    boolean walkable(int l, int x, int z) {
        if (!inside(x, z)) {
            return false;
        }
        byte k = kind[idx(l, x, z)];
        return k == FLOOR || k == GRASS || k == STAIR;
    }

    // ------------------------------------------------------------------ лучи
    /** Прозрачна ли клетка для взгляда. */
    boolean seeThrough(int l, int x, int z) {
        if (l < 0 || l >= LV || !inside(x, z)) {
            return false;
        }
        int c = idx(l, x, z);
        byte k = kind[c];
        return k == FLOOR || k == GRASS || k == STAIR || k == SOLID || k == FENCE || k == WATER || k == VOID && (stairId[c] >= 0 || outdoor[c]);
    }

    /** Простреливается ли клетка струёй/подушкой (окна и высокая мебель — нет). */
    boolean shootThrough(int l, int x, int z) {
        if (l < 0 || l >= LV || !inside(x, z)) {
            return false;
        }
        int c = idx(l, x, z);
        byte k = kind[c];
        return k == FLOOR || k == GRASS || k == STAIR || k == SOLID || k == FENCE || k == WATER || k == VOID && (stairId[c] >= 0 || outdoor[c]);
    }

    /** Свободна ли прямая между точками на уровне l (по клеткам). see — для взгляда, иначе для выстрела. */
    boolean line(int l, float ax, float az, float bx, float bz, boolean see) {
        float dx = bx - ax;
        float dz = bz - az;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        int n = (int) Math.ceil(len / 0.25F);
        int last = -1;
        for (int i = 1; i < n; i++) {
            float t = i / (float) n;
            int x = (int) Math.floor(ax + dx * t);
            int z = (int) Math.floor(az + dz * t);
            int c = z * W + x;
            if (c == last) {
                continue;
            }
            last = c;
            if (see ? !seeThrough(l, x, z) : !shootThrough(l, x, z)) {
                return false;
            }
        }
        return true;
    }

    /** Насколько далеко летит луч по горизонтали до стены (не дальше max). */
    float rayLength(int l, float ax, float az, float dx, float dz, float max) {
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-5F) {
            return max;
        }
        dx /= len;
        dz /= len;
        for (float t = 0.1F; t < max; t += 0.1F) {
            int x = (int) Math.floor(ax + dx * t);
            int z = (int) Math.floor(az + dz * t);
            if (!shootThrough(l, x, z)) {
                return t;
            }
        }
        return max;
    }

    // ------------------------------------------------------------------ навигация
    private final int[] navDist = new int[LV * W * D];
    private final int[] navFrom = new int[LV * W * D];
    private final int[] navQueue = new int[LV * W * D];
    private static final int[] DX8 = {1, -1, 0, 0, 1, 1, -1, -1};
    private static final int[] DZ8 = {0, 0, 1, -1, 1, -1, 1, -1};

    /** Высота «узла» навигации (центр клетки). */
    private float nodeY(int c) {
        float s = surface(lvlOf(c), xOf(c), zOf(c), xOf(c) + 0.5F, zOf(c) + 0.5F);
        return Float.isNaN(s) ? Float.NaN : s;
    }

    /** Свободна ли клетка для бота (не мебель, не стена). */
    private boolean navOpen(int c) {
        byte k = kind[c];
        return k == FLOOR || k == GRASS || k == STAIR;
    }

    /**
     * Путь по клеткам от from до ближайшей клетки, где goal(c) истинно; список клеток (без стартовой) или null.
     * Тайные ходы — тоже рёбра. maxNodes ограничивает поиск.
     */
    int[] path(int from, java.util.function.IntPredicate goal, boolean useSecrets) {
        Arrays.fill(navDist, -1);
        navDist[from] = 0;
        navFrom[from] = -1;
        navQueue[0] = from;
        int head = 0;
        int tail = 1;
        int found = -1;
        while (head < tail) {
            int c = navQueue[head++];
            if (c != from && goal.test(c)) {
                found = c;
                break;
            }
            int l = lvlOf(c);
            int x = xOf(c);
            int z = zOf(c);
            float y = nodeY(c);
            for (int d = 0; d < 8; d++) {
                int tx = x + DX8[d];
                int tz = z + DZ8[d];
                if (!inside(tx, tz)) {
                    continue;
                }
                // диагональ — только если оба соседних угла свободны (не срезать углы стен)
                if (d >= 4 && (!navOpen(idx(l, tx, z)) || !navOpen(idx(l, x, tz)))) {
                    continue;
                }
                // и не срезать угол лестничной стенки
                if (d >= 4 && (kind[idx(l, tx, z)] == STAIR || kind[idx(l, x, tz)] == STAIR)) {
                    continue;
                }
                int tl = -1;
                int t = -1;
                for (int k = 0; k < 3 && t < 0; k++) {
                    int ll = k == 0 ? l : k == 1 ? l + 1 : l - 1;
                    if (ll < 0 || ll >= LV) {
                        continue;
                    }
                    int cand = idx(ll, tx, tz);
                    if (!navOpen(cand)) {
                        continue;
                    }
                    float ty = nodeY(cand);
                    if (!Float.isNaN(ty) && Math.abs(ty - y) < 0.72F) {
                        t = cand;
                        tl = ll;
                    }
                }
                if (t < 0 || navDist[t] >= 0) {
                    continue;
                }
                if (d >= 4 && kind[t] == STAIR) {
                    continue;
                }
                // на лестницу и с неё — только с концов марша (по бокам стенки)
                if (DX8[d] != 0 && (kind[t] == STAIR) != (kind[c] == STAIR)) {
                    continue;
                }
                navDist[t] = navDist[c] + 1;
                navFrom[t] = c;
                navQueue[tail++] = t;
            }
            if (useSecrets) {
                // тайный ход: из соседней клетки (стоя рядом со шкафом/камином)
                for (int d = 0; d < 4; d++) {
                    int sx = x + DX8[d];
                    int sz = z + DZ8[d];
                    if (!inside(sx, sz)) {
                        continue;
                    }
                    int sc = idx(l, sx, sz);
                    int to = secret[sc];
                    if (to >= 0 && navDist[to] < 0 && navOpen(to)) {
                        navDist[to] = navDist[c] + 3;
                        navFrom[to] = c;
                        navQueue[tail++] = to;
                    }
                }
            }
        }
        if (found < 0) {
            return null;
        }
        int n = 0;
        for (int c = found; c != from; c = navFrom[c]) {
            n++;
        }
        int[] p = new int[n];
        for (int c = found, i = n - 1; c != from; c = navFrom[c], i--) {
            p[i] = c;
        }
        return p;
    }

    /** Расстояние в шагах от последнего поиска (для оценки, -1 — недостижимо). */
    int lastDist(int c) {
        return navDist[c];
    }

    // ------------------------------------------------------------------ видимость кусков
    static int tileOf(int l, float x, float z) {
        int tx = Math.max(0, Math.min(TW - 1, (int) Math.floor(x) / TILE));
        int tz = Math.max(0, Math.min(TD - 1, (int) Math.floor(z) / TILE));
        return (l * TD + tz) * TW + tx;
    }


    /** Комната (индекс в rooms, rooms.size() — двор) или -1. */
    int roomAt(int l, float x, float z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        if (l < 0 || l >= LV || !inside(xi, zi)) {
            return -1;
        }
        return room[idx(l, xi, zi)];
    }

    String roomName(int r) {
        if (r < 0) {
            return "";
        }
        return r >= rooms.size() ? outsideName : rooms.get(r).name;
    }
}
