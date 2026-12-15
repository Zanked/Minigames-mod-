package com.example.miniconsole.movers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Прогресс «Хлопушек» : файл {@code <папка игры>/config/miniconsole/boom_<uuid>.json}. */
public final class BoomProgress {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean installed;
    public long playMs;
    public long lastPlayed;
    public boolean sound = true;
    public boolean music = true;

    // ---- выбор в меню
    public int map;
    public int mode;
    public int level = 1;
    public int bots = 3;
    public int fur;

    // ---- статистика
    public int matches;
    public int wins;
    public int onlineWins;
    public int blasted;
    public int crates;
    /** Бит i — побеждал на карте i. */
    public int mapsWon;
    /** Лучшая сложность ботов, на которой была победа (+1); 0 — ещё не побеждал. */
    public int bestLevel;

    // ---- уровень, сундучки, косметика
    public int xp;
    public int chests;
    public int chestPts;
    public java.util.List<Integer> hats = new java.util.ArrayList<>();
    public int hat;
    public java.util.List<Integer> styles = new java.util.ArrayList<>();
    /** Стиль конфетти моих взрывов. */
    public int style;
    public int bestWave;
    public int sentWave;
    public int sentWins;
    /** Напарников-ботов в «Волнах». */
    public int allies = 1;

    private transient Path file;

    public static BoomProgress load(Path dir, String key) {
        Path f = dir.resolve("boom_" + key + ".json");
        BoomProgress p = null;
        try {
            if (Files.exists(f)) {
                p = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), BoomProgress.class);
            }
        } catch (Exception ignored) {
            p = null;
        }
        if (p == null) {
            p = new BoomProgress();
        }
        p.file = f;
        p.map = Math.max(0, Math.min(BoomGame.MAPS - 1, p.map));
        p.mode = Math.max(0, Math.min(BoomGame.MODES - 1, p.mode));
        if (p.hats == null) {
            p.hats = new java.util.ArrayList<>();
        }
        if (p.styles == null) {
            p.styles = new java.util.ArrayList<>();
        }
        p.xp = Math.max(0, p.xp);
        p.chests = Math.max(0, Math.min(99, p.chests));
        if (p.hat != 0 && !p.hats.contains(p.hat)) {
            p.hat = 0;
        }
        if (p.style != 0 && !p.styles.contains(p.style)) {
            p.style = 0;
        }
        p.level = Math.max(0, Math.min(3, p.level));
        p.bots = Math.max(1, Math.min(3, p.bots));
        return p;
    }

    public void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
