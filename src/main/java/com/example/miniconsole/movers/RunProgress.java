package com.example.miniconsole.movers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Прогресс игры «Лапки прочь!» : файл {@code <папка игры>/config/miniconsole/runner_<uuid>.json}. */
public final class RunProgress {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int MISSIONS = 12;

    public boolean installed;
    public long playMs;
    public long lastPlayed;
    public boolean sound = true;
    public boolean music = true;

    // ---- выбор в меню
    public int mode;
    public int map;
    public int level = 1;
    public int fur;
    public int hat;

    // ---- копилка и прокачка (магнит, щит, ракета: 0..3)
    public int fish;
    public int[] ups = new int[3];
    public List<Integer> hats = new ArrayList<>();

    // ---- рекорды и статистика
    public int best;
    public int bestFish;
    public int runs;
    public int totalDistance;
    public int mission;
    public int raceWins;
    public int onlineWins;

    // ---- уровень, сундучки, следы
    public int xp;
    /** Неоткрытые сундучки. */
    public int chests;
    /** Очки до следующего сундучка (за каждые 100 — сундучок). */
    public int chestPts;
    public List<Integer> trails = new ArrayList<>();
    public int trail;
    public int bosses;
    public int secrets;
    public int bestDistance;
    /** Лучший результат, уже отправленный на сервер. */
    public int sentBest;

    private transient Path file;

    public static RunProgress load(Path dir, String key) {
        Path f = dir.resolve("runner_" + key + ".json");
        RunProgress p = null;
        try {
            if (Files.exists(f)) {
                p = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), RunProgress.class);
            }
        } catch (Exception ignored) {
            p = null;
        }
        if (p == null) {
            p = new RunProgress();
        }
        p.file = f;
        if (p.ups == null || p.ups.length != 3) {
            p.ups = new int[3];
        }
        if (p.hats == null) {
            p.hats = new ArrayList<>();
        }
        if (p.trails == null) {
            p.trails = new ArrayList<>();
        }
        p.xp = Math.max(0, p.xp);
        p.chests = Math.max(0, Math.min(99, p.chests));
        p.trail = Math.max(0, Math.min(8, p.trail));
        if (p.trail != 0 && !p.trails.contains(p.trail)) {
            p.trail = 0;
        }
        p.mode = Math.max(0, Math.min(3, p.mode));
        p.map = Math.max(0, Math.min(3, p.map));
        p.level = Math.max(0, Math.min(2, p.level));
        p.mission = Math.max(0, Math.min(MISSIONS - 1, p.mission));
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
