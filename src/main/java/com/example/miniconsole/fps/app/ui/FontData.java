package com.example.miniconsole.fps.app.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Метрики SDF-шрифта (Nunito, два начертания: b — основной, h — заголовки). Атлас один, текст выглядит
 * одинаково гладко на любом размере. Неизвестные символы заменяются на «?».
 */
public final class FontData {
    public static final class Glyph {
        public float u0, v0, u1, v1;   // в атласе (0..1)
        public float w, h;             // размер прямоугольника в px атласа
        public float xo, yo, adv;      // смещение от линии надстрочных и ширина шага (px при BASE)
    }

    public int atlasW, atlasH;
    public float base, spread;
    public final float[] ascent = new float[2], descent = new float[2];
    private final Map<Integer, Glyph>[] glyphs;
    private final Glyph[][] fast = new Glyph[2][1280];

    @SuppressWarnings("unchecked")
    public FontData(InputStream in) throws IOException {
        glyphs = new Map[]{new HashMap<>(), new HashMap<>()};
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] t = line.trim().split(" ");
                switch (t[0]) {
                    case "atlas" -> {
                        atlasW = Integer.parseInt(t[1]);
                        atlasH = Integer.parseInt(t[2]);
                        base = Float.parseFloat(t[3]);
                        spread = Float.parseFloat(t[4]);
                    }
                    case "weight" -> {
                        int k = t[1].equals("h") ? 1 : 0;
                        ascent[k] = Float.parseFloat(t[2]);
                        descent[k] = Float.parseFloat(t[3]);
                    }
                    case "g" -> {
                        int k = t[1].equals("h") ? 1 : 0;
                        int cp = Integer.parseInt(t[2]);
                        Glyph g = new Glyph();
                        float px = Float.parseFloat(t[3]), py = Float.parseFloat(t[4]);
                        g.w = Float.parseFloat(t[5]);
                        g.h = Float.parseFloat(t[6]);
                        g.xo = Float.parseFloat(t[7]);
                        g.yo = Float.parseFloat(t[8]);
                        g.adv = Float.parseFloat(t[9]);
                        g.u0 = px / atlasW;
                        g.v0 = py / atlasH;
                        g.u1 = (px + g.w) / atlasW;
                        g.v1 = (py + g.h) / atlasH;
                        glyphs[k].put(cp, g);
                        if (cp < 1280) fast[k][cp] = g;
                    }
                    default -> {
                    }
                }
            }
        }
    }

    public Glyph glyph(int weight, int cp) {
        Glyph g = cp < 1280 ? fast[weight][cp] : glyphs[weight].get(cp);
        if (g == null) {
            if (cp == 'ё') return glyph(weight, 'е');
            if (cp == 'Ё') return glyph(weight, 'Е');
            if (cp == '\t') return fast[weight][' '];
            g = fast[weight]['?'];
        }
        return g;
    }
}
