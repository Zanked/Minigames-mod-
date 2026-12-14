package com.example.miniconsole.murder;

import com.example.miniconsole.murder.core.MurderCore.Role;
import com.example.miniconsole.murder.core.MurderDifficulty;

import java.util.UUID;

/** Участник Murder Mystery: игрок или бот. У бота «инвентарь» хранится тут же. */
public final class MurderParticipant {
    public final UUID id;
    public final String name;
    public final boolean bot;
    public final MurderDifficulty difficulty;
    public Role role;
    public Role startRole;

    public boolean alive = true;
    public boolean left;
    public int deathTick = -1;
    public int respawnTicks = -1;          // заражённый ждёт возрождения
    public UUID entityId;                  // текущая сущность бота

    // снаряжение бота (у игрока — настоящий инвентарь)
    public boolean hasBow;
    public int arrows;
    public int arrowCooldown;
    public boolean hasSword;

    // счёт
    public int gold, goldTotal, kills, arrowsShot, arrowsHit;

    public MurderParticipant(UUID id, String name, boolean bot, MurderDifficulty difficulty) {
        this.id = id;
        this.name = name;
        this.bot = bot;
        this.difficulty = difficulty;
    }

    public boolean active() {
        return alive && !left && respawnTicks < 0;
    }
}
