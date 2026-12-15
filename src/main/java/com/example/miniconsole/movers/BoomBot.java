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
    private static final float[] THINK = {0.3F, 0.14F, 0.09F, 0.06F};
    /** Насколько заранее бот замечает взрыв. */
    private static final float[] SIGHT = {1.4F, 2.4F, 2.8F, 3.0F};
    private static final float[] BOMB_PAUSE = {2.0F, 0.6F, 0.3F, 0.25F};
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
    /** Клетки, куда нельзя ступать в этом раздумье (пылесосы, батуты). */
    private final boolean[] avoid = new boolean[BoomGame.N];
    private final float[] mine = new float[BoomGame.N];
    /** Когда пылесос может оказаться в клетке (99 — далеко). */
    private final float[] enemyT = new float[BoomGame.N];
    /** Поставить хлопушку и сразу бросить её перчаткой в эту сторону (0 — нет). */
    private int throwDir;
    private float throwT;
    private float shopT;
    private float spiritThink;
    private int spiritTarget = -1;
    private int spiritDir;

    BoomBot(int me, int level, long seed) {
        this.me = me;
        this.level = Math.max(0, Math.min(3, level));
        this.rnd = new Random(seed * 31 + me);
    }

    void tick(BoomGame g, float dt) {
        BoomGame.Player p = g.players[me];
        if (g.phase == BoomGame.SHOP) {
            p.dir = BoomGame.NONE;
            target = -1;
            shop(g, p, dt);
            return;
        }
        if (g.phase != BoomGame.PLAY) {
            p.dir = BoomGame.NONE;
            target = -1;
            return;
        }
        if (!p.alive) {
            target = -1;
            if (p.spirit && level >= NORMAL) {
                spirit(g, p, dt);
            } else {
                p.dir = BoomGame.NONE;
            }
            return;
        }
        if (p.jumpT > 0) {
            return;
        }
        pause -= dt;
        thinkT -= dt;
        forcedT -= dt;
        int here = BoomGame.idx((int) p.x, (int) p.z);
        // перчатка: хлопушка уже под лапами — повернуться и бросить
        if (throwDir != 0) {
            throwT -= dt;
            BoomGame.Bomb b = g.bombAt((int) p.x, (int) p.z);
            if (b != null && b.owner == me) {
                p.yaw = (float) Math.atan2(BoomGame.DX[throwDir], BoomGame.DZ[throwDir]);
                p.wantAct = true;
                throwDir = 0;
                thinkT = 0.05F;
            } else if (throwT <= 0) {
                throwDir = 0;
            }
        }
        if (thinkT <= 0) {
            thinkT = THINK[level];
            think(g, p, here);
        }
        steer(g, p, here);
    }

    private int forced;
    private float forcedT;

    private void steer(BoomGame g, BoomGame.Player p, int here) {
        if (forcedT > 0) {
            p.dir = forced;
            return;
        }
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
            // ждать на месте имеет смысл только перед огнём; от пылесоса надо уходить
            boolean beast = enemyT[next] < 1.2F || enemyT[here] < 1.2F;
            if (g.flame[next] > 0 || !beast && danger[next] < 0.22F && danger[here] > danger[next]) {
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
    /** Считать свои хлопушки на пульте взорвавшимися прямо сейчас (проверка «можно ли жать»). */
    private boolean ownRemote;

    /** Когда клетки загорятся; extra — клетка воображаемой хлопушки (-1 — нет). */
    private void dangerMap(BoomGame g, float[] out, int extra, int extraRange, float sight) {
        Arrays.fill(out, NEVER);
        int n = g.bombs.size() + (extra >= 0 ? 1 : 0);
        int[] cell = new int[n];
        int[] range = new int[n];
        float[] at = new float[n];
        for (int i = 0; i < g.bombs.size(); i++) {
            BoomGame.Bomb b = g.bombs.get(i);
            int bx = b.fly > 0 ? (int) b.toX : b.cx();
            int bz = b.fly > 0 ? (int) b.toZ : b.cz();
            cell[i] = BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, bx)), Math.max(0, Math.min(BoomGame.H - 1, bz)));
            range[i] = b.range;
            at[i] = b.fuse;
            if (b.remote) {
                // свой пульт — взорву, когда сам решу; чужой может бахнуть в любой миг
                boolean live = b.owner >= 0 && g.players[b.owner].alive;
                at[i] = b.owner == me ? (ownRemote ? 0.25F : NEVER) : live ? Math.min(b.fuse, 0.6F) : b.fuse;
            }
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
        // поршни: клетка, которая скоро станет стеной, опасна к этому времени
        if (g.map == BoomGame.MAP_PISTONS) {
            float until;
            int next;
            if (g.pistonT < 0) {
                until = -g.pistonT;
                next = 0;
            } else {
                until = BoomGame.PISTON_CYCLE - g.pistonT % BoomGame.PISTON_CYCLE;
                next = (g.pistonsOut() + 1) % 2;
            }
            if (until <= sight + 0.5F) {
                for (int c = 0; c < BoomGame.N; c++) {
                    if (BoomGame.pistonGroup(c) == next) {
                        out[c] = Math.min(out[c], Math.max(0.05F, until - 0.15F));
                    }
                }
            }
        }
        // пылесосы «Волн»: клетки, куда они доедут меньше чем за 1.2 с, опасны
        for (int c = 0; c < BoomGame.N; c++) {
            if (enemyT[c] < 1.2F) {
                out[c] = Math.min(out[c], Math.max(0.05F, enemyT[c]));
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
                if (t == blocked || !g.open(who, tx, tz) || g.flame[t] > 0 || who == me && avoid[t]) {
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
                if (who == me && enemyT[t] < arrive + 0.25F) {
                    continue;
                }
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
        java.util.Arrays.fill(avoid, false);
        for (int c = 0; c < BoomGame.N; c++) {
            avoid[c] = g.grid[c] == BoomGame.SPRING && c != here;
        }
        for (BoomGame.Enemy e : g.enemies) {
            avoid[BoomGame.idx((int) e.x, (int) e.z)] = true;
        }
        enemyTimes(g);
        dangerMap(g, danger, -1, 0, SIGHT[level]);
        // прилипла чужая хлопушка: бежать к соперникам, чтобы утащить их с собой
        for (BoomGame.Bomb b : g.bombs) {
            if (b.stuck == me && level >= NORMAL) {
                int n0 = flood(g, me, here, danger, -1, p.speed());
                float near = 1.0E9F;
                target = -1;
                for (int i = 0; i < n0; i++) {
                    float v = enemyDistance(g, queue[i]);
                    if (v < near) {
                        near = v;
                        target = queue[i];
                    }
                }
                bombThere = false;
                return;
            }
        }
        // пылесос близко: хлопушка под ноги — она преграждает ему путь и взорвёт, если сунется
        if (!g.enemies.isEmpty() && enemyT[here] < 1.0F && pause <= 0 && g.bombAt((int) p.x, (int) p.z) == null) {
            int active = 0;
            for (BoomGame.Bomb b : g.bombs) {
                active += b.owner == me ? 1 : 0;
            }
            if (active < p.bombs && g.grid[here] != BoomGame.SPRING && canEscape(g, p, here)) {
                p.wantBomb = true;
                pause = 0.4F;
                dangerMap(g, danger, here, p.range, SIGHT[level]);
            }
        }
        // пульт: жму, когда сам в безопасности, а в огне окажется соперник (или коробки, если ждать долго)
        if (p.remote && level >= NORMAL) {
            boolean have = false;
            float oldest = 99;
            for (BoomGame.Bomb b : g.bombs) {
                if (b.owner == me && b.remote) {
                    have = true;
                    oldest = Math.min(oldest, b.fuse);
                }
            }
            if (have) {
                ownRemote = true;
                dangerMap(g, mine, -1, 0, NEVER);
                ownRemote = false;
                if (mine[here] >= NEVER) {
                    boolean worth = oldest < BoomGame.REMOTE_FUSE - 3.0F;
                    for (int i = 0; i < 4 && !worth; i++) {
                        BoomGame.Player o = g.players[i];
                        worth = !g.sameSide(me, i) && o.alive && o.invuln <= 0 && mine[BoomGame.idx((int) o.x, (int) o.z)] < NEVER;
                    }
                    for (BoomGame.Enemy e : g.enemies) {
                        worth |= mine[BoomGame.idx((int) e.x, (int) e.z)] < NEVER;
                    }
                    if (worth) {
                        p.wantAct = true;
                    }
                }
            }
        }
        // пинок: хлопушка рядом, а за ней по прямой соперник — толкнуть в него
        if (p.kick && level >= NORMAL) {
            int d = kickLine(g, here);
            if (d != 0) {
                target = -1;
                forced = d;
                forcedT = 0.25F;
                thinkT = 0.2F;
                return;
            }
        }
        // перчатка: соперник за стенкой в 3–5 клетках по прямой — поставить и сразу бросить
        if (p.glove && level >= NORMAL && throwDir == 0 && danger[here] >= NEVER && pause <= 0 && g.bombAt((int) p.x, (int) p.z) == null) {
            int active = 0;
            for (BoomGame.Bomb b : g.bombs) {
                active += b.owner == me ? 1 : 0;
            }
            int d = throwLine(g, here);
            if (d != 0 && active < p.bombs && !p.remote) {
                p.wantBomb = true;
                throwDir = d;
                throwT = 0.4F;
                pause = BOMB_PAUSE[level];
                p.dir = BoomGame.NONE;
                return;
            }
        }
        int n = flood(g, me, here, danger, -1, p.speed());
        bombThere = false;
        if (danger[here] < NEVER) {
            // бежать в ближайшую безопасную клетку; прежнюю цель не бросать, если она всё ещё годится (без метаний)
            int keep = target;
            target = -1;
            int nearest = -1;
            for (int i = 0; i < n; i++) {
                if (danger[queue[i]] >= NEVER) {
                    nearest = queue[i];
                    break;
                }
            }
            if (nearest >= 0) {
                boolean keepOk = keep >= 0 && keep != here && dist[keep] >= 0 && danger[keep] >= NEVER && dist[keep] <= dist[nearest] + 1;
                target = keepOk ? keep : nearest;
                return;
            }
            float late = -1;
            for (int i = 0; i < n; i++) {
                int c = queue[i];
                float v = Math.min(danger[c], 3.0F) + Math.min(enemyT[c], 3.0F);
                if (v > late) {
                    late = v;
                    target = c;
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
        // охота: сильные идут на соперника рано, обычный — когда раунд затянулся
        float hunt = level >= HARD ? (crates < 40 || g.time > 18 ? (level == MASTER ? 1.0F : 0.8F) : 0.35F)
                : level == NORMAL ? (crates < 30 || g.time > 22 ? 0.55F : 0.1F) : 0.0F;
        if (g.mode == BoomGame.WAVES) {
            hunt = level >= NORMAL ? 0.3F : 0.1F;
        }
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
            float score = -d * 1.0F + rnd.nextFloat() * (level == EASY ? 6.0F : level == NORMAL ? 1.2F : level == HARD ? 0.6F : 0.3F);
            if (hunt > 0 && g.mode != BoomGame.COINS) {
                score -= Math.min(16.0F, enemyDistance(g, c)) * hunt;
            }
            float value = 0;
            if (g.item[c] != 0) {
                int it = g.item[c];
                // сильные жадно берут то, что делает их опаснее
                boolean key = it == BoomGame.I_BOMB && p.bombs < 4 || it == BoomGame.I_FIRE && p.range < 5 || it == BoomGame.I_KICK && !p.kick
                        || it == BoomGame.I_GLOVE || it == BoomGame.I_REMOTE;
                value = it == BoomGame.I_COIN ? 15 : key && level >= HARD ? 18 : 12;
            }
            if (g.mode == BoomGame.CROWN) {
                if (c == g.crownCell) {
                    value += 40;
                } else if (g.crownHolder == me) {
                    // с короной — держаться подальше от всех
                    value += Math.min(10, enemyDistance(g, c)) * 1.6F;
                }
            }
            // мастер не суётся в тупики, когда соперник рядом; в «Волнах» так делают все, кроме новичка
            if (level == MASTER && enemyDistance(g, c) < 4.0F && exits(g, c) < 2) {
                score -= 7.0F;
            }
            if (g.mode == BoomGame.WAVES && level >= NORMAL && exits(g, c) < 2 && enemyDistance(g, c) < 7.0F) {
                score -= 12.0F;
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
        if (pick < 0 || level >= NORMAL && pick == here && !wantBomb) {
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
        // запас времени: у мастера больше — он не рискует ради коробки
        float margin = level >= HARD ? 0.6F : 0.5F;
        int safe = 0;
        for (int i = 0; i < m; i++) {
            if (trial[queue[i]] >= NEVER && dist[queue[i]] / p.speed() < BoomGame.FUSE - margin) {
                // сильным ботам нужно хотя бы два укрытия: одно могут занять или перекрыть
                if (++safe >= 1) {
                    return true;
                }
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
        if (level < NORMAL || level == NORMAL && rnd.nextFloat() > 0.3F || level == HARD && rnd.nextFloat() > 0.6F) {
            return;
        }
        int active = 0;
        for (BoomGame.Bomb b : g.bombs) {
            active += b.owner == me ? 1 : 0;
        }
        if (active >= p.bombs) {
            return;
        }
        int reach = level == MASTER ? 3 : 2;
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
        for (BoomGame.Enemy e : g.enemies) {
            d = Math.min(d, Math.abs(e.x - c % BoomGame.W - 0.5F) + Math.abs(e.z - c / BoomGame.W - 0.5F));
        }
        return d;
    }

    private final int[] eq = new int[BoomGame.N];
    private final int[] ed = new int[BoomGame.N];

    /** Когда каждый пылесос сможет доехать до клетки — по настоящим проходам, а не по прямой. */
    private void enemyTimes(BoomGame g) {
        Arrays.fill(enemyT, NEVER);
        boolean angry = g.angry();
        for (BoomGame.Enemy e : g.enemies) {
            float sp = BoomGame.EN_SPEED[e.type] * 1.25F;
            Arrays.fill(ed, -1);
            int start = BoomGame.idx((int) e.x, (int) e.z);
            ed[start] = 0;
            eq[0] = start;
            int head = 0;
            int tail = 1;
            while (head < tail) {
                int c = eq[head++];
                // в полклетки едет уже сейчас
                float tt = Math.max(0.0F, (ed[c] - 0.55F) / sp);
                enemyT[c] = Math.min(enemyT[c], tt);
                if (ed[c] >= 6) {
                    continue;
                }
                int x = c % BoomGame.W;
                int z = c / BoomGame.W;
                for (int d = 1; d <= 4; d++) {
                    int tx = x + BoomGame.DX[d];
                    int tz = z + BoomGame.DZ[d];
                    if (!g.inside(tx, tz)) {
                        continue;
                    }
                    int t = BoomGame.idx(tx, tz);
                    byte gr = g.grid[t];
                    if (ed[t] >= 0 || gr == BoomGame.WALL || gr == BoomGame.CRATE && !angry || g.bombAt(tx, tz) != null) {
                        continue;
                    }
                    ed[t] = ed[c] + 1;
                    eq[tail++] = t;
                }
            }
        }
    }

    /** Есть ли соперник (котик или пылесос) в клетке. */
    private boolean foeAt(BoomGame g, int x, int z) {
        for (int i = 0; i < 4; i++) {
            BoomGame.Player o = g.players[i];
            if (!g.sameSide(me, i) && o.alive && o.invuln <= 0 && (int) o.x == x && (int) o.z == z) {
                return true;
            }
        }
        for (BoomGame.Enemy e : g.enemies) {
            if ((int) e.x == x && (int) e.z == z) {
                return true;
            }
        }
        return false;
    }

    /** Направление пинка: соседняя неподвижная хлопушка, за ней по свободной прямой соперник (0 — нет). */
    private int kickLine(BoomGame g, int here) {
        int hx = here % BoomGame.W;
        int hz = here / BoomGame.W;
        for (int d = 1; d <= 4; d++) {
            BoomGame.Bomb b = g.bombAt(hx + BoomGame.DX[d], hz + BoomGame.DZ[d]);
            if (b == null || b.vx != 0 || b.vz != 0 || b.fuse < 1.1F) {
                continue;
            }
            for (int k = 2; k <= 7; k++) {
                int tx = hx + BoomGame.DX[d] * k;
                int tz = hz + BoomGame.DZ[d] * k;
                if (!g.inside(tx, tz)) {
                    break;
                }
                if (foeAt(g, tx, tz)) {
                    return d;
                }
                if (!g.openForBomb(tx, tz)) {
                    break;
                }
            }
        }
        return 0;
    }

    /** Направление броска: соперник ровно в 3–5 клетках по прямой (через стены и коробки), 0 — нет. */
    private int throwLine(BoomGame g, int here) {
        int hx = here % BoomGame.W;
        int hz = here / BoomGame.W;
        for (int d = 1; d <= 4; d++) {
            for (int k = 3; k <= 5; k++) {
                int tx = hx + BoomGame.DX[d] * k;
                int tz = hz + BoomGame.DZ[d] * k;
                if (!g.inside(tx, tz)) {
                    break;
                }
                byte c = g.grid[BoomGame.idx(tx, tz)];
                if (foeAt(g, tx, tz) && c != BoomGame.WALL && c != BoomGame.CRATE) {
                    return d;
                }
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ лавка «Волн»
    private void shop(BoomGame g, BoomGame.Player p, float dt) {
        shopT -= dt;
        if (shopT > 0 || !p.alive) {
            return;
        }
        shopT = 0.6F + rnd.nextFloat() * 0.8F;
        int best = -1;
        int bestScore = 0;
        for (int k = 0; k < 4; k++) {
            int o = g.offers[k];
            if (p.coins < BoomGame.SHOP_PRICE[o]) {
                continue;
            }
            int it = BoomGame.SHOP_ITEMS[o];
            int v = switch (it) {
                case BoomGame.I_BOMB -> p.bombs < 4 ? 9 : 2;
                case BoomGame.I_FIRE -> p.range < 5 ? 8 : 2;
                case BoomGame.I_SPEED -> p.speedUps < 2 ? 6 : 1;
                case BoomGame.I_SHIELD -> p.shield ? 0 : 7;
                case BoomGame.I_MIRROR -> p.mirror ? 0 : 6;
                case BoomGame.I_KICK -> p.kick ? 0 : 5;
                case BoomGame.I_REMOTE -> p.remote ? 0 : 4;
                case BoomGame.I_GLOVE -> p.glove ? 0 : 4;
                default -> p.sticky < 3 ? 3 : 0;
            };
            if (v > bestScore) {
                bestScore = v;
                best = k;
            }
        }
        if (best >= 0) {
            p.wantBuy = best;
        }
    }

    // ------------------------------------------------------------------ призрак
    private void spirit(BoomGame g, BoomGame.Player p, float dt) {
        spiritThink -= dt;
        if (spiritThink <= 0) {
            spiritThink = THINK[level] * 2;
            spiritTarget = -1;
            spiritDir = 0;
            if (p.blowCd <= 0.3F) {
                float best = 99;
                for (BoomGame.Bomb b : g.bombs) {
                    if (!b.grounded() || b.vx != 0 || b.vz != 0 || b.fuse < 0.8F) {
                        continue;
                    }
                    int bx = b.cx();
                    int bz = b.cz();
                    for (int d = 1; d <= 4; d++) {
                        if (!g.openForBomb(bx + BoomGame.DX[d], bz + BoomGame.DZ[d])) {
                            continue;
                        }
                        for (int k = 1; k <= 6; k++) {
                            int tx = bx + BoomGame.DX[d] * k;
                            int tz = bz + BoomGame.DZ[d] * k;
                            if (!g.inside(tx, tz)) {
                                break;
                            }
                            if (foeAt(g, tx, tz)) {
                                int from = BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, bx - BoomGame.DX[d])),
                                        Math.max(0, Math.min(BoomGame.H - 1, bz - BoomGame.DZ[d])));
                                float dist = Math.abs(p.x - from % BoomGame.W - 0.5F) + Math.abs(p.z - from / BoomGame.W - 0.5F);
                                if (dist < best) {
                                    best = dist;
                                    spiritTarget = from;
                                    spiritDir = d;
                                }
                                break;
                            }
                            if (!g.openForBomb(tx, tz)) {
                                break;
                            }
                        }
                    }
                }
            }
        }
        float tx;
        float tz;
        if (spiritTarget >= 0) {
            tx = spiritTarget % BoomGame.W + 0.5F;
            tz = spiritTarget / BoomGame.W + 0.5F;
        } else {
            // парить рядом с соперниками, чтобы быть наготове
            float best = 99;
            tx = p.x;
            tz = p.z;
            for (int i = 0; i < 4; i++) {
                BoomGame.Player o = g.players[i];
                if (o.alive && !g.sameSide(me, i)) {
                    float d = Math.abs(o.x - p.x) + Math.abs(o.z - p.z);
                    if (d < best) {
                        best = d;
                        tx = o.x + 1.5F;
                        tz = o.z;
                    }
                }
            }
            for (BoomGame.Enemy e : g.enemies) {
                float d = Math.abs(e.x - p.x) + Math.abs(e.z - p.z);
                if (d < best) {
                    best = d;
                    tx = e.x;
                    tz = e.z + 1.5F;
                }
            }
        }
        float dx = tx - p.x;
        float dz = tz - p.z;
        if (Math.abs(dx) < 0.15F && Math.abs(dz) < 0.15F) {
            p.dir = BoomGame.NONE;
            if (spiritTarget >= 0 && spiritDir != 0) {
                // повернуться к хлопушке и дунуть
                p.dir = spiritDir;
                p.wantAct = true;
                spiritTarget = -1;
                spiritThink = 0.3F;
            }
            return;
        }
        if (Math.abs(dx) > Math.abs(dz)) {
            p.dir = dx < 0 ? BoomGame.LEFT : BoomGame.RIGHT;
        } else {
            p.dir = dz < 0 ? BoomGame.DOWN : BoomGame.UP;
        }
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
                for (BoomGame.Enemy e : g.enemies) {
                    int ec = BoomGame.idx((int) e.x, (int) e.z);
                    if (ec == t) {
                        v += e.type == BoomGame.EN_BOSS ? 30 : 16;
                    } else if (e.dir != BoomGame.NONE && ec == BoomGame.idx(Math.max(0, Math.min(BoomGame.W - 1, tx - BoomGame.DX[e.dir])),
                            Math.max(0, Math.min(BoomGame.H - 1, tz - BoomGame.DZ[e.dir])))) {
                        // пылесос как раз въезжает в луч
                        v += 10;
                    }
                }
                for (int i = 0; i < 4; i++) {
                    BoomGame.Player o = g.players[i];
                    if (g.sameSide(me, i) && i != me && o.alive && BoomGame.idx((int) o.x, (int) o.z) == t) {
                        v -= level >= HARD ? 20 : 0;
                    } else if (!g.sameSide(me, i) && o.alive && o.invuln <= 0 && BoomGame.idx((int) o.x, (int) o.z) == t) {
                        v += level == EASY ? 3 : level == NORMAL ? 12 : 18;
                        if (g.crownHolder == i) {
                            v += 20;
                        }
                    }
                }
            }
        }
        // мастер и ловкий «подпирают»: соперник в двух шагах от хлопушки
        if (level >= NORMAL) {
            float d = enemyDistance(g, c);
            if (d < 2.2F) {
                v += level == MASTER ? 6 : level == HARD ? 4 : 2;
            }
        }
        return v;
    }
}
