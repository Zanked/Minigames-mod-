package com.example.miniconsole.movers;

import java.util.Random;

/**
 * Бот «Тайны особняка». Видит только то, что видно глазами: прямая видимость, угол обзора, дальность (в темноте —
 * пара метров), спрятавшихся не замечает. Невинные собирают монетки, держатся компаний, убегают от злодея и
 * подбирают выпавший водомёт; детектив копит подозрения (видел у тела, указали «Это он!») и стреляет только по
 * уверенности; злодей выбирает одиночек без свидетелей, кидает подушку издалека и уходит тайными ходами.
 */
final class MysteryBot {
    static final int EASY = 0;
    static final int NORMAL = 1;
    static final int HARD = 2;
    static final int MASTER = 3;

    private static final float[] THINK = {0.55F, 0.4F, 0.28F, 0.2F};
    private static final float[] REACT = {1.0F, 0.65F, 0.42F, 0.26F};
    private static final float[] AIM_ERR = {0.1F, 0.085F, 0.07F, 0.045F};
    private static final float[] SIGHT = {13, 17, 21, 25};
    private static final float[] FOV = {1.05F, 1.25F, 1.45F, 1.65F};
    private static final float[] TURN = {7.0F, 8.5F, 10.5F, 12.5F};
    /** Подозрение, после которого детектив решается стрелять. */
    /** Пауза злодея между нападениями (новички не устраивают резню). */
    private static final float[] KILL_GAP = {20, 11, 6, 2};
    private static final float[] GUN_RUMOR = {14, 11, 9, 7};
    private static final float[] LEAD = {0.45F, 0.6F, 0.75F, 0.95F};
    /** Шанс разглядеть замах подушкой. */
    private static final float[] NOTICE = {0.5F, 0.5F, 0.55F, 0.6F};
    private static final float[] SURE = {70, 85, 100, 110};

    private static final int M_COIN = 0;
    private static final int M_ROAM = 1;
    private static final int M_FLEE = 2;
    private static final int M_GUN = 3;
    private static final int M_HUNT = 4;
    private static final int M_ESCAPE = 5;
    private static final int M_PILLOW = 6;
    private static final int M_SHOOT = 7;
    private static final int M_FOLLOW = 8;
    private static final int M_CAMP = 9;
    private static final int M_IDLE = 10;

    final int me;
    final int level;
    private final Random rnd;
    private int mode = M_COIN;
    private int[] path;
    private int pathI;
    private int pathGoal = -1;
    private float thinkT;
    private float stuckT;
    private float lastX;
    private float lastZ;
    private float modeT;
    private int target = -1;
    private float reactT;
    private float aimNoise;
    private float noiseT;
    private int seenKnock;
    private float strafeT;
    private float strafeDir = 1;
    private float emoteCd = 3;
    private float escapeT;
    private float actCd;
    private float swingSeen = -1;
    private int curWit;
    private boolean witArmed;
    private int witNear = -1;
    private float rageT;
    private boolean easyBold;
    private boolean camp;
    private float sinceAttack = 99;
    private float dodgeT;
    private float gunSince = -1;
    private int pillowSeen = -1;
    private float campT;
    final float[] suspicion = new float[MysteryGame.MAX];
    final boolean[] knownKiller = new boolean[MysteryGame.MAX];
    private final float[] lastSeenX = new float[MysteryGame.MAX];
    private final float[] lastSeenZ = new float[MysteryGame.MAX];
    private final int[] lastSeenL = new int[MysteryGame.MAX];
    private final float[] lastSeenT = new float[MysteryGame.MAX];
    private final boolean[] visible = new boolean[MysteryGame.MAX];
    private float clock;
    private boolean[] coinCell;
    private int roamCell = -1;

    MysteryBot(int me, int level, long seed) {
        this.me = me;
        this.level = Math.max(EASY, Math.min(MASTER, level));
        this.rnd = new Random(seed * 31 + me);
        this.side = (rnd.nextFloat() - 0.5F) * 0.5F;
        thinkT = rnd.nextFloat() * 0.3F;
        reset();
    }

    /** Новый раунд: всё забыть. */
    void reset() {
        java.util.Arrays.fill(suspicion, 0);
        java.util.Arrays.fill(knownKiller, false);
        java.util.Arrays.fill(lastSeenT, -99);
        path = null;
        mode = M_COIN;
        target = -1;
        seenKnock = 0;
        escapeT = 0;
        emoteCd = 1 + rnd.nextFloat() * 3;
        camp = rnd.nextFloat() < (level >= HARD ? 0.75F : 0.45F);
        campT = 0;
        greed = 0.35F + rnd.nextFloat() * 0.65F;
        wander = rnd.nextFloat();
        shy = rnd.nextFloat();
        activity = A_NONE;
        idleT = 0;
        buddy = -1;
        java.util.Arrays.fill(roomVisits, 0);
    }

    void tick(MysteryGame g, float dt) {
        MysteryGame.Player p = g.players[me];
        clock += dt;
        p.inF = 0;
        p.inS = 0;
        p.inSneak = false;
        p.inUp = false;
        p.inDown = false;
        if (!p.here) {
            return;
        }
        if (p.spirit) {
            spirit(g, p, dt);
            return;
        }
        if (!p.alive || g.phase == MysteryGame.END) {
            if (g.phase == MysteryGame.END && p.alive && g.won(me) && emoteCd <= 0) {
                p.wantEmote = 1;
                emoteCd = 5;
            }
            emoteCd -= dt;
            return;
        }
        actCd -= dt;
        rageT -= dt;
        sinceAttack += dt;
        dodgeT -= dt;
        emoteCd -= dt;
        noiseT -= dt;
        if (noiseT <= 0) {
            noiseT = 0.5F;
            float moving = target >= 0 && g.players[target].moving ? 1.4F : 1.0F;
            aimNoise = (rnd.nextFloat() - 0.5F) * 2 * AIM_ERR[level] * moving;
        }
        thinkT -= dt;
        if (thinkT <= 0) {
            thinkT = THINK[level] * (0.8F + rnd.nextFloat() * 0.4F);
            perceive(g, p);
            if (g.phase == MysteryGame.PLAY) {
                decide(g, p);
            } else {
                mode = M_ROAM;
                if (path == null) {
                    roam(g, p);
                }
                if (emoteCd <= 0 && rnd.nextFloat() < 0.25F) {
                    p.wantEmote = rnd.nextInt(2);
                    emoteCd = 4;
                }
            }
        }
        modeT += dt;
        steer(g, p, dt);
        combat(g, p, dt);
    }

    // ------------------------------------------------------------------ восприятие
    private boolean sees(MysteryGame g, MysteryGame.Player p, int j) {
        MysteryGame.Player q = g.players[j];
        if (!q.here || !q.alive || j == me) {
            return false;
        }
        float dx = q.b.x - p.b.x;
        float dz = q.b.z - p.b.z;
        float dy = q.b.y - p.b.y;
        float d = (float) Math.sqrt(dx * dx + dz * dz + dy * dy);
        float range = g.blackoutT > 0 ? 3.0F : SIGHT[level];
        if (d > range) {
            return false;
        }
        if (q.hidden && d > 1.3F) {
            return false;
        }
        if (d > 2.5F) {
            float a = (float) Math.atan2(dx, dz) - p.yaw;
            a = (float) Math.atan2(Math.sin(a), Math.cos(a));
            if (Math.abs(a) > FOV[level]) {
                return false;
            }
        }
        return g.clear(p.b.x, p.eyeY(), p.b.z, q.b.x, q.b.y + 0.55F, q.b.z);
    }

    private void perceive(MysteryGame g, MysteryGame.Player p) {
        for (int j = 0; j < MysteryGame.MAX; j++) {
            visible[j] = sees(g, p, j);
            if (visible[j]) {
                MysteryGame.Player q = g.players[j];
                lastSeenX[j] = q.b.x;
                lastSeenZ[j] = q.b.z;
                lastSeenL[j] = q.b.lvl;
                lastSeenT[j] = clock;
                // подушка в лапах на замахе — это злодей
                // заметить замах можно не всегда: темно, быстро, далеко
                if (q.swingT > 0.15F && q.role == MysteryGame.KILLER && swingSeen != q.atkCd
                        && Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) < SIGHT[level] * 0.5F) {
                    swingSeen = q.atkCd;
                    if (rnd.nextFloat() < NOTICE[level] * (inFeathers(g, q) ? 0.2F : 1.0F)) {
                        learn(g, p, j);
                    } else {
                        suspicion[j] += 30;
                    }
                }
                // водомёт в лапах — детектив или храбрец
                if (q.gun && suspicion[j] > 0) {
                    suspicion[j] = Math.max(0, suspicion[j] - 5);
                }
            }
        }
        // летящая подушка: кто её бросил, тот и злодей
        if (g.pillowState == 1 && g.killer >= 0 && g.killer != me && visible[g.killer]
                && Math.hypot(g.players[g.killer].b.x - p.b.x, g.players[g.killer].b.z - p.b.z) < 12
                && g.clear(p.b.x, p.eyeY(), p.b.z, g.px, g.py, g.pz) && pillowSeen != g.pillowT0) {
            pillowSeen = g.pillowT0;
            if (rnd.nextFloat() < NOTICE[level] * 1.2F) {
                learn(g, p, g.killer);
            } else {
                suspicion[g.killer] += 35;
            }
        }
        // выбивания рядом: свидетель видел нападавшего
        for (MysteryGame.Knock k : g.knocks) {
            if (k.id <= seenKnock) {
                continue;
            }
            seenKnock = k.id;
            if (k.by == me) {
                continue;
            }
            float d = (float) Math.hypot(k.x - p.b.x, k.z - p.b.z);
            // облако перьев прячет того, кто махнул подушкой вплотную
            boolean saw = visible[k.by] && (!inFeathers(g, g.players[k.by]) || rnd.nextFloat() < 0.35F);
            if (saw && d < SIGHT[level]) {
                learn(g, p, k.by);
            } else if (d < 6 && k.lvl == p.b.lvl) {
                // слышал шлепок: подозрительны те, кто сейчас рядом с местом (один — сильнее)
                int near = 0;
                for (int j = 0; j < MysteryGame.MAX; j++) {
                    if (visible[j] && j != k.victim && Math.hypot(g.players[j].b.x - k.x, g.players[j].b.z - k.z) < 4) {
                        near++;
                    }
                }
                for (int j = 0; j < MysteryGame.MAX; j++) {
                    if (visible[j] && j != k.victim && Math.hypot(g.players[j].b.x - k.x, g.players[j].b.z - k.z) < 4) {
                        suspicion[j] += near == 1 ? 30 : 12;
                    }
                }
            }
        }
        // «Это он!» от других
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || q.emote != 3 || q.pointAt < 0 || q.pointAt == me) {
                continue;
            }
            if (suspicion[j] < 50 && !knownKiller[j] && q.emoteT > 2.3F) {
                suspicion[q.pointAt] += q.alive ? 22 : 45;
            }
        }
        // свежее тело: кто стоит рядом — подозрителен
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player body = g.players[j];
            if (!body.here || body.alive || body.spirit || body.knockT > 1.5F) {
                continue;
            }
            for (int k = 0; k < MysteryGame.MAX; k++) {
                if (visible[k] && k != j && Math.hypot(g.players[k].b.x - body.dx, g.players[k].b.z - body.dz) < 3.5F) {
                    suspicion[k] += 4;
                }
            }
        }
        for (int j = 0; j < MysteryGame.MAX; j++) {
            suspicion[j] = Math.max(0, suspicion[j] - 0.6F);
        }
    }

    private void learn(MysteryGame g, MysteryGame.Player p, int j) {
        if (j == me || knownKiller[j]) {
            return;
        }
        knownKiller[j] = true;
        suspicion[j] = 999;
        reactT = REACT[level] * (0.7F + rnd.nextFloat() * 0.6F);
        if (emoteCd <= 0 && visible[j]) {
            // крикнуть «Это он!» — если смотрит в его сторону, игра сама поймёт на кого
            faceNow(p, g.players[j]);
            p.wantEmote = 3;
            emoteCd = 6;
        }
    }

    /** Стоит в свежем облаке перьев. */
    private static boolean inFeathers(MysteryGame g, MysteryGame.Player q) {
        for (MysteryGame.Fx f : g.fx) {
            if (f.type == MysteryGame.X_FEATHERS && f.t < 1.6F && Math.hypot(f.x - q.b.x, f.z - q.b.z) < 2.6F) {
                return true;
            }
        }
        return false;
    }

    private int knownThreat(MysteryGame g) {
        for (int j = 0; j < MysteryGame.MAX; j++) {
            if (knownKiller[j] && g.players[j].alive) {
                return j;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ решения
    private void decide(MysteryGame g, MysteryGame.Player p) {
        if (p.role == MysteryGame.KILLER) {
            killer(g, p);
            return;
        }
        int threat = knownThreat(g);
        if (threat >= 0) {
            MysteryGame.Player k = g.players[threat];
            boolean recent = clock - lastSeenT[threat] < 6;
            float d = (float) Math.hypot(lastSeenX[threat] - p.b.x, lastSeenZ[threat] - p.b.z);
            if (p.armed()) {
                if (visible[threat]) {
                    mode = M_SHOOT;
                    target = threat;
                    path = null;
                    return;
                }
                if (recent && level >= NORMAL) {
                    // идти к месту, где видели злодея
                    mode = M_FOLLOW;
                    int goal = MysteryMap.idx(lastSeenL[threat], (int) lastSeenX[threat], (int) lastSeenZ[threat]);
                    go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == lastSeenL[threat]
                            && Math.hypot(MysteryMap.xOf(c) + 0.5F - lastSeenX[threat], MysteryMap.zOf(c) + 0.5F - lastSeenZ[threat]) < 2.0F, goal);
                    return;
                }
            } else if (recent && d < 15 && k.b.lvl == p.b.lvl || visible[threat] && d < 18) {
                flee(g, p, k.b.x, k.b.z);
                return;
            }
        }
        // детектив/вооружённый: стрелять по сильному подозрению
        if (p.armed()) {
            int best = -1;
            float bs = SURE[level];
            for (int j = 0; j < MysteryGame.MAX; j++) {
                if (visible[j] && suspicion[j] >= bs) {
                    bs = suspicion[j];
                    best = j;
                }
            }
            if (best >= 0) {
                if (target != best) {
                    reactT = REACT[level];
                }
                mode = M_SHOOT;
                target = best;
                path = null;
                return;
            }
        }
        if (mode == M_SHOOT) {
            mode = M_COIN;
            path = null;
        }
        // выпавший водомёт: видел сам или прошло время (слух разносится)
        if (!g.gunDropped) {
            gunSince = -1;
        } else if (gunSince < 0) {
            gunSince = clock;
        }
        boolean gunKnown = g.gunDropped && (clock - gunSince > GUN_RUMOR[level]
                || Math.hypot(g.gx - p.b.x, g.gz - p.b.z) < SIGHT[level] && g.clear(p.b.x, p.eyeY(), p.b.z, g.gx, g.gy + 0.3F, g.gz));
        if (gunKnown && !p.armed()) {
            mode = M_GUN;
            int goal = MysteryMap.idx(g.gl, (int) Math.floor(g.gx), (int) Math.floor(g.gz));
            go(g, p, c -> c == goal, goal);
            return;
        }
        // детектив гуляет рядом с остальными
        if (p.gun && level >= HARD && rnd.nextFloat() < 0.35F) {
            int friend = nearestOther(g, p);
            if (friend >= 0 && Math.hypot(g.players[friend].b.x - p.b.x, g.players[friend].b.z - p.b.z) > 5) {
                mode = M_FOLLOW;
                MysteryGame.Player f = g.players[friend];
                int goal = MysteryMap.idx(f.b.lvl, (int) f.b.x, (int) f.b.z);
                go(g, p, c -> c == goal, goal);
                return;
            }
        }
        coinsOrRoam(g, p);
        if (emoteCd <= 0 && rnd.nextFloat() < 0.04F) {
            p.wantEmote = rnd.nextInt(3);
            emoteCd = 8;
        }
    }

    private int nearestOther(MysteryGame g, MysteryGame.Player p) {
        int best = -1;
        float bd = 99;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || !q.alive || knownKiller[j] || suspicion[j] > 40) {
                continue;
            }
            float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) + Math.abs(q.b.lvl - p.b.lvl) * 10;
            if (d < bd) {
                bd = d;
                best = j;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ мирные занятия: у каждого бота свой характер
    private static final int A_NONE = 0;
    private static final int A_COIN = 1;
    private static final int A_EXPLORE = 2;
    private static final int A_HIDE = 3;
    private static final int A_BUDDY = 4;
    private int activity;
    /** Пауза на месте (оглядеться, эмоция, посидеть в укрытии). */
    private float idleT;
    private boolean idleSneak;
    private float lookYaw;
    private float greed;
    private float wander;
    private float shy;
    private int buddy = -1;
    private float buddyT;
    private final int[] roomVisits = new int[64];
    private static int[] hideCells;

    private void coinsOrRoam(MysteryGame g, MysteryGame.Player p) {
        if (idleT > 0) {
            mode = M_IDLE;
            path = null;
            return;
        }
        boolean walking = path != null && pathI < path.length;
        if (walking && activity == A_COIN && coinStillThere(g)) {
            return;
        }
        if (walking && (activity == A_EXPLORE || activity == A_HIDE)) {
            return;
        }
        if (activity == A_BUDDY && buddy >= 0 && buddyT > 0 && g.players[buddy].alive) {
            buddyT -= THINK[level];
            MysteryGame.Player f = g.players[buddy];
            float d = (float) Math.hypot(f.b.x - p.b.x, f.b.z - p.b.z) + (f.b.lvl != p.b.lvl ? 10 : 0);
            if (d > 2.5F) {
                mode = M_FOLLOW;
                int goal = MysteryMap.idx(f.b.lvl, (int) Math.floor(f.b.x), (int) Math.floor(f.b.z));
                if (!walking || pathGoal != goal) {
                    go(g, p, c -> MysteryMap.lvlOf(c) == f.b.lvl && Math.abs(MysteryMap.xOf(c) - (int) f.b.x) + Math.abs(MysteryMap.zOf(c) - (int) f.b.z) <= 1, goal);
                }
            } else {
                path = null;
                mode = M_IDLE;
                lookYaw = (float) Math.atan2(f.b.x - p.b.x, f.b.z - p.b.z);
            }
            return;
        }
        // дошёл: в укрытии посидеть, иначе иногда остановиться оглядеться
        if (activity == A_HIDE && !walking) {
            activity = A_NONE;
            idleT = 5 + rnd.nextFloat() * 8;
            idleSneak = true;
            lookYaw = rnd.nextFloat() * 6.28F;
            return;
        }
        if (activity != A_NONE && !walking && rnd.nextFloat() < 0.4F) {
            activity = A_NONE;
            idleT = 0.6F + rnd.nextFloat() * 2.2F;
            idleSneak = false;
            lookYaw = p.yaw + (rnd.nextFloat() - 0.5F) * 3;
            if (emoteCd <= 0 && rnd.nextFloat() < 0.15F) {
                p.wantEmote = rnd.nextInt(3);
                emoteCd = 10;
            }
            return;
        }
        // выбрать новое занятие по характеру
        boolean anyCoin = false;
        for (int c : g.coins) {
            anyCoin |= c >= 0;
        }
        float scared = suspicion() > 30 || g.hunt ? 1 : Math.min(1, g.knocks.size() * 0.35F);
        float wCoin = anyCoin ? greed * 2.2F : 0;
        float wExplore = 0.35F + wander;
        float wHide = p.role == MysteryGame.KILLER ? 0.05F : shy * 0.45F + scared * 0.8F;
        float wBuddy = p.role == MysteryGame.KILLER ? 0.15F : 0.25F + scared * 1.4F;
        float pick = rnd.nextFloat() * (wCoin + wExplore + wHide + wBuddy);
        if ((pick -= wCoin) < 0) {
            activity = A_COIN;
            pickCoin(g, p);
            if (path != null) {
                return;
            }
        } else if ((pick -= wExplore) < 0) {
            activity = A_EXPLORE;
            explore(g, p);
            return;
        } else if ((pick -= wHide) < 0) {
            activity = A_HIDE;
            hide(g, p);
            if (path != null) {
                return;
            }
        } else {
            int f = nearestOther(g, p);
            if (f >= 0) {
                activity = A_BUDDY;
                buddy = f;
                buddyT = 6 + rnd.nextFloat() * 10;
                return;
            }
        }
        activity = A_EXPLORE;
        explore(g, p);
    }

    private float suspicion() {
        float m = 0;
        for (float v : suspicion) {
            m = Math.max(m, v);
        }
        return m;
    }

    private boolean coinStillThere(MysteryGame g) {
        for (int c : g.coins) {
            if (c == pathGoal) {
                return true;
            }
        }
        return false;
    }

    /** Монетка: не обязательно ближайшая — одна из трёх ближних (иначе все боты бегут одной дорогой). */
    private void pickCoin(MysteryGame g, MysteryGame.Player p) {
        int[] best = {-1, -1, -1};
        float[] bd = {1e9F, 1e9F, 1e9F};
        for (int c : g.coins) {
            if (c < 0) {
                continue;
            }
            float d = (float) Math.hypot(MysteryMap.xOf(c) + 0.5F - p.b.x, MysteryMap.zOf(c) + 0.5F - p.b.z)
                    + Math.abs(MysteryMap.lvlOf(c) - p.b.lvl) * 9 + rnd.nextFloat() * 3;
            for (int k = 0; k < 3; k++) {
                if (d < bd[k]) {
                    for (int m = 2; m > k; m--) {
                        bd[m] = bd[m - 1];
                        best[m] = best[m - 1];
                    }
                    bd[k] = d;
                    best[k] = c;
                    break;
                }
            }
        }
        int n = best[2] >= 0 ? 3 : best[1] >= 0 ? 2 : best[0] >= 0 ? 1 : 0;
        if (n == 0) {
            path = null;
            return;
        }
        int goal = best[rnd.nextFloat() < 0.55F ? 0 : rnd.nextInt(n)];
        mode = M_COIN;
        go(g, p, c -> c == goal, goal);
    }

    /** Прогулка в комнату, где бот давно не был (на любом этаже). */
    private void explore(MysteryGame g, MysteryGame.Player p) {
        mode = M_ROAM;
        MysteryMap map = g.map;
        int here = map.roomAt(p.b.lvl, p.b.x, p.b.z);
        int bestRoom = -1;
        float bs = -1e9F;
        for (int r = 0; r < map.rooms.size() && r < roomVisits.length; r++) {
            if (r == here) {
                continue;
            }
            MysteryMap.Room room = map.rooms.get(r);
            float d = (float) Math.hypot((room.x0 + room.x1) / 2.0F - p.b.x, (room.z0 + room.z1) / 2.0F - p.b.z) + Math.abs(room.lvl - p.b.lvl) * 8;
            float score = -roomVisits[r] * 6 - d * 0.25F + rnd.nextFloat() * 10;
            if (score > bs) {
                bs = score;
                bestRoom = r;
            }
        }
        int goal = -1;
        if (bestRoom >= 0) {
            roomVisits[bestRoom]++;
            MysteryMap.Room room = map.rooms.get(bestRoom);
            for (int k = 0; k < 20 && goal < 0; k++) {
                int x = room.x0 + rnd.nextInt(room.x1 - room.x0 + 1);
                int z = room.z0 + rnd.nextInt(room.z1 - room.z0 + 1);
                if (map.walkable(room.lvl, x, z) && map.kind[MysteryMap.idx(room.lvl, x, z)] != MysteryMap.STAIR) {
                    goal = MysteryMap.idx(room.lvl, x, z);
                }
            }
        }
        if (goal < 0) {
            int[] cells = map.coinCells;
            goal = cells[rnd.nextInt(cells.length)];
        }
        int target = goal;
        roamCell = goal;
        go(g, p, c -> c == target, target);
    }

    /** Спрятаться в шторах, кустах или шариках неподалёку. */
    private void hide(MysteryGame g, MysteryGame.Player p) {
        if (hideCells == null) {
            java.util.List<Integer> list = new java.util.ArrayList<>();
            for (int c = 0; c < g.map.hide.length; c++) {
                if (g.map.hide[c] && g.map.walkable(MysteryMap.lvlOf(c), MysteryMap.xOf(c), MysteryMap.zOf(c))) {
                    list.add(c);
                }
            }
            hideCells = list.stream().mapToInt(Integer::intValue).toArray();
        }
        int best = -1;
        float bd = 1e9F;
        for (int c : hideCells) {
            float d = (float) Math.hypot(MysteryMap.xOf(c) - p.b.x, MysteryMap.zOf(c) - p.b.z) + Math.abs(MysteryMap.lvlOf(c) - p.b.lvl) * 10
                    + rnd.nextFloat() * 6;
            boolean taken = false;
            for (MysteryGame.Player q : g.players) {
                taken |= q != p && q.here && q.alive && q.b.lvl == MysteryMap.lvlOf(c)
                        && (int) Math.floor(q.b.x) == MysteryMap.xOf(c) && (int) Math.floor(q.b.z) == MysteryMap.zOf(c);
            }
            if (!taken && d < bd) {
                bd = d;
                best = c;
            }
        }
        if (best < 0 || bd > 30) {
            path = null;
            return;
        }
        mode = M_ROAM;
        int goal = best;
        go(g, p, c -> c == goal, goal);
    }

    private void roam(MysteryGame g, MysteryGame.Player p) {
        activity = A_EXPLORE;
        explore(g, p);
    }

    private void flee(MysteryGame g, MysteryGame.Player p, float kx, float kz) {
        if (mode == M_FLEE && path != null && pathI < path.length && modeT < 3) {
            return;
        }
        mode = M_FLEE;
        modeT = 0;
        int[] cells = g.map.coinCells;
        int best = -1;
        float bs = -99;
        float ax = p.b.x - kx;
        float az = p.b.z - kz;
        float al = Math.max(0.01F, (float) Math.hypot(ax, az));
        for (int k = 0; k < 40; k++) {
            int c = cells[rnd.nextInt(cells.length)];
            float cx = MysteryMap.xOf(c) + 0.5F - p.b.x;
            float cz = MysteryMap.zOf(c) + 0.5F - p.b.z;
            float cl = (float) Math.hypot(cx, cz);
            if (cl < 4 || cl > 22) {
                continue;
            }
            float away = (cx * ax + cz * az) / (cl * al);
            float dk = (float) Math.hypot(MysteryMap.xOf(c) + 0.5F - kx, MysteryMap.zOf(c) + 0.5F - kz);
            float score = away * 8 + dk * 0.6F - cl * 0.15F + (MysteryMap.lvlOf(c) != p.b.lvl ? 3 : 0);
            if (score > bs) {
                bs = score;
                best = c;
            }
        }
        if (best >= 0) {
            int goal = best;
            go(g, p, c -> c == goal, goal);
        }
    }

    private void killer(MysteryGame g, MysteryGame.Player p) {
        // подушку — забрать
        if (!p.pillow && g.pillowState == 2) {
            mode = M_PILLOW;
            int goal = MysteryMap.idx(g.pillowLvl, (int) Math.floor(g.px), (int) Math.floor(g.pz));
            go(g, p, c -> c == goal, goal);
            return;
        }
        if (escapeT > 0) {
            escapeT -= THINK[level];
            if (path != null && pathI < path.length) {
                return;
            }
        }
        // первые секунды — притворяться: монетки
        float calm = level >= HARD ? 10 : level == NORMAL ? 16 : 30;
        if ((g.time < calm || sinceAttack < KILL_GAP[level] && escapeT <= 0) && !g.hunt) {
            coinsOrRoam(g, p);
            return;
        }
        // водомёт выпал: засада у водомёта (кто придёт — тот и цель)
        if (g.gunDropped && level >= NORMAL && camp && campT < 22) {
            int near = -1;
            float nd = 7;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (j != me && q.here && q.alive && q.b.lvl == g.gl) {
                    float d = (float) Math.hypot(q.b.x - g.gx, q.b.z - g.gz);
                    if (d < nd) {
                        nd = d;
                        near = j;
                    }
                }
            }
            if (near < 0) {
                mode = M_CAMP;
                campT += THINK[level];
                float gd = (float) Math.hypot(g.gx - p.b.x, g.gz - p.b.z);
                if (gd > 3.5F || p.b.lvl != g.gl) {
                    int goal = MysteryMap.idx(g.gl, (int) Math.floor(g.gx), (int) Math.floor(g.gz));
                    go(g, p, c -> MysteryMap.lvlOf(c) == g.gl && Math.hypot(MysteryMap.xOf(c) + 0.5F - g.gx, MysteryMap.zOf(c) + 0.5F - g.gz) < 3.0F, goal);
                } else {
                    path = null;
                }
                return;
            }
            rageT = Math.max(rageT, 1.0F);
            target = near;
        }
        // кто опасен: вооружённый рядом; если целится прямо в меня — уворачиваться
        int danger = -1;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            float dq = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z);
            if (visible[j] && q.armed() && dq < 16) {
                if (dq < 12) {
                    danger = j;
                }
                float a = (float) Math.atan2(p.b.x - q.b.x, p.b.z - q.b.z) - q.yaw;
                if (Math.abs(Math.atan2(Math.sin(a), Math.cos(a))) < 0.35F && level >= NORMAL) {
                    dodgeT = 1.2F;
                    danger = j;
                }
            }
        }
        if (dodgeT > 0 && danger >= 0) {
            flee(g, p, g.players[danger].b.x, g.players[danger].b.z);
            return;
        }
        // выбрать жертву: одиночка без свидетелей, ближе — лучше
        int best = -1;
        float bs = 1e9F;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || !q.alive) {
                continue;
            }
            float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) + Math.abs(q.b.lvl - p.b.lvl) * 12;
            int w = seenBy(g, j);
            float score = d + w * (g.hunt ? 4 : 10) + (witArmed ? 12 : 0) + (q.armed() ? (w == 0 && level >= HARD ? -8 : 4) : 0) + (q.hidden ? 5 : 0);
            if (j == target) {
                score -= 4;
            }
            if (score < bs) {
                bs = score;
                best = j;
            }
        }
        if (best < 0) {
            coinsOrRoam(g, p);
            return;
        }
        if (danger >= 0 && sinceAttack < 8 && level >= NORMAL && danger != best) {
            // после нападения вооружённый рядом — уйти из виду, петляя
            dodgeT = 1.5F;
            flee(g, p, g.players[danger].b.x, g.players[danger].b.z);
            return;
        }
        if (danger >= 0 && danger != best && level >= NORMAL && !g.hunt) {
            // на виду у вооружённого — отойти и прикинуться
            flee(g, p, g.players[danger].b.x, g.players[danger].b.z);
            return;
        }
        if (rageT > 0 && target >= 0 && g.players[target].alive) {
            best = target;
        }
        target = best;
        mode = M_HUNT;
        MysteryGame.Player q = g.players[best];
        curWit = witnesses(g, best, q.b.x, q.b.z, q.b.lvl);
        easyBold = rnd.nextFloat() < 0.3F;
        int goal = MysteryMap.idx(q.b.lvl, (int) Math.floor(q.b.x), (int) Math.floor(q.b.z));
        if (path == null || pathI >= path.length || pathGoal != goal) {
            go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == q.b.lvl
                    && Math.abs(MysteryMap.xOf(c) - (int) q.b.x) + Math.abs(MysteryMap.zOf(c) - (int) q.b.z) <= 1, goal);
        }
    }

    /** Сколько живых (кроме жертвы и меня) могут увидеть меня у точки (x, z) — например, замах подушкой. */
    private int witnesses(MysteryGame g, int victim, float x, float z, int lvl) {
        MysteryGame.Player me0 = g.players[me];
        int n = 0;
        witArmed = false;
        witNear = -1;
        float nd = 99;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || j == victim || !q.here || !q.alive) {
                continue;
            }
            float d = (float) Math.hypot(q.b.x - x, q.b.z - z);
            if (d > (g.blackoutT > 0 ? 3 : 24) || Math.abs(q.b.y - me0.b.y) > 2.5F) {
                continue;
            }
            if (g.clear(q.b.x, q.eyeY(), q.b.z, me0.b.x, me0.b.y + 0.6F, me0.b.z) || g.clear(q.b.x, q.eyeY(), q.b.z, x, g.players[victim].b.y + 0.6F, z)) {
                n++;
                witArmed |= q.armed();
                if (d < nd) {
                    nd = d;
                    witNear = j;
                }
            }
        }
        return n;
    }

    /** Сколько живых видят жертву (для выбора цели; дешевле, чем полный подсчёт свидетелей). */
    private int seenBy(MysteryGame g, int victim) {
        MysteryGame.Player v = g.players[victim];
        int n = 0;
        witArmed = false;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || j == victim || !q.here || !q.alive || q.b.lvl != v.b.lvl) {
                continue;
            }
            if (Math.hypot(q.b.x - v.b.x, q.b.z - v.b.z) < (g.blackoutT > 0 ? 3 : 20) && g.map.line(v.b.lvl, q.b.x, q.b.z, v.b.x, v.b.z, true)) {
                n++;
                witArmed |= q.armed();
            }
        }
        return n;
    }

    /** Никого из своих на линии огня. */
    private boolean lineFree(MysteryGame g, MysteryGame.Player p, int target) {
        MysteryGame.Player t = g.players[target];
        float ax = p.b.x;
        float az = p.b.z;
        float bx = t.b.x - ax;
        float bz = t.b.z - az;
        float l2 = bx * bx + bz * bz;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || j == target || !q.here || !q.alive) {
                continue;
            }
            float u = ((q.b.x - ax) * bx + (q.b.z - az) * bz) / Math.max(1.0E-4F, l2);
            if (u < 0 || u > 1.05F) {
                continue;
            }
            float cx = ax + bx * u - q.b.x;
            float cz = az + bz * u - q.b.z;
            if (cx * cx + cz * cz < 0.7F * 0.7F) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ движение
    private void go(MysteryGame g, MysteryGame.Player p, java.util.function.IntPredicate goal, int goalId) {
        int start = startCell(g, p);
        if (start < 0) {
            path = null;
            return;
        }
        path = g.map.path(start, goal, true);
        pathI = 0;
        pathGoal = path != null && path.length > 0 ? path[path.length - 1] : goalId;
    }

    private int startCell(MysteryGame g, MysteryGame.Player p) {
        int x = (int) Math.floor(p.b.x);
        int z = (int) Math.floor(p.b.z);
        if (g.map.walkable(p.b.lvl, x, z)) {
            return MysteryMap.idx(p.b.lvl, x, z);
        }
        float bd = 9;
        int best = -1;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (g.map.walkable(p.b.lvl, x + dx, z + dz)) {
                    float d = (float) Math.hypot(x + dx + 0.5F - p.b.x, z + dz + 0.5F - p.b.z);
                    if (d < bd) {
                        bd = d;
                        best = MysteryMap.idx(p.b.lvl, x + dx, z + dz);
                    }
                }
            }
        }
        return best;
    }

    private void steer(MysteryGame g, MysteryGame.Player p, float dt) {
        if (mode == M_SHOOT && target >= 0) {
            // стоять и целиться, чуть смещаясь вбок
            strafeT -= dt;
            if (strafeT <= 0) {
                strafeT = 0.6F + rnd.nextFloat();
                strafeDir = rnd.nextBoolean() ? 1 : -1;
            }
            p.inS = level >= HARD ? strafeDir * 0.6F : 0;
            return;
        }
        if (mode == M_IDLE) {
            // стоит: оглядывается, в укрытии — крадётся на месте
            idleT -= dt;
            if (rnd.nextFloat() < dt * 0.7F) {
                lookYaw = p.yaw + (rnd.nextFloat() - 0.5F) * 2.5F;
            }
            turn(p, lookYaw, dt * 0.35F);
            p.pitch *= 0.95F;
            p.inSneak = idleSneak;
            if (idleT <= 0) {
                mode = M_ROAM;
                thinkT = 0;
            }
            return;
        }
        if (path == null || pathI >= path.length) {
            path = null;
            return;
        }
        // срезать углы: если до дальней точки пути идти по прямой свободно — идти прямо к ней
        smoothT -= dt;
        if (smoothT <= 0) {
            smoothT = 0.2F;
            for (int j = Math.min(path.length - 1, pathI + 5); j > pathI; j--) {
                if (straight(g, p, j)) {
                    pathI = j;
                    break;
                }
            }
        }
        int c = path[pathI];
        float tx = MysteryMap.xOf(c) + 0.5F;
        float tz = MysteryMap.zOf(c) + 0.5F;
        int tl = MysteryMap.lvlOf(c);
        // свой «ряд»: на открытом месте каждый бот идёт чуть в стороне от центра клеток
        if (tl == p.b.lvl && g.map.kind[c] != MysteryMap.STAIR && open3(g.map, c)) {
            float hx = tx - p.b.x;
            float hz = tz - p.b.z;
            float hl = (float) Math.hypot(hx, hz);
            if (hl > 0.6F) {
                tx += hz / hl * side;
                tz -= hx / hl * side;
            }
        }
        float dx = tx - p.b.x;
        float dz = tz - p.b.z;
        float d = (float) Math.hypot(dx, dz);
        boolean jump = pathI > 0 && farStep(path[pathI - 1], c) && d > 1.6F;
        if (jump) {
            // следующая клетка — за тайным ходом: шагнуть в него (E)
            if (actCd <= 0) {
                p.wantAct = true;
                actCd = 0.4F;
            }
            // если ход не сработал — дорогу заново
            if (d > 6 && modeT > 1.5F) {
                stuckT += dt;
            }
        }
        boolean stairy = tl != p.b.lvl || g.map.kind[c] == MysteryMap.STAIR;
        boolean beforeJump = pathI + 1 < path.length && farStep(path[pathI], path[pathI + 1]);
        if (d < (stairy || beforeJump ? 0.3F : 0.5F) && !jump) {
            pathI++;
            stuckT = 0;
            return;
        }
        float aim = (float) Math.atan2(dx, dz);
        if (!(target >= 0 && mode == M_HUNT && visible[target] && dist(p, g.players[target]) < 4)) {
            turn(p, aim, dt);
            p.pitch *= 0.9F;
        }
        float off = Math.abs((float) Math.atan2(Math.sin(aim - p.yaw), Math.cos(aim - p.yaw)));
        p.inF = jump ? 0.2F : off > 1.2F ? 0.15F : off > 0.45F ? 0.4F : 1.0F;
        if (dodgeT > 0 && !jump) {
            p.inS = (float) Math.sin(clock * 7 + me) * 0.8F;
        }
        if (jump) {
            p.yaw = aim;
        }
        if (mode == M_HUNT && target >= 0 && visible[target] && dist(p, g.players[target]) < 6 && level >= NORMAL && !g.hunt) {
            p.inSneak = rnd.nextFloat() < 0.02F || p.sneak && dist(p, g.players[target]) > 2.5F;
        }
        // застрял: новая дорога
        float moved = (float) Math.hypot(p.b.x - lastX, p.b.z - lastZ);
        lastX = p.b.x;
        lastZ = p.b.z;
        if (moved < dt * 0.4F && !jump) {
            stuckT += dt;
        }
        if (stuckT > 0.9F) {
            stuckT = 0;
            path = null;
            thinkT = 0;
            p.inS = rnd.nextBoolean() ? 1 : -1;
            if (rnd.nextFloat() < 0.3F) {
                p.inJump = true;
            }
        }
    }

    private float smoothT;
    private final float side;

    /** Все 8 соседей клетки проходимы (можно идти не по центру). */
    private static boolean open3(MysteryMap map, int c) {
        int l = MysteryMap.lvlOf(c);
        int x = MysteryMap.xOf(c);
        int z = MysteryMap.zOf(c);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (!map.walkable(l, x + dx, z + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Можно ли пройти по прямой от бота до точки пути j (тот же этаж, без лестниц и тайных ходов). */
    private boolean straight(MysteryGame g, MysteryGame.Player p, int j) {
        MysteryMap map = g.map;
        for (int k = Math.max(pathI, 1); k <= j; k++) {
            if (farStep(path[k - 1], path[k])) {
                return false;
            }
        }
        for (int k = pathI; k <= j; k++) {
            int c = path[k];
            if (MysteryMap.lvlOf(c) != p.b.lvl || map.kind[c] == MysteryMap.STAIR) {
                return false;
            }
        }
        float bx = MysteryMap.xOf(path[j]) + 0.5F;
        float bz = MysteryMap.zOf(path[j]) + 0.5F;
        float dx = bx - p.b.x;
        float dz = bz - p.b.z;
        float len = (float) Math.hypot(dx, dz);
        int n = Math.max(1, (int) Math.ceil(len / 0.2F));
        float r = 0.36F;
        for (int i = 0; i <= n; i++) {
            float x = p.b.x + dx * i / n;
            float z = p.b.z + dz * i / n;
            for (int q = 0; q < 4; q++) {
                int cx = (int) Math.floor(x + ((q & 1) == 0 ? -r : r));
                int cz = (int) Math.floor(z + ((q & 2) == 0 ? -r : r));
                if (!map.walkable(p.b.lvl, cx, cz) || map.kind[MysteryMap.idx(p.b.lvl, cx, cz)] == MysteryMap.STAIR) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Шаг пути через тайный ход (клетки не соседние). */
    private static boolean farStep(int a, int b) {
        return Math.abs(MysteryMap.xOf(a) - MysteryMap.xOf(b)) > 1 || Math.abs(MysteryMap.zOf(a) - MysteryMap.zOf(b)) > 1;
    }

    private static float dist(MysteryGame.Player a, MysteryGame.Player b) {
        return (float) Math.hypot(a.b.x - b.b.x, a.b.z - b.b.z) + (a.b.lvl != b.b.lvl ? 50 : 0);
    }

    private void turn(MysteryGame.Player p, float aim, float dt) {
        float da = (float) Math.atan2(Math.sin(aim - p.yaw), Math.cos(aim - p.yaw));
        float step = TURN[level] * dt;
        p.yaw += Math.max(-step, Math.min(step, da));
        p.yaw = (float) Math.atan2(Math.sin(p.yaw), Math.cos(p.yaw));
    }

    private void faceNow(MysteryGame.Player p, MysteryGame.Player q) {
        p.yaw = (float) Math.atan2(q.b.x - p.b.x, q.b.z - p.b.z);
    }

    // ------------------------------------------------------------------ бой
    private void combat(MysteryGame g, MysteryGame.Player p, float dt) {
        if (g.phase != MysteryGame.PLAY || target < 0) {
            return;
        }
        MysteryGame.Player q = g.players[target];
        if (!q.alive) {
            target = -1;
            if (mode == M_SHOOT) {
                mode = M_COIN;
            }
            return;
        }
        float dx = q.b.x - p.b.x;
        float dz = q.b.z - p.b.z;
        float d = (float) Math.hypot(dx, dz);
        if (p.role == MysteryGame.KILLER) {
            if (!visible[target] || mode != M_HUNT) {
                return;
            }
            int w = curWit;
            // чем дольше без добычи, тем смелее
            float patience = level >= HARD ? 20 : level == NORMAL ? 30 : 50;
            boolean bold = g.hunt || rageT > 0 || w == 0 || !witArmed && (w == 1 && sinceAttack > patience || w <= 2 && sinceAttack > patience * 2)
                    ;
            if (d < 3.5F) {
                turn(p, (float) Math.atan2(dx, dz), dt * 2);
                p.inF = d > 1.0F ? 1 : 0;
            }
            boolean ready = level >= HARD || rnd.nextFloat() < dt * (level == EASY ? 1.0F : 3.0F);
            if (p.pillow && d < MysteryGame.MELEE_RANGE - 0.15F && p.atkCd <= 0 && bold && ready && q.b.lvl == p.b.lvl) {
                p.wantAttack = true;
                sinceAttack = 0;
                if (w > 0 && witNear >= 0 && level >= NORMAL) {
                    // свидетель — следующий
                    rageT = 5;
                    target = witNear;
                    path = null;
                    thinkT = 0;
                } else {
                    escapeT = level >= NORMAL ? 3 + rnd.nextFloat() * 3 : 1;
                    escape(g, p);
                }
            } else if (p.pillow && p.throwCd <= 0 && d > 3.5F && d < (level >= HARD ? 15 : 10) && bold && level >= NORMAL && q.b.lvl == p.b.lvl) {
                // бросок с упреждением
                float lead = d / 15.0F;
                float ax = q.b.x + q.lastVx * lead * (level >= HARD ? 1 : 0.5F);
                float az = q.b.z + q.lastVz * lead * (level >= HARD ? 1 : 0.5F);
                float want = (float) Math.atan2(ax - p.b.x, az - p.b.z) + aimNoise;
                turn(p, want, dt * 2);
                float hd = (float) Math.hypot(ax - p.b.x, az - p.b.z);
                p.pitch = -(float) Math.atan2(q.b.y + 0.5F - p.eyeY() + hd * hd * 0.016F, hd);
                if (Math.abs(Math.atan2(Math.sin(want - p.yaw), Math.cos(want - p.yaw))) < 0.06F
                        && g.clear(p.b.x, p.eyeY(), p.b.z, q.b.x, q.b.y + 0.5F, q.b.z)) {
                    p.wantThrow = true;
                    sinceAttack = 0;
                }
            }
            return;
        }
        if (!p.armed() || mode != M_SHOOT) {
            return;
        }
        if (!visible[target]) {
            reactT = Math.max(reactT, REACT[level] * 0.5F);
            return;
        }
        // упреждение по скорости цели: мастер — почти точно, новичок — никак
        float lead = d / MysteryGame.SHOT_SPEED * LEAD[level];
        float ax = q.b.x + q.lastVx * lead;
        float az = q.b.z + q.lastVz * lead;
        float want = (float) Math.atan2(ax - p.b.x, az - p.b.z) + aimNoise;
        turn(p, want, dt * 1.5F);
        p.pitch = -(float) Math.atan2(q.b.y + q.jy + (q.sneak ? 0.4F : 0.55F) - p.eyeY() + d * d * 0.0013F, Math.max(0.1F, d)) + aimNoise * 0.5F;
        reactT -= dt;
        float err = Math.abs((float) Math.atan2(Math.sin(want - p.yaw), Math.cos(want - p.yaw)));
        if (reactT <= 0 && err < 0.05F + 0.25F / Math.max(1, d) && p.gunCd <= 0 && d < MysteryGame.GUN_RANGE * 0.7F && (level == EASY || lineFree(g, p, target))) {
            p.wantAttack = true;
            reactT = 0.2F;
        }
    }

    private void escape(MysteryGame g, MysteryGame.Player p) {
        int[] cells = g.map.coinCells;
        int best = -1;
        float bs = -99;
        for (int k = 0; k < 30; k++) {
            int c = cells[rnd.nextInt(cells.length)];
            float cx = MysteryMap.xOf(c) + 0.5F;
            float cz = MysteryMap.zOf(c) + 0.5F;
            float near = 99;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (j != me && q.here && q.alive) {
                    near = Math.min(near, (float) Math.hypot(q.b.x - cx, q.b.z - cz) + (q.b.lvl != MysteryMap.lvlOf(c) ? 8 : 0));
                }
            }
            float self = (float) Math.hypot(cx - p.b.x, cz - p.b.z);
            float score = near - self * 0.2F;
            if (self > 6 && score > bs) {
                bs = score;
                best = c;
            }
        }
        if (best >= 0) {
            int goal = best;
            mode = M_ESCAPE;
            go(g, p, c -> c == goal, goal);
        }
    }

    // ------------------------------------------------------------------ дух
    private void spirit(MysteryGame g, MysteryGame.Player p, float dt) {
        thinkT -= dt;
        if (thinkT <= 0) {
            thinkT = 1.5F + rnd.nextFloat();
            target = -1;
            for (int k = 0; k < 8; k++) {
                int j = rnd.nextInt(MysteryGame.MAX);
                if (j != me && g.players[j].here && g.players[j].alive) {
                    target = j;
                    break;
                }
            }
            if (rnd.nextFloat() < 0.2F) {
                p.wantAct = true;
            }
        }
        if (target < 0) {
            return;
        }
        MysteryGame.Player q = g.players[target];
        float dx = q.b.x - p.b.x;
        float dz = q.b.z - p.b.z;
        float d = (float) Math.hypot(dx, dz);
        turn(p, (float) Math.atan2(dx, dz), dt);
        p.inF = d > 3 ? 1 : 0;
        float wantY = q.b.y + 2.0F;
        p.inUp = p.spiritY < wantY - 0.3F;
        p.inDown = p.spiritY > wantY + 0.3F;
    }
}
