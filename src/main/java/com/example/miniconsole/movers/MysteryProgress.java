package com.example.miniconsole.movers;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Прогресс «Тайны особняка»: файл {@code <папка игры>/config/miniconsole/mystery_<uuid>.json}. */
public final class MysteryProgress {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean installed;
    public long playMs;
    public long lastPlayed;
    public boolean sound = true;
    public boolean music = true;

    // ---- выбор в меню
    /** Котиков вместе со мной (4..8). */
    public int players = 8;
    public int level = 1;
    public int fur;
    /** Чувствительность мыши, 0.3..2.5. */
    public float sens = 1.0F;
    public boolean helpSeen;
    /** Режим ночи: 0..7 — как в {@link MysteryGame#MODE_NAMES}, 8 — случайный. */
    public int mode;
    /** Версия списка режимов в сохранении (1 — добавлены весёлые режимы). */
    public int modesVer;
    /** Карта: 0 — особняк, 1 — остров с маяком, 2 — случайная. */
    public int map;

    // ---- статистика
    public int matches;
    public int wins;
    public int killerWins;
    public int detectiveWins;
    public int heroWins;
    public int knocks;
    public int soaks;
    public int coins;
    public int onlineWins;

    // ---- уровень, сундучки, косметика
    public int xp;
    public int chests;
    public int chestPts;
    public java.util.List<Integer> hats = new java.util.ArrayList<>();
    public int hat;
    public java.util.List<Integer> styles = new java.util.ArrayList<>();
    /** Цвет перьев моей подушки. */
    public int style;
    /** Победная фраза-«коронка» и открытые фразы (0 и 1 есть у всех). */
    public int phrase;
    public java.util.List<Integer> phrases = new java.util.ArrayList<>();
    public int sentKiller;
    public int sentSoaks;

    private transient Path file;

    public static MysteryProgress load(Path dir, String key) {
        Path f = dir.resolve("mystery_" + key + ".json");
        MysteryProgress p = null;
        try {
            if (Files.exists(f)) {
                p = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), MysteryProgress.class);
            }
        } catch (Exception ignored) {
            p = null;
        }
        if (p == null) {
            p = new MysteryProgress();
        }
        p.file = f;
        p.players = Math.max(4, Math.min(8, p.players));
        p.sens = Float.isNaN(p.sens) ? 1.0F : Math.max(0.3F, Math.min(2.5F, p.sens));
        if (p.hats == null) {
            p.hats = new java.util.ArrayList<>();
        }
        if (p.phrases == null) {
            p.phrases = new java.util.ArrayList<>();
        }
        if (p.phrase > 1 && !p.phrases.contains(p.phrase)) {
            p.phrase = 0;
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
        if (p.modesVer < 1) {
            // раньше «случайный» стоял пятым — теперь на его месте подушечная битва
            if (p.mode == 5) {
                p.mode = MysteryGame.MODES;
            }
            p.modesVer = 1;
        }
        p.mode = Math.max(0, Math.min(MysteryGame.MODES, p.mode));
        p.map = Math.max(0, Math.min(MysteryView.MAPS_COUNT, p.map));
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
