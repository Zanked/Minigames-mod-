package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.map.MapData;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Командный «мозг»: план на раунд для атаки (выход на точку, раш, сплит, игра от информации, финт),
 * расстановка защиты по точкам, ротации по информации, ретейк после закладки, общая экономика.
 * Знает только то, что видели и слышали боты своей команды (без «волхака»).
 */
public final class TeamAI {
    public enum Plan { EXEC_A, EXEC_B, RUSH_A, RUSH_B, SPLIT_B, DEFAULT, FAKE_A_B, HUNT }

    public enum Buy { PISTOL, ECO, FORCE, FULL }

    /** Маршрут — точки (x, z) в порядке прохода. */
    public static final class Route {
        public final String name;
        public final float[][] pts;
        public final float[] stage; // где ждать сигнала (x, z) или null
        public final char site;

        Route(String name, char site, float[] stage, float[]... pts) {
            this.name = name;
            this.site = site;
            this.stage = stage;
            this.pts = pts;
        }
    }

    // маршруты атаки по «Оазису»
    static final Route LONG_A = new Route("long", 'A', new float[]{91, 99}, new float[]{86, 108}, new float[]{91, 99}, new float[]{97, 74}, new float[]{95, 53}, new float[]{97, 40}, new float[]{95, 24});
    static final Route SHORT_A = new Route("cat", 'A', new float[]{69, 55}, new float[]{56, 97}, new float[]{56, 64}, new float[]{63, 61}, new float[]{69, 55}, new float[]{69, 41}, new float[]{78, 35}, new float[]{90, 24});
    static final Route MID_LURK = new Route("mid", 'A', null, new float[]{56, 97}, new float[]{56, 80}, new float[]{56, 66});
    static final Route TUNNELS_B = new Route("tunnels", 'B', new float[]{16, 70}, new float[]{30, 106}, new float[]{22, 90}, new float[]{16, 70}, new float[]{17, 58}, new float[]{17, 47}, new float[]{20, 30});
    static final Route LOWER_B = new Route("lower", 'B', new float[]{21, 70}, new float[]{56, 97}, new float[]{56, 72}, new float[]{40, 70.5f}, new float[]{21, 70}, new float[]{17, 56}, new float[]{17, 46}, new float[]{25, 30});
    static final Route DOORS_B = new Route("bdoors", 'B', new float[]{50, 34}, new float[]{56, 97}, new float[]{56, 60}, new float[]{56, 46}, new float[]{50, 34}, new float[]{44, 26}, new float[]{30, 26});

    private final Match m;
    public final Team.Squad squad;
    private final Random rng;
    public Plan plan = Plan.DEFAULT;
    public Buy buy = Buy.FULL;
    public char target = 'A';
    public boolean executeNow;
    public float executeAt;
    public boolean committed;
    /** Информация команды о врагах (общая доска). */
    public final float[] infoX = new float[16], infoZ = new float[16], infoTime = new float[16];
    public final boolean[] infoSeen = new boolean[16];
    public Order order = Order.NONE;
    public float orderX, orderZ, orderTime;
    public int orderBy = -1;
    public Buy forcedBuy;
    public Plan forcedPlan;
    public char forcedStack;
    public float rotateAt = -1;
    public char rotateTo;
    public final List<BotBrain> bots = new ArrayList<>();

    public enum Order { NONE, FOLLOW, HOLD, REGROUP, STORM, FALL_BACK, COVER }

    public TeamAI(Match m, Team.Squad squad, Random rng) {
        this.m = m;
        this.squad = squad;
        this.rng = rng;
        java.util.Arrays.fill(infoTime, -100);
    }

    public Team side() {
        return m.sideOf(squad);
    }

    public BotSkill skill() {
        return BotSkill.of(m.cfg.difficulty);
    }

    // ================================================================== информация

    public void report(Player enemy, float x, float z, boolean seen) {
        infoX[enemy.id] = x;
        infoZ[enemy.id] = z;
        infoTime[enemy.id] = m.time;
        infoSeen[enemy.id] = seen;
    }

    /** Сколько врагов недавно замечено рядом с точкой. */
    public int enemiesNear(float x, float z, float r, float maxAge) {
        int n = 0;
        for (Player p : m.players) {
            if (!p.alive || p.squad == squad || m.time - infoTime[p.id] > maxAge) continue;
            if (MathUtil.dist2(infoX[p.id], infoZ[p.id], x, z) < r) n++;
        }
        return n;
    }

    // ================================================================== начало раунда

    public void onRoundStart() {
        executeNow = false;
        committed = false;
        rotateAt = -1;
        java.util.Arrays.fill(infoTime, -100);
        if (order != Order.HOLD && order != Order.FOLLOW) order = Order.NONE;
        if (m.cfg.mode != Mode.COMPETITIVE) {
            plan = Plan.HUNT;
            return;
        }
        decideBuy();
        BotSkill sk = skill();
        if (side() == Team.T) {
            Plan[] choices = sk == BotSkill.EASY ? new Plan[]{Plan.RUSH_A, Plan.RUSH_B, Plan.EXEC_A, Plan.EXEC_B}
                    : new Plan[]{Plan.EXEC_A, Plan.EXEC_B, Plan.SPLIT_B, Plan.DEFAULT, Plan.RUSH_B, Plan.DEFAULT, Plan.EXEC_A};
            plan = choices[rng.nextInt(choices.length)];
            if (buy == Buy.ECO && rng.nextFloat() < 0.6f) plan = rng.nextBoolean() ? Plan.RUSH_B : Plan.RUSH_A;
            if (rng.nextFloat() < sk.fake) plan = Plan.FAKE_A_B;
            if (forcedPlan != null) {
                plan = forcedPlan;
                forcedPlan = null;
            }
            target = switch (plan) {
                case EXEC_A, RUSH_A -> 'A';
                case EXEC_B, RUSH_B, SPLIT_B, FAKE_A_B -> 'B';
                default -> rng.nextBoolean() ? 'A' : 'B';
            };
            boolean rush = plan == Plan.RUSH_A || plan == Plan.RUSH_B;
            executeAt = rush ? Match.ROUND_TIME : Match.ROUND_TIME - (plan == Plan.DEFAULT ? 45 + rng.nextInt(20) : 22 + rng.nextInt(18));
        } else {
            plan = Plan.DEFAULT;
            target = forcedStack != 0 ? forcedStack : 0;
        }
    }

    private void decideBuy() {
        List<Player> mine = new ArrayList<>();
        int total = 0;
        for (Player p : m.players) if (p.squad == squad) {
            mine.add(p);
            total += p.money;
        }
        int avg = mine.isEmpty() ? 0 : total / mine.size();
        boolean pistol = m.round == 1 || m.round == m.halfRound() + 1;
        boolean last = m.round == m.halfRound() || Math.max(m.scoreBlue, m.scoreRed) == m.cfg.roundsToWin - 1;
        if (pistol) buy = Buy.PISTOL;
        else if (avg >= 3900) buy = Buy.FULL;
        else if (last || avg >= 2700) buy = Buy.FORCE;
        else buy = skill() == BotSkill.EASY ? Buy.FORCE : Buy.ECO;
        if (forcedBuy != null) {
            buy = forcedBuy;
            forcedBuy = null;
        }
    }

    // ================================================================== в течение раунда

    public void update() {
        if (m.cfg.mode != Mode.COMPETITIVE || m.phase != Match.Phase.LIVE) return;
        Team side = side();
        if (side == Team.T) {
            if (!executeNow) {
                boolean allStaged = true;
                int aliveBots = 0;
                for (BotBrain b : bots) {
                    if (!b.p.alive) continue;
                    aliveBots++;
                    if (!b.staged) allStaged = false;
                }
                if (m.roundTime <= executeAt || (allStaged && aliveBots > 0 && m.roundTime < Match.ROUND_TIME - 12) || order == Order.STORM) {
                    executeNow = true;
                    if (plan == Plan.DEFAULT) {
                        // собираемся туда, где меньше врагов по информации
                        int a = enemiesNear(95, 20, 22, 25), b = enemiesNear(20, 28, 22, 25);
                        target = a < b ? 'A' : b < a ? 'B' : target;
                    }
                    if (plan == Plan.FAKE_A_B) target = 'B';
                    say(Radio.GO_GO, null);
                }
            }
        } else {
            // защита: ротация на точку, где замечено много врагов
            if (m.bombPlanted) {
                target = m.bombSite;
                return;
            }
            int a = enemiesNear(95, 30, 30, 8), b = enemiesNear(20, 40, 30, 8);
            float sk = skill().teamwork;
            if (rotateAt < 0) {
                if (b >= 2 && b > a) {
                    rotateTo = 'B';
                    rotateAt = m.time + (1.2f - sk) * 4f;
                } else if (a >= 2 && a > b) {
                    rotateTo = 'A';
                    rotateAt = m.time + (1.2f - sk) * 4f;
                }
            }
            if (rotateAt > 0 && m.time >= rotateAt) {
                target = rotateTo;
                rotateAt = 0;
            }
        }
    }

    public MapData.Site site(char c) {
        return c == 'A' ? m.map.siteA : m.map.siteB;
    }

    /** Назначить маршрут атакующему боту по плану и его номеру в команде. */
    public Route routeFor(int k) {
        return switch (plan) {
            case EXEC_A -> k % 5 == 0 || k % 5 == 3 ? SHORT_A : k % 5 == 4 ? MID_LURK : LONG_A;
            case RUSH_A -> LONG_A;
            case EXEC_B, FAKE_A_B -> k % 5 == 4 ? LOWER_B : TUNNELS_B;
            case RUSH_B -> TUNNELS_B;
            case SPLIT_B -> k % 5 >= 3 ? LOWER_B : TUNNELS_B;
            case DEFAULT -> switch (k % 5) {
                case 0 -> LONG_A;
                case 1 -> TUNNELS_B;
                case 2 -> MID_LURK;
                case 3 -> LOWER_B;
                default -> SHORT_A;
            };
            case HUNT -> MID_LURK;
        };
    }

    /** Точка защиты для бота k: {x, z, lookX, lookZ}. */
    public float[] holdFor(int k) {
        MapData map = m.map;
        if (target != 0 && (rotateAt == 0 || forcedStack != 0 || m.bombPlanted)) {
            MapData.Site s = site(target);
            return s.holds.get(k % s.holds.size());
        }
        // базовая расстановка 2-1-2
        return switch (k % 5) {
            case 0 -> map.siteA.holds.get(0);
            case 1 -> map.siteA.holds.get(2);
            case 2 -> new float[]{56, 33, 56, 70};
            case 3 -> map.siteB.holds.get(0);
            default -> map.siteB.holds.get(2);
        };
    }

    public void say(Radio r, String arg) {
        BotBrain speaker = null;
        for (BotBrain b : bots) if (b.p.alive) { speaker = b; break; }
        if (speaker != null) speaker.radio(r, arg, 0.9f);
    }
}
