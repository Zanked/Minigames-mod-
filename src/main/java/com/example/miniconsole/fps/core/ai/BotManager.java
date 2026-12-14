package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.game.GameEvent;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.nav.NavGrid;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Управляет всеми ботами матча: команды, слух, рация, приказы игрока, чат. */
public final class BotManager implements Match.Controller {
    public final Match m;
    public final NavGrid nav;
    public final Throws throwsSolver;
    public final List<BotBrain> brains = new ArrayList<>();
    public final TeamAI blue, red;
    final Random rng;
    /** Сколько строк чата добавлено за матч (для интерфейса). */
    public int chatTotal;
    private final List<ChatLine> pending = new ArrayList<>();
    /** Лента рации/чата для интерфейса. */
    public final List<ChatLine> chat = new ArrayList<>();

    public record ChatLine(float time, int player, Team.Squad squad, String name, String text, boolean radio) {}

    public BotManager(Match m, NavGrid nav, long seed) {
        this.m = m;
        this.nav = nav;
        this.rng = new Random(seed);
        this.throwsSolver = new Throws(m.map.world);
        blue = new TeamAI(m, Team.Squad.BLUE, rng);
        red = new TeamAI(m, Team.Squad.RED, rng);
        for (Player p : m.players) {
            if (!p.bot) continue;
            TeamAI t = team(p.squad);
            BotBrain b = new BotBrain(m, p, nav, t, this, new Random(seed * 31 + p.id));
            brains.add(b);
            t.bots.add(b);
        }
    }

    public TeamAI team(Team.Squad s) {
        return s == Team.Squad.BLUE ? blue : red;
    }

    @Override
    public void onRoundStart() {
        blue.onRoundStart();
        red.onRoundStart();
        int kb = 0, kr = 0;
        for (BotBrain b : brains) b.onRoundStart(b.p.squad == Team.Squad.BLUE ? kb++ : kr++);
    }

    private float teamTimer;

    @Override
    public void update(float dt) {
        for (int i = 0; i < pending.size(); i++) {
            ChatLine c = pending.get(i);
            if (c.time() > m.time) continue;
            pending.remove(i--);
            Player p = m.byId(c.player());
            if (p == null) continue;
            addChat(new ChatLine(m.time, c.player(), p.squad, p.name, c.text(), false));
            GameEvent ev = m.event(GameEvent.Type.CHAT, p.x, p.y, p.z, p.id);
            ev.data = c.text();
        }
        teamTimer -= dt;
        if (teamTimer <= 0) {
            teamTimer = 0.25f;
            blue.update();
            red.update();
            updateDanger();
        }
        for (BotBrain b : brains) b.update(m.inputs[b.p.id], dt);
    }

    /** Огонь — дорогая клетка для путей. */
    private void updateDanger() {
        nav.clearExtra();
        for (var f : m.nades.fires) {
            if (!f.active) continue;
            float r = f.radius() + 0.6f;
            for (int dx = (int) -r; dx <= r; dx++) {
                for (int dz = (int) -r; dz <= r; dz++) {
                    int c = nav.index(f.x + dx, f.z + dz);
                    if (c >= 0 && dx * dx + dz * dz <= r * r) nav.extra[c] = 25;
                }
            }
        }
    }

    @Override
    public void onEvent(GameEvent e) {
        switch (e.type) {
            case KILL -> {
                Player v = m.byId(e.player), k = m.byId(e.other);
                for (BotBrain b : brains) {
                    if (v != null && b.p.squad == v.squad && b.p != v) b.teammateDied(v, k);
                }
                // реакция в чате: похвала за убийство товарищем
                if (k != null && v != null && k.squad != v.squad && rng.nextFloat() < 0.12f) {
                    for (BotBrain b : brains) {
                        if (b.p != k && b.p.squad == k.squad && b.p.alive) {
                            b.radio(rng.nextBoolean() ? Radio.NICE : Radio.WP, null, 0.8f);
                            break;
                        }
                    }
                }
                if (m.cfg.mode == Mode.COMPETITIVE && v != null && m.alive(v.side) == 1) {
                    for (BotBrain b : brains) if (b.p.alive && b.p.side == v.side) b.radio(Radio.LAST, null, 0.5f);
                }
                if (v != null && v.hasBomb) {
                    for (BotBrain b : brains) if (b.p.alive && b.p.side == Team.T) {
                        var z = m.map.zoneAt(v.x, v.z);
                        b.radio(Radio.BOMB_DOWN, z == null ? null : z.name(m.cfg.russian), 0.9f);
                        break;
                    }
                }
            }
            case HIT -> {
                Player v = m.byId(e.player), a = m.byId(e.other);
                for (BotBrain b : brains) if (b.p == v) b.onDamaged(a);
            }
            case BOMB_PLANTED -> {
                for (BotBrain b : brains) if (b.p.alive && b.p.side == Team.T) {
                    b.radio(Radio.PLANTED, String.valueOf((char) e.a), 1f);
                    break;
                }
            }
            case FOOTSTEP, SHOT, RELOAD, LAND, JUMP, BOMB_PLANT_START, BOMB_DEFUSE_START, GRENADE_BOUNCE, KNIFE_SWING -> {
                for (BotBrain b : brains) {
                    if (b.p.id == e.player || !b.p.alive) continue;
                    if (MathUtil.dist2(b.p.x, b.p.z, e.x, e.z) > 115) continue;
                    b.hear(e);
                }
            }
            case ROUND_END -> {
                if (e.a >= 0) BotTalk.roundEnd(this, Team.values()[e.a]);
            }
            default -> { }
        }
    }

    private void addChat(ChatLine c) {
        chat.add(c);
        chatTotal++;
        if (chat.size() > 300) chat.remove(0);
    }

    /** Реплика бота в чат (с задержкой, как будто печатает). */
    public void botSay(Player p, String text, float delay) {
        pending.add(new ChatLine(m.time + delay, p.id, p.squad, p.name, text, false));
    }

    void say(Player p, Radio r, String arg) {
        String text = r.text(m.cfg.russian, arg);
        addChat(new ChatLine(m.time, p.id, p.squad, p.name, text, true));
        GameEvent ev = m.event(GameEvent.Type.RADIO, p.x, p.y, p.z, p.id);
        ev.data = text;
    }

    /** Команда игрока по рации. */
    public void humanRadio(Player h, Radio r) {
        say(h, r, r == Radio.ENEMY_SPOTTED || r == Radio.NEED_BACKUP || r == Radio.CLEAR || r == Radio.IN_POSITION || r == Radio.REPORTING
                ? zoneName(h) : null);
        boolean ok = applyOrder(h, r);
        TeamAI t = team(h.squad);
        if (ok || r.menu == 0 || r.menu == 2) {
            // ответ живого товарища с задержкой
            for (BotBrain b : t.bots) {
                if (!b.p.alive) continue;
                b.radioCooldown = 0;
                b.radio(r == Radio.NEGATIVE ? Radio.AFFIRM : Radio.AFFIRM, null, 1f);
                break;
            }
        }
    }

    /** Применить приказ игрока к ботам его команды. Возвращает true, если это был приказ. */
    boolean applyOrder(Player h, Radio r) {
        TeamAI t = team(h.squad);
        boolean ok = true;
        switch (r) {
            case FOLLOW_ME -> order(t, TeamAI.Order.FOLLOW, h);
            case COVER_ME -> order(t, TeamAI.Order.COVER, h);
            case HOLD -> order(t, TeamAI.Order.HOLD, h);
            case REGROUP -> order(t, TeamAI.Order.REGROUP, h);
            case FALL_BACK -> order(t, TeamAI.Order.FALL_BACK, h);
            case STORM -> {
                order(t, TeamAI.Order.STORM, h);
                t.executeNow = true;
                t.order = TeamAI.Order.NONE;
            }
            case GO_A, GO_B -> {
                char site = r == Radio.GO_A ? 'A' : 'B';
                t.order = TeamAI.Order.NONE;
                if (m.sideOf(h.squad) == Team.T) {
                    t.target = site;
                    t.plan = site == 'A' ? TeamAI.Plan.EXEC_A : TeamAI.Plan.EXEC_B;
                    for (BotBrain b : t.bots) b.route = null;
                    t.executeNow = true;
                } else {
                    t.target = site;
                    t.rotateAt = 0;
                    t.forcedStack = 0;
                }
            }
            case STACK_A, STACK_B -> {
                char site = r == Radio.STACK_A ? 'A' : 'B';
                t.forcedStack = site;
                t.target = site;
                t.rotateAt = 0;
                if (m.sideOf(h.squad) == Team.T) t.forcedPlan = site == 'A' ? TeamAI.Plan.EXEC_A : TeamAI.Plan.EXEC_B;
            }
            case ECO -> t.forcedBuy = TeamAI.Buy.ECO;
            case FULL_BUY -> t.forcedBuy = TeamAI.Buy.FULL;
            case SPLIT -> t.forcedPlan = TeamAI.Plan.SPLIT_B;
            case RUSH -> t.forcedPlan = rng.nextBoolean() ? TeamAI.Plan.RUSH_A : TeamAI.Plan.RUSH_B;
            case DEFAULT_PLAY -> {
                t.forcedPlan = TeamAI.Plan.DEFAULT;
                t.forcedStack = 0;
            }
            case NEED_BACKUP -> {
                for (BotBrain b : t.bots) {
                    if (!b.p.alive || MathUtil.dist2(b.p.x, b.p.z, h.x, h.z) > 45) continue;
                    b.investigateX = h.x;
                    b.investigateZ = h.z;
                    b.investigateUntil = m.time + 12;
                }
            }
            default -> ok = false;
        }
        return ok;
    }

    private void order(TeamAI t, TeamAI.Order o, Player h) {
        t.order = o;
        t.orderBy = h.id;
        t.orderTime = m.time;
        t.orderX = h.x;
        t.orderZ = h.z;
        for (BotBrain b : t.bots) b.path.clear();
    }

    private String zoneName(Player p) {
        var z = m.map.zoneAt(p.x, p.z);
        return z == null ? "?" : z.name(m.cfg.russian);
    }

    /** Сообщение игрока в чат: боты иногда отвечают. */
    public void humanChat(Player h, String text) {
        addChat(new ChatLine(m.time, h.id, h.squad, h.name, text, false));
        BotTalk.respond(this, h, text);
    }

    public String debug() {
        StringBuilder sb = new StringBuilder();
        for (BotBrain b : brains) sb.append("  ").append(b.debug()).append('\n');
        return sb.toString();
    }
}
