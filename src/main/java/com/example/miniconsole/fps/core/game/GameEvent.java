package com.example.miniconsole.fps.core.game;

/** Событие для звука, эффектов, ленты убийств и ботов (слух). Пул без лишних аллокаций. */
public final class GameEvent {
    public enum Type {
        SHOT, HIT, KILL, FOOTSTEP, LAND, JUMP, RELOAD, DRY, SWITCH, IMPACT, GRENADE_THROW, GRENADE_BOUNCE, HE_BLAST, FLASH_POP,
        SMOKE_POP, FIRE_START, BOMB_BEEP, BOMB_PLANT_START, BOMB_PLANTED, BOMB_DEFUSE_START, BOMB_DEFUSED, BOMB_EXPLODE,
        ROUND_START, ROUND_END, BUY, PICKUP, DROP, RADIO, CHAT, KNIFE_SWING, HEADSHOT_DING, MONEY, RESPAWN, LEVEL_UP, ARMOR_HIT, TRACER
    }

    public Type type;
    public float x, y, z;
    public int player = -1, other = -1;
    public int a, b;
    public float f;
    public float x2, y2, z2;
    public Weapon weapon;
    public Object data;

    public GameEvent set(Type t, float x, float y, float z, int player) {
        this.type = t;
        this.x = x;
        this.y = y;
        this.z = z;
        this.player = player;
        this.other = -1;
        this.a = this.b = 0;
        this.f = 0;
        this.weapon = null;
        this.data = null;
        return this;
    }
}
