package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Weapon;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

/** Настройки игры и выбранный облик; хранятся в config/miniconsole/fps_settings.properties. */
public final class Settings {
    // управление
    public float sensitivity = 1.0f;
    public boolean invertY;
    public float fov = 82;
    // звук
    public float master = 0.8f, sfx = 1f, ambient = 0.6f, voice = 1f;
    // графика: 0 — низкое, 1 — среднее, 2 — высокое, 3 — ультра, 4 — своё
    public int preset = 2;
    public int shadows = 2;
    public float renderScale = 1f;
    public boolean fxaa = true, particles = true, showFps;
    // интерфейс
    public int language; // 0 — как в Minecraft, 1 — русский, 2 — английский
    public int crossColor; // индекс палитры
    public float crossSize = 1f, crossGap = 1f;
    public boolean crossDot;
    public boolean botChat = true;
    public float hudScale = 1f;
    // лобби
    public Mode mode = Mode.COMPETITIVE;
    public int difficulty = 1;
    public int allies = 4, enemies = 5;
    public int rounds = 9;
    public boolean blueAttack = true;
    public int team; // 0 синие, 1 красные
    // облик
    public Species species = Species.CAT;
    public int fur, accessory;
    public final Map<Weapon, Integer> skins = new EnumMap<>(Weapon.class);
    public String name = "";

    public static final int[] CROSS_COLORS = {0xFFFFFFFF, 0xFF6CFF9E, 0xFFFFE066, 0xFF6CD6FF, 0xFFFF7AB6};

    public void applyPreset(int p) {
        preset = p;
        switch (p) {
            case 0 -> { shadows = 0; renderScale = 0.6f; fxaa = false; particles = false; }
            case 1 -> { shadows = 1; renderScale = 0.8f; fxaa = true; particles = true; }
            case 2 -> { shadows = 2; renderScale = 1f; fxaa = true; particles = true; }
            case 3 -> { shadows = 2; renderScale = 1.25f; fxaa = true; particles = true; }
            default -> {
            }
        }
    }

    public int skin(Weapon w) {
        return skins.getOrDefault(w, 0);
    }

    public void load(Path file) {
        if (!Files.exists(file)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            return;
        }
        sensitivity = f(p, "sensitivity", sensitivity, 0.05f, 8f);
        invertY = b(p, "invertY", invertY);
        fov = f(p, "fov", fov, 60, 110);
        master = f(p, "master", master, 0, 1);
        sfx = f(p, "sfx", sfx, 0, 1);
        ambient = f(p, "ambient", ambient, 0, 1);
        voice = f(p, "voice", voice, 0, 1);
        preset = i(p, "preset", preset, 0, 4);
        shadows = i(p, "shadows", shadows, 0, 2);
        renderScale = f(p, "renderScale", renderScale, 0.4f, 1.5f);
        fxaa = b(p, "fxaa", fxaa);
        particles = b(p, "particles", particles);
        showFps = b(p, "showFps", showFps);
        language = i(p, "language", language, 0, 2);
        crossColor = i(p, "crossColor", crossColor, 0, CROSS_COLORS.length - 1);
        crossSize = f(p, "crossSize", crossSize, 0.5f, 2f);
        crossGap = f(p, "crossGap", crossGap, 0f, 3f);
        crossDot = b(p, "crossDot", crossDot);
        botChat = b(p, "botChat", botChat);
        hudScale = f(p, "hudScale", hudScale, 0.8f, 1.2f);
        try {
            mode = Mode.valueOf(p.getProperty("mode", mode.name()));
        } catch (IllegalArgumentException ignored) {
        }
        difficulty = i(p, "difficulty", difficulty, 0, 3);
        allies = i(p, "allies", allies, 0, 4);
        enemies = i(p, "enemies", enemies, 1, 5);
        rounds = i(p, "rounds", rounds, 3, 13);
        blueAttack = b(p, "blueAttack", blueAttack);
        team = i(p, "team", team, 0, 1);
        try {
            species = Species.valueOf(p.getProperty("species", species.name()));
        } catch (IllegalArgumentException ignored) {
        }
        fur = i(p, "fur", fur, 0, 3);
        accessory = i(p, "accessory", accessory, 0, 5);
        name = p.getProperty("name", name);
        for (Weapon w : Weapon.values()) {
            String v = p.getProperty("skin." + w.name());
            if (v != null) {
                try {
                    skins.put(w, Math.max(0, Math.min(7, Integer.parseInt(v))));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    public void save(Path file) {
        Properties p = new Properties();
        p.setProperty("sensitivity", String.valueOf(sensitivity));
        p.setProperty("invertY", String.valueOf(invertY));
        p.setProperty("fov", String.valueOf(fov));
        p.setProperty("master", String.valueOf(master));
        p.setProperty("sfx", String.valueOf(sfx));
        p.setProperty("ambient", String.valueOf(ambient));
        p.setProperty("voice", String.valueOf(voice));
        p.setProperty("preset", String.valueOf(preset));
        p.setProperty("shadows", String.valueOf(shadows));
        p.setProperty("renderScale", String.valueOf(renderScale));
        p.setProperty("fxaa", String.valueOf(fxaa));
        p.setProperty("particles", String.valueOf(particles));
        p.setProperty("showFps", String.valueOf(showFps));
        p.setProperty("language", String.valueOf(language));
        p.setProperty("crossColor", String.valueOf(crossColor));
        p.setProperty("crossSize", String.valueOf(crossSize));
        p.setProperty("crossGap", String.valueOf(crossGap));
        p.setProperty("crossDot", String.valueOf(crossDot));
        p.setProperty("botChat", String.valueOf(botChat));
        p.setProperty("hudScale", String.valueOf(hudScale));
        p.setProperty("mode", mode.name());
        p.setProperty("difficulty", String.valueOf(difficulty));
        p.setProperty("allies", String.valueOf(allies));
        p.setProperty("enemies", String.valueOf(enemies));
        p.setProperty("rounds", String.valueOf(rounds));
        p.setProperty("blueAttack", String.valueOf(blueAttack));
        p.setProperty("team", String.valueOf(team));
        p.setProperty("species", species.name());
        p.setProperty("fur", String.valueOf(fur));
        p.setProperty("accessory", String.valueOf(accessory));
        p.setProperty("name", name);
        for (Map.Entry<Weapon, Integer> e : skins.entrySet()) p.setProperty("skin." + e.getKey().name(), String.valueOf(e.getValue()));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "Fluffy Strike settings");
            }
        } catch (IOException ignored) {
        }
    }

    static float f(Properties p, String k, float def, float min, float max) {
        try {
            return Math.max(min, Math.min(max, Float.parseFloat(p.getProperty(k, String.valueOf(def)))));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static int i(Properties p, String k, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(k, String.valueOf(def)))));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static boolean b(Properties p, String k, boolean def) {
        return Boolean.parseBoolean(p.getProperty(k, String.valueOf(def)));
    }
}
