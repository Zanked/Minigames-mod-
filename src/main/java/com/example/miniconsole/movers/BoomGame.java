package com.example.miniconsole.movers;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Логика «Хлопушек»: котики ставят хлопушки на клетчатой арене, взрыв конфетти идёт крестом, ломает коробки и
 * выбивает соперников. Пять карт, четыре режима. Не знает про Minecraft; в мультиплеере матч считает хозяин комнаты
 * и рассылает снимки {@link #write}, гости применяют их через {@link #read}.
 */
final class BoomGame {
    static final int W = 15;
    static final int H = 11;
    static final int N = W * H;

    // ---- клетки
    static final byte FLOOR = 0;
    static final byte WALL = 1;
    static final byte CRATE = 2;
    static final byte ICE = 3;
    static final byte BELT_L = 4;
    static final byte BELT_R = 5;
    static final byte BELT_U = 6;
    static final byte BELT_D = 7;
    static final byte PORTAL = 8;
    /** Поршень втянут (пол); выдвинутый поршень — WALL, клетки поршней знает {@link #piston(int)}. */
    static final byte PISTON = 9;
    static final byte SPRING = 10;

    // ---- призы
    static final int I_NONE = 0;
    static final int I_BOMB = 1;
    static final int I_FIRE = 2;
    static final int I_SPEED = 3;
    static final int I_KICK = 4;
    static final int I_SHIELD = 5;
    static final int I_GHOST = 6;
    static final int I_COIN = 7;
    static final int I_STICKY = 8;
    static final int I_REMOTE = 9;
    static final int I_GLOVE = 10;
    static final int I_MIRROR = 11;
    static final int ITEMS = 12;

    // ---- режимы
    static final int CLASSIC = 0;
    static final int TEAMS = 1;
    static final int CROWN = 2;
    static final int COINS = 3;
    static final int WAVES = 4;
    static final int MODES = 5;
    static final int MAP_DARK = 5;
    static final int MAP_PISTONS = 6;
    static final int MAP_SPRINGS = 7;
    static final int MAPS = 8;

    // ---- направления: 0 — стоять
    static final int NONE = 0;
    static final int LEFT = 1;
    static final int RIGHT = 2;
    static final int UP = 3;
    static final int DOWN = 4;
    static final int[] DX = {0, -1, 1, 0, 0};
    static final int[] DZ = {0, 0, 0, 1, -1};

    // ---- фазы
    static final int READY = 0;
    static final int PLAY = 1;
    static final int ROUND_END = 2;
    static final int MATCH_END = 3;
    /** «Волны»: передышка и лавка между волнами. */
    static final int SHOP = 4;

    // ---- звуки-события (биты)
    static final int E_PLACE = 1;
    static final int E_BOOM = 2;
    static final int E_ITEM = 4;
    static final int E_OUT = 8;
    static final int E_KICK = 16;
    static final int E_SHIELD = 32;
    static final int E_CROWN = 64;
    static final int E_COIN = 128;
    static final int E_FALL = 256;
    static final int E_PORTAL = 512;
    static final int E_ROUND = 1024;
    static final int E_HURRY = 2048;
    static final int E_THROW = 4096;
    static final int E_MIRROR = 8192;
    static final int E_STICK = 16384;
    static final int E_WAVE = 32768;
    static final int E_ENEMY = 65536;
    static final int E_BLOW = 131072;
    static final int E_JUMP = 262144;
    static final int E_PISTON = 524288;
    static final int E_BUY = 1 << 20;
    static final int E_HIT = 1 << 21;

    static final float FUSE = 2.4F;
    static final float FLAME = 0.5F;
    static final float SUDDEN = 70.0F;
    /** Через столько секунд после начала обвала падает и середина арены. */
    static final float LAST_STAND = 62.0F;
    static final int ROUNDS_TO_WIN = 3;
    static final float CROWN_GOAL = 25.0F;
    static final int COIN_GOAL = 20;
    static final float TIMED = 150.0F;
    static final float REMOTE_FUSE = 12.0F;
    static final float THROW_TIME = 0.42F;
    static final float JUMP_TIME = 0.55F;
    static final float PISTON_CYCLE = 4.0F;
    static final float SHOP_TIME = 10.0F;
    static final float BLOW_COOLDOWN = 4.0F;

    // ---- лавка «Волн»: что продаётся и почём (монеты за выбитых пылесосов)
    static final int[] SHOP_ITEMS = {I_BOMB, I_FIRE, I_SPEED, I_KICK, I_SHIELD, I_MIRROR, I_GLOVE, I_STICKY, I_REMOTE};
    static final int[] SHOP_PRICE = {6, 6, 5, 8, 8, 10, 10, 7, 12};

    // ---- пылесосы «Волн»
    static final int EN_SMALL = 0;
    static final int EN_FAST = 1;
    static final int EN_FAT = 2;
    static final int EN_BOMBER = 3;
    static final int EN_BOSS = 4;
    static final float[] EN_SPEED = {1.45F, 2.35F, 1.1F, 1.6F, 1.35F};
    static final int[] EN_HP = {1, 1, 3, 1, 10};
    static final int[] EN_COINS = {1, 2, 3, 2, 12};

    static final class Enemy {
        int type;
        float x;
        float z;
        float netX;
        float netZ;
        int dir;
        int hp;
        float hurt;
        float cool;
        float t;
        float yaw;
        /** В какой клетке уже выбрано направление (-1 — выбрать заново). */
        int decided = -1;
    }

    static final class Player {
        boolean here;
        boolean bot;
        String name = "";
        float x;
        float z;
        /** Гость мультиплеера: куда плавно подтягивать котика. */
        float netX;
        float netZ;
        float yaw = (float) Math.PI;
        int dir;
        boolean moving;
        float walk;
        boolean alive;
        int bombs = 1;
        int range = 2;
        int speedUps;
        boolean kick;
        boolean shield;
        float ghost;
        float invuln;
        float respawn;
        int wins;
        float crownTime;
        int coins;
        int blasted;
        int portalLock = -1;
        /** Нажатие «поставить» ждёт обработки. */
        boolean wantBomb;
        /** Нажатие «действие» (E): подрыв, бросок, дуновение призрака. */
        boolean wantAct;
        /** Покупка в лавке «Волн»: номер предложения или -1. */
        int wantBuy = -1;
        int sticky;
        boolean remote;
        boolean glove;
        boolean mirror;
        /** Выбыл и летает призраком: может раз в несколько секунд дунуть на хлопушку. */
        boolean spirit;
        float blowCd;
        /** Полёт с батута. */
        float jumpT;
        float fromX;
        float fromZ;
        float toX;
        float toZ;

        float speed() {
            return 3.2F + 0.45F * speedUps;
        }
    }

    static final class Bomb {
        float x;
        float z;
        int vx;
        int vz;
        float fuse = FUSE;
        int range;
        int owner;
        /** Биты игроков, которые ещё стоят на хлопушке и могут с неё сойти. */
        int pass;
        boolean sticky;
        boolean remote;
        /** Прилипла к игроку (номер) или -1. */
        int stuck = -1;
        /** Летит после броска: сколько ещё секунд; откуда и куда. */
        float fly;
        float fromX;
        float fromZ;
        float toX;
        float toZ;

        boolean grounded() {
            return fly <= 0 && stuck < 0;
        }

        int cx() {
            return (int) x;
        }

        int cz() {
            return (int) z;
        }
    }

    final byte[] grid = new byte[N];
    final float[] flame = new float[N];
    final int[] flameBy = new int[N];
    final byte[] item = new byte[N];
    final Player[] players = new Player[4];
    final List<Bomb> bombs = new ArrayList<>();
    final int map;
    final int mode;
    final Random rnd;
    int phase = READY;
    float phaseT = 2.4F;
    float time;
    int round = 1;
    /** Победитель раунда/матча: игрок, в командном режиме — команда (0/1); -1 — ничья. */
    int winner = -1;
    int crownHolder = -1;
    int crownCell = -1;
    /** Накопленные звуки-события; читает и обнуляет интерфейс (или отправка снимка). */
    int events;
    private int fallN;
    private float fallT;
    private boolean hurried;
    private float coinT;
    final List<Enemy> enemies = new ArrayList<>();
    int wave;
    /** Сколько пылесосов ещё выпустить в этой волне. */
    int spawnLeft;
    private float spawnT;
    final int[] offers = new int[4];
    /** Сколько секунд идёт текущая волна: после 40 с пылесосы злятся и всасывают коробки. */
    float waveTime;
    float pistonT;

    BoomGame(int map, int mode, long seed) {
        this.map = Math.floorMod(map, MAPS);
        this.mode = Math.floorMod(mode, MODES);
        this.rnd = new Random(seed);
        for (int i = 0; i < 4; i++) {
            players[i] = new Player();
        }
    }

    static int idx(int x, int z) {
        return z * W + x;
    }

    static int spawnX(int p) {
        return p == 0 || p == 2 ? 1 : W - 2;
    }

    static int spawnZ(int p) {
        return p == 0 || p == 3 ? 1 : H - 2;
    }

    void add(int i, String name, boolean bot) {
        Player p = players[i];
        p.here = true;
        p.name = name;
        p.bot = bot;
    }

    static int team(int i) {
        return i / 2;
    }

    boolean sameSide(int a, int b) {
        return a == b || mode == TEAMS && team(a) == team(b) || mode == WAVES;
    }

    /** Режимы, где выбывший становится призраком до конца раунда (волны). */
    boolean spirits() {
        return mode == CLASSIC || mode == TEAMS || mode == WAVES;
    }

    /** Группа поршня (0 или 1) для клетки c на карте «Поршни»; -1 — не поршень. */
    static int pistonGroup(int c) {
        int x = c % W;
        int z = c / W;
        if ((x == 4 || x == 10) && z % 2 == 1) {
            return (z / 2) % 2;
        }
        if (z == 5 && (x == 6 || x == 8)) {
            return 1;
        }
        return -1;
    }

    boolean piston(int c) {
        return map == MAP_PISTONS && pistonGroup(c) >= 0;
    }

    /** Какая группа поршней сейчас выдвинута (-1 — ещё ни одна). */
    int pistonsOut() {
        return pistonT < 0 ? -1 : (int) (pistonT / PISTON_CYCLE) % 2;
    }

    // ------------------------------------------------------------------ раунд
    void startRound() {
        buildMap();
        bombs.clear();
        enemies.clear();
        for (int i = 0; i < N; i++) {
            flame[i] = 0;
            item[i] = I_NONE;
        }
        pistonT = -3.0F;
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.here) {
                p.alive = false;
                continue;
            }
            if (mode != WAVES || round == 1) {
                resetPowers(p);
            }
            p.spirit = false;
            p.jumpT = 0;
            p.alive = true;
            p.x = spawnX(i) + 0.5F;
            p.z = spawnZ(i) + 0.5F;
            p.yaw = spawnZ(i) == 1 ? 0 : (float) Math.PI;
            p.dir = NONE;
            p.wantBomb = false;
        }
        phase = READY;
        phaseT = 2.4F;
        time = 0;
        fallN = 0;
        fallT = 0;
        hurried = false;
        winner = -1;
        crownHolder = -1;
        crownCell = mode == CROWN ? idx(W / 2, H / 2) : -1;
        coinT = 3.0F;
        wave = 0;
        spawnLeft = 0;
    }

    private static void resetPowers(Player p) {
        p.bombs = 1;
        p.range = 2;
        p.speedUps = 0;
        p.kick = false;
        p.shield = false;
        p.ghost = 0;
        p.invuln = 0;
        p.respawn = 0;
        p.portalLock = -1;
        p.sticky = 0;
        p.remote = false;
        p.glove = false;
        p.mirror = false;
        p.spirit = false;
        p.blowCd = 0;
        p.jumpT = 0;
    }

    private void buildMap() {
        float density = map == 1 ? 0.55F : map == 4 ? 0.74F : map == MAP_DARK ? 0.62F : 0.68F;
        if (mode == WAVES) {
            density = 0.4F;
        }
        for (int z = 0; z < H; z++) {
            for (int x = 0; x < W; x++) {
                boolean edge = x == 0 || z == 0 || x == W - 1 || z == H - 1;
                boolean pillar = x % 2 == 0 && z % 2 == 0;
                if (map == 4) {
                    // «Кондитерская»: вместо ровных столбиков — крупные островки с проходами
                    pillar = (x % 4 == 2 || x % 4 == 3) && z % 4 == 2 && x != 7;
                }
                if (map == 1 && (x == 6 || x == 8) && (z == 4 || z == 6)) {
                    pillar = false;
                }
                grid[idx(x, z)] = edge || pillar ? WALL : FLOOR;
            }
        }
        // особые клетки (симметрично, чтобы всем поровну)
        if (map == 1) {
            for (int z = 3; z <= H - 4; z++) {
                for (int x = 4; x <= W - 5; x++) {
                    if (grid[idx(x, z)] == FLOOR) {
                        grid[idx(x, z)] = ICE;
                    }
                }
            }
        } else if (map == 2) {
            for (int x = 3; x <= W - 4; x++) {
                grid[idx(x, 3)] = BELT_R;
                grid[idx(x, H - 4)] = BELT_L;
            }
            grid[idx(W - 3, 3)] = BELT_U;
            for (int z = 3; z < H - 4; z++) {
                grid[idx(W - 3, z)] = BELT_U;
                grid[idx(2, z + 1)] = BELT_D;
            }
            grid[idx(W - 3, H - 4)] = BELT_L;
            grid[idx(2, 3)] = BELT_R;
        } else if (map == 3) {
            grid[idx(3, 5)] = PORTAL;
            grid[idx(W - 4, 5)] = PORTAL;
            grid[idx(7, 1)] = PORTAL;
            grid[idx(7, H - 2)] = PORTAL;
        } else if (map == MAP_PISTONS) {
            for (int c = 0; c < N; c++) {
                if (pistonGroup(c) >= 0 && grid[c] == FLOOR) {
                    grid[c] = PISTON;
                }
            }
        } else if (map == MAP_SPRINGS) {
            int[][] sp = {{3, 3}, {W - 4, 3}, {3, H - 4}, {W - 4, H - 4}, {7, 5}};
            for (int[] q : sp) {
                grid[idx(q[0], q[1])] = SPRING;
            }
        }
        // коробки: зеркально по четвертям, вокруг стартов свободно
        for (int z = 1; z <= H / 2; z++) {
            for (int x = 1; x <= W / 2; x++) {
                boolean box = rnd.nextFloat() < density;
                int[][] m = {{x, z}, {W - 1 - x, z}, {x, H - 1 - z}, {W - 1 - x, H - 1 - z}};
                for (int[] c : m) {
                    int i = idx(c[0], c[1]);
                    boolean nearStart = (c[0] <= 2 || c[0] >= W - 3) && (c[1] <= 2 || c[1] >= H - 3)
                            && Math.min(c[0] - 1, W - 2 - c[0]) + Math.min(c[1] - 1, H - 2 - c[1]) <= 1;
                    boolean center = mode == CROWN && Math.abs(c[0] - W / 2) <= 1 && Math.abs(c[1] - H / 2) <= 1;
                    if (mode == WAVES) {
                        // в «Волнах» у стартов просторно: из угла есть куда уйти от пылесосов
                        int dx = Math.min(c[0] - 1, W - 2 - c[0]);
                        int dz = Math.min(c[1] - 1, H - 2 - c[1]);
                        nearStart |= dx + dz <= 3;
                    }
                    if (box && grid[i] == FLOOR && !nearStart && !center) {
                        grid[i] = CRATE;
                    }
                }
            }
        }
        // у порталов и батутов всегда свободно: выйдя из них, есть куда отступить
        for (int c = 0; c < N; c++) {
            if (grid[c] == PORTAL || grid[c] == SPRING) {
                for (int d = 1; d <= 4; d++) {
                    int t = idx(c % W + DX[d], c / W + DZ[d]);
                    if (grid[t] == CRATE) {
                        grid[t] = FLOOR;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ проверки
    boolean inside(int x, int z) {
        return x >= 0 && z >= 0 && x < W && z < H;
    }

    /** Хлопушка, лежащая в клетке (летящие и прилипшие к котикам клетку не занимают). */
    Bomb bombAt(int x, int z) {
        for (Bomb b : bombs) {
            if (b.grounded() && b.cx() == x && b.cz() == z) {
                return b;
            }
        }
        return null;
    }

    /** Может ли игрок войти в клетку. */
    boolean open(int pi, int x, int z) {
        if (!inside(x, z)) {
            return false;
        }
        byte c = grid[idx(x, z)];
        if (c == WALL || c == CRATE && players[pi].ghost <= 0) {
            return false;
        }
        Bomb b = bombAt(x, z);
        return b == null || (b.pass & 1 << pi) != 0;
    }

    // ------------------------------------------------------------------ шаг
    void tick(float dt) {
        dt = Math.min(dt, 0.05F);
        if (phase == READY) {
            phaseT -= dt;
            if (phaseT <= 0) {
                phase = PLAY;
                events |= E_ROUND;
            }
            return;
        }
        if (phase == MATCH_END) {
            fade(dt);
            return;
        }
        if (phase == ROUND_END) {
            fade(dt);
            phaseT -= dt;
            if (phaseT <= 0) {
                round++;
                startRound();
            }
            return;
        }
        if (phase == SHOP) {
            shopTick(dt);
            return;
        }
        time += dt;
        if (map == MAP_PISTONS) {
            pistons(dt);
        }
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (!p.alive) {
                if (p.spirit) {
                    spiritTick(i, dt);
                }
                p.wantBomb = false;
                if (p.respawn > 0) {
                    p.respawn -= dt;
                    if (p.respawn <= 0) {
                        revive(i);
                    }
                }
                continue;
            }
            p.ghost = Math.max(0, p.ghost - dt);
            p.invuln = Math.max(0, p.invuln - dt);
            if (p.jumpT > 0) {
                jumpTick(p, dt);
                p.wantBomb = false;
                p.wantAct = false;
                continue;
            }
            movePlayer(i, dt);
            if (p.wantAct) {
                p.wantAct = false;
                act(i);
            }
            if (p.wantBomb) {
                p.wantBomb = false;
                place(i);
            }
            pickup(i);
        }
        if (mode == WAVES) {
            enemiesTick(dt);
        }
        moveBombs(dt);
        // фитили и взрывы
        for (int k = 0; k < bombs.size(); k++) {
            Bomb b = bombs.get(k);
            b.fuse -= dt;
            if (b.fly > 0) {
                // в полёте не взрывается: долетит и бахнет
                b.fuse = Math.max(0.06F, b.fuse);
            }
        }
        for (int k = 0; k < bombs.size(); k++) {
            Bomb b = bombs.get(k);
            if (b.fly <= 0 && (b.fuse <= 0 || flame[idx(b.cx(), b.cz())] > 0)) {
                bombs.remove(k);
                explode(b);
                k = -1;
            }
        }
        fade(dt);
        hits();
        modeTick(dt);
    }

    private void fade(float dt) {
        for (int i = 0; i < N; i++) {
            if (flame[i] > 0) {
                flame[i] = Math.max(0, flame[i] - dt);
            }
        }
    }

    private void revive(int i) {
        Player p = players[i];
        // самый спокойный из стартовых углов
        int best = i;
        float bd = -1;
        for (int k = 0; k < 4; k++) {
            int s = (i + k) % 4;
            if (grid[idx(spawnX(s), spawnZ(s))] == WALL) {
                continue;
            }
            float d = 99;
            for (Bomb b : bombs) {
                d = Math.min(d, Math.abs(b.x - spawnX(s)) + Math.abs(b.z - spawnZ(s)));
            }
            for (int o = 0; o < 4; o++) {
                if (o != i && players[o].alive) {
                    d = Math.min(d, Math.abs(players[o].x - spawnX(s)) + Math.abs(players[o].z - spawnZ(s)));
                }
            }
            if (d > bd) {
                bd = d;
                best = s;
            }
        }
        int sx = spawnX(best);
        int sz = spawnZ(best);
        if (grid[idx(sx, sz)] == CRATE) {
            grid[idx(sx, sz)] = FLOOR;
        }
        resetPowers(p);
        p.alive = true;
        p.invuln = 2.5F;
        p.x = sx + 0.5F;
        p.z = sz + 0.5F;
    }

    private void movePlayer(int pi, float dt) {
        Player p = players[pi];
        int cx = (int) p.x;
        int cz = (int) p.z;
        byte under = grid[idx(cx, cz)];
        int dir = p.dir;
        // на льду котика несёт дальше, пока есть куда
        if (under == ICE && p.moving) {
            int face = faceDir(p.yaw);
            if (dir == NONE || DX[dir] != 0 && DX[dir] == -DX[face] || DZ[dir] != 0 && DZ[dir] == -DZ[face]) {
                dir = face;
            }
        }
        float ox = p.x;
        float oz = p.z;
        if (dir != NONE) {
            float step = p.speed() * dt * (under == ICE ? 1.15F : 1.0F);
            walk(pi, dir, step);
            p.yaw = (float) Math.atan2(DX[dir], DZ[dir]);
        }
        p.moving = Math.abs(p.x - ox) + Math.abs(p.z - oz) > 0.001F;
        if (p.moving) {
            p.walk += dt * 11.0F;
        }
        // конвейер
        if (under >= BELT_L && under <= BELT_D) {
            walk(pi, under - BELT_L + 1, 1.3F * dt);
        }
        // батут: шаг в центр клетки подбрасывает котика через препятствия
        if (!guestSim && under == SPRING && p.moving && Math.abs(p.x % 1 - 0.5F) < 0.18F && Math.abs(p.z % 1 - 0.5F) < 0.18F) {
            launch(p);
        }
        // сошёл с хлопушки — назад уже нельзя
        for (Bomb b : bombs) {
            if ((b.pass & 1 << pi) != 0 && (Math.abs(p.x - b.x) > 0.85F || Math.abs(p.z - b.z) > 0.85F)) {
                b.pass &= ~(1 << pi);
            }
        }
        // портал: пара — симметричная клетка
        int c = idx((int) p.x, (int) p.z);
        if (grid[c] == PORTAL) {
            if (p.portalLock != c && Math.abs(p.x % 1 - 0.5F) < 0.2F && Math.abs(p.z % 1 - 0.5F) < 0.2F) {
                int tx = W - 1 - (int) p.x;
                int tz = H - 1 - (int) p.z;
                if (bombAt(tx, tz) == null && grid[idx(tx, tz)] == PORTAL) {
                    p.x = tx + 0.5F;
                    p.z = tz + 0.5F;
                    p.portalLock = idx(tx, tz);
                    events |= E_PORTAL;
                }
            }
        } else {
            p.portalLock = -1;
        }
    }

    /** Гость считает своё движение сам; батуты и поршни решает только хозяин. */
    private boolean guestSim;

    private boolean landable(int x, int z) {
        if (!inside(x, z)) {
            return false;
        }
        byte c = grid[idx(x, z)];
        return c != WALL && c != CRATE && c != SPRING && c != PORTAL && bombAt(x, z) == null;
    }

    private void launch(Player p) {
        int d = faceDir(p.yaw);
        int cx = (int) p.x;
        int cz = (int) p.z;
        for (int k = 2; k <= 4; k++) {
            int tx = cx + DX[d] * k;
            int tz = cz + DZ[d] * k;
            if (!inside(tx, tz)) {
                break;
            }
            if (landable(tx, tz)) {
                p.jumpT = JUMP_TIME;
                p.fromX = p.x;
                p.fromZ = p.z;
                p.toX = tx + 0.5F;
                p.toZ = tz + 0.5F;
                events |= E_JUMP;
                return;
            }
        }
    }

    private void jumpTick(Player p, float dt) {
        p.jumpT = Math.max(0, p.jumpT - dt);
        float k = 1.0F - p.jumpT / JUMP_TIME;
        p.x = p.fromX + (p.toX - p.fromX) * k;
        p.z = p.fromZ + (p.toZ - p.fromZ) * k;
        p.moving = true;
        p.walk += dt * 6.0F;
        if (p.jumpT <= 0) {
            p.x = p.toX;
            p.z = p.toZ;
            // приземлился на коробку/стену (поршень выехал) — ищем рядом свободное место
            int c = idx((int) p.x, (int) p.z);
            if (grid[c] == WALL || grid[c] == CRATE) {
                nudge(p);
            }
        }
    }

    /** Высота прыжка с батута (для картинки). */
    static float jumpHeight(Player p) {
        if (p.jumpT <= 0) {
            return 0;
        }
        float k = 1.0F - p.jumpT / JUMP_TIME;
        return (float) Math.sin(k * Math.PI) * 1.3F;
    }

    /** Вытолкнуть котика в соседнюю свободную клетку; true — получилось. */
    private boolean nudge(Player p) {
        int cx = (int) p.x;
        int cz = (int) p.z;
        for (int d = 1; d <= 4; d++) {
            int tx = cx + DX[d];
            int tz = cz + DZ[d];
            if (inside(tx, tz)) {
                int t = idx(tx, tz);
                if (grid[t] != WALL && grid[t] != CRATE && flame[t] <= 0 && bombAt(tx, tz) == null) {
                    p.x = tx + 0.5F;
                    p.z = tz + 0.5F;
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ действие (E)
    private void act(int pi) {
        Player p = players[pi];
        if (p.remote) {
            boolean any = false;
            float k = 0.04F;
            for (Bomb b : bombs) {
                if (b.owner == pi && b.remote && b.fuse > 0.1F) {
                    b.fuse = k;
                    k += 0.05F;
                    any = true;
                }
            }
            if (any) {
                return;
            }
        }
        if (p.glove && throwBomb(pi)) {
            return;
        }
        p.wantBomb = true;
    }

    /** Перчатка: поднять хлопушку под собой или прямо перед собой и бросить на 3–5 клеток вперёд через всё. */
    boolean throwBomb(int pi) {
        Player p = players[pi];
        int d = faceDir(p.yaw);
        int cx = (int) p.x;
        int cz = (int) p.z;
        Bomb b = bombAt(cx, cz);
        if (b == null) {
            b = bombAt(cx + DX[d], cz + DZ[d]);
        }
        if (b == null) {
            return false;
        }
        int bx = b.cx();
        int bz = b.cz();
        int[] order = {3, 4, 5, 2, 1};
        for (int k : order) {
            int tx = bx + DX[d] * k;
            int tz = bz + DZ[d] * k;
            if (!inside(tx, tz)) {
                continue;
            }
            byte c = grid[idx(tx, tz)];
            if (c == WALL && (tx == 0 || tz == 0 || tx == W - 1 || tz == H - 1)) {
                continue;
            }
            if (c != WALL && c != CRATE && c != PORTAL && bombAt(tx, tz) == null) {
                b.fly = THROW_TIME;
                b.fromX = b.x;
                b.fromZ = b.z;
                b.toX = tx + 0.5F;
                b.toZ = tz + 0.5F;
                b.vx = 0;
                b.vz = 0;
                b.pass = 0;
                b.fuse = Math.max(b.fuse, 0.9F);
                events |= E_THROW;
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ призраки
    private void spiritTick(int pi, float dt) {
        Player p = players[pi];
        p.blowCd = Math.max(0, p.blowCd - dt);
        if (p.dir != NONE) {
            p.x = Math.max(0.5F, Math.min(W - 0.5F, p.x + DX[p.dir] * 3.6F * dt));
            p.z = Math.max(0.5F, Math.min(H - 0.5F, p.z + DZ[p.dir] * 3.6F * dt));
            p.yaw = (float) Math.atan2(DX[p.dir], DZ[p.dir]);
            p.moving = true;
            p.walk += dt * 6.0F;
        } else {
            p.moving = false;
        }
        if (p.wantAct) {
            p.wantAct = false;
            blow(pi);
        }
    }

    /** Призрак дует: ближайшая хлопушка рядом катится туда, куда он смотрит. */
    boolean blow(int pi) {
        Player p = players[pi];
        if (p.blowCd > 0) {
            return false;
        }
        int d = faceDir(p.yaw);
        Bomb best = null;
        float bd = 1.25F;
        for (Bomb b : bombs) {
            if (!b.grounded() || b.vx != 0 || b.vz != 0) {
                continue;
            }
            float dist = Math.abs(b.x - p.x) + Math.abs(b.z - p.z);
            if (dist < bd && openForBomb(b.cx() + DX[d], b.cz() + DZ[d])) {
                bd = dist;
                best = b;
            }
        }
        p.blowCd = BLOW_COOLDOWN;
        if (best != null) {
            best.vx = DX[d];
            best.vz = DZ[d];
        }
        events |= E_BLOW;
        return best != null;
    }

    static int faceDir(float yaw) {
        float sx = (float) Math.sin(yaw);
        float cz = (float) Math.cos(yaw);
        if (Math.abs(sx) > Math.abs(cz)) {
            return sx < 0 ? LEFT : RIGHT;
        }
        return cz > 0 ? UP : DOWN;
    }

    /** Шаг по клеткам: сначала выравнивание по дорожке (с помощью на углах), потом вперёд. */
    void walk(int pi, int dir, float step) {
        Player p = players[pi];
        boolean horiz = DX[dir] != 0;
        int sign = horiz ? DX[dir] : DZ[dir];
        float along = horiz ? p.x : p.z;
        float across = horiz ? p.z : p.x;
        int a = (int) along;
        int l = (int) across;
        float off = across - (l + 0.5F);
        boolean ahead = openAxis(pi, horiz, a + sign, l);
        int lane = l;
        if (!ahead && Math.abs(off) > 0.15F) {
            // подсказка на углу: соскользнуть на соседнюю дорожку, если там свободно
            int side = off > 0 ? 1 : -1;
            if (openAxis(pi, horiz, a, l + side) && openAxis(pi, horiz, a + sign, l + side)) {
                lane = l + side;
            }
        }
        float need = lane + 0.5F - across;
        boolean beforeCenter = (a + 0.5F - along) * sign > 0.001F;
        if (Math.abs(need) > 0.001F && (ahead || lane != l || !beforeCenter)) {
            float m = Math.min(step, Math.abs(need));
            across += Math.signum(need) * m;
            step -= m;
            if (Math.abs(across - (lane + 0.5F)) > 0.001F) {
                set(p, horiz, along, across);
                return;
            }
            l = lane;
            across = lane + 0.5F;
            ahead = openAxis(pi, horiz, a + sign, l);
        }
        if (step > 0) {
            float next = along + sign * step;
            if (!ahead) {
                float center = a + 0.5F;
                next = sign > 0 ? Math.min(next, Math.max(center, along)) : Math.max(next, Math.min(center, along));
                if (p.kick && Math.abs(next - center) < 0.02F) {
                    int bx = horiz ? a + sign : l;
                    int bz = horiz ? l : a + sign;
                    Bomb b = bombAt(bx, bz);
                    if (b != null && b.vx == 0 && b.vz == 0 && openForBomb(bx + DX[dir], bz + DZ[dir])) {
                        b.vx = DX[dir];
                        b.vz = DZ[dir];
                        events |= E_KICK;
                    }
                }
            }
            along = next;
        }
        set(p, horiz, along, across);
    }

    private static void set(Player p, boolean horiz, float along, float across) {
        p.x = horiz ? along : across;
        p.z = horiz ? across : along;
    }

    private boolean openAxis(int pi, boolean horiz, int a, int l) {
        return open(pi, horiz ? a : l, horiz ? l : a);
    }

    void place(int pi) {
        Player p = players[pi];
        if (!p.alive || p.jumpT > 0) {
            return;
        }
        int x = (int) p.x;
        int z = (int) p.z;
        int active = 0;
        for (Bomb b : bombs) {
            if (b.owner == pi) {
                active++;
            }
        }
        byte c = grid[idx(x, z)];
        // в самом конце обвала новые хлопушки не ставятся: победителя решают стены, а не взаимный залп
        boolean lastStand = (mode == CLASSIC || mode == TEAMS) && time > SUDDEN + LAST_STAND - 3;
        if (lastStand || active >= p.bombs || bombAt(x, z) != null || c == WALL || c == CRATE || c == PORTAL || c == SPRING) {
            return;
        }
        Bomb b = new Bomb();
        b.x = x + 0.5F;
        b.z = z + 0.5F;
        b.owner = pi;
        b.range = p.range;
        if (p.sticky > 0) {
            p.sticky--;
            b.sticky = true;
        }
        if (p.remote) {
            b.remote = true;
            b.fuse = REMOTE_FUSE;
        }
        for (int i = 0; i < 4; i++) {
            Player o = players[i];
            if (o.alive && Math.abs(o.x - b.x) < 0.85F && Math.abs(o.z - b.z) < 0.85F) {
                b.pass |= 1 << i;
            }
        }
        bombs.add(b);
        events |= E_PLACE;
    }

    boolean openForBomb(int x, int z) {
        if (!inside(x, z)) {
            return false;
        }
        byte c = grid[idx(x, z)];
        if (c == WALL || c == CRATE || c == PORTAL || bombAt(x, z) != null || item[idx(x, z)] != I_NONE) {
            return false;
        }
        for (Player p : players) {
            if (p.alive && p.jumpT <= 0 && (int) p.x == x && (int) p.z == z) {
                return false;
            }
        }
        for (Enemy e : enemies) {
            if ((int) e.x == x && (int) e.z == z) {
                return false;
            }
        }
        return true;
    }

    /** Живой котик в клетке (не в прыжке) или -1. */
    int playerAt(int x, int z) {
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (p.alive && p.jumpT <= 0 && (int) p.x == x && (int) p.z == z) {
                return i;
            }
        }
        return -1;
    }

    private void moveBombs(float dt) {
        for (Bomb b : bombs) {
            if (b.stuck >= 0) {
                Player h = players[b.stuck];
                if (h.alive && !h.spirit) {
                    b.x = h.x;
                    b.z = h.z;
                    continue;
                }
                b.stuck = -1;
                b.x = (int) b.x + 0.5F;
                b.z = (int) b.z + 0.5F;
            }
            if (b.fly > 0) {
                b.fly -= dt;
                float k = 1.0F - Math.max(0, b.fly) / THROW_TIME;
                b.x = b.fromX + (b.toX - b.fromX) * k;
                b.z = b.fromZ + (b.toZ - b.fromZ) * k;
                if (b.fly <= 0) {
                    b.fly = 0;
                    b.x = b.toX;
                    b.z = b.toZ;
                    int hit = playerAt(b.cx(), b.cz());
                    if (b.sticky && hit >= 0) {
                        b.stuck = hit;
                        events |= E_STICK;
                    } else {
                        for (int i = 0; i < 4; i++) {
                            Player o = players[i];
                            if (o.alive && Math.abs(o.x - b.x) < 0.85F && Math.abs(o.z - b.z) < 0.85F) {
                                b.pass |= 1 << i;
                            }
                        }
                    }
                }
                continue;
            }
            if (b.vx == 0 && b.vz == 0) {
                byte u = grid[idx(b.cx(), b.cz())];
                if (u >= BELT_L && u <= BELT_D) {
                    int d = u - BELT_L + 1;
                    slide(b, DX[d], DZ[d], 1.3F * dt, false);
                }
            } else {
                slide(b, b.vx, b.vz, 6.5F * dt, true);
            }
        }
    }

    private void slide(Bomb b, int dx, int dz, float step, boolean kicked) {
        int cx = b.cx();
        int cz = b.cz();
        float nx = b.x + dx * step;
        float nz = b.z + dz * step;
        boolean past = dx != 0 ? (nx - (cx + 0.5F)) * dx > 0 : (nz - (cz + 0.5F)) * dz > 0;
        if (past && !openForBomb(cx + dx, cz + dz)) {
            nx = cx + 0.5F;
            nz = cz + 0.5F;
            if (kicked) {
                b.vx = 0;
                b.vz = 0;
                // липучка, врезавшись в котика, прилипает к нему
                int hit = playerAt(cx + dx, cz + dz);
                if (b.sticky && hit >= 0) {
                    b.stuck = hit;
                    events |= E_STICK;
                    return;
                }
            }
        }
        // выравнивание поперёк движения
        if (dx != 0) {
            nz = cz + 0.5F;
        } else {
            nx = cx + 0.5F;
        }
        b.x = nx;
        b.z = nz;
    }

    private void explode(Bomb b) {
        events |= E_BOOM;
        blast(b.cx(), b.cz(), b.range, b.owner, true);
    }

    /** Взрыв крестом из клетки (x, z). center — гореть ли самой клетке. */
    private void blast(int x, int z, int range, int owner, boolean center) {
        if (center) {
            burn(x, z, owner);
        }
        for (int d = 1; d <= 4; d++) {
            for (int k = 1; k <= range; k++) {
                int tx = x + DX[d] * k;
                int tz = z + DZ[d] * k;
                if (!inside(tx, tz) || grid[idx(tx, tz)] == WALL) {
                    break;
                }
                int i = idx(tx, tz);
                if (grid[i] == CRATE) {
                    grid[i] = FLOOR;
                    flame[i] = FLAME;
                    flameBy[i] = owner;
                    item[i] = (byte) drop();
                    break;
                }
                boolean hadItem = item[i] != I_NONE;
                burn(tx, tz, owner);
                if (hadItem) {
                    break;
                }
            }
        }
    }

    private void burn(int x, int z, int owner) {
        int i = idx(x, z);
        // свежевыпавший приз под тем же взрывом не сгорает
        if (flame[i] <= 0 && item[i] != I_NONE && item[i] != I_COIN) {
            item[i] = I_NONE;
        }
        flame[i] = FLAME;
        flameBy[i] = owner;
    }

    private int drop() {
        float r = rnd.nextFloat();
        if (mode == COINS && r < 0.55F) {
            return I_COIN;
        }
        r = rnd.nextFloat();
        if (r > 0.45F) {
            return I_NONE;
        }
        r /= 0.45F;
        if (r < 0.24F) {
            return I_BOMB;
        }
        if (r < 0.46F) {
            return I_FIRE;
        }
        if (r < 0.6F) {
            return I_SPEED;
        }
        if (r < 0.68F) {
            return I_KICK;
        }
        if (r < 0.75F) {
            return I_SHIELD;
        }
        if (r < 0.8F) {
            return I_GHOST;
        }
        if (r < 0.86F) {
            return I_STICKY;
        }
        if (r < 0.91F) {
            return I_GLOVE;
        }
        if (r < 0.96F) {
            return I_MIRROR;
        }
        return I_REMOTE;
    }

    private void pickup(int pi) {
        Player p = players[pi];
        int i = idx((int) p.x, (int) p.z);
        int it = item[i];
        if (it == I_NONE || grid[i] == CRATE) {
            return;
        }
        item[i] = I_NONE;
        switch (it) {
            case I_BOMB -> p.bombs = Math.min(6, p.bombs + 1);
            case I_FIRE -> p.range = Math.min(8, p.range + 1);
            case I_SPEED -> p.speedUps = Math.min(4, p.speedUps + 1);
            case I_KICK -> p.kick = true;
            case I_SHIELD -> p.shield = true;
            default -> {
                if (it == I_COIN) {
                    p.coins++;
                } else {
                    give(p, it);
                }
            }
        }
        events |= it == I_COIN ? E_COIN : E_ITEM;
    }

    /** Сила приза (общая для подбора и покупки в лавке). */
    static void give(Player p, int it) {
        switch (it) {
            case I_BOMB -> p.bombs = Math.min(6, p.bombs + 1);
            case I_FIRE -> p.range = Math.min(8, p.range + 1);
            case I_SPEED -> p.speedUps = Math.min(4, p.speedUps + 1);
            case I_KICK -> p.kick = true;
            case I_SHIELD -> p.shield = true;
            case I_GHOST -> p.ghost = 8.0F;
            case I_STICKY -> p.sticky = Math.min(6, p.sticky + 3);
            case I_REMOTE -> p.remote = true;
            case I_GLOVE -> p.glove = true;
            case I_MIRROR -> p.mirror = true;
            default -> {
            }
        }
    }

    private void hits() {
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.alive || p.invuln > 0 || p.jumpT > 0) {
                continue;
            }
            int c = idx((int) p.x, (int) p.z);
            // когда «призрак» кончился внутри коробки, котик выбирается сам
            if (p.ghost <= 0 && grid[c] == CRATE) {
                grid[c] = FLOOR;
            }
            // «призрак» мог завести в закуток между коробками, откуда не выбраться: соседние коробки рассыпаются
            if (p.ghost <= 0 && room(c) < 3) {
                for (int d = 1; d <= 4; d++) {
                    int t = idx(c % W + DX[d], c / W + DZ[d]);
                    if (grid[t] == CRATE) {
                        grid[t] = FLOOR;
                    }
                }
            }
            // в «Волнах» огонь напарников не ранит: играем вместе против пылесосов
            if (flame[c] > 0 && !(mode == WAVES && flameBy[c] >= 0 && flameBy[c] != i)) {
                if (p.shield) {
                    p.shield = false;
                    p.invuln = 1.6F;
                    events |= E_SHIELD;
                } else if (p.mirror) {
                    // зеркало: взрыв отражается обратно крестом из клетки котика
                    p.mirror = false;
                    p.invuln = 1.2F;
                    events |= E_MIRROR | E_BOOM;
                    blast(c % W, c / W, 3, i, false);
                } else {
                    knockOut(i, flameBy[c]);
                }
            }
        }
    }

    private void knockOut(int i, int by) {
        Player p = players[i];
        p.alive = false;
        p.jumpT = 0;
        if (spirits()) {
            p.spirit = true;
            p.blowCd = 1.5F;
        }
        for (Bomb b : bombs) {
            if (b.stuck == i) {
                b.stuck = -1;
                b.x = (int) p.x + 0.5F;
                b.z = (int) p.z + 0.5F;
            }
        }
        events |= E_OUT;
        if (by >= 0 && !sameSide(by, i)) {
            players[by].blasted++;
        }
        if (mode == CROWN || mode == COINS) {
            p.respawn = 3.0F;
            if (crownHolder == i) {
                crownHolder = -1;
                crownCell = idx((int) p.x, (int) p.z);
            }
            if (mode == COINS) {
                int lose = (p.coins + 2) / 3;
                p.coins -= lose;
                for (int k = 0; k < 60 && lose > 0; k++) {
                    int x = 1 + rnd.nextInt(W - 2);
                    int z = 1 + rnd.nextInt(H - 2);
                    int c = idx(x, z);
                    if (grid[c] != WALL && grid[c] != CRATE && item[c] == I_NONE) {
                        item[c] = I_COIN;
                        lose--;
                    }
                }
            }
        }
    }

    private void modeTick(float dt) {
        if (mode == WAVES) {
            wavesTick(dt);
            return;
        }
        if (mode == CLASSIC || mode == TEAMS) {
            if (time > SUDDEN) {
                if (!hurried) {
                    hurried = true;
                    events |= E_HURRY;
                }
                fallT -= dt;
                if (fallT <= 0) {
                    fallT = 0.45F;
                    fallBlock();
                }
            }
            int alive = 0;
            int side = -1;
            boolean several = false;
            for (int i = 0; i < 4; i++) {
                if (players[i].alive) {
                    alive++;
                    int s = mode == TEAMS ? team(i) : i;
                    if (side >= 0 && side != s) {
                        several = true;
                    }
                    side = s;
                }
            }
            if (alive == 0 || !several) {
                endRound(alive == 0 ? -1 : side);
            }
        } else if (mode == CROWN) {
            if (crownHolder < 0) {
                for (int i = 0; i < 4; i++) {
                    Player p = players[i];
                    if (p.alive && idx((int) p.x, (int) p.z) == crownCell) {
                        crownHolder = i;
                        crownCell = -1;
                        events |= E_CROWN;
                        break;
                    }
                }
            } else {
                Player p = players[crownHolder];
                p.crownTime += dt;
                if (p.crownTime >= CROWN_GOAL) {
                    finish(crownHolder);
                }
            }
            if (phase == PLAY && time >= TIMED) {
                finish(best(true));
            }
            restock(dt);
        } else {
            for (int i = 0; i < 4; i++) {
                if (players[i].here && players[i].coins >= COIN_GOAL) {
                    finish(i);
                    return;
                }
            }
            if (time >= TIMED) {
                finish(best(false));
                return;
            }
            restock(dt);
        }
    }

    /** В долгих режимах коробки (и монеты) появляются снова. */
    private void restock(float dt) {
        coinT -= dt;
        if (coinT > 0) {
            return;
        }
        coinT = 1.6F;
        for (int k = 0; k < 20; k++) {
            int x = 1 + rnd.nextInt(W - 2);
            int z = 1 + rnd.nextInt(H - 2);
            int c = idx(x, z);
            if (grid[c] != FLOOR || item[c] != I_NONE || flame[c] > 0 || bombAt(x, z) != null || c == crownCell) {
                continue;
            }
            boolean near = false;
            for (int i = 0; i < 4; i++) {
                near |= players[i].alive && Math.abs(players[i].x - x - 0.5F) + Math.abs(players[i].z - z - 0.5F) < 3;
                near |= Math.abs(x - spawnX(i)) + Math.abs(z - spawnZ(i)) <= 1;
            }
            if (!near && !splits(c)) {
                grid[c] = CRATE;
                return;
            }
        }
    }

    /** Разрежет ли новая коробка свободное место на части: тогда кто-нибудь окажется замурован без выхода. */
    private boolean splits(int c) {
        int before = regions();
        grid[c] = CRATE;
        int after = regions();
        grid[c] = FLOOR;
        return after > before;
    }

    /** Сколько клеток доступно пешком из клетки c (считается до трёх — больше не нужно). */
    private int room(int c) {
        int[] found = {c, -1, -1};
        int n = 1;
        for (int k = 0; k < n && n < 3; k++) {
            for (int d = 1; d <= 4 && n < 3; d++) {
                int x = found[k] % W + DX[d];
                int z = found[k] / W + DZ[d];
                if (!inside(x, z)) {
                    continue;
                }
                int t = idx(x, z);
                if (grid[t] != WALL && grid[t] != CRATE && t != found[0] && t != found[1]) {
                    found[n++] = t;
                }
            }
        }
        return n;
    }

    private int regions() {
        boolean[] seen = new boolean[N];
        int[] stack = new int[N];
        int count = 0;
        for (int s = 0; s < N; s++) {
            if (seen[s] || grid[s] == WALL || grid[s] == CRATE) {
                continue;
            }
            count++;
            int top = 0;
            stack[top++] = s;
            seen[s] = true;
            while (top > 0) {
                int at = stack[--top];
                for (int d = 1; d <= 4; d++) {
                    int x = at % W + DX[d];
                    int z = at / W + DZ[d];
                    if (!inside(x, z)) {
                        continue;
                    }
                    int t = idx(x, z);
                    if (!seen[t] && grid[t] != WALL && grid[t] != CRATE) {
                        seen[t] = true;
                        stack[top++] = t;
                    }
                }
            }
        }
        return count;
    }

    private int best(boolean crown) {
        int w = -1;
        float bv = -1;
        boolean tie = false;
        for (int i = 0; i < 4; i++) {
            if (!players[i].here) {
                continue;
            }
            float v = crown ? players[i].crownTime : players[i].coins;
            if (v > bv) {
                bv = v;
                w = i;
                tie = false;
            } else if (v == bv) {
                tie = true;
            }
        }
        return tie ? -1 : w;
    }

    /** Порядок падающих стен: по спирали от края к середине. */
    static int spiral(int n) {
        int x0 = 1;
        int z0 = 1;
        int x1 = W - 2;
        int z1 = H - 2;
        while (x0 <= x1 && z0 <= z1) {
            int top = x1 - x0 + 1;
            int side = Math.max(0, z1 - z0 - 1);
            int ring = z1 > z0 ? top * 2 + side * 2 : top;
            if (n < ring) {
                if (n < top) {
                    return idx(x0 + n, z1);
                }
                n -= top;
                if (n < side) {
                    return idx(x1, z1 - 1 - n);
                }
                n -= side;
                if (n < top) {
                    return idx(x1 - n, z0);
                }
                n -= top;
                return idx(x0, z0 + 1 + n);
            }
            n -= ring;
            x0++;
            z0++;
            x1--;
            z1--;
        }
        return -1;
    }

    /** Какая клетка упадёт следующей (-1 — пока не падает). */
    int nextFall(int ahead) {
        if (!(mode == CLASSIC || mode == TEAMS) || time < SUDDEN - 3) {
            return -1;
        }
        int n = fallN;
        while (true) {
            int c = spiral(n);
            if (c < 0 || n > (time > SUDDEN + LAST_STAND - 3 ? W * H : 110)) {
                return -1;
            }
            if (grid[c] != WALL && ahead-- == 0) {
                return c;
            }
            n++;
        }
    }

    private void fallBlock() {
        // середина 5x3 держится для финальной дуэли, потом падает и она: раунд не кончается ничьей из-за пряток
        while (fallN < 104 || time > SUDDEN + LAST_STAND) {
            int c = spiral(fallN++);
            if (c < 0) {
                break;
            }
            if (grid[c] == WALL) {
                continue;
            }
            grid[c] = WALL;
            item[c] = I_NONE;
            int x = c % W;
            int z = c / W;
            bombs.removeIf(b -> b.cx() == x && b.cz() == z);
            for (int i = 0; i < 4; i++) {
                Player p = players[i];
                if (p.alive && (int) p.x == x && (int) p.z == z) {
                    p.shield = false;
                    knockOut(i, -1);
                }
            }
            events |= E_FALL;
            return;
        }
        // стены встали: коробки в середине рассыпаются, чтобы последние котики могли встретиться
        boolean cleared = false;
        for (int n = 104, c = spiral(n); c >= 0; c = spiral(++n)) {
            if (grid[c] == CRATE) {
                grid[c] = FLOOR;
                item[c] = I_NONE;
                cleared = true;
            }
        }
        if (cleared) {
            events |= E_FALL;
        }
        // после конца спирали — ничья, чтобы раунд не длился вечно
        if (time > SUDDEN + 75) {
            endRound(-1);
        }
    }

    private void endRound(int side) {
        winner = side;
        if (side >= 0) {
            for (int i = 0; i < 4; i++) {
                if (players[i].here && (mode == TEAMS ? team(i) == side : i == side)) {
                    players[i].wins++;
                }
            }
        }
        boolean over = false;
        for (Player p : players) {
            over |= p.wins >= ROUNDS_TO_WIN;
        }
        phase = over || round >= 9 ? MATCH_END : ROUND_END;
        if (phase == MATCH_END && !over) {
            int w = -1;
            int bw = 0;
            for (int i = 0; i < 4; i++) {
                if (players[i].wins > bw) {
                    bw = players[i].wins;
                    w = mode == TEAMS ? team(i) : i;
                }
            }
            winner = w;
        }
        phaseT = 3.0F;
        events |= E_ROUND;
    }

    private void finish(int w) {
        winner = w;
        phase = MATCH_END;
        events |= E_ROUND;
    }

    /** Победил ли игрок i весь матч. */
    boolean won(int i) {
        return phase == MATCH_END && winner >= 0 && (mode == TEAMS ? team(i) == winner : i == winner);
    }

    // ------------------------------------------------------------------ поршни
    private void pistons(float dt) {
        int before = pistonsOut();
        pistonT += dt;
        int now = pistonsOut();
        if (now == before) {
            return;
        }
        events |= E_PISTON;
        for (int c = 0; c < N; c++) {
            int g = pistonGroup(c);
            if (g < 0) {
                continue;
            }
            if (g != now) {
                if (grid[c] == WALL) {
                    grid[c] = PISTON;
                }
                continue;
            }
            if (grid[c] != PISTON) {
                continue;
            }
            int x = c % W;
            int z = c / W;
            grid[c] = WALL;
            item[c] = I_NONE;
            for (int i = 0; i < 4; i++) {
                Player p = players[i];
                if (p.alive && p.jumpT <= 0 && (int) p.x == x && (int) p.z == z && !nudge(p)) {
                    p.shield = false;
                    p.mirror = false;
                    knockOut(i, -1);
                }
            }
            for (Bomb b : bombs) {
                if (b.grounded() && b.cx() == x && b.cz() == z) {
                    boolean moved = false;
                    for (int d = 1; d <= 4 && !moved; d++) {
                        if (openForBomb(x + DX[d], z + DZ[d])) {
                            b.x = x + DX[d] + 0.5F;
                            b.z = z + DZ[d] + 0.5F;
                            b.vx = 0;
                            b.vz = 0;
                            moved = true;
                        }
                    }
                    if (!moved) {
                        b.fuse = 0;
                    }
                }
            }
            for (Enemy e : enemies) {
                if ((int) e.x == x && (int) e.z == z) {
                    e.hp = 0;
                }
            }
        }
    }

    // ------------------------------------------------------------------ «Волны»
    private void wavesTick(float dt) {
        boolean anyAlive = false;
        for (Player p : players) {
            anyAlive |= p.here && p.alive;
        }
        if (!anyAlive) {
            winner = -1;
            phase = MATCH_END;
            events |= E_ROUND;
            return;
        }
        if (wave == 0) {
            nextWave();
            return;
        }
        boolean wasAngry = angry();
        waveTime += dt;
        if (!wasAngry && angry()) {
            events |= E_HURRY;
        }
        if (spawnLeft > 0) {
            spawnT -= dt;
            if (spawnT <= 0 && enemies.size() < 9) {
                spawnT = Math.max(0.45F, 1.0F - wave * 0.03F);
                boolean boss = wave % 5 == 0 && spawnLeft == waveSize(wave);
                if (spawnEnemy(boss ? EN_BOSS : pickType())) {
                    spawnLeft--;
                }
            }
        } else if (enemies.isEmpty()) {
            // волна отбита: передышка, лавка, выбывшие возвращаются
            phase = SHOP;
            phaseT = SHOP_TIME;
            events |= E_ROUND;
            rollOffers();
            for (int i = 0; i < 4; i++) {
                Player p = players[i];
                if (!p.here) {
                    continue;
                }
                if (p.alive) {
                    p.coins += 3;
                } else {
                    p.alive = true;
                    p.spirit = false;
                    p.invuln = 2.0F;
                    p.x = spawnX(i) + 0.5F;
                    p.z = spawnZ(i) + 0.5F;
                    if (grid[idx(spawnX(i), spawnZ(i))] == CRATE) {
                        grid[idx(spawnX(i), spawnZ(i))] = FLOOR;
                    }
                }
            }
            for (int k = 0; k < 8; k++) {
                restockNow();
            }
        }
    }

    static int waveSize(int w) {
        return Math.min(16, 3 + w + w / 2);
    }

    /** Пылесосы разозлились: едут сквозь коробки и только гонятся. */
    boolean angry() {
        return mode == WAVES && waveTime > 40.0F;
    }

    private void nextWave() {
        waveTime = 0;
        wave++;
        spawnLeft = waveSize(wave);
        spawnT = 0.6F;
        events |= E_WAVE;
    }

    private int pickType() {
        float r = rnd.nextFloat();
        if (wave >= 4 && r < 0.15F) {
            return EN_BOMBER;
        }
        if (wave >= 2 && r < 0.3F) {
            return EN_FAT;
        }
        if (wave >= 3 && r < 0.55F) {
            return EN_FAST;
        }
        return EN_SMALL;
    }

    private boolean spawnEnemy(int type) {
        for (int k = 0; k < 60; k++) {
            int x = 1 + rnd.nextInt(W - 2);
            int z = 1 + rnd.nextInt(H - 2);
            int c = idx(x, z);
            if (grid[c] == WALL || grid[c] == CRATE || grid[c] == SPRING || bombAt(x, z) != null || flame[c] > 0) {
                continue;
            }
            boolean far = true;
            for (Player p : players) {
                far &= !p.alive || Math.abs(p.x - x - 0.5F) + Math.abs(p.z - z - 0.5F) >= 6.0F;
            }
            if (!far) {
                continue;
            }
            Enemy e = new Enemy();
            e.type = type;
            e.x = x + 0.5F;
            e.z = z + 0.5F;
            e.netX = e.x;
            e.netZ = e.z;
            e.hp = EN_HP[type] + (type == EN_BOSS ? wave / 5 * 3 : 0);
            e.cool = 3.0F + rnd.nextFloat() * 3.0F;
            e.hurt = 0.8F;
            enemies.add(e);
            return true;
        }
        return false;
    }

    private void rollOffers() {
        int[] pool = new int[SHOP_ITEMS.length];
        for (int i = 0; i < pool.length; i++) {
            pool[i] = i;
        }
        for (int i = 0; i < 4; i++) {
            int j = i + rnd.nextInt(pool.length - i);
            int t = pool[i];
            pool[i] = pool[j];
            pool[j] = t;
            offers[i] = pool[i];
        }
    }

    /** Покупка в лавке: k — номер предложения. */
    boolean buy(int pi, int k) {
        if (phase != SHOP || k < 0 || k > 3) {
            return false;
        }
        Player p = players[pi];
        int o = offers[k];
        if (!p.here || !p.alive || p.coins < SHOP_PRICE[o]) {
            return false;
        }
        p.coins -= SHOP_PRICE[o];
        give(p, SHOP_ITEMS[o]);
        events |= E_BUY;
        return true;
    }

    private void shopTick(float dt) {
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (p.wantBuy >= 0) {
                buy(i, p.wantBuy);
                p.wantBuy = -1;
            }
            p.wantBomb = false;
            p.wantAct = false;
            if (p.alive && p.jumpT <= 0) {
                movePlayer(i, dt);
                pickup(i);
            }
        }
        moveBombs(dt);
        for (int k = 0; k < bombs.size(); k++) {
            Bomb b = bombs.get(k);
            b.fuse -= dt;
            if (b.fly <= 0 && b.fuse <= 0) {
                bombs.remove(k);
                explode(b);
                k = -1;
            }
        }
        fade(dt);
        // в передышке огонь не ранит: просто гаснет
        phaseT -= dt;
        if (phaseT <= 0) {
            phase = PLAY;
            nextWave();
        }
    }

    private void restockNow() {
        for (int k = 0; k < 20; k++) {
            int x = 1 + rnd.nextInt(W - 2);
            int z = 1 + rnd.nextInt(H - 2);
            int c = idx(x, z);
            if (grid[c] != FLOOR || item[c] != I_NONE || flame[c] > 0 || bombAt(x, z) != null) {
                continue;
            }
            boolean near = false;
            for (int i = 0; i < 4; i++) {
                near |= players[i].alive && Math.abs(players[i].x - x - 0.5F) + Math.abs(players[i].z - z - 0.5F) < 3;
                near |= Math.abs(x - spawnX(i)) + Math.abs(z - spawnZ(i)) <= 1;
            }
            if (!near && !splits(c)) {
                grid[c] = CRATE;
                return;
            }
        }
    }

    private boolean enemyOpen(int x, int z) {
        if (!inside(x, z)) {
            return false;
        }
        int c = idx(x, z);
        byte g = grid[c];
        return g != WALL && (g != CRATE || angry()) && flame[c] <= 0 && bombAt(x, z) == null;
    }

    private final int[] eDist = new int[N];
    private final int[] eQueue = new int[N];
    private final int[] eFirst = new int[N];

    /** Первый шаг пути от клетки start к ближайшему живому котику (0 — пути нет). */
    private int chaseDir(int start) {
        java.util.Arrays.fill(eDist, -1);
        eDist[start] = 0;
        eQueue[0] = start;
        eFirst[start] = 0;
        int head = 0;
        int tail = 1;
        while (head < tail) {
            int c = eQueue[head++];
            int x = c % W;
            int z = c / W;
            if (c != start && playerAt(x, z) >= 0) {
                return eFirst[c];
            }
            if (eDist[c] > 40) {
                continue;
            }
            for (int d = 1; d <= 4; d++) {
                int tx = x + DX[d];
                int tz = z + DZ[d];
                if (!inside(tx, tz)) {
                    continue;
                }
                int t = idx(tx, tz);
                if (eDist[t] >= 0) {
                    continue;
                }
                byte g = grid[t];
                if (g == WALL || g == CRATE && !angry() || flame[t] > 0 || bombAt(tx, tz) != null) {
                    continue;
                }
                eDist[t] = eDist[c] + 1;
                eFirst[t] = c == start ? d : eFirst[c];
                eQueue[tail++] = t;
            }
        }
        return 0;
    }

    private int nearestPlayer(float x, float z) {
        float best = 99;
        for (Player p : players) {
            if (p.alive) {
                best = Math.min(best, Math.abs(p.x - x) + Math.abs(p.z - z));
            }
        }
        return (int) best;
    }

    private int chooseDir(Enemy e) {
        int cx = (int) e.x;
        int cz = (int) e.z;
        boolean chase = e.type == EN_FAST || e.type == EN_BOSS || angry() || nearestPlayer(e.x, e.z) < 5 && rnd.nextFloat() < 0.55F;
        if (e.type == EN_BOMBER && e.cool > 4.0F) {
            chase = false;
        }
        if (chase) {
            int d = chaseDir(idx(cx, cz));
            if (d != 0) {
                return d;
            }
        }
        int n = 0;
        int[] opts = new int[4];
        for (int d = 1; d <= 4; d++) {
            if (enemyOpen(cx + DX[d], cz + DZ[d])) {
                opts[n++] = d;
            }
        }
        if (n == 0) {
            return NONE;
        }
        if (e.dir != NONE && enemyOpen(cx + DX[e.dir], cz + DZ[e.dir]) && rnd.nextFloat() < 0.7F) {
            return e.dir;
        }
        int back = e.dir == LEFT ? RIGHT : e.dir == RIGHT ? LEFT : e.dir == UP ? DOWN : e.dir == DOWN ? UP : NONE;
        for (int tries = 0; tries < 6; tries++) {
            int d = opts[rnd.nextInt(n)];
            if (d != back || n == 1) {
                return d;
            }
        }
        return opts[0];
    }

    private void enemiesTick(float dt) {
        float waveK = 1.0F + Math.min(0.45F, (wave - 1) * 0.035F);
        for (int k = enemies.size() - 1; k >= 0; k--) {
            Enemy e = enemies.get(k);
            e.t += dt;
            e.hurt = Math.max(0, e.hurt - dt);
            e.cool -= dt;
            int c = idx((int) e.x, (int) e.z);
            if (flame[c] > 0 && flameBy[c] != -2 && e.hurt <= 0) {
                e.hp--;
                e.hurt = 0.6F;
                events |= E_HIT;
                if (e.hp <= 0) {
                    int by = flameBy[c];
                    if (by >= 0) {
                        players[by].coins += EN_COINS[e.type];
                        players[by].blasted++;
                    } else {
                        // огонь от отражения/обвала: монеты делятся всем живым
                        for (Player p : players) {
                            if (p.alive) {
                                p.coins += 1;
                            }
                        }
                    }
                    if (rnd.nextFloat() < (e.type == EN_BOSS ? 1.0F : 0.16F) && item[c] == I_NONE && grid[c] != SPRING) {
                        item[c] = (byte) (2 + rnd.nextInt(ITEMS - 2));
                        if (item[c] == I_COIN) {
                            item[c] = I_MIRROR;
                        }
                    }
                    enemies.remove(k);
                    events |= E_ENEMY;
                    continue;
                }
            }
            if (e.hp <= 0) {
                enemies.remove(k);
                events |= E_ENEMY;
                continue;
            }
            float speed = EN_SPEED[e.type] * waveK;
            float step = speed * dt;
            float cxm = (int) e.x + 0.5F;
            float czm = (int) e.z + 0.5F;
            int cell = idx((int) e.x, (int) e.z);
            boolean atCenter = Math.abs(e.x - cxm) <= step + 0.001F && Math.abs(e.z - czm) <= step + 0.001F;
            if (atCenter && (e.decided != cell || e.dir == NONE)) {
                e.decided = cell;
                e.x = cxm;
                e.z = czm;
                if (grid[cell] == CRATE) {
                    // злой пылесос всасывает коробку
                    grid[cell] = FLOOR;
                    events |= E_FALL;
                }
                // бомбардир ставит свою хлопушку и убегает
                if (e.type == EN_BOMBER && e.cool <= 0 && bombAt((int) e.x, (int) e.z) == null) {
                    Bomb b = new Bomb();
                    b.x = e.x;
                    b.z = e.z;
                    b.owner = -2;
                    b.range = 2;
                    bombs.add(b);
                    events |= E_PLACE;
                    e.cool = 6.5F;
                }
                if (e.type == EN_BOSS && e.cool <= 0) {
                    e.cool = 7.0F;
                    if (enemies.size() < 12) {
                        for (int d = 1; d <= 4; d++) {
                            int tx = (int) e.x + DX[d];
                            int tz = (int) e.z + DZ[d];
                            if (enemyOpen(tx, tz)) {
                                Enemy m = new Enemy();
                                m.type = EN_SMALL;
                                m.x = tx + 0.5F;
                                m.z = tz + 0.5F;
                                m.netX = m.x;
                                m.netZ = m.z;
                                m.hp = 1;
                                m.hurt = 0.8F;
                                m.cool = 9;
                                enemies.add(m);
                                break;
                            }
                        }
                    }
                }
                e.dir = chooseDir(e);
            }
            if (e.dir != NONE) {
                int nx = (int) e.x + DX[e.dir];
                int nz = (int) e.z + DZ[e.dir];
                boolean ahead = enemyOpen(nx, nz);
                float tx = e.x + DX[e.dir] * step;
                float tz = e.z + DZ[e.dir] * step;
                if (!ahead) {
                    // упёрся: дойти до центра клетки и выбрать заново
                    tx = DX[e.dir] != 0 ? (DX[e.dir] > 0 ? Math.min(tx, cxm) : Math.max(tx, cxm)) : tx;
                    tz = DZ[e.dir] != 0 ? (DZ[e.dir] > 0 ? Math.min(tz, czm) : Math.max(tz, czm)) : tz;
                }
                e.x = tx;
                e.z = tz;
                e.yaw = (float) Math.atan2(DX[e.dir], DZ[e.dir]);
                if (!ahead && Math.abs(e.x - cxm) < 0.001F && Math.abs(e.z - czm) < 0.001F) {
                    e.decided = -1;
                }
            } else {
                e.decided = -1;
            }
            // касание котика
            for (int i = 0; i < 4; i++) {
                Player p = players[i];
                if (!p.alive || p.invuln > 0 || p.jumpT > 0) {
                    continue;
                }
                float r = e.type == EN_BOSS || e.type == EN_FAT ? 0.68F : 0.52F;
                if (Math.abs(p.x - e.x) < r && Math.abs(p.z - e.z) < r) {
                    if (p.shield) {
                        p.shield = false;
                        p.invuln = 1.6F;
                        events |= E_SHIELD;
                    } else {
                        knockOut(i, -2);
                    }
                }
            }
        }
    }

    /** Вышедшего из мультиплеера заменяет бот. */
    void botTakeOver(int i) {
        if (players[i].here) {
            players[i].bot = true;
        }
    }

    // ------------------------------------------------------------------ снимок для гостей
    void write(DataOutputStream o) throws IOException {
        o.writeByte(phase);
        o.writeShort((int) (phaseT * 100));
        o.writeShort((int) (time * 100));
        o.writeByte(round);
        o.writeByte(winner);
        o.writeByte(crownHolder);
        o.writeShort(crownCell);
        o.writeShort(fallN);
        o.writeShort(wave);
        o.writeByte(spawnLeft);
        for (int k = 0; k < 4; k++) {
            o.writeByte(offers[k]);
        }
        o.writeShort((int) (Math.max(-300, Math.min(30000, pistonT)) * 100));
        o.write(grid);
        for (int i = 0; i < N; i++) {
            o.writeByte(item[i]);
            o.writeByte(Math.min(15, (int) Math.ceil(flame[i] * 25)) | (flameBy[i] == -2 ? 16 : 0));
        }
        for (Player p : players) {
            o.writeByte((p.here ? 1 : 0) | (p.alive ? 2 : 0) | (p.moving ? 4 : 0) | (p.kick ? 8 : 0) | (p.shield ? 16 : 0) | (p.bot ? 32 : 0)
                    | (p.spirit ? 64 : 0));
            o.writeByte(Math.min(7, p.sticky) | (p.remote ? 8 : 0) | (p.glove ? 16 : 0) | (p.mirror ? 32 : 0));
            o.writeShort((int) (p.x * 1000));
            o.writeShort((int) (p.z * 1000));
            o.writeByte(faceDir(p.yaw));
            o.writeByte(p.bombs);
            o.writeByte(p.range);
            o.writeByte(p.speedUps);
            o.writeByte((int) (p.ghost * 20));
            o.writeByte((int) (p.invuln * 20));
            o.writeByte((int) (p.respawn * 20));
            o.writeByte(p.wins);
            o.writeShort((int) (p.crownTime * 100));
            o.writeShort(Math.min(30000, p.coins));
            o.writeByte(Math.min(250, p.blasted));
            o.writeByte((int) (p.jumpT * 200));
            o.writeShort((int) (p.toX * 1000));
            o.writeShort((int) (p.toZ * 1000));
            o.writeByte((int) (p.blowCd * 20));
        }
        int nb = Math.min(60, bombs.size());
        o.writeByte(nb);
        for (int k = 0; k < nb; k++) {
            Bomb b = bombs.get(k);
            o.writeShort((int) (b.x * 1000));
            o.writeShort((int) (b.z * 1000));
            o.writeByte(b.vx);
            o.writeByte(b.vz);
            o.writeShort((int) (Math.max(0, b.fuse) * 100));
            o.writeByte(b.range);
            o.writeByte(b.owner);
            o.writeByte(b.pass);
            o.writeByte((b.sticky ? 1 : 0) | (b.remote ? 2 : 0) | (b.stuck + 1) << 2);
            o.writeByte((int) (Math.max(0, b.fly) * 400));
            o.writeShort((int) (b.toX * 1000));
            o.writeShort((int) (b.toZ * 1000));
        }
        int ne = Math.min(40, enemies.size());
        o.writeByte(ne);
        for (int k = 0; k < ne; k++) {
            Enemy e = enemies.get(k);
            o.writeByte(e.type);
            o.writeShort((int) (e.x * 1000));
            o.writeShort((int) (e.z * 1000));
            o.writeByte(e.hp);
            o.writeByte((int) (e.hurt * 50));
            o.writeByte(e.dir);
        }
    }

    /** Применить снимок. own — моё место: своё движение сглаживается, а не прыгает за сервером. */
    void read(DataInputStream in, int own) throws IOException {
        int oldRound = round;
        phase = in.readUnsignedByte();
        phaseT = in.readShort() / 100.0F;
        time = (in.readShort() & 0xFFFF) / 100.0F;
        round = in.readUnsignedByte();
        winner = in.readByte();
        crownHolder = in.readByte();
        crownCell = in.readShort();
        fallN = in.readShort();
        wave = in.readShort();
        spawnLeft = in.readUnsignedByte();
        for (int k = 0; k < 4; k++) {
            offers[k] = Math.max(0, Math.min(SHOP_ITEMS.length - 1, in.readUnsignedByte()));
        }
        pistonT = in.readShort() / 100.0F;
        in.readFully(grid);
        for (int i = 0; i < N; i++) {
            item[i] = (byte) Math.min(ITEMS - 1, in.readUnsignedByte());
            int v = in.readUnsignedByte();
            flame[i] = (v & 15) / 25.0F;
            if ((v & 16) != 0) {
                flameBy[i] = -2;
            }
        }
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            int f = in.readUnsignedByte();
            int f2 = in.readUnsignedByte();
            boolean was = p.alive || p.spirit;
            p.here = (f & 1) != 0;
            p.alive = (f & 2) != 0;
            p.kick = (f & 8) != 0;
            p.shield = (f & 16) != 0;
            p.bot = (f & 32) != 0;
            p.spirit = (f & 64) != 0;
            p.sticky = f2 & 7;
            p.remote = (f2 & 8) != 0;
            p.glove = (f2 & 16) != 0;
            p.mirror = (f2 & 32) != 0;
            boolean active = p.alive || p.spirit;
            float x = in.readShort() / 1000.0F;
            float z = in.readShort() / 1000.0F;
            int face = in.readUnsignedByte();
            float off = Math.abs(x - p.x) + Math.abs(z - p.z);
            if (i != own || !was || !active || round != oldRound || off > 1.1F) {
                p.netX = x;
                p.netZ = z;
                if (!was || !active || round != oldRound || off > 1.6F) {
                    p.x = x;
                    p.z = z;
                }
                p.moving = (f & 4) != 0;
                p.yaw = (float) Math.atan2(DX[face], DZ[face]);
            } else {
                p.netX = x;
                p.netZ = z;
            }
            p.bombs = in.readUnsignedByte();
            p.range = in.readUnsignedByte();
            p.speedUps = in.readUnsignedByte();
            p.ghost = in.readUnsignedByte() / 20.0F;
            p.invuln = in.readUnsignedByte() / 20.0F;
            p.respawn = in.readUnsignedByte() / 20.0F;
            p.wins = in.readUnsignedByte();
            p.crownTime = in.readShort() / 100.0F;
            p.coins = in.readUnsignedShort();
            p.blasted = in.readUnsignedByte();
            float jt = in.readUnsignedByte() / 200.0F;
            float tx = in.readShort() / 1000.0F;
            float tz = in.readShort() / 1000.0F;
            if (jt > 0 && p.jumpT <= 0) {
                p.fromX = p.x;
                p.fromZ = p.z;
            }
            p.jumpT = jt;
            p.toX = tx;
            p.toZ = tz;
            p.blowCd = in.readUnsignedByte() / 20.0F;
        }
        int n = in.readUnsignedByte();
        bombs.clear();
        for (int k = 0; k < n; k++) {
            Bomb b = new Bomb();
            b.x = in.readShort() / 1000.0F;
            b.z = in.readShort() / 1000.0F;
            b.vx = in.readByte();
            b.vz = in.readByte();
            b.fuse = in.readUnsignedShort() / 100.0F;
            b.range = in.readUnsignedByte();
            b.owner = in.readByte();
            b.pass = in.readUnsignedByte();
            int bf = in.readUnsignedByte();
            b.sticky = (bf & 1) != 0;
            b.remote = (bf & 2) != 0;
            b.stuck = Math.min(3, (bf >> 2) - 1);
            b.fly = in.readUnsignedByte() / 400.0F;
            b.toX = in.readShort() / 1000.0F;
            b.toZ = in.readShort() / 1000.0F;
            b.fromX = b.x;
            b.fromZ = b.z;
            bombs.add(b);
        }
        int ne = in.readUnsignedByte();
        // пылесосы: сохраняем плавность, если их число не поменялось
        boolean same = ne == enemies.size();
        if (!same) {
            enemies.clear();
        }
        for (int k = 0; k < ne; k++) {
            Enemy e = same ? enemies.get(k) : new Enemy();
            int type = in.readUnsignedByte();
            float x = in.readShort() / 1000.0F;
            float z = in.readShort() / 1000.0F;
            if (!same || e.type != type) {
                e.x = x;
                e.z = z;
            }
            e.type = Math.min(EN_BOSS, type);
            e.netX = x;
            e.netZ = z;
            e.hp = in.readUnsignedByte();
            e.hurt = in.readUnsignedByte() / 50.0F;
            e.dir = Math.min(4, in.readUnsignedByte());
            if (e.dir != NONE) {
                e.yaw = (float) Math.atan2(DX[e.dir], DZ[e.dir]);
            }
            if (!same) {
                enemies.add(e);
            }
        }
    }

    /** Кадр гостя между снимками: чужие котики плавно едут к присланным точкам, свой ходит сразу. */
    void guestTick(float dt, int own) {
        guestSim = true;
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (p.jumpT > 0) {
                float k0 = 1.0F - p.jumpT / JUMP_TIME;
                p.jumpT = Math.max(0, p.jumpT - dt);
                float k1 = 1.0F - p.jumpT / JUMP_TIME;
                float r = k0 >= 1 ? 1 : (k1 - k0) / (1 - k0);
                p.x += (p.toX - p.x) * r;
                p.z += (p.toZ - p.z) * r;
                continue;
            }
            if (!p.alive && !p.spirit) {
                continue;
            }
            if (i == own && (phase == PLAY || phase == SHOP)) {
                if (p.alive) {
                    movePlayer(i, dt);
                } else if (p.dir != NONE) {
                    p.x = Math.max(0.5F, Math.min(W - 0.5F, p.x + DX[p.dir] * 3.6F * dt));
                    p.z = Math.max(0.5F, Math.min(H - 0.5F, p.z + DZ[p.dir] * 3.6F * dt));
                    p.yaw = (float) Math.atan2(DX[p.dir], DZ[p.dir]);
                }
                float k = Math.min(1.0F, dt * (p.moving ? 1.5F : 9.0F));
                p.x += (p.netX - p.x) * k;
                p.z += (p.netZ - p.z) * k;
            } else {
                float k = Math.min(1.0F, dt * 14.0F);
                p.x += (p.netX - p.x) * k;
                p.z += (p.netZ - p.z) * k;
                if (p.moving) {
                    p.walk += dt * 11.0F;
                }
            }
        }
        guestSim = false;
        for (Bomb b : bombs) {
            b.fuse -= dt;
            if (b.fly > 0) {
                float k0 = 1.0F - b.fly / THROW_TIME;
                b.fly = Math.max(0, b.fly - dt);
                float k1 = 1.0F - b.fly / THROW_TIME;
                float r = k0 >= 1 ? 1 : (k1 - k0) / (1 - k0);
                b.x += (b.toX - b.x) * r;
                b.z += (b.toZ - b.z) * r;
            } else if (b.stuck >= 0) {
                b.x = players[b.stuck].x;
                b.z = players[b.stuck].z;
            } else {
                b.x += b.vx * 6.5F * dt;
                b.z += b.vz * 6.5F * dt;
            }
        }
        for (Enemy e : enemies) {
            float k = Math.min(1.0F, dt * 12.0F);
            e.x += (e.netX - e.x) * k;
            e.z += (e.netZ - e.z) * k;
            e.t += dt;
            e.hurt = Math.max(0, e.hurt - dt);
        }
        fade(dt);
        time += phase == PLAY ? dt : 0;
        pistonT += phase == PLAY && map == MAP_PISTONS ? dt : 0;
        phaseT = Math.max(0, phaseT - dt);
    }
}
