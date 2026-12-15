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

    // ---- призы
    static final int I_NONE = 0;
    static final int I_BOMB = 1;
    static final int I_FIRE = 2;
    static final int I_SPEED = 3;
    static final int I_KICK = 4;
    static final int I_SHIELD = 5;
    static final int I_GHOST = 6;
    static final int I_COIN = 7;

    // ---- режимы
    static final int CLASSIC = 0;
    static final int TEAMS = 1;
    static final int CROWN = 2;
    static final int COINS = 3;
    static final int MODES = 4;
    static final int MAPS = 5;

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

    static final float FUSE = 2.4F;
    static final float FLAME = 0.5F;
    static final float SUDDEN = 70.0F;
    /** Через столько секунд после начала обвала падает и середина арены. */
    static final float LAST_STAND = 62.0F;
    static final int ROUNDS_TO_WIN = 3;
    static final float CROWN_GOAL = 25.0F;
    static final int COIN_GOAL = 20;
    static final float TIMED = 150.0F;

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
        return a == b || mode == TEAMS && team(a) == team(b);
    }

    // ------------------------------------------------------------------ раунд
    void startRound() {
        buildMap();
        bombs.clear();
        for (int i = 0; i < N; i++) {
            flame[i] = 0;
            item[i] = I_NONE;
        }
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.here) {
                p.alive = false;
                continue;
            }
            resetPowers(p);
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
    }

    private void buildMap() {
        float density = map == 1 ? 0.55F : map == 4 ? 0.74F : 0.68F;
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
                    if (box && grid[i] == FLOOR && !nearStart && !center) {
                        grid[i] = CRATE;
                    }
                }
            }
        }
        // у порталов всегда свободно: выйдя из них, есть куда отступить
        for (int c = 0; c < N; c++) {
            if (grid[c] == PORTAL) {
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

    Bomb bombAt(int x, int z) {
        for (Bomb b : bombs) {
            if (b.cx() == x && b.cz() == z) {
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
        time += dt;
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.here) {
                continue;
            }
            if (!p.alive) {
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
            movePlayer(i, dt);
            if (p.wantBomb) {
                p.wantBomb = false;
                place(i);
            }
            pickup(i);
        }
        moveBombs(dt);
        // фитили и взрывы
        for (int k = 0; k < bombs.size(); k++) {
            bombs.get(k).fuse -= dt;
        }
        for (int k = 0; k < bombs.size(); k++) {
            Bomb b = bombs.get(k);
            if (b.fuse <= 0 || flame[idx(b.cx(), b.cz())] > 0) {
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
        if (lastStand || active >= p.bombs || bombAt(x, z) != null || c == WALL || c == CRATE || c == PORTAL) {
            return;
        }
        Bomb b = new Bomb();
        b.x = x + 0.5F;
        b.z = z + 0.5F;
        b.owner = pi;
        b.range = p.range;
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
            if (p.alive && (int) p.x == x && (int) p.z == z) {
                return false;
            }
        }
        return true;
    }

    private void moveBombs(float dt) {
        for (Bomb b : bombs) {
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
        int x = b.cx();
        int z = b.cz();
        burn(x, z, b.owner);
        for (int d = 1; d <= 4; d++) {
            for (int k = 1; k <= b.range; k++) {
                int tx = x + DX[d] * k;
                int tz = z + DZ[d] * k;
                if (!inside(tx, tz) || grid[idx(tx, tz)] == WALL) {
                    break;
                }
                int i = idx(tx, tz);
                if (grid[i] == CRATE) {
                    grid[i] = FLOOR;
                    flame[i] = FLAME;
                    flameBy[i] = b.owner;
                    item[i] = (byte) drop();
                    break;
                }
                boolean hadItem = item[i] != I_NONE;
                burn(tx, tz, b.owner);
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
        return r < 0.28F ? I_BOMB : r < 0.55F ? I_FIRE : r < 0.72F ? I_SPEED : r < 0.82F ? I_KICK : r < 0.92F ? I_SHIELD : I_GHOST;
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
            case I_GHOST -> p.ghost = 8.0F;
            default -> p.coins++;
        }
        events |= it == I_COIN ? E_COIN : E_ITEM;
    }

    private void hits() {
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.alive || p.invuln > 0) {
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
            if (flame[c] > 0) {
                if (p.shield) {
                    p.shield = false;
                    p.invuln = 1.6F;
                    events |= E_SHIELD;
                } else {
                    knockOut(i, flameBy[c]);
                }
            }
        }
    }

    private void knockOut(int i, int by) {
        Player p = players[i];
        p.alive = false;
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
        o.write(grid);
        for (int i = 0; i < N; i++) {
            o.writeByte(item[i] << 4 | Math.min(15, (int) Math.ceil(flame[i] * 25)));
        }
        for (Player p : players) {
            o.writeByte((p.here ? 1 : 0) | (p.alive ? 2 : 0) | (p.moving ? 4 : 0) | (p.kick ? 8 : 0) | (p.shield ? 16 : 0) | (p.bot ? 32 : 0));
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
            o.writeByte(Math.min(120, p.coins));
            o.writeByte(Math.min(120, p.blasted));
        }
        o.writeByte(bombs.size());
        for (Bomb b : bombs) {
            o.writeShort((int) (b.x * 1000));
            o.writeShort((int) (b.z * 1000));
            o.writeByte(b.vx);
            o.writeByte(b.vz);
            o.writeByte((int) (Math.max(0, b.fuse) * 50));
            o.writeByte(b.range);
            o.writeByte(b.owner);
            o.writeByte(b.pass);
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
        in.readFully(grid);
        for (int i = 0; i < N; i++) {
            int v = in.readUnsignedByte();
            item[i] = (byte) (v >> 4);
            flame[i] = (v & 15) / 25.0F;
        }
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            int f = in.readUnsignedByte();
            boolean was = p.alive;
            p.here = (f & 1) != 0;
            p.alive = (f & 2) != 0;
            p.kick = (f & 8) != 0;
            p.shield = (f & 16) != 0;
            p.bot = (f & 32) != 0;
            float x = in.readShort() / 1000.0F;
            float z = in.readShort() / 1000.0F;
            int face = in.readUnsignedByte();
            float off = Math.abs(x - p.x) + Math.abs(z - p.z);
            if (i != own || !was || !p.alive || round != oldRound || off > 1.1F) {
                p.netX = x;
                p.netZ = z;
                if (!was || !p.alive || round != oldRound || off > 1.6F) {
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
            p.coins = in.readUnsignedByte();
            p.blasted = in.readUnsignedByte();
        }
        int n = in.readUnsignedByte();
        bombs.clear();
        for (int k = 0; k < n; k++) {
            Bomb b = new Bomb();
            b.x = in.readShort() / 1000.0F;
            b.z = in.readShort() / 1000.0F;
            b.vx = in.readByte();
            b.vz = in.readByte();
            b.fuse = in.readUnsignedByte() / 50.0F;
            b.range = in.readUnsignedByte();
            b.owner = in.readUnsignedByte();
            b.pass = in.readUnsignedByte();
            bombs.add(b);
        }
    }

    /** Кадр гостя между снимками: чужие котики плавно едут к присланным точкам, свой ходит сразу. */
    void guestTick(float dt, int own) {
        for (int i = 0; i < 4; i++) {
            Player p = players[i];
            if (!p.alive) {
                continue;
            }
            if (i == own && phase == PLAY) {
                movePlayer(i, dt);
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
        for (Bomb b : bombs) {
            b.fuse -= dt;
            b.x += b.vx * 6.5F * dt;
            b.z += b.vz * 6.5F * dt;
        }
        fade(dt);
        time += phase == PLAY ? dt : 0;
        phaseT = Math.max(0, phaseT - dt);
    }
}
