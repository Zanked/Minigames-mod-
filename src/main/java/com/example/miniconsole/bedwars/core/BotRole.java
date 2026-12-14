package com.example.miniconsole.bedwars.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Тактика бота. Роли раздаются так, чтобы в команде был баланс, и меняются по ходу матча. */
public enum BotRole {
    DEFENDER("Защитник"),  // строит защиту кровати, держит базу, ставит ловушки
    RUSHER("Рашер"),       // рано идёт на чужую кровать, TNT и огненные шары
    HUNTER("Охотник"),     // охотится на игроков, лук, золотые яблоки
    ECONOMIST("Фермер");   // алмазы и изумруды, командные улучшения

    public final String title;

    BotRole(String title) {
        this.title = title;
    }

    /**
     * Роли для ботов команды. {@code humans} — сколько в команде живых игроков:
     * если люди есть, боты прикрывают базу и экономику, а атакуют люди.
     */
    public static List<BotRole> assign(int bots, int humans, Random rng) {
        List<BotRole> out = new ArrayList<>();
        BotRole[] order = humans > 0
                ? new BotRole[]{DEFENDER, ECONOMIST, HUNTER, RUSHER}
                : new BotRole[]{DEFENDER, RUSHER, ECONOMIST, HUNTER};
        for (int i = 0; i < bots; i++) out.add(order[i % order.length]);
        // одиночный бот в команде без людей — универсал, начинает с защиты и идёт в атаку
        if (bots == 1 && humans == 0) out.set(0, rng.nextBoolean() ? DEFENDER : RUSHER);
        return out;
    }
}
