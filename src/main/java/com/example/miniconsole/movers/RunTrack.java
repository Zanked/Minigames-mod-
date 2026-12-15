package com.example.miniconsole.movers;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Дорожка «Лапки прочь!»: три полосы, препятствия, рыбки и призы. Строится рядами по мере бега из одного зерна, поэтому
 * у всех участников гонки она одинаковая. Всегда есть «чистая» полоса, которая меняется только на свободную соседнюю:
 * пройти дорогу можно при любом зерне.
 */
final class RunTrack {
    static final int BARRIER = 0;     // низкий заборчик: перепрыгнуть
    static final int BAR = 1;         // перекладина: подкатиться
    static final int BLOCK = 2;       // высокий ящик: обежать
    static final int TRAIN = 3;       // вагон: обежать или забраться по трапу и бежать по крыше
    static final int PILE = 4;        // куча носков от пылесоса-босса: перепрыгнуть или обежать
    static final int ROLLER = 5;      // клубок носков катится навстречу: перепрыгнуть
    static final int DUSTWALL = 6;    // стена пыли (босс): только обежать
    static final int GATE = 7;        // арка секретного прохода: вбежать в неё
    static final int KINDS = 8;

    static final int COIN = 0;
    static final int MAGNET = 1;
    static final int SHIELD = 2;
    static final int ROCKET = 3;
    static final int DOUBLE = 4;
    static final int SOCK = 5;
    static final int BOARD = 6;       // скейт: прыжки выше, один удар не страшен
    static final int YARN = 7;        // клубок: пылесос отвлёкся
    static final int SLOWMO = 8;      // замедление времени
    static final int GOLD = 9;        // золотая рыбка (5 рыбок)
    static final int CHEST = 10;      // сундучок
    static final int BONUSES = 8;     // призы 1..8 выпадают на дорожке

    /** Босс: каждые BOSS_EVERY метров пылесос злится на BOSS_LEN метров (обычных препятствий там нет). */
    static final float BOSS_EVERY = 1000.0F;
    static final float BOSS_LEN = 230.0F;

    static final float LANE = 1.6F;
    static final float ROOF = 1.5F;
    static final float RAMP = 3.4F;
    /** Скорость встречного вагона относительно скорости бегуна. */
    static final float MOVE_K = 0.55F;

    static final class Obstacle {
        int kind;
        int lane;
        float z;
        float len;
        boolean ramp;
        boolean moving;
        int color;
        int id;

        /** Где начало препятствия, когда бегун на расстоянии pz (встречный вагон едет навстречу). */
        float start(float pz) {
            if (!moving) {
                return z;
            }
            return z + Math.max(-12.0F, Math.min(30.0F, (z - pz) * MOVE_K));
        }
    }

    static final class Item {
        int kind;
        int lane;
        float y;
        float z;
        int id;
    }

    final List<Obstacle> obstacles = new ArrayList<>();
    final List<Item> items = new ArrayList<>();
    final int level;
    private final Random rnd;
    private float next = 34.0F;
    private int safe = 1;
    private final float[] busy = new float[3];
    private int ids;
    /** Дорожка гонки заканчивается финишем (0 — бесконечная). */
    float finish;
    private float sinceBonus = 40.0F;
    /** Боссы и секретные проходы (в гонке выключены: у всех участников одна и та же дорожка). */
    boolean special;
    private float secretNext;
    /** Участки без препятствий (секретный проход): пары «от, до». */
    private final List<float[]> calm = new ArrayList<>();

    RunTrack(long seed, int level) {
        this.level = Math.max(0, Math.min(2, level));
        this.rnd = new Random(seed);
        this.secretNext = 380.0F + rnd.nextInt(260);
    }

    /** Идёт ли тут зона босса (z — расстояние). */
    static boolean bossZone(float z) {
        if (z < BOSS_EVERY - 12.0F) {
            return false;
        }
        float k = (z + 12.0F) % BOSS_EVERY;
        return k < BOSS_LEN + 24.0F;
    }

    /** Начало зоны босса номер n (1, 2, ...). */
    static float bossStart(int n) {
        return n * BOSS_EVERY;
    }

    private boolean calmAt(float z) {
        if (special && bossZone(z)) {
            return true;
        }
        for (float[] c : calm) {
            if (z >= c[0] && z <= c[1]) {
                return true;
            }
        }
        return false;
    }

    /** Сделать участок без препятствий: уже построенные убираются (вызывает забег при входе в секретный проход). */
    void makeCalm(float from, float to) {
        calm.add(new float[]{from, to});
        obstacles.removeIf(o -> o.kind != GATE && o.z + o.len >= from && o.z - RAMP <= to);
        items.removeIf(c -> c.z >= from && c.z <= to);
    }

    static float laneX(int lane) {
        return (lane - 1) * LANE;
    }

    /** Скорость бега на расстоянии z: растёт с дистанцией и зависит от сложности. */
    static float speedAt(float z, int level) {
        float from = level == 0 ? 8.5F : level == 1 ? 10.5F : 12.5F;
        float to = level == 0 ? 16.0F : level == 1 ? 21.0F : 26.0F;
        return from + (to - from) * Math.min(1.0F, z / 2200.0F);
    }

    /** Достроить дорогу до расстояния z. */
    void ensure(float z) {
        while (next < z) {
            row(next);
        }
    }

    private void row(float z) {
        float v = speedAt(z, level);
        float gap = Math.max(8.5F, v * (level == 0 ? 1.0F : level == 1 ? 0.82F : 0.68F));
        next = z + gap + rnd.nextFloat() * 3.0F;
        if (finish > 0 && z > finish - 14.0F) {
            return;
        }
        if (calmAt(z)) {
            // в зоне босса и в секретном проходе — только рыбки дугами
            int l = rnd.nextInt(3);
            for (int k = -2; k <= 2; k++) {
                item(COIN, l, z + k * 1.25F, 0.55F);
            }
            for (int i = 0; i < 3; i++) {
                busy[i] = Math.min(busy[i], z - gap);
            }
            return;
        }
        if (special && z >= secretNext && !bossZone(z + 40)) {
            // арка секретного прохода: в свободной полосе, за ней 6 метров пусто
            int l = rnd.nextInt(3);
            if (busy[l] < z - 3.0F) {
                add(GATE, l, z, 0.6F, false, false);
                busy[l] = z + 6.0F;
                secretNext = z + 650.0F + rnd.nextInt(450);
            }
        }
        // чистая полоса переезжает только туда, где давно ничего не стоит
        if (rnd.nextFloat() < 0.4F) {
            int s = safe + (rnd.nextBoolean() ? 1 : -1);
            if (s >= 0 && s < 3 && busy[s] < z - gap) {
                safe = s;
            }
        }
        float density = level == 0 ? 0.5F : level == 1 ? 0.68F : 0.82F;
        sinceBonus += gap;
        int coinLane = safe;
        int safeKind = -1;
        for (int l = 0; l < 3; l++) {
            if (busy[l] >= z - 3.0F) {
                continue;
            }
            float roll = rnd.nextFloat();
            if (l == safe) {
                if (roll < density * 0.6F) {
                    safeKind = rnd.nextBoolean() ? BARRIER : BAR;
                    add(safeKind, l, z, 0.5F, false, false);
                    busy[l] = z + 1.0F;
                }
                continue;
            }
            if (roll > density) {
                continue;
            }
            float pick = rnd.nextFloat();
            if (pick < 0.24F) {
                add(BARRIER, l, z, 0.5F, false, false);
                busy[l] = z + 1.0F;
            } else if (pick < 0.44F) {
                add(BAR, l, z, 0.5F, false, false);
                busy[l] = z + 1.0F;
            } else if (pick < 0.66F) {
                add(BLOCK, l, z, 1.4F, false, false);
                busy[l] = z + 1.4F;
            } else {
                float len = 7.0F + rnd.nextInt(3) * 3.5F;
                boolean moving = z > 220 && rnd.nextFloat() < 0.18F * level + 0.08F;
                boolean ramp = !moving && rnd.nextFloat() < 0.5F;
                float at = ramp ? z + RAMP : z;
                add(TRAIN, l, at, len, ramp, moving);
                busy[l] = at + len + (moving ? 30.0F : 0.0F);
                if (ramp) {
                    for (float c = at + 1.0F; c < at + len - 0.5F; c += 1.6F) {
                        item(COIN, l, c, ROOF + 0.6F);
                    }
                    coinLane = -1;
                }
            }
        }
        // рыбки по чистой полосе: дугой над заборчиком, понизу под перекладиной
        if (coinLane >= 0 && rnd.nextFloat() < 0.75F) {
            for (int k = -2; k <= 2; k++) {
                float y = safeKind == BARRIER ? 1.75F - k * k * 0.28F : safeKind == BAR ? 0.35F : 0.55F;
                item(COIN, coinLane, z + k * 1.25F, y);
            }
        }
        if (sinceBonus > 90.0F && rnd.nextFloat() < 0.5F) {
            sinceBonus = 0;
            int kind = 1 + rnd.nextInt(BONUSES);
            float at = z + gap * 0.5F;
            if (busy[safe] < at - 0.6F) {
                item(kind, safe, at, 0.75F);
            }
        }
    }

    /** Препятствие от босса (или другое добавленное на ходу). */
    Obstacle spawn(int kind, int lane, float z, float len) {
        add(kind, lane, z, len, false, false);
        return obstacles.get(obstacles.size() - 1);
    }

    /** Приз, добавленный на ходу (секретный проход). */
    void spawnItem(int kind, int lane, float z, float y) {
        item(kind, lane, z, y);
    }

    private void add(int kind, int lane, float z, float len, boolean ramp, boolean moving) {
        Obstacle o = new Obstacle();
        o.kind = kind;
        o.lane = lane;
        o.z = z;
        o.len = len;
        o.ramp = ramp;
        o.moving = moving;
        o.color = rnd.nextInt(4);
        o.id = ids++;
        obstacles.add(o);
    }

    private void item(int kind, int lane, float z, float y) {
        Item c = new Item();
        c.kind = kind;
        c.lane = lane;
        c.z = z;
        c.y = y;
        c.id = ids++;
        items.add(c);
    }

    /** Забыть всё далеко позади (в бесконечном забеге список не растёт). */
    void trim(float behind) {
        obstacles.removeIf(o -> o.z + o.len + 40.0F < behind);
        items.removeIf(c -> c.z < behind - 10.0F);
        calm.removeIf(c -> c[1] < behind - 50.0F);
    }
}
