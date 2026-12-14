package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

/**
 * «Оазис» — пустынный город в духе классической карты: точки A и B, мид, лонг, катвок/шорт, тоннели B,
 * нижний тоннель, двери B, респауны. Север (малые Z) — сторона CT, юг — сторона T.
 */
public final class DustMap {
    private DustMap() {}

    public static final int W = 112, D = 120;

    public static MapData build() {
        MapData d = new MapData("oasis", "Оазис", "Oasis");
        MapBuilder b = new MapBuilder(d, W, D, 20261214L);
        Props p = new Props(b);
        Material S = Material.SAND, PV = Material.PAVING, TL = Material.TILE, BL = Material.BLOCK;

        // ------------------------------------------------------------------ проходимые области
        b.region(40, 100, 78, 117, 1.0f, S);            // респаун T
        b.ramp(52, 96, 60, 100, 0f, 1.0f, 2, 1, PV, true);   // спуск на верхний мид
        b.region(44, 86, 66, 96, 0f, S);                // верхний мид
        b.region(52, 40, 60, 86, 0f, PV);               // мид
        b.region(48, 28, 64, 40, 0f, PV);               // CT мид
        b.region(36, 22, 50, 30, 0f, TL);               // двери B
        b.region(58, 22, 66, 28, 0f, PV);               // CT связка
        b.region(56, 6, 76, 22, 0f, PV);                // респаун CT
        b.ramp(76, 10, 82, 20, 0f, 1.0f, 0, 1, S, false);    // CT -> A
        b.region(82, 6, 108, 36, 1.0f, PV);             // точка A
        b.ramp(60, 58, 66, 64, 0f, 2.2f, 0, 1, BL, true);    // лестница мид -> катвок
        b.region(66, 32, 72, 64, 2.2f, TL);             // катвок
        b.ramp(72, 32, 82, 38, 1.0f, 2.2f, 0, -1, BL, true); // шорт: спуск на A
        b.region(78, 102, 96, 116, 1.0f, S);            // выход на лонг
        b.ramp(88, 90, 96, 102, 0f, 1.0f, 2, 1, S, false);   // двери лонга
        b.region(90, 44, 104, 90, 0f, S);               // лонг
        b.ramp(92, 36, 102, 44, 0f, 1.0f, 2, -1, PV, false); // рампа A
        b.ramp(34, 102, 40, 110, 0f, 1.0f, 0, 1, PV, true);  // спуск к тоннелям
        b.region(12, 96, 34, 114, 0f, S);               // вход в тоннели
        b.region(18, 78, 26, 96, 0f, TL);               // тоннель 1
        b.region(10, 64, 26, 78, 0f, TL);               // развилка тоннелей
        b.region(26, 68, 52, 73, 0f, TL);               // нижний тоннель к миду
        b.region(14, 48, 20, 64, 0f, TL);               // выход из тоннелей на B
        b.region(4, 8, 36, 48, 0f, PV);                 // точка B
        b.region(4, 8, 14, 20, 1.0f, BL);               // задняя плита B
        b.ramp(14, 10, 17, 16, 0f, 1.0f, 0, -1, BL, true);   // ступени на плиту

        // башни-ориентиры
        b.tower(40, 44, 48, 52, 15f);    // западнее мида
        b.tower(74, 66, 82, 74, 13f);    // за катвоком
        b.tower(30, 4, 36, 10, 12.5f);   // над B
        b.tower(100, 92, 108, 100, 13.5f); // у дверей лонга

        b.build();

        // ------------------------------------------------------------------ потолки тоннелей
        p.ceiling(18, 80, 26, 96, 3.4f, true);
        p.ceiling(10, 64, 26, 78, 3.6f, false);
        p.ceiling(28, 68, 50, 73, 3.2f, false);
        p.ceiling(14, 52, 20, 64, 3.2f, true);
        for (float z = 83; z < 96; z += 6) p.hangLamp(22, 3.4f, z);
        p.hangLamp(14, 3.6f, 68);
        p.hangLamp(21, 3.6f, 74);
        for (float x = 31; x < 50; x += 6.5f) p.hangLamp(x, 3.2f, 70.5f);
        p.hangLamp(17, 3.2f, 57);

        // ------------------------------------------------------------------ арки и двери
        int arch = 0xD9BE95;
        p.archX(53.4f, 58.6f, 85.5f, 0f, 2.6f, arch);       // вход в мид сверху
        p.archX(90.6f, 93.4f, 97f, 0.6f, 2.5f, arch);       // двери лонга (проход у левой створки)
        b.solid(88f, 0.4f, 96.6f, 90f, 4.5f, 97.4f, arch, BL);
        b.solid(93.4f, 0.6f, 96.6f, 96f, 4.5f, 97.4f, arch, BL);
        p.doorLeaf(93.4f, 0.65f, 97.4f, 1.9f, 2.7f, -1.25f, 0x7A5233);
        p.archX(14.7f, 19.3f, 48.5f, 0f, 2.4f, arch);       // выход из тоннелей на B
        p.archZ(23.2f, 28.8f, 36.4f, 0f, 2.4f, arch);       // B со стороны дверей
        p.archZ(32.6f, 37.4f, 80.5f, 1.0f, 2.3f, arch);     // A со стороны шорта
        p.archZ(11f, 19f, 79.2f, 0f, 2.8f, arch);           // CT -> A
        // двери B (двойные)
        b.solid(41.6f, 0f, 22f, 42.4f, 3.8f, 23.6f, arch, BL);
        b.solid(41.6f, 0f, 28.4f, 42.4f, 3.8f, 30f, arch, BL);
        b.solid(41.6f, 2.9f, 23.6f, 42.4f, 3.8f, 28.4f, arch, BL);
        p.doorLeaf(42.4f, 0f, 23.6f, 1.4f, 2.8f, 1.2f, 0x5D7D8C);
        p.doorLeaf(42.4f, 0f, 28.4f, 1.4f, 2.8f, -1.2f, 0x5D7D8C);
        // двери мида
        b.solid(52f, 0f, 43.6f, 54.4f, 3.6f, 44.4f, arch, BL);
        b.solid(57.6f, 0f, 43.6f, 60f, 3.6f, 44.4f, arch, BL);
        p.doorLeaf(57.6f, 0f, 44.4f, 1.5f, 2.9f, 3.14159f - 0.25f, 0x7A5233);
        b.solid(52f, 3.6f, 43.6f, 60f, 4.4f, 44.4f, arch, BL);

        // ------------------------------------------------------------------ респаун T
        p.well(59f, 1f, 109f);
        p.stall(46f, 1f, 115f, 3.14159f, 0xD9584A);
        p.stall(52f, 1f, 115.2f, 3.14159f, 0x3F7CAC);
        p.stall(66f, 1f, 115f, 3.14159f, 0xE8A93B);
        p.stall(72f, 1f, 115.2f, 3.14159f, 0x4E9A6B);
        p.palm(42f, 1f, 102f, 6.2f);
        p.palm(76f, 1f, 102.5f, 5.8f);
        p.palm(43f, 1f, 112f, 5.4f);
        p.crateStack(42.4f, 1f, 105.6f, 1.2f, 2);
        p.crate(42.5f, 1f, 107.0f, 1.1f, 1.1f);
        p.crateStack(70f, 1f, 104.5f, 1.2f, 1);
        p.barrel(73.5f, 1f, 107f, 0x4E7FA5);
        p.barrel(74.2f, 1f, 107.8f, 0xB5523E);
        p.cart(64f, 1f, 104f, 0.3f);
        p.rug(55f, 105f, 58f, 107.5f, 1f, 0xB0463E, 0xE8B85C);
        p.bunting(41f, 101f, 77f, 116f, 5.5f);
        p.bunting(41f, 116f, 77f, 101f, 5.8f);
        p.lampPost(51f, 1f, 101.5f);
        p.lampPost(68f, 1f, 101.5f);
        for (int i = 0; i < 6; i++) p.grass(41f + i * 6.7f, 1f, 116.4f);

        // ------------------------------------------------------------------ верхний мид и мид
        p.crateStack(46f, 0f, 88f, 1.3f, 2);
        p.crate(47.4f, 0f, 88.2f, 1.1f, 1.1f);
        p.crate(63.8f, 0f, 93.5f, 1.3f, 1.3f);
        p.barrel(65f, 0f, 87f, 0x6E9C5A);
        p.palm(45f, 0f, 94.5f, 5.5f);
        p.lampPost(62f, 0f, 88.5f);
        p.bunting(52f, 86f, 60f, 86f, 4.4f);
        p.crate(54.2f, 0f, 75f, 1.6f, 1.5f);          // «иксбокс»
        p.crate(55.6f, 0f, 76.3f, 0.9f, 0.9f);
        p.barrel(59.2f, 0f, 55f, 0x4E7FA5);
        p.crate(52.7f, 0f, 47.5f, 1.2f, 1.2f);
        p.lampPost(59.3f, 0f, 70f);
        p.rock(52.3f, 0f, 60f, 0.5f);
        p.grass(52.4f, 0f, 63f);
        p.grass(59.6f, 0f, 49f);
        p.bush(59.3f, 0f, 81f, 0.8f);

        // ------------------------------------------------------------------ CT мид, двери B, респаун CT
        p.crateStack(49.3f, 0f, 38.5f, 1.3f, 2);
        p.crate(62.6f, 0f, 30f, 1.3f, 1.3f);
        p.sandbags(50f, 31f, 53.5f, 31f, 0f, 3);
        p.lampPost(57f, 0f, 29f);
        p.barrel(37f, 0f, 29f, 0xB5523E);
        p.crate(46.8f, 0f, 23.2f, 1.1f, 1.1f);
        p.palm(59f, 0f, 8.5f, 6f);
        p.palm(74f, 0f, 20f, 5.6f);
        p.crateStack(63f, 0f, 18.5f, 1.3f, 2);
        p.crate(71.5f, 0f, 8f, 1.2f, 1.2f);
        p.well(67f, 0f, 13.5f);
        p.lampPost(58f, 0f, 20.5f);
        p.lampPost(74.5f, 0f, 7.5f);
        p.bunting(57f, 7f, 75f, 21f, 5.2f);
        p.pot(56.6f, 0f, 21.3f);
        p.pot(75.3f, 0f, 14.5f);

        // ------------------------------------------------------------------ точка A
        p.crateStack(94.5f, 1f, 18.5f, 1.4f, 2);      // центральные ящики
        p.crate(96f, 1f, 18.6f, 1.4f, 1.4f);
        p.crate(94.6f, 1f, 20f, 1.2f, 1.2f);
        p.car(103f, 1f, 29f, 1.57f, 0x6FA8C9);
        p.crateStack(106.5f, 1f, 7.5f, 1.3f, 2);      // «гусь»
        p.crate(105.2f, 1f, 7.5f, 1.2f, 1.2f);
        p.lowWall(84f, 25f, 88f, 25.6f, 1f, 1.05f, 0xD7BC93);
        p.sandbags(99f, 33.5f, 102.5f, 33.5f, 1f, 3);
        p.barrel(85f, 1f, 8f, 0x4E7FA5);
        p.barrel(85.8f, 1f, 7.4f, 0x4E7FA5);
        p.crate(88f, 1f, 14f, 1.1f, 1.1f);
        p.palm(107f, 1f, 34.5f, 5.8f);
        p.palm(83.5f, 1f, 7f, 5.2f);
        p.lampPost(100f, 1f, 8f);
        p.lampPost(88f, 1f, 33f);
        p.siteLetter('A', 98f, 2.2f, 6.02f, 0f, 0xD0423A);
        p.rug(90f, 9f, 93f, 12f, 1f, 0x3F7CAC, 0xE8B85C);
        p.pot(107.3f, 1f, 16f);
        p.pot(107.3f, 1f, 22f);

        // катвок и шорт
        p.crate(70.8f, 2.2f, 40f, 1.1f, 1.1f);
        p.crate(67.2f, 2.2f, 52f, 1.0f, 1.0f);
        p.barrel(71.3f, 2.2f, 61.5f, 0xB5523E);
        p.pot(66.4f, 2.2f, 35f);

        // ------------------------------------------------------------------ лонг
        b.solid(99.2f, 0f, 60f, 101.8f, 2.6f, 66.5f, 0x3F7CAC, Material.METAL);  // синий контейнер
        b.solid(99.1f, 2.6f, 59.9f, 101.9f, 2.7f, 66.6f, 0x356A93, Material.METAL);
        b.mesh.identity();
        for (float zz = 60.3f; zz < 66.4f; zz += 0.55f) {
            Shapes.box(b.mesh, 99.12f, 0.1f, zz, 99.2f, 2.5f, zz + 0.2f, 0x356A93, Material.METAL);
            Shapes.box(b.mesh, 101.8f, 0.1f, zz, 101.88f, 2.5f, zz + 0.2f, 0x356A93, Material.METAL);
        }
        p.crateStack(92f, 0f, 52f, 1.3f, 2);
        p.crate(93.3f, 0f, 52.1f, 1.1f, 1.1f);
        p.crateStack(102.6f, 0f, 80f, 1.2f, 1);
        p.barrel(91f, 0f, 76f, 0x6E9C5A);
        p.barrel(91.7f, 0f, 76.7f, 0x6E9C5A);
        p.sandbags(95f, 47f, 99f, 47f, 0f, 2);
        p.palm(103f, 0f, 88f, 6f);
        p.lampPost(90.5f, 0f, 66f);
        p.lampPost(103.5f, 0f, 48f);
        p.rock(103.5f, 0f, 70f, 0.6f);
        p.rock(90.4f, 0f, 85f, 0.45f);
        for (int i = 0; i < 7; i++) p.grass(90.4f + (i % 2) * 13.2f, 0f, 50f + i * 6f);
        p.bunting(88f, 101f, 96f, 101f, 4.6f);

        // выход на лонг
        p.crateStack(81f, 1f, 105f, 1.3f, 2);
        p.cart(88f, 1f, 112f, -0.4f);
        p.palm(94.5f, 1f, 114.5f, 6f);
        p.barrel(84f, 1f, 114.8f, 0x4E7FA5);
        p.lampPost(93f, 1f, 104f);

        // ------------------------------------------------------------------ тоннели и вход
        p.crateStack(14f, 0f, 99f, 1.3f, 2);
        p.crate(31.5f, 0f, 111.5f, 1.3f, 1.3f);
        p.cart(24f, 0f, 108f, 0.2f);
        p.palm(13.5f, 0f, 112.5f, 5.6f);
        p.palm(32.5f, 0f, 97.5f, 5.2f);
        p.lampPost(28f, 0f, 99f);
        p.barrel(24.8f, 0f, 92f, 0x6E9C5A);
        p.crate(19f, 0f, 82f, 1.1f, 1.1f);
        p.crateStack(11.2f, 0f, 76.5f, 1.2f, 2);
        p.barrel(25f, 0f, 65f, 0xB5523E);
        p.crate(28.5f, 0f, 71.8f, 1.0f, 1.0f);
        p.crate(49f, 0f, 69f, 1.0f, 1.0f);

        // ------------------------------------------------------------------ точка B
        p.crateStack(20.5f, 0f, 28.5f, 1.4f, 2);
        p.crate(22f, 0f, 28.5f, 1.3f, 1.3f);
        p.crate(20.5f, 0f, 30f, 1.2f, 1.2f);
        p.car(28.5f, 0f, 40f, 0.25f, 0xE0A64A);
        p.sandbags(8f, 30f, 8f, 36f, 0f, 3);
        p.crateStack(32.8f, 0f, 12f, 1.3f, 2);
        p.crate(6f, 1f, 9.5f, 1.2f, 1.2f);
        p.barrel(12.8f, 1f, 18.8f, 0x4E7FA5);
        p.lowWall(24f, 18f, 24.6f, 22f, 0f, 1.05f, 0xD7BC93);
        p.palm(34.5f, 0f, 46f, 6f);
        p.palm(5.5f, 0f, 46f, 5.5f);
        p.lampPost(26f, 0f, 9.5f);
        p.lampPost(8f, 0f, 42f);
        p.siteLetter('B', 25f, 1.5f, 8.02f, 0f, 0xD0423A);
        p.rug(9f, 24f, 12f, 27.5f, 0f, 0x9C5BA6, 0xF0D27A);
        p.bush(35f, 0f, 30.5f, 0.9f);
        p.grass(5f, 0f, 28f);
        p.grass(5f, 0f, 36f);
        p.pot(4.8f, 1f, 15f);

        // ------------------------------------------------------------------ зоны
        zone(d, "tspawn", "Респаун T", "T Spawn", 40, 100, 78, 117);
        zone(d, "outlong", "Выход на лонг", "Outside Long", 78, 100, 96, 117);
        zone(d, "longdoors", "Двери лонга", "Long Doors", 88, 88, 96, 102);
        zone(d, "long", "Лонг", "Long A", 90, 44, 104, 90);
        zone(d, "aramp", "Рампа A", "A Ramp", 92, 36, 102, 44);
        zone(d, "asite", "Точка A", "A Site", 82, 6, 108, 36);
        zone(d, "ctramp", "Проход CT", "CT Ramp", 76, 8, 82, 22);
        zone(d, "short", "Шорт", "Short A", 72, 30, 82, 38);
        zone(d, "cat", "Катвок", "Catwalk", 60, 32, 72, 64);
        zone(d, "mid", "Мид", "Mid", 52, 40, 60, 86);
        zone(d, "topmid", "Верхний мид", "Top Mid", 44, 86, 66, 100);
        zone(d, "ctmid", "CT мид", "CT Mid", 48, 22, 66, 40);
        zone(d, "ctspawn", "Респаун CT", "CT Spawn", 56, 4, 76, 22);
        zone(d, "bdoors", "Двери B", "B Doors", 36, 22, 48, 30);
        zone(d, "bsite", "Точка B", "B Site", 4, 8, 36, 48);
        zone(d, "bplat", "Плита B", "B Platform", 4, 8, 17, 20);
        zone(d, "tunexit", "Выход из тоннелей", "Tunnel Exit", 14, 48, 20, 64);
        zone(d, "tunnels", "Тоннели", "B Tunnels", 10, 64, 26, 96);
        zone(d, "lower", "Нижний тоннель", "Lower Tunnel", 26, 66, 52, 75);
        zone(d, "outtun", "Вход в тоннели", "Outside Tunnels", 12, 96, 40, 114);
        for (int i = 0; i < d.zones.size(); i++) d.zones.get(i).index = i;

        // ------------------------------------------------------------------ точки
        d.siteA = new MapData.Site('A', 85, 9, 105, 31, 1f);
        d.siteA.plants.add(new float[]{92.5f, 21f});
        d.siteA.plants.add(new float[]{97.5f, 16.5f});
        d.siteA.plants.add(new float[]{104.5f, 10f});
        d.siteA.holds.add(new float[]{97f, 12f, 97f, 40f});    // смотрит на рампу
        d.siteA.holds.add(new float[]{105f, 21f, 96f, 40f});   // за машиной на рампу
        d.siteA.holds.add(new float[]{88f, 20f, 78f, 35f});    // на шорт
        d.siteA.holds.add(new float[]{80f, 15f, 84f, 30f});    // из прохода CT
        d.siteA.entries.add("aramp");
        d.siteA.entries.add("short");
        d.siteB = new MapData.Site('B', 7, 12, 31, 42, 0f);
        d.siteB.plants.add(new float[]{19f, 26.5f});
        d.siteB.plants.add(new float[]{10.5f, 33f});
        d.siteB.plants.add(new float[]{28f, 15f});
        d.siteB.holds.add(new float[]{9f, 12f, 17f, 50f});     // с плиты на выход тоннелей
        d.siteB.holds.add(new float[]{30f, 15f, 17f, 48f});
        d.siteB.holds.add(new float[]{26f, 37f, 17f, 52f});    // у машины
        d.siteB.holds.add(new float[]{39f, 26f, 22f, 26f});    // из дверей B
        d.siteB.entries.add("tunexit");
        d.siteB.entries.add("bdoors");
        for (int i = 0; i < 5; i++) {
            d.spawnsT.add(new float[]{48f + i * 5.5f, 1f, 106.5f, 3.14159f * 0f});
            d.spawnsT.add(new float[]{50.5f + i * 5.5f, 1f, 111.5f, 0f});
            d.spawnsCT.add(new float[]{60f + i * 3f, 0f, 10.5f, 3.14159f});
            d.spawnsCT.add(new float[]{61.5f + i * 3f, 0f, 17f, 3.14159f});
        }
        float[][] any = {{56, 0, 60}, {56, 0, 80}, {47, 0, 91}, {63, 0, 90}, {56, 0, 34}, {44, 0, 26}, {62, 0, 25}, {66, 0, 12},
                {79, 0.5f, 15}, {92, 1, 28}, {101, 1, 13}, {97, 0, 50}, {96, 0, 72}, {92, 0.6f, 95}, {86, 1, 108}, {60, 1, 113},
                {45, 1, 103}, {24, 0, 104}, {22, 0, 88}, {17, 0, 70}, {38, 0, 70.5f}, {17, 0, 56}, {12, 0, 40}, {28, 0, 22},
                {10, 1, 14}, {69, 2.2f, 48}, {69, 2.2f, 36}};
        for (float[] a : any) d.spawnsAny.add(new float[]{a[0], a[1], a[2], 0});

        // сетка проходимости для навигации
        d.gw = W;
        d.gd = D;
        d.floor = b.floor.clone();
        Backdrop.build(d, b.rng);
        Baker.bake(d, b.mesh);
        return d;
    }

    private static void zone(MapData d, String key, String ru, String en, float x0, float z0, float x1, float z1) {
        d.zones.add(new MapData.Zone(key, ru, en, x0, z0, x1, z1));
    }
}
