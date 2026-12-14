package com.example.miniconsole.fps.app.ui;

/** Оформление и элементы управления в едином стиле: мягкие панели, пастельные акценты, плавные наведения. */
public final class Widgets {
    private Widgets() {}

    public static final int PANEL = 0xE01A1F2E, PANEL2 = 0xF0232A3D, PANEL3 = 0xFF2D354C, LINE = 0x26FFFFFF;
    public static final int TEXT = 0xFFFFFFFF, SUB = 0xFFB4BCCE, DIM = 0xFF7D869B;
    public static final int ACCENT = 0xFFFFB547, BLUE = 0xFF4C8DE0, RED = 0xFFE05A4E, MINT = 0xFF5BD6A0, PINK = 0xFFFF8FB1,
            LAVENDER = 0xFFA58BFF, SKY = 0xFF6CC8FF, GOLD = 0xFFFFD166;
    public static final float R = 14;

    /** Панель с тенью и лёгким бликом сверху. */
    public static void panel(Ui ui, float x, float y, float w, float h) {
        panel(ui, x, y, w, h, PANEL);
    }

    public static void panel(Ui ui, float x, float y, float w, float h, int color) {
        ui.shadow(x, y + 6, w, h, R, 18, 0x66000000);
        ui.rect(x, y, w, h, R, Ui.lighten(color, 0.04f), color);
        ui.rect(x + 1, y + 1, w - 2, 2, 1, 0x14FFFFFF);
    }

    /** Кнопка. Возвращает true при нажатии. */
    public static boolean button(Ui ui, String id, String label, float x, float y, float w, float h, int color, boolean enabled) {
        boolean hov = enabled && ui.hover(x, y, w, h);
        if (hov) ui.markHover(id);
        float t = ui.anim(id + "#h", hov ? 1 : 0, 14);
        float press = hov && ui.down[0] ? 1 : 0;
        float lift = t * 2 - press * 1.5f;
        int base = enabled ? color : 0xFF4A5066;
        int top = Ui.lighten(base, 0.12f + t * 0.12f), bot = Ui.darken(base, 0.08f - t * 0.04f);
        ui.shadow(x, y + 4 - lift, w, h, R * 0.8f, 10 + t * 6, Ui.argb((int) (90 + t * 40), 0));
        ui.rect(x, y - lift, w, h, R * 0.8f, top, bot);
        ui.rect(x + 2, y - lift + 1, w - 4, h * 0.45f, R * 0.7f, 0x1CFFFFFF);
        float size = Math.min(22, h * 0.42f);
        int tc = enabled ? (luma(base) > 0.62f ? 0xFF2A2230 : TEXT) : DIM;
        ui.textFit(label, x + w / 2, y - lift + (h - size) / 2 - 1, w - 20, size, tc, Ui.CENTER, true);
        boolean c = enabled && ui.click(x, y, w, h);
        if (c) ui.clickSound = true;
        return c;
    }

    /** Плитка меню: заголовок, подпись, цветная полоса и стрелка. */
    public static boolean tile(Ui ui, String id, String title, String sub, float x, float y, float w, float h, int color, boolean enabled) {
        boolean hov = enabled && ui.hover(x, y, w, h);
        if (hov) ui.markHover(id);
        float t = ui.anim(id + "#h", hov ? 1 : 0, 12);
        float dx = t * 6;
        ui.shadow(x, y + 5, w, h, R, 16 + t * 8, Ui.argb((int) (100 + t * 50), 0));
        ui.rect(x, y, w, h, R, Ui.mix(PANEL2, Ui.lighten(PANEL2, 0.1f), t), PANEL);
        ui.rect(x, y, 8 + t * 4, h, R, color);
        ui.rect(x + 4, y, 6 + t * 4, h, 0, color);
        float tx = x + 30 + dx;
        float tw = w - 70 - dx;
        boolean hasSub = sub != null && !sub.isEmpty();
        float ts = Math.min(26, h * 0.34f);
        float ty = hasSub ? y + h * 0.5f - ts - 2 : y + (h - ts) / 2 - 1;
        ui.textFit(title, tx, ty, tw, ts, enabled ? TEXT : DIM, Ui.LEFT, true);
        if (hasSub) ui.textFit(sub, tx, y + h * 0.5f + 4, tw, Math.min(16, h * 0.22f), enabled ? SUB : DIM, Ui.LEFT, false);
        // стрелка
        float ax = x + w - 30 + t * 4, ay = y + h / 2;
        int ac = Ui.alpha(color, 0.5f + t * 0.5f);
        ui.line(ax - 6, ay - 7, ax + 1, ay, 3.2f, ac);
        ui.line(ax - 6, ay + 7, ax + 1, ay, 3.2f, ac);
        boolean c = enabled && ui.click(x, y, w, h);
        if (c) ui.clickSound = true;
        return c;
    }

    /** Ползунок со значением. */
    public static float slider(Ui ui, String id, String label, String valueText, float v, float min, float max, float x, float y, float w) {
        float h = 46;
        ui.textFit(label, x, y + 4, w * 0.5f, 17, TEXT, Ui.LEFT, false);
        ui.text(valueText, x + w, y + 4, 17, ACCENT, Ui.RIGHT, true);
        float tx = x, ty = y + 32, tw = w;
        boolean hov = ui.hover(tx - 6, ty - 12, tw + 12, 24);
        if (hov) ui.markHover(id);
        if (hov && ui.clicked[0]) ui.activeSlider = id;
        boolean drag = id.equals(ui.activeSlider) && ui.down[0];
        if (drag) {
            float k = Math.max(0, Math.min(1, (ui.mx - tx) / tw));
            v = min + (max - min) * k;
        }
        float k = (v - min) / (max - min);
        float t = ui.anim(id + "#h", hov || drag ? 1 : 0, 14);
        ui.rect(tx, ty - 3, tw, 6, 3, 0x33FFFFFF);
        ui.rect(tx, ty - 3, tw * k, 6, 3, ACCENT);
        float kx = tx + tw * k;
        ui.shadow(kx - 9, ty - 9, 18, 18, 9, 6, 0x66000000);
        ui.circle(kx, ty, 9 + t * 2, 0xFFFFFFFF);
        ui.circle(kx, ty, 4, ACCENT);
        return v;
    }

    /** Переключатель. */
    public static boolean toggle(Ui ui, String id, String label, boolean v, float x, float y, float w) {
        float h = 40;
        boolean hov = ui.hover(x, y, w, h);
        if (hov) ui.markHover(id);
        if (hov && ui.clicked[0]) {
            v = !v;
            ui.clickSound = true;
        }
        float t = ui.anim(id + "#v", v ? 1 : 0, 16);
        ui.textFit(label, x, y + (h - 17) / 2, w - 70, 17, TEXT, Ui.LEFT, false);
        float sx = x + w - 52, sy = y + (h - 26) / 2;
        ui.rect(sx, sy, 52, 26, 13, Ui.mix(0x40FFFFFF, MINT, t));
        ui.circle(sx + 13 + t * 26, sy + 13, 10, 0xFFFFFFFF);
        return v;
    }

    /** Выбор из нескольких вариантов (сегменты). */
    public static int segments(Ui ui, String id, String label, String[] opts, int idx, float x, float y, float w) {
        float top = y;
        if (label != null) {
            ui.textFit(label, x, y + 2, w, 17, TEXT, Ui.LEFT, false);
            top = y + 26;
        }
        float h = 36;
        ui.rect(x, top, w, h, 10, 0x2EFFFFFF);
        float sw = w / opts.length;
        float sel = ui.anim(id + "#s", idx, 14);
        ui.rect(x + 3 + sel * sw, top + 3, sw - 6, h - 6, 8, ACCENT);
        for (int i = 0; i < opts.length; i++) {
            float bx = x + i * sw;
            boolean hov = ui.hover(bx, top, sw, h);
            if (hov) ui.markHover(id + i);
            if (hov && ui.clicked[0] && i != idx) {
                idx = i;
                ui.clickSound = true;
            }
            boolean on = Math.abs(sel - i) < 0.5f;
            ui.textFit(opts[i], bx + sw / 2, top + (h - 15) / 2 - 1, sw - 10, 15, on ? 0xFF2A2230 : hov ? TEXT : SUB, Ui.CENTER, true);
        }
        return idx;
    }

    /** Стрелки «< значение >». */
    public static int stepper(Ui ui, String id, String label, String value, int v, int min, int max, float x, float y, float w) {
        float h = 40;
        ui.textFit(label, x, y + (h - 17) / 2, w * 0.5f, 17, TEXT, Ui.LEFT, false);
        float bx = x + w - 170;
        if (smallButton(ui, id + "-", "‹", bx, y + 4, 32, 32, v > min)) v--;
        ui.textFit(value, bx + 85, y + (h - 18) / 2, 96, 18, ACCENT, Ui.CENTER, true);
        if (smallButton(ui, id + "+", "›", bx + 138, y + 4, 32, 32, v < max)) v++;
        return Math.max(min, Math.min(max, v));
    }

    public static boolean smallButton(Ui ui, String id, String label, float x, float y, float w, float h, boolean enabled) {
        boolean hov = enabled && ui.hover(x, y, w, h);
        if (hov) ui.markHover(id);
        float t = ui.anim(id + "#h", hov ? 1 : 0, 14);
        ui.rect(x, y, w, h, 8, enabled ? Ui.mix(0x33FFFFFF, 0x66FFFFFF, t) : 0x18FFFFFF);
        // рисуем стрелки линиями (символы ‹› есть не во всех начертаниях)
        float cx = x + w / 2, cy = y + h / 2;
        int c = enabled ? TEXT : DIM;
        if (label.equals("‹")) {
            ui.line(cx + 3, cy - 6, cx - 3, cy, 2.6f, c);
            ui.line(cx + 3, cy + 6, cx - 3, cy, 2.6f, c);
        } else if (label.equals("›")) {
            ui.line(cx - 3, cy - 6, cx + 3, cy, 2.6f, c);
            ui.line(cx - 3, cy + 6, cx + 3, cy, 2.6f, c);
        } else ui.textFit(label, cx, cy - 8, w - 6, 16, c, Ui.CENTER, true);
        boolean cl = enabled && ui.click(x, y, w, h);
        if (cl) ui.clickSound = true;
        return cl;
    }

    /** Вкладки сверху. */
    public static int tabs(Ui ui, String id, String[] names, int idx, float x, float y, float w) {
        float tw = w / names.length, h = 40;
        float sel = ui.anim(id + "#t", idx, 14);
        ui.rect(x + sel * tw + 12, y + h - 4, tw - 24, 4, 2, ACCENT);
        for (int i = 0; i < names.length; i++) {
            float bx = x + i * tw;
            boolean hov = ui.hover(bx, y, tw, h);
            if (hov) ui.markHover(id + i);
            if (hov && ui.clicked[0] && idx != i) {
                idx = i;
                ui.clickSound = true;
            }
            ui.textFit(names[i], bx + tw / 2, y + 8, tw - 12, 19, i == idx ? TEXT : hov ? 0xFFDDE2EE : SUB, Ui.CENTER, true);
        }
        ui.rect(x, y + h, w, 1, 0, LINE);
        return idx;
    }

    /** Полоска заполнения (характеристики оружия). */
    public static void bar(Ui ui, String label, float k, float x, float y, float w, int color) {
        ui.textFit(label, x, y, w * 0.42f, 14, SUB, Ui.LEFT, false);
        float bx = x + w * 0.44f, bw = w * 0.56f;
        ui.rect(bx, y + 4, bw, 8, 4, 0x26FFFFFF);
        ui.rect(bx, y + 4, Math.max(8, bw * Math.max(0, Math.min(1, k))), 8, 4, color);
    }

    /** Значок «замок» (закрытое украшение). */
    public static void lock(Ui ui, float cx, float cy, float s, int color) {
        ui.ring(cx, cy - s * 0.35f, s * 0.42f, s * 0.14f, 1f, color);
        ui.rect(cx - s * 0.5f, cy - s * 0.15f, s, s * 0.75f, s * 0.15f, color);
    }

    /** Галочка. */
    public static void check(Ui ui, float cx, float cy, float s, int color) {
        ui.line(cx - s * 0.45f, cy, cx - s * 0.1f, cy + s * 0.35f, s * 0.2f, color);
        ui.line(cx - s * 0.1f, cy + s * 0.35f, cx + s * 0.5f, cy - s * 0.35f, s * 0.2f, color);
    }

    public static float luma(int c) {
        return (((c >> 16) & 255) * 0.299f + ((c >> 8) & 255) * 0.587f + (c & 255) * 0.114f) / 255f;
    }
}
