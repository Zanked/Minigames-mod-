package com.example.miniconsole.diner;

import java.util.Random;

/**
 * Все текстуры BUNNY'S DINER рисуются кодом при первом запуске (несколько миллисекунд): в архиве мода нет ни одной картинки игры.
 * Размеры крошечные (8–64 пикселя), как у игр PS1. Здесь же пиксельный шрифт 5x7 для вывесок и заголовка (только латиница:
 * весь русский текст интерфейса рисуется шрифтом Minecraft, поэтому кириллица не ломается).
 */
final class Textures {
    private Textures() {
    }

    // ---- пол, стены, потолок
    static final Tex FLOOR = new Tex(32, 32);
    static final Tex KFLOOR = new Tex(32, 32);
    static final Tex WALL = new Tex(32, 32);
    static final Tex WAINS = new Tex(32, 32);
    static final Tex BAND = new Tex(32, 8);
    static final Tex CEIL = new Tex(32, 32);
    static final Tex BRICK = new Tex(32, 32);
    static final Tex CONCRETE = new Tex(32, 32);
    // ---- мебель и техника
    static final Tex METAL = new Tex(32, 32);
    static final Tex GRATE = new Tex(32, 32);
    static final Tex FORMICA = new Tex(32, 32);
    static final Tex CFRONT = new Tex(32, 32);
    static final Tex VINYL = new Tex(32, 32);
    static final Tex TABLE = new Tex(32, 32);
    static final Tex WHITE = new Tex(8, 8);
    static final Tex SODA = new Tex(32, 32);
    static final Tex FRIDGE = new Tex(32, 32);
    static final Tex CARDBOARD = new Tex(32, 32);
    static final Tex WOOD = new Tex(32, 32);
    static final Tex FUSE = new Tex(16, 16);
    static final Tex PAPER = new Tex(16, 16);
    static final Tex RULES = new Tex(16, 16);
    static final Tex CLOCK = new Tex(32, 32);
    // ---- вывески и картинки
    static final Tex NEON = new Tex(128, 32);
    static final Tex MENU_BURGER = new Tex(32, 32);
    static final Tex MENU_FRIES = new Tex(32, 32);
    static final Tex MENU_DRINK = new Tex(32, 32);
    static final Tex MENU_EYES = new Tex(32, 32);
    static final Tex EXIT = new Tex(32, 16);
    static final Tex POSTER = new Tex(64, 64);
    static final Tex PHOTO = new Tex(32, 32);
    static final Tex PHOTO_BAD = new Tex(32, 32);
    static final Tex OPEN_SIGN = new Tex(32, 16);
    // ---- лица (передняя грань головы)
    static final Tex FACE_BUNNY = new Tex(16, 16);
    static final Tex FACE_BLINK = new Tex(16, 16);
    static final Tex FACE_SHADOW = new Tex(16, 16);
    static final Tex FACE_BLANK = new Tex(16, 16);
    static final Tex FACE_COSTUME = new Tex(16, 16);
    static final Tex FACE_BEAR = new Tex(16, 16);
    static final Tex FACE_DOG = new Tex(16, 16);
    static final Tex FACE_FOX = new Tex(16, 16);
    static final Tex FACE_CAT = new Tex(16, 16);
    // ---- улица
    static final Tex SKY = new Tex(64, 64);
    static final Tex SKY_DAWN = new Tex(64, 64);
    static final Tex ASPHALT = new Tex(32, 32);

    /** Базовые цвета шерсти/меха, которыми красятся остальные грани голов (совпадают с лицами). */
    static final int C_BUNNY = 0xFFB4A8C8;
    static final int C_SHADOW = 0xFF141018;
    static final int C_BLANK = 0xFFC8C4BC;
    static final int C_BEAR = 0xFF6E4A32;
    static final int C_DOG = 0xFFC89A62;
    static final int C_FOX = 0xFFC8682C;
    static final int C_CAT = 0xFF8A8C96;

    private static boolean built;

    static synchronized void build() {
        if (built) {
            return;
        }
        built = true;
        Random r = new Random(1989);
        // пол зала: шахматка 2x2 на метр, грязь и швы
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                boolean dark = ((x >> 4) ^ (y >> 4)) == 1;
                int base = dark ? 0x1E1C22 : 0xB4AEA4;
                int n = r.nextInt(17) - 8;
                if (r.nextInt(40) == 0) {
                    n -= 18;
                }
                if ((x & 15) == 0 || (y & 15) == 0) {
                    n -= dark ? 0 : 26;
                }
                FLOOR.p[y * 32 + x] = add(base, n);
            }
        }
        // пол кухни: красная плитка 8x8
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int base = ((x & 7) == 0 || (y & 7) == 0) ? 0x2A2220 : 0x6A2E26;
                KFLOOR.p[y * 32 + x] = add(base, r.nextInt(13) - 6 - (((x >> 3) + (y >> 3)) % 3) * 4);
            }
        }
        // стены
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int streak = ((x * 7 + 3) % 11 == 0) ? -6 : 0;
                WALL.p[y * 32 + x] = add(0x3A3442, r.nextInt(9) - 4 + streak);
                int board = (x & 7) == 0 ? -22 : ((x & 7) == 1 ? 10 : 0);
                WAINS.p[y * 32 + x] = add(0x4A2A2C, r.nextInt(9) - 4 + board + (y * 3 % 7 == 0 ? -4 : 0));
                int bx = (x + ((y >> 3) & 1) * 4) & 7;
                int mortar = (y & 3) == 0 || bx == 0 ? 1 : 0;
                BRICK.p[y * 32 + x] = add(mortar == 1 ? 0x2A302C : 0x3C4840, r.nextInt(9) - 4);
                CONCRETE.p[y * 32 + x] = add(0x3E3C3A, r.nextInt(15) - 7 + (r.nextInt(30) == 0 ? -14 : 0));
                int ct = (x & 15) == 0 || (y & 15) == 0 ? -14 : 0;
                CEIL.p[y * 32 + x] = add(0x2C2A2E, r.nextInt(7) - 3 + ct + ((x & 3) == 1 && (y & 3) == 2 ? -6 : 0));
            }
        }
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 32; x++) {
                boolean dark = ((x >> 2) ^ (y >> 2) & 1) == 1;
                BAND.p[y * 32 + x] = add(dark ? 0x141416 : 0xC8C2B8, r.nextInt(9) - 4);
            }
        }
        // металл, решётка гриля, столешницы
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                METAL.p[y * 32 + x] = add(0x8A8C90, r.nextInt(7) - 3 + ((y * 5 + x / 9) % 4) * 3 - 4);
                boolean bar = (x & 3) == 0;
                GRATE.p[y * 32 + x] = add(bar ? 0x5A5654 : 0x1A1614, r.nextInt(7) - 3);
                int sp = r.nextInt(9) == 0 ? -40 : 0;
                FORMICA.p[y * 32 + x] = add(0x9A98A0, r.nextInt(7) - 3 + sp);
                int rib = (x & 3) == 0 ? -18 : ((x & 3) == 1 ? 8 : 0);
                CFRONT.p[y * 32 + x] = add(0x46464C, rib + r.nextInt(5) - 2 + (y < 3 ? 30 : 0));
                int tuck = (x & 15) == 0 ? -40 : ((y & 15) == 7 ? -16 : 0);
                int hl = (x & 15) == 4 ? 18 : 0;
                VINYL.p[y * 32 + x] = add(0x8A1E22, tuck + hl + r.nextInt(7) - 3);
                TABLE.p[y * 32 + x] = add(0xB8B6B0, r.nextInt(7) - 3 + (r.nextInt(14) == 0 ? -30 : 0));
                FRIDGE.p[y * 32 + x] = add(0xA8AAA6, r.nextInt(5) - 2 + (y == 20 ? -30 : 0));
                CARDBOARD.p[y * 32 + x] = add(0x7A5A36, r.nextInt(9) - 4 + (x == 16 ? -18 : 0));
                int grain = ((y * 3 + (x * x) / 7) % 9 == 0) ? -12 : 0;
                WOOD.p[y * 32 + x] = add(0x4A3424, grain + r.nextInt(7) - 3);
                int gr = r.nextInt(23) - 11;
                ASPHALT.p[y * 32 + x] = add(0x26262A, gr / 2 + (r.nextInt(25) == 0 ? 18 : 0));
            }
        }
        WHITE.fill(0xFFFFFFFF);
        // автомат с газировкой: красный, белая волна, тёмная ниша
        SODA.fill(0xFF8C1A1C);
        for (int x = 0; x < 32; x++) {
            int yy = 9 + (int) Math.round(Math.sin(x / 32.0 * Math.PI * 2) * 2.5);
            SODA.rect(x, yy, 1, 3, 0xFFE8E0D8);
        }
        SODA.rect(6, 18, 20, 12, 0xFF1A1416);
        SODA.rect(10, 18, 3, 3, 0xFF6A6A70);
        SODA.rect(19, 18, 3, 3, 0xFF6A6A70);
        SODA.rect(4, 2, 24, 4, 0xFFB02A2C);
        noise(SODA, r, 6);
        // щиток
        FUSE.fill(0xFF6A6E6A);
        FUSE.rect(0, 0, 16, 1, 0xFF4A4E4A);
        FUSE.rect(0, 15, 16, 1, 0xFF3A3E3A);
        for (int i = 0; i < 3; i++) {
            FUSE.rect(2 + i * 5, 4, 3, 6, 0xFF1E1E22);
            FUSE.rect(3 + i * 5, 5, 1, 2, 0xFFC8C8C8);
        }
        FUSE.rect(3, 12, 10, 2, 0xFFE0B020);
        noise(FUSE, r, 5);
        // записка
        RULES.fill(0xFFE8E2D2);
        RULES.rect(0, 0, 16, 3, 0xFFB02020);
        RULES.rect(4, 1, 8, 1, 0xFFF0E0D0);
        for (int i = 0; i < 5; i++) {
            RULES.rect(2, 5 + i * 2, 3 + (i * 5) % 9, 1, 0xFF4A4038);
            RULES.rect(1, 5 + i * 2, 1, 1, 0xFFB02020);
        }
        RULES.rect(0, 15, 16, 1, 0xFFB8B0A0);
        PAPER.fill(0xFFE4DECE);
        for (int y = 3; y < 15; y += 2) {
            PAPER.rect(2, y, 9 + r.nextInt(4), 1, 0xFF6A6460);
        }
        noise(PAPER, r, 6);
        // часы
        CLOCK.fill(0x00000000);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                double d = Math.hypot(x - 15.5, y - 15.5);
                if (d < 15.5) {
                    CLOCK.set(x, y, d > 13.5 ? 0xFF1A1A1E : 0xFFD8D2C4);
                }
            }
        }
        for (int i = 0; i < 12; i++) {
            double a = i / 12.0 * Math.PI * 2;
            int tx = (int) Math.round(15.5 + Math.sin(a) * 11);
            int ty = (int) Math.round(15.5 - Math.cos(a) * 11);
            CLOCK.rect(tx - (i % 3 == 0 ? 1 : 0), ty, i % 3 == 0 ? 2 : 1, 1, 0xFF222226);
        }
        buildNeon();
        buildMenus(r);
        buildSigns(r);
        buildFaces();
        buildSky(r);
    }

    private static void buildNeon() {
        NEON.fill(0x00000000);
        int pink = 0xFFF08CF8;
        int glow = 0xFF5A2668;
        // кролик-иконка: голова и уши контуром
        int[][] icon = {
                {6, 0, 2, 12}, {14, 0, 2, 12}, {6, 0, 4, 2}, {12, 0, 4, 2}, {9, 2, 1, 10}, {12, 2, 1, 10},
                {3, 12, 2, 12}, {19, 12, 2, 12}, {5, 11, 5, 2}, {14, 11, 5, 2}, {5, 24, 14, 2}, {9, 16, 2, 2}, {13, 16, 2, 2},
                {11, 20, 2, 1}, {10, 21, 1, 1}, {13, 21, 1, 1}};
        for (int[] q : icon) {
            glowRect(NEON, q[0] + 3, q[1] + 3, q[2], q[3], glow);
        }
        for (int[] q : icon) {
            NEON.rect(q[0] + 3, q[1] + 3, q[2], q[3], pink);
        }
        textGlow(NEON, "BUNNY'S", 34, 2, 2, pink, glow);
        textGlow(NEON, "DINER", 46, 18, 2, pink, glow);
    }

    private static void glowRect(Tex t, int x, int y, int w, int h, int c) {
        for (int yy = y - 1; yy <= y + h; yy++) {
            for (int xx = x - 1; xx <= x + w; xx++) {
                if (xx >= 0 && yy >= 0 && xx < t.w && yy < t.h && (t.p[(yy << t.shift) | xx] >>> 24) == 0) {
                    t.set(xx, yy, c);
                }
            }
        }
    }

    private static void textGlow(Tex t, String s, int x, int y, int sc, int c, int glow) {
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String[] g = glyph(s.charAt(i));
            for (int gy = 0; gy < 7; gy++) {
                for (int gx = 0; gx < 5; gx++) {
                    if (g[gy].charAt(gx) == '#') {
                        glowRect(t, cx + gx * sc, y + gy * sc, sc, sc, glow);
                    }
                }
            }
            cx += 6 * sc;
        }
        text(t, s, x, y, sc, c);
    }

    private static void buildMenus(Random r) {
        for (Tex t : new Tex[]{MENU_BURGER, MENU_FRIES, MENU_DRINK, MENU_EYES}) {
            t.fill(0xFF141216);
            t.rect(0, 0, 32, 1, 0xFF3A3640);
            t.rect(0, 31, 32, 1, 0xFF3A3640);
            t.rect(0, 0, 1, 32, 0xFF3A3640);
            t.rect(31, 0, 1, 32, 0xFF3A3640);
        }
        // бургер
        Tex b = MENU_BURGER;
        b.rect(7, 8, 18, 2, 0xFFD89A48);
        b.rect(5, 10, 22, 4, 0xFFC8843A);
        b.rect(9, 9, 1, 1, 0xFFF0E0B0);
        b.rect(15, 10, 1, 1, 0xFFF0E0B0);
        b.rect(20, 9, 1, 1, 0xFFF0E0B0);
        b.rect(4, 14, 24, 2, 0xFF58A038);
        b.rect(5, 16, 22, 2, 0xFFD8B830);
        b.rect(4, 18, 24, 3, 0xFF5A3020);
        b.rect(5, 21, 22, 3, 0xFFC8843A);
        // картошка
        Tex f = MENU_FRIES;
        for (int i = 0; i < 6; i++) {
            f.rect(9 + i * 2 + (i & 1), 5 + (i % 3), 2, 12, 0xFFE8C048);
        }
        f.rect(8, 14, 16, 12, 0xFFC02828);
        f.rect(10, 17, 12, 3, 0xFFE8C048);
        // стакан
        Tex d = MENU_DRINK;
        d.rect(17, 3, 2, 8, 0xFFE8E8E8);
        d.rect(10, 9, 13, 3, 0xFFE8E8E8);
        d.rect(11, 12, 11, 15, 0xFF2858B0);
        d.rect(12, 16, 9, 4, 0xFFE8E8E8);
        d.rect(14, 17, 5, 2, 0xFFC02828);
        // подмена в меню: два глаза
        Tex e = MENU_EYES;
        e.rect(8, 13, 5, 5, 0xFFF0F0F0);
        e.rect(19, 13, 5, 5, 0xFFF0F0F0);
        e.rect(10, 15, 2, 2, 0xFF000000);
        e.rect(21, 15, 2, 2, 0xFF000000);
        for (Tex t : new Tex[]{MENU_BURGER, MENU_FRIES, MENU_DRINK, MENU_EYES}) {
            noise(t, r, 5);
        }
    }

    private static void buildSigns(Random r) {
        EXIT.fill(0xFF1A0E0E);
        text(EXIT, "EXIT", 4, 4, 1, 0xFFFF3A2A);
        EXIT.rect(29, 6, 2, 3, 0xFFFF3A2A);
        OPEN_SIGN.fill(0x00000000);
        OPEN_SIGN.rect(0, 0, 32, 16, 0xFF201420);
        text(OPEN_SIGN, "OPEN", 4, 4, 1, 0xFF60E0F0);
        // плакат «пропал»
        POSTER.fill(0xFFD8D0BC);
        text(POSTER, "MISSING", 11, 3, 1, 0xFF1A1414);
        POSTER.rect(18, 13, 28, 30, 0xFF3A3430);
        POSTER.rect(20, 15, 24, 26, 0xFF8A8278);
        POSTER.rect(26, 16, 3, 9, 0xFF2A2420);
        POSTER.rect(35, 16, 3, 9, 0xFF2A2420);
        POSTER.rect(24, 24, 16, 13, 0xFF2A2420);
        POSTER.rect(27, 28, 2, 2, 0xFF8A8278);
        POSTER.rect(35, 28, 2, 2, 0xFF8A8278);
        text(POSTER, "B.H. 1989", 5, 46, 1, 0xFF1A1414);
        for (int y = 56; y < 62; y += 2) {
            POSTER.rect(6, y, 40 + r.nextInt(12), 1, 0xFF6A6058);
        }
        noise(POSTER, r, 10);
        // фото персонала (сепия): три фигуры и кролик-талисман
        for (Tex t : new Tex[]{PHOTO, PHOTO_BAD}) {
            t.fill(0xFF2A2018);
            t.rect(2, 2, 28, 28, 0xFF9A7E5A);
            t.rect(2, 22, 28, 8, 0xFF7A6244);
            int[] xs = {5, 12, 22};
            for (int x : xs) {
                t.rect(x, 12, 5, 11, 0xFF4A3A2A);
                t.rect(x + 1, 8, 3, 4, 0xFFC8A880);
            }
            t.rect(17, 6, 1, 4, 0xFFE0D0C0);
            t.rect(20, 6, 1, 4, 0xFFE0D0C0);
            t.rect(16, 10, 6, 5, 0xFFE0D0C0);
            t.rect(16, 15, 6, 8, 0xFFD0C0B0);
            t.rect(18, 15, 2, 1, 0xFFA02020);
            noise(t, r, 8);
        }
        for (int i = 0; i < 18; i++) {   // лицо кролика на фото исцарапано
            PHOTO_BAD.set(15 + r.nextInt(9), 6 + r.nextInt(10), 0xFF0A0606);
        }
        PHOTO_BAD.rect(16, 10, 6, 1, 0xFF0A0606);
        PHOTO_BAD.rect(16, 12, 6, 1, 0xFF0A0606);
    }

    private static void buildFaces() {
        face(FACE_BUNNY, C_BUNNY, false);
        face(FACE_BLINK, C_BUNNY, true);
        FACE_SHADOW.fill(C_SHADOW);
        FACE_SHADOW.rect(3, 6, 3, 2, 0xFFFFFFF0);
        FACE_SHADOW.rect(10, 6, 3, 2, 0xFFFFFFF0);
        FACE_SHADOW.rect(4, 6, 1, 1, 0xFFFFE8A0);
        FACE_SHADOW.rect(11, 6, 1, 1, 0xFFFFE8A0);
        FACE_SHADOW.rect(5, 11, 6, 1, 0xFF2A1E26);
        FACE_BLANK.fill(C_BLANK);
        FACE_BLANK.rect(4, 7, 8, 3, 0xFFB8B4AC);
        FACE_BLANK.rect(6, 11, 4, 1, 0xFFB0ACA4);
        FACE_COSTUME.fill(0xFF8A8098);
        FACE_COSTUME.rect(3, 5, 4, 4, 0xFF000000);
        FACE_COSTUME.rect(9, 5, 4, 4, 0xFF000000);
        FACE_COSTUME.rect(7, 9, 2, 1, 0xFF6A3A4A);
        FACE_COSTUME.rect(4, 11, 8, 2, 0xFF1A1418);
        for (int x = 5; x < 11; x += 2) {
            FACE_COSTUME.rect(x, 11, 1, 1, 0xFFD8D0C0);
        }
        animal(FACE_BEAR, C_BEAR, 0xFFA07858, 0xFF1A1010);
        animal(FACE_DOG, C_DOG, 0xFFE8D0A8, 0xFF2A1A10);
        animal(FACE_FOX, C_FOX, 0xFFF0E6D8, 0xFF1A1010);
        animal(FACE_CAT, C_CAT, 0xFFC8C8CC, 0xFF201C24);
    }

    private static void face(Tex t, int base, boolean blink) {
        t.fill(base);
        if (blink) {
            t.rect(3, 7, 3, 1, 0xFF1A1420);
            t.rect(10, 7, 3, 1, 0xFF1A1420);
        } else {
            t.rect(3, 5, 3, 3, 0xFF1A1420);
            t.rect(10, 5, 3, 3, 0xFF1A1420);
            t.set(3, 5, 0xFFF0F0F0);
            t.set(10, 5, 0xFFF0F0F0);
        }
        t.rect(7, 9, 2, 2, 0xFFE08AA0);
        t.rect(6, 11, 1, 1, 0xFF6A4A6A);
        t.rect(9, 11, 1, 1, 0xFF6A4A6A);
        t.rect(7, 12, 2, 1, 0xFF6A4A6A);
        t.rect(1, 10, 2, 1, 0xFFD8A0B8);
        t.rect(13, 10, 2, 1, 0xFFD8A0B8);
    }

    private static void animal(Tex t, int base, int muzzle, int dark) {
        t.fill(base);
        t.rect(4, 9, 8, 6, muzzle);
        t.rect(3, 5, 2, 2, dark);
        t.rect(11, 5, 2, 2, dark);
        t.rect(7, 9, 2, 2, dark);
        t.rect(7, 12, 2, 1, dark);
    }

    private static void buildSky(Random r) {
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                float k = y / 63.0F;
                SKY.p[y * 64 + x] = mix(0xFF06081A, 0xFF1A2038, k);
                SKY_DAWN.p[y * 64 + x] = k < 0.6F ? mix(0xFF30406E, 0xFF8A6A8E, k / 0.6F) : mix(0xFF8A6A8E, 0xFFE8A070, (k - 0.6F) / 0.4F);
            }
        }
        for (int i = 0; i < 40; i++) {
            int x = r.nextInt(64);
            int y = r.nextInt(44);
            SKY.p[y * 64 + x] = r.nextInt(3) == 0 ? 0xFFE0E0F0 : 0xFF7A7C98;
        }
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                if (Math.hypot(x - 3.5, y - 3.5) < 3.6 && Math.hypot(x - 5.0, y - 2.5) > 2.6) {
                    SKY.p[(8 + y) * 64 + 44 + x] = 0xFFE8E4C8;
                }
            }
        }
    }

    // ------------------------------------------------------------------ шрифт 5x7 (латиница, цифры, знаки)
    private static final String GLYPHS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'.!?-:$/ ";
    private static final String[] FONT = {
            ".###.#...##...#######...##...##...#",   // A
            "####.#...##...#####.#...##...#####.",   // B
            ".###.#...##....#....#....#...#.###.",   // C
            "####.#...##...##...##...##...#####.",   // D
            "######....#....####.#....#....#####",   // E
            "######....#....####.#....#....#....",   // F
            ".###.#...##....#.####...##...#.####",   // G
            "#...##...##...#######...##...##...#",   // H
            ".###...#....#....#....#....#...###.",   // I
            "..###...#....#....#....#.#..#..##..",   // J
            "#...##..#.#.#..##...#.#..#..#.#...#",   // K
            "#....#....#....#....#....#....#####",   // L
            "#...###.###.#.##.#.##...##...##...#",   // M
            "#...##...###..##.#.##..###...##...#",   // N
            ".###.#...##...##...##...##...#.###.",   // O
            "####.#...##...#####.#....#....#....",   // P
            ".###.#...##...##...##.#.##..#..##.#",   // Q
            "####.#...##...#####.#.#..#..#.#...#",   // R
            ".#####....#.....###.....#....#####.",   // S
            "#####..#....#....#....#....#....#..",   // T
            "#...##...##...##...##...##...#.###.",   // U
            "#...##...##...##...##...#.#.#...#..",   // V
            "#...##...##...##.#.##.#.##.#.#.#.#.",   // W
            "#...##...#.#.#...#...#.#.#...##...#",   // X
            "#...##...#.#.#...#....#....#....#..",   // Y
            "#####....#...#...#...#...#....#####",   // Z
            ".###.#...##..###.#.###..##...#.###.",   // 0
            "..#...##....#....#....#....#...###.",   // 1
            ".###.#...#....#...#...#...#...#####",   // 2
            "####.....#....#.###.....#....#####.",   // 3
            "...#...##..#.#.#..#.#####...#....#.",   // 4
            "######....####.....#....##...#.###.",   // 5
            ".###.#....#....####.#...##...#.###.",   // 6
            "#####....#...#...#...#....#....#...",   // 7
            ".###.#...##...#.###.#...##...#.###.",   // 8
            ".###.#...##...#.####....#....#.###.",   // 9
            "..#....#...#.......................",   // '
            "................................#..",   // .
            "..#....#....#....#....#.........#..",   // !
            ".###.#...#....#...#...#.........#..",   // ?
            "................###................",   // -
            ".......#...................#.......",   // :
            "..#...#####.#...###...#.#####...#..",   // $
            "....#...#....#...#...#....#...#....",   // /
            "...................................",   // space
    };

    static String[] glyph(char c) {
        int i = GLYPHS.indexOf(Character.toUpperCase(c));
        if (i < 0) {
            i = GLYPHS.length() - 1;
        }
        String s = FONT[i];
        String[] rows = new String[7];
        for (int y = 0; y < 7; y++) {
            int a = Math.min(s.length(), y * 5);
            int b = Math.min(s.length(), a + 5);
            String row = s.substring(a, b);
            rows[y] = (row + ".....").substring(0, 5);
        }
        return rows;
    }

    static int textWidth(String s, int sc) {
        return s.isEmpty() ? 0 : (s.length() * 6 - 1) * sc;
    }

    static void text(Tex t, String s, int x, int y, int sc, int c) {
        int cx = x;
        for (int i = 0; i < s.length(); i++) {
            String[] g = glyph(s.charAt(i));
            for (int gy = 0; gy < 7; gy++) {
                for (int gx = 0; gx < 5; gx++) {
                    if (g[gy].charAt(gx) == '#') {
                        t.rect(cx + gx * sc, y + gy * sc, sc, sc, c);
                    }
                }
            }
            cx += 6 * sc;
        }
    }

    // ------------------------------------------------------------------ помощники
    static int add(int rgb, int d) {
        int r = clamp(((rgb >> 16) & 255) + d);
        int g = clamp(((rgb >> 8) & 255) + d);
        int b = clamp((rgb & 255) + d);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, float k) {
        k = Math.max(0.0F, Math.min(1.0F, k));
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * k);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * k);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static void noise(Tex t, Random r, int amp) {
        for (int i = 0; i < t.p.length; i++) {
            if ((t.p[i] >>> 24) != 0) {
                t.p[i] = add(t.p[i], r.nextInt(amp * 2 + 1) - amp);
            }
        }
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
