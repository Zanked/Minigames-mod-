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
    static final float PILLOW_RETURN = 7.0F;
    static final float GUN_CD = 4.0F;
    /** Перезарядка злодея после выбивания (не выбить всех подряд) и задержка подушки в начале ночи. */
    static final float KILL_CD = 5.0F;
    static final float KILLER_START = 10.0F;
    static final float GUN_RANGE = 30.0F;
    static final int COINS_FOR_GUN = 10;
    static final int COIN_SLOTS = 14;
    static final float KNOCK_TIME = 2.4F;

    // ---- причины выбывания
    static final int C_PILLOW = 1;
    static final int C_WATER = 2;
    static final int C_OOPS = 3;
    /** Горячая подушка взорвалась в лапах. */
    static final int C_BOOM = 4;

    // ---- победа
    static final int W_NONE = 0;
    static final int W_INNOCENTS = 1;
    static final int W_KILLER = 2;
    /** Один чемпион (подушечная битва, горячая подушка); champ = -1 — выжившие вместе. */
    static final int W_SOLO = 3;
    static final int R_SOAKED = 1;
    static final int R_TIME = 2;
    static final int R_ALL_OUT = 3;
    static final int R_LEFT = 4;
    static final int R_LAST = 5;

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
    /** Прятки: ищущий открыл глаза. */
    static final int E_GO = 1 << 19;
    /** Горячая подушка: появилась новая. */
    static final int E_HOT = 1 << 20;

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
    static final int F_PEEL = 12;        // a поскользнулся на банане
    static final int F_DISGUISE = 13;    // кто-то переоделся (видят только духи)
    static final int F_TIDE = 14;        // прилив заливает пляж
    static final int F_FOUND = 15;       // a найден ищущим b
    static final int F_BOOM = 16;        // горячая подушка взорвалась у a (передал b)
    static final int F_HOT = 17;         // новая горячая подушка у a
    static final int F_TAUNT = 18;       // прятки: перекличка мяуканьем

    // ---- эффекты (для картинки)
    static final int X_BEAM = 1;
    static final int X_FEATHERS = 2;
    static final int X_SPLASH = 3;
    static final int X_POOF = 4;
    static final int X_SLIP = 5;

    static final String[] EMOTES = {"Привет!", "Танцую!", "Хм...", "Это он!"};

    // ---- режимы раунда
    static final int M_CLASSIC = 0;
    static final int M_DOUBLE = 1;
    static final int M_SURVIVOR = 2;
    static final int M_DARK = 3;
    static final int M_RACE = 4;
    static final int M_FIGHT = 5;
    static final int M_HIDE = 6;
    static final int M_HOT = 7;
    static final int MODES = 8;
    static final String[] MODE_NAMES = {"Классика", "Два злодея", "Последний герой", "Ночь без света", "Тараканьи бега",
            "Подушечная битва", "Прятки", "Горячая подушка"};
    /** Прятки: столько секунд ищущий считает с закрытыми глазами. */
    static final float HIDE_TIME = 20.0F;
    static final int FIGHT_LIVES = 4;

    // ---- предметы
    static final int I_BANANA = 1;
    static final int I_DUCK = 2;
    static final int I_BOX = 3;
    static final int I_CATNIP = 4;
    static final int I_YARN = 5;
    static final int I_FISH = 6;
    static final int S_FLOOR = 0;
    static final int S_FLY = 1;
    static final int S_PEEL = 2;
    static final int S_WORN = 3;

    // ---- звуки по месту (эффекты без картинки или с ней)
    static final int X_MEOW = 6;
    static final int X_HISS = 7;
    static final int X_SQUEAK = 8;
    static final int X_PEEL = 9;
    static final int X_BOX = 10;
    static final int X_MEOW_ANGRY = 11;
    static final int X_DISGUISE = 12;
    static final int X_SNEEZE = 13;
    static final int X_PURR = 14;
    static final int X_EAT = 15;
    static final int X_YARN = 16;
    static final int X_BOOM = 17;
    static final int X_PASS = 18;
    static final int X_FOUND = 19;
    /** Перекличка в прятках: громкое мяу, слышно далеко. */
    static final int X_TAUNT = 20;

    static final float DISGUISE_TIME = 22.0F;

    static final class Player {
        boolean here;
        boolean bot;
        String name = "";
        int fur;
        int hat;
        int level;
        int style;
        /** Победная фраза (номер в MysteryUi.PHRASES), -1 — нет. */
        int phrase = -1;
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
        // своя подушка злодея: 0 — в лапах, 1 — летит, 2 — лежит
        int pState;
        float ppx;
        float ppy;
        float ppz;
        float pvx;
        float pvy;
        float pvz;
        float pT;
        int pLvl = 1;
        int pThrow;
        // предметы
        int held;
        boolean inBox;
        /** Прятки: котик превратился в предмет (1 — цветок в горшке, 2 — бочка, 3 — ваза), 0 — нет. */
        int prop;
        int disguise = -1;
        /** Полная перезарядка (для колечка у прицела). */
        float atkMax = 1;
        /** Когда злодей чихнёт (-1 — не собирается); сколько ещё показывать «Апчхи!». */
        float sneezeAt = -1;
        float sneezeT;
        /** Под кошачьей мятой: кружится и танцует. */
        float catnipT;
        /** Съел рыбку: бежит быстрее. */
        float fishT;
        /** «Последний герой»: сколько ударов подушкой ещё выдержит; неуязвимость после удара. */
        int lives = 1;
        float invulT;
        /** Пузырёк «пишет…» над головой. */
        float chatT;
        float disguiseT;
        boolean bodyUsed;
        // полёт выбитого: откуда (sx, sz) и куда упал (dx, dz)
        float sx;
        float sz;
        /** Насколько глупо выбыли (для награды). */
        int silly;
        /** Сколько раз обвиняли в чате и эмоциями. */
        int accused;
        int votes;

        boolean killer() {
            return role == KILLER;
        }

        boolean armed() {
            return (gun || oneShot) && ammo != 0;
        }

        /** Заряды воды («Последний герой»); -1 — без счёта. */
        int ammo = -1;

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
    int mode = M_CLASSIC;
    /** Весёлые режимы: чемпион, горячая подушка (у кого, сколько до взрыва), перекличка в прятках. */
    int champ = -1;
    int hot = -1;
    float hotT;
    float hotMax = 1;
    int hotFrom = -1;
    float hotCd;
    private float hotWait;
    float meowIn;
    /** Прятки: какое укрытие занял каждый бот (только у хозяина, чтобы не прятаться всем в одной комнате). */
    final int[] hideClaim = new int[MAX];
    /** Лужи режима «Тараканьи бега» (клетки). */
    final java.util.Set<Integer> racePuddles = new java.util.HashSet<>();

    /** Предмет на карте: банан (поднять, бросить — шкурка), резиновая уточка (пищит), коробка (залезть). */
    static final class Item {
        int id;
        int type;
        int state;
        float x;
        float y;
        float z;
        int lvl;
        float vx;
        float vy;
        float vz;
        float t;
        int owner = -1;
        float cd;
    }

    final List<Item> items = new ArrayList<>();

    /** Сообщение чата: ghost — пишет выбывший, видят только выбывшие. */
    static final class Chat {
        int id;
        int from;
        String text;
        boolean ghost;
        float t;
    }

    final List<Chat> chat = new ArrayList<>();
    /** Награды раунда: самый подозрительный, лучший актёр, самое глупое выбывание, богач. */
    final int[] award = {-1, -1, -1, -1};
    static final String[] AWARDS = {"Самый подозрительный", "Лучший актёр", "Самое глупое выбывание", "Котик-богач"};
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
    /** Первый злодей (для совместимости и рекордов); злодеев может быть несколько — смотри role. */
    int killer = -1;
    int detective = -1;
    private int detective2 = -1;

    boolean isKiller(int i) {
        return i >= 0 && i < MAX && players[i].here && players[i].role == KILLER;
    }

    float roundTime() {
        return switch (mode) {
            case M_SURVIVOR -> 120.0F;
            case M_FIGHT -> 150.0F;
            case M_HIDE -> HIDE_TIME + 100.0F;
            case M_HOT -> 360.0F;
            default -> ROUND;
        };
    }

    /** Весёлый режим без детективов, монеток и тайных ролей. */
    boolean party() {
        return mode >= M_FIGHT;
    }

    /** Может ли i попасть подушкой по j. */
    boolean canHit(int i, int j) {
        Player q = players[j];
        if (j == i || !q.here || !q.alive) {
            return false;
        }
        return mode == M_FIGHT || q.role != KILLER;
    }

    /** Прятки: ищущий ещё считает с закрытыми глазами. */
    boolean counting() {
        return mode == M_HIDE && (phase == ROLES || phase == PLAY && time < HIDE_TIME);
    }

    int aliveCount() {
        int n = 0;
        for (Player p : players) {
            n += p.here && p.alive ? 1 : 0;
        }
        return n;
    }

    float speedMul() {
        return mode == M_RACE ? 1.45F : 1.0F;
    }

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
        java.util.Set<Integer> killers = new java.util.HashSet<>();
        detective = -1;
        detective2 = -1;
        if (mode == M_FIGHT) {
            killers.addAll(in);   // все против всех, у каждого подушка
        } else if (mode == M_HIDE) {
            int ns = in.size() >= 6 ? 2 : 1;
            for (int k = 0; k < ns && k < in.size(); k++) {
                killers.add(in.get(k));
            }
        } else if (mode == M_HOT) {
            // ролей нет: подушка сама найдёт, кому достаться
        } else if (mode == M_SURVIVOR) {
            // один герой с водомётом против всех
            detective = in.isEmpty() ? -1 : in.get(0);
            for (int k = 1; k < in.size(); k++) {
                killers.add(in.get(k));
            }
        } else {
            int nk = mode == M_DOUBLE && in.size() >= 5 ? 2 : 1;
            for (int k = 0; k < nk && k < in.size(); k++) {
                killers.add(in.get(k));
            }
            detective = in.size() > nk ? in.get(nk) : -1;
            // против двух злодеев — два детектива (если котиков хватает)
            if (nk == 2 && in.size() >= 6) {
                detective2 = in.get(nk + 1);
            }
        }
        killer = killers.isEmpty() ? -1 : killers.iterator().next();
        List<float[]> spots = new ArrayList<>(map.spawns);
        java.util.Collections.shuffle(spots, rnd);
        if (mode == M_FIGHT || mode == M_HOT) {
            spots = scatter(in.size());   // все против всех: разбежаться по дому, а не толпиться в холле
        }
        int k = 0;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            p.role = killers.contains(i) ? KILLER : i == detective || i == detective2 ? DETECTIVE : INNOCENT;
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
            p.lives = mode == M_SURVIVOR && p.role == DETECTIVE ? 3 : mode == M_FIGHT ? FIGHT_LIVES : 1;
            p.ammo = mode == M_SURVIVOR && p.role == DETECTIVE ? 9 : -1;
            p.invulT = 0;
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
            p.pState = 0;
            p.sneezeAt = -1;
            p.sneezeT = 0;
            p.catnipT = 0;
            p.fishT = 0;
            p.atkMax = 1;
            p.held = 0;
            p.inBox = false;
            p.prop = 0;
            p.disguise = -1;
            p.disguiseT = 0;
            p.bodyUsed = false;
            p.silly = 0;
            p.accused = 0;
            p.votes = 0;
            p.warp++;
        }
        java.util.Arrays.fill(award, -1);
        chat.clear();
        spawnItems();
        phase = ROLES;
        phaseT = ROLE_TIME;
        time = 0;
        winner = W_NONE;
        hunt = false;
        gunDropped = false;
        java.util.Arrays.fill(coins, -1);
        for (int i = 0; i < 10 && !party(); i++) {
            spawnCoin(i);
        }
        champ = -1;
        hot = -1;
        hotT = 0;
        hotMax = 1;
        hotFrom = -1;
        hotCd = 0;
        hotWait = 2.5F;
        meowIn = HIDE_TIME + 30;
        java.util.Arrays.fill(hideClaim, -1);
        knocks.clear();
        shots.clear();
        fx.clear();
        feed.clear();
        coinT = 0;
        blackoutAt = party() ? 9999 : 50 + rnd.nextFloat() * 50;   // в весёлых режимах свет не гаснет
        blackoutAt2 = party() ? 9999 : 120 + rnd.nextFloat() * 40;
        sprinklerT = 30 + rnd.nextFloat() * 25;
        sprinklerOn = 0;
        lightningIn = 6 + rnd.nextFloat() * 6;
        events |= E_START;
    }

    /** Места подальше друг от друга (на одном этаже не ближе 7 м). */
    private List<float[]> scatter(int n) {
        List<float[]> out = new ArrayList<>();
        for (int tries = 0; tries < 400 && out.size() < n; tries++) {
            int c = map.coinCells[rnd.nextInt(map.coinCells.length)];
            if (map.kind[c] != MysteryMap.FLOOR && map.kind[c] != MysteryMap.GRASS || map.hide[c] || map.door[c] || map.tide[c]) {
                continue;
            }
            int l = MysteryMap.lvlOf(c);
            float x = MysteryMap.xOf(c) + 0.5F;
            float z = MysteryMap.zOf(c) + 0.5F;
            boolean ok = true;
            for (float[] o : out) {
                ok &= (int) o[0] != l || Math.hypot(o[1] - x, o[2] - z) > (tries < 250 ? 7 : 3);
            }
            if (ok) {
                out.add(new float[] {l, x, z});
            }
        }
        while (out.size() < n) {
            out.add(map.spawns.get(out.size() % map.spawns.size()));
        }
        return out;
    }

    /** Бананы, уточки и коробки по комнатам; в «Тараканьих бегах» — лужи везде. */
    private void spawnItems() {
        items.clear();
        racePuddles.clear();
        java.util.Set<Integer> used = new java.util.HashSet<>();
        int[][] plan = {{I_BANANA, mode == M_HOT || mode == M_FIGHT ? 8 : 5}, {I_DUCK, 7}, {I_BOX, mode == M_HIDE ? 7 : 3}, {I_CATNIP, 3},
                {I_YARN, 3}, {I_FISH, 4}};
        for (int[] pl : plan) {
            for (int k = 0; k < pl[1]; k++) {
                int c = freeCell(used, pl[0] == I_BOX || pl[0] == I_CATNIP ? 3.0F : 1.5F);
                if (c >= 0) {
                    used.add(c);
                    spawnItem(pl[0], c);
                }
            }
        }
        if (mode == M_RACE) {
            for (int k = 0; k < 45; k++) {
                int c = map.coinCells[rnd.nextInt(map.coinCells.length)];
                if (map.kind[c] == MysteryMap.FLOOR) {
                    racePuddles.add(c);
                }
            }
        }
    }

    private int freeCell(java.util.Set<Integer> used, float gap) {
        for (int tries = 0; tries < 60; tries++) {
            int c = map.coinCells[rnd.nextInt(map.coinCells.length)];
            if (map.kind[c] != MysteryMap.FLOOR || map.hide[c] || map.door[c]) {
                continue;
            }
            boolean near = false;
            for (int u : used) {
                near |= MysteryMap.lvlOf(u) == MysteryMap.lvlOf(c)
                        && Math.abs(MysteryMap.xOf(u) - MysteryMap.xOf(c)) + Math.abs(MysteryMap.zOf(u) - MysteryMap.zOf(c)) < gap * 2;
            }
            if (!near) {
                return c;
            }
        }
        return -1;
    }

    private Item spawnItem(int type, int c) {
        Item it = new Item();
        it.id = nextId++;
        it.type = type;
        it.lvl = MysteryMap.lvlOf(c);
        it.x = MysteryMap.xOf(c) + 0.3F + rnd.nextFloat() * 0.4F;
        it.z = MysteryMap.zOf(c) + 0.3F + rnd.nextFloat() * 0.4F;
        it.y = MysteryMap.base(it.lvl);
        it.vy = rnd.nextFloat() * 6.28F;   // поворот на полу
        items.add(it);
        return it;
    }

    boolean puddleAt(int c) {
        return c >= 0 && (map.puddle[c] || mode == M_RACE && racePuddles.contains(c) || map.tide[c] && tide() > 0.5F);
    }

    // ------------------------------------------------------------------ остров: прилив и луч маяка
    /** Цикл прилива: каждые 60 с вода 14 с стоит на пляже (с подъёмом и спадом по 3 с). 0..1. */
    float tide() {
        if (map.id == 0 || phase != PLAY) {
            return 0;
        }
        float c = (time + 20) % 60.0F;
        if (c < 40) {
            return 0;
        }
        float u = c - 40;
        return u < 3 ? u / 3 : u > 17 ? Math.max(0, (20 - u) / 3) : 1;
    }

    /** Направление луча маяка (вращается раз в ~13 секунд). */
    float beamAngle() {
        return time * 0.48F;
    }

    /** Попадает ли точка (на открытом воздухе) в луч маяка. */
    boolean inBeam(int lvl, float x, float z) {
        if (map.lampY < 0) {
            return false;
        }
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        if (!MysteryMap.inside(xi, zi) || lvl < 0 || lvl >= MysteryMap.LV || !map.outdoor[MysteryMap.idx(lvl, xi, zi)]) {
            return false;
        }
        float dx = x - map.lampX;
        float dz = z - map.lampZ;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        if (d < 5 || d > 40) {
            return false;
        }
        float a = (float) Math.atan2(dx, dz) - beamAngle();
        a = (float) Math.atan2(Math.sin(a), Math.cos(a));
        return Math.abs(a) < 0.17F;
    }

    private boolean tideWas;

    /** Коробка рядом (залезть). */
    Item boxNear(Player p) {
        for (Item it : items) {
            if (it.type == I_BOX && it.state == S_FLOOR && it.lvl == p.b.lvl && Math.hypot(it.x - p.b.x, it.z - p.b.z) < 1.1F) {
                return it;
            }
        }
        return null;
    }

    /** Выбитый котик рядом, чей облик злодей ещё не брал. */
    int bodyNear(Player p) {
        for (int j = 0; j < MAX; j++) {
            Player q = players[j];
            if (q != p && q.here && !q.alive && !q.bodyUsed && q.dl == p.b.lvl && Math.hypot(q.dx - p.b.x, q.dz - p.b.z) < 1.4F) {
                return j;
            }
        }
        return -1;
    }

    private void itemsTick(float dt) {
        for (int k = items.size() - 1; k >= 0; k--) {
            Item it = items.get(k);
            it.cd = Math.max(0, it.cd - dt);
            if (it.state == S_FLY) {
                // летит банан: дугой, о стену — падает
                for (int s = 0; s < 4; s++) {
                    float h = dt / 4;
                    float nx = it.x + it.vx * h;
                    float ny = it.y + it.vy * h;
                    float nz = it.z + it.vz * h;
                    it.vy -= 12.0F * h;
                    int l = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor(it.y / MysteryMap.H) + 1));
                    float floor = MysteryMap.base(l);
                    if (solid(nx, ny, nz)) {
                        it.vx *= -0.3F;
                        it.vz *= -0.3F;
                        nx = it.x;
                        nz = it.z;
                    }
                    if (ny <= floor + 0.02F && it.vy < 0) {
                        int xi = (int) Math.floor(nx);
                        int zi = (int) Math.floor(nz);
                        if (map.walkable(l, xi, zi)) {
                            it.state = it.type == I_FISH ? S_FLOOR : S_PEEL;
                            it.cd = it.type == I_FISH ? 0.8F : 0;
                            it.lvl = l;
                            it.x = nx;
                            it.z = nz;
                            it.y = floor;
                            it.t = 0;
                        } else {
                            items.remove(k);
                        }
                        break;
                    }
                    it.x = nx;
                    it.y = ny;
                    it.z = nz;
                }
            } else if (it.state == S_PEEL) {
                it.t += dt;
                if (it.t > 45) {
                    items.remove(k);
                }
            } else if ((it.type == I_DUCK || it.type == I_YARN) && (it.vx != 0 || it.vz != 0)) {
                // пнутая уточка катится
                MysteryMap.Body b = new MysteryMap.Body();
                b.x = it.x;
                b.z = it.z;
                b.y = it.y;
                b.lvl = it.lvl;
                b.r = 0.12F;
                float wantX = b.x + it.vx * dt;
                float wantZ = b.z + it.vz * dt;
                map.move(b, it.vx * dt, it.vz * dt);
                // клубок отскакивает от стен
                if (it.type == I_YARN) {
                    if (Math.abs(b.x - wantX) > 1e-3F) {
                        it.vx = -it.vx * 0.6F;
                    }
                    if (Math.abs(b.z - wantZ) > 1e-3F) {
                        it.vz = -it.vz * 0.6F;
                    }
                    it.t += (float) Math.hypot(it.vx, it.vz) * dt * 5;   // крутится
                }
                it.x = b.x;
                it.z = b.z;
                float fr = it.type == I_YARN ? 1.1F : 4;
                it.vx *= Math.max(0, 1 - dt * fr);
                it.vz *= Math.max(0, 1 - dt * fr);
                if (Math.abs(it.vx) + Math.abs(it.vz) < 0.05F) {
                    it.vx = 0;
                    it.vz = 0;
                }
            }
        }
    }

    /** Наступил на предмет: банан поднять, уточка пищит, шкурка — шлёп. */
    private void touchItems(int i, Player p, float moved, float dt) {
        if (!p.alive) {
            return;
        }
        for (int k = items.size() - 1; k >= 0; k--) {
            Item it = items.get(k);
            if (it.lvl != p.b.lvl) {
                continue;
            }
            float d = (float) Math.hypot(it.x - p.b.x, it.z - p.b.z);
            if (it.type == I_CATNIP && d < 0.6F && it.cd <= 0 && p.catnipT <= 0 && !p.inBox) {
                // кошачья мята: 4 секунды счастья и танцев
                it.cd = 25;
                p.catnipT = 4.0F;
                p.emote = 1;
                p.emoteT = 4.0F;
                p.silly += 2;
                addFx(X_PURR, p.b.x, p.b.y + 0.6F, p.b.z, 0, 0, 0);
                fx.get(fx.size() - 1).who = i;
                continue;
            }
            if (it.type == I_YARN && d < 0.5F && it.cd <= 0 && moved > dt * 0.5F) {
                it.cd = 0.4F;
                float m = Math.max(0.1F, (float) Math.hypot(p.vx, p.vz));
                float kx = (it.x - p.b.x) / Math.max(0.1F, d);
                float kz = (it.z - p.b.z) / Math.max(0.1F, d);
                it.vx = (kx * 0.6F + p.vx / m * 0.4F) * 5.0F;
                it.vz = (kz * 0.6F + p.vz / m * 0.4F) * 5.0F;
                addFx(X_YARN, it.x, it.y + 0.1F, it.z, 0, 0, 0);
                continue;
            }
            if (it.type == I_FISH && it.state == S_FLOOR && d < 0.6F && it.cd <= 0 && !p.inBox) {
                if (p.bot) {
                    // боты не могут устоять — съедают сразу
                    items.remove(k);
                    eat(i, p);
                } else if (p.held == 0) {
                    p.held = I_FISH;
                    items.remove(k);
                    addFx(X_BOX, p.b.x, p.b.y + 0.3F, p.b.z, 0, 0, 0);
                }
                continue;
            }
            if (it.type == I_BANANA && it.state == S_FLOOR && d < 0.6F && p.held == 0 && !p.inBox) {
                p.held = I_BANANA;
                items.remove(k);
                addFx(X_BOX, p.b.x, p.b.y + 0.3F, p.b.z, 0, 0, 0);
            } else if (it.type == I_BANANA && it.state == S_PEEL && d < 0.5F && p.slipT <= 0 && !p.sneak && p.jy < 0.05F && moved > dt * WALK * 0.3F) {
                // шкурка: долгий смешной проезд с кувырком
                float m = (float) Math.hypot(p.vx, p.vz);
                p.slipT = 1.7F;
                p.slipCd = 2.0F;
                p.vx = p.vx / Math.max(0.01F, m) * 6.0F;
                p.vz = p.vz / Math.max(0.01F, m) * 6.0F;
                p.warp++;
                p.silly += 2;
                items.remove(k);
                events |= E_SLIP;
                addFx(X_PEEL, p.b.x, p.b.y + 0.2F, p.b.z, 0, 0, 0);
                addFx(X_SLIP, p.b.x, p.b.y + 0.1F, p.b.z, 0, 0, 0);
                feed(F_PEEL, i, -1);
            } else if (it.type == I_DUCK && d < 0.5F && it.cd <= 0 && !p.sneak && moved > dt * 0.5F) {
                it.cd = 1.2F;
                it.vx = (it.x - p.b.x) / Math.max(0.1F, d) * 2.2F;
                it.vz = (it.z - p.b.z) / Math.max(0.1F, d) * 2.2F;
                addFx(X_SQUEAK, it.x, it.y + 0.1F, it.z, 0, 0, 0);
            }
        }
    }

    /** Съесть рыбку: «ням» и 6 секунд бегает быстрее. */
    void eat(int i, Player p) {
        p.fishT = 6.0F;
        if (mode == M_FIGHT && p.lives < FIGHT_LIVES) {
            p.lives++;   // в подушечной битве рыбка лечит сердечко
        }
        addFx(X_EAT, p.b.x, p.b.y + 0.6F, p.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = i;
    }

    private void throwBanana(int i) {
        Player p = players[i];
        int type = p.held;
        p.held = 0;
        Item it = new Item();
        it.id = nextId++;
        it.type = type;
        it.state = S_FLY;
        it.owner = i;
        float cp = (float) Math.cos(p.pitch);
        float dx = (float) Math.sin(p.yaw) * cp;
        float dz = (float) Math.cos(p.yaw) * cp;
        it.x = p.b.x + dx * 0.3F;
        it.y = p.eyeY() - 0.2F;
        it.z = p.b.z + dz * 0.3F;
        it.lvl = p.b.lvl;
        it.vx = dx * 6.5F;
        it.vz = dz * 6.5F;
        it.vy = 2.5F - (float) Math.sin(p.pitch) * 4;
        items.add(it);
        p.swingT = 0.25F;
        events |= E_THROW;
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
        if (!hunt && roundTime() - time <= HUNT_LEFT && mode != M_SURVIVOR && !party()) {
            hunt = true;
            events |= E_HUNT;
            feed(F_HUNT, -1, -1);
        }
        weather(dt);
        boolean high = tide() > 0.5F;
        if (high && !tideWas) {
            feed(F_TIDE, -1, -1);
        }
        tideWas = high;
        if (!party()) {
            coinsTick(dt);
        }
        if (mode == M_HOT) {
            hotTick(dt);
        } else if (mode == M_HIDE) {
            hideTick(dt);
        }
        actions();
        shotsTick(dt);
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].role == KILLER) {
                pillowTick(i, dt);
            }
        }
        itemsTick(dt);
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
        p.chatT = Math.max(0, p.chatT - dt);
        p.invulT = Math.max(0, p.invulT - dt);
        p.sneezeT = Math.max(0, p.sneezeT - dt);
        p.catnipT = Math.max(0, p.catnipT - dt);
        p.fishT = Math.max(0, p.fishT - dt);
        if (p.sneezeAt > 0 && time >= p.sneezeAt && phase == PLAY) {
            p.sneezeAt = -1;
            if (p.alive) {
                // «Апчхи!» — аллергия на перья выдаёт злодея (слышно метров за 10)
                p.sneezeT = 1.4F;
                addFx(X_SNEEZE, p.b.x, p.b.y + 0.8F, p.b.z, 0, 0, 0);
                fx.get(fx.size() - 1).who = indexOf(p);
            }
        }
        if (p.disguiseT > 0) {
            p.disguiseT -= dt;
            if (p.disguiseT <= 0 || !p.alive) {
                p.disguise = -1;
                p.disguiseT = 0;
            }
        }
        if (p.alive) {
            int c = cellOf(p);
            p.hidden = p.inBox || p.prop > 0 && !p.moving && p.jy < 0.05F || c >= 0 && map.hide[c] && (p.sneak || !p.moving) && p.jy < 0.05F;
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
            p.b.x = Math.max(map.minX, Math.min(map.maxX, p.b.x + wx * sp * dt));   // дух летает только в доме
            p.b.z = Math.max(map.minZ, Math.min(map.maxZ, p.b.z + wz * sp * dt));
            float up = (p.inUp ? 1 : 0) - (p.inDown ? 1 : 0);
            p.spiritY = Math.max(MysteryMap.base(0) + 0.3F, Math.min(map.maxY, p.spiritY + up * sp * 0.7F * dt));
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
        float speed = (p.sneak ? SNEAK : WALK) * speedMul() * (p.fishT > 0 ? 1.25F : 1.0F);
        int tc = cellOf(p);
        if (tc >= 0 && map.tide[tc] && tide() > 0.5F) {
            speed *= 0.72F;   // по колено в воде
        }
        if (p.catnipT > 0) {
            speed = 0;   // под мятой котик танцует на месте
        }
        if (mode == M_HOT && hot >= 0 && players[hot] == p) {
            speed *= 1.12F;   // с горячей подушкой бегают быстрее — догнать и передать
        } else if (mode == M_HIDE && p.role == KILLER) {
            speed = counting() ? 0 : speed * 1.04F;   // ищущий считает с закрытыми глазами
        }
        if (p.inBox || p.prop > 0) {
            speed = SNEAK * 0.9F;
        }
        if (p.role == KILLER && (hunt || mode == M_RACE)) {
            speed *= 1.15F;   // в «Тараканьих бегах» злодей шустрее с самого начала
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
        if (p.inJump && p.jy <= 0.001F && p.vy <= 0 && !(mode == M_HIDE && p.role == KILLER && counting())) {
            p.vy = 4.2F;
            events |= E_JUMP;
        }
        p.inJump = false;
        gravity(p, dt);
        int idx = indexOf(p);
        if (idx >= 0) {
            touchItems(idx, p, moved, dt);
        }
        // лужа: на бегу — шлёп!
        int c = cellOf(p);
        if (puddleAt(c) && !p.sneak && !p.inBox && p.jy < 0.05F && p.slipCd <= 0 && moved > dt * WALK * 0.6F) {
            p.slipT = 1.1F;
            p.slipCd = 2.5F;
            float m = (float) Math.hypot(p.vx, p.vz);
            p.vx = p.vx / Math.max(0.01F, m) * 4.5F;
            p.vz = p.vz / Math.max(0.01F, m) * 4.5F;
            events |= E_SLIP;
            addFx(X_SLIP, p.b.x, p.b.y + 0.1F, p.b.z, 0, 0, 0);
        }
    }

    int indexOf(Player p) {
        for (int i = 0; i < MAX; i++) {
            if (players[i] == p) {
                return i;
            }
        }
        return -1;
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
                    if (p.pointAt >= 0 && phase == PLAY) {
                        players[p.pointAt].accused++;
                    }
                    events |= E_EMOTE;
                    if (p.alive && (p.wantEmote == 0 || p.wantEmote == 3)) {
                        addFx(p.wantEmote == 3 ? X_MEOW_ANGRY : X_MEOW, p.b.x, p.b.y + 0.7F, p.b.z, 0, 0, 0);
                        fx.get(fx.size() - 1).who = i;
                    }
                }
                p.wantEmote = -1;
            }
            if (p.wantAct) {
                p.wantAct = false;
                act(i);
            }
            if (p.wantAttack) {
                p.wantAttack = false;
                if (p.alive && phase == PLAY && p.catnipT <= 0 && mode == M_HOT) {
                    if (i == hot && !p.inBox) {
                        hotSwing(i);
                    }
                } else if (p.alive && phase == PLAY && p.catnipT <= 0) {
                    if (p.inBox && (p.role == KILLER && p.pillow || p.armed())) {
                        leaveBox(i);   // выскочить из коробки и сразу ударить
                    }
                    if (!p.inBox && p.role == KILLER && p.pillow) {
                        melee(i);
                    } else if (!p.inBox && p.armed()) {
                        shoot(i);
                    }
                }
            }
            if (p.wantThrow) {
                p.wantThrow = false;
                if (p.alive && phase == PLAY && !p.inBox && p.catnipT <= 0) {
                    if (p.held == I_BANANA || p.held == I_FISH) {
                        throwBanana(i);
                    } else if (p.role == KILLER && p.pillow && p.throwCd <= 0 && !truce()) {
                        throwPillow(i);
                    }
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
        if (p.inBox) {
            leaveBox(i);
            return;
        }
        if (p.prop > 0) {
            unprop(i);
            return;
        }
        // злодей надевает шапку и шёрстку выбитого котика
        if (p.role == KILLER && phase == PLAY && !party()) {
            int body = bodyNear(p);
            if (body >= 0) {
                p.disguise = body;
                p.disguiseT = DISGUISE_TIME;
                players[body].bodyUsed = true;
                addFx(X_DISGUISE, p.b.x, p.b.y + 0.5F, p.b.z, 0, 0, 0);
                addFx(X_POOF, p.b.x, p.b.y + 0.5F, p.b.z, 0, 0, 0);
                feed(F_DISGUISE, i, body);
                return;
            }
        }
        Item box = secretNear(p) >= 0 ? null : boxNear(p);
        if (box != null && phase != END) {
            p.inBox = true;
            box.state = S_WORN;
            box.owner = i;
            p.held = 0;
            addFx(X_BOX, p.b.x, p.b.y + 0.4F, p.b.z, 0, 0, 0);
            return;
        }
        int s = secretNear(p);
        if (s < 0 && mode == M_HIDE && p.role != KILLER && phase != END && p.held != I_FISH) {
            // прятки: E — превратиться в предмет (замри — и тебя не отличить от мебели)
            p.prop = 1 + rnd.nextInt(3);
            p.held = 0;
            addFx(X_POOF, p.b.x, p.b.y + 0.4F, p.b.z, 0, 0, 0);
            addFx(X_DISGUISE, p.b.x, p.b.y + 0.4F, p.b.z, 0, 0, 0);
            return;
        }
        if (s < 0 && p.held == I_FISH) {
            p.held = 0;
            eat(i, p);
            return;
        }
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

    void unprop(int i) {
        Player p = players[i];
        if (p.prop == 0) {
            return;
        }
        p.prop = 0;
        addFx(X_POOF, p.b.x, p.b.y + 0.4F, p.b.z, 0, 0, 0);
    }

    void leaveBox(int i) {
        Player p = players[i];
        if (!p.inBox) {
            return;
        }
        p.inBox = false;
        for (Item it : items) {
            if (it.type == I_BOX && it.state == S_WORN && it.owner == i) {
                it.state = S_FLOOR;
                it.owner = -1;
                it.x = p.b.x + (float) Math.sin(p.yaw) * -0.5F;
                it.z = p.b.z + (float) Math.cos(p.yaw) * -0.5F;
                it.lvl = p.b.lvl;
                it.y = p.b.y;
                it.vy = p.yaw;
            }
        }
        addFx(X_BOX, p.b.x, p.b.y + 0.4F, p.b.z, 0, 0, 0);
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
            if (d > range || d < 0.1F || q.hidden && d > 1.3F && players[i].alive) {
                continue;   // спрятавшегося (и котика в коробке) прицел не выдаёт
            }
            float ang = (float) Math.acos(Math.max(-1, Math.min(1, (qx * dx + qy * dy + qz * dz) / d)));
            if (ang < bestA && clear(ex, ey, ez, q.b.x, q.b.y + 0.5F, q.b.z)) {
                bestA = ang;
                best = j;
            }
        }
        return best;
    }

    /** «Последний герой»: первые секунды злодеи только разбегаются. */
    boolean truce() {
        return phase == PLAY && time < truceEnd();
    }

    /** Когда в начале раунда подушки становятся опасны. */
    float truceEnd() {
        return switch (mode) {
            case M_SURVIVOR -> 8;
            case M_FIGHT -> 3;
            case M_HIDE -> HIDE_TIME;
            default -> KILLER_START;
        };
    }

    private void melee(int i) {
        Player p = players[i];
        if (p.atkCd > 0 || truce()) {
            return;
        }
        p.atkCd = mode == M_FIGHT ? 1.5F : MELEE_CD;
        p.atkMax = p.atkCd;
        p.swingT = 0.4F;
        events |= E_SWING;
        p.disguiseT = Math.min(p.disguiseT, 0.01F);
        float fx = (float) Math.sin(p.yaw);
        float fz = (float) Math.cos(p.yaw);
        int best = -1;
        float bd = MELEE_RANGE;
        for (int j = 0; j < MAX; j++) {
            Player q = players[j];
            if (!canHit(i, j)) {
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

    /** Злодей кого-то выбил: перезарядка и «аллергия на перья» — чихнёт один раз в случайный момент. */
    private void afterKill(Player k) {
        if (party()) {
            k.atkCd = Math.max(k.atkCd, MELEE_CD);
            k.atkMax = Math.max(k.atkMax, MELEE_CD);
            return;
        }
        if (mode == M_SURVIVOR) {
            k.atkCd = Math.max(k.atkCd, 2.0F);
            k.atkMax = Math.max(k.atkMax, 2.0F);
            return;
        }
        k.atkCd = Math.max(k.atkCd, KILL_CD);
        k.atkMax = KILL_CD;
        k.throwCd = Math.max(k.throwCd, KILL_CD);
        if (k.sneezeAt < 0) {
            k.sneezeAt = time + 5 + rnd.nextFloat() * 15;
        }
    }

    private void throwPillow(int i) {
        Player p = players[i];
        p.pillow = false;
        p.swingT = 0.35F;
        p.disguiseT = Math.min(p.disguiseT, 0.01F);
        p.pState = 1;
        p.pT = 0;
        p.pThrow = nextId++;
        float cp = (float) Math.cos(p.pitch);
        float dx = (float) Math.sin(p.yaw) * cp;
        float dy = -(float) Math.sin(p.pitch);
        float dz = (float) Math.cos(p.yaw) * cp;
        p.ppx = p.b.x + dx * 0.3F;
        p.ppy = p.eyeY() - 0.1F;
        p.ppz = p.b.z + dz * 0.3F;
        // летит прямо и быстро, как метательный нож
        p.pvx = dx * 21;
        p.pvy = dy * 21;
        p.pvz = dz * 21;
        p.pLvl = p.b.lvl;
        events |= E_THROW;
    }

    private void pillowTick(int i, float dt) {
        Player k = players[i];
        if (k.pState == 0) {
            return;
        }
        k.pT += dt;
        if (k.pState == 1) {
            int steps = 4;
            for (int s = 0; s < steps; s++) {
                float h = dt / steps;
                float nx = k.ppx + k.pvx * h;
                float ny = k.ppy + k.pvy * h;
                float nz = k.ppz + k.pvz * h;
                for (int j = 0; j < MAX; j++) {
                    Player q = players[j];
                    if (!canHit(i, j)) {
                        continue;
                    }
                    if (Math.hypot(q.b.x - nx, q.b.z - nz) < 0.45F && ny > q.b.y - 0.1F && ny < q.b.y + 1.05F) {
                        knock(j, i, C_PILLOW);
                        land(i, k.ppx, k.ppy, k.ppz);
                        return;
                    }
                }
                if (solid(nx, ny, nz) || k.pT > 1.5F) {
                    land(i, k.ppx, k.ppy, k.ppz);
                    return;
                }
                k.ppx = nx;
                k.ppy = ny;
                k.ppz = nz;
            }
        } else if (k.pState == 2 && (k.pT > PILLOW_RETURN || !k.alive)) {
            // волшебная подушка возвращается сама
            k.pState = 0;
            k.pillow = k.alive;
            events |= E_PILLOW_BACK;
        }
    }

    /** Подушка упала: на ближайшую клетку пола, куда злодей может дойти. */
    private void land(int i, float x, float y, float z) {
        Player k = players[i];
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
            k.pState = 0;
            k.pillow = true;
            events |= E_PILLOW_BACK;
            return;
        }
        k.pState = 2;
        k.pT = 0;
        k.pLvl = MysteryMap.lvlOf(bestC);
        k.ppx = MysteryMap.xOf(bestC) + 0.5F;
        k.ppz = MysteryMap.zOf(bestC) + 0.5F;
        float s = map.surface(k.pLvl, MysteryMap.xOf(bestC), MysteryMap.zOf(bestC), k.ppx, k.ppz);
        k.ppy = Float.isNaN(s) ? MysteryMap.base(k.pLvl) : s;
        addFx(X_FEATHERS, k.ppx, k.ppy + 0.2F, k.ppz, 0, 0, 0);
        fx.get(fx.size() - 1).who = i;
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
        if (p.gunCd > 0 || p.ammo == 0) {
            return;
        }
        if (p.ammo > 0) {
            p.ammo--;
        }
        p.gunCd = mode == M_SURVIVOR ? 1.15F : mode == M_RACE ? GUN_CD * 1.4F : GUN_CD;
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
        if (!q.alive || q.invulT > 0 && cause == C_PILLOW) {
            return;
        }
        if (mode == M_HIDE && cause == C_PILLOW) {
            found(j, by);
            return;
        }
        if (q.lives > 1 && cause == C_PILLOW) {
            // герой держит удар: отлетает, теряет сердечко и пару секунд неуязвим
            q.lives--;
            q.invulT = mode == M_FIGHT ? 3.0F : 2.5F;
            if (mode == M_FIGHT && by >= 0) {
                players[by].stars++;
            }
            if (by >= 0) {
                float ddx = q.b.x - players[by].b.x;
                float ddz = q.b.z - players[by].b.z;
                float dl = Math.max(0.01F, (float) Math.hypot(ddx, ddz));
                q.slipT = 0.6F;
                q.slipCd = 1.0F;
                q.vx = ddx / dl * 7.0F;
                q.vz = ddz / dl * 7.0F;
                q.warp++;
            }
            events |= E_KNOCK;
            addFx(X_FEATHERS, q.b.x, q.b.y + 0.6F, q.b.z, 0, 0, 0);
            fx.get(fx.size() - 1).who = by;
            addFx(X_MEOW_ANGRY, q.b.x, q.b.y + 0.6F, q.b.z, 0, 0, 0);
            fx.get(fx.size() - 1).who = j;
            return;
        }
        q.alive = false;
        q.knockT = 0;
        q.cause = cause;
        q.knockedBy = by;
        // глупые выбывания: на банане, в коробке, во время танца, первым
        if (q.slipT > 0) {
            q.silly += 4;
        }
        if (q.inBox) {
            q.silly += 3;
        }
        if (q.emote == 1) {
            q.silly += 4;
        }
        if (cause == C_OOPS) {
            q.silly += 5;
        }
        boolean first = true;
        for (Player o : players) {
            first &= o == q || !o.here || o.alive;
        }
        if (first) {
            q.silly += 1;
        }
        if (q.inBox) {
            leaveBox(indexOf(q));
        }
        unprop(indexOf(q));
        q.held = 0;
        q.disguise = -1;
        q.disguiseT = 0;
        q.sx = q.b.x;
        q.sz = q.b.z;
        // от подушки котик улетает кувырком на пару метров (до стены)
        float fx0 = 0;
        float fz0 = 0;
        if (cause == C_PILLOW && by >= 0) {
            Player a = players[by];
            float ddx = q.b.x - a.b.x;
            float ddz = q.b.z - a.b.z;
            float dl = Math.max(0.01F, (float) Math.hypot(ddx, ddz));
            fx0 = ddx / dl;
            fz0 = ddz / dl;
            MysteryMap.Body fly = new MysteryMap.Body();
            fly.x = q.b.x;
            fly.z = q.b.z;
            fly.y = q.b.y;
            fly.lvl = q.b.lvl;
            fly.r = 0.25F;
            for (int s = 0; s < 22; s++) {
                map.move(fly, fx0 * 0.1F, fz0 * 0.1F);
            }
            q.b.x = fly.x;
            q.b.z = fly.z;
            q.b.y = fly.y;
            q.b.lvl = fly.lvl;
        }
        q.dx = q.b.x;
        q.dy = q.b.y;
        q.dz = q.b.z;
        q.dl = q.b.lvl;
        q.dyaw = q.yaw;
        boolean soft = cause == C_PILLOW || cause == C_BOOM;
        addFx(soft ? X_MEOW_ANGRY : X_HISS, q.sx, q.b.y + 0.6F, q.sz, 0, 0, 0);
        fx.get(fx.size() - 1).who = j;
        q.emote = -1;
        q.hidden = false;
        q.slipT = 0;
        q.jy = 0;
        events |= soft ? E_KNOCK : E_SOAK;
        addFx(soft ? X_FEATHERS : X_SPLASH, q.b.x, q.b.y + 0.6F, q.b.z, 0, 0, 0);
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
            afterKill(players[by]);
            feed(F_KNOCK, j, -1);
        }
        if (q.gun) {
            dropGun(q);
        }
        q.oneShot = false;
        if (q.role == KILLER) {
            q.pState = 0;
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
                    if (p.ammo >= 0) {
                        p.ammo = Math.min(20, p.ammo + 2);   // герой: монетка — два заряда воды
                        p.coins = 0;
                        continue;
                    }
                    if (p.role != KILLER && !p.armed() && p.coins >= COINS_FOR_GUN) {
                        p.coins -= COINS_FOR_GUN;
                        p.oneShot = true;
                        feed(F_COIN_GUN, i, -1);
                    }
                }
            }
            if (gunDropped && p.role != KILLER && !p.gun && !p.inBox && p.b.lvl == gl && Math.hypot(gx - p.b.x, gz - p.b.z) < 0.7F) {
                gunDropped = false;
                p.gun = true;
                p.oneShot = false;
                p.tookGun = true;
                events |= E_GUN_PICK;
                feed(F_GUN_PICK, i, -1);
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

    /** Подушечная битва по времени: больше сердечек, потом больше выбитых. */
    private int leader() {
        int best = -1;
        float bs = -1;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (p.here && p.alive) {
                float sc = p.lives * 100 + p.kills * 10 + p.stars;
                if (sc > bs) {
                    bs = sc;
                    best = i;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ прятки
    /** Ищущий нашёл (стукнул подушкой) — найденный тоже становится ищущим. */
    private void found(int j, int by) {
        Player q = players[j];
        if (q.role == KILLER || !q.alive) {
            return;
        }
        if (q.inBox) {
            leaveBox(j);
        }
        unprop(j);
        q.role = KILLER;
        q.pillow = true;
        q.pState = 0;
        q.atkCd = 2.0F;
        q.atkMax = 2.0F;
        q.throwCd = 3.0F;
        q.hidden = false;
        q.invulT = 1.0F;
        if (by >= 0) {
            Player a = players[by];
            a.kills++;
            a.stars += 2;
            float ddx = q.b.x - a.b.x;
            float ddz = q.b.z - a.b.z;
            float dl = Math.max(0.01F, (float) Math.hypot(ddx, ddz));
            q.slipT = 0.45F;
            q.slipCd = 1.0F;
            q.vx = ddx / dl * 5.0F;
            q.vz = ddz / dl * 5.0F;
            q.warp++;
        }
        events |= E_KNOCK;
        addFx(X_FEATHERS, q.b.x, q.b.y + 0.6F, q.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = by;
        addFx(X_FOUND, q.b.x, q.b.y + 0.7F, q.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = j;
        feed(F_FOUND, j, by);
    }

    private void hideTick(float dt) {
        if (time >= HIDE_TIME && time - dt < HIDE_TIME) {
            events |= E_GO;
        }
        if (time < HIDE_TIME) {
            return;
        }
        meowIn -= dt;
        if (meowIn <= 0) {
            // перекличка: все спрятавшиеся громко мяукают — ищущим подсказка, им самим очки
            meowIn = timeLeft() < 45 ? 15 : 30;
            boolean any = false;
            for (int i = 0; i < MAX; i++) {
                Player p = players[i];
                if (p.here && p.alive && p.role != KILLER) {
                    addFx(X_TAUNT, p.b.x, p.b.y + 0.7F, p.b.z, 0, 0, 0);
                    fx.get(fx.size() - 1).who = i;
                    p.stars++;
                    any = true;
                }
            }
            if (any) {
                feed(F_TAUNT, -1, -1);
            }
        }
    }

    // ------------------------------------------------------------------ горячая подушка
    private void hotTick(float dt) {
        if (hot >= 0 && !(players[hot].here && players[hot].alive)) {
            hot = -1;
            hotWait = 1.5F;
        }
        if (hot < 0) {
            hotWait -= dt;
            if (hotWait <= 0 && aliveCount() >= 2) {
                newHot();
            }
            return;
        }
        hotT -= dt;
        hotCd -= dt;
        Player h = players[hot];
        if (hotCd <= 0 && !h.inBox) {
            // касание: подушка перескакивает к тому, кого догнали
            int best = -1;
            float bd = 0.95F;
            for (int j = 0; j < MAX; j++) {
                Player q = players[j];
                if (j == hot || !q.here || !q.alive || Math.abs(q.b.y - h.b.y) > 1.0F || j == hotFrom && hotCd > -1.0F) {
                    continue;
                }
                float d = (float) Math.hypot(q.b.x - h.b.x, q.b.z - h.b.z);
                if (d < bd) {
                    bd = d;
                    best = j;
                }
            }
            if (best >= 0) {
                passHot(best);
            }
        }
        if (hotT <= 0) {
            boom();
        }
    }

    private void newHot() {
        List<Integer> c = new ArrayList<>();
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].alive) {
                c.add(i);
            }
        }
        if (c.isEmpty()) {
            return;
        }
        hot = c.get(rnd.nextInt(c.size()));
        hotMax = 8 + 1.1F * c.size() + rnd.nextFloat() * 4;
        hotT = hotMax;
        hotFrom = -1;
        hotCd = 1.2F;
        events |= E_HOT;
        Player h = players[hot];
        addFx(X_PASS, h.b.x, h.b.y + 0.8F, h.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = hot;
        feed(F_HOT, hot, -1);
    }

    private void passHot(int j) {
        hotFrom = hot;
        hot = j;
        hotCd = 0.5F;
        players[hotFrom].stars++;
        Player q = players[j];
        addFx(X_PASS, q.b.x, q.b.y + 0.8F, q.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = j;
        if (rnd.nextFloat() < 0.5F) {
            addFx(X_MEOW_ANGRY, q.b.x, q.b.y + 0.7F, q.b.z, 0, 0, 0);   // «ай, горячо!»
            fx.get(fx.size() - 1).who = j;
        }
    }

    /** ЛКМ с горячей подушкой: сунуть её тому, кто перед носом. */
    private void hotSwing(int i) {
        Player p = players[i];
        if (p.atkCd > 0) {
            return;
        }
        p.atkCd = 0.45F;
        p.atkMax = 0.45F;
        p.swingT = 0.4F;
        events |= E_SWING;
        if (hotCd > 0) {
            return;
        }
        float fx0 = (float) Math.sin(p.yaw);
        float fz0 = (float) Math.cos(p.yaw);
        int best = -1;
        float bd = MELEE_RANGE + 0.1F;
        for (int j = 0; j < MAX; j++) {
            Player q = players[j];
            if (j == i || !q.here || !q.alive || Math.abs(q.b.y - p.b.y) > 1.0F || j == hotFrom && hotCd > -1.0F) {
                continue;
            }
            float dx = q.b.x - p.b.x;
            float dz = q.b.z - p.b.z;
            float d = (float) Math.hypot(dx, dz);
            float dot = d < 0.01F ? 1 : (dx * fx0 + dz * fz0) / d;
            if (d < bd && (dot > 0.4F || d < 0.7F) && clear(p.b.x, p.b.y + 0.5F, p.b.z, q.b.x, q.b.y + 0.5F, q.b.z)) {
                bd = d;
                best = j;
            }
        }
        if (best >= 0) {
            passHot(best);
        }
    }

    /** Бабах: подушка лопнула облаком перьев, держатель выбывает. */
    private void boom() {
        int h = hot;
        int from = hotFrom;
        hot = -1;
        hotFrom = -1;
        hotWait = 3.0F;
        Player p = players[h];
        addFx(X_BOOM, p.b.x, p.b.y + 0.7F, p.b.z, 0, 0, 0);
        fx.get(fx.size() - 1).who = h;
        for (int k = 0; k < 3; k++) {
            float a = k * 2.1F;
            addFx(X_FEATHERS, p.b.x + (float) Math.cos(a) * 0.5F, p.b.y + 0.5F + k * 0.3F, p.b.z + (float) Math.sin(a) * 0.5F, 0, 0, 0);
            fx.get(fx.size() - 1).who = h;
        }
        addFx(X_POOF, p.b.x, p.b.y + 0.6F, p.b.z, 0, 0, 0);
        knock(h, -1, C_BOOM);
        if (from >= 0 && players[from].here) {
            players[from].stars += 2;
            players[from].kills++;
        }
        feed(F_BOOM, h, from);
    }

    private void checkWin() {
        if (mode == M_FIGHT || mode == M_HOT) {
            int alive = 0;
            int last = -1;
            for (int i = 0; i < MAX; i++) {
                if (players[i].here && players[i].alive) {
                    alive++;
                    last = i;
                }
            }
            if (alive <= 1) {
                champ = last;
                finish(W_SOLO, R_LAST);
            } else if (time >= roundTime()) {
                champ = mode == M_FIGHT ? leader() : -1;
                finish(W_SOLO, R_TIME);
            }
            return;
        }
        int killersIn = 0;
        int killersAlive = 0;
        int innocents = 0;
        boolean anySoaked = false;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (p.role == KILLER) {
                killersIn++;
                if (p.alive) {
                    killersAlive++;
                } else if (p.cause == C_WATER) {
                    anySoaked = true;
                }
            } else if (p.alive) {
                innocents++;
            }
        }
        if (killersIn == 0) {
            return;
        }
        if (killersAlive == 0) {
            finish(W_INNOCENTS, anySoaked ? R_SOAKED : R_LEFT);
        } else if (innocents == 0) {
            finish(W_KILLER, R_ALL_OUT);
        } else if (time >= roundTime()) {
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
        awards();
        if (party()) {
            award[0] = -1;   // в весёлых режимах некого подозревать и некому притворяться
            award[1] = -1;
        }
        int h = hero();
        if (h >= 0) {
            players[h].stars += 3;
        }
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (party()) {
                p.stars += Math.min(5, p.kills) + (p.alive ? 1 : 0) + (won(i) ? 3 : 0);
            } else if (p.role == KILLER) {
                p.stars += Math.min(5, p.kills) + (w == W_KILLER ? 3 : 0);
            } else {
                p.stars += (p.alive ? 2 : 0) + Math.min(2, p.coinsTotal / 5) + (w == W_INNOCENTS ? 1 : 0) + (p.tookGun ? 1 : 0);
            }
        }
    }

    /** Кто за кого голосует в конце (боты); ставит интерфейс. -1 — воздержался. */
    java.util.function.IntUnaryOperator voter;

    private void awards() {
        java.util.Arrays.fill(award, -1);
        for (Player p : players) {
            p.votes = p.accused;
        }
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && voter != null) {
                int v = voter.applyAsInt(i);
                if (v >= 0 && v < MAX && v != i && players[v].here) {
                    players[v].votes += 2;
                }
            }
        }
        int best = -1;
        int bv = 0;
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].votes > bv) {
                bv = players[i].votes;
                best = i;
            }
        }
        award[0] = best;
        // лучший актёр: злодей, который больше всех выбил, а подозревали его меньше всех
        best = -1;
        float bs = 0;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (p.here && p.role == KILLER) {
                float sc = p.kills * 3 + (p.alive ? 2 : 0) - p.votes * 0.7F + 0.5F;
                if (sc > bs) {
                    bs = sc;
                    best = i;
                }
            }
        }
        award[1] = best;
        best = -1;
        int bsil = 0;
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            if (p.here && !p.alive && p.silly > bsil) {
                bsil = p.silly;
                best = i;
            }
        }
        award[2] = best;
        best = -1;
        int bc = 2;
        for (int i = 0; i < MAX; i++) {
            if (players[i].here && players[i].coinsTotal > bc) {
                bc = players[i].coinsTotal;
                best = i;
            }
        }
        award[3] = best;
    }

    // ------------------------------------------------------------------ чат
    static final int CHAT_MAX = 80;

    /** Хозяин: добавить сообщение (обрезка, чистка). Выбывшие пишут только духам. */
    Chat say(int from, String text) {
        if (from < 0 || from >= MAX || !players[from].here || text == null) {
            return null;
        }
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < text.length() && b.length() < CHAT_MAX; k++) {
            char ch = text.charAt(k);
            if (ch >= ' ' && ch != 0x7F && !Character.isISOControl(ch) && !Character.isSurrogate(ch)) {
                b.append(ch);
            }
        }
        String t = b.toString().trim();
        if (t.isEmpty()) {
            return null;
        }
        Chat c = new Chat();
        c.id = nextId++;
        c.from = from;
        c.text = t;
        c.ghost = !players[from].alive && phase == PLAY;
        chat.add(c);
        if (chat.size() > 40) {
            chat.remove(0);
        }
        if (!c.ghost && phase == PLAY) {
            // мяукнул в чат — слышно рядом (тихо)
            Player p = players[from];
            p.chatT = 2.5F;
        }
        return c;
    }

    /** Видит ли игрок сообщение. */
    boolean canRead(int me, Chat c) {
        if (!c.ghost) {
            return true;
        }
        return me < 0 || phase == END || !players[me].alive;
    }

    /** Герой ночи: невинный (не детектив), который облил злодея; -1 — нет. */
    int hero() {
        for (int i = 0; i < MAX; i++) {
            Player q = players[i];
            if (q.here && q.role == KILLER && !q.alive && q.cause == C_WATER && q.knockedBy >= 0 && q.knockedBy < MAX
                    && players[q.knockedBy].role == INNOCENT) {
                return q.knockedBy;
            }
        }
        return -1;
    }

    boolean won(int i) {
        Player p = players[i];
        if (winner == W_SOLO) {
            return champ >= 0 ? i == champ : p.here && p.alive;
        }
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
        for (Chat c : chat) {
            c.t += dt;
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
        return phase == ROLES ? roundTime() : Math.max(0, roundTime() - time);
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
        o.writeByte(mode);
        o.writeByte(champ);
        o.writeByte(hot);
        o.writeFloat(hotT);
        o.writeFloat(hotMax);
        o.writeFloat(meowIn);
        for (int i = 0; i < MAX; i++) {
            Player p = players[i];
            int f1 = (p.here ? 1 : 0) | (p.bot ? 2 : 0) | (p.alive ? 4 : 0) | (p.spirit ? 8 : 0) | (p.hidden ? 16 : 0) | (p.sneak ? 32 : 0)
                    | (p.moving ? 64 : 0) | (p.gun ? 128 : 0);
            o.writeByte(f1);
            if (!p.here) {
                continue;
            }
            int f2 = (p.oneShot ? 1 : 0) | (p.slipT > 0 ? 2 : 0) | (p.wetT > 0 ? 4 : 0) | (p.pillow ? 8 : 0) | (p.inBox ? 16 : 0)
                    | (p.held == I_BANANA ? 32 : 0) | (p.disguise >= 0 ? 64 : 0) | (p.pState != 0 ? 128 : 0);
            o.writeByte(f2);
            if (p.disguise >= 0) {
                o.writeByte(p.disguise);
            }
            if (p.pState != 0) {
                o.writeByte(p.pState);
                o.writeFloat(p.ppx);
                o.writeFloat(p.ppy);
                o.writeFloat(p.ppz);
                o.writeByte(p.pLvl);
            }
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
            if (!p.alive) {
                o.writeFloat(p.sx);
                o.writeFloat(p.sz);
            }
            o.writeByte(Math.min(255, Math.round(p.swingT * 100)));
            o.writeByte(Math.min(255, Math.round(p.shotT * 100)));
            o.writeByte(Math.min(255, Math.round(p.atkCd * 20)));
            o.writeByte(Math.min(255, Math.round(p.throwCd * 10)));
            o.writeByte(Math.min(255, Math.round(p.gunCd * 20)));
            o.writeByte(p.coins);
            o.writeByte(Math.min(255, p.coinsTotal));
            o.writeByte(p.warp);
            o.writeByte(Math.min(15, p.lives) | (p.invulT > 0 ? 16 : 0));
            o.writeByte(p.ammo < 0 ? 255 : Math.min(254, p.ammo));
            o.writeByte((p.sneezeT > 0 ? 1 : 0) | (p.catnipT > 0 ? 2 : 0) | (p.fishT > 0 ? 4 : 0) | (p.held == I_FISH ? 8 : 0) | (p.prop & 3) << 4);
            o.writeByte(Math.min(255, Math.round(p.atkMax * 20)));
            boolean show = phase == END || party() || p.role == DETECTIVE && p.alive && p.gun;
            o.writeByte(show ? p.role : UNKNOWN);
            if (phase == END) {
                o.writeByte(p.kills);
                o.writeByte(p.stars);
                o.writeBoolean(p.tookGun);
                o.writeByte(Math.min(255, p.votes));
            }
        }
        if (phase == END) {
            for (int a : award) {
                o.writeByte(a);
            }
        }
        o.writeByte(Math.min(60, items.size()));
        for (int k = 0; k < Math.min(60, items.size()); k++) {
            Item it = items.get(k);
            o.writeInt(it.id);
            o.writeByte(it.type | (it.type == I_CATNIP ? (it.cd > 0 ? 1 : 0) : it.state) << 4);
            o.writeByte(it.lvl);
            o.writeFloat(it.x);
            o.writeFloat(it.y);
            o.writeFloat(it.z);
            o.writeByte(Math.round(it.vy * 20) & 255);
            o.writeByte(it.owner);
        }
        o.writeByte(racePuddles.size());
        for (int c : racePuddles) {
            o.writeShort(c);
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
        mode = in.readUnsignedByte();
        champ = in.readByte();
        hot = in.readByte();
        hotT = in.readFloat();
        hotMax = Math.max(0.1F, in.readFloat());
        meowIn = in.readFloat();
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
            p.inBox = (f2 & 16) != 0;
            p.held = (f2 & 32) != 0 ? I_BANANA : 0;
            p.disguise = (f2 & 64) != 0 ? in.readUnsignedByte() : -1;
            p.disguiseT = p.disguise >= 0 ? 1 : 0;
            if ((f2 & 128) != 0) {
                p.pState = in.readUnsignedByte();
                p.ppx = in.readFloat();
                p.ppy = in.readFloat();
                p.ppz = in.readFloat();
                p.pLvl = in.readUnsignedByte();
            } else {
                p.pState = 0;
            }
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
            if (!p.alive) {
                p.sx = in.readFloat();
                p.sz = in.readFloat();
            }
            p.swingT = in.readUnsignedByte() / 100.0F;
            p.shotT = in.readUnsignedByte() / 100.0F;
            p.atkCd = in.readUnsignedByte() / 20.0F;
            p.throwCd = in.readUnsignedByte() / 10.0F;
            p.gunCd = in.readUnsignedByte() / 20.0F;
            p.coins = in.readUnsignedByte();
            p.coinsTotal = in.readUnsignedByte();
            int warp = in.readUnsignedByte();
            int lv = in.readUnsignedByte();
            p.lives = lv & 15;
            p.invulT = (lv & 16) != 0 ? 0.5F : 0;
            int am = in.readUnsignedByte();
            p.ammo = am == 255 ? -1 : am;
            int f3 = in.readUnsignedByte();
            p.sneezeT = (f3 & 1) != 0 ? 0.5F : 0;
            p.catnipT = (f3 & 2) != 0 ? 0.5F : 0;
            p.fishT = (f3 & 4) != 0 ? 0.5F : 0;
            if ((f3 & 8) != 0) {
                p.held = I_FISH;
            }
            p.prop = f3 >> 4 & 3;
            p.atkMax = Math.max(0.05F, in.readUnsignedByte() / 20.0F);
            int role = in.readUnsignedByte();
            if (phase == END) {
                p.kills = in.readUnsignedByte();
                p.stars = in.readUnsignedByte();
                p.tookGun = in.readBoolean();
                p.votes = in.readUnsignedByte();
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
        if (phase == END) {
            for (int k = 0; k < award.length; k++) {
                award[k] = in.readByte();
            }
        }
        int ni = in.readUnsignedByte();
        items.clear();
        for (int k = 0; k < ni; k++) {
            Item it = new Item();
            it.id = in.readInt();
            int ts = in.readUnsignedByte();
            it.type = ts & 15;
            it.state = ts >> 4;
            it.lvl = in.readUnsignedByte();
            it.x = in.readFloat();
            it.y = in.readFloat();
            it.z = in.readFloat();
            it.vy = in.readUnsignedByte() / 20.0F;
            it.owner = in.readByte();
            items.add(it);
        }
        int np = in.readUnsignedByte();
        racePuddles.clear();
        for (int k = 0; k < np; k++) {
            racePuddles.add((int) in.readShort());
        }
        java.util.Arrays.fill(coins, -1);
        int nc = in.readUnsignedByte();
        for (int k = 0; k < nc; k++) {
            int c = in.readShort();
            if (k < COIN_SLOTS) {
                coins[k] = c;
            }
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
        for (Chat c : chat) {
            c.t += dt;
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
            p.b.x = Math.max(map.minX, Math.min(map.maxX, x));
            p.b.z = Math.max(map.minZ, Math.min(map.maxZ, z));
            p.spiritY = Math.max(MysteryMap.base(0) + 0.3F, Math.min(map.maxY, sy));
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
        if (d > Math.max(1.5F, dt * WALK * 2.5F * speedMul()) + 0.5F) {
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
        touchItems(i, p, d, dt);
        if (puddleAt(c) && !sneak && !p.inBox && p.jy < 0.05F && p.slipCd <= 0 && d > dt * WALK * 0.6F) {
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
            boolean mate = me >= 0 && players[me].role == KILLER && players[i].role == KILLER;
            r[i] = (byte) (all || i == me || mate ? players[i].role : UNKNOWN);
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
