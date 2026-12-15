package com.example.miniconsole.diner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Прогресс игры BUNNY'S DINER (Мяу Steam): какая ночь следующая, деньги, найденные записки, концовки, статистика и настройки.
 * Хранится у игрока на компьютере в {@code <папка игры>/pcbuildsim/bunny_<uuid>.json}. Всё считает клиент.
 */
public final class BunnyProgress {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int NIGHTS = 5;

    // ---- витрина Steam
    public boolean installed;
    public long playMs;
    public long lastPlayed;

    // ---- настройки
    public boolean sound = true;
    public boolean hints = true;
    public boolean invertY;
    public float sens = 1.0F;

    // ---- прохождение
    public boolean started;
    public int night = 1;          // следующая ночь (1..5); после концовки остаётся 5
    public int money;              // заработано за пройденные ночи
    public boolean finished;       // концовка получена хотя бы раз
    public List<String> notes = new ArrayList<>();
    public List<String> endings = new ArrayList<>();

    // ---- статистика (для достижений)
    public int nightsDone;
    public int served;
    public int burgers;
    public int cleaned;
    public int blackoutsFixed;
    public int scares;
    public int bestNightMoney;
    public int mimicsCaught;
    /** Купленные улучшения (Lore.UPGRADES) — на текущее прохождение. */
    public List<String> upgrades = new ArrayList<>();
    /** В этом прохождении ни одного чужого за столом, ни одного запретного звонка, ни одной ошибки с особыми гостями. */
    public boolean runClean = true;
    public int endlessBest;

    private transient Path file;

    /** Новое прохождение: ночь 1, деньги с нуля. Записки, концовки и статистика остаются. */
    public void newRun() {
        started = true;
        night = 1;
        money = 0;
        upgrades = new ArrayList<>();
        runClean = true;
    }

    public static BunnyProgress load(Path dir, String key) {
        Path f = dir.resolve("bunny_" + key + ".json");
        BunnyProgress p = null;
        try {
            if (Files.exists(f)) {
                p = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), BunnyProgress.class);
            }
        } catch (Exception ignored) {
            p = null;
        }
        if (p == null) {
            p = new BunnyProgress();
        }
        p.file = f;
        p.fix();
        return p;
    }

    /** Чинит null и выход за границы после старых или испорченных файлов. */
    private void fix() {
        if (notes == null) {
            notes = new ArrayList<>();
        }
        if (endings == null) {
            endings = new ArrayList<>();
        }
        if (upgrades == null) {
            upgrades = new ArrayList<>();
        }
        night = Math.max(1, Math.min(NIGHTS, night));
        money = Math.max(0, Math.min(1_000_000, money));
        if (!(sens >= 0.2F && sens <= 3.0F)) {
            sens = 1.0F;
        }
    }

    public void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }
}
