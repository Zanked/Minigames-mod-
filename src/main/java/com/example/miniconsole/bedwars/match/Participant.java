package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.TeamColor;
import com.example.miniconsole.bedwars.core.BotDifficulty;
import com.example.miniconsole.bedwars.core.BotRole;
import com.example.miniconsole.bedwars.core.BotState;

import java.util.UUID;

/** Участник матча: живой игрок или бот. Хранит то, что переживает смерть (броня, инструменты, счёт). */
public final class Participant {
    public final UUID id;
    public final String name;
    public final boolean bot;
    public final TeamColor team;

    // постоянное снаряжение
    public int armorTier;     // 0 кожа, 1 кольчуга, 2 железо, 3 алмаз
    public int pickTier;      // 0 нет, 1..4
    public int axeTier;
    public boolean shears;

    // состояние
    public boolean eliminated;
    public boolean offline;
    public int respawnTicks = -1;   // >0 — ждёт возрождения
    public int protectionTicks;     // неуязвимость после возрождения

    // счёт
    public int kills, finals, beds, deaths;
    public int streak;                        // убийств подряд без смерти

    // приказ от тиммейта-человека (только для ботов)
    public com.example.miniconsole.bedwars.core.BotState.Order order = com.example.miniconsole.bedwars.core.BotState.Order.NONE;
    public int orderTicks;
    public UUID helpTarget;

    // только для ботов
    public BotRole role;
    public BotDifficulty difficulty;
    public UUID entityId;                     // текущая сущность бота (меняется после возрождения)
    public final BotState botState;           // кошелёк, расходники, уровни снаряжения

    private Participant(UUID id, String name, boolean bot, TeamColor team) {
        this.id = id;
        this.name = name;
        this.bot = bot;
        this.team = team;
        this.botState = bot ? new BotState() : null;
    }

    public static Participant human(UUID id, String name, TeamColor team) {
        return new Participant(id, name, false, team);
    }

    public static Participant bot(String name, TeamColor team, BotRole role, BotDifficulty difficulty) {
        Participant p = new Participant(UUID.randomUUID(), name, true, team);
        p.role = role;
        p.difficulty = difficulty;
        p.botState.role = role;
        return p;
    }

    public boolean alive() {
        return !eliminated && respawnTicks < 0 && !offline;
    }

    /** Цветное имя для чата. */
    public String display() {
        return team.chat + name + "§r";
    }
}
