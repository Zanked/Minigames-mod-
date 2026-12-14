package com.example.miniconsole.bedwars.core;

import java.util.EnumMap;
import java.util.Map;

/**
 * Всё, что бот «знает» о себе и о матче. Заполняется из мира раз в несколько тиков,
 * а решения по нему принимают {@link PurchasePlanner} и {@link GoalPlanner} — чистая логика.
 */
public final class BotState {
    // кошелёк
    public final Map<Currency, Integer> wallet = new EnumMap<>(Currency.class);
    // расходники
    public int wool, endStone, planks, glass, obsidian, ladders;
    public int tnt, fireballs, gapples, pearls, arrows, waterBuckets;
    public int potionsSpeed;
    // снаряжение (уровни: меч 0 дерево..3 алмаз; броня 0 кожа..3 алмаз; кирка/топор 0 нет..4 алмаз; лук 0 нет..3)
    public int swordTier, armorTier, pickTier, axeTier, bowTier;
    public boolean shears;

    // ситуация
    public BotRole role = BotRole.DEFENDER;
    public int second;                  // секунда матча
    public float health = 20;
    public boolean ownBedAlive = true;
    public int defenseMissing;          // сколько блоков защиты кровати ещё не стоит
    public int enemiesNearOwnBed;       // враги в радиусе базы
    public double nearestEnemyDist = 999;
    public boolean nearestEnemyVisible;
    public boolean enemyBedsAlive = true;
    public int aliveEnemyTeams = 3;
    public boolean atHome = true;
    public boolean resourcesAtGenerator;  // на генераторе лежит что-то полезное
    public double diamondIslandDist = 40;
    public double midDist = 999;          // до изумрудов в центре
    public boolean teamRush;              // команда собралась атаковать вместе
    public boolean bedThreatRecent;       // недавно к нашей кровати лезли — надо укрепить

    // приказ от игрока-тиммейта в чате
    public enum Order { NONE, DEFEND, RUSH, HELP, DIAMONDS }
    public Order order = Order.NONE;
    public double helpDist = 999;       // до игрока, который просил помощи
    public int goalTicks;               // сколько тиков бот занят текущей целью

    // командные улучшения
    public final Map<Upgrade, Integer> teamUpgrades = new EnumMap<>(Upgrade.class);

    public BotState() {
        for (Currency c : Currency.values()) wallet.put(c, 0);
        for (Upgrade u : Upgrade.values()) teamUpgrades.put(u, 0);
    }

    public int money(Currency c) {
        return wallet.getOrDefault(c, 0);
    }

    public int blocks() {
        return wool + endStone + planks + glass + obsidian;
    }

    public boolean canAfford(Currency c, int price) {
        return price >= 0 && money(c) >= price;
    }

    public int level(Upgrade u) {
        return teamUpgrades.getOrDefault(u, 0);
    }
}
