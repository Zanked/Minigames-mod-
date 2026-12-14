package com.example.miniconsole.fps.app.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Интерфейс в режиме «нарисуй сразу»: скруглённые панели с мягкими тенями, градиенты, кольца прогресса,
 * картинки и гладкий SDF-текст (один шрифт на всю игру). Координаты — виртуальные пиксели: высота экрана
 * 720 (или ширина не меньше 1100), поэтому вёрстка одинакова на любом разрешении и ничего не «наезжает».
 * Класс не зависит от Minecraft: вершины копятся в массиве, а рисует их {@code UiGl}.
 */
public final class Ui {
    public static final int LEFT = 0, CENTER = 1, RIGHT = 2;
    public static final int MODE_RECT = 0, MODE_TEXT = 1, MODE_GLOW = 2, MODE_IMAGE = 3, MODE_SHADOW = 4, MODE_RING = 5, MODE_FLAT = 6;
    /** Данных на вершину: x, y, u, v (float-биты), цвет, режим|размытие, параметр, полуширина*4, полувысота*4. */
    public static final int VI = 9;

    public final FontData font;
    public float W = 1280, H = 720, scale = 1;
    public int fbW = 1280, fbH = 720;
    public int[] data = new int[VI * 4 * 4096];
    public int verts;

    /** Участок вершин с одной текстурой и одной областью отсечения. */
    public static final class Segment {
        public int start, count, texture;
        public int sx, sy, sw, sh; // отсечение в пикселях буфера (sw<0 — без отсечения)
    }

    public final List<Segment> segments = new ArrayList<>();
    private final Segment[] segPool = new Segment[256];
    private int curTex = 0;
    private int clipX, clipY, clipW = -1, clipH;
    private final float[] clipStack = new float[64];
    private int clipDepth;

    // ввод
    public float mx = -1, my = -1;
    public boolean[] down = new boolean[3], clicked = new boolean[3], released = new boolean[3];
    public float scroll;
    public float dt = 1 / 60f, time;
    public boolean inputBlocked;
    private final Map<String, float[]> anim = new HashMap<>();
    public String hoverSound;
    private String lastHover;
    public String activeSlider;
    /** Виджет нажат в этом кадре — сыграть щелчок. */
    public boolean clickSound;
    /** Новый наведённый элемент — тихий звук. */
    public boolean hoverTick;

    public Ui(FontData font) {
        this.font = font;
    }

    // ---------------------------------------------------------------- кадр

    public void begin(int fbW, int fbH, float dt) {
        this.fbW = fbW;
        this.fbH = fbH;
        scale = fbH / 720f;
        if (fbW / scale < 1100f) scale = fbW / 1100f;
        W = fbW / scale;
        H = fbH / scale;
        verts = 0;
        segments.clear();
        curTex = 0;
        clipW = -1;
        clipDepth = 0;
        this.dt = dt;
        time += dt;
        newSegment();
        String h = hoverSound;
        hoverSound = null;
        hoverTick = h != null && !h.equals(lastHover);
        lastHover = h;
        clickSound = false;
    }

    /** Отпустить одноразовые события ввода (вызывать после отрисовки). */
    public void endInput() {
        for (int i = 0; i < 3; i++) {
            clicked[i] = false;
            released[i] = false;
        }
        scroll = 0;
        if (!down[0]) activeSlider = null;
    }

    private void newSegment() {
        int idx = segments.size();
        Segment s = idx < segPool.length ? segPool[idx] : new Segment();
        if (idx < segPool.length && s == null) s = segPool[idx] = new Segment();
        s.start = verts;
        s.count = 0;
        s.texture = curTex;
        s.sx = clipX;
        s.sy = clipY;
        s.sw = clipW;
        s.sh = clipH;
        segments.add(s);
    }

    private Segment seg() {
        return segments.get(segments.size() - 1);
    }

    private void useTexture(int tex) {
        if (tex == curTex) return;
        curTex = tex;
        if (seg().count == 0) seg().texture = tex;
        else newSegment();
    }

    /** Ограничить рисование прямоугольником (вложенно). */
    public void clip(float x, float y, float w, float h) {
        if (clipDepth * 4 + 4 <= clipStack.length) {
            clipStack[clipDepth * 4] = clipX;
            clipStack[clipDepth * 4 + 1] = clipY;
            clipStack[clipDepth * 4 + 2] = clipW;
            clipStack[clipDepth * 4 + 3] = clipH;
        }
        clipDepth++;
        int x0 = Math.round(x * scale), y0 = Math.round(y * scale), x1 = Math.round((x + w) * scale), y1 = Math.round((y + h) * scale);
        if (clipW >= 0) {
            x0 = Math.max(x0, clipX);
            y0 = Math.max(y0, clipY);
            x1 = Math.min(x1, clipX + clipW);
            y1 = Math.min(y1, clipY + clipH);
        }
        clipX = x0;
        clipY = y0;
        clipW = Math.max(0, x1 - x0);
        clipH = Math.max(0, y1 - y0);
        if (seg().count == 0) {
            seg().sx = clipX; seg().sy = clipY; seg().sw = clipW; seg().sh = clipH;
        } else newSegment();
    }

    public void unclip() {
        if (clipDepth <= 0) return;
        clipDepth--;
        clipX = (int) clipStack[clipDepth * 4];
        clipY = (int) clipStack[clipDepth * 4 + 1];
        clipW = (int) clipStack[clipDepth * 4 + 2];
        clipH = (int) clipStack[clipDepth * 4 + 3];
        if (seg().count == 0) {
            seg().sx = clipX; seg().sy = clipY; seg().sw = clipW; seg().sh = clipH;
        } else newSegment();
    }

    // ---------------------------------------------------------------- вершины

    private void vtx(float x, float y, float u, float v, int argb, int mode, int param, float hw, float hh) {
        if ((verts + 1) * VI > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
        int o = verts * VI;
        data[o] = Float.floatToRawIntBits(x);
        data[o + 1] = Float.floatToRawIntBits(y);
        data[o + 2] = Float.floatToRawIntBits(u);
        data[o + 3] = Float.floatToRawIntBits(v);
        data[o + 4] = argb;
        data[o + 5] = mode;
        data[o + 6] = param;
        data[o + 7] = Math.min(32767, Math.round(hw * 4));
        data[o + 8] = Math.min(32767, Math.round(hh * 4));
        verts++;
        seg().count++;
    }

    /** Четырёхугольник с локальными координатами (для SDF-форм). */
    private void quadLocal(float x0, float y0, float x1, float y1, float lx0, float ly0, float lx1, float ly1,
                           int cTop, int cBot, int mode, int param, float hw, float hh) {
        vtx(x0, y0, lx0, ly0, cTop, mode, param, hw, hh);
        vtx(x0, y1, lx0, ly1, cBot, mode, param, hw, hh);
        vtx(x1, y1, lx1, ly1, cBot, mode, param, hw, hh);
        vtx(x1, y0, lx1, ly0, cTop, mode, param, hw, hh);
    }

    // ---------------------------------------------------------------- фигуры

    public void rect(float x, float y, float w, float h, float r, int argb) {
        rect(x, y, w, h, r, argb, argb);
    }

    /** Скруглённый прямоугольник с вертикальным градиентом. */
    public void rect(float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0 || ((top | bottom) >>> 24) == 0) return;
        useTexture(curTex);
        float hw = w / 2, hh = h / 2;
        r = Math.min(r, Math.min(hw, hh));
        float e = 1.5f; // запас для сглаживания
        quadLocal(x - e, y - e, x + w + e, y + h + e, -hw - e, -hh - e, hw + e, hh + e, top, bottom, MODE_RECT, Math.round(r * 4), hw, hh);
    }

    /** Горизонтальный градиент. */
    public void rectH(float x, float y, float w, float h, float r, int left, int right) {
        if (w <= 0 || h <= 0) return;
        float hw = w / 2, hh = h / 2;
        r = Math.min(r, Math.min(hw, hh));
        int pr = Math.round(r * 4);
        vtx(x, y, -hw, -hh, left, MODE_RECT, pr, hw, hh);
        vtx(x, y + h, -hw, hh, left, MODE_RECT, pr, hw, hh);
        vtx(x + w, y + h, hw, hh, right, MODE_RECT, pr, hw, hh);
        vtx(x + w, y, hw, -hh, right, MODE_RECT, pr, hw, hh);
    }

    /** Мягкая тень/свечение под панелью. */
    public void shadow(float x, float y, float w, float h, float r, float blur, int argb) {
        if (w <= 0 || h <= 0) return;
        float hw = w / 2, hh = h / 2;
        r = Math.min(r, Math.min(hw, hh));
        float e = blur * 1.2f + 1;
        int b = Math.min(4095, Math.round(blur * 4));
        quadLocal(x - e, y - e, x + w + e, y + h + e, -hw - e, -hh - e, hw + e, hh + e, argb, argb, MODE_SHADOW | (b << 3), Math.round(r * 4), hw, hh);
    }

    /** Рамка (обводка) скруглённого прямоугольника. */
    public void outline(float x, float y, float w, float h, float r, float t, int argb) {
        // кольцевая рамка через два прямоугольника не работает с прозрачностью — используем 4 полосы + углы через кольца
        if (w <= 0 || h <= 0) return;
        float rr = Math.min(r, Math.min(w, h) / 2);
        rect(x + rr, y, w - rr * 2, t, 0, argb);
        rect(x + rr, y + h - t, w - rr * 2, t, 0, argb);
        rect(x, y + rr, t, h - rr * 2, 0, argb);
        rect(x + w - t, y + rr, t, h - rr * 2, 0, argb);
        if (rr > 0.5f) {
            arcCorner(x + rr, y + rr, rr, t, 0.75f, argb);
            arcCorner(x + w - rr, y + rr, rr, t, 0f, argb);
            arcCorner(x + w - rr, y + h - rr, rr, t, 0.25f, argb);
            arcCorner(x + rr, y + h - rr, rr, t, 0.5f, argb);
        }
    }

    private void arcCorner(float cx, float cy, float rr, float t, float start, int argb) {
        // четверть кольца: рисуем кольцо в квадрате угла, отсечённое по четверти
        float x0 = start == 0.75f || start == 0.5f ? cx - rr : cx, x1 = x0 + rr;
        float y0 = start == 0.75f || start == 0f ? cy - rr : cy, y1 = y0 + rr;
        int param = 1000;
        vtx(x0, y0, x0 - cx, y0 - cy, argb, MODE_RING, param, rr, t);
        vtx(x0, y1, x0 - cx, y1 - cy, argb, MODE_RING, param, rr, t);
        vtx(x1, y1, x1 - cx, y1 - cy, argb, MODE_RING, param, rr, t);
        vtx(x1, y0, x1 - cx, y0 - cy, argb, MODE_RING, param, rr, t);
    }

    public void circle(float cx, float cy, float r, int argb) {
        rect(cx - r, cy - r, r * 2, r * 2, r, argb);
    }

    /** Кольцо прогресса: от верха по часовой стрелке, progress 0..1. */
    public void ring(float cx, float cy, float r, float thick, float progress, int argb) {
        if (progress <= 0) return;
        float e = 1.5f;
        int param = Math.round(Math.min(1f, progress) * 1000);
        vtx(cx - r - e, cy - r - e, -r - e, -r - e, argb, MODE_RING, param, r, thick);
        vtx(cx - r - e, cy + r + e, -r - e, r + e, argb, MODE_RING, param, r, thick);
        vtx(cx + r + e, cy + r + e, r + e, r + e, argb, MODE_RING, param, r, thick);
        vtx(cx + r + e, cy - r - e, r + e, -r - e, argb, MODE_RING, param, r, thick);
    }

    /** Отрезок со скруглёнными концами. */
    public void line(float x0, float y0, float x1, float y1, float thick, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) return;
        float ux = dx / len, uy = dy / len, nx = -uy, ny = ux;
        float hw = len / 2 + thick / 2, hh = thick / 2;
        float e = 1.2f;
        float ax = hw + e, ay = hh + e;
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        int pr = Math.round(hh * 4);
        vtx(cx - ux * ax - nx * ay, cy - uy * ax - ny * ay, -ax, -ay, argb, MODE_RECT, pr, hw, hh);
        vtx(cx - ux * ax + nx * ay, cy - uy * ax + ny * ay, -ax, ay, argb, MODE_RECT, pr, hw, hh);
        vtx(cx + ux * ax + nx * ay, cy + uy * ax + ny * ay, ax, ay, argb, MODE_RECT, pr, hw, hh);
        vtx(cx + ux * ax - nx * ay, cy + uy * ax - ny * ay, ax, -ay, argb, MODE_RECT, pr, hw, hh);
    }

    /** Треугольник без сглаживания (стрелки, маркеры). */
    public void tri(float ax, float ay, float bx, float by, float cx, float cy, int argb) {
        vtx(ax, ay, 0, 0, argb, MODE_FLAT, 0, 0, 0);
        vtx(bx, by, 0, 0, argb, MODE_FLAT, 0, 0, 0);
        vtx(cx, cy, 0, 0, argb, MODE_FLAT, 0, 0, 0);
        vtx(cx, cy, 0, 0, argb, MODE_FLAT, 0, 0, 0);
    }

    /** Картинка из текстуры (u,v в 0..1). */
    public void image(int texture, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int argb) {
        if (texture <= 0) return;
        useTexture(texture);
        vtx(x, y, u0, v0, argb, MODE_IMAGE, 0, 0, 0);
        vtx(x, y + h, u0, v1, argb, MODE_IMAGE, 0, 0, 0);
        vtx(x + w, y + h, u1, v1, argb, MODE_IMAGE, 0, 0, 0);
        vtx(x + w, y, u1, v0, argb, MODE_IMAGE, 0, 0, 0);
    }

    /** Повёрнутая картинка вокруг центра (стрелки миникарты). */
    public void imageRot(int texture, float cx, float cy, float w, float h, float ang, float u0, float v0, float u1, float v1, int argb) {
        if (texture <= 0) return;
        useTexture(texture);
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        float[][] p = {{-w / 2, -h / 2, u0, v0}, {-w / 2, h / 2, u0, v1}, {w / 2, h / 2, u1, v1}, {w / 2, -h / 2, u1, v0}};
        for (float[] q : p) vtx(cx + q[0] * c - q[1] * s, cy + q[0] * s + q[1] * c, q[2], q[3], argb, MODE_IMAGE, 0, 0, 0);
    }

    // ---------------------------------------------------------------- текст

    private int weight(boolean heavy) {
        return heavy ? 1 : 0;
    }

    public float measure(String s, float size, boolean heavy) {
        if (s == null) return 0;
        int k = weight(heavy);
        float k2 = size / font.base;
        float w = 0, best = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n') {
                best = Math.max(best, w);
                w = 0;
                continue;
            }
            w += font.glyph(k, c).adv * k2;
        }
        return Math.max(best, w);
    }

    public float measure(String s, float size) {
        return measure(s, size, false);
    }

    /**
     * Текст: y — верх строки (размер = кегль). Возвращает ширину. Одна строка, без переносов.
     */
    public float text(String s, float x, float y, float size, int argb, int align, boolean heavy) {
        if (s == null || s.isEmpty() || (argb >>> 24) == 0) return 0;
        float w = measure(s, size, heavy);
        if (align == CENTER) x -= w / 2;
        else if (align == RIGHT) x -= w;
        drawRun(s, x, y, size, argb, heavy, MODE_TEXT, 0, 0);
        return w;
    }

    public float text(String s, float x, float y, float size, int argb) {
        return text(s, x, y, size, argb, LEFT, false);
    }

    /** Текст с мягкой тенью — читается на любом фоне (для HUD). */
    public float textShadow(String s, float x, float y, float size, int argb, int align, boolean heavy) {
        if (s == null || s.isEmpty()) return 0;
        float w = measure(s, size, heavy);
        float xx = align == CENTER ? x - w / 2 : align == RIGHT ? x - w : x;
        int a = (argb >>> 24);
        int sh = ((int) (a * 0.55f) << 24);
        float off = Math.max(1f, size * 0.06f);
        drawRun(s, xx + off * 0.4f, y + off, size, sh, heavy, MODE_GLOW, 70, 22);
        drawRun(s, xx, y, size, argb, heavy, MODE_TEXT, 0, 0);
        return w;
    }

    /** Текст с обводкой (крупные заголовки поверх 3D). */
    public float textOutline(String s, float x, float y, float size, int argb, int outline, int align, boolean heavy) {
        if (s == null || s.isEmpty()) return 0;
        float w = measure(s, size, heavy);
        float xx = align == CENTER ? x - w / 2 : align == RIGHT ? x - w : x;
        drawRun(s, xx, y + size * 0.05f, size, outline, heavy, MODE_GLOW, 110, 4);
        drawRun(s, xx, y, size, argb, heavy, MODE_TEXT, 0, 0);
        return w;
    }

    private void drawRun(String s, float x, float y, float size, int argb, boolean heavy, int mode, int param, int blur) {
        int k = weight(heavy);
        float sc = size / font.base;
        float baseline = y + size * 0.8f;
        float asc = font.ascent[k];
        useTexture(curTex);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            FontData.Glyph g = font.glyph(k, c);
            if (g.w > 0) {
                float gx = x + g.xo * sc, gy = baseline - asc * sc + g.yo * sc;
                float gw = g.w * sc, gh = g.h * sc;
                int m = mode | (blur << 3);
                vtx(gx, gy, g.u0, g.v0, argb, m, param, 0, 0);
                vtx(gx, gy + gh, g.u0, g.v1, argb, m, param, 0, 0);
                vtx(gx + gw, gy + gh, g.u1, g.v1, argb, m, param, 0, 0);
                vtx(gx + gw, gy, g.u1, g.v0, argb, m, param, 0, 0);
            }
            x += g.adv * sc;
        }
    }

    /** Подобрать кегль, чтобы текст влез в ширину (не меньше 72%), иначе обрезать с многоточием. */
    public String fit(String s, float maxW, float size, boolean heavy, float[] outSize) {
        float w = measure(s, size, heavy);
        if (w <= maxW) {
            outSize[0] = size;
            return s;
        }
        float ns = Math.max(size * 0.72f, size * maxW / w);
        outSize[0] = ns;
        if (measure(s, ns, heavy) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && measure(t + "…", ns, heavy) > maxW) t = t.substring(0, t.length() - 1);
        return t.trim() + "…";
    }

    private final float[] fitTmp = new float[1];

    /** Текст, гарантированно помещающийся в ширину maxW (вертикально центрируется в той же строке). */
    public float textFit(String s, float x, float y, float maxW, float size, int argb, int align, boolean heavy) {
        if (s == null || s.isEmpty()) return 0;
        String t = fit(s, maxW, size, heavy, fitTmp);
        float ns = fitTmp[0];
        return text(t, x, y + (size - ns) * 0.5f, ns, argb, align, heavy);
    }

    public float textFitShadow(String s, float x, float y, float maxW, float size, int argb, int align, boolean heavy) {
        if (s == null || s.isEmpty()) return 0;
        String t = fit(s, maxW, size, heavy, fitTmp);
        float ns = fitTmp[0];
        return textShadow(t, x, y + (size - ns) * 0.5f, ns, argb, align, heavy);
    }

    /** Разбить текст на строки по ширине. */
    public List<String> wrapLines(String s, float maxW, float size, boolean heavy) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String para : s.split("\n", -1)) {
            String[] words = para.split(" ");
            StringBuilder line = new StringBuilder();
            for (String w : words) {
                String cand = line.length() == 0 ? w : line + " " + w;
                if (measure(cand, size, heavy) <= maxW || line.length() == 0) {
                    if (line.length() == 0 && measure(w, size, heavy) > maxW) {
                        // очень длинное слово — режем
                        String rest = w;
                        while (!rest.isEmpty()) {
                            int n = rest.length();
                            while (n > 1 && measure(rest.substring(0, n), size, heavy) > maxW) n--;
                            out.add(rest.substring(0, n));
                            rest = rest.substring(n);
                        }
                        continue;
                    }
                    line.setLength(0);
                    line.append(cand);
                } else {
                    out.add(line.toString());
                    line.setLength(0);
                    line.append(w);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    /** Текст с переносами; не больше maxLines строк (последняя — с многоточием). Возвращает высоту. */
    public float wrap(String s, float x, float y, float maxW, float size, float lineH, int argb, int align, boolean heavy, int maxLines) {
        List<String> lines = wrapLines(s, maxW, size, heavy);
        int n = Math.min(lines.size(), maxLines);
        for (int i = 0; i < n; i++) {
            String l = lines.get(i);
            if (i == n - 1 && lines.size() > n) {
                while (l.length() > 1 && measure(l + "…", size, heavy) > maxW) l = l.substring(0, l.length() - 1);
                l = l.trim() + "…";
            }
            text(l, align == CENTER ? x + maxW / 2 : align == RIGHT ? x + maxW : x, y + i * lineH, size, argb, align, heavy);
        }
        return n * lineH;
    }

    // ---------------------------------------------------------------- ввод и анимации

    public boolean hover(float x, float y, float w, float h) {
        return !inputBlocked && mx >= x && my >= y && mx < x + w && my < y + h;
    }

    public boolean click(float x, float y, float w, float h) {
        return clicked[0] && hover(x, y, w, h);
    }

    /** Плавная величина, привязанная к id: стремится к target. */
    public float anim(String id, float target, float speed) {
        float[] a = anim.computeIfAbsent(id, k -> new float[]{target});
        a[0] += (target - a[0]) * Math.min(1f, dt * speed);
        if (Math.abs(target - a[0]) < 0.001f) a[0] = target;
        return a[0];
    }

    public void markHover(String id) {
        hoverSound = id;
    }


    // ---------------------------------------------------------------- цвета

    public static int argb(int a, int rgb) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    public static int alpha(int argb, float k) {
        int a = (int) ((argb >>> 24) * Math.max(0, Math.min(1, k)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int mix(int c1, int c2, float t) {
        t = Math.max(0, Math.min(1, t));
        int a = (int) (((c1 >>> 24) & 255) * (1 - t) + ((c2 >>> 24) & 255) * t);
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int lighten(int c, float t) {
        return mix(c, (c & 0xFF000000) | 0xFFFFFF, t);
    }

    public static int darken(int c, float t) {
        return mix(c, c & 0xFF000000, t);
    }
}
