package com.example.miniconsole.movers;

import java.util.Arrays;
import java.util.Random;

/**
 * Бот «Хлопушек». Строит карту опасности (когда какая клетка загорится, с цепными взрывами), уходит из-под огня,
 * ломает коробки, собирает призы и охотится. Четыре уровня отличаются скоростью реакции, ошибками, проверкой пути
 * отхода и умением запирать соперника.
 */
final class BoomBot {
    static final int EASY = 0;
    static final int NORMAL = 1;
    static final int HARD = 2;
    static final int MASTER = 3;
    private static final float[] THINK = {0.34F, 0.2F, 0.11F, 0.1F};
    /** Насколько заранее бот замечает взрыв. */
    private static final float[] SIGHT = {1.3F, 2.0F, 2.6F, 2.6F};
    private static final float[] BOMB_PAUSE = {2.6F, 1.1F, 0.35F, 0.35F};
    private static final float NEVER = 99.0F;
    private static final float STALE = 6.0F;

    private final int me;
    private final int level;
    private final Random rnd;
    private float thinkT;
    private float pause;
    private int target = -1;
    /** Прошлая цель: ей небольшое преимущество, чтобы бот не метался между равными. */
    private int lastTarget = -1;
    private boolean bombThere;
    private int trapCell = -1;
    private final float[] danger = new float[BoomGame.N];
    private final float[] trial = new float[BoomGame.N];
    private final int[] dist = new int[BoomGame.N];
    private final int[] from = new int[BoomGame.N];
    private final int[] queue = new int[BoomGame.N];
    /** Если в клетку попадают порталом — на какой портал надо наступить; иначе -1. */
    private final int[] via = new int[BoomGame.N];
    /** Оценки клеток на этом раздумье: «просто прийти» и «поставить там хлопушку». */
    private final float[] walkScore = new float[BoomGame.N];
    private final float[] bombScore = new float[BoomGame.N];

    BoomBot(int me, int level, long seed) {
        this.me = me;
        this.level = Math.max(0, Math.min(3, level));
        this.rnd = new Random(seed * 31 + me);
    }

    void tick(BoomGame g, float dt) {
        BoomGame.Player p = g.players[me];
        if (!p.alive || g.phase != BoomGame.PLAY) {
            p.dir = BoomGame.NONE;
            target = -1;
            return;
        }
        pause -= dt;
        thinkT -= dt;
        int here = BoomGame.idx((int) p.x, (int) p.z);
        if (thinkT <= 0) {
            thinkT = THINK[level];
            think(g, p, here);
        }
        steer(g, p, here);
    }

    private void steer(BoomGame g, BoomGame.Player p, int here) {
        if (target < 0) {
            p.dir = BoomGame.NONE;
            return;
        }
        int next = target;
        // идём по найденному пути: следующая клетка после текущей
        if (next != here) {
            int guard = 0;
            while (from[next] >= 0 && from[next] != here && guard++ < BoomGame.N) {
                next = from[next];
            }
            if (from[next] != here) {
                thinkT = 0;
                p.dir = BoomGame.NONE;
                return;
            }
            // не входить в огонь: подождать на месте
            if (g.flame[next] > 0 || danger[next] < 0.22F && danger[here] > danger[next]) {
                p.dir = BoomGame.NONE;
                return;
            }
        }
        // за порталом клетка не соседняя: шагать надо на вход, игра сама перенесёт
        int step = next != here && via[next] >= 0 ? via[next] : next;
        float tx = step % BoomGame.W + 0.5F;
        float tz = step / BoomGame.W + 0.5F;
        float dx = tx - p.x;
        float dz = tz - p.z;
        float eps = 0.07F;
        if (Math.abs(dx) < eps && Math.abs(dz) < eps) {
            p.dir = BoomGame.NONE;
            if (next == target) {
                if (bombThere) {
                    p.wantBomb = true;
                    pause = BOMB_PAUSE[level];
                    bombThere = false;
                    thinkT = 0.02F;
                }
                target = -1;
            } else {
                thinkT = 0;
            }
            return;
        }
        if (Math.abs(dx) > Math.abs(dz)) {
            p.dir = dx < 0 ? BoomGame.LEFT : BoomGame.RIGHT;
        } else {
            p.dir = dz < 0 ? BoomGame.DOWN : BoomGame.UP;
        }
    }

    // ------------------------------------------------------------------ опасность
    /** Когда клетки загорятся; extra — клетка воображаемой хлопушки (-1 — нет). */
    private void dangerMap(BoomGame g, float[] out, int extra, int extraRange, float sight) {
        Arrays.fill(out, NEVER);
        int n = g.bombs.size() + (extra >= 0 ? 1 : 0);
        int[] cell = new int[n];
        int[] range = new int[n];
        float[] at = new float[n];
        for (int i = 0; i < g.bombs.size(); i++) {
            BoomGame.Bomb b = g.bombs.get(i);
            cell[i] = BoomGame.idx(b.cx(), b.cz());
            range[i] = b.range;
            at[i] = b.fuse;
        }
        if (extra >= 0) {
            cell[n - 1] = extra;
            range[n - 1] = extraRange;
            at[n - 1] = BoomGame.FUSE;
        }
        // цепная реакция: хлопушка в чужом луче взорвётся вместе с ним
        if (level >= NORMAL) {
            for (int pass = 0; pass < n; pass++) {
                boolean changed = false;
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < n; j++) {
                        if (at[j] > at[i] && reaches(g, cell[i], range[i], cell[j])) {
                            at[j] = at[i];
                            changed = true;
                        }
                    }
                }
                if (!changed) {
                    break;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            if (at[i] > sight) {
                continue;
            }
            int x = cell[i] % BoomGame.W;
            int z = cell[i] / BoomGame.W;
            out[cell[i]] = Math.min(out[cell[i]], at[i]);
            for (int d = 1; d <= 4; d++) {
                for (int k = 1; k <= range[i]; k++) {
                    int tx = x + BoomGame.DX[d] * k;
                    int tz = z + BoomGame.DZ[d] * k;
                    if (!g.inside(tx, tz)) {
                        break;
                    }
                    int c = BoomGame.idx(tx, tz);
                    if (g.grid[c] == BoomGame.WALL) {
                        break;
                    }
                    out[c] = Math.min(out[c], at[i]);
                    if (g.grid[c] == BoomGame.CRATE || g.item[c] != 0) {
                        break;
                    }
                }
            }
        }
        for (int c = 0; c < BoomGame.N; c++) {
            if (g.flame[c] > 0.03F) {
                out[c] = 0;
            }
        }
        if (level >= HARD) {
            for (int k = 0; k < 3; k++) {
                int c = g.nextFall(k);
                if (c >= 0 && g.time > BoomGame.SUDDEN - 0.6F) {
                    out[c] = Math.min(out[c], 0.3F + k * 0.45F);
                }
            }
        }
    }

    private boolean reaches(BoomGame g, int a, int range, int b) {
        int ax = a % BoomGame.W;
        int az = a / BoomGame.W;
        int bx = b % BoomGame.W;
        int bz = b / BoomGame.W;
        if (ax != bx && az != bz) {
            return false;
        }
        int d = Math.abs(ax - bx) + Math.abs(az - bz);
        if (d > range) {
            return false;
        }
        int sx = Integer.signum(bx - ax);
        int sz = Integer.signum(bz - az);
        for (int k = 1; k < d; k++) {
            byte c = g.grid[BoomGame.idx(ax + sx * k, az + sz * k)];
            if (c == BoomGame.WALL || c == BoomGame.CRATE) {
                return false;
            }
        }
        return true;
    }

    /** Волна от клетки start: расстояния по проходимым клеткам, куда можно успеть до взрыва. */
    private int flood(BoomGame g, int who, int start, float[] dg, int blocked, float speed) {
        Arrays.fill(dist, -1);
        Arrays.fill(from, -1);
        Arrays.fill(via, -1);
        dist[start] = 0;
        queue[0] = start;
        int head = 0;
        int tail = 1;
        while (head < tail) {
            int c = queue[head++];
            int x = c % BoomGame.W;
            int z = c / BoomGame.W;
            int first = rnd.nextInt(4);
            for (int k = 0; k < 4; k++) {
                int d = 1 + (first + k) % 4;
                int tx = x + BoomGame.DX[d];
                int tz = z + BoomGame.DZ[d];
                if (!g.inside(tx, tz)) {
                    continue;
                }
                int t = BoomGame.idx(tx, tz);
                if (t == blocked || !g.open(who, tx, tz) || g.flame[t] > 0) {
                    continue;
                }
                int gate = -1;
                if (g.grid[t] == BoomGame.PORTAL && t != start) {
                    int ox = BoomGame.W - 1 - tx;
                    int oz = BoomGame.H - 1 - tz;
                    int out = BoomGame.idx(ox, oz);
                    if (g.grid[out] == BoomGame.PORTAL && g.bombAt(ox, oz) == null && out != blocked && g.flame[out] <= 0) {
                        gate = t;
                        t = out;
                    }
                }
                if (dist[t] >= 0) {
                    continue;
                }
                float arrive = (dist[c] + 1) / speed;
                // нельзя проходить через клетку в момент её взрыва
                if (dg[t] < NEVER && arrive > dg[t] - 0.35F && arrive < dg[t] + BoomGame.FLAME + 0.1F) {
                    continue;
                }
                dist[t] = dist[c] + 1;
                from[t] = c;
                via[t] = gate;
                queue[tail++] = t;
            }
        }
        return tail;
    }

    private void think(BoomGame g, BoomGame.Player p, int here) {
        dangerMap(g, danger, -1, 0, SIGHT[level]);
        int n = flood(g, me, here, danger, -1, p.speed());
        bombThere = false;
        if (danger[here] < NEVER) {
            // бежать в ближайшую безопасную клетку
            target = -1;
            for (int i = 0; i < n; i++) {
                if (danger[queue[i]] >= NEVER) {
                    target = queue[i];
                    return;
                }
            }
            float late = -1;
            for (int i = 0; i < n; i++) {
                if (danger[queue[i]] > late) {
                    late = danger[queue[i]];
                    target = queue[i];
                }
            }
            return;
        }
        // новичок часто просто гуляет
        if (level == EASY && rnd.nextFloat() < 0.3F) {
            int c = queue[rnd.nextInt(n)];
            target = danger[c] >= NEVER ? c : here;
            return;
        }
        findTraps(g, p);
        int crates = 0;
        for (byte b : g.grid) {
            crates += b == BoomGame.CRATE ? 1 : 0;
        }
        // сильные боты идут на соперника, когда ломать уже почти нечего или раунд затянулся
        float hunt = level >= HARD ? (crates < 25 || g.time > 35 ? (level == MASTER ? 0.7F : 1.1F) : 0.15F) : 0.0F;
        flood(g, me, here, danger, -1, p.speed());
        int before = target >= 0 ? target : lastTarget;
        Arrays.fill(walkScore, -NEVER * 100);
        Arrays.fill(bombScore, -NEVER * 100);
        int active = 0;
        for (BoomGame.Bomb b : g.bombs) {
            if (b.owner == me) {
                active++;
            }
        }
        boolean canBomb = active < p.bombs && pause <= 0;
        for (int i = 0; i < n; i++) {
            int c = queue[i];
            if (danger[c] < NEVER) {
                continue;
            }
            float d = dist[c];
            float score = -d * 1.0F + rnd.nextFloat() * (level == EASY ? 6.0F : level == NORMAL ? 2.0F : level == HARD ? 0.8F : 0.3F);
            if (hunt > 0 && g.mode != BoomGame.COINS) {
                score -= Math.min(16.0F, enemyDistance(g, c)) * hunt;
            }
            float value = 0;
            if (g.item[c] != 0) {
                value = g.item[c] == BoomGame.I_COIN ? 15 : 12;
            }
            if (g.mode == BoomGame.CROWN) {
                if (c == g.crownCell) {
                    value += 40;
                } else if (g.crownHolder == me) {
                    // с короной — держаться подальше от всех
                    value += Math.min(10, enemyDistance(g, c)) * 1.6F;
                }
            }
            // мастер не суётся в тупики, когда соперник рядом
            if (level == MASTER && enemyDistance(g, c) < 4.0F && exits(g, c) < 2) {
                score -= 7.0F;
            }
            if (c == before && c != here) {
                // заскучавший бот доводит задуманное до конца, а не меняет решение вслед за соперником
                score += pause < -STALE ? 40.0F : 2.0F;
            }
            if (value > 0) {
                walkScore[c] = score + value;
            }
            if (canBomb && g.bombAt(c % BoomGame.W, c / BoomGame.W) == null && g.grid[c] != BoomGame.PORTAL && g.grid[c] != BoomGame.CRATE) {
                float v = bombValue(g, p, c);
                if (c == trapCell) {
                    v += 12;
                }
                if (v > 0) {
                    bombScore[c] = score + v;
                }
            }
        }
        // лучшая цель; место под хлопушку без пути отхода отбрасывается, и берётся следующее по выгоде
        int pick;
        boolean wantBomb;
        while (true) {
            float best = -NEVER * 100;
            pick = -1;
            wantBomb = false;
            for (int c = 0; c < BoomGame.N; c++) {
                if (walkScore[c] > best) {
                    best = walkScore[c];
                    pick = c;
                    wantBomb = false;
                }
                if (bombScore[c] > best) {
                    best = bombScore[c];
                    pick = c;
                    wantBomb = true;
                }
            }
            if (!wantBomb || canEscape(g, p, pick)) {
                break;
            }
            bombScore[pick] = -NEVER * 100;
        }
        // проверка отхода затирает волну — строим её заново от себя
        n = flood(g, me, here, danger, -1, p.speed());
        // отряд замкнут в углу и ломать нечего — идти в сторону соперника
        if (pick < 0 || level >= HARD && pick == here && !wantBomb) {
            float near = 1.0E9F;
            for (int i = 0; i < n; i++) {
                int c = queue[i];
                if (danger[c] < NEVER) {
                    continue;
                }
                float v = enemyDistance(g, c) + rnd.nextFloat();
                if (v < near) {
                    near = v;
                    pick = c;
                }
            }
        }
        // новичок изредка не решается поставить хлопушку
        if (wantBomb && level == EASY && rnd.nextFloat() < 0.12F) {
            wantBomb = false;
        }
        if (pick >= 0 && pick != here && dist[pick] < 0) {
            pick = -1;
        }
        target = pick;
        lastTarget = pick;
        bombThere = wantBomb;
    }

    /** Будет ли куда уйти от своей хлопушки, поставленной в клетке c. */
    private boolean canEscape(BoomGame g, BoomGame.Player p, int c) {
        dangerMap(g, trial, c, p.range, NEVER);
        int m = flood(g, me, c, trial, -1, p.speed() * 0.85F);
        for (int i = 0; i < m; i++) {
            if (trial[queue[i]] >= NEVER && dist[queue[i]] / p.speed() < BoomGame.FUSE - 0.5F) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ловушка: клетка рядом с нами, хлопушка в которой оставит соперника без единой безопасной клетки.
     * Ловкий замечает такое иногда, мастер — всегда и дальше.
     */
    private void findTraps(BoomGame g, BoomGame.Player p) {
        trapCell = -1;
        if (level < HARD || level == HARD && rnd.nextFloat() > 0.25F) {
            return;
        }
        int active = 0;
        for (BoomGame.Bomb b : g.bombs) {
            active += b.owner == me ? 1 : 0;
        }
        if (active >= p.bombs) {
            return;
        }
        int reach = 2;
        int hx = (int) p.x;
        int hz = (int) p.z;
        for (int i = 0; i < 4; i++) {
            BoomGame.Player o = g.players[i];
            if (g.sameSide(me, i) || !o.alive || o.invuln > 0 || o.shield || Math.abs(o.x - p.x) + Math.abs(o.z - p.z) > reach + p.range) {
                continue;
            }
            int enemy = BoomGame.idx((int) o.x, (int) o.z);
            for (int dz = -reach; dz <= reach; dz++) {
                for (int dx = -reach; dx <= reach; dx++) {
                    int x = hx + dx;
                    int z = hz + dz;
                    if (Math.abs(dx) + Math.abs(dz) > reach || !g.inside(x, z) || !g.open(me, x, z) || g.bombAt(x, z) != null) {
                        continue;
                    }
                    int c = BoomGame.idx(x, z);
                    if (danger[c] < NEVER || g.grid[c] == BoomGame.PORTAL || c != enemy && !reaches(g, c, p.range, enemy)
                            && Math.abs(x - (int) o.x) + Math.abs(z - (int) o.z) > 2) {
                        continue;
                    }
                    dangerMap(g, trial, c, p.range, NEVER);
                    if (trial[enemy] >= NEVER) {
                        continue;
                    }
                    int m = flood(g, i, enemy, trial, c == enemy ? -1 : c, o.speed());
                    boolean free = false;
                    for (int k = 0; k < m && !free; k++) {
                        free = trial[queue[k]] >= NEVER;
                    }
                    if (!free) {
                        trapCell = c;
                        return;
                    }
                }
            }
        }
    }

    private int exits(BoomGame g, int c) {
        int n = 0;
        for (int d = 1; d <= 4; d++) {
            int x = c % BoomGame.W + BoomGame.DX[d];
            int z = c / BoomGame.W + BoomGame.DZ[d];
            n += g.open(me, x, z) ? 1 : 0;
        }
        return n;
    }

    private float enemyDistance(BoomGame g, int c) {
        float d = 40;
        for (int i = 0; i < 4; i++) {
            BoomGame.Player o = g.players[i];
            if (!g.sameSide(me, i) && o.alive) {
                d = Math.min(d, Math.abs(o.x - c % BoomGame.W - 0.5F) + Math.abs(o.z - c / BoomGame.W - 0.5F));
            }
        }
        return d;
    }

    /** Насколько выгодно поставить хлопушку в клетке. */
    private float bombValue(BoomGame g, BoomGame.Player p, int c) {
        int x = c % BoomGame.W;
        int z = c / BoomGame.W;
        float v = 0;
        for (int d = 1; d <= 4; d++) {
            for (int k = 1; k <= p.range; k++) {
                int tx = x + BoomGame.DX[d] * k;
                int tz = z + BoomGame.DZ[d] * k;
                if (!g.inside(tx, tz)) {
                    break;
                }
                int t = BoomGame.idx(tx, tz);
                if (g.grid[t] == BoomGame.WALL) {
                    break;
                }
                if (g.grid[t] == BoomGame.CRATE) {
                    // уже горящую цель второй раз не ломаем
                    if (danger[t] >= NEVER) {
                        v += g.mode == BoomGame.COINS ? 8 : 5;
                    }
                    break;
                }
                for (int i = 0; i < 4; i++) {
                    BoomGame.Player o = g.players[i];
                    if (g.sameSide(me, i) && i != me && o.alive && BoomGame.idx((int) o.x, (int) o.z) == t) {
                        v -= level >= HARD ? 20 : 0;
                    } else if (!g.sameSide(me, i) && o.alive && o.invuln <= 0 && BoomGame.idx((int) o.x, (int) o.z) == t) {
                        v += level == EASY ? 3 : level == NORMAL ? 9 : 18;
                        if (g.crownHolder == i) {
                            v += 20;
                        }
                    }
                }
            }
        }
        // мастер и ловкий «подпирают»: соперник в двух шагах от хлопушки
        if (level >= HARD) {
            float d = enemyDistance(g, c);
            if (d < 2.2F) {
                v += 3;
            }
        }
        return v;
    }
}
