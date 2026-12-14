package com.example.miniconsole.fps.core.game;

/** Режимы игры. */
public enum Mode {
    COMPETITIVE("Соревновательный", "Competitive", "5 на 5, бомба, раунды и экономика", "5v5, bomb, rounds and economy"),
    TDM("Командный бой", "Team Deathmatch", "Возрождение, первые к лимиту убийств", "Respawns, first to the kill limit"),
    FFA("Каждый сам за себя", "Free For All", "Все против всех, больше всех убийств", "Everyone vs everyone, most kills"),
    GUNGAME("Гонка вооружений", "Gun Game", "Новое оружие за каждое убийство", "A new weapon for every kill");

    public final String ru, en, descRu, descEn;

    Mode(String ru, String en, String descRu, String descEn) {
        this.ru = ru;
        this.en = en;
        this.descRu = descRu;
        this.descEn = descEn;
    }

    public String name(boolean ru) {
        return ru ? this.ru : en;
    }

    public String desc(boolean ru) {
        return ru ? descRu : descEn;
    }

    public boolean teams() {
        return this != FFA;
    }

    public boolean respawn() {
        return this != COMPETITIVE;
    }
}
