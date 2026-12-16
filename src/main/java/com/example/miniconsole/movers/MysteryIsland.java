package com.example.miniconsole.movers;

/**
 * Вторая карта «Тайны особняка» — остров с маяком. На той же сетке 48x36 и трёх уровнях:
 * уровень 1 — пляж, деревня, причал и лес (на земле, вокруг море); уровень 2 — скалистый утёс с маяком и второй этаж
 * таверны; уровень 0 — пещера контрабандистов с подземным озером. С моря не уйти: вокруг вода, на утёсе — каменный парапет.
 */
final class MysteryIsland {
    private MysteryIsland() {
    }

    /** Остров: скруглённый прямоугольник (суперэллипс) с чуть неровным берегом. */
    static boolean land(int x, int z) {
        float dx = (x + 0.5F - 24.0F) / 20.5F;
        float dz = (z + 0.5F - 18.0F) / 15.0F;
        float wob = 0.07F * (float) Math.sin(x * 0.9F) + 0.06F * (float) Math.cos(z * 1.3F) + 0.05F * (float) Math.sin((x + z) * 0.7F);
        return dx * dx * dx * dx + dz * dz * dz * dz < 1.0F + wob;
    }

    /** Утёс (на уровне 1 — скала, на уровне 2 — травянистая площадка). */
    static boolean plateau(int x, int z) {
        return land(x, z) && (x >= 27 && z <= 15 || x >= 25 && x <= 26 && z <= 9);
    }

    static void build(MysteryMap m) {
        m.outsideName = "Остров";
        java.util.Arrays.fill(m.room, (short) -1);   // улица — не комната (иначе всё снаружи считалось «Маяком»)
        m.minX = 1.5F;
        m.maxX = 46.5F;
        m.minZ = 1.5F;
        m.maxZ = 34.5F;
        m.maxY = 9.0F;
        final int W = MysteryMap.W;
        final int D = MysteryMap.D;
        // ---------------- море и суша (уровень 1), воздух над ними (уровень 2), толща земли (уровень 0)
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                int c1 = MysteryMap.idx(1, x, z);
                int c2 = MysteryMap.idx(2, x, z);
                m.outdoor[c1] = true;
                m.outdoor[c2] = true;
                if (!land(x, z)) {
                    m.kind[c1] = MysteryMap.WATER;
                    m.style[c1] = (byte) MysteryMap.S_SAND;
                } else if (plateau(x, z)) {
                    m.kind[c1] = MysteryMap.WALL;
                    m.wallMat[c1] = MysteryMap.M_ROCK;
                    m.kind[c2] = MysteryMap.GRASS;
                    m.style[c2] = (byte) MysteryMap.S_CLIFF;
                } else {
                    m.kind[c1] = MysteryMap.GRASS;
                    m.style[c1] = (byte) MysteryMap.S_MEADOW;
                }
            }
        }
        // песок: береговая полоса и весь пляж на юго-востоке
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                int c = MysteryMap.idx(1, x, z);
                if (m.kind[c] != MysteryMap.GRASS) {
                    continue;
                }
                int near = waterDist(m, x, z, 3);
                boolean beach = x >= 25 && z >= 16;
                if (near <= 2 || beach) {
                    m.style[c] = (byte) MysteryMap.S_SAND;
                    if (near <= 2 && (z >= 17 || x >= 26 || x <= 7)) {
                        m.tide[c] = true;
                    }
                }
            }
        }
        // причал в море
        for (int z = 27; z < D; z++) {
            for (int x = 22; x <= 24; x++) {
                int c = MysteryMap.idx(1, x, z);
                if (m.kind[c] == MysteryMap.WATER || z >= 30) {
                    m.kind[c] = MysteryMap.FLOOR;
                    m.style[c] = (byte) MysteryMap.S_PIER;
                    m.tide[c] = false;
                }
            }
        }

        // ---------------- маяк на утёсе (уровень 2) и подвал маяка в скале (уровень 1)
        int L = 2;
        m.set(L, 32, 5, 39, 12, MysteryMap.WALL);
        for (int z = 5; z <= 12; z++) {
            for (int x = 32; x <= 39; x++) {
                int c = MysteryMap.idx(L, x, z);
                m.outdoor[c] = false;
                m.wallMat[c] = MysteryMap.M_TOWER;
            }
        }
        m.styleRect(L, 33, 6, 38, 11, MysteryMap.S_LIGHT, "Маяк");
        inside(m, L, 33, 6, 38, 11);
        m.doorAt(L, 35, 12);
        m.doorAt(L, 36, 12);
        m.window(L, 34, 5);
        m.window(L, 37, 5);
        m.window(L, 32, 8);
        m.window(L, 39, 8);
        m.window(L, 39, 10);
        m.lampX = 36.0F;
        m.lampZ = 9.0F;
        m.lampY = 11.4F;
        // внутри башни: стол смотрителя, кровать, сундук, винтовая лестница вниз
        m.put(L, 38, 6, MysteryMap.F_DESK, 3, MysteryMap.SOLID);
        m.putRect(L, 37, 9, 38, 10, MysteryMap.F_BED, 0, MysteryMap.SOLID);
        m.put(L, 38, 11, MysteryMap.F_CHEST, 3, MysteryMap.SOLID);
        m.put(L, 35, 6, MysteryMap.F_TELESCOPE, 0, MysteryMap.SOLID);
        m.light(L, 36.5F, 8.5F, 2.5F, 6.5F, 0xFFD890);
        m.stair(1, 33, 34, 11, -1, 5);

        L = 1;
        m.styleRect(L, 31, 7, 39, 13, MysteryMap.S_LCELLAR, "Подвал маяка");
        inside(m, L, 31, 7, 39, 13);
        // тоннель из подвала на пляж (дверь прямо в скале)
        for (int z = 14; z <= 15; z++) {
            for (int x = 36; x <= 37; x++) {
                int c = MysteryMap.idx(L, x, z);
                m.kind[c] = MysteryMap.FLOOR;
                m.style[c] = (byte) MysteryMap.S_LCELLAR;
                m.outdoor[c] = false;
                m.room[c] = (short) (m.rooms.size() - 1);
            }
        }
        m.doorAt(L, 36, 15);
        m.doorAt(L, 37, 15);
        m.putRect(L, 38, 8, 39, 8, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.putRect(L, 31, 7, 32, 7, MysteryMap.F_CRATE, 0, MysteryMap.SOLID);
        m.put(L, 39, 12, MysteryMap.F_BOXES, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(L, 39, 12)] = true;
        m.put(L, 31, 11, MysteryMap.F_ANCHOR, 1, MysteryMap.SOLID);
        m.light(L, 36.0F, 10.0F, 2.4F, 6.5F, 0xFFB060);
        m.light(L, 36.5F, 14.5F, 2.2F, 3.5F, 0xFFB060);

        // ---------------- таверна «Ржавый якорь» (два этажа)
        m.set(L, 7, 9, 18, 17, MysteryMap.WALL);
        m.set(2, 7, 9, 18, 17, MysteryMap.WALL);
        for (int z = 9; z <= 17; z++) {
            for (int x = 7; x <= 18; x++) {
                for (int l = 1; l <= 2; l++) {
                    int c = MysteryMap.idx(l, x, z);
                    m.outdoor[c] = false;
                    m.wallMat[c] = MysteryMap.M_WOOD;
                }
            }
        }
        m.styleRect(L, 8, 10, 17, 16, MysteryMap.S_TAVERN, "Таверна");
        inside(m, L, 8, 10, 17, 16);
        m.doorAt(L, 12, 17);
        m.doorAt(L, 13, 17);
        m.doorAt(L, 18, 16);
        m.window(L, 10, 9);
        m.window(L, 14, 9);
        m.window(L, 7, 12);
        m.window(L, 7, 15);
        m.window(L, 9, 17);
        m.window(L, 16, 17);
        m.putRect(L, 9, 11, 13, 11, MysteryMap.F_COUNTER, 0, MysteryMap.SOLID);
        m.putRect(L, 9, 10, 13, 10, MysteryMap.F_SHELF, 0, MysteryMap.TALL);
        m.putRect(L, 14, 10, 17, 10, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.put(L, 8, 13, MysteryMap.F_FIREPLACE, 1, MysteryMap.TALL);
        m.putRect(L, 10, 14, 11, 15, MysteryMap.F_TABLE, 1, MysteryMap.SOLID);
        m.put(L, 14, 14, MysteryMap.F_TABLE, 0, MysteryMap.SOLID);
        m.put(L, 8, 16, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.light(L, 12.0F, 13.0F, 2.5F, 7.5F, 0xFFC878);
        m.light(L, 9.0F, 13.0F, 1.0F, 5.0F, 0xFF7A30);
        m.light(L, 15.5F, 14.0F, 2.5F, 5.0F, 0xFFC878);
        m.stair(L, 16, 17, 15, -1, 5);

        m.styleRect(2, 8, 10, 17, 16, MysteryMap.S_INN, "Комнаты таверны");
        inside(m, 2, 8, 10, 17, 16);
        // перегородка с дверью: комната капитана и спальня
        m.set(2, 12, 10, 12, 16, MysteryMap.WALL);
        m.doorAt(2, 12, 13);
        m.window(2, 10, 9);
        m.window(2, 15, 9);
        m.window(2, 9, 17);
        m.window(2, 14, 17);
        m.window(2, 7, 13);
        m.putRect(2, 8, 10, 9, 11, MysteryMap.F_BED, 0, MysteryMap.SOLID);
        m.put(2, 11, 10, MysteryMap.F_WARDROBE, 0, MysteryMap.TALL);
        m.put(2, 8, 16, MysteryMap.F_DRESSER, 1, MysteryMap.SOLID);
        m.put(2, 11, 16, MysteryMap.F_CHEST, 2, MysteryMap.SOLID);
        m.putRect(2, 13, 15, 14, 16, MysteryMap.F_BED, 2, MysteryMap.SOLID);
        m.put(2, 13, 10, MysteryMap.F_NIGHTSTAND, 0, MysteryMap.SOLID);
        m.put(2, 15, 10, MysteryMap.F_CURTAIN, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(2, 15, 10)] = true;
        m.light(2, 10.0F, 13.0F, 2.5F, 6.0F, 0xFFD8A0);
        m.light(2, 14.5F, 12.5F, 2.5F, 6.0F, 0xFFD8A0);
        m.buildings.add(new int[]{7, 9, 18, 17, 2, 0x7A3A2E});

        // ---------------- рыбацкий домик
        house(m, 6, 20, 12, 26, MysteryMap.S_HUT, "Рыбацкий домик", 0x4A5A7A);
        m.doorAt(L, 12, 23);
        m.window(L, 6, 23);
        m.window(L, 9, 20);
        m.window(L, 9, 26);
        m.putRect(L, 7, 21, 8, 22, MysteryMap.F_BED, 0, MysteryMap.SOLID);
        m.put(L, 11, 21, MysteryMap.F_NET, 0, MysteryMap.FLOOR);
        m.put(L, 7, 25, MysteryMap.F_CHEST, 1, MysteryMap.SOLID);
        m.put(L, 10, 25, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.put(L, 9, 23, MysteryMap.F_TABLE, 0, MysteryMap.SOLID);
        m.put(L, 7, 23, MysteryMap.F_CURTAIN, 1, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(L, 7, 23)] = true;
        m.light(L, 9.5F, 23.0F, 2.5F, 6.0F, 0xFFC878);

        // ---------------- лавка
        house(m, 14, 21, 20, 27, MysteryMap.S_SHOP, "Лавка", 0x3A6A4A);
        m.doorAt(L, 17, 21);
        m.window(L, 16, 27);
        m.window(L, 19, 27);
        m.window(L, 20, 24);
        m.putRect(L, 15, 24, 17, 24, MysteryMap.F_COUNTER, 2, MysteryMap.SOLID);
        m.putRect(L, 15, 26, 19, 26, MysteryMap.F_SHELF, 2, MysteryMap.TALL);
        m.put(L, 19, 22, MysteryMap.F_CRATE, 0, MysteryMap.SOLID);
        m.put(L, 15, 22, MysteryMap.F_BOXES, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(L, 15, 22)] = true;
        m.light(L, 17.5F, 23.5F, 2.5F, 6.0F, 0xFFD890);

        // ---------------- лодочный сарай на пляже
        house(m, 33, 24, 39, 29, MysteryMap.S_BOATHOUSE, "Лодочный сарай", 0x6A4A3A);
        m.doorAt(L, 36, 24);
        m.window(L, 33, 26);
        m.window(L, 39, 26);
        m.putRect(L, 35, 26, 37, 27, MysteryMap.F_BOAT, 1, MysteryMap.SOLID);
        m.put(L, 34, 28, MysteryMap.F_NET, 2, MysteryMap.FLOOR);
        m.put(L, 38, 28, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.put(L, 34, 25, MysteryMap.F_BOXES, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(L, 34, 25)] = true;
        m.light(L, 36.5F, 26.5F, 2.5F, 6.0F, 0xFFC878);

        // ---------------- деревенская площадь, улица, лес
        for (int x = 8; x <= 31; x++) {
            for (int z = 18; z <= 19; z++) {
                pathCell(m, x, z);
            }
        }
        for (int z = 20; z <= 29; z++) {
            for (int x = 22; x <= 24; x++) {
                pathCell(m, x, z);
            }
        }
        for (int z = 16; z <= 17; z++) {
            for (int x = 25; x <= 26; x++) {
                pathCell(m, x, z);
            }
        }
        pathCell(m, 12, 18);
        pathCell(m, 13, 18);
        pathCell(m, 17, 20);
        pathCell(m, 19, 14);
        pathCell(m, 20, 14);
        for (int z = 14; z <= 17; z++) {
            pathCell(m, 20, z);
        }
        m.put(L, 22, 15, MysteryMap.F_WELL, 0, MysteryMap.SOLID);
        m.put(L, 26, 21, MysteryMap.F_STALL, 0, MysteryMap.SOLID);
        m.put(L, 27, 21, MysteryMap.F_STALL, 0, MysteryMap.SOLID);
        m.put(L, 14, 20, MysteryMap.F_BENCH, 0, MysteryMap.SOLID);
        m.put(L, 23, 16, MysteryMap.F_BENCH, 2, MysteryMap.SOLID);
        for (int[] q : new int[][]{{11, 20}, {21, 17}, {32, 19}, {21, 28}, {25, 30}, {39, 30}}) {
            if (walkableGround(m, q[0], q[1])) {
                m.put(L, q[0], q[1], MysteryMap.F_LAMPPOST, 0, MysteryMap.SOLID);
                m.light(L, q[0] + 0.5F, q[1] + 0.5F, 2.4F, 7.0F, 0xFFC870);
            }
        }
        // лес на севере: пальмы, деревья, кусты (в кустах можно спрятаться)
        int[][] trees = {{6, 6}, {9, 5}, {13, 6}, {17, 5}, {21, 6}, {5, 9}, {23, 4}, {19, 8}, {4, 14}, {24, 11}, {22, 13}, {5, 17}};
        for (int i = 0; i < trees.length; i++) {
            int[] q = trees[i];
            if (walkableGround(m, q[0], q[1])) {
                m.put(L, q[0], q[1], i % 3 == 0 ? MysteryMap.F_TREE : MysteryMap.F_PALM, 0, MysteryMap.TALL);
            }
        }
        for (int[] q : new int[][]{{8, 7}, {15, 7}, {11, 5}, {20, 4}, {23, 8}, {6, 12}}) {
            if (walkableGround(m, q[0], q[1])) {
                m.put(L, q[0], q[1], MysteryMap.F_BUSH, 0, MysteryMap.FLOOR);
                m.hide[MysteryMap.idx(L, q[0], q[1])] = true;
            }
        }
        // ---------------- пляж: зонтики, шезлонги, замок из песка, костёр, камни, пальмы
        m.put(L, 33, 20, MysteryMap.F_UMBRELLA, 0, MysteryMap.SOLID);
        m.put(L, 34, 21, MysteryMap.F_DECKCHAIR, 0, MysteryMap.SOLID);
        m.put(L, 41, 21, MysteryMap.F_UMBRELLA, 0, MysteryMap.SOLID);
        m.put(L, 40, 22, MysteryMap.F_DECKCHAIR, 0, MysteryMap.SOLID);
        m.put(L, 42, 22, MysteryMap.F_DECKCHAIR, 0, MysteryMap.SOLID);
        m.put(L, 27, 28, MysteryMap.F_CASTLE, 0, MysteryMap.SOLID);
        m.put(L, 41, 18, MysteryMap.F_CAMPFIRE, 0, MysteryMap.SOLID);
        m.light(L, 41.5F, 18.5F, 0.8F, 7.5F, 0xFF8A40);
        for (int[] q : new int[][]{{28, 18}, {43, 17}, {31, 29}, {40, 27}, {26, 25}, {44, 25}}) {
            if (walkableGround(m, q[0], q[1])) {
                m.put(L, q[0], q[1], MysteryMap.F_PALM, 0, MysteryMap.TALL);
            }
        }
        for (int[] q : new int[][]{{4, 22}, {5, 27}, {9, 29}, {43, 20}, {44, 22}, {30, 17}, {38, 17}, {17, 30}, {13, 29}}) {
            if (walkableGround(m, q[0], q[1])) {
                m.put(L, q[0], q[1], MysteryMap.F_ROCK, (q[0] + q[1]) & 3, MysteryMap.SOLID);
            }
        }
        // причал: тумбы, фонарь; у причала на воде — лодки
        m.put(L, 22, 33, MysteryMap.F_BOLLARD, 0, MysteryMap.SOLID);
        m.put(L, 24, 31, MysteryMap.F_BOLLARD, 0, MysteryMap.SOLID);
        m.put(L, 22, 30, MysteryMap.F_CRATE, 0, MysteryMap.SOLID);
        m.put(L, 24, 34, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        putWater(m, 19, 32, 21, 33, MysteryMap.F_BOAT, 1);
        putWater(m, 25, 33, 27, 34, MysteryMap.F_BOAT, 1);
        // утёс: парапет по краю, пушка, подзорная труба, скамья, кусты, цветы
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                int c = MysteryMap.idx(2, x, z);
                if (m.kind[c] != MysteryMap.GRASS || m.style[c] != MysteryMap.S_CLIFF) {
                    continue;
                }
                boolean edge = false;
                for (int d = 0; d < 8; d++) {
                    int nx = x + (d == 0 ? 1 : d == 1 ? -1 : d >= 4 ? (d & 1) * 2 - 1 : 0);
                    int nz = z + (d == 2 ? 1 : d == 3 ? -1 : d >= 4 ? (d < 6 ? 1 : -1) : 0);
                    if (!MysteryMap.inside(nx, nz) || !plateau(nx, nz)) {
                        // край над лестницей оставляем открытым (это вход на утёс)
                        boolean stairEdge = nx >= 25 && nx <= 26 && nz >= 10 && nz <= 15;
                        edge |= !stairEdge;
                    }
                }
                boolean landing = z == 9 && x >= 25 && x <= 26;
                if (edge && !landing) {
                    m.put(2, x, z, MysteryMap.F_PARAPET, 0, MysteryMap.SOLID);
                }
            }
        }
        m.put(2, 29, 8, MysteryMap.F_CANNON, 3, MysteryMap.SOLID);
        m.put(2, 41, 13, MysteryMap.F_TELESCOPE, 0, MysteryMap.SOLID);
        m.put(2, 30, 13, MysteryMap.F_BENCH, 0, MysteryMap.SOLID);
        m.put(2, 28, 5, MysteryMap.F_BUSH, 0, MysteryMap.SOLID);
        m.put(2, 41, 7, MysteryMap.F_BUSH, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(2, 41, 7)] = true;
        m.put(2, 30, 10, MysteryMap.F_BUSH, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(2, 30, 10)] = true;
        m.light(2, 30.0F, 6.5F, 2.2F, 5.0F, 0xFFC870);
        // огонь маяка подсвечивает утёс
        m.light(2, 36.0F, 9.0F, 5.0F, 14.0F, 0xFFE6A8);
        // лестница на утёс из деревни (каменная, вдоль скалы)
        m.stair(1, 25, 26, 15, -1, 6);

        // ---------------- пещера контрабандистов (уровень 0)
        L = 0;
        m.set(L, 10, 11, 35, 30, MysteryMap.WALL);
        for (int z = 11; z <= 30; z++) {
            for (int x = 10; x <= 35; x++) {
                m.wallMat[MysteryMap.idx(L, x, z)] = MysteryMap.M_ROCK;
            }
        }
        int caveRoom = m.rooms.size();
        int lakeRoom = caveRoom + 1;
        int treasureRoom = caveRoom + 2;
        addRoom(m, L, 11, 12, 34, 29, MysteryMap.S_CAVE, "Пещера контрабандистов");
        addRoom(m, L, 25, 24, 34, 29, MysteryMap.S_CAVE, "Подземное озеро");
        addRoom(m, L, 11, 22, 17, 29, MysteryMap.S_CAVE, "Сокровищница");
        float[][] blobs = {{18.5F, 17.5F, 5.0F}, {26.5F, 19.0F, 4.2F}, {29.5F, 25.0F, 4.6F}, {14.5F, 25.5F, 3.4F}, {22.5F, 21.5F, 3.0F},
                {31.0F, 15.5F, 3.0F}, {18.0F, 23.5F, 2.4F}};
        for (int z = 12; z <= 29; z++) {
            for (int x = 11; x <= 34; x++) {
                boolean open = false;
                for (float[] b : blobs) {
                    float dx = x + 0.5F - b[0];
                    float dz = z + 0.5F - b[1];
                    open |= dx * dx + dz * dz < b[2] * b[2];
                }
                if (!open) {
                    continue;
                }
                int c = MysteryMap.idx(L, x, z);
                m.kind[c] = MysteryMap.FLOOR;
                m.style[c] = (byte) MysteryMap.S_CAVE;
                boolean lake = (x + 0.5F - 30.0F) * (x + 0.5F - 30.0F) / 9.0F + (z + 0.5F - 26.5F) * (z + 0.5F - 26.5F) / 4.0F < 1.0F;
                if (lake) {
                    m.kind[c] = MysteryMap.WATER;
                }
                m.room[c] = (short) (lake || x >= 25 && z >= 24 ? lakeRoom : x <= 17 && z >= 22 ? treasureRoom : caveRoom);
            }
        }
        // тоннель к лестнице на пляж
        for (int z = 17; z <= 19; z++) {
            for (int x = 29; x <= 30; x++) {
                int c = MysteryMap.idx(L, x, z);
                m.kind[c] = MysteryMap.FLOOR;
                m.style[c] = (byte) MysteryMap.S_CAVE;
                m.room[c] = (short) caveRoom;
            }
        }
        m.stair(L, 29, 30, 20, 1, 6);
        // сталагмиты, сундуки, бочки, ящики, факелы, лодка на подземном озере
        for (int[] q : new int[][]{{16, 15}, {22, 18}, {25, 21}, {20, 20}, {13, 24}, {32, 22}, {28, 16}}) {
            if (m.kind[MysteryMap.idx(L, q[0], q[1])] == MysteryMap.FLOOR) {
                m.put(L, q[0], q[1], MysteryMap.F_STALAG, q[0] & 3, MysteryMap.TALL);
            }
        }
        m.put(L, 13, 26, MysteryMap.F_CHEST, 1, MysteryMap.SOLID);
        m.put(L, 15, 27, MysteryMap.F_CHEST, 2, MysteryMap.SOLID);
        m.put(L, 14, 23, MysteryMap.F_BOXES, 0, MysteryMap.FLOOR);
        m.hide[MysteryMap.idx(L, 14, 23)] = true;
        m.putRect(L, 21, 14, 22, 14, MysteryMap.F_BARREL, 0, MysteryMap.TALL);
        m.put(L, 24, 17, MysteryMap.F_CRATE, 0, MysteryMap.SOLID);
        m.put(L, 27, 22, MysteryMap.F_CRATE, 0, MysteryMap.SOLID);
        putWaterAt(m, L, 29, 26, 31, 26, MysteryMap.F_BOAT, 1);
        for (float[] t : new float[][]{{18.5F, 14.0F}, {25.0F, 18.0F}, {14.5F, 24.5F}, {26.5F, 24.0F}, {30.0F, 16.0F}, {21.0F, 22.5F}}) {
            int tx = (int) t[0];
            int tz = (int) t[1];
            if (m.kind[MysteryMap.idx(L, tx, tz)] == MysteryMap.FLOOR && m.furn[MysteryMap.idx(L, tx, tz)] == MysteryMap.F_NONE) {
                m.put(L, tx, tz, MysteryMap.F_TORCH, 0, MysteryMap.SOLID);
            }
            m.light(L, tx + 0.5F, tz + 0.5F, 1.6F, 6.0F, 0xFF9A40);
        }
        // колодец внизу (выход наверх)
        m.put(L, 18, 16, MysteryMap.F_WELL, 0, MysteryMap.SOLID);

        // ---------------- тайные ходы (E рядом)
        // колодец на площади ↔ пещера
        m.secretPair(1, 22, 15, 0, 18, 17, 0.0F);
        m.secretPair(0, 18, 16, 1, 22, 16, 0.0F);
        // бочка в подвале маяка ↔ ящик в пещере
        m.secretPair(1, 38, 8, 0, 31, 16, (float) Math.PI);
        m.secretPair(0, 27, 22, 1, 37, 9, (float) Math.PI);
        // шкаф в таверне ↔ куст на утёсе
        m.secretPair(2, 11, 10, 2, 28, 6, 0.0F);
        m.secretPair(2, 28, 5, 2, 10, 11, (float) Math.PI);
        // сундук рыбака ↔ сокровищница
        m.secretPair(1, 7, 25, 0, 15, 25, 0.0F);
        m.secretPair(0, 13, 26, 1, 8, 25, (float) Math.PI * 0.5F);

        m.carveStairs();
        sealPockets(m);
        // пол в дверных проёмах — как в комнате за дверью
        for (int c = 0; c < m.kind.length; c++) {
            if (!m.door[c]) {
                continue;
            }
            int l = MysteryMap.lvlOf(c);
            for (int d = 0; d < 4; d++) {
                int nx = MysteryMap.xOf(c) + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int nz = MysteryMap.zOf(c) + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (MysteryMap.inside(nx, nz)) {
                    int n = MysteryMap.idx(l, nx, nz);
                    if (!m.outdoor[n] && m.kind[n] != MysteryMap.WALL && m.kind[n] != MysteryMap.WINDOW && m.style[n] >= MysteryMap.S_TAVERN) {
                        m.style[c] = m.style[n];
                        m.outdoor[c] = false;
                    }
                }
            }
        }
        zones(m);
        // старт: площадь и улица
        float[][] sp = {{15.5F, 18.5F}, {18.5F, 18.5F}, {21.5F, 18.5F}, {24.5F, 18.5F}, {27.5F, 18.5F}, {16.5F, 19.5F}, {23.5F, 22.5F}, {29.5F, 19.5F}};
        for (float[] s : sp) {
            m.spawns.add(new float[]{1, s[0], s[1]});
        }
    }

    /** Закоулки, куда не дойти (за лестницей, за озером), — в скалу: ни монеток, ни ботов в тупиках. */
    private static void sealPockets(MysteryMap m) {
        float[] s = {1, 18.5F, 18.5F};
        int from = MysteryMap.idx(1, (int) s[1], (int) s[2]);
        m.path(from, c -> false, true);
        for (int c = 0; c < m.kind.length; c++) {
            int l = MysteryMap.lvlOf(c);
            if (m.walkable(l, MysteryMap.xOf(c), MysteryMap.zOf(c)) && m.lastDist(c) < 0 && m.kind[c] != MysteryMap.STAIR) {
                m.kind[c] = MysteryMap.WALL;
                m.furn[c] = MysteryMap.F_NONE;
                m.hide[c] = false;
                m.door[c] = false;
                if (m.outdoor[c] || l == 0) {
                    m.wallMat[c] = MysteryMap.M_ROCK;
                }
            }
        }
    }

    /** Одноэтажный дом: стены (доски снаружи), комната, крыша. */
    private static void house(MysteryMap m, int x0, int z0, int x1, int z1, int st, String name, int roof) {
        m.set(1, x0, z0, x1, z1, MysteryMap.WALL);
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                int c = MysteryMap.idx(1, x, z);
                m.outdoor[c] = false;
                m.wallMat[c] = MysteryMap.M_WOOD;
                m.tide[c] = false;
            }
        }
        m.styleRect(1, x0 + 1, z0 + 1, x1 - 1, z1 - 1, st, name);
        inside(m, 1, x0 + 1, z0 + 1, x1 - 1, z1 - 1);
        m.buildings.add(new int[]{x0, z0, x1, z1, 1, roof});
    }

    /** Комната из styleRect: номер комнаты на её клетках (у острова зоны размечаются здесь, а не в rooms()). */
    private static void inside(MysteryMap m, int l, int x0, int z0, int x1, int z1) {
        int r = m.rooms.size() - 1;
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                int c = MysteryMap.idx(l, x, z);
                m.room[c] = (short) r;
                m.outdoor[c] = false;
                m.tide[c] = false;
            }
        }
    }

    /** Зона без смены клеток (пещера, пляж, деревня). */
    private static void addRoom(MysteryMap m, int l, int x0, int z0, int x1, int z1, int st, String name) {
        MysteryMap.Room r = new MysteryMap.Room();
        r.lvl = l;
        r.x0 = x0;
        r.z0 = z0;
        r.x1 = x1;
        r.z1 = z1;
        r.style = st;
        r.name = name;
        m.rooms.add(r);
    }

    /** Открытые зоны: деревня, лес, пляж, причал, утёс. Остальное открытое — «Остров». */
    private static void zones(MysteryMap m) {
        int village = m.rooms.size();
        m.zoneFrom = village;
        addRoom(m, 1, 4, 16, 24, 33, MysteryMap.S_MEADOW, "Деревня");
        int forest = village + 1;
        addRoom(m, 1, 3, 2, 26, 15, MysteryMap.S_MEADOW, "Лес");
        int beach = village + 2;
        addRoom(m, 1, 25, 16, 46, 34, MysteryMap.S_SAND, "Пляж");
        int pier = village + 3;
        addRoom(m, 1, 22, 27, 24, 35, MysteryMap.S_PIER, "Причал");
        int cliff = village + 4;
        addRoom(m, 2, 25, 2, 44, 15, MysteryMap.S_CLIFF, "Утёс");
        for (int c = 0; c < m.kind.length; c++) {
            if (!m.outdoor[c] || m.room[c] >= 0) {
                continue;
            }
            byte k = m.kind[c];
            if (k != MysteryMap.GRASS && k != MysteryMap.FLOOR && k != MysteryMap.STAIR && k != MysteryMap.SOLID && k != MysteryMap.TALL
                    && k != MysteryMap.FENCE) {
                continue;
            }
            int l = MysteryMap.lvlOf(c);
            int x = MysteryMap.xOf(c);
            int z = MysteryMap.zOf(c);
            int st = m.style[c];
            if (l == 2) {
                m.room[c] = (short) cliff;
            } else if (st == MysteryMap.S_PIER) {
                m.room[c] = (short) pier;
            } else if (x >= 25 && z >= 16 || st == MysteryMap.S_SAND && z >= 20) {
                m.room[c] = (short) beach;
            } else if (z <= 15) {
                m.room[c] = (short) forest;
            } else {
                m.room[c] = (short) village;
            }
        }
    }

    private static void pathCell(MysteryMap m, int x, int z) {
        int c = MysteryMap.idx(1, x, z);
        if (m.kind[c] == MysteryMap.GRASS && m.outdoor[c]) {
            m.path[c] = true;
            m.tide[c] = false;
        }
    }

    private static boolean walkableGround(MysteryMap m, int x, int z) {
        if (!MysteryMap.inside(x, z)) {
            return false;
        }
        int c = MysteryMap.idx(1, x, z);
        return m.kind[c] == MysteryMap.GRASS && m.outdoor[c] && m.furn[c] == MysteryMap.F_NONE && !m.path[c];
    }

    /** Предмет на воде (лодка): клетки остаются водой. */
    private static void putWater(MysteryMap m, int x0, int z0, int x1, int z1, int f, int r) {
        putWaterAt(m, 1, x0, z0, x1, z1, f, r);
    }

    private static void putWaterAt(MysteryMap m, int l, int x0, int z0, int x1, int z1, int f, int r) {
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                int c = MysteryMap.idx(l, x, z);
                if (m.kind[c] == MysteryMap.WATER) {
                    m.furn[c] = (byte) f;
                    m.rot[c] = (byte) r;
                }
            }
        }
    }

    /** Расстояние до воды (в клетках, по квадрату), не дальше max+1. */
    private static int waterDist(MysteryMap m, int x, int z, int max) {
        for (int r = 1; r <= max; r++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    int nx = x + dx;
                    int nz = z + dz;
                    if (!MysteryMap.inside(nx, nz) || m.kind[MysteryMap.idx(1, nx, nz)] == MysteryMap.WATER) {
                        return r;
                    }
                }
            }
        }
        return max + 1;
    }
}
