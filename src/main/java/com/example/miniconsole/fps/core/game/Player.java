package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.anim.Species;

/** Участник матча: игрок или бот. Физика, здоровье, броня, деньги, оружие, статистика, анимация. */
public final class Player {
    public static final float WIDTH = 0.64f, HEIGHT = 1.78f, CROUCH_HEIGHT = 1.24f, EYE = 1.62f, CROUCH_EYE = 1.1f;

    public final int id;
    public final String name;
    public final boolean bot;
    public Team.Squad squad;
    public Team side = Team.T;
    public Species species = Species.CAT;
    public int furVariant, accessory;
    public int difficulty = 1; // 0 лёгкие .. 3 эксперт

    // физика
    public float x, y, z, vx, vy, vz;
    public float yaw, pitch;
    public boolean onGround = true, wasOnGround = true;
    public float crouch;        // 0 стоя .. 1 присел
    public float fallStartY;
    public float stepAccum;
    public float speedNow;      // фактическая горизонтальная скорость
    public float spawnProtect;
    public float flashAmount;   // 0..1 ослепление
    public float slowTime;      // «тагинг» после попаданий
    public float inFireTime;

    // жизнь
    public boolean alive;
    public int health = 100, armor;
    public boolean helmet, defuser;
    public int money = 800;
    public float respawnIn;
    public float deathTime;
    public int lastAttacker = -1;
    /** Когда последний раз получил урон (время матча). */
    public float lastHurtTime = -100;
    public float deathYaw;

    // оружие
    public final Slot[] slots = new Slot[5];
    public int current = 2, previous = 1;
    public int he, flash, smoke, fire; // гранаты (fire: молотов/зажигательная)
    public Weapon nadeSel;           // выбранная граната
    public boolean hasBomb;
    public float nextAttack, reloadLeft, switchLeft, throwHold;
    public boolean triggerHeld;
    public int sprayCount;
    public float lastShot = -10;
    public float punchPitch, punchYaw;       // отдача (видимая/для прицела)
    public float zoom;                       // 0 — нет, 1, 2
    public boolean ads;                      // прицеливание (ПКМ) у оружия без оптики
    public float plantProgress, defuseProgress;
    public int gunGameLevel;

    // статистика
    public int kills, deaths, assists, headshots, mvps, score, roundKills, roundDamage;
    public final int[] damageTo = new int[16];

    // анимация (только визуально)
    public float walkPhase, animShoot, animReload, animLand, animJump, animSwitch, animThrow, animKnife;
    public float bodyYaw;

    public Player(int id, String name, boolean bot, Team.Squad squad) {
        this.id = id;
        this.name = name;
        this.bot = bot;
        this.squad = squad;
    }

    /** Оружие в слоте с патронами. */
    public static final class Slot {
        public final Weapon w;
        public int ammo, reserve;
        public int skin;

        public Slot(Weapon w) {
            this.w = w;
            this.ammo = w.mag;
            this.reserve = w.reserve;
        }
    }

    public Slot cur() {
        Slot s = slots[current];
        return s != null ? s : slots[2];
    }

    public Weapon weapon() {
        if (current == 3) {
            Weapon g = grenadeWeapon();
            return g == null ? Weapon.KNIFE : g;
        }
        if (current == 4) return hasBomb ? Weapon.BOMB : Weapon.KNIFE;
        Slot s = cur();
        return s == null ? Weapon.KNIFE : s.w;
    }

    public int count(Weapon w) {
        return switch (w) {
            case HE -> he;
            case FLASH -> flash;
            case SMOKE -> smoke;
            case MOLOTOV, INCENDIARY -> fire;
            default -> 0;
        };
    }

    public Weapon grenadeWeapon() {
        if (nadeSel != null && count(nadeSel) > 0) return nadeSel == Weapon.MOLOTOV || nadeSel == Weapon.INCENDIARY
                ? (side == Team.CT ? Weapon.INCENDIARY : Weapon.MOLOTOV) : nadeSel;
        if (he > 0) return Weapon.HE;
        if (flash > 0) return Weapon.FLASH;
        if (smoke > 0) return Weapon.SMOKE;
        if (fire > 0) return side == Team.CT ? Weapon.INCENDIARY : Weapon.MOLOTOV;
        return null;
    }

    public int grenadeCount() {
        return he + flash + smoke + fire;
    }

    public float height() {
        return HEIGHT - (HEIGHT - CROUCH_HEIGHT) * crouch;
    }

    public float eyeY() {
        return y + EYE - (EYE - CROUCH_EYE) * crouch;
    }

    public boolean enemyOf(Player o) {
        if (o == this) return false;
        if (side == Team.FFA || o.side == Team.FFA) return true;
        return o.squad != squad;
    }

    public void resetRound() {
        punchPitch = punchYaw = 0;
        sprayCount = 0;
        reloadLeft = switchLeft = 0;
        zoom = 0;
        plantProgress = defuseProgress = 0;
        flashAmount = 0;
        roundKills = roundDamage = 0;
        slowTime = 0;
        throwHold = 0;
        java.util.Arrays.fill(damageTo, 0);
    }

    /** Отдать все предметы (смерть / новый матч). */
    public void stripAll() {
        for (int i = 0; i < slots.length; i++) slots[i] = null;
        slots[2] = new Slot(Weapon.KNIFE);
        he = flash = smoke = fire = 0;
        hasBomb = false;
        armor = 0;
        helmet = false;
        defuser = false;
        current = 2;
    }

    public void give(Weapon w) {
        switch (w) {
            case HE -> he = Math.min(1, he + 1);
            case FLASH -> flash = Math.min(2, flash + 1);
            case SMOKE -> smoke = Math.min(1, smoke + 1);
            case MOLOTOV, INCENDIARY -> fire = Math.min(1, fire + 1);
            case KEVLAR -> armor = 100;
            case HELMET -> {
                armor = 100;
                helmet = true;
            }
            case DEFUSER -> defuser = true;
            case BOMB -> hasBomb = true;
            default -> {
                int s = w.cat.slot();
                if (s >= 0) slots[s] = new Slot(w);
            }
        }
    }

    public float speedLimit() {
        Weapon w = weapon();
        float base = w.speed > 0 ? w.speed : 5.8f;
        if (zoom > 0) base *= 0.55f;
        if (ads) base *= 0.78f;
        return base;
    }
}
