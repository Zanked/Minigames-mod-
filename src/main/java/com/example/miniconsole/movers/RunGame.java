package com.example.miniconsole.movers;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Random;

/**
 * Забег одного котика в «Лапки прочь!»: прыжки, подкаты, смена полос, рыбки, призы, турбо и робот-пылесос за спиной.
 * Не знает про Minecraft. В гонке у каждого участника свой {@code RunGame} на дорожке из общего зерна.
 */
final class RunGame {
    static final int ENDLESS = 0;
    static final int MISSION = 1;
    static final int FRENZY = 2;
    static final int RACE = 3;

    static final float RACE_LENGTH = 700.0F;
    static final float FRENZY_TIME = 60.0F;
    static final float CAUGHT_WINDOW = 7.0F;
    static final int TURBO_NEED = 25;

    // ---- звуки-события (биты)
    static final int E_JUMP = 1;
    static final int E_SLIDE = 2;
    static final int E_COIN = 4;
    static final int E_BONUS = 8;
    static final int E_BUMP = 16;
    static final int E_CRASH = 32;
    static final int E_CAUGHT = 64;
    static final int E_TURBO = 128;
    static final int E_FINISH = 256;
    static final int E_NEAR = 512;
    static final int E_LANE = 1024;
    static final int E_SHIELD = 2048;
    static final int E_LAND = 4096;
    static final int E_SMASH = 8192;
    static final int E_BOSS = 16384;
    static final int E_BOSS_END = 32768;
    static final int E_SECRET = 65536;
    static final int E_GOLD = 131072;
    static final int E_SHOT = 262144;
    static final int E_LANDED = 524288;
    static final int E_CHEST = 1048576;

    /** Сколько длится зона босса по времени (секунды) — около BOSS_LEN метров. */
    static final float SECRET_TIME = 9.0F;

    /** Снаряд пылесоса-босса: летит к точке и превращается в препятствие. */
    static final class Shot {
        int kind;
        int lane;
        float z;
        float t;
        float total;
        /** Для стены пыли: вторая полоса (-1 — нет). */
        int lane2 = -1;
    }

    /** Цель испытания: сколько метров пробежать и сколько рыбок собрать (за один забег). */
    static int missionDistance(int m) {
        return 250 + m * 120;
    }

    static int missionFish(int m) {
        return 12 + m * 7;
    }

    final RunTrack track;
    final int mode;
    final int level;
    final int mission;
    private final int[] ups;

    float z;
    float x;
    float y;
    float vy;
    int lane = 1;
    private int fromLane = 1;
    float slide;
    boolean grounded = true;
    float speed;
    float time;
    float countdown = 3.0F;
    boolean over;
    boolean success;
    boolean caught;
    float overT;
    /** Секунды, пока пылесос дышит в хвост: ещё одно спотыкание — и всё. */
    float danger;
    float stumble;
    float invuln;
    float vacuumGap = 2.4F;
    float slow;
    float dust;
    int fish;
    int lost;
    int score;
    int combo;
    float comboT;
    int turbo;
    float turboT;
    float magnet;
    boolean shield;
    float rocket;
    float doubleT;
    int socks;
    int events;
    String pop = "";
    float popT;
    float finishTime;
    float run;
    private float scoreF;
    private boolean jumpQueued;
    private float jumpBuffer;
    private final BitSet taken = new BitSet();
    private final BitSet passed = new BitSet();
    private final BitSet smashed = new BitSet();
    private final Random rnd;

    // ---- босс
    int bossNo;
    float bossT;
    int bossHits;
    int bossesBeaten;
    int perfectBosses;
    final List<Shot> shots = new ArrayList<>();
    private float shotT;
    private int attackNo;

    // ---- новые призы
    float board;
    float yarnT;
    float slowT;

    // ---- секретный проход
    float secretT;
    float secretFrom = -1;
    float secretTo = -1;
    int secrets;
    private boolean secretQueued;
    int gold;
    /** Сундучки, найденные за забег. */
    int chests;

    RunGame(long seed, int mode, int level, int mission, int[] ups) {
        this.mode = mode;
        this.level = level;
        this.mission = mission;
        this.ups = ups;
        this.track = new RunTrack(seed, level);
        this.rnd = new Random(seed ^ 0x5EEDL);
        if (mode == RACE) {
            track.finish = RACE_LENGTH;
        } else {
            track.special = true;
        }
        track.ensure(90);
        // в начале пылесос виден за спиной, потом отстаёт
        danger = 0;
    }

    boolean smashed(RunTrack.Obstacle o) {
        return smashed.get(o.id);
    }

    boolean taken(RunTrack.Item i) {
        return taken.get(i.id);
    }

    // ------------------------------------------------------------------ команды
    void move(int dir) {
        if (over || countdown > 0) {
            return;
        }
        int to = Math.max(0, Math.min(2, lane + dir));
        if (to != lane) {
            fromLane = lane;
            lane = to;
            events |= E_LANE;
        }
    }

    void jump() {
        if (!over && countdown <= 0) {
            jumpQueued = true;
            jumpBuffer = 0.16F;
        }
    }

    void duck() {
        if (over || countdown > 0 || rocket > 0) {
            return;
        }
        if (!grounded) {
            vy = Math.min(vy, -9.0F);
        }
        slide = 0.7F;
        jumpQueued = false;
        events |= E_SLIDE;
    }

    void turbo() {
        if (!over && countdown <= 0 && turbo >= TURBO_NEED && turboT <= 0) {
            turbo = 0;
            turboT = 3.0F;
            events |= E_TURBO;
            say("turbo");
        }
    }

    /** Носок от соперника: пылесос ускоряется, экран заволакивает пылью. */
    void sockHit() {
        if (!over) {
            dust = 3.5F;
            slow = Math.max(slow, 1.2F);
        }
    }

    private void say(String s) {
        pop = s;
        popT = 1.1F;
    }

    // ------------------------------------------------------------------ шаг
    void tick(float dt) {
        popT -= dt;
        if (countdown > 0) {
            countdown -= dt;
            return;
        }
        if (over) {
            overT += dt;
            if (caught) {
                vacuumGap = Math.max(0.0F, vacuumGap - dt * 6.0F);
            }
            return;
        }
        time += dt;
        danger = Math.max(0, danger - dt);
        stumble = Math.max(0, stumble - dt);
        invuln = Math.max(0, invuln - dt);
        slow = Math.max(0, slow - dt);
        dust = Math.max(0, dust - dt);
        magnet = Math.max(0, magnet - dt);
        doubleT = Math.max(0, doubleT - dt);
        turboT = Math.max(0, turboT - dt);
        slide = Math.max(0, slide - dt);
        board = Math.max(0, board - dt);
        yarnT = Math.max(0, yarnT - dt);
        slowT = Math.max(0, slowT - dt);
        if (yarnT > 0) {
            danger = 0;
        }
        comboT -= dt;
        if (comboT <= 0) {
            combo = 0;
        }
        float v = RunTrack.speedAt(z, level);
        if (slow > 0) {
            v *= 0.62F;
        }
        if (turboT > 0) {
            v *= 1.55F;
        }
        if (rocket > 0) {
            v *= 1.3F;
        }
        if (board > 0) {
            v *= 1.08F;
        }
        if (slowT > 0) {
            v *= 0.6F;
        }
        speed += (v - speed) * Math.min(1.0F, dt * 4.0F);
        float wantGap = yarnT > 0 ? 14.0F : danger > 0 || time < 1.6F ? 2.3F : bossT > 0 ? 3.2F : dust > 0 ? 3.0F : 9.0F;
        vacuumGap += (wantGap - vacuumGap) * Math.min(1.0F, dt * (wantGap < vacuumGap ? 5.0F : 1.2F));

        float oz = z;
        z += speed * dt;
        run += speed * dt * 1.35F;
        track.ensure(z + 90);
        float tx = RunTrack.laneX(lane);
        float dx = tx - x;
        float step = 13.0F * dt;
        x = Math.abs(dx) <= step ? tx : x + Math.signum(dx) * step;

        // высота
        if (rocket > 0) {
            rocket -= dt;
            y += (3.4F - y) * Math.min(1.0F, dt * 6.0F);
            vy = 0;
            grounded = false;
            if (rocket <= 0) {
                invuln = Math.max(invuln, 1.8F);
            }
        } else {
            float floor = floorAt(lane, z, y);
            if (jumpQueued) {
                if (grounded) {
                    vy = board > 0 ? 9.6F : 8.3F;
                    grounded = false;
                    slide = 0;
                    jumpQueued = false;
                    events |= E_JUMP;
                } else {
                    jumpBuffer -= dt;
                    jumpQueued = jumpBuffer > 0;
                }
            }
            if (grounded && floor >= y - 0.35F) {
                y = floor;
                vy = 0;
            } else {
                grounded = false;
                vy -= 23.0F * dt;
                y += vy * dt;
                if (y <= floor && vy <= 0) {
                    y = floor;
                    vy = 0;
                    grounded = true;
                    events |= E_LAND;
                }
            }
        }
        boss(dt);
        secret(dt);
        obstacles(oz);
        if (secretQueued) {
            secretQueued = false;
            enterSecret();
        }
        items();
        scoreF += speed * dt * (doubleT > 0 ? 2 : 1) * (slowT > 0 ? 1.5F : 1.0F) * (1.0F + Math.min(10, combo) * 0.1F);
        score = (int) scoreF + fish * 10;
        if (((int) (z / 100)) != ((int) (oz / 100))) {
            track.trim(z - 20);
        }
        goals();
    }

    /** Высота опоры под точкой: земля, трап или крыша вагона (если уже достаточно высоко). */
    float floorAt(int l, float at, float height) {
        float floor = 0;
        for (RunTrack.Obstacle o : track.obstacles) {
            if (o.kind != RunTrack.TRAIN || o.lane != l || smashed.get(o.id)) {
                continue;
            }
            float s = o.start(z);
            if (o.ramp && at >= s - RunTrack.RAMP && at < s) {
                floor = Math.max(floor, RunTrack.ROOF * (at - (s - RunTrack.RAMP)) / RunTrack.RAMP);
            } else if (at >= s - 0.2F && at <= s + o.len && height >= RunTrack.ROOF - 0.45F) {
                floor = Math.max(floor, RunTrack.ROOF);
            }
        }
        return floor;
    }

    private void obstacles(float oz) {
        if (rocket > 0) {
            return;
        }
        float top = y + (slide > 0 ? 0.55F : 1.15F);
        for (RunTrack.Obstacle o : track.obstacles) {
            if (smashed.get(o.id) || Math.abs(x - RunTrack.laneX(o.lane)) > 0.95F) {
                continue;
            }
            float s = o.start(z);
            float e = s + o.len;
            if (z + 0.3F < s || z - 0.3F > e) {
                if (z - 0.3F > e && e > oz - 1.5F && !passed.get(o.id) && o.lane == lane && invuln <= 0) {
                    passed.set(o.id);
                    // проскочил над или под — комбо растёт
                    if (o.kind == RunTrack.BARRIER || o.kind == RunTrack.BAR) {
                        combo++;
                        comboT = 4.0F;
                        events |= E_NEAR;
                        if (combo >= 3) {
                            say("combo");
                        }
                    }
                }
                continue;
            }
            if (o.kind == RunTrack.GATE) {
                if (o.lane == lane && y < 1.6F) {
                    smashed.set(o.id);
                    // дорожка перестраивается после проверки столкновений, не посреди обхода списка
                    secretQueued = true;
                }
                continue;
            }
            boolean hit = switch (o.kind) {
                case RunTrack.BARRIER -> y < 0.7F;
                case RunTrack.BAR -> top > 0.82F && y < 2.1F;
                case RunTrack.BLOCK -> y < 2.0F;
                case RunTrack.PILE -> y < 0.72F;
                case RunTrack.ROLLER -> y < 0.78F;
                case RunTrack.DUSTWALL -> y < 2.4F;
                default -> y < RunTrack.ROOF - 0.45F && floorAt(o.lane, z, y) < y + 0.4F;
            };
            if (!hit) {
                continue;
            }
            if (turboT > 0 && o.kind != RunTrack.DUSTWALL) {
                smashed.set(o.id);
                events |= E_SMASH;
                scoreF += 25;
                continue;
            }
            if (invuln > 0) {
                continue;
            }
            if (bossT > 0) {
                bossHits++;
            }
            if (board > 0) {
                // скейт принимает удар на себя и ломается
                board = 0;
                invuln = 1.4F;
                smashed.set(o.id);
                events |= E_SHIELD;
                say("board_broke");
                return;
            }
            // въехал сбоку при смене полосы — отскок назад; в лоб — удар
            boolean side = Math.abs(x - RunTrack.laneX(o.lane)) > 0.3F && oz + 0.3F >= s && lane == o.lane && fromLane != lane;
            if (shield) {
                shield = false;
                invuln = 1.3F;
                smashed.set(o.id);
                events |= E_SHIELD;
                return;
            }
            if (side) {
                lane = fromLane;
                bump(false);
            } else {
                smashed.set(o.id);
                bump(o.kind == RunTrack.BLOCK || o.kind == RunTrack.TRAIN);
            }
            return;
        }
    }

    private void bump(boolean hard) {
        combo = 0;
        invuln = 1.1F;
        stumble = 0.6F;
        turbo = Math.max(0, turbo - 8);
        if (mode == RACE || mode == FRENZY) {
            slow = hard ? 1.7F : 1.0F;
            int drop = Math.min(fish, mode == FRENZY ? 6 : 0);
            fish -= drop;
            lost += drop;
            danger = 3.0F;
            events |= hard ? E_CRASH : E_BUMP;
            return;
        }
        if (yarnT > 0) {
            // пылесос занят клубком: спотыкание не страшно
            slow = hard ? 0.8F : 0.4F;
            events |= hard ? E_CRASH : E_BUMP;
            return;
        }
        // лобовой удар на «сложно» и повторное спотыкание — пылесос догнал
        if (danger > 0 || hard && level == 2) {
            lose(true);
            return;
        }
        danger = hard ? CAUGHT_WINDOW + 2 : CAUGHT_WINDOW;
        slow = hard ? 1.2F : 0.5F;
        events |= hard ? E_CRASH : E_BUMP;
        say("watch");
    }

    private void items() {
        for (RunTrack.Item c : track.items) {
            if (c.z < z - 1.2F || c.z > z + 9.0F || taken.get(c.id)) {
                continue;
            }
            float ix = RunTrack.laneX(c.lane);
            boolean near = Math.abs(c.z - z) < 0.75F && Math.abs(ix - x) < 0.8F && c.y > y - 0.45F && c.y < y + (slide > 0 ? 0.9F : 1.6F);
            boolean pulled = (c.kind == RunTrack.COIN || c.kind == RunTrack.GOLD) && (magnet > 0 || rocket > 0) && c.z - z < 6.0F && c.z - z > -0.8F;
            if (!near && !pulled) {
                continue;
            }
            taken.set(c.id);
            switch (c.kind) {
                case RunTrack.COIN -> {
                    fish += doubleT > 0 ? 2 : 1;
                    turbo = Math.min(TURBO_NEED, turbo + 1);
                    events |= E_COIN;
                    continue;
                }
                case RunTrack.MAGNET -> {
                    magnet = 7.0F + ups[0] * 2.0F;
                    say("magnet");
                }
                case RunTrack.SHIELD -> {
                    shield = true;
                    turbo = Math.min(TURBO_NEED, turbo + ups[1] * 5);
                    say("shield");
                }
                case RunTrack.ROCKET -> {
                    rocket = 3.5F + ups[2] * 1.2F;
                    slide = 0;
                    // воздушная дорожка из рыбок
                    say("rocket");
                }
                case RunTrack.DOUBLE -> {
                    doubleT = 9.0F;
                    say("double");
                }
                case RunTrack.GOLD -> {
                    fish += doubleT > 0 ? 10 : 5;
                    gold++;
                    turbo = Math.min(TURBO_NEED, turbo + 3);
                    events |= E_GOLD;
                    continue;
                }
                case RunTrack.CHEST -> {
                    chests++;
                    events |= E_CHEST;
                    say("chest");
                }
                case RunTrack.BOARD -> {
                    board = 15.0F;
                    say("board");
                }
                case RunTrack.YARN -> {
                    yarnT = 8.0F;
                    danger = 0;
                    shots.clear();
                    say("yarn");
                }
                case RunTrack.SLOWMO -> {
                    slowT = 6.0F;
                    say("slowmo");
                }
                default -> {
                    if (mode == RACE) {
                        socks = Math.min(3, socks + 1);
                        say("sock");
                    } else {
                        danger = 0;
                        vacuumGap = 9.0F;
                        say("clean");
                    }
                }
            }
            events |= E_BONUS;
        }
    }

    // ------------------------------------------------------------------ босс
    private void boss(float dt) {
        if (!track.special) {
            return;
        }
        if (bossT <= 0 && z >= RunTrack.bossStart(bossNo + 1) && z < RunTrack.bossStart(bossNo + 1) + 30) {
            bossNo++;
            bossT = RunTrack.BOSS_LEN / Math.max(8.0F, speed) + 0.5F;
            bossHits = 0;
            shotT = 1.6F;
            attackNo = 0;
            events |= E_BOSS;
            say("boss");
        }
        // клубки катятся навстречу
        for (RunTrack.Obstacle o : track.obstacles) {
            if (o.kind == RunTrack.ROLLER && !smashed.get(o.id)) {
                o.z -= 7.0F * dt;
            }
        }
        // летящие снаряды
        for (int i = shots.size() - 1; i >= 0; i--) {
            Shot sh = shots.get(i);
            sh.t -= dt;
            if (sh.t <= 0) {
                shots.remove(i);
                land(sh);
            }
        }
        if (bossT <= 0) {
            return;
        }
        bossT -= dt;
        if (bossT <= 0) {
            bossT = 0;
            shots.clear();
            bossesBeaten++;
            fish += 25 + bossNo * 10;
            chests++;
            if (bossHits == 0) {
                perfectBosses++;
                scoreF += 500 * bossNo;
            }
            events |= E_BOSS_END | E_CHEST;
            say(bossHits == 0 ? "boss_perfect" : "boss_win");
            return;
        }
        if (yarnT > 0 || over) {
            return;
        }
        shotT -= dt;
        if (shotT > 0 || bossT < 1.6F) {
            return;
        }
        float gapT = Math.max(0.75F, 1.45F - bossNo * 0.12F - level * 0.1F);
        shotT = gapT;
        attackNo++;
        int pattern = attackNo % 4 == 0 ? 2 : rnd.nextFloat() < 0.4F + bossNo * 0.05F ? 1 : 0;
        // стена пыли только внутри зоны босса: там нет обычных препятствий, третья полоса точно свободна
        float zoneEnd = RunTrack.bossStart(bossNo) + RunTrack.BOSS_LEN;
        if (pattern == 2 && z + speed * 2.0F + 8.0F > zoneEnd) {
            pattern = 0;
        }
        if (pattern == 0) {
            // носок с неба: чаще в полосу игрока
            Shot sh = new Shot();
            sh.kind = RunTrack.PILE;
            sh.lane = rnd.nextFloat() < 0.65F ? lane : rnd.nextInt(3);
            sh.total = 1.05F;
            sh.t = sh.total;
            sh.z = z + speed * 1.3F;
            shots.add(sh);
        } else if (pattern == 1) {
            Shot sh = new Shot();
            sh.kind = RunTrack.ROLLER;
            sh.lane = rnd.nextFloat() < 0.5F ? lane : rnd.nextInt(3);
            sh.total = 0.8F;
            sh.t = sh.total;
            sh.z = z + speed * 2.2F + 14.0F;
            shots.add(sh);
        } else {
            // стена пыли на две полосы, третья свободна
            Shot sh = new Shot();
            sh.kind = RunTrack.DUSTWALL;
            int free = rnd.nextInt(3);
            sh.lane = (free + 1) % 3;
            sh.lane2 = (free + 2) % 3;
            sh.total = 1.2F;
            sh.t = sh.total;
            sh.z = z + speed * 2.0F + 6.0F;
            shots.add(sh);
        }
        events |= E_SHOT;
    }

    private void land(Shot sh) {
        // снаряд не падает на арку, на трап и прямо под ноги, если котик уже рядом
        if (sh.z < z + 1.5F) {
            sh.z = z + 1.5F;
        }
        track.spawn(sh.kind, sh.lane, sh.z, sh.kind == RunTrack.DUSTWALL ? 1.0F : 0.6F);
        if (sh.lane2 >= 0) {
            track.spawn(sh.kind, sh.lane2, sh.z, 1.0F);
        }
        events |= E_LANDED;
    }

    // ------------------------------------------------------------------ секретный проход
    private void enterSecret() {
        if (secretT > 0) {
            return;
        }
        secretT = SECRET_TIME;
        secrets++;
        secretFrom = z;
        secretTo = z + Math.max(10.0F, speed) * SECRET_TIME;
        track.makeCalm(z + 1.0F, secretTo + 6.0F);
        // дорожка из рыбок змейкой и золотые рыбки
        int k = 0;
        for (float at = z + 5.0F; at < secretTo - 8.0F; at += 1.4F, k++) {
            int l = (int) Math.floor(1.5 + 1.49 * Math.sin(k * 0.35));
            l = Math.max(0, Math.min(2, l));
            track.spawnItem(k % 7 == 3 ? RunTrack.GOLD : RunTrack.COIN, l, at, 0.6F);
            if (k % 9 == 5) {
                track.spawnItem(RunTrack.GOLD, (l + 1 + rnd.nextInt(2)) % 3, at, 0.6F);
            }
        }
        track.spawnItem(RunTrack.CHEST, 1, secretTo - 4.0F, 0.7F);
        events |= E_SECRET;
        say("secret");
    }

    private void secret(float dt) {
        if (secretT > 0) {
            secretT -= dt;
            if (z > secretTo) {
                secretT = 0;
            }
        }
    }

    /** Котик сейчас в секретном проходе (для картинки). */
    boolean inSecret(float at) {
        return secretFrom >= 0 && at >= secretFrom && at <= secretTo + 4.0F;
    }

    private void goals() {
        if (mode == MISSION && z >= missionDistance(mission) && fish >= missionFish(mission)) {
            finish(true);
        } else if (mode == MISSION && z >= missionDistance(mission) * 1.8F) {
            // дистанции хватит с запасом — рыбок мало
            finish(false);
        } else if (mode == FRENZY && time >= FRENZY_TIME) {
            finish(true);
        } else if (mode == RACE && z >= RACE_LENGTH) {
            finishTime = time;
            finish(true);
        }
    }

    private void finish(boolean ok) {
        over = true;
        success = ok;
        events |= E_FINISH;
    }

    void lose(boolean byVacuum) {
        over = true;
        success = false;
        caught = byVacuum;
        stumble = 1.0F;
        events |= E_CAUGHT;
    }
}
