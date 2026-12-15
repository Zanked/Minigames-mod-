package com.example.miniconsole.movers;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * «Тайна особняка»: Murder Mystery с котиками от первого лица. Чистая логика без Minecraft: роли, движение по особняку,
 * подушка и водомёт, монетки, тайные ходы, укрытия, события грозы. Хозяин матча считает всё, гости присылают свою
 * позицию и нажатия. Снимок состояния для гостей не выдаёт злодея (роль приходит отдельно только ему самому и духам).
 */
final class MysteryGame {
    static final int MAX = 8;

    static final int ROLES = 0;
    static final int PLAY = 1;
    static final int END = 2;

    static final int INNOCENT = 0;
    static final int DETECTIVE = 1;
    static final int KILLER = 2;
    /** Роль скрыта (в снимке для гостей). */
    static final int UNKNOWN = 3;

    static final float ROLE_TIME = 5.0F;
    static final float ROUND = 210.0F;
    static final float HUNT_LEFT = 60.0F;
    static final float END_TIME = 9999.0F;

    static final float EYE = 0.82F;
    static final float WALK = 3.3F;
    static final float SNEAK = 1.6F;
    static final float SPIRIT_SPEED = 6.5F;
    static final float MELEE_RANGE = 1.75F;
    static final float MELEE_CD = 1.2F;
    static final float THROW_CD = 6.0F;
    static final float PILLOW_RETURN = 20.0F;
    static final float GUN_CD = 1.5F;
    static final float GUN_RANGE = 30.0F;
    static final int COINS_FOR_GUN = 10;
    static final int COIN_SLOTS = 14;
    static final float KNOCK_TIME = 2.4F;

    // ---- причины выбывания
    static final int C_PILLOW = 1;
    static final int C_WATER = 2;
    static final int C_OOPS = 3;

    // ---- победа
    static final int W_NONE = 0;
    static final int W_INNOCENTS = 1;
    static final int W_KILLER = 2;
    static final int R_SOAKED = 1;
    static final int R_TIME = 2;
    static final int R_ALL_OUT = 3;
    static final int R_LEFT = 4;

    // ---- события (звуки)
    static final int E_SWING = 1;
    static final int E_KNOCK = 1 << 1;
    static final int E_SHOOT = 1 << 2;
    static final int E_THROW = 1 << 3;
    static final int E_SECRET = 1 << 4;
    static final int E_THUNDER = 1 << 5;
    static final int E_BLACKOUT = 1 << 6;
    static final int E_SLIP = 1 << 7;
    static final int E_GUN_DROP = 1 << 8;
    static final int E_GUN_PICK = 1 << 9;
    static final int E_HUNT = 1 << 10;
    static final int E_END = 1 << 11;
    static final int E_EMOTE = 1 << 12;
    static final int E_SPRINKLER = 1 << 13;
    static final int E_START = 1 << 14;
    static final int E_PILLOW_BACK = 1 << 15;
    static final int E_FLASH = 1 << 16;
    static final int E_SOAK = 1 << 17;
    static final int E_JUMP = 1 << 18;

    // ---- лента событий
    static final int F_KNOCK = 1;        // a выбит подушкой
    static final int F_SOAKED = 2;       // a (злодей) промок от b
    static final int F_OOPS = 3;         // a облил невинного b и выбыл сам
    static final int F_GUN_DROP = 4;     // водомёт детектива выпал
    static final int F_GUN_PICK = 5;     // a подобрал водомёт
    static final int F_COIN_GUN = 6;     // a собрал монетки на водомёт
    static final int F_HUNT = 7;
    static final int F_BLACKOUT = 8;
    static final int F_LEFT = 9;         // a вышел, играет бот
    static final int F_SPRINKLER = 10;
    static final int F_MISS = 11;        // невинный b облит водой (одноразовый водомёт) — только для хозяина выстрела

    // ---- эффекты (для картинки)
    static final int X_BEAM = 1;
    static final int X_FEATHERS = 2;
    static final int X_SPLASH = 3;
    static final int X_POOF = 4;
    static final int X_SLIP = 5;

    static final String[] EMOTES = {"Привет!", "Танцую!", "Хм...", "Это он!"};

    static final class Player {
        boolean here;
        boolean bot;
        String name = "";
        int fur;
        int hat;
        int level;
        int style;
        int role;
        boolean alive = true;
        boolean spirit;
        float knockT;
        int cause;
        int knockedBy = -1;
        final MysteryMap.Body b = new MysteryMap.Body();
        float yaw;
        float pitch;
        /** Подскок прыжка над полом. */
        float jy;
        float vy;
        float vx;
        float vz;
        boolean sneak;
        boolean moving;
        float walk;
        // ввод
        float inF;
        float inS;
        boolean inSneak;
        boolean inJump;
        boolean inUp;
        boolean inDown;
        boolean wantAttack;
        boolean wantThrow;
        boolean wantAct;
        int wantEmote = -1;
        // снаряжение
        int coins;
        int coinsTotal;
        boolean gun;
        boolean oneShot;
        boolean pillow;
        float atkCd;
        float throwCd;
        float gunCd;
        float swingT;
        float shotT;
        float slipT;
        float slipCd;
        float wetT;
        int emote = -1;
        float emoteT;
        int pointAt = -1;
        boolean hidden;
        int kills;
        boolean tookGun;
        int stars;
        int warp;
        // место выбывания
        float dx;
        float dy;
        float dz;
        float dyaw;
        int dl;
        float spiritY;
        /** Гость: сколько времени молчит. */
        float silent;
        /** Последняя скорость (для упреждения бота). */
        float lastVx;
        float lastVz;

        boolean armed() {
            return gun || oneShot;
        }

        float eyeY() {
            return spirit ? spiritY : b.y + jy + EYE * (sneak ? 0.8F : 1.0F);
        }
    }

    static final class Fx {
        int id;
        int type;
        int who = -1;
        float x;
        float y;
        float z;
        float x2;
        float y2;
        float z2;
        float t;
    }

    static final class Feed {
        int id;
        int type;
        int a;
        int b;
        float t;
    }

    final MysteryMap map;
    final Player[] players = new Player[MAX];
    final Random rnd;
    int phase = ROLES;
    float phaseT;
    float time;
    int events;
    int winner = W_NONE;
    int winReason;
    boolean hunt;
    float blackoutT;
    float flashT;
    float sprinklerT;
    float sprinklerOn;
    private float lightningIn = 8.0F;
    private float thunderIn = -1;
    private float blackoutAt;
    private float blackoutAt2;
    private float coinT;
    final int[] coins = new int[COIN_SLOTS];
    // подушка-снаряд
    int pillowState;           // 0 — у злодея, 1 — летит, 2 — лежит
    float px;
    float py;
    float pz;
    float pvx;
    float pvy;
    float pvz;
    float pillowT;
    /** Номер броска (чтобы свидетель замечал бросок один раз). */
    int pillowT0;
    int pillowLvl = 1;
    // выпавший водомёт детектива
    boolean gunDropped;
    float gx;
    float gy;
    float gz;
    int gl;
    final List<Fx> fx = new ArrayList<>();
    final List<Feed> feed = new ArrayList<>();
    private int nextId = 1;
    int greenRoom = -1;
    int killer = -1;
    int detective = -1;

    MysteryGame(MysteryMap map, long seed) {
        this.map = map;
        this.rnd = new Random(seed);
        for (int i = 0; i < MAX; i++) {
            players[i] = new Player();
        }
        for (int r = 0; r < map.rooms.size(); r++) {
            if (map.rooms.get(r).style == MysteryMap.S_GREEN) {
                greenRoom = r;
            }
        }
        java.util.Arrays.fill(coins, -1);
        java.util.Arrays.fill(knownRole, UNKNOWN);
    }

    /** Выбивания подушкой: для ботов-свидетелей. */
    static final class Knock {
        int id;
        int by;
        int victim;
        float x;
        float z;
        int lvl;
    }

    final List<Knock> knocks = new ArrayList<>();

    void add(int slot, String name, boolean bot, int fur, int hat) {
        Player p = players[slot];
        p.here = true;
        p.bot = bot;
        p.name = name;
        p.fur = fur;
        p.hat = hat;
    }

    int count() {
        int n = 0;
        for (Player p : players) {
            n += p.here ? 1 : 0;
        }
        return n;
    }

    /** Новый раунд: роли, места, монетки. */
    void start() {
        List<Integer> in = new ArrayList<>();
        for (int i = 0; i < MAX; i++) {
            if (players[i].here) {
                in.add(i);
            }
        }
        java.util.Collections.shuffle(in, rnd);
        killer = in.isEmpty() ? -1 : in.get(0);
        detective = in.size() > 1 ? in.get(1) : -1;
        List<float[]> spots = new ArrayList<>(map.spawns);
        java.util.Collections.shuffle(spots, rnd);
        int k = 0;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            p.role = i == killer ? KILLER : i == detective ? DETECTIVE : INNOCENT;
            p.alive = true;
            p.spirit = false;
            p.knockT = 0;
            p.cause = 0;
            p.knockedBy = -1;
            float[] s = spots.get(k++ % spots.size());
            p.b.lvl = (int) s[0];
            p.b.x = s[1];
            p.b.z = s[2];
            p.b.y = MysteryMap.base(p.b.lvl);
            p.yaw = (float) Math.atan2(23.5F - p.b.x, 20.5F - p.b.z) + (rnd.nextFloat() - 0.5F) * 0.6F;
            p.pitch = 0;
            p.jy = 0;
            p.vy = 0;
            p.vx = 0;
            p.vz = 0;
            p.coins = 0;
            p.coinsTotal = 0;
            p.gun = p.role == DETECTIVE;
            p.oneShot = false;
            p.pillow = p.role == KILLER;
            p.atkCd = 0;
            p.throwCd = 0;
            p.gunCd = 0;
            p.slipT = 0;
            p.wetT = 0;
            p.emote = -1;
            p.emoteT = 0;
            p.kills = 0;
            p.tookGun = false;
            p.stars = 0;
            p.warp++;
        }
        phase = ROLES;
        phaseT = ROLE_TIME;
        time = 0;
        winner = W_NONE;
        hunt = false;
        pillowState = 0;
        gunDropped = false;
        java.util.Arrays.fill(coins, -1);
        for (int i = 0; i < 10; i++) {
            spawnCoin(i);
        }
        knocks.clear();
        shots.clear();
        fx.clear();
        feed.clear();
        coinT = 0;
        blackoutAt = 50 + rnd.nextFloat() * 50;
        blackoutAt2 = 120 + rnd.nextFloat() * 40;
        sprinklerT = 30 + rnd.nextFloat() * 25;
        sprinklerOn = 0;
        lightningIn = 6 + rnd.nextFloat() * 6;
        events |= E_START;
    }

    private void spawnCoin(int slot) {
        for (int tries = 0; tries < 40; tries++) {
            int c = map.coinCells[rnd.nextInt(map.coinCells.length)];
            boolean busy = false;
            for (int o : coins) {
                busy |= o == c;
            }
            if (!busy) {
                coins[slot] = c;
                return;
            }
        }
    }

    // ------------------------------------------------------------------ шаг
    void tick(float dt) {
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (p.bot || !remote[i]) {
                move(p, dt);
            }
            timers(p, dt);
        }
        tickFx(dt);
        if (phase == ROLES) {
            phaseT -= dt;
            for (Player p : players) {
                p.wantAttack = false;
                p.wantThrow = false;
            }
            actions();
            if (phaseT <= 0) {
                phase = PLAY;
                time = 0;
            }
            return;
        }
        if (phase == END) {
            phaseT += dt;
            for (Player p : players) {
                p.wantAttack = false;
                p.wantThrow = false;
                p.wantAct = false;
            }
            actions();
            return;
        }
        time += dt;
        if (!hunt && ROUND - time <= HUNT_LEFT) {
            hunt = true;
            events |= E_HUNT;
            feed(F_HUNT, -1, -1);
        }
        weather(dt);
        coinsTick(dt);
        actions();
        shotsTick(dt);
        pillowTick(dt);
        pickups();
        checkWin();
    }

    /** Гости двигают себя сами: хозяин только проверяет присланную позицию. */
    final boolean[] remote = new boolean[MAX];

    private void timers(Player p, float dt) {
        p.atkCd = Math.max(0, p.atkCd - dt);
        p.throwCd = Math.max(0, p.throwCd - dt);
        p.gunCd = Math.max(0, p.gunCd - dt);
        p.swingT = Math.max(0, p.swingT - dt);
        p.shotT = Math.max(0, p.shotT - dt);
        p.slipCd = Math.max(0, p.slipCd - dt);
        p.wetT = Math.max(0, p.wetT - dt);
        if (p.emoteT > 0) {
            p.emoteT -= dt;
            if (p.emoteT <= 0) {
                p.emote = -1;
                p.pointAt = -1;
            }
        }
        if (!p.alive && !p.spirit) {
            p.knockT += dt;
            if (p.knockT >= KNOCK_TIME) {
                p.spirit = true;
                p.spiritY = p.dy + 1.6F;
                p.b.x = p.dx;
                p.b.z = p.dz;
                p.b.y = p.dy;
                p.b.lvl = p.dl;
                p.warp++;
            }
        }
        if (p.alive) {
            int c = cellOf(p);
            p.hidden = c >= 0 && map.hide[c] && (p.sneak || !p.moving) && p.jy < 0.05F;
        } else {
            p.hidden = false;
        }
    }

    private int cellOf(Player p) {
        int x = (int) Math.floor(p.b.x);
        int z = (int) Math.floor(p.b.z);
        if (!MysteryMap.inside(x, z)) {
            return -1;
        }
        return MysteryMap.idx(p.b.lvl, x, z);
    }

    /** Движение одного котика (хозяин — свои и ботов, гость — только себя). */
    void move(Player p, float dt) {
        if (!p.alive && !p.spirit) {
            p.moving = false;
            return;
        }
        float sy = (float) Math.sin(p.yaw);
        float cy = (float) Math.cos(p.yaw);
        float f = Math.max(-1, Math.min(1, p.inF));
        float s = Math.max(-1, Math.min(1, p.inS));
        float len = (float) Math.sqrt(f * f + s * s);
        if (len > 1) {
            f /= len;
            s /= len;
        }
        // вправо от взгляда: (cos yaw, -sin yaw)
        float wx = sy * f + cy * s;
        float wz = cy * f - sy * s;
        if (p.spirit) {
            float sp = SPIRIT_SPEED * (p.inSneak ? 0.5F : 1.0F);
            p.b.x = Math.max(-4, Math.min(MysteryMap.W + 4, p.b.x + wx * sp * dt));
            p.b.z = Math.max(-4, Math.min(MysteryMap.D + 4, p.b.z + wz * sp * dt));
            float up = (p.inUp ? 1 : 0) - (p.inDown ? 1 : 0);
            p.spiritY = Math.max(-2.5F, Math.min(9.5F, p.spiritY + up * sp * 0.7F * dt));
            p.b.lvl = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(p.spiritY / MysteryMap.H) + 1));
            p.moving = len > 0.1F;
            p.walk += dt * 6;
            return;
        }
        p.sneak = p.inSneak;
        if (p.slipT > 0) {
            // поскользнулся: едет сам, без управления
            p.slipT -= dt;
            float k = Math.max(0, p.slipT);
            map.move(p.b, p.vx * dt * k, p.vz * dt * k);
            p.moving = true;
            p.walk += dt * 14;
            gravity(p, dt);
            return;
        }
        float speed = p.sneak ? SNEAK : WALK;
        if (p.role == KILLER && hunt) {
            speed *= 1.15F;
        }
        if (p.wetT > 0) {
            speed *= 0.85F;
        }
        float tx = wx * speed;
        float tz = wz * speed;
        float acc = Math.min(1, dt * 14);
        p.vx += (tx - p.vx) * acc;
        p.vz += (tz - p.vz) * acc;
        float ox = p.b.x;
        float oz = p.b.z;
        map.move(p.b, p.vx * dt, p.vz * dt);
        float moved = (float) Math.hypot(p.b.x - ox, p.b.z - oz);
        p.lastVx = (p.b.x - ox) / Math.max(1.0E-4F, dt);
        p.lastVz = (p.b.z - oz) / Math.max(1.0E-4F, dt);
        p.moving = moved > dt * 0.5F;
        p.walk += moved * 4.0F;
        if (p.inJump && p.jy <= 0.001F && p.vy <= 0) {
            p.vy = 4.2F;
            events |= E_JUMP;
        }
        p.inJump = false;
        gravity(p, dt);
        // лужа: на бегу — шлёп!
        int c = cellOf(p);
        if (c >= 0 && map.puddle[c] && !p.sneak && p.jy < 0.05F && p.slipCd <= 0 && moved > dt * WALK * 0.6F) {
            p.slipT = 1.1F;
            p.slipCd = 2.5F;
            float m = (float) Math.hypot(p.vx, p.vz);
            p.vx = p.vx / Math.max(0.01F, m) * 4.5F;
            p.vz = p.vz / Math.max(0.01F, m) * 4.5F;
            events |= E_SLIP;
            addFx(X_SLIP, p.b.x, p.b.y + 0.1F, p.b.z, 0, 0, 0);
        }
    }

    private void gravity(Player p, float dt) {
        if (p.jy > 0 || p.vy > 0) {
            p.vy -= 14.0F * dt;
            p.jy += p.vy * dt;
            if (p.jy <= 0) {
                p.jy = 0;
                p.vy = 0;
            }
        }
    }

    // ------------------------------------------------------------------ действия
    private void actions() {
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (p.wantEmote >= 0) {
                if (p.alive || p.spirit) {
                    p.emote = p.wantEmote;
                    p.emoteT = 2.6F;
                    p.pointAt = p.wantEmote == 3 ? lookTarget(i, 25) : -1;
                    events |= E_EMOTE;
                }
                p.wantEmote = -1;
            }
            if (p.wantAct) {
                p.wantAct = false;
                act(i);
            }
            if (p.wantAttack) {
                p.wantAttack = false;
                if (p.alive && phase == PLAY) {
                    if (p.role == KILLER && p.pillow) {
                        melee(i);
                    } else if (p.armed()) {
                        shoot(i);
                    }
                }
            }
            if (p.wantThrow) {
                p.wantThrow = false;
                if (p.alive && phase == PLAY && p.role == KILLER && p.pillow && p.throwCd <= 0) {
                    throwPillow(i);
                }
            }
        }
    }

    /** E: тайный ход рядом (камин, шкаф) или дух дует перьями. */
    private void act(int i) {
        Player p = players[i];
        if (p.spirit) {
            addFx(X_POOF, p.b.x + (float) Math.sin(p.yaw) * 0.8F, p.spiritY - 0.2F, p.b.z + (float) Math.cos(p.yaw) * 0.8F, 0, 0, 0);
            return;
        }
        if (!p.alive || p.slipT > 0) {
            return;
        }
        int s = secretNear(p);
        if (s >= 0) {
            int to = map.secret[s];
            p.b.lvl = MysteryMap.lvlOf(to);
            p.b.x = MysteryMap.xOf(to) + 0.5F;
            p.b.z = MysteryMap.zOf(to) + 0.5F;
            p.b.y = MysteryMap.base(p.b.lvl);
            p.yaw = map.secretYaw[s];
            p.vx = 0;
            p.vz = 0;
            p.jy = 0;
            p.warp++;
            events |= E_SECRET;
            addFx(X_POOF, p.b.x, p.b.y + 0.5F, p.b.z, 0, 0, 0);
        }
    }

    /** Клетка тайного хода, к которой можно шагнуть (рядом и почти перед носом). */
    int secretNear(Player p) {
        int x = (int) Math.floor(p.b.x);
        int z = (int) Math.floor(p.b.z);
        int best = -1;
        float bd = 1.35F;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (Math.abs(dx) + Math.abs(dz) != 1 || !MysteryMap.inside(x + dx, z + dz)) {
                    continue;
                }
                int c = MysteryMap.idx(p.b.lvl, x + dx, z + dz);
                if (map.secret[c] < 0) {
                    continue;
                }
                float d = (float) Math.hypot(x + dx + 0.5F - p.b.x, z + dz + 0.5F - p.b.z);
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
        }
        return best;
    }

    /** Подходящее укрытие (клетка под ногами). */
    boolean onHideSpot(Player p) {
        int c = cellOf(p);
        return c >= 0 && map.hide[c];
    }

    /** Кто прямо перед прицелом (для «Это он!»). */
    int lookTarget(int i, float range) {
        Player p = players[i];
        float ex = p.b.x;
        float ey = p.eyeY();
        float ez = p.b.z;
        float cp = (float) Math.cos(p.pitch);
        float dx = (float) Math.sin(p.yaw) * cp;
        float dy = -(float) Math.sin(p.pitch);
        float dz = (float) Math.cos(p.yaw) * cp;
        int best = -1;
        float bestA = 0.2F;
        for (int j = 0; j < MAX; j++) {
            Player q = players[j];
            if (j == i || !q.here || !q.alive) {
                continue;
            }
            float qx = q.b.x - ex;
            float qy = q.b.y + 0.5F - ey;
            float qz = q.b.z - ez;
            float d = (float) Math.sqrt(qx * qx + qy * qy + qz * qz);
            if (d > range || d < 0.1F) {
                continue;
            }
            float ang = (float) Math.acos(Math.max(-1, Math.min(1, (qx * dx + qy * dy + qz * dz) / d)));
            if (ang < bestA && clear(ex, ey, ez, q.b.x, q.b.y + 0.5F, q.b.z)) {
                bestA = ang;
                best = j;
            }
        }
        return best;
    }

    private void melee(int i) {
        Player p = players[i];
        if (p.atkCd > 0) {
            return;
        }
        p.atkCd = MELEE_CD;
        p.swingT = 0.4F;
        events |= E_SWING;
        float fx = (float) Math.sin(p.yaw);
        float fz = (float) Math.cos(p.yaw);
        int best = -1;
        float bd = MELEE_RANGE;
        for (int j = 0; j < MAX; j++) {
            Player q = players[j];
            if (j == i || !q.here || !q.alive) {
                continue;
            }
            float dx = q.b.x - p.b.x;
            float dz = q.b.z - p.b.z;
            float d = (float) Math.hypot(dx, dz);
            if (d > bd || Math.abs(q.b.y - p.b.y) > 1.0F) {
                continue;
            }
            float dot = d < 0.01F ? 1 : (dx * fx + dz * fz) / d;
            if (dot < 0.45F && d > 0.6F) {
                continue;
            }
            if (!clear(p.b.x, p.b.y + 0.5F, p.b.z, q.b.x, q.b.y + 0.5F, q.b.z)) {
                continue;
            }
            bd = d;
            best = j;
        }
        if (best >= 0) {
            knock(best, i, C_PILLOW);
        }
    }

    private void throwPillow(int i) {
        Player p = players[i];
        p.pillow = false;
        p.swingT = 0.35F;
        pillowState = 1;
        pillowT = 0;
        pillowT0 = nextId++;
        float cp = (float) Math.cos(p.pitch);
        float dx = (float) Math.sin(p.yaw) * cp;
        float dy = -(float) Math.sin(p.pitch);
        float dz = (float) Math.cos(p.yaw) * cp;
        px = p.b.x + dx * 0.3F;
        py = p.eyeY() - 0.1F;
        pz = p.b.z + dz * 0.3F;
        pvx = dx * 15;
        pvy = dy * 15 + 1.5F;
        pvz = dz * 15;
        pillowLvl = p.b.lvl;
        events |= E_THROW;
    }

    private void pillowTick(float dt) {
        if (pillowState == 0 || killer < 0) {
            return;
        }
        Player k = players[killer];
        pillowT += dt;
        if (pillowState == 1) {
            int steps = 4;
            for (int s = 0; s < steps; s++) {
                float h = dt / steps;
                float nx = px + pvx * h;
                float ny = py + pvy * h;
                float nz = pz + pvz * h;
                pvy -= 7.0F * h;
                for (int j = 0; j < MAX; j++) {
                    Player q = players[j];
                    if (j == killer || !q.here || !q.alive) {
                        continue;
                    }
                    if (Math.hypot(q.b.x - nx, q.b.z - nz) < 0.45F && ny > q.b.y - 0.1F && ny < q.b.y + 1.05F) {
                        knock(j, killer, C_PILLOW);
                        land(px, py, pz);
                        return;
                    }
                }
                if (solid(nx, ny, nz) || pillowT > 3) {
                    land(px, py, pz);
                    return;
                }
                px = nx;
                py = ny;
                pz = nz;
            }
        } else if (pillowState == 2 && (pillowT > PILLOW_RETURN || !k.alive)) {
            // волшебная подушка возвращается сама
            pillowState = 0;
            k.pillow = k.alive;
            events |= E_PILLOW_BACK;
        }
    }

    /** Подушка упала: на ближайшую клетку пола, куда злодей может дойти. */
    private void land(float x, float y, float z) {
        int l = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(y / MysteryMap.H) + 1));
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        int bestC = -1;
        float bd = 99;
        for (int ll = l; ll >= Math.max(0, l - 1) && bestC < 0; ll--) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int cx = xi + dx;
                    int cz = zi + dz;
                    if (!map.walkable(ll, cx, cz)) {
                        continue;
                    }
                    float d = (float) Math.hypot(cx + 0.5F - x, cz + 0.5F - z);
                    if (d < bd) {
                        bd = d;
                        bestC = MysteryMap.idx(ll, cx, cz);
                    }
                }
            }
        }
        if (bestC < 0) {
            pillowState = 0;
            players[killer].pillow = true;
            events |= E_PILLOW_BACK;
            return;
        }
        pillowState = 2;
        pillowT = 0;
        pillowLvl = MysteryMap.lvlOf(bestC);
        px = MysteryMap.xOf(bestC) + 0.5F;
        pz = MysteryMap.zOf(bestC) + 0.5F;
        float s = map.surface(pillowLvl, MysteryMap.xOf(bestC), MysteryMap.zOf(bestC), px, pz);
        py = Float.isNaN(s) ? MysteryMap.base(pillowLvl) : s;
        addFx(X_FEATHERS, px, py + 0.2F, pz, 0, 0, 0);
        fx.get(fx.size() - 1).who = killer;
    }

    /** Струя воды — летящая капля (от неё можно увернуться). */
    static final class Shot {
        int id;
        int owner;
        float x;
        float y;
        float z;
        float vx;
        float vy;
        float vz;
        float t;
        boolean single;
    }

    static final float SHOT_SPEED = 24.0F;
    final List<Shot> shots = new ArrayList<>();

    private void shoot(int i) {
        Player p = players[i];
        if (p.gunCd > 0) {
            return;
        }
        p.gunCd = GUN_CD;
        p.shotT = 0.3F;
        events |= E_SHOOT;
        float cp = (float) Math.cos(p.pitch);
        float dx = (float) Math.sin(p.yaw) * cp;
        float dy = -(float) Math.sin(p.pitch);
        float dz = (float) Math.cos(p.yaw) * cp;
        Shot sh = new Shot();
        sh.id = nextId++;
        sh.owner = i;
        sh.x = p.b.x;
        sh.y = p.eyeY() - 0.08F;
        sh.z = p.b.z;
        sh.vx = dx * SHOT_SPEED;
        sh.vy = dy * SHOT_SPEED;
        sh.vz = dz * SHOT_SPEED;
        sh.single = !p.gun && p.oneShot;
        if (sh.single) {
            p.oneShot = false;
        }
        shots.add(sh);
    }

    private void shotsTick(float dt) {
        for (int k = shots.size() - 1; k >= 0; k--) {
            Shot sh = shots.get(k);
            int steps = 6;
            boolean done = false;
            for (int s = 0; s < steps && !done; s++) {
                float h = dt / steps;
                sh.t += h;
                float nx = sh.x + sh.vx * h;
                float ny = sh.y + sh.vy * h;
                float nz = sh.z + sh.vz * h;
                sh.vy -= 1.5F * h;
                int hit = -1;
                for (int j = 0; j < MAX && hit < 0; j++) {
                    Player q = players[j];
                    if (j == sh.owner || !q.here || !q.alive) {
                        continue;
                    }
                    float hx = q.b.x - nx;
                    float hz = q.b.z - nz;
                    float r = q.hidden ? 0.26F : 0.33F;
                    if (hx * hx + hz * hz < r * r && ny > q.b.y + q.jy - 0.05F && ny < q.b.y + q.jy + (q.sneak ? 0.8F : 1.05F)) {
                        hit = j;
                    }
                }
                if (hit >= 0) {
                    addFx(X_SPLASH, nx, ny, nz, 0, 0, 0);
                    soakHit(sh.owner, hit);
                    done = true;
                } else if (solid(nx, ny, nz) || sh.t > GUN_RANGE / SHOT_SPEED) {
                    addFx(X_SPLASH, sh.x, sh.y, sh.z, 0, 0, 0);
                    done = true;
                } else {
                    sh.x = nx;
                    sh.y = ny;
                    sh.z = nz;
                }
            }
            if (done) {
                shots.remove(k);
            }
        }
    }

    private void soakHit(int i, int hit) {
        Player p = players[i];
        Player q = players[hit];
        if (q.role == KILLER) {
            knock(hit, i, C_WATER);
            p.stars += 3;
            feed(F_SOAKED, hit, i);
        } else {
            // облил невинного — промок сам от стыда, водомёт падает
            knock(hit, i, C_WATER);
            if (p.alive) {
                if (p.gun) {
                    dropGun(p);
                }
                knock(i, i, C_OOPS);
            }
            feed(F_OOPS, i, hit);
        }
    }

    private void dropGun(Player p) {
        p.gun = false;
        gunDropped = true;
        gx = p.b.x;
        gz = p.b.z;
        gl = p.b.lvl;
        gy = p.b.y;
        events |= E_GUN_DROP;
        feed(F_GUN_DROP, -1, -1);
    }

    void knock(int j, int by, int cause) {
        Player q = players[j];
        if (!q.alive) {
            return;
        }
        q.alive = false;
        q.knockT = 0;
        q.cause = cause;
        q.knockedBy = by;
        q.dx = q.b.x;
        q.dy = q.b.y;
        q.dz = q.b.z;
        q.dl = q.b.lvl;
        q.dyaw = q.yaw;
        q.emote = -1;
        q.hidden = false;
        q.slipT = 0;
        q.jy = 0;
        events |= cause == C_PILLOW ? E_KNOCK : E_SOAK;
        addFx(cause == C_PILLOW ? X_FEATHERS : X_SPLASH, q.b.x, q.b.y + 0.6F, q.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = by;
        if (cause == C_PILLOW && by >= 0) {
            Knock k = new Knock();
            k.id = nextId++;
            k.by = by;
            k.victim = j;
            k.x = q.b.x;
            k.z = q.b.z;
            k.lvl = q.b.lvl;
            knocks.add(k);
            if (knocks.size() > 10) {
                knocks.remove(0);
            }
            players[by].kills++;
            feed(F_KNOCK, j, -1);
        }
        if (q.gun) {
            dropGun(q);
        }
        q.oneShot = false;
        if (q.role == KILLER && pillowState != 0) {
            pillowState = 0;
        }
    }

    private void pickups() {
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here || !p.alive) {
                continue;
            }
            // монетки (злодей тоже собирает — для вида, но водомёт ему не положен)
            for (int s = 0; s < COIN_SLOTS; s++) {
                int c = coins[s];
                if (c < 0 || MysteryMap.lvlOf(c) != p.b.lvl) {
                    continue;
                }
                float cx = MysteryMap.xOf(c) + 0.5F;
                float cz = MysteryMap.zOf(c) + 0.5F;
                if (Math.hypot(cx - p.b.x, cz - p.b.z) < 0.65F) {
                    coins[s] = -1;
                    p.coins++;
                    p.coinsTotal++;
                    if (p.role != KILLER && !p.armed() && p.coins >= COINS_FOR_GUN) {
                        p.coins -= COINS_FOR_GUN;
                        p.oneShot = true;
                        feed(F_COIN_GUN, i, -1);
                    }
                }
            }
            if (gunDropped && p.role != KILLER && !p.gun && p.b.lvl == gl && Math.hypot(gx - p.b.x, gz - p.b.z) < 0.7F) {
                gunDropped = false;
                p.gun = true;
                p.oneShot = false;
                p.tookGun = true;
                events |= E_GUN_PICK;
                feed(F_GUN_PICK, i, -1);
            }
            if (i == killer && pillowState == 2 && p.b.lvl == pillowLvl && Math.hypot(px - p.b.x, pz - p.b.z) < 0.8F) {
                pillowState = 0;
                p.pillow = true;
                p.throwCd = THROW_CD;
                events |= E_PILLOW_BACK;
            }
        }
    }

    private void coinsTick(float dt) {
        coinT += dt;
        if (coinT >= 5.0F) {
            coinT = 0;
            for (int s = 0; s < COIN_SLOTS; s++) {
                if (coins[s] < 0) {
                    spawnCoin(s);
                    break;
                }
            }
        }
    }

    private void weather(float dt) {
        flashT = Math.max(0, flashT - dt);
        lightningIn -= dt;
        if (lightningIn <= 0) {
            lightningIn = 10 + rnd.nextFloat() * 16;
            flashT = 0.35F;
            thunderIn = 0.6F + rnd.nextFloat() * 0.8F;
            events |= E_FLASH;
        }
        if (thunderIn > 0) {
            thunderIn -= dt;
            if (thunderIn <= 0) {
                events |= E_THUNDER;
            }
        }
        if (blackoutT > 0) {
            blackoutT -= dt;
        }
        if (blackoutAt > 0 && time >= blackoutAt || blackoutAt2 > 0 && time >= blackoutAt2) {
            if (time >= blackoutAt2) {
                blackoutAt2 = -1;
            } else {
                blackoutAt = -1;
            }
            blackoutT = 3.0F;
            flashT = 0.3F;
            events |= E_BLACKOUT | E_THUNDER;
            feed(F_BLACKOUT, -1, -1);
        }
        if (greenRoom >= 0) {
            if (sprinklerOn > 0) {
                sprinklerOn -= dt;
                for (Player p : players) {
                    if (p.here && p.alive && map.roomAt(p.b.lvl, p.b.x, p.b.z) == greenRoom) {
                        p.wetT = 2.5F;
                    }
                }
            } else {
                sprinklerT -= dt;
                if (sprinklerT <= 0) {
                    sprinklerT = 35 + rnd.nextFloat() * 20;
                    sprinklerOn = 8.0F;
                    events |= E_SPRINKLER;
                    feed(F_SPRINKLER, -1, -1);
                }
            }
        }
    }

    private void checkWin() {
        if (killer < 0) {
            return;
        }
        if (!players[killer].alive) {
            finish(W_INNOCENTS, players[killer].cause == C_WATER ? R_SOAKED : R_LEFT);
            return;
        }
        int innocents = 0;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (p.here && p.alive && i != killer) {
                innocents++;
            }
        }
        if (innocents == 0) {
            finish(W_KILLER, R_ALL_OUT);
        } else if (time >= ROUND) {
            finish(W_INNOCENTS, R_TIME);
        }
    }

    void finish(int w, int reason) {
        if (phase == END) {
            return;
        }
        phase = END;
        phaseT = 0;
        winner = w;
        winReason = reason;
        events |= E_END;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (p.role == KILLER) {
                p.stars += Math.min(5, p.kills) + (w == W_KILLER ? 3 : 0);
            } else {
                p.stars += (p.alive ? 2 : 0) + Math.min(2, p.coinsTotal / 5) + (w == W_INNOCENTS ? 1 : 0) + (p.tookGun ? 1 : 0);
            }
        }
    }

    boolean won(int i) {
        Player p = players[i];
        return winner == W_KILLER ? p.role == KILLER : winner == W_INNOCENTS && p.role != KILLER;
    }

    /** Бот заменяет ушедшего игрока (роль и всё прочее остаются). */
    void botTakeOver(int i) {
        players[i].bot = true;
        remote[i] = false;
        feed(F_LEFT, i, -1);
    }

    // ------------------------------------------------------------------ геометрия
    /** Твёрдо ли в точке (стены, мебель по высоте, пол и потолок). */
    boolean solid(float x, float y, float z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        if (!MysteryMap.inside(xi, zi)) {
            return true;
        }
        int l = (int) Math.floor(y / MysteryMap.H) + 1;
        if (l < 0) {
            return true;
        }
        if (l >= MysteryMap.LV) {
            return !map.outdoor[MysteryMap.idx(1, xi, zi)] && y < 2 * MysteryMap.H + 3.6F;
        }
        int c = MysteryMap.idx(l, xi, zi);
        byte k = map.kind[c];
        float fl = MysteryMap.base(l);
        switch (k) {
            case MysteryMap.WALL, MysteryMap.WINDOW -> {
                return true;
            }
            case MysteryMap.TALL -> {
                if (map.inFurniture(c, x, z)) {
                    return true;
                }
            }
            case MysteryMap.SOLID -> {
                if (y - fl < 0.8F && map.inFurniture(c, x, z)) {
                    return true;
                }
            }
            case MysteryMap.FENCE -> {
                if (y - fl < 1.25F) {
                    return true;
                }
            }
            case MysteryMap.STAIR -> {
                if (y < map.surface(l, xi, zi, x, z)) {
                    return true;
                }
            }
            case MysteryMap.VOID -> {
                if (map.stairId[c] >= 0) {
                    return false;
                }
                return l == 0 || !map.outdoor[MysteryMap.idx(1, xi, zi)];
            }
            default -> {
            }
        }
        if (y < fl) {
            return true;
        }
        if (!map.outdoor[c] && y - fl > MysteryMap.CEIL && l + 1 < MysteryMap.LV) {
            int up = MysteryMap.idx(l + 1, xi, zi);
            return !(map.kind[up] == MysteryMap.VOID && map.stairId[up] >= 0);
        }
        return false;
    }

    /** Прямая видимость между точками (шаг 0.2 м). */
    boolean clear(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax;
        float dy = by - ay;
        float dz = bz - az;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = (int) Math.ceil(len / 0.2F);
        for (int i = 1; i < n; i++) {
            float t = i / (float) n;
            if (solid(ax + dx * t, ay + dy * t, az + dz * t)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ эффекты и лента
    void addFx(int type, float x, float y, float z, float x2, float y2, float z2) {
        Fx f = new Fx();
        f.id = nextId++;
        f.type = type;
        f.x = x;
        f.y = y;
        f.z = z;
        f.x2 = x2;
        f.y2 = y2;
        f.z2 = z2;
        fx.add(f);
        if (fx.size() > 24) {
            fx.remove(0);
        }
    }

    void feed(int type, int a, int b) {
        Feed f = new Feed();
        f.id = nextId++;
        f.type = type;
        f.a = a;
        f.b = b;
        feed.add(f);
        if (feed.size() > 8) {
            feed.remove(0);
        }
    }

    private void tickFx(float dt) {
        for (int i = fx.size() - 1; i >= 0; i--) {
            Fx f = fx.get(i);
            f.t += dt;
            if (f.t > 3.0F) {
                fx.remove(i);
            }
        }
        for (int i = feed.size() - 1; i >= 0; i--) {
            Feed f = feed.get(i);
            f.t += dt;
            if (f.t > 7.0F) {
                feed.remove(i);
            }
        }
    }

    float timeLeft() {
        return phase == ROLES ? ROUND : Math.max(0, ROUND - time);
    }

    // ------------------------------------------------------------------ сеть
    /**
     * Снимок для всех гостей. Роли скрыты (видна только та, что видна глазами: водомёт в лапах), кроме конца матча.
     */
    void write(DataOutputStream o) throws IOException {
        o.writeByte(phase);
        o.writeFloat(phaseT);
        o.writeFloat(time);
        o.writeInt(events);
        o.writeByte(winner);
        o.writeByte(winReason);
        o.writeByte((hunt ? 1 : 0) | (blackoutT > 0 ? 2 : 0) | (sprinklerOn > 0 ? 4 : 0));
        o.writeFloat(flashT);
        o.writeFloat(blackoutT);
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            int f1 = (p.here ? 1 : 0) | (p.bot ? 2 : 0) | (p.alive ? 4 : 0) | (p.spirit ? 8 : 0) | (p.hidden ? 16 : 0) | (p.sneak ? 32 : 0)
                    | (p.moving ? 64 : 0) | (p.gun ? 128 : 0);
            o.writeByte(f1);
            if (!p.here) {
                continue;
            }
            int f2 = (p.oneShot ? 1 : 0) | (p.slipT > 0 ? 2 : 0) | (p.wetT > 0 ? 4 : 0) | (p.pillow ? 8 : 0);
            o.writeByte(f2);
            o.writeByte(p.b.lvl);
            o.writeFloat(p.b.x);
            o.writeFloat(p.b.y);
            o.writeFloat(p.b.z);
            o.writeFloat(p.jy);
            o.writeFloat(p.spiritY);
            o.writeShort(Math.round(p.yaw * 1000) % 32000);
            o.writeByte(Math.round(p.pitch * 60));
            o.writeByte(p.emote);
            o.writeByte(p.pointAt);
            o.writeFloat(p.knockT);
            o.writeByte(p.cause);
            o.writeFloat(p.dx);
            o.writeFloat(p.dy);
            o.writeFloat(p.dz);
            o.writeShort(Math.round(p.dyaw * 1000) % 32000);
            o.writeByte(Math.min(255, Math.round(p.swingT * 100)));
            o.writeByte(Math.min(255, Math.round(p.shotT * 100)));
            o.writeByte(Math.min(255, Math.round(p.atkCd * 20)));
            o.writeByte(Math.min(255, Math.round(p.throwCd * 10)));
            o.writeByte(Math.min(255, Math.round(p.gunCd * 20)));
            o.writeByte(p.coins);
            o.writeByte(Math.min(255, p.coinsTotal));
            o.writeByte(p.warp);
            boolean show = phase == END || p.role == DETECTIVE && p.alive && p.gun;
            o.writeByte(show ? p.role : UNKNOWN);
            if (phase == END) {
                o.writeByte(p.kills);
                o.writeByte(p.stars);
                o.writeBoolean(p.tookGun);
            }
        }
        int nc = 0;
        for (int c : coins) {
            nc += c >= 0 ? 1 : 0;
        }
        o.writeByte(nc);
        for (int c : coins) {
            if (c >= 0) {
                o.writeShort(c);
            }
        }
        o.writeByte(pillowState);
        if (pillowState != 0) {
            o.writeFloat(px);
            o.writeFloat(py);
            o.writeFloat(pz);
            o.writeByte(pillowLvl);
        }
        o.writeBoolean(gunDropped);
        if (gunDropped) {
            o.writeFloat(gx);
            o.writeFloat(gy);
            o.writeFloat(gz);
            o.writeByte(gl);
        }
        o.writeByte(shots.size());
        for (Shot sh : shots) {
            o.writeInt(sh.id);
            o.writeFloat(sh.x);
            o.writeFloat(sh.y);
            o.writeFloat(sh.z);
            o.writeFloat(sh.vx);
            o.writeFloat(sh.vy);
            o.writeFloat(sh.vz);
        }
        o.writeByte(fx.size());
        for (Fx f : fx) {
            o.writeInt(f.id);
            o.writeByte(f.type);
            o.writeByte(f.who);
            o.writeFloat(f.x);
            o.writeFloat(f.y);
            o.writeFloat(f.z);
            o.writeFloat(f.x2);
            o.writeFloat(f.y2);
            o.writeFloat(f.z2);
            o.writeFloat(f.t);
        }
        o.writeByte(feed.size());
        for (Feed f : feed) {
            o.writeInt(f.id);
            o.writeByte(f.type);
            o.writeByte(f.a);
            o.writeByte(f.b);
            o.writeFloat(f.t);
        }
    }

    /** Чужие котики плавно догоняют позицию из снимка (гость). */
    final float[] netX = new float[MAX];
    final float[] netY = new float[MAX];
    final float[] netZ = new float[MAX];
    final float[] netYaw = new float[MAX];
    final int[] seenWarp = new int[MAX];
    /** Гость: известные роли (свою и, у духа, все). */
    final int[] knownRole = new int[MAX];
    private boolean firstRead = true;

    void read(DataInputStream in, int me) throws IOException {
        int oldPhase = phase;
        phase = in.readUnsignedByte();
        phaseT = in.readFloat();
        time = in.readFloat();
        events |= in.readInt();
        winner = in.readUnsignedByte();
        winReason = in.readUnsignedByte();
        int fl = in.readUnsignedByte();
        hunt = (fl & 1) != 0;
        sprinklerOn = (fl & 4) != 0 ? 1 : 0;
        flashT = in.readFloat();
        blackoutT = in.readFloat();
        if (oldPhase == END && phase != END) {
            java.util.Arrays.fill(knownRole, UNKNOWN);
        }
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            int f1 = in.readUnsignedByte();
            p.here = (f1 & 1) != 0;
            if (!p.here) {
                continue;
            }
            p.bot = (f1 & 2) != 0;
            boolean wasAlive = p.alive;
            p.alive = (f1 & 4) != 0;
            p.spirit = (f1 & 8) != 0;
            p.hidden = (f1 & 16) != 0;
            boolean sneak = (f1 & 32) != 0;
            boolean moving = (f1 & 64) != 0;
            p.gun = (f1 & 128) != 0;
            int f2 = in.readUnsignedByte();
            p.oneShot = (f2 & 1) != 0;
            boolean slipping = (f2 & 2) != 0;
            p.wetT = (f2 & 4) != 0 ? 1 : 0;
            p.pillow = (f2 & 8) != 0;
            int lvl = in.readUnsignedByte();
            float x = in.readFloat();
            float y = in.readFloat();
            float z = in.readFloat();
            float jy = in.readFloat();
            float sy = in.readFloat();
            float yaw = in.readShort() / 1000.0F;
            float pitch = in.readByte() / 60.0F;
            p.emote = in.readByte();
            p.pointAt = in.readByte();
            p.knockT = in.readFloat();
            p.cause = in.readUnsignedByte();
            p.dx = in.readFloat();
            p.dy = in.readFloat();
            p.dz = in.readFloat();
            p.dyaw = in.readShort() / 1000.0F;
            p.swingT = in.readUnsignedByte() / 100.0F;
            p.shotT = in.readUnsignedByte() / 100.0F;
            p.atkCd = in.readUnsignedByte() / 20.0F;
            p.throwCd = in.readUnsignedByte() / 10.0F;
            p.gunCd = in.readUnsignedByte() / 20.0F;
            p.coins = in.readUnsignedByte();
            p.coinsTotal = in.readUnsignedByte();
            int warp = in.readUnsignedByte();
            int role = in.readUnsignedByte();
            if (phase == END) {
                p.kills = in.readUnsignedByte();
                p.stars = in.readUnsignedByte();
                p.tookGun = in.readBoolean();
            }
            if (role != UNKNOWN) {
                knownRole[i] = role;
            }
            p.role = knownRole[i];
            boolean snap = i != me || firstRead || (warp & 255) != (seenWarp[i] & 255) || wasAlive != p.alive || !p.alive && !p.spirit || slipping;
            seenWarp[i] = warp;
            if (i == me && !snap) {
                continue;
            }
            p.sneak = sneak;
            p.moving = moving;
            p.slipT = slipping ? 0.5F : 0;
            netX[i] = x;
            netY[i] = y;
            netZ[i] = z;
            netYaw[i] = yaw;
            if (i == me || firstRead || Math.hypot(x - p.b.x, z - p.b.z) > 3.0F || p.b.lvl != lvl && Math.abs(y - p.b.y) > 1.5F) {
                p.b.x = x;
                p.b.y = y;
                p.b.z = z;
                p.yaw = yaw;
                if (i == me) {
                    p.pitch = pitch;
                    p.vx = 0;
                    p.vz = 0;
                }
            }
            p.b.lvl = lvl;
            p.jy = jy;
            p.spiritY = sy;
            if (i != me) {
                p.pitch = pitch;
            }
        }
        firstRead = false;
        java.util.Arrays.fill(coins, -1);
        int nc = in.readUnsignedByte();
        for (int k = 0; k < nc; k++) {
            int c = in.readShort();
            if (k < COIN_SLOTS) {
                coins[k] = c;
            }
        }
        pillowState = in.readUnsignedByte();
        if (pillowState != 0) {
            px = in.readFloat();
            py = in.readFloat();
            pz = in.readFloat();
            pillowLvl = in.readUnsignedByte();
        }
        gunDropped = in.readBoolean();
        if (gunDropped) {
            gx = in.readFloat();
            gy = in.readFloat();
            gz = in.readFloat();
            gl = in.readUnsignedByte();
        }
        int ns = in.readUnsignedByte();
        shots.clear();
        for (int k = 0; k < ns; k++) {
            Shot sh = new Shot();
            sh.id = in.readInt();
            sh.x = in.readFloat();
            sh.y = in.readFloat();
            sh.z = in.readFloat();
            sh.vx = in.readFloat();
            sh.vy = in.readFloat();
            sh.vz = in.readFloat();
            shots.add(sh);
        }
        int nf = in.readUnsignedByte();
        List<Fx> nfx = new ArrayList<>();
        for (int k = 0; k < nf; k++) {
            Fx f = new Fx();
            f.id = in.readInt();
            f.type = in.readUnsignedByte();
            f.who = in.readByte();
            f.x = in.readFloat();
            f.y = in.readFloat();
            f.z = in.readFloat();
            f.x2 = in.readFloat();
            f.y2 = in.readFloat();
            f.z2 = in.readFloat();
            f.t = in.readFloat();
            nfx.add(f);
        }
        fx.clear();
        fx.addAll(nfx);
        int nfe = in.readUnsignedByte();
        feed.clear();
        for (int k = 0; k < nfe; k++) {
            Feed f = new Feed();
            f.id = in.readInt();
            f.type = in.readUnsignedByte();
            f.a = in.readByte();
            f.b = in.readByte();
            f.t = in.readFloat();
            feed.add(f);
        }
        killer = -1;
        detective = -1;
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].role == KILLER) {
                killer = i;
            }
            if (players[i].here && players[i].role == DETECTIVE) {
                detective = i;
            }
        }
    }

    /** Гость: чужие котики плавно едут к последней позиции из снимка, эффекты стареют. */
    void guestTick(float dt, int me) {
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (i == me) {
                timersGuest(p, dt);
                move(p, dt);
                continue;
            }
            float k = Math.min(1, dt * 12);
            p.b.x += (netX[i] - p.b.x) * k;
            p.b.y += (netY[i] - p.b.y) * k;
            p.b.z += (netZ[i] - p.b.z) * k;
            float dy = netYaw[i] - p.yaw;
            dy = (float) Math.atan2(Math.sin(dy), Math.cos(dy));
            p.yaw += dy * k;
            if (p.moving) {
                p.walk += dt * 8;
            }
            if (!p.alive && !p.spirit) {
                p.knockT += dt;
            }
        }
        for (Fx f : fx) {
            f.t += dt;
        }
        for (Feed f : feed) {
            f.t += dt;
        }
        for (Shot sh : shots) {
            sh.x += sh.vx * dt;
            sh.y += sh.vy * dt;
            sh.z += sh.vz * dt;
        }
        flashT = Math.max(0, flashT - dt);
        blackoutT = Math.max(0, blackoutT - dt);
        if (phase == PLAY) {
            time += dt;
        }
    }

    private void timersGuest(Player p, float dt) {
        if (!p.alive && !p.spirit) {
            p.knockT += dt;
        }
        p.atkCd = Math.max(0, p.atkCd - dt);
        p.throwCd = Math.max(0, p.throwCd - dt);
        p.gunCd = Math.max(0, p.gunCd - dt);
    }

    /** Хозяин: принять позицию гостя, если она правдоподобна. */
    void acceptRemote(int i, int lvl, float x, float y, float z, float yaw, float pitch, float jy, float sy, boolean sneak, boolean moving, float dt) {
        Player p = players[i];
        p.yaw = yaw;
        p.pitch = Math.max(-1.5F, Math.min(1.5F, pitch));
        p.silent = 0;
        if (p.spirit) {
            p.b.x = Math.max(-4, Math.min(MysteryMap.W + 4, x));
            p.b.z = Math.max(-4, Math.min(MysteryMap.D + 4, z));
            p.spiritY = Math.max(-2.5F, Math.min(9.5F, sy));
            p.b.lvl = Math.max(0, Math.min(MysteryMap.LV - 1, lvl));
            p.moving = moving;
            return;
        }
        if (!p.alive || p.slipT > 0) {
            return;
        }
        if (lvl < 0 || lvl >= MysteryMap.LV) {
            return;
        }
        float d = (float) Math.hypot(x - p.b.x, z - p.b.z);
        if (d > Math.max(1.5F, dt * WALK * 2.5F) + 0.5F) {
            return;
        }
        MysteryMap.Body t = new MysteryMap.Body();
        t.x = x;
        t.z = z;
        t.y = y;
        t.lvl = lvl;
        if (map.standLevel(lvl, x, z, y) != lvl || map.blocked(t, x, z)) {
            return;
        }
        float ox = p.b.x;
        float oz = p.b.z;
        p.b.x = x;
        p.b.y = y;
        p.b.z = z;
        p.b.lvl = lvl;
        p.jy = Math.max(0, Math.min(1.0F, jy));
        p.sneak = sneak;
        p.moving = moving;
        p.walk += (float) Math.hypot(x - ox, z - oz) * 4;
        int c = cellOf(p);
        if (c >= 0 && map.puddle[c] && !sneak && p.jy < 0.05F && p.slipCd <= 0 && d > dt * WALK * 0.6F) {
            p.slipT = 1.1F;
            p.slipCd = 2.5F;
            p.vx = (x - ox) / Math.max(1.0E-3F, d) * 4.5F;
            p.vz = (z - oz) / Math.max(1.0E-3F, d) * 4.5F;
            p.warp++;
            events |= E_SLIP;
            addFx(X_SLIP, p.b.x, p.b.y + 0.1F, p.b.z, 0, 0, 0);
        }
    }

    /** Хозяин: гость поскользнулся — хозяин двигает его сам. */
    void remoteSlide(float dt) {
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (p.here && remote[i] && p.alive && p.slipT > 0) {
                p.slipT -= dt;
                float k = Math.max(0, p.slipT);
                map.move(p.b, p.vx * dt * k, p.vz * dt * k);
                if (p.slipT <= 0) {
                    p.warp++;
                }
            }
        }
    }

    /** Состав: имена и внешность (редко). */
    void writeRoster(DataOutputStream o) throws IOException {
        for (Player p : players) {
            o.writeBoolean(p.here);
            if (p.here) {
                o.writeUTF(p.name.length() > 24 ? p.name.substring(0, 24) : p.name);
                o.writeByte(p.fur);
                o.writeByte(p.hat);
                o.writeByte(Math.min(255, p.level));
                o.writeByte(p.style);
            }
        }
    }

    void readRoster(DataInputStream in) throws IOException {
        for (Player p : players) {
            p.here = in.readBoolean();
            if (p.here) {
                p.name = in.readUTF();
                p.fur = in.readUnsignedByte();
                p.hat = in.readUnsignedByte();
                p.level = in.readUnsignedByte();
                p.style = in.readUnsignedByte();
            }
        }
    }

    /** Роли — только тому, кому положено. */
    byte[] roles(boolean all, int me) {
        byte[] r = new byte[MAX];
        for (int i = 0; i < MAX; i++) {
            r[i] = (byte) (all || i == me ? players[i].role : UNKNOWN);
        }
        return r;
    }

    void applyRoles(byte[] r) {
        for (int i = 0; i < MAX && i < r.length; i++) {
            if (r[i] != UNKNOWN) {
                knownRole[i] = r[i];
                players[i].role = r[i];
            }
        }
        killer = -1;
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].role == KILLER) {
                killer = i;
            }
        }
    }
}
