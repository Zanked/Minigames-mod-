package com.example.miniconsole.bedwars.core;

import java.util.List;

/** Все числа баланса в одном месте. Время — в тиках (20 тиков = 1 секунда), если не сказано иное. */
public final class Balance {
    private Balance() {}

    public static final int TPS = 20;

    // ---- генераторы базы
    public static final int IRON_INTERVAL = 24;   // ~0.8 железа в секунду (с Кузницей быстрее)
    public static final int IRON_CAP = 48;
    public static final int GOLD_INTERVAL = 160;  // золото каждые 8 с
    public static final int GOLD_CAP = 12;
    public static final int FORGE_EMERALD_INTERVAL = 1500; // Кузница III: изумруд на базе каждые 75 с
    public static final int FORGE_EMERALD_CAP = 2;

    /** Множитель скорости генератора базы от уровня Кузницы. */
    public static double forgeMultiplier(int forgeLevel) {
        return switch (forgeLevel) {
            case 0 -> 1.0;
            case 1 -> 1.5;
            case 2, 3 -> 2.0;
            default -> 3.0;
        };
    }

    /** Интервал с учётом множителя, не меньше 1 тика. */
    public static int scaled(int interval, double multiplier) {
        return Math.max(1, (int) Math.round(interval / multiplier));
    }

    // ---- генераторы карты (уровни I, II, III)
    public static final int[] DIAMOND_INTERVAL = {600, 460, 240};
    public static final int DIAMOND_CAP = 4;
    public static final int[] EMERALD_INTERVAL = {1300, 1000, 700};
    public static final int EMERALD_CAP = 2;

    // ---- бой и возрождение
    public static final int RESPAWN_SECONDS = 5;
    public static final int RESPAWN_PROTECTION_TICKS = 60;
    public static final int COMBAT_TAG_TICKS = 200;          // удар в течение 10 с даёт килл за падение в пустоту
    public static final double VOID_DEPTH = 25;              // на сколько ниже поверхности островов начинается «пустота»

    // ---- защищённые зоны (нельзя ставить блоки)
    public static final double SPAWN_PROTECT = 2.0;
    public static final double GENERATOR_PROTECT = 2.5;
    public static final double SHOP_PROTECT = 2.0;
    public static final int BUILD_HEIGHT_ABOVE = 22;         // над поверхностью островов
    public static final int BUILD_DEPTH_BELOW = 20;
    public static final int BUILD_RADIUS = 75;               // от центра карты

    // ---- улучшения базы
    public static final double BASE_RADIUS = 13;             // радиус «своей базы» для Heal Pool и ловушки
    public static final double TRAP_RADIUS = 9;              // враг ближе к кровати — ловушка срабатывает
    public static final int TRAP_EFFECT_TICKS = 160;

    // ---- зелья (длительность в тиках)
    public static final int SPEED_TICKS = 45 * TPS;
    public static final int JUMP_TICKS = 45 * TPS;
    public static final int INVIS_TICKS = 30 * TPS;
    public static final int SLOW_FALL_TICKS = 30 * TPS;

    public static final int FIREBALL_COOLDOWN = 10;
    public static final float FIREBALL_POWER = 2.0f;
    public static final int TNT_FUSE = 52;

    // ---- таймлайн матча (секунды)
    public enum Milestone {
        DIAMOND_II(6 * 60, "Алмазы II"),
        EMERALD_II(12 * 60, "Изумруды II"),
        DIAMOND_III(18 * 60, "Алмазы III"),
        EMERALD_III(24 * 60, "Изумруды III"),
        BEDS_GONE(30 * 60, "Кровати исчезнут"),
        DRAGON_RUSH(40 * 60, "Драконы"),
        GAME_END(50 * 60, "Конец игры");

        public final int second;
        public final String title;

        Milestone(int second, String title) {
            this.second = second;
            this.title = title;
        }

        /** Ближайшее событие после указанной секунды (или null, если всё прошло). */
        public static Milestone next(int second) {
            for (Milestone m : values()) if (m.second > second) return m;
            return null;
        }
    }

    public static int diamondLevel(int second) {
        return second >= Milestone.DIAMOND_III.second ? 2 : second >= Milestone.DIAMOND_II.second ? 1 : 0;
    }

    public static int emeraldLevel(int second) {
        return second >= Milestone.EMERALD_III.second ? 2 : second >= Milestone.EMERALD_II.second ? 1 : 0;
    }

    // ---- случайные события
    public static final int FIRST_EVENT_SECOND = 4 * 60;
    public static final int EVENT_GAP_MIN = 4 * 60;
    public static final int EVENT_GAP_MAX = 6 * 60;

    /** Порядок появления пунктов на табло (без лишних слов, чтобы всё влезало). */
    public static final List<String> TEAM_LETTERS = List.of("Ж", "М", "Р", "Г");

    public static String clock(int seconds) {
        if (seconds < 0) seconds = 0;
        return (seconds / 60) + ":" + (seconds % 60 < 10 ? "0" : "") + (seconds % 60);
    }
}
