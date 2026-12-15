package com.example.miniconsole.movers;



import java.util.List;

/**
 * Виджеты интерфейса для «Котик-Кафе» и «Котика Курьера»: наклейки-панели, «конфетные» кнопки, тёмные плашки HUD,
 * клавиши, пиксельные значки, звёзды. Все надписи обрезаются по ширине своей плашки, шрифт — один, шрифт ОС.
 */
final class KWid {
    static final int INK = 0xFF3B2638;
    static final int PAPER = 0xFFFFF4E4;
    static final int LAV = 0xFFCDBDF2;
    static final int PINK = 0xFFF08AB4;
    static final int BUTTER = 0xFFF7D774;
    static final int MINT = 0xFF9FE0B8;
    static final int SKY = 0xFF9CC8F0;
    static final int WHITE = 0xFFFFFFFF;
    static final int PILL = 0xB4302A40;
    static final int MUTED = 0xFF8A7A88;
    static final int RED = 0xFFFF8A8A;

    private final MAudio audio;
    FCanvas c;
    boolean press;
    private boolean prevDown;

    KWid(MAudio audio) {
        this.audio = audio;
    }

    void begin(FCanvas c) {
        this.c = c;
        boolean dn = c.down();
        press = dn && !prevDown;
        prevDown = dn;
    }

    boolean in(int x, int y, int w, int h) {
        return c.mx() >= x && c.my() >= y && c.mx() < x + w && c.my() < y + h;
    }

    /** Клик в прямоугольнике (съедает нажатие). */
    boolean click(int x, int y, int w, int h) {
        if (press && in(x, y, w, h)) {
            press = false;
            return true;
        }
        return false;
    }

    void sticker(int x, int y, int w, int h, int fill) {
        c.fill(x + 1, y + 2, w, h, 0x553B2638);
        c.fill(x + 1, y, w - 2, h, INK);
        c.fill(x, y + 1, w, h - 2, INK);
        c.fill(x + 2, y + 1, w - 4, h - 2, fill);
        c.fill(x + 1, y + 2, w - 2, h - 4, fill);
        c.fill(x + 2, y + h - 3, w - 4, 1, mul(fill, 0.9F));
    }

    boolean btn(String label, int x, int y, int w, int h, boolean enabled, int col) {
        boolean hot = enabled && in(x, y, w, h);
        int body = !enabled ? 0xFFE4D6CA : (hot ? mix(col, WHITE, 0.35F) : col);
        int lift = hot ? -1 : 0;
        c.fill(x + 1, y + 2, w, h, 0x553B2638);
        c.fill(x + 1, y + lift, w - 2, h, INK);
        c.fill(x, y + 1 + lift, w, h - 2, INK);
        c.fill(x + 1, y + 1 + lift, w - 2, h - 2, body);
        c.fill(x + 2, y + 1 + lift, w - 4, 1, mix(body, WHITE, 0.6F));
        c.fill(x + 1, y + h - 3 + lift, w - 2, 2, mul(body, 0.86F));
        String s = c.ell(label, w - 6);
        c.text(s, x + (w - c.tw(s)) / 2, y + (h - 9) / 2 + 1 + lift, enabled ? INK : 0xFFAA9AA6);
        if (hot && press) {
            audio.sfx("click", 1.0F, 0.5F);
            press = false;
            return true;
        }
        return false;
    }

    /** Кнопка с пиксельным значком слева. */
    boolean iconBtn(String label, String[] ic, int x, int y, int w, int h, int col) {
        boolean hot = in(x, y, w, h);
        boolean r = btn("", x, y, w, h, true, col);
        int lift = hot ? -1 : 0;
        String s = c.ell(label, w - 24);
        int tw = c.tw(s) + 11;
        int sx = x + (w - tw) / 2;
        icon(ic, sx, y + (h - 7) / 2 + lift, INK);
        c.text(s, sx + 11, y + (h - 9) / 2 + 1 + lift, INK);
        return r;
    }

    void pill(int x, int y, int w, int h) {
        c.fill(x, y, w, h, PILL);
    }

    int keyCap(String k, int x, int y) {
        int kw = Math.max(12, c.tw(k) + 6);
        c.fill(x, y, kw, 11, 0xFFFFF4E4);
        c.fill(x, y + 10, kw, 1, 0xFFB9A8B8);
        c.text(k, x + (kw - c.tw(k)) / 2 + 1, y + 2, INK);
        return kw;
    }

    /** Заголовок-наклейка по центру сверху. */
    void header(String title) {
        String s = c.ell(title, c.w() - 20);
        int w = c.tw(s) + 20;
        sticker((c.w() - w) / 2, 5, w, 16, BUTTER);
        c.text(s, (c.w() - c.tw(s)) / 2, 9, INK);
    }

    void centered(String s, int cx, int y, int maxW, int col) {
        String e = c.ell(s, maxW);
        c.text(e, cx - c.tw(e) / 2, y, col);
    }

    void centeredS(String s, int cx, int y, int maxW, int col) {
        String e = c.ell(s, maxW);
        c.shade(e, cx - c.tw(e) / 2, y, col);
    }

    /** Большой заголовок с обводкой. */
    void logo(String s, int y, float maxK, int col) {
        float k = Math.max(1.0F, Math.min(maxK, (c.w() - 24) / (float) Math.max(1, c.tw(s))));
        int r = Math.max(1, Math.round(k * 0.6F));
        int cx = c.w() / 2;
        c.big(s, cx + r, y + r * 2, k, 0x663B2638);
        for (int dy = -r; dy <= r; dy += r) {
            for (int dx = -r; dx <= r; dx += r) {
                if (dx != 0 || dy != 0) {
                    c.big(s, cx + dx, y + dy, k, INK);
                }
            }
        }
        c.big(s, cx, y, k, col);
    }

    static float logoK(FCanvas c, String s, float maxK) {
        return Math.max(1.0F, Math.min(maxK, (c.w() - 24) / (float) Math.max(1, c.tw(s))));
    }

    /** Текст в несколько строк по ширине (не больше maxLines; последняя обрезается). Возвращает высоту. */
    int para(String s, int x, int y, int w, int maxLines, int col, boolean shade) {
        List<String> ls = c.wrap(s, w);
        int n = Math.min(maxLines, ls.size());
        for (int i = 0; i < n; i++) {
            String e = c.ell(ls.get(i), w);
            if (shade) {
                c.shade(e, x, y + i * 10, col);
            } else {
                c.text(e, x, y + i * 10, col);
            }
        }
        return n * 10;
    }

    void icon(String[] rows, int x, int y, int col) {
        for (int yy = 0; yy < rows.length; yy++) {
            String r = rows[yy];
            int xx = 0;
            while (xx < r.length()) {
                if (r.charAt(xx) != '#') {
                    xx++;
                    continue;
                }
                int e = xx;
                while (e < r.length() && r.charAt(e) == '#') {
                    e++;
                }
                c.fill(x + xx, y + yy, e - xx, 1, col);
                xx = e;
            }
        }
    }

    /** Цветной значок: символы палитры → цвета (пробел и точка — прозрачно). */
    void sprite(String[] rows, String keys, int[] cols, int x, int y, int scale) {
        for (int yy = 0; yy < rows.length; yy++) {
            String r = rows[yy];
            int xx = 0;
            int n = r.length();
            while (xx < n) {
                char ch = r.charAt(xx);
                int k = keys.indexOf(ch);
                int e = xx + 1;
                while (e < n && r.charAt(e) == ch) {
                    e++;
                }
                if (k >= 0) {
                    // одна заливка на отрезок одного цвета
                    c.fill(x + xx * scale, y + yy * scale, (e - xx) * scale, scale, cols[k]);
                }
                xx = e;
            }
        }
    }

    void bar(int x, int y, int w, int h, float k, int col) {
        c.fill(x, y, w, h, INK);
        c.fill(x + 1, y + 1, w - 2, h - 2, 0xFF5A4A58);
        int fw = Math.round((w - 2) * Math.max(0.0F, Math.min(1.0F, k)));
        if (fw > 0) {
            c.fill(x + 1, y + 1, fw, h - 2, col);
        }
    }

    void starRow(int cx, int y, int n) {
        for (int i = 0; i < 3; i++) {
            icon(I_STAR, cx - 13 + i * 9, y, i < n ? 0xFFE0A82A : 0xFFD6C8C8);
        }
    }

    void bigStar(int x, int y, boolean on) {
        int col = on ? 0xFFF2C94C : 0xFFD9CED6;
        for (int pass = 0; pass < 2; pass++) {
            for (int yy = 0; yy < I_STAR.length; yy++) {
                for (int xx = 0; xx < I_STAR[yy].length(); xx++) {
                    if (I_STAR[yy].charAt(xx) == '#') {
                        if (pass == 0) {
                            c.fill(x + xx * 2 - 1, y + yy * 2 - 1, 4, 4, INK);
                        } else {
                            c.fill(x + xx * 2, y + yy * 2, 2, 2, col);
                        }
                    }
                }
            }
        }
    }

    static int mix(int a, int b, float k) {
        int ar = (a >> 16) & 255;
        int ag = (a >> 8) & 255;
        int ab = a & 255;
        int br = (b >> 16) & 255;
        int bg = (b >> 8) & 255;
        int bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * k) << 16) | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    static int mul(int a, float k) {
        return 0xFF000000 | ((int) (((a >> 16) & 255) * k) << 16) | ((int) (((a >> 8) & 255) * k) << 8) | (int) ((a & 255) * k);
    }

    static final String[] I_PLAY = {"#......", "###....", "#####..", "#######", "#####..", "###....", "#......"};
    static final String[] I_GEAR = {"..#.#..", ".#####.", "##...##", ".#...#.", "##...##", ".#####.", "..#.#.."};
    static final String[] I_DOOR = {".#####.", ".#...#.", ".#...#.", ".#..##.", ".#...#.", ".#...#.", "#######"};
    static final String[] I_STAR = {"...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", "##...##"};
    static final String[] I_CLOCK = {"..###..", ".#...#.", "#..#..#", "#..##.#", "#.....#", ".#...#.", "..###.."};
    static final String[] I_COIN = {"..###..", ".#####.", "##.#.##", "##.#.##", "##.#.##", ".#####.", "..###.."};
    static final String[] I_CART = {"#......", "#######", ".#####.", ".#####.", ".......", ".#...#.", "......."};
    static final String[] I_CHECK = {"......#", ".....##", "#...##.", "##.##..", ".###...", "..#....", "......."};
    static final String[] I_LOCK = {"..###..", ".#...#.", ".#...#.", "#######", "###.###", "###.###", "#######"};
    static final String[] I_CAT = {"#.....#", "##...##", "#######", "#.#.#.#", "#######", ".#####.", "..###.."};
    static final String[] I_BOX = {".#####.", "#..#..#", "#######", "#..#..#", "#.....#", "#.....#", "#######"};
    static final String[] I_FIRE = {"...#...", "..##...", "..###..", ".#####.", ".##.##.", "##...##", ".#####."};
}
