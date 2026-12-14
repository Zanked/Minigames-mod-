package com.example.miniconsole.murder.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Правила Murder Mystery без Minecraft: роли, режимы, назначение ролей, условия победы, баланс.
 * Всё тестируется отдельно (MurderTests).
 */
public final class MurderCore {
    private MurderCore() {}

    public enum Role {
        INNOCENT("Невиновный", "Innocent", "§a"),
        DETECTIVE("Детектив", "Detective", "§b"),
        MURDERER("Убийца", "Murderer", "§c"),
        SURVIVOR("Выживший", "Survivor", "§a"),
        INFECTED("Заражённый", "Infected", "§2");

        public final String ru, en, color;

        Role(String ru, String en, String color) {
            this.ru = ru;
            this.en = en;
            this.color = color;
        }

        /** На чьей стороне: true — «хорошие» (невиновные, детективы, выжившие). */
        public boolean good() {
            return this == INNOCENT || this == DETECTIVE || this == SURVIVOR;
        }

        /** Может убивать ближним боем мечом. */
        public boolean killer() {
            return this == MURDERER || this == INFECTED;
        }
    }

    public enum Mode {
        CLASSIC("Classic", "Один убийца и один детектив", 1, 1, 240),
        DOUBLE_UP("Double Up", "Два убийцы и два детектива", 2, 2, 270),
        INFECTION("Infection", "Заражённый заражает остальных", 1, 0, 240);

        public final String title, description;
        public final int murderers, detectives, roundSeconds;

        Mode(String title, String description, int murderers, int detectives, int roundSeconds) {
            this.title = title;
            this.description = description;
            this.murderers = murderers;
            this.detectives = detectives;
            this.roundSeconds = roundSeconds;
        }

        public Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public enum Outcome {
        NONE, INNOCENTS_WIN, MURDERERS_WIN, SURVIVORS_WIN, INFECTED_WIN;

        public boolean goodWon() {
            return this == INNOCENTS_WIN || this == SURVIVORS_WIN;
        }
    }

    /** Случайные роли для {@code n} участников. */
    public static List<Role> assign(int n, Mode mode, Random rng) {
        List<Role> out = new ArrayList<>();
        if (mode == Mode.INFECTION) {
            out.add(Role.INFECTED);
            while (out.size() < n) out.add(Role.SURVIVOR);
        } else {
            int murderers = Math.min(mode.murderers, Math.max(1, n / 4));
            int detectives = Math.min(mode.detectives, Math.max(1, n / 4));
            for (int i = 0; i < murderers; i++) out.add(Role.MURDERER);
            for (int i = 0; i < detectives; i++) out.add(Role.DETECTIVE);
            while (out.size() < n) out.add(Role.INNOCENT);
        }
        Collections.shuffle(out, rng);
        return out;
    }

    /**
     * Итог раунда. {@code good} — живые «хорошие», {@code bad} — живые убийцы/заражённые.
     * Время вышло — побеждают хорошие (если хоть кто-то жив).
     */
    public static Outcome outcome(Mode mode, int good, int bad, boolean timeUp) {
        if (mode == Mode.INFECTION) {
            if (good == 0) return Outcome.INFECTED_WIN;
            if (timeUp) return Outcome.SURVIVORS_WIN;
            return Outcome.NONE;
        }
        if (bad == 0) return Outcome.INNOCENTS_WIN;
        if (good == 0) return Outcome.MURDERERS_WIN;
        if (timeUp) return Outcome.INNOCENTS_WIN;
        return Outcome.NONE;
    }

    /** Числа баланса (время в тиках). */
    public static final class Balance {
        private Balance() {}

        public static final int PREPARE_TICKS = 10 * 20;          // до выдачи меча убийце
        public static final int GOLD_INTERVAL = 50;               // новое золото примерно каждые 2.5 с
        public static final double GOLD_MAX_SHARE = 0.55;         // одновременно лежит золото не больше чем на 55% точек
        public static final int GOLD_FOR_BOW = 10;
        public static final int DETECTIVE_ARROW_COOLDOWN = 100;   // 5 с
        public static final int SURVIVOR_ARROW_COOLDOWN = 50;     // заражение: выжившие стреляют чаще
        public static final int SWORD_THROW_COOLDOWN = 100;       // 5 с
        public static final int SWORD_FLIGHT_TICKS = 30;
        public static final int LAST_MINUTE = 60;                 // секунд до конца — компас убийце
        public static final int INFECTED_RESPAWN = 160;
        public static final int EVENT_FIRST = 50 * 20;
        public static final int EVENT_GAP_MIN = 45 * 20;
        public static final int EVENT_GAP_MAX = 75 * 20;
        public static final int EVENT_MAX = 2;
        public static final int BLACKOUT_TICKS = 12 * 20;
        public static final int GATE_TICKS = 30 * 20;
        public static final int SECRET_OPEN_TICKS = 8 * 20;
        public static final int SECRET_EVENT_TICKS = 40 * 20;
        public static final int TRAP_COOLDOWN = 45 * 20;          // ловушку можно нажать раз в 45 с
        public static final int TRAP_DARK = 7 * 20;
        public static final int TRAP_SLOW = 5 * 20;
        public static final int TRAP_GLOW = 10 * 20;
        public static final int MIN_PLAYERS = 8, MAX_PLAYERS = 12;
    }

    public static String clock(int seconds) {
        if (seconds < 0) seconds = 0;
        return (seconds / 60) + ":" + (seconds % 60 < 10 ? "0" : "") + (seconds % 60);
    }
}
