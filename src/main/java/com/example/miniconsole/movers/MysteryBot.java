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
    /** Характер: 0 — паникёр, 1 — всезнайка, 2 — молчун, 3 — шутник, 4 — добряк. */
    final int persona;
    static final int P_PANIC = 0;
    static final int P_SMART = 1;
    static final int P_QUIET = 2;
    static final int P_JOKER = 3;
    static final int P_KIND = 4;
    final Random rnd;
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
        this.persona = rnd.nextInt(5);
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
        java.util.Arrays.fill(trust, 50);
        java.util.Arrays.fill(metT, -99);
        java.util.Arrays.fill(seenOut, false);
        java.util.Arrays.fill(reported, false);
        lieTarget = -1;
        heardFx = 0;
        investigate = -1;
        boxT = 0;
        bananaCd = 3 + rnd.nextFloat() * 6;
        disguiseSeen = -1;
        lastBodyNear = -1;
        knowsSpot = null;
        searched = null;
        badSpots.clear();
        hideGoal = -1;
        hideWait = 0;
        hideAgainT = 0;
    }

    // ---- «живое» поведение и чат
    /** Доверие к каждому (0..100): врали — меньше, спасали — больше. */
    final float[] trust = new float[MysteryGame.MAX];
    private final float[] metT = new float[MysteryGame.MAX];
    /** Знаю, что этот котик выбит (видел или узнал из ленты). */
    final boolean[] seenOut = new boolean[MysteryGame.MAX];
    /** Найденные тела (о каждом рассказать один раз). */
    private final boolean[] reported = new boolean[MysteryGame.MAX];
    /** Злодей: кого сваливать в чате. */
    int lieTarget = -1;
    private int heardFx;
    /** Клетка, куда пойти посмотреть (крик, писк, просьба о помощи). */
    private int investigate = -1;
    private float investigateT;
    private float boxT;
    private float bananaCd;
    private int disguiseSeen = -1;
    /** Кто стоял у тела, когда я его нашёл (для чата). */
    int lastBodyNear = -1;
    int lastBody = -1;
    /** Чат: где-то что-то случилось — пусть «рот» расскажет. */
    final java.util.ArrayDeque<int[]> news = new java.util.ArrayDeque<>();
    static final int N_SAW_KNOCK = 1;     // a выбил b
    static final int N_FOUND_BODY = 2;    // нашёл b, рядом a
    static final int N_SLIPPED = 3;
    static final int N_SCARED = 4;
    static final int N_HEARD = 5;         // слышал вопль
    static final int N_SAW_DISGUISE = 6;  // a — переодетый b
    static final int N_SAW_BOX = 7;
    static final int N_SNEEZE_SAW = 8;    // a чихнул у меня на глазах
    static final int N_SNEEZE_HEARD = 9;  // кто-то чихнул в комнате b
    static final int N_CATNIP = 10;
    static final int N_FISH = 11;

    void tell(int kind, int a, int b) {
        if (news.size() < 6) {
            news.add(new int[] {kind, a, b});
        }
    }

    /** Чат: «пошли вместе». */
    boolean followCmd(MysteryGame g, int j, float secs) {
        MysteryGame.Player p = g.players[me];
        if (j == me || !g.players[j].alive || !p.alive || knownKiller[j] || suspicion[j] > 60 && p.role != MysteryGame.KILLER) {
            return false;
        }
        activity = A_BUDDY;
        buddy = j;
        buddyT = secs;
        idleT = 0;
        path = null;
        thinkT = 0;
        return true;
    }

    /** Чат: «помогите»/просьба посмотреть. Храбрые идут, паникёры — прочь. */
    boolean goLook(MysteryGame g, int lvl, float x, float z, boolean brave) {
        MysteryGame.Player p = g.players[me];
        if (!p.alive || !brave) {
            return false;
        }
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        if (!g.map.walkable(lvl, xi, zi)) {
            return false;
        }
        investigate = MysteryMap.idx(lvl, xi, zi);
        investigateT = 12;
        idleT = 0;
        path = null;
        thinkT = 0;
        return true;
    }

    boolean brave(MysteryGame g) {
        MysteryGame.Player p = g.players[me];
        return p.armed() || p.role == MysteryGame.KILLER || persona == P_KIND || persona == P_SMART && rnd.nextFloat() < 0.7F
                || persona != P_PANIC && rnd.nextFloat() < 0.35F;
    }

    /** Самый подозрительный на мой взгляд (для голосования и ответа «кто злодей?»). */
    int prime(MysteryGame g) {
        MysteryGame.Player p = g.players[me];
        if (p.role == MysteryGame.KILLER) {
            return lieTarget;
        }
        int best = -1;
        float bs = 18;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            if (j == me || !g.players[j].here) {
                continue;
            }
            float v = knownKiller[j] ? 999 : suspicion[j];
            if (v > bs) {
                bs = v;
                best = j;
            }
        }
        return best;
    }

    float sus(int j) {
        return knownKiller[j] ? 999 : suspicion[j];
    }

    boolean sees(int j) {
        return visible[j];
    }

    float lastSeenAgo(int j) {
        return clock - lastSeenT[j];
    }

    int lastSeenRoom(MysteryGame g, int j) {
        return lastSeenT[j] < -50 ? -2 : g.map.roomAt(lastSeenL[j], lastSeenX[j], lastSeenZ[j]);
    }

    /** Подглядеть: кто злодей «по ощущениям» (злодею: кого подставить). */
    void pickLie(MysteryGame g) {
        if (lieTarget >= 0 && g.players[lieTarget].here && g.players[lieTarget].alive && g.players[lieTarget].role != MysteryGame.KILLER) {
            return;
        }
        lieTarget = -1;
        java.util.List<Integer> c = new java.util.ArrayList<>();
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j != me && q.here && q.alive && q.role != MysteryGame.KILLER) {
                c.add(j);
                if (q.armed()) {
                    c.add(j);   // охотно сваливаем на детектива
                }
            }
        }
        if (!c.isEmpty()) {
            lieTarget = c.get(rnd.nextInt(c.size()));
        }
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
        boolean night = g.mode == MysteryGame.M_DARK && p.role != MysteryGame.KILLER;   // злодей видит в темноте, как кот
        float range = g.inBeam(q.b.lvl, q.b.x, q.b.z) && !q.hidden ? 30.0F : g.blackoutT > 0 ? 3.0F : night ? Math.min(SIGHT[level], q.armed() || q.moving ? 9.0F : 6.5F) : SIGHT[level];
        if (d > range) {
            return false;
        }
        if (q.hidden && d > (q.inBox && q.moving ? 4.0F : g.mode == MysteryGame.M_HIDE ? 0.9F : 1.3F)) {
            return false;
        }
        if (d > 2.5F) {
            float a = (float) Math.atan2(dx, dz) - p.yaw;
            a = (float) Math.atan2(Math.sin(a), Math.cos(a));
            if (Math.abs(a) > (night ? 0.6F : FOV[level])) {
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
        for (int kk = 0; kk < MysteryGame.MAX; kk++) {
            MysteryGame.Player k = g.players[kk];
            if (kk == me || !k.here || k.pState != 1 || !visible[kk] || pillowSeen == k.pThrow) {
                continue;
            }
            if (Math.hypot(k.b.x - p.b.x, k.b.z - p.b.z) < 12 && g.clear(p.b.x, p.eyeY(), p.b.z, k.ppx, k.ppy, k.ppz)) {
                pillowSeen = k.pThrow;
                if (rnd.nextFloat() < NOTICE[level] * 1.2F) {
                    learn(g, p, kk);
                } else {
                    suspicion[kk] += 35;
                }
            }
        }
        hear(g, p);
        // переодетый: «этот котик же выбит!» — зоркие замечают
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (!visible[j] || q.disguise < 0 || disguiseSeen == j * 64 + q.disguise || knownKiller[j]) {
                continue;
            }
            disguiseSeen = j * 64 + q.disguise;
            float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z);
            float chance = (seenOut[q.disguise] ? 0.35F + level * 0.15F : 0.08F) * (d < 5 ? 1.3F : 0.8F);
            if (p.role != MysteryGame.KILLER && rnd.nextFloat() < chance) {
                learn(g, p, j);
                tell(N_SAW_DISGUISE, j, q.disguise);
            }
        }
        // выбивания рядом: свидетель видел нападавшего
        for (MysteryGame.Knock k : g.knocks) {
            if (k.id <= seenKnock) {
                continue;
            }
            seenKnock = k.id;
            seenOut[k.victim] = true;
            if (k.by == me) {
                continue;
            }
            float d = (float) Math.hypot(k.x - p.b.x, k.z - p.b.z);
            // облако перьев прячет того, кто махнул подушкой вплотную
            boolean saw = visible[k.by] && (!inFeathers(g, g.players[k.by]) || rnd.nextFloat() < 0.35F);
            if (p.role == MysteryGame.KILLER || g.party()) {
                continue;
            }
            if (saw && d < SIGHT[level]) {
                learn(g, p, k.by);
                tell(N_SAW_KNOCK, k.by, k.victim);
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
        // тела: свежее — подозрительны те, кто рядом; любое найденное — рассказать в чате
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player body = g.players[j];
            if (!body.here || body.alive || j == me) {
                continue;
            }
            boolean fresh = !body.spirit && body.knockT < 1.5F;
            if (fresh) {
                for (int k = 0; k < MysteryGame.MAX; k++) {
                    if (visible[k] && k != j && Math.hypot(g.players[k].b.x - body.dx, g.players[k].b.z - body.dz) < 3.5F) {
                        suspicion[k] += 4;
                    }
                }
            }
            if (reported[j] || body.dl != p.b.lvl || Math.hypot(body.dx - p.b.x, body.dz - p.b.z) > 9
                    || !g.clear(p.b.x, p.eyeY(), p.b.z, body.dx, body.dy + 0.3F, body.dz)) {
                continue;
            }
            reported[j] = true;
            seenOut[j] = true;
            int nearest = -1;
            float nd = 3.5F;
            for (int k = 0; k < MysteryGame.MAX; k++) {
                float dk = (float) Math.hypot(g.players[k].b.x - body.dx, g.players[k].b.z - body.dz);
                if (visible[k] && k != j && dk < nd) {
                    nd = dk;
                    nearest = k;
                }
            }
            lastBody = j;
            lastBodyNear = nearest;
            tell(N_FOUND_BODY, nearest, j);
        }
        for (int j = 0; j < MysteryGame.MAX; j++) {
            suspicion[j] = Math.max(0, suspicion[j] - 0.6F);
        }
    }

    private void learn(MysteryGame g, MysteryGame.Player p, int j) {
        if (j == me || knownKiller[j] || g.party()) {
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

    /** Звуки: вопль выбитого, писк уточки, коробка — повернуть голову, храбрым — сходить посмотреть. */
    private void hear(MysteryGame g, MysteryGame.Player p) {
        for (MysteryGame.Fx f : g.fx) {
            if (f.id <= heardFx) {
                continue;
            }
            heardFx = Math.max(heardFx, f.id);
            if (f.who == me && f.type != MysteryGame.X_PURR && f.type != MysteryGame.X_EAT) {
                continue;
            }
            float d = (float) Math.hypot(f.x - p.b.x, f.z - p.b.z);
            int fl = Math.max(0, Math.min(MysteryMap.LV - 1, (int) Math.floor((f.y - 0.3F) / MysteryMap.H) + 1));
            boolean sameFloor = fl == p.b.lvl;
            if (g.mode == MysteryGame.M_HIDE && p.role == MysteryGame.KILLER && f.who >= 0 && g.players[f.who].alive
                    && g.players[f.who].role != MysteryGame.KILLER
                    && (f.type == MysteryGame.X_TAUNT && d < (sameFloor ? 20 : 9) || (f.type == MysteryGame.X_MEOW || f.type == MysteryGame.X_SQUEAK
                    || f.type == MysteryGame.X_BOX) && d < (sameFloor ? 12 : 5)) && rnd.nextFloat() < 0.45F + level * 0.1F) {
                // прятки: мяу выдаёт, где примерно сидит котик (чем дальше и проще бот — тем неточнее)
                float err = Math.min(4.5F, 1.2F + d * (0.08F + (MASTER - level) * 0.04F));
                float hx = f.x + (rnd.nextFloat() - 0.5F) * 2 * err;
                float hz = f.z + (rnd.nextFloat() - 0.5F) * 2 * err;
                if (investigate < 0 || rnd.nextFloat() < 0.5F) {
                    if (!goLook(g, fl, hx, hz, true)) {
                        goLook(g, fl, f.x, f.z, true);
                    }
                    investigateT = 14;
                }
                lookYaw = (float) Math.atan2(f.x - p.b.x, f.z - p.b.z);
            } else if (f.type == MysteryGame.X_MEOW_ANGRY && f.who >= 0 && !g.players[f.who].alive && d < (sameFloor ? 16 : 7)) {
                // крик выбитого котика
                if (!visible[f.who]) {
                    tell(N_HEARD, f.who, g.map.roomAt(fl, f.x, f.z));
                }
                lookYaw = (float) Math.atan2(f.x - p.b.x, f.z - p.b.z);
                // сходить посмотреть: детектив — часто, храбрецы — иногда (и не сразу: путь неблизкий)
                float go = p.armed() ? 0.45F : brave(g) && d > 5 ? 0.15F : 0;
                if (p.role != MysteryGame.KILLER && rnd.nextFloat() < go && !visible[f.who] && sameFloor) {
                    goLook(g, fl, f.x, f.z, true);
                }
            } else if (f.type == MysteryGame.X_SNEEZE && f.who >= 0 && d < 10 && sameFloor && p.role != MysteryGame.KILLER) {
                // чих: злодей весь в перьях — подозрительно!
                if (visible[f.who]) {
                    suspicion[f.who] += 30 + level * 5;
                    tell(N_SNEEZE_SAW, f.who, -1);
                } else {
                    tell(N_SNEEZE_HEARD, -1, g.map.roomAt(fl, f.x, f.z));
                    lookYaw = (float) Math.atan2(f.x - p.b.x, f.z - p.b.z);
                    if (p.armed() && rnd.nextFloat() < 0.6F) {
                        goLook(g, fl, f.x, f.z, true);
                    }
                }
            } else if (f.type == MysteryGame.X_PURR && f.who == me) {
                tell(N_CATNIP, -1, -1);
            } else if (f.type == MysteryGame.X_EAT && f.who == me && rnd.nextFloat() < 0.5F) {
                tell(N_FISH, -1, -1);
            } else if ((f.type == MysteryGame.X_SQUEAK || f.type == MysteryGame.X_BOX) && d < 9 && sameFloor) {
                // писк уточки: кто-то крадётся рядом
                if (mode == M_IDLE || mode == M_ROAM || mode == M_COIN) {
                    lookYaw = (float) Math.atan2(f.x - p.b.x, f.z - p.b.z);
                    if (mode == M_IDLE) {
                        idleT = Math.max(idleT, 0.8F);
                    }
                }
                if (p.role == MysteryGame.KILLER && d > 2 && rnd.nextFloat() < 0.5F) {
                    goLook(g, fl, f.x, f.z, true);
                }
            }
        }
    }

    private int knownThreat(MysteryGame g) {
        int best = -1;
        float bd = 1e9F;
        MysteryGame.Player p = g.players[me];
        for (int j = 0; j < MysteryGame.MAX; j++) {
            if (knownKiller[j] && g.players[j].alive) {
                float d = dist(p, g.players[j]) - (visible[j] ? 100 : 0);
                if (d < bd) {
                    bd = d;
                    best = j;
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ решения
    private void decide(MysteryGame g, MysteryGame.Player p) {
        greet(g, p);
        if (p.inBox && g.mode == MysteryGame.M_HIDE && p.role != MysteryGame.KILLER) {
            mode = M_IDLE;   // в прятках из коробки не вылезаем: найдут — вытащат сами
            idleT = 0.5F;
            idleSneak = true;
            path = null;
            return;
        }
        if (p.inBox) {
            boxT -= THINK[level];
            int threat0 = knownThreat(g);
            boolean danger = threat0 >= 0 && visible[threat0] && dist(p, g.players[threat0]) < 3;
            if (boxT <= 0 || danger || p.role == MysteryGame.KILLER && boxT < 3 && anyoneNear(g, p, 2.0F)) {
                p.wantAct = true;   // вылезти
                boxT = 0;
            }
            mode = M_IDLE;
            idleT = 0.5F;
            idleSneak = true;
            path = null;
            return;
        }
        if (g.party()) {
            switch (g.mode) {
                case MysteryGame.M_FIGHT -> fight(g, p);
                case MysteryGame.M_HIDE -> {
                    if (p.role == MysteryGame.KILLER) {
                        seek(g, p);
                    } else {
                        hideSeek(g, p);
                    }
                }
                default -> hotPotato(g, p);
            }
            return;
        }
        if (p.role == MysteryGame.KILLER) {
            pickLie(g);
            killer(g, p);
            return;
        }
        int threat = knownThreat(g);
        // банан: бросить шкурку под лапы преследователю
        if (p.held == MysteryGame.I_BANANA && threat >= 0 && visible[threat] && dist(p, g.players[threat]) < 7) {
            MysteryGame.Player k = g.players[threat];
            p.yaw = (float) Math.atan2(k.b.x - p.b.x, k.b.z - p.b.z);
            p.pitch = 0.5F;
            p.wantThrow = true;
        } else if (p.held == MysteryGame.I_BANANA && persona == P_JOKER && bananaCd <= 0 && rnd.nextFloat() < 0.15F) {
            // шутник кидает шкурку в проход просто ради смеха
            bananaCd = 20;
            p.pitch = 0.6F;
            p.wantThrow = true;
        }
        bananaCd -= THINK[level];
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
        // последний герой: все вокруг — злодеи; толпой не подпускать
        if (g.mode == MysteryGame.M_SURVIVOR && p.armed()) {
            int close = 0;
            int nearest = -1;
            float nd = 99;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (q.here && q.alive && j != me) {
                    knownKiller[j] = true;
                    float d = dist(p, q);
                    if (visible[j] && d < 4) {
                        close++;
                    }
                    if (visible[j] && d < nd) {
                        nd = d;
                        nearest = j;
                    }
                }
            }
            if (nearest >= 0 && (close >= 2 || nd < 2.2F && p.gunCd > 0.3F)) {
                flee(g, p, g.players[nearest].b.x, g.players[nearest].b.z);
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
        if (investigateGo(g, p)) {
            return;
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

    private boolean investigateGo(MysteryGame g, MysteryGame.Player p) {
        if (investigate < 0) {
            return false;
        }
        investigateT -= THINK[level];
        float d = (float) Math.hypot(MysteryMap.xOf(investigate) + 0.5F - p.b.x, MysteryMap.zOf(investigate) + 0.5F - p.b.z);
        if (investigateT <= 0 || d < 2.0F && MysteryMap.lvlOf(investigate) == p.b.lvl) {
            investigate = -1;
            idleT = 1.0F + rnd.nextFloat() * 1.5F;   // осмотреться на месте
            lookYaw = p.yaw + (rnd.nextFloat() - 0.5F) * 3;
            return false;
        }
        mode = M_FOLLOW;
        if (path == null || pathI >= path.length || pathGoal != investigate) {
            int goal = investigate;
            go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == MysteryMap.lvlOf(goal)
                    && Math.abs(MysteryMap.xOf(c) - MysteryMap.xOf(goal)) + Math.abs(MysteryMap.zOf(c) - MysteryMap.zOf(goal)) <= 1, goal);
            if (path == null) {
                investigate = -1;
                return false;
            }
        }
        return true;
    }

    /** Встретил котика после долгой разлуки — помахать (иногда) и посмотреть на него. */
    private void greet(MysteryGame g, MysteryGame.Player p) {
        for (int j = 0; j < MysteryGame.MAX; j++) {
            if (!visible[j]) {
                continue;
            }
            float d = dist(p, g.players[j]);
            if (d < 5 && clock - metT[j] > 25) {
                if (metT[j] > -50 && emoteCd <= 0 && persona != P_QUIET && rnd.nextFloat() < 0.35F && mode != M_FLEE && mode != M_HUNT) {
                    faceNow(p, g.players[j]);
                    p.wantEmote = 0;
                    emoteCd = 6;
                }
                metT[j] = clock;
            } else if (d < 5) {
                metT[j] = clock;
            }
        }
    }

    private boolean anyoneNear(MysteryGame g, MysteryGame.Player p, float r) {
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j != me && q.here && q.alive && q.role != MysteryGame.KILLER && q.b.lvl == p.b.lvl && Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) < r) {
                return true;
            }
        }
        return false;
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
    private static final int A_BOX = 5;
    private static final int A_SEARCH = 6;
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
    private static MysteryMap hideMap;

    /** Укрытия карты (общие для всех ботов, пересчёт при смене карты). */
    private static synchronized void hideCells(MysteryGame g) {
        if (hideCells != null && hideMap == g.map) {
            return;
        }
        java.util.List<Integer> list = new java.util.ArrayList<>();
        for (int c = 0; c < g.map.hide.length; c++) {
            if (g.map.hide[c] && g.map.walkable(MysteryMap.lvlOf(c), MysteryMap.xOf(c), MysteryMap.zOf(c))) {
                list.add(c);
            }
        }
        hideCells = list.stream().mapToInt(Integer::intValue).toArray();
        hideMap = g.map;
    }

    /** Кошачьи слабости: катящийся клубок и рыбка на полу — не устоять (паникёр и злодей держатся). */
    private boolean distract(MysteryGame g, MysteryGame.Player p) {
        if (persona == P_PANIC || p.role == MysteryGame.KILLER || g.phase != MysteryGame.PLAY) {
            return false;
        }
        MysteryGame.Item best = null;
        float bd = 8;
        for (MysteryGame.Item it : g.items) {
            boolean yarnRolling = it.type == MysteryGame.I_YARN && Math.abs(it.vx) + Math.abs(it.vz) > 0.4F;
            boolean fishOnFloor = it.type == MysteryGame.I_FISH && it.state == MysteryGame.S_FLOOR;
            if (!yarnRolling && !fishOnFloor || it.lvl != p.b.lvl) {
                continue;
            }
            float d = (float) Math.hypot(it.x - p.b.x, it.z - p.b.z);
            if (d < bd && (d < 2.5F || g.clear(p.b.x, p.eyeY(), p.b.z, it.x, it.y + 0.15F, it.z))) {
                bd = d;
                best = it;
            }
        }
        if (best == null || rnd.nextFloat() > (persona == P_JOKER || persona == P_KIND ? 0.9F : 0.55F)) {
            return false;
        }
        int goal = MysteryMap.idx(best.lvl, (int) Math.floor(best.x), (int) Math.floor(best.z));
        if (!g.map.walkable(best.lvl, MysteryMap.xOf(goal), MysteryMap.zOf(goal))) {
            return false;
        }
        mode = M_ROAM;
        activity = A_NONE;
        idleT = 0;
        go(g, p, c -> c == goal, goal);
        return path != null;
    }

    private void coinsOrRoam(MysteryGame g, MysteryGame.Player p) {
        if (distract(g, p)) {
            return;
        }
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
        // дошёл до коробки — залезть
        if (activity == A_BOX && !walking) {
            activity = A_NONE;
            if (g.boxNear(p) != null) {
                p.wantAct = true;
                boxT = 6 + rnd.nextFloat() * 10;
            }
            return;
        }
        if (activity == A_BOX && walking) {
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
        float wHide = p.role == MysteryGame.KILLER ? 0.05F : shy * 0.45F + scared * (persona == P_PANIC ? 1.4F : 0.8F) + (persona == P_JOKER ? 0.3F : 0);
        float wBuddy = p.role == MysteryGame.KILLER ? 0.15F : 0.25F + scared * 1.4F + (persona == P_KIND ? 0.5F : 0);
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
            if (rnd.nextFloat() < (persona == P_JOKER ? 0.8F : 0.4F) && toBox(g, p)) {
                return;
            }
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

    /** Дойти до свободной коробки неподалёку. */
    private boolean toBox(MysteryGame g, MysteryGame.Player p) {
        MysteryGame.Item best = null;
        float bd = 18;
        for (MysteryGame.Item it : g.items) {
            if (it.type != MysteryGame.I_BOX || it.state != MysteryGame.S_FLOOR) {
                continue;
            }
            float d = (float) Math.hypot(it.x - p.b.x, it.z - p.b.z) + Math.abs(it.lvl - p.b.lvl) * 10;
            if (d < bd) {
                bd = d;
                best = it;
            }
        }
        if (best == null) {
            return false;
        }
        int goal = MysteryMap.idx(best.lvl, (int) Math.floor(best.x), (int) Math.floor(best.z));
        if (!g.map.walkable(best.lvl, MysteryMap.xOf(goal), MysteryMap.zOf(goal))) {
            return false;
        }
        mode = M_ROAM;
        go(g, p, c -> c == goal, goal);
        if (path == null) {
            return false;
        }
        activity = A_BOX;
        return true;
    }

    /** Спрятаться в шторах, кустах или шариках неподалёку. */
    private void hide(MysteryGame g, MysteryGame.Player p) {
        hideCells(g);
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

        // переодеться в выбитого (умные злодеи — почти всегда, если никто не смотрит)
        if (level >= NORMAL && p.disguise < 0 && g.bodyNear(p) >= 0 && seenBy(g, me) == 0 && rnd.nextFloat() < 0.7F) {
            p.wantAct = true;
        }
        // шкурка под лапы вооружённому преследователю
        if (p.held == MysteryGame.I_BANANA) {
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (visible[j] && q.armed() && dist(p, q) < 6) {
                    p.yaw = (float) Math.atan2(q.b.x - p.b.x, q.b.z - p.b.z);
                    p.pitch = 0.45F;
                    p.wantThrow = true;
                    break;
                }
            }
        }
        if (escapeT > 0) {
            escapeT -= THINK[level];
            if (path != null && pathI < path.length) {
                return;
            }
        }
        // первые секунды — притворяться: монетки
        float calm = g.mode == MysteryGame.M_SURVIVOR ? 8 : level >= HARD ? 10 : level == NORMAL ? 16 : 30;
        if ((g.time < calm || sinceAttack < KILL_GAP[level] && escapeT <= 0 && g.mode != MysteryGame.M_SURVIVOR) && !g.hunt) {
            coinsOrRoam(g, p);
            return;
        }
        // водомёт выпал: засада у водомёта (кто придёт — тот и цель)
        if (g.gunDropped && level >= NORMAL && camp && campT < 22) {
            int near = -1;
            float nd = 7;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (j != me && q.here && q.alive && q.role != MysteryGame.KILLER && q.b.lvl == g.gl) {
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
        if (dodgeT > 0 && danger >= 0 && g.mode != MysteryGame.M_SURVIVOR) {
            flee(g, p, g.players[danger].b.x, g.players[danger].b.z);
            return;
        }
        // выбрать жертву: одиночка без свидетелей, ближе — лучше
        int best = -1;
        float bs = 1e9F;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || !q.alive || q.role == MysteryGame.KILLER) {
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
            if (j == me || j == victim || !q.here || !q.alive || q.role == MysteryGame.KILLER && me0.role == MysteryGame.KILLER) {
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
            if (j == me || j == victim || !q.here || !q.alive || q.b.lvl != v.b.lvl
                    || q.role == MysteryGame.KILLER && g.players[me].role == MysteryGame.KILLER) {
                continue;
            }
            if (Math.hypot(q.b.x - v.b.x, q.b.z - v.b.z) < (g.blackoutT > 0 ? 3 : g.mode == MysteryGame.M_DARK ? 7 : 20) && g.map.line(v.b.lvl, q.b.x, q.b.z, v.b.x, v.b.z, true)) {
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
        if (path != null && path.length > 0 && farStep(start, path[0])) {
            // первый же шаг — через тайный ход: начать путь с текущей клетки, чтобы бот нажал E
            int[] p2 = new int[path.length + 1];
            p2[0] = start;
            System.arraycopy(path, 0, p2, 1, path.length);
            path = p2;
        }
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
        if (!(target >= 0 && mode == M_HUNT && visible[target] && dist(p, g.players[target]) < (g.mode == MysteryGame.M_HOT ? 3.2F : 4))) {
            turn(p, aim, dt);
            p.pitch *= 0.9F;
        }
        float off = Math.abs((float) Math.atan2(Math.sin(aim - p.yaw), Math.cos(aim - p.yaw)));
        p.inF = jump ? 0.2F : off > 1.2F ? 0.15F : off > 0.45F ? 0.4F : 1.0F;
        if (dodgeT > 0 && !jump) {
            p.inS = (float) Math.sin(clock * 7 + me) * 0.8F;
        } else if (g.mode == MysteryGame.M_SURVIVOR && mode == M_HUNT && target >= 0 && visible[target] && !jump && dist(p, g.players[target]) > 2.5F) {
            // толпа злодеев петляет, подбираясь к герою с водомётом
            p.inS = (float) Math.sin(clock * (3.5F + (me % 3)) + me * 1.7F) * (0.6F + level * 0.12F);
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
        if (g.mode == MysteryGame.M_HOT) {
            // горячая подушка: вплотную — бежать прямо на цель и сунуть подушку
            if (g.hot != me || mode != M_HUNT || !visible[target] || q.b.lvl != p.b.lvl) {
                return;
            }
            if (d < 3.2F && Math.abs(q.b.y - p.b.y) < 0.8F) {
                turn(p, (float) Math.atan2(dx, dz) + aimNoise * 0.5F, dt * 2.5F);
                p.inF = 1;
                p.inS = 0;
                if (d < MysteryGame.MELEE_RANGE - 0.2F && p.atkCd <= 0 && rnd.nextFloat() < dt * (2 + level * 2)) {
                    p.wantAttack = true;
                }
            }
            return;
        }
        if (p.role == MysteryGame.KILLER) {
            if (!visible[target] || mode != M_HUNT) {
                return;
            }
            int w = curWit;
            // чем дольше без добычи, тем смелее
            float patience = level >= HARD ? 20 : level == NORMAL ? 30 : 50;
            boolean bold = g.hunt || rageT > 0 || w == 0 || g.mode == MysteryGame.M_SURVIVOR || g.party() || !witArmed && (w == 1 && sinceAttack > patience || w <= 2 && sinceAttack > patience * 2)
                    ;
            if (d < 3.5F && Math.abs(q.b.y - p.b.y) < 0.8F) {
                turn(p, (float) Math.atan2(dx, dz), dt * 2);
                p.inF = d > 1.0F ? 1 : 0;
            }
            boolean ready = level >= HARD || rnd.nextFloat() < dt * (level == EASY ? 1.0F : 3.0F);
            if (p.pillow && d < MysteryGame.MELEE_RANGE - 0.15F && p.atkCd <= 0 && bold && ready && Math.abs(q.b.y - p.b.y) < 0.9F) {
                p.wantAttack = true;
                sinceAttack = 0;
                if (g.mode == MysteryGame.M_FIGHT) {
                    // ударил — отбежать, пока соперник неуязвим, и выбрать новую цель
                    escapeT = 1.2F + rnd.nextFloat() * (2.5F - level * 0.4F);
                    escape(g, p);
                } else if (g.party()) {
                    dodgeT = 0.5F + rnd.nextFloat() * 0.5F;
                    path = null;
                    thinkT = Math.min(thinkT, 0.3F);
                } else if (w > 0 && witNear >= 0 && level >= NORMAL) {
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

    // ------------------------------------------------------------------ весёлые режимы
    /** Подушечная битва: все против всех. Выбрать удобную цель, бить, отскакивать; на последнем сердечке — осторожнее. */
    private void fight(MysteryGame g, MysteryGame.Player p) {
        curWit = 0;
        witArmed = false;
        witNear = -1;
        if (escapeT > 0) {
            escapeT -= THINK[level];
            if (path != null && pathI < path.length) {
                return;
            }
        }
        // рыбка лечит сердечко: раненый бот съест, если она в лапах
        if (p.held == MysteryGame.I_FISH && p.lives < MysteryGame.FIGHT_LIVES && g.secretNear(p) < 0 && actCd <= 0) {
            p.wantAct = true;
            actCd = 0.5F;
        }
        if (g.truce()) {
            coinsOrRoam(g, p);
            return;
        }
        // на последнем сердечке: если рядом кто-то с готовой подушкой, а своя на перезарядке — отбежать
        if (p.lives <= 1 && (p.atkCd > 0.3F || !p.pillow) && level >= NORMAL) {
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (visible[j] && q.pillow && q.atkCd <= 0.2F && dist(p, q) < 3.5F && q.b.lvl == p.b.lvl) {
                    dodgeT = 0.8F;
                    flee(g, p, q.b.x, q.b.z);
                    return;
                }
            }
        }
        int best = -1;
        float bs = 1e9F;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || !q.alive) {
                continue;
            }
            boolean known = visible[j] || clock - lastSeenT[j] < 5;
            float d = known ? (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) + Math.abs(q.b.lvl - p.b.lvl) * 10
                    : 40 + (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) * 0.5F;
            // добить ослабшего выгодно; неуязвимого после удара — бесполезно
            float score = d + q.lives * 2.5F + (q.invulT > 0 ? 12 : 0) + (j == target ? -3 : 0) + (q.hidden ? 6 : 0);
            if (q.knockedBy == me) {
                score -= 2;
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
        target = best;
        mode = M_HUNT;
        MysteryGame.Player q = g.players[best];
        int goal = MysteryMap.idx(q.b.lvl, (int) Math.floor(q.b.x), (int) Math.floor(q.b.z));
        if (path == null || pathI >= path.length || pathGoal != goal) {
            go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == q.b.lvl
                    && Math.abs(MysteryMap.xOf(c) - (int) q.b.x) + Math.abs(MysteryMap.zOf(c) - (int) q.b.z) <= 1, goal);
        }
        if (path == null && !(visible[best] && dist(p, q) < 3)) {
            mode = M_ROAM;
            target = -1;
            explore(g, p);
        }
    }

    /** Прятки, ищущий: видно — догнать и стукнуть; слышно мяу — туда; иначе обходить укрытия и тыкать в шторы и коробки. */
    private void seek(MysteryGame g, MysteryGame.Player p) {
        if (g.counting()) {
            path = null;
            mode = M_IDLE;
            idleT = 0.5F;
            idleSneak = false;
            return;
        }
        curWit = 0;
        witArmed = false;
        witNear = -1;
        int best = -1;
        float bd = 1e9F;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (visible[j] && q.role != MysteryGame.KILLER) {
                float d = dist(p, q) + (q.invulT > 0 ? 6 : 0);
                if (d < bd) {
                    bd = d;
                    best = j;
                }
            }
        }
        if (best >= 0) {
            target = best;
            mode = M_HUNT;
            investigate = -1;
            MysteryGame.Player q = g.players[best];
            int goal = MysteryMap.idx(q.b.lvl, (int) Math.floor(q.b.x), (int) Math.floor(q.b.z));
            if (path == null || pathI >= path.length || pathGoal != goal) {
                go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == q.b.lvl
                        && Math.abs(MysteryMap.xOf(c) - (int) q.b.x) + Math.abs(MysteryMap.zOf(c) - (int) q.b.z) <= 1, goal);
            }
            return;
        }
        target = -1;
        // предмет «не на своём месте»: заметить шанс есть, если в поле зрения и недалеко
        if (investigate < 0) {
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (!q.here || !q.alive || q.prop == 0 || q.role == MysteryGame.KILLER || q.b.lvl != p.b.lvl) {
                    continue;
                }
                float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z);
                float a = (float) Math.atan2(q.b.x - p.b.x, q.b.z - p.b.z) - p.yaw;
                a = (float) Math.atan2(Math.sin(a), Math.cos(a));
                if (d < 7 && Math.abs(a) < FOV[level] && rnd.nextFloat() < (q.moving ? 0.9F : 0.03F + level * 0.025F)
                        && g.clear(p.b.x, p.eyeY(), p.b.z, q.b.x, q.b.y + 0.3F, q.b.z)) {
                    goLook(g, q.b.lvl, q.b.x, q.b.z, true);
                    investigateT = 8;
                    break;
                }
            }
        }
        if (investigateGo(g, p)) {
            pokeAround(g, p);
            return;
        }
        // у укрытия: ткнуть подушкой (вдруг там кто-то сидит)
        if (pokeAround(g, p)) {
            return;
        }
        if (mode == M_IDLE && idleT > 0) {
            return;
        }
        boolean walking = path != null && pathI < path.length;
        if (walking && mode == M_ROAM && activity == A_SEARCH) {
            return;
        }
        // следующее укрытие: ближнее непроверенное (коробки — тоже)
        hideCells(g);
        if (searched == null || searched.length != g.map.kind.length) {
            searched = new float[g.map.kind.length];
            java.util.Arrays.fill(searched, -99);
        }
        // бот не знает всех укрытий наизусть: каждый раунд помнит только часть (мастер — больше)
        if (knowsSpot == null || knowsSpot.length != g.map.kind.length) {
            knowsSpot = new boolean[g.map.kind.length];
            float share = g.time > MysteryGame.HIDE_TIME + 1 ? 0.12F : 0.2F + level * 0.1F;   // найденный только начал искать
            for (int i = 0; i < knowsSpot.length; i++) {
                knowsSpot[i] = rnd.nextFloat() < share;
            }
        }
        int goal = -1;
        float gs = 1e9F;
        if (hideCells != null) {
            for (int c : hideCells) {
                if (clock - searched[c] < 35 || !knowsSpot[c]) {
                    continue;
                }
                float d = (float) Math.hypot(MysteryMap.xOf(c) + 0.5F - p.b.x, MysteryMap.zOf(c) + 0.5F - p.b.z)
                        + Math.abs(MysteryMap.lvlOf(c) - p.b.lvl) * 9 + rnd.nextFloat() * (level >= HARD ? 4 : 12);
                if (d < gs) {
                    gs = d;
                    goal = c;
                }
            }
        }
        for (MysteryGame.Item it : g.items) {
            if (it.type != MysteryGame.I_BOX) {
                continue;
            }
            int c = MysteryMap.idx(it.lvl, (int) Math.floor(it.x), (int) Math.floor(it.z));
            if (clock - searched[c] < 35 || !g.map.walkable(it.lvl, MysteryMap.xOf(c), MysteryMap.zOf(c))
                    || !knowsSpot[c] && it.state != MysteryGame.S_WORN) {
                continue;
            }
            // коробка не на своём месте или шевелится — точно кто-то внутри
            float d = (float) Math.hypot(it.x - p.b.x, it.z - p.b.z) + Math.abs(it.lvl - p.b.lvl) * 9 + rnd.nextFloat() * 8
                    - (it.state == MysteryGame.S_WORN && level >= NORMAL ? 6 : 0);
            if (d < gs) {
                gs = d;
                goal = c;
            }
        }
        if (goal < 0) {
            java.util.Arrays.fill(searched, -99);
            explore(g, p);
            return;
        }
        int gl = goal;
        mode = M_ROAM;
        activity = A_SEARCH;
        go(g, p, c -> c == gl || MysteryMap.lvlOf(c) == MysteryMap.lvlOf(gl)
                && Math.abs(MysteryMap.xOf(c) - MysteryMap.xOf(gl)) + Math.abs(MysteryMap.zOf(c) - MysteryMap.zOf(gl)) <= 1, gl);
        if (path == null) {
            searched[gl] = clock;
        }
    }

    /** Рядом укрытие или коробка: повернуться и стукнуть подушкой наугад. Отмечает проверенное. */
    private boolean pokeAround(MysteryGame g, MysteryGame.Player p) {
        if (searched == null || searched.length != g.map.kind.length) {
            searched = new float[g.map.kind.length];
            java.util.Arrays.fill(searched, -99);
        }
        float bx = 0;
        float bz = 0;
        float bd = 1.5F;
        int bc = -1;
        int x0 = (int) Math.floor(p.b.x);
        int z0 = (int) Math.floor(p.b.z);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (!MysteryMap.inside(x0 + dx, z0 + dz)) {
                    continue;
                }
                int c = MysteryMap.idx(p.b.lvl, x0 + dx, z0 + dz);
                if (!g.map.hide[c] || clock - searched[c] < 35) {
                    continue;
                }
                float d = (float) Math.hypot(x0 + dx + 0.5F - p.b.x, z0 + dz + 0.5F - p.b.z);
                if (d < bd) {
                    bd = d;
                    bc = c;
                    bx = x0 + dx + 0.5F;
                    bz = z0 + dz + 0.5F;
                }
            }
        }
        // подозрительная ваза у стены: ткнуть (стоит рядом — заметно, что она дышит)
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (q.here && q.alive && q.prop > 0 && q.role != MysteryGame.KILLER && q.b.lvl == p.b.lvl) {
                float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z);
                if (d < Math.min(bd, 1.4F) && p.pillow && p.atkCd <= 0) {
                    p.yaw = (float) Math.atan2(q.b.x - p.b.x, q.b.z - p.b.z);
                    p.wantAttack = true;
                    mode = M_IDLE;
                    idleT = 0.5F;
                    path = null;
                    return true;
                }
            }
        }
        for (MysteryGame.Item it : g.items) {
            if (it.type == MysteryGame.I_BOX && it.lvl == p.b.lvl) {
                int c = MysteryMap.idx(it.lvl, Math.max(0, Math.min(MysteryMap.W - 1, (int) Math.floor(it.x))),
                        Math.max(0, Math.min(MysteryMap.D - 1, (int) Math.floor(it.z))));
                float d = (float) Math.hypot(it.x - p.b.x, it.z - p.b.z);
                if (d < Math.min(bd, 1.6F) && clock - searched[c] >= 35) {
                    bd = d;
                    bc = c;
                    bx = it.x;
                    bz = it.z;
                }
            }
        }
        if (bc < 0) {
            return false;
        }
        searched[bc] = clock;
        p.yaw = (float) Math.atan2(bx - p.b.x, bz - p.b.z);
        if (p.pillow && p.atkCd <= 0 && rnd.nextFloat() < 0.4F + level * 0.12F) {
            p.wantAttack = true;
        }
        mode = M_IDLE;
        idleT = 0.4F + rnd.nextFloat() * 0.4F;
        idleSneak = false;
        lookYaw = p.yaw;
        path = null;
        return true;
    }

    /** Прятки, прячущийся: занять укромное место подальше от ищущих и замереть; заметили — удирать и прятаться снова. */
    private void hideSeek(MysteryGame g, MysteryGame.Player p) {
        target = -1;
        // опасность: ищущий видит меня или подошёл вплотную
        int danger = -1;
        float dd = 99;
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (j == me || !q.here || !q.alive || q.role != MysteryGame.KILLER || g.counting()) {
                continue;
            }
            float d = dist(p, q) + (q.b.lvl != p.b.lvl ? 20 : 0);
            // спрятавшийся сидит тихо до последнего: бежать — значит выдать себя
            boolean seesMe = visible[j] && !p.hidden && !p.inBox;
            boolean close = visible[j] && d < (p.hidden || p.inBox ? (persona == P_PANIC ? 1.6F : 1.1F) : 2.2F);
            if ((seesMe && d < 9 || close) && d < dd) {
                dd = d;
                danger = j;
            }
        }
        if (danger >= 0) {
            if (p.prop > 0) {
                p.wantAct = true;   // предметом далеко не убежать — снова в котика
            }
            hideGoal = -1;
            hideAgainT = 3 + rnd.nextFloat() * 3;
            dodgeT = 0.6F;
            flee(g, p, g.players[danger].b.x, g.players[danger].b.z);
            return;
        }
        if (mode == M_FLEE && path != null && pathI < path.length) {
            return;
        }
        hideAgainT -= THINK[level];
        // сижу на месте — не шевелиться
        if (hideGoal >= 0 && MysteryMap.lvlOf(hideGoal) == p.b.lvl
                && Math.hypot(MysteryMap.xOf(hideGoal) + 0.5F - p.b.x, MysteryMap.zOf(hideGoal) + 0.5F - p.b.z) < 0.45F) {
            mode = M_IDLE;
            idleT = 1.0F;
            idleSneak = true;
            path = null;
            if (hideBox && g.boxNear(p) != null && !p.inBox && g.secretNear(p) < 0) {
                p.wantAct = true;
            } else if (hideProp && p.prop == 0 && !p.inBox && !p.hidden && g.secretNear(p) < 0 && actCd <= 0) {
                p.wantAct = true;   // превратиться в вазу, бочку или цветок
                actCd = 0.8F;
            }
            // на месте, а спрятаться не вышло (коробку заняли, рядом тайный ход) — это место не годится
            hideWait = p.hidden || p.inBox ? 0 : hideWait + THINK[level];
            if (hideWait > 1.3F) {
                badSpots.add(hideGoal);
                hideGoal = -1;
                hideWait = 0;
                pickHideSpot(g, p);
            }
            return;
        }
        if (hideGoal >= 0 && path != null && pathI < path.length) {
            return;
        }
        if (hideAgainT > 0 && hideGoal < 0) {
            coinsOrRoam(g, p);
            return;
        }
        pickHideSpot(g, p);
    }

    private void pickHideSpot(MysteryGame g, MysteryGame.Player p) {
        hideCells(g);
        int best = -1;
        float bs = -1e9F;
        boolean box = false;
        boolean prop = false;
        java.util.List<int[]> cand = new java.util.ArrayList<>();
        if (hideCells != null) {
            for (int c : hideCells) {
                cand.add(new int[] {c, 0});
            }
        }
        for (MysteryGame.Item it : g.items) {
            if (it.type == MysteryGame.I_BOX && it.state == MysteryGame.S_FLOOR) {
                int c = MysteryMap.idx(it.lvl, (int) Math.floor(it.x), (int) Math.floor(it.z));
                if (g.map.walkable(it.lvl, MysteryMap.xOf(c), MysteryMap.zOf(c))) {
                    cand.add(new int[] {c, 1});
                }
            }
        }
        // уголки у стен — притвориться предметом
        int[] cells = g.map.coinCells;
        for (int k = 0; k < 40; k++) {
            int c = cells[rnd.nextInt(cells.length)];
            if (g.map.kind[c] != MysteryMap.FLOOR && g.map.kind[c] != MysteryMap.GRASS || g.map.door[c] || g.map.hide[c] || secretAdj(g, c)) {
                continue;
            }
            int walls = 0;
            int l = MysteryMap.lvlOf(c);
            int x = MysteryMap.xOf(c);
            int z = MysteryMap.zOf(c);
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if ((dx != 0 || dz != 0) && !g.map.walkable(l, x + dx, z + dz)) {
                        walls++;
                    }
                }
            }
            if (walls >= 3) {
                cand.add(new int[] {c, 2});
            }
        }
        for (int[] cc : cand) {
            int c = cc[0];
            if (badSpots.contains(c) || cc[1] == 1 && secretAdj(g, c)) {
                continue;
            }
            int l = MysteryMap.lvlOf(c);
            float cx = MysteryMap.xOf(c) + 0.5F;
            float cz = MysteryMap.zOf(c) + 0.5F;
            float self = (float) Math.hypot(cx - p.b.x, cz - p.b.z) + Math.abs(l - p.b.lvl) * 8;
            if (g.counting() && self > (MysteryGame.HIDE_TIME - g.time) * 2.6F + 3) {
                continue;   // не успею добежать до конца счёта
            }
            float seekD = 99;
            boolean taken = false;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (!q.here || !q.alive || j == me) {
                    continue;
                }
                if (q.role == MysteryGame.KILLER) {
                    seekD = Math.min(seekD, (float) Math.hypot(q.b.x - cx, q.b.z - cz) + Math.abs(q.b.lvl - l) * 8);
                }
                taken |= q.b.lvl == l && Math.hypot(q.b.x - cx, q.b.z - cz) < 1.2F;
            }
            if (taken) {
                continue;
            }
            // не прятаться кучей: рядом с чужим укрытием найдут сразу всех
            float crowd = 0;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                int hc = g.hideClaim[j];
                if (j != me && hc >= 0 && g.players[j].alive && g.players[j].role != MysteryGame.KILLER) {
                    float dc = (float) Math.hypot(MysteryMap.xOf(hc) - MysteryMap.xOf(c), MysteryMap.zOf(hc) - MysteryMap.zOf(c))
                            + Math.abs(MysteryMap.lvlOf(hc) - l) * 8;
                    if (dc < 9) {
                        crowd += (9 - dc) * 2.2F;
                    }
                }
            }
            float score = Math.min(seekD, 30) * (level >= NORMAL ? 1.0F : 0.4F) - self * 0.35F + rnd.nextFloat() * 14
                    + (cc[1] == 1 ? (persona == P_JOKER ? 8 : 2) : cc[1] == 2 ? (persona == P_JOKER ? 6 : 0) : 0) - crowd * (level >= NORMAL ? 1.0F : 0.5F);
            if (score > bs) {
                bs = score;
                best = c;
                box = cc[1] == 1;
                prop = cc[1] == 2;
            }
        }
        if (best < 0) {
            explore(g, p);
            return;
        }
        hideGoal = best;
        hideBox = box;
        hideProp = prop;
        g.hideClaim[me] = best;
        int goal = best;
        mode = M_ROAM;
        activity = A_HIDE;
        go(g, p, c -> c == goal, goal);
        if (path == null) {
            hideGoal = -1;
            hideAgainT = 1;
        }
    }

    /** Горячая подушка: с ней — догнать ближайшего и сунуть; без неё — держаться подальше от того, у кого она. */
    private void hotPotato(MysteryGame g, MysteryGame.Player p) {
        int h = g.hot;
        if (h == me) {
            int best = -1;
            float bs = 1e9F;
            for (int j = 0; j < MysteryGame.MAX; j++) {
                MysteryGame.Player q = g.players[j];
                if (j == me || !q.here || !q.alive) {
                    continue;
                }
                float d = (float) Math.hypot(q.b.x - p.b.x, q.b.z - p.b.z) + Math.abs(q.b.lvl - p.b.lvl) * 10;
                float score = d + (j == g.hotFrom && g.hotCd > -1.0F ? 30 : 0) + (q.inBox ? 3 : 0) + (visible[j] ? 0 : 4);
                if (score < bs) {
                    bs = score;
                    best = j;
                }
            }
            if (best < 0) {
                coinsOrRoam(g, p);
                return;
            }
            target = best;
            mode = M_HUNT;
            MysteryGame.Player q = g.players[best];
            int goal = MysteryMap.idx(q.b.lvl, (int) Math.floor(q.b.x), (int) Math.floor(q.b.z));
            if (path == null || pathI >= path.length || pathGoal != goal) {
                go(g, p, c -> c == goal || MysteryMap.lvlOf(c) == q.b.lvl
                        && Math.abs(MysteryMap.xOf(c) - (int) q.b.x) + Math.abs(MysteryMap.zOf(c) - (int) q.b.z) <= 1, goal);
            }
            if (emoteCd <= 0 && rnd.nextFloat() < 0.08F) {
                p.wantEmote = 0;   // «Привет!» — лови подушку
                emoteCd = 6;
            }
            return;
        }
        target = -1;
        if (h >= 0) {
            MysteryGame.Player k = g.players[h];
            float d = dist(p, k) + (k.b.lvl != p.b.lvl ? 12 : 0);
            float scared = (g.hotT < 5 ? 13 : 9) + (persona == P_PANIC ? 3 : 0) - (persona == P_JOKER ? 3 : 0);
            if (d < scared && (visible[h] || d < 5)) {
                if (d < 4.5F && mode == M_FLEE) {
                    modeT = 99;   // вплотную — заново выбрать, куда бежать
                }
                dodgeT = d < 3 ? 0.5F : 0;
                flee(g, p, k.b.x, k.b.z);
                return;
            }
            if (mode == M_FLEE && path != null && pathI < path.length) {
                return;
            }
        }
        coinsOrRoam(g, p);
    }

    /** У клетки тайный ход (E у коробки сработает как ход). */
    private static boolean secretAdj(MysteryGame g, int c) {
        int l = MysteryMap.lvlOf(c);
        int x = MysteryMap.xOf(c);
        int z = MysteryMap.zOf(c);
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] q : d) {
            if (MysteryMap.inside(x + q[0], z + q[1]) && g.map.secret[MysteryMap.idx(l, x + q[0], z + q[1])] >= 0) {
                return true;
            }
        }
        return false;
    }

    /** Для отладки: что бот сейчас делает. */
    String dbgState(MysteryGame g) {
        return "mode=" + mode + " target=" + target + " path=" + (path == null ? "null" : pathI + "/" + path.length) + " idle=" + idleT
                + " act=" + activity + " inv=" + investigate + " inF=" + g.players[me].inF;
    }

    private int hideGoal = -1;
    private float hideWait;
    private final java.util.Set<Integer> badSpots = new java.util.HashSet<>();
    private boolean hideBox;
    private boolean hideProp;
    private float hideAgainT;
    private float[] searched;
    private boolean[] knowsSpot;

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
