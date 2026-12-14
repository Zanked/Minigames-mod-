package com.example.miniconsole.bedwars.core;

import java.util.EnumMap;
import java.util.Map;

/**
 * Выбор цели бота по «полезности». Каждая цель получает очки от ситуации и роли,
 * побеждает максимум. Текущая цель получает небольшой бонус, чтобы бот не дёргался между делами.
 */
public final class GoalPlanner {
    private GoalPlanner() {}

    public enum Goal {
        FIGHT,       // враг рядом — драться
        RETREAT,     // мало здоровья — домой, есть яблоко
        DEFEND,      // враги у нашей кровати
        FORTIFY,     // достроить защиту кровати
        COLLECT,     // постоять на генераторе
        SHOP,        // сходить в магазин (есть что купить)
        UPGRADE,     // купить командное улучшение
        DIAMONDS,    // сходить за алмазами
        ATTACK_BED,  // идти ломать чужую кровать
        HUNT,        // искать и добивать врагов
        HELP,        // бежать к тиммейту, который позвал на помощь
        MID          // центр карты: изумруды и драки
    }

    public static Map<Goal, Double> score(BotState s, boolean canBuyItem, boolean canBuyUpgrade, Goal current) {
        Map<Goal, Double> m = new EnumMap<>(Goal.class);
        BotRole r = s.role;
        boolean early = s.second < 90;

        // драка: враг близко и виден
        double fight = 0;
        if (s.nearestEnemyVisible && s.nearestEnemyDist < 7) fight = 90 - s.nearestEnemyDist * 4;
        else if (s.nearestEnemyVisible && s.nearestEnemyDist < 14 && r == BotRole.HUNTER) fight = 55;
        m.put(Goal.FIGHT, fight);

        // отступление: мало здоровья и враг рядом, яблок нет
        m.put(Goal.RETREAT, s.health < 7 && s.gapples == 0 && s.nearestEnemyDist < 10 && s.ownBedAlive ? 95.0 : 0.0);

        // защита: враг у кровати
        double defend = s.ownBedAlive && s.enemiesNearOwnBed > 0 ? 80 + 5 * s.enemiesNearOwnBed : 0;
        if (r == BotRole.DEFENDER) defend += 10;
        m.put(Goal.DEFEND, defend);

        // укрепление кровати
        double fortify = 0;
        if (s.ownBedAlive && s.defenseMissing > 0 && s.blocks() >= 4) {
            fortify = r == BotRole.DEFENDER ? 70 : (early ? 25 : 10);
            if (s.bedThreatRecent) fortify += 35; // к нам уже лезли — застраиваемся
        }
        m.put(Goal.FORTIFY, fortify);

        // покупки
        m.put(Goal.SHOP, canBuyItem ? (s.blocks() < 8 ? 75.0 : 50.0) : 0.0);
        m.put(Goal.UPGRADE, canBuyUpgrade ? 70.0 : 0.0); // выше алмазов: накопил — сразу трать

        // сбор ресурсов: когда купить нечего и бот не занят
        double collect = 0;
        if (!canBuyItem) {
            collect = early ? 45 : 20;
            if (r == BotRole.DEFENDER) collect += 15;
            if (s.resourcesAtGenerator) collect += 10;
        }
        // живой игрок не стоит на генераторе вечно: через 15 с — заняться чем-то ещё
        if (current == Goal.COLLECT && s.goalTicks > 300) collect -= 35;
        m.put(Goal.COLLECT, collect);

        // алмазы
        double diamonds = 0;
        if (s.blocks() >= 16 && s.second > 45) {
            diamonds = r == BotRole.ECONOMIST ? 60 : (r == BotRole.DEFENDER ? (s.defenseMissing == 0 ? 30 : 5) : 22);
            diamonds -= Math.min(20, s.diamondIslandDist / 4);
        }
        m.put(Goal.DIAMONDS, diamonds);

        // атака кровати
        double attack = 0;
        if (s.enemyBedsAlive && s.blocks() >= 16) {
            attack = switch (r) {
                case RUSHER -> 68;
                case HUNTER -> 40;
                case ECONOMIST -> s.second > 600 ? 35 : 15;
                case DEFENDER -> s.ownBedAlive ? (s.second > 360 && s.armorTier >= 1 ? 32 : 8) : 50;
            };
            // идём всей командой; защитник присоединяется, только когда кровать уже укреплена и прошло время
            boolean joins = r != BotRole.DEFENDER || (s.defenseMissing == 0 && s.second > 300) || !s.ownBedAlive;
            if (s.teamRush && s.blocks() >= 12 && joins) attack += 45;
            // чем дольше матч, тем агрессивнее (никто не сидит на базе до конца)
            if (s.second > 600) attack += Math.min(40, (s.second - 600) / 15.0);
            if (!s.ownBedAlive) attack += 15;             // терять нечего
            if (s.armorTier == 0 && s.second > 240) attack -= 15; // без брони лезть рано
        }
        m.put(Goal.ATTACK_BED, attack);

        // центр: изумруды, там же самые жаркие драки
        double mid = 0;
        if (s.blocks() >= 16 && s.second > 150 && s.midDist < 900) {
            mid = switch (r) {
                case ECONOMIST -> 50;
                case HUNTER -> 40;
                case DEFENDER -> s.defenseMissing == 0 ? 26 : 0;
                case RUSHER -> 14;
            };
            mid -= Math.min(15, s.midDist / 6);
            if (s.armorTier == 0) mid -= 15;
        }
        m.put(Goal.MID, mid);

        // охота: когда кроватей у врагов нет, или бот — охотник
        double hunt = s.aliveEnemyTeams > 0 ? (s.enemyBedsAlive ? (r == BotRole.HUNTER ? 45 : 12) : 65) : 0;
        if (s.blocks() < 8) hunt -= 20;
        m.put(Goal.HUNT, hunt);

        // приказы тиммейта-человека
        double help = 0;
        switch (s.order) {
            case DEFEND -> {
                if (s.ownBedAlive) {
                    m.merge(Goal.DEFEND, 55.0, Double::sum);
                    if (s.defenseMissing > 0 && s.blocks() >= 4) m.merge(Goal.FORTIFY, 50.0, Double::sum);
                }
            }
            case RUSH -> { if (s.blocks() >= 8 && s.enemyBedsAlive) m.merge(Goal.ATTACK_BED, 45.0, Double::sum); }
            case DIAMONDS -> { if (s.blocks() >= 8) m.merge(Goal.DIAMONDS, 45.0, Double::sum); }
            case HELP -> { if (s.helpDist < 90) help = 88; }
            default -> { }
        }
        m.put(Goal.HELP, help);

        if (current != null) m.merge(current, 8.0, Double::sum); // инерция
        return m;
    }

    public static Goal choose(BotState s, boolean canBuyItem, boolean canBuyUpgrade, Goal current) {
        Goal best = Goal.COLLECT;
        double bestScore = -1;
        for (Map.Entry<Goal, Double> e : score(s, canBuyItem, canBuyUpgrade, current).entrySet()) {
            if (e.getValue() > bestScore) {
                bestScore = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }
}
