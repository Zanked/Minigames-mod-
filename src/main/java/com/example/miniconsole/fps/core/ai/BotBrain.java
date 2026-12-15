package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.game.GameEvent;
import com.example.miniconsole.fps.core.game.Input;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.nav.NavGrid;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Бот как живой игрок. Видит только то, что в поле зрения и не за стеной/дымом, слышит шаги и выстрелы,
 * помнит, где был враг. Реакция и наведение «человеческие» (с ошибкой, которая уменьшается при сопровождении),
 * контроль отдачи, стрельба очередями на дальней дистанции, контр-стрейф перед выстрелом.
 * Тактика: план команды, сбор и выход на точку, удержание углов, ротации, ретейк, закладка и разминирование,
 * отход на перезарядку в укрытие, трейды, гранаты по раскидкам, бег с ножом на дальних переходах.
 */
public final class BotBrain {
    public enum Task { IDLE, ROUTE, HOLD, ENGAGE, INVESTIGATE, RETREAT, PLANT, DEFUSE, GET_BOMB, FOLLOW, HUNT, POSTPLANT, RETAKE, GUARD_BOMB }

    final Match m;
    public final Player p;
    final NavGrid nav;
    final TeamAI team;
    final BotManager mgr;
    final BotSkill sk;
    final Random rng;
    final World.Hit hit = new World.Hit();

    public Task task = Task.IDLE;
    float thinkTimer;
    int index;              // номер в команде
    TeamAI.Route route;
    int routeIdx;
    public boolean staged;
    float[] hold;           // x, z, lookX, lookZ
    float holdUntil;

    // память о врагах
    final float[] memX = new float[16], memY = new float[16], memZ = new float[16], memTime = new float[16];
    final boolean[] visible = new boolean[16];
    final float[] spotted = new float[16]; // момент первого обнаружения в текущем контакте
    float perceiveTimer;
    Player target;
    float targetSince;
    int visibleCount;

    // наведение
    float aimYaw, aimPitch;
    float errYaw, errPitch;
    float aimPointRoll;
    boolean aimHead;
    float burstPause;
    int burstShots;
    float strafeTimer;
    int strafeDir = 1;

    // движение
    List<float[]> path = new ArrayList<>();
    int pathIdx;
    int goalCell = -1;
    float repath, stuckTimer, lastX, lastZ;
    float jumpCooldown;
    boolean careful;

    // разное
    float lookAroundTimer;
    float lookYaw, lookPitch;
    float nadeCooldown;
    float radioCooldown;
    float knifeRun;
    float lastHurt;
    Weapon wantSwitch;
    float investigateX, investigateZ, investigateUntil;
    float throwYaw, throwPitch, throwStrength = -1;
    Weapon throwType;
    float throwPhase;

    BotBrain(Match m, Player p, NavGrid nav, TeamAI team, BotManager mgr, Random rng) {
        this.m = m;
        this.p = p;
        this.nav = nav;
        this.team = team;
        this.mgr = mgr;
        this.sk = BotSkill.of(p.difficulty);
        this.rng = rng;
        java.util.Arrays.fill(memTime, -100);
        aimYaw = p.yaw;
    }

    // ================================================================== начало раунда/возрождение

    void onRoundStart(int idx) {
        index = idx;
        task = Task.IDLE;
        path.clear();
        staged = false;
        route = null;
        routeIdx = 0;
        hold = null;
        target = null;
        throwStrength = -1;
        java.util.Arrays.fill(memTime, -100);
        java.util.Arrays.fill(visible, false);
        aimYaw = p.yaw;
        aimPitch = 0;
        thinkTimer = 0.2f + rng.nextFloat() * 0.6f;
        knifeRun = 0;
        if (m.cfg.mode == Mode.COMPETITIVE) BotEconomy.buy(m, this);
    }

    // ================================================================== каждый тик

    void update(Input in, float dt) {
        in.clear();
        if (!p.alive) return;
        perceiveTimer -= dt;
        thinkTimer -= dt;
        nadeCooldown -= dt;
        radioCooldown -= dt;
        jumpCooldown -= dt;
        burstPause -= dt;
        if (perceiveTimer <= 0) {
            perceive();
            perceiveTimer = 0.09f + rng.nextFloat() * 0.04f;
        }
        if (thinkTimer <= 0) {
            think();
            thinkTimer = sk.think * (0.8f + rng.nextFloat() * 0.4f);
        }
        boolean frozen = m.phase == Match.Phase.FREEZE && m.cfg.mode == Mode.COMPETITIVE;
        if (frozen) {
            lookAround(dt, in);
            applyAim(in, dt, 120);
            return;
        }
        act(in, dt);
        if (STATS && in.fire && p.nextAttack <= 0 && p.weapon().gun() && p.cur() != null && p.cur().ammo > 0) TASKSHOTS.merge(task.name() + (throwStrength >= 0 ? "/throw" : ""), 1L, Long::sum);
    }

    // ================================================================== восприятие

    private void perceive() {
        float ex = p.x, ey = p.eyeY(), ez = p.z;
        float vx = MathUtil.dirX(p.yaw, 0), vz = MathUtil.dirZ(p.yaw, 0);
        visibleCount = 0;
        boolean blind = p.flashAmount > 0.8f;
        for (Player o : m.players) {
            if (!o.alive || !p.enemyOf(o)) {
                visible[o.id] = false;
                continue;
            }
            float dx = o.x - ex, dz = o.z - ez;
            float dist = (float) Math.sqrt(dx * dx + dz * dz);
            boolean inFov = dist < 2.2f || (dx * vx + dz * vz) / Math.max(0.01f, dist) > 0.42f;
            boolean was = visible[o.id];
            boolean see = false;
            if (!blind && inFov && dist < 140) {
                float hy = o.y + o.height() - 0.2f, cy = o.y + o.height() * 0.6f;
                boolean hv = m.map.world.clear(ex, ey, ez, o.x, hy, o.z, hit) && !m.smokeBlocks(ex, ey, ez, o.x, hy, o.z);
                boolean bv = m.map.world.clear(ex, ey, ez, o.x, cy, o.z, hit) && !m.smokeBlocks(ex, ey, ez, o.x, cy, o.z);
                headVis[o.id] = hv;
                bodyVis[o.id] = bv;
                see = hv || bv;
                // присевшего вдалеке за низким укрытием заметить сложнее
                if (see && dist > 35 && o.crouch > 0.5f && rng.nextFloat() < 0.35f) see = was;
            }
            visible[o.id] = see;
            if (see) {
                visibleCount++;
                if (!was || m.time - memTime[o.id] > 1.5f) {
                    spotted[o.id] = m.time;
                    if (m.time - team.infoTime[o.id] > 3f) callout(o);
                }
                memX[o.id] = o.x;
                memY[o.id] = o.y;
                memZ[o.id] = o.z;
                memTime[o.id] = m.time;
                team.report(o, o.x, o.z, true);
            }
        }
    }

    private void callout(Player o) {
        if (radioCooldown > 0 || rng.nextFloat() > 0.55f * sk.teamwork + 0.2f) return;
        MapData.Zone z = m.map.zoneAt(o.x, o.z);
        int near = team.enemiesNear(o.x, o.z, 9, 4);
        if (near >= 3) radio(Radio.MANY, z == null ? null : z.name(m.cfg.russian), 1f);
        else radio(Radio.ENEMY_SPOTTED, z == null ? null : z.name(m.cfg.russian), 0.8f);
    }

    /** Звук: шаги, выстрелы, перезарядка, бомба. Позиция с погрешностью, зависящей от расстояния. */
    void hear(GameEvent e) {
        if (!p.alive) return;
        Player src = m.byId(e.player);
        float radius = switch (e.type) {
            case FOOTSTEP -> e.f >= 1f ? 26f : 13f;
            case SHOT -> e.weapon != null && e.weapon.cat == Weapon.Category.SNIPER ? 110f : 70f;
            case RELOAD -> 9f;
            case LAND, JUMP -> 12f;
            case BOMB_PLANT_START, BOMB_DEFUSE_START -> 22f;
            case GRENADE_BOUNCE -> 14f;
            case KNIFE_SWING -> 7f;
            default -> 0f;
        };
        if (radius <= 0 || src == null || !p.enemyOf(src) || !src.alive) return;
        float d = MathUtil.dist(p.x, p.y, p.z, e.x, e.y, e.z);
        if (d > radius) return;
        if (visible[src.id]) return;
        float err = d * 0.12f;
        float hx = e.x + (rng.nextFloat() - 0.5f) * err, hz = e.z + (rng.nextFloat() - 0.5f) * err;
        memX[src.id] = hx;
        memY[src.id] = e.y;
        memZ[src.id] = hz;
        memTime[src.id] = m.time - 0.3f;
        team.report(src, hx, hz, false);
        if (e.type == GameEvent.Type.BOMB_DEFUSE_START && p.side == Team.T) {
            investigateX = m.bombX;
            investigateZ = m.bombZ;
            investigateUntil = m.time + 6;
        }
    }

    void teammateDied(Player mate, Player killer) {
        if (killer == null || !p.alive) return;
        float d = MathUtil.dist2(p.x, p.z, mate.x, mate.z);
        if (d < 18 && rng.nextFloat() < sk.trade) {
            // трейд: знаем, откуда стреляли
            memX[killer.id] = killer.x + (rng.nextFloat() - 0.5f) * 2;
            memY[killer.id] = killer.y;
            memZ[killer.id] = killer.z + (rng.nextFloat() - 0.5f) * 2;
            memTime[killer.id] = m.time;
            investigateX = memX[killer.id];
            investigateZ = memZ[killer.id];
            investigateUntil = m.time + 4f;
        }
    }

    void onDamaged(Player attacker) {
        lastHurt = m.time;
        if (attacker == null) return;
        if (!visible[attacker.id]) {
            // повернуться на звук попадания
            memX[attacker.id] = attacker.x + (rng.nextFloat() - 0.5f) * 3;
            memY[attacker.id] = attacker.y;
            memZ[attacker.id] = attacker.z + (rng.nextFloat() - 0.5f) * 3;
            memTime[attacker.id] = m.time;
        }
    }

    // ================================================================== решения

    private Player bestTarget() {
        Player best = null;
        float bs = 1e9f;
        for (Player o : m.players) {
            if (!visible[o.id] || !o.alive) continue;
            if (m.time - spotted[o.id] < reactionTime(o)) continue;
            float d = MathUtil.dist(p.x, p.y, p.z, o.x, o.y, o.z);
            // слишком далеко для своего оружия: не ввязываемся, если он сам по нам не стреляет
            boolean shotAtUs = p.lastAttacker == o.id && m.time - p.lastHurtTime < 2.5f;
            if (d > engageRange(p) && !shotAtUs && !(o == target && m.time - targetSince < 0.6f)) continue;
            float facing = MathUtil.wrap(MathUtil.yawOf(o.x - p.x, o.z - p.z) - p.yaw);
            float score = d + Math.abs(facing) * 6f - (o.health < 40 ? 6 : 0) - (o == target ? 8 : 0);
            if (score < bs) {
                bs = score;
                best = o;
            }
        }
        return best;
    }

    /** Дальность, на которой есть смысл стрелять из текущего оружия. */
    private float engageRange(Player q) {
        Weapon w = q.slots[0] != null ? q.slots[0].w : q.slots[1] != null ? q.slots[1].w : Weapon.KNIFE;
        float r = switch (w.cat) {
            case PISTOL -> w == Weapon.DEAGLE || w == Weapon.REVOLVER ? 40f : 26f;
            case SMG -> 34f;
            case SHOTGUN -> 17f;
            case RIFLE -> 58f;
            case SNIPER -> 140f;
            default -> 20f;
        };
        return r * (0.85f + sk.patience * 0.3f);
    }

    private float reactionTime(Player o) {
        float r = sk.reaction;
        if (p.flashAmount > 0.3f) r += 0.4f;
        if (o.speedNow > 4.5f) r *= 0.9f;
        return r;
    }

    private void think() {
        Player t = bestTarget();
        if (t != target) {
            target = t;
            targetSince = m.time;
            if (t != null) newAimError(t);
        }
        if (target != null) {
            // драться или отойти
            boolean weak = p.health < 30 && !visibleToEnemyClose();
            boolean noAmmo = p.weapon().gun() && p.cur().ammo == 0;
            boolean retreatOk = task != Task.RETREAT || m.time - retreatSince < 3.5f;
            if (((weak && sk.patience > 0.5f && m.cfg.mode == Mode.COMPETITIVE) || (noAmmo && p.cur().reserve > 0 && sk.patience > 0.4f)) && retreatOk
                    && m.time - lastRetreatEnd > 6f) {
                if (task != Task.RETREAT) retreatSince = m.time;
                setTask(Task.RETREAT);
            } else {
                if (task == Task.RETREAT) lastRetreatEnd = m.time;
                setTask(Task.ENGAGE);
            }
            return;
        }
        if (task == Task.ENGAGE || task == Task.RETREAT) task = Task.IDLE;
        // перезарядка без врагов в поле зрения
        Weapon w = p.weapon();
        if (w.gun() && p.cur().ammo < w.mag * 0.45f && p.cur().reserve > 0 && recentEnemyAge() > 1.5f) reloadWanted = true;
        // выбор оружия
        chooseWeapon();
        switch (m.cfg.mode) {
            case COMPETITIVE -> thinkCompetitive();
            default -> thinkHunt();
        }
    }

    boolean reloadWanted;
    float retreatSince, lastRetreatEnd = -100;

    private boolean visibleToEnemyClose() {
        for (Player o : m.players) if (visible[o.id] && MathUtil.dist2(o.x, o.z, p.x, p.z) < 5) return true;
        return false;
    }

    private float recentEnemyAge() {
        float best = 1e9f;
        for (int i = 0; i < 16; i++) best = Math.min(best, m.time - memTime[i]);
        return best;
    }

    private void chooseWeapon() {
        if (throwStrength >= 0 || task == Task.PLANT || task == Task.DEFUSE) return;
        Weapon w = p.weapon();
        int want = m.bestSlot(p);
        if (p.current == 4 && task != Task.PLANT) want = m.bestSlot(p);
        // бег с ножом на длинных переходах, когда врагов рядом точно нет
        boolean safe = recentEnemyAge() > 6 && sk.patience > 0.4f && pathRemaining() > 25 && !careful;
        if (safe && (task == Task.ROUTE || task == Task.HUNT || task == Task.HOLD && distToHold() > 25)) want = 2;
        if (p.current != want && (p.current == 2 || p.current == 3 || p.current == 4 || want != 2 || safe)) {
            if (!(w.gun() && p.reloadLeft > 0)) wantSlot = want;
        }
    }

    int wantSlot = -1;

    private float distToHold() {
        return hold == null ? 0 : MathUtil.dist2(p.x, p.z, hold[0], hold[1]);
    }

    private float pathRemaining() {
        if (path.isEmpty() || pathIdx >= path.size()) return 0;
        float d = 0;
        float px = p.x, pz = p.z;
        for (int i = pathIdx; i < path.size(); i++) {
            float[] q = path.get(i);
            d += MathUtil.dist2(px, pz, q[0], q[2]);
            px = q[0];
            pz = q[2];
        }
        return d;
    }

    private void setTask(Task t) {
        if (task != t) {
            task = t;
            if (t != Task.ENGAGE) path.clear();
        }
    }

    // ---------------------------------------------------------------- соревновательный

    private void thinkCompetitive() {
        if (m.phase != Match.Phase.LIVE) return;
        // приказы игрока
        if (team.order != TeamAI.Order.NONE && m.time - team.orderTime < 40 && followOrder()) return;
        if (investigateUntil > m.time && sk.trade > 0.3f && task != Task.PLANT && task != Task.DEFUSE) {
            setTask(Task.INVESTIGATE);
            return;
        }
        if (p.side == Team.T) thinkAttack();
        else thinkDefense();
    }

    private boolean followOrder() {
        Player leader = m.byId(team.orderBy);
        switch (team.order) {
            case FOLLOW, COVER -> {
                if (leader == null || !leader.alive) return false;
                if (team.order == TeamAI.Order.COVER && index % 2 == 1) return false;
                setTask(Task.FOLLOW);
                return true;
            }
            case HOLD -> {
                if (hold == null || task != Task.HOLD) {
                    int c = nav.nearestWalkable(p.x, p.z);
                    hold = new float[]{nav.cx(c), nav.cz(c), p.x + MathUtil.dirX(p.yaw, 0) * 10, p.z + MathUtil.dirZ(p.yaw, 0) * 10};
                }
                setTask(Task.HOLD);
                holdUntil = m.time + 20;
                return true;
            }
            case REGROUP -> {
                if (leader == null || !leader.alive) return false;
                if (MathUtil.dist2(p.x, p.z, team.orderX, team.orderZ) < 4) {
                    team.order = TeamAI.Order.NONE;
                    return false;
                }
                goTo(team.orderX, team.orderZ, true);
                task = Task.ROUTE;
                return true;
            }
            case FALL_BACK -> {
                float[] sp = (p.side == Team.T ? m.map.spawnsT : m.map.spawnsCT).get(index % 5);
                goTo(sp[0], sp[2], true);
                task = Task.ROUTE;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private void thinkAttack() {
        MapData.Site site = team.site(team.target);
        // бомба лежит на земле — ближайший идёт подобрать
        if (m.bombDropped && !m.bombPlanted) {
            Match.Drop bomb = null;
            for (Match.Drop d : m.drops) if (d.active && d.w == Weapon.BOMB) bomb = d;
            if (bomb != null && closestTeammateTo(bomb.x, bomb.z) == p) {
                setTask(Task.GET_BOMB);
                goTo(bomb.x, bomb.z, false);
                return;
            }
        }
        if (m.bombPlanted) {
            // после закладки — держать подходы к бомбе
            if (task != Task.POSTPLANT || hold == null) {
                MapData.Site s = team.site(m.bombSite);
                float[] h = postPlantSpot(s);
                hold = h;
                setTask(Task.POSTPLANT);
            }
            return;
        }
        if (p.hasBomb && team.executeNow && site.contains(p.x, p.z)) {
            setTask(Task.PLANT);
            return;
        }
        if (route == null) {
            route = team.routeFor(index);
            if (p.hasBomb && route == TeamAI.MID_LURK) route = team.target == 'A' ? TeamAI.LONG_A : TeamAI.TUNNELS_B;
            routeIdx = 0;
            if (route == TeamAI.MID_LURK && radioCooldown <= 0 && rng.nextFloat() < 0.4f) radio(Radio.LURK, zoneTitle("mid"), 0.5f);
        }
        // после сигнала все идут на выбранную точку (маршруты своей стороны)
        if (team.executeNow && route.site != team.target && route != TeamAI.MID_LURK) {
            route = team.target == 'A' ? (index % 2 == 0 ? TeamAI.LONG_A : TeamAI.SHORT_A) : (index % 2 == 0 ? TeamAI.TUNNELS_B : TeamAI.LOWER_B);
            routeIdx = nearestRouteIdx(route);
        }
        if (team.executeNow && route == TeamAI.MID_LURK && m.roundTime < team.executeAt - 8) {
            route = team.target == 'A' ? TeamAI.SHORT_A : TeamAI.LOWER_B;
            routeIdx = nearestRouteIdx(route);
        }
        setTask(Task.ROUTE);
        followRoute();
    }

    private int nearestRouteIdx(TeamAI.Route r) {
        int best = 0;
        float bd = 1e9f;
        for (int i = 0; i < r.pts.length; i++) {
            float d = MathUtil.dist2(p.x, p.z, r.pts[i][0], r.pts[i][1]);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void followRoute() {
        if (route == null) return;
        float[] pt = route.pts[Math.min(routeIdx, route.pts.length - 1)];
        boolean isStage = route.stage != null && pt[0] == route.stage[0] && pt[1] == route.stage[1];
        float d = MathUtil.dist2(p.x, p.z, pt[0], pt[1]);
        careful = routeIdx >= route.pts.length - 3;
        if (isStage && !team.executeNow) {
            staged = d < 4;
            goTo(pt[0], pt[1], false);
            if (staged && radioCooldown <= 0 && rng.nextFloat() < 0.15f) radio(Radio.WAITING, zoneTitle(route.name), 0.4f);
            if (staged) {
                // перед выходом — гранаты по раскидке
                return;
            }
            return;
        }
        // гранаты на подходе ко входу на точку
        if (team.executeNow && routeIdx == route.pts.length - 2 && d < 14 && nadeCooldown <= 0 && sk.nades > 0
                && rng.nextFloat() < sk.nades && p.grenadeCount() > 0) planExecuteNade();
        // носитель бомбы не лезет первым: ждёт, пока кто-то зайдёт, или пару секунд после сигнала
        if (p.hasBomb && team.executeNow && routeIdx >= route.pts.length - 2 && m.roundTime > 25) {
            boolean someoneAhead = false;
            MapData.Site ts = team.site(route.site);
            for (Player o : m.players) {
                if (o != p && o.alive && o.squad == p.squad && MathUtil.dist2(o.x, o.z, ts.cx(), ts.cz()) < MathUtil.dist2(p.x, p.z, ts.cx(), ts.cz()) - 3) someoneAhead = true;
            }
            if (!someoneAhead && m.roundTime > team.executeAt - 6) {
                careful = true;
                return;
            }
        }
        if (d < 2.2f && routeIdx < route.pts.length - 1) {
            routeIdx++;
            pt = route.pts[routeIdx];
        }
        if (routeIdx == route.pts.length - 1 && d < 3) {
            // на точке: занять позицию
            MapData.Site s = team.site(route.site);
            if (hold == null) hold = s.holds.get(index % s.holds.size());
            setTask(Task.HOLD);
            holdUntil = m.time + 30;
            return;
        }
        goTo(pt[0], pt[1], false);
    }

    private float[] postPlantSpot(MapData.Site s) {
        // позиция с видом на бомбу, но не на ней
        float best = -1e9f;
        float[] bestSpot = null;
        for (int k = 0; k < 14; k++) {
            float a = k * 0.45f + index;
            float r = 6 + (k % 3) * 3;
            float x = m.bombX + (float) Math.cos(a) * r, z = m.bombZ + (float) Math.sin(a) * r;
            int c = nav.index(x, z);
            if (c < 0 || !nav.walk[c]) continue;
            boolean sees = m.map.world.clear(nav.cx(c), nav.h[c] + 1.6f, nav.cz(c), m.bombX, m.bombY + 0.3f, m.bombZ, hit);
            float score = (sees ? 10 : 0) + nav.coverCount(c) * 1.5f - Math.abs(r - 8);
            if (score > best) {
                best = score;
                bestSpot = new float[]{nav.cx(c), nav.cz(c), m.bombX, m.bombZ};
            }
        }
        return bestSpot == null ? new float[]{m.bombX + 4, m.bombZ + 4, m.bombX, m.bombZ} : bestSpot;
    }

    private void thinkDefense() {
        if (m.bombPlanted) {
            MapData.Site s = team.site(m.bombSite);
            // разминировать, если вокруг чисто, или если времени впритык
            boolean clear = team.enemiesNear(m.bombX, m.bombZ, 12, 3) == 0;
            float need = p.defuser ? 5.5f : 10.5f;
            Player closest = closestTeammateTo(m.bombX, m.bombZ);
            if ((clear || m.bombTimer < need + 1.5f) && closest == p && m.bombTimer > need - 0.2f) {
                setTask(Task.DEFUSE);
                goTo(m.bombX, m.bombZ, false);
                return;
            }
            if (task != Task.RETAKE) {
                setTask(Task.RETAKE);
                if (rng.nextFloat() < 0.4f) radio(Radio.RETAKE, null, 0.5f);
            }
            float d = MathUtil.dist2(p.x, p.z, m.bombX, m.bombZ);
            // ретейк: сначала дождаться товарища (сильные боты), потом заходить
            int mates = 0;
            for (Player o : m.players) if (o != p && o.alive && o.squad == p.squad && MathUtil.dist2(o.x, o.z, p.x, p.z) < 10) mates++;
            boolean wait = sk.teamwork > 0.7f && mates == 0 && m.bombTimer > 22 && d < 30 && m.alive(Team.CT) > 1;
            if (wait) {
                if (path.isEmpty()) goTo(p.x, p.z, false);
                return;
            }
            careful = true;
            goTo(m.bombX + (index % 3 - 1) * 2.5f, m.bombZ + (index % 2) * 2.5f, false);
            return;
        }
        float[] h = team.holdFor(index);
        if (hold != h) {
            boolean rotating = hold != null && team.target != 0;
            hold = h;
            if (rotating && radioCooldown <= 0) radio(Radio.ROTATE, String.valueOf(team.target), 0.7f);
        }
        setTask(Task.HOLD);
        holdUntil = m.time + 30;
    }

    private Player closestTeammateTo(float x, float z) {
        Player best = null;
        float bd = 1e9f;
        for (Player o : m.players) {
            if (!o.alive || o.squad != p.squad) continue;
            float d = MathUtil.dist2(o.x, o.z, x, z);
            if (o.bot && d < bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- командный бой / FFA / гонка

    private void thinkHunt() {
        if (m.phase == Match.Phase.MATCH_END) return;
        if (investigateUntil > m.time) {
            setTask(Task.INVESTIGATE);
            return;
        }
        // идём туда, где недавно был враг
        int best = -1;
        float bd = 1e9f;
        for (Player o : m.players) {
            if (!o.alive || !p.enemyOf(o)) continue;
            float age = m.time - memTime[o.id];
            if (age > 12) continue;
            float d = MathUtil.dist2(p.x, p.z, memX[o.id], memZ[o.id]) + age * 3;
            if (d < bd) {
                bd = d;
                best = o.id;
            }
        }
        if (best >= 0) {
            setTask(Task.HUNT);
            careful = bd < 25;
            goTo(memX[best], memZ[best], false);
            return;
        }
        // держать угол немного (терпеливые боты), потом патрулировать горячие зоны
        if (task == Task.HOLD && m.time < holdUntil) return;
        if (task != Task.HUNT || path.isEmpty() || pathIdx >= path.size()) {
            if (rng.nextFloat() < sk.patience * 0.35f) {
                int c = nav.nearestWalkable(p.x, p.z);
                float a = rng.nextFloat() * MathUtil.PI * 2;
                hold = new float[]{nav.cx(c), nav.cz(c), p.x + (float) Math.cos(a) * 20, p.z + (float) Math.sin(a) * 20};
                setTask(Task.HOLD);
                holdUntil = m.time + 3 + rng.nextFloat() * 5;
                return;
            }
            String[] hot = {"mid", "long", "bsite", "asite", "tunnels", "topmid", "ctmid", "cat", "outlong", "lower"};
            int c = nav.randomInZone(hot[rng.nextInt(hot.length)], rng);
            if (c >= 0) {
                setTask(Task.HUNT);
                careful = false;
                goTo(nav.cx(c), nav.cz(c), true);
            }
        }
    }

    // ================================================================== действие каждый тик

    private void act(Input in, float dt) {
        Weapon w = p.weapon();
        if (wantSlot >= 0 && target == null && throwStrength < 0 && task != Task.PLANT) {
            in.selectSlot = wantSlot;
            wantSlot = -1;
        }
        if (reloadWanted && w.gun() && target == null) {
            in.reload = true;
            reloadWanted = false;
        }
        if (throwStrength >= 0) {
            doThrow(in, dt);
            return;
        }
        switch (task) {
            case ENGAGE -> engage(in, dt);
            case RETREAT -> retreat(in, dt);
            case HOLD, POSTPLANT -> holdPos(in, dt);
            case PLANT -> plant(in, dt);
            case DEFUSE -> defuse(in, dt);
            case FOLLOW -> follow(in, dt);
            case INVESTIGATE -> {
                if (MathUtil.dist2(p.x, p.z, investigateX, investigateZ) < 2.5f || m.time > investigateUntil) {
                    investigateUntil = 0;
                    task = Task.IDLE;
                } else {
                    if (path.isEmpty()) goTo(investigateX, investigateZ, false);
                    careful = true;
                    move(in, dt);
                    lookAt(investigateX, p.eyeY(), investigateZ);
                    applyAim(in, dt, 1f);
                }
            }
            default -> {
                move(in, dt);
                lookAround(dt, in);
                applyAim(in, dt, 1f);
            }
        }
    }

    // ---------------------------------------------------------------- бой

    private void newAimError(Player t) {
        float d = MathUtil.dist(p.x, p.y, p.z, t.x, t.y, t.z);
        float e = sk.aimError * (1f + d / 40f);
        errYaw = (rng.nextFloat() - 0.5f) * 2 * e + (rng.nextBoolean() ? 1 : -1) * e * 0.5f;
        errPitch = (rng.nextFloat() - 0.5f) * e;
        aimHead = rng.nextFloat() < sk.headChance;
        burstShots = 0;
    }

    private void engage(Input in, float dt) {
        Player t = target;
        if (t == null || !t.alive || !visible[t.id]) {
            task = Task.IDLE;
            thinkTimer = 0;
            return;
        }
        Weapon w = p.weapon();
        if (w == Weapon.BOMB || w.grenade() && throwStrength < 0) in.selectSlot = m.bestSlot(p);
        float d = MathUtil.dist(p.x, p.y, p.z, t.x, t.y, t.z);
        if (w == Weapon.KNIFE && d > 3 && m.bestSlot(p) != 2) in.selectSlot = m.bestSlot(p);
        // пустой магазин вблизи: быстрее достать пистолет
        if (w.gun() && p.cur().ammo == 0 && p.slots[1] != null && p.current == 0 && d < 15 && sk.patience > 0.4f) in.selectSlot = 1;
        else if (w.gun() && p.cur().ammo == 0) in.reload = true;
        // ошибка прицела уменьшается, пока ведём цель
        float decay = (float) Math.exp(-dt * (2.2f + sk.sprayControl * 3f));
        errYaw *= decay;
        errPitch *= decay;
        // целимся в то, что видно: из-за укрытия торчит только голова — значит, в голову
        boolean head = aimHead ? headVis[t.id] || !bodyVis[t.id] : !bodyVis[t.id] && headVis[t.id];
        float ty = head ? t.y + t.height() - 0.2f : t.y + t.height() * 0.62f;
        // упреждение по скорости (люди тоже ведут цель)
        float lead = 0.04f + sk.reaction * 0.1f;
        lookAt(t.x + t.vx * lead, ty, t.z + t.vz * lead);
        aimYaw += errYaw;
        aimPitch += errPitch;
        // компенсация отдачи
        aimPitch += p.punchPitch * 2f * MathUtil.DEG * sk.sprayControl;
        aimYaw -= p.punchYaw * 2f * MathUtil.DEG * sk.sprayControl;
        float angErr = applyAim(in, dt, 1f);
        // движение в бою
        float tolerance = (float) Math.atan2(0.28f, Math.max(1f, d)) + 0.01f;
        boolean canFire = m.time - targetSince > 0.02f && angErr < tolerance * 1.6f;
        boolean longRange = d > 22 && w.cat != Weapon.Category.SHOTGUN && w.cat != Weapon.Category.SNIPER;
        if (sk.burst && longRange && w.auto) {
            if (burstShots >= 3 + (int) (sk.sprayControl * 2)) {
                burstPause = 0.28f + rng.nextFloat() * 0.15f;
                burstShots = 0;
            }
            if (burstPause > 0) canFire = false;
        }
        if (w.scope > 0 && p.zoom == 0 && d > 8 && p.reloadLeft <= 0) in.aimPressed = true;
        boolean stopToShoot = sk.patience > 0.4f && w.cat != Weapon.Category.SHOTGUN && w.cat != Weapon.Category.SMG;
        if (canFire && (!stopToShoot || p.speedNow < w.speed * 0.4f || d < 6)) {
            if (w.auto) {
                in.fire = true;
            } else {
                in.fire = true;
                in.firePressed = p.nextAttack <= 0;
            }
            if (p.nextAttack <= 0 && p.cur().ammo > 0) {
                burstShots++;
                if (STATS) {
                    int db = d < 10 ? 0 : d < 20 ? 1 : d < 35 ? 2 : 3;
                    SHOTS[db]++;
                    if (p.speedNow > 1.5f) MOVING[db]++;
                    ERR[db] += angErr / Math.max(1e-4f, tolerance);
                    SPREAD[db] += m.combat.spread(p) * d;
                }
            }
        }
        // стрейф между очередями, присед при стрельбе издалека
        strafeTimer -= dt;
        if (strafeTimer <= 0) {
            strafeTimer = 0.25f + rng.nextFloat() * 0.45f;
            strafeDir = rng.nextBoolean() ? 1 : -1;
        }
        boolean shooting = in.fire;
        if (!shooting || !stopToShoot) {
            float strafeSkill = sk.patience * 0.8f + 0.2f;
            if (rng.nextFloat() < strafeSkill) in.strafe = strafeDir;
            if (d > 14 && w.cat == Weapon.Category.SMG) in.forward = 0.4f;
            if (w == Weapon.KNIFE) in.forward = 1;
        }
        if (shooting && longRange && sk.sprayControl > 0.5f && w.auto && p.sprayCount > 3) in.crouch = rng.nextFloat() < 0.85f;
        if (p.health < 45 && sk.patience > 0.6f && !shooting) in.forward = -0.6f;
        in.sprint = false;
        checkCombatNade(in, t, d);
    }

    private void retreat(Input in, float dt) {
        Player t = target;
        if (t != null && t.alive && visible[t.id]) {
            // отходим спиной к укрытию, продолжая смотреть на врага
            lookAt(t.x, t.y + 1.4f, t.z);
            if (path.isEmpty()) {
                int c = findCover(t.x, t.z, 7f);
                if (c >= 0) goTo(nav.cx(c), nav.cz(c), false);
            }
            move(in, dt);
            applyAim(in, dt, 1f);
            if (p.weapon().gun() && p.cur().ammo > 0 && rng.nextFloat() < 0.5f) {
                float err = MathUtil.wrap(aimYaw - p.yaw);
                if (Math.abs(err) < 0.05f) in.fire = true;
            }
        } else {
            in.reload = true;
            move(in, dt);
            lookAround(dt, in);
            applyAim(in, dt, 1f);
            if (path.isEmpty() || pathIdx >= path.size() || m.time - retreatSince > 4f) {
                task = Task.IDLE;
                lastRetreatEnd = m.time;
            }
        }
    }

    /** Ближайшая клетка, закрытая от точки (x,z). */
    private int findCover(float ex, float ez, float radius) {
        int best = -1;
        float bs = 1e9f;
        int cx = (int) p.x, cz = (int) p.z;
        int r = (int) radius;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = cx + dx, z = cz + dz;
                if (x < 0 || z < 0 || x >= nav.w || z >= nav.d) continue;
                int c = z * nav.w + x;
                if (!nav.walk[c] || Math.abs(nav.h[c] - p.y) > 1.2f) continue;
                float d = (float) Math.sqrt(dx * dx + dz * dz);
                if (d > radius) continue;
                boolean hidden = !m.map.world.clear(nav.cx(c), nav.h[c] + 1.5f, nav.cz(c), ex, p.eyeY(), ez, hit);
                if (!hidden) continue;
                float score = d - nav.coverCount(c) * 0.3f + MathUtil.dist2(nav.cx(c), nav.cz(c), ex, ez) * -0.05f;
                if (score < bs) {
                    bs = score;
                    best = c;
                }
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- удержание, закладка, разминирование

    private void holdPos(Input in, float dt) {
        if (hold == null) {
            task = Task.IDLE;
            return;
        }
        float d = MathUtil.dist2(p.x, p.z, hold[0], hold[1]);
        if (d > 1.2f) {
            if (path.isEmpty() || goalFar(hold[0], hold[1])) goTo(hold[0], hold[1], false);
            careful = d < 18;
            move(in, dt);
            if (d < 12) lookAt(hold[2], p.eyeY(), hold[3]);
            else lookAround(dt, in);
        } else {
            // держим угол: смотрим на вход, лёгкие покачивания, иногда присед
            path.clear();
            float wob = (float) Math.sin(m.time * 0.7f + index) * 2f;
            float hx = hold[2] + wob, hz = hold[3];
            // если слышали врага — смотрим туда
            int heard = recentHeard(6f);
            if (heard >= 0) {
                hx = memX[heard];
                hz = memZ[heard];
            }
            lookAt(hx, p.eyeY() - 0.1f, hz);
            if (heard >= 0 && nadeCooldown <= 0 && p.grenadeCount() > 0 && rng.nextFloat() < sk.nades * 0.08f && m.cfg.mode == Mode.COMPETITIVE) {
                int near = team.enemiesNear(memX[heard], memZ[heard], 6, 3);
                float dist = MathUtil.dist2(p.x, p.z, memX[heard], memZ[heard]);
                Weapon type = p.fire > 0 ? (p.side == Team.CT ? Weapon.INCENDIARY : Weapon.MOLOTOV) : p.he > 0 ? Weapon.HE : p.flash > 0 ? Weapon.FLASH : null;
                if (type != null && near >= 1 && dist > 7 && dist < 26) {
                    float[] sol = mgr.throwsSolver.solve(p.x, p.eyeY() - 0.1f, p.z, memX[heard], memY[heard] + (type == Weapon.FLASH ? 2f : 0.2f), memZ[heard], type == Weapon.FLASH || type == Weapon.HE);
                    if (sol != null) startThrow(type, sol);
                }
            }
            if (sk.patience > 0.7f && nav.lowCover[nav.index(p.x, p.z) >= 0 ? nav.index(p.x, p.z) : 0] != 0) in.crouch = true;
            if (p.weapon().scope > 0 && p.zoom == 0 && rng.nextFloat() < 0.05f) in.aimPressed = true;
            if (radioCooldown <= 0 && rng.nextFloat() < 0.01f && m.cfg.mode == Mode.COMPETITIVE && p.side == Team.CT) {
                MapData.Zone z = m.map.zoneAt(p.x, p.z);
                if (z != null) radio(Radio.IN_POSITION, z.name(m.cfg.russian), 0.3f);
            }
        }
        applyAim(in, dt, 1f);
    }

    private boolean goalFar(float x, float z) {
        if (goalCell < 0) return true;
        return MathUtil.dist2(nav.cx(goalCell), nav.cz(goalCell), x, z) > 2;
    }

    private int recentHeard(float age) {
        int best = -1;
        float bt = -1;
        for (int i = 0; i < 16; i++) {
            if (m.time - memTime[i] < age && memTime[i] > bt) {
                Player o = m.byId(i);
                if (o == null || !o.alive || !p.enemyOf(o)) continue;
                bt = memTime[i];
                best = i;
            }
        }
        return best;
    }

    private void plant(Input in, float dt) {
        if (!p.hasBomb || m.bombPlanted) {
            task = Task.IDLE;
            return;
        }
        MapData.Site s = team.site(team.target);
        if (!s.contains(p.x, p.z)) s = m.siteAt(p.x, p.z) != null ? m.siteAt(p.x, p.z) : s;
        float[] spot = s.plants.get(index % s.plants.size());
        if (MathUtil.dist2(p.x, p.z, spot[0], spot[1]) > 1.4f && m.siteAt(p.x, p.z) == null) {
            goTo(spot[0], spot[1], false);
            move(in, dt);
            lookAround(dt, in);
            applyAim(in, dt, 1f);
            return;
        }
        if (MathUtil.dist2(p.x, p.z, spot[0], spot[1]) > 1.4f && visibleCount == 0 && m.roundTime > 10) {
            goTo(spot[0], spot[1], false);
            move(in, dt);
            applyAim(in, dt, 1f);
            return;
        }
        if (p.current != 4) {
            in.selectSlot = 4;
            return;
        }
        if (p.plantProgress == 0 && radioCooldown <= 0) radio(Radio.PLANTING, null, 0.8f);
        in.fire = true;
        in.crouch = true;
        lookAt(p.x + MathUtil.dirX(p.yaw, 0), p.y, p.z + MathUtil.dirZ(p.yaw, 0));
        applyAim(in, dt, 1f);
    }

    private void defuse(Input in, float dt) {
        if (!m.bombPlanted || m.bombDefused) {
            task = Task.IDLE;
            return;
        }
        float d = MathUtil.dist(p.x, p.y, p.z, m.bombX, m.bombY, m.bombZ);
        if (d > 1.5f) {
            if (path.isEmpty()) goTo(m.bombX, m.bombZ, false);
            move(in, dt);
            lookAt(m.bombX, m.bombY, m.bombZ);
            applyAim(in, dt, 1f);
            return;
        }
        if (p.defuseProgress == 0 && radioCooldown <= 0) radio(Radio.DEFUSING, null, 0.9f);
        in.use = true;
        in.crouch = true;
        lookAt(m.bombX, m.bombY, m.bombZ);
        applyAim(in, dt, 1f);
    }

    private void follow(Input in, float dt) {
        Player leader = m.byId(team.orderBy);
        if (leader == null || !leader.alive) {
            task = Task.IDLE;
            return;
        }
        float d = MathUtil.dist2(p.x, p.z, leader.x, leader.z);
        if (d > 4.5f) {
            float bx = leader.x - MathUtil.dirX(leader.yaw, 0) * 2.5f + (index % 2 == 0 ? 1.2f : -1.2f);
            float bz = leader.z - MathUtil.dirZ(leader.yaw, 0) * 2.5f;
            if (path.isEmpty() || goalFar(bx, bz) && repath <= 0) goTo(bx, bz, false);
            move(in, dt);
        }
        // смотреть туда же, куда лидер, но чуть в сторону — прикрывать фланг
        float side = index % 2 == 0 ? 0.5f : -0.5f;
        lookYaw = leader.yaw + side;
        aimYaw = MathUtil.approachAngle(aimYaw, lookYaw, dt * 3f);
        aimPitch = MathUtil.approach(aimPitch, 0, dt);
        applyAim(in, dt, 1f);
    }

    // ---------------------------------------------------------------- гранаты

    private void planExecuteNade() {
        if (DBG) System.out.println("PLAN-NADE " + p.name + " nades=" + p.grenadeCount());
        if (route == null) return;
        MapData.Site s = team.site(team.target);
        // цель: позиции защиты (дым на точку обзора, флешка над входом)
        Weapon type = p.smoke > 0 ? Weapon.SMOKE : p.flash > 0 ? Weapon.FLASH : p.fire > 0 ? Weapon.MOLOTOV : p.he > 0 ? Weapon.HE : null;
        if (type == null) return;
        float[] entry = route.pts[route.pts.length - 2], inside = route.pts[route.pts.length - 1];
        // ближайшая ко входу позиция защиты
        float[] h = s.holds.get(0);
        float bd = 1e9f;
        for (float[] c : s.holds) {
            float dd = MathUtil.dist2(c[0], c[1], entry[0], entry[1]);
            if (dd < bd && dd > 6) {
                bd = dd;
                h = c;
            }
        }
        float tx, tz, ty;
        if (type == Weapon.FLASH) {
            float dx = inside[0] - entry[0], dz = inside[1] - entry[1], l = Math.max(0.1f, (float) Math.sqrt(dx * dx + dz * dz));
            tx = entry[0] + dx / l * 5;
            tz = entry[1] + dz / l * 5;
            ty = s.y + 2.4f;
        } else {
            tx = (h[0] * 2 + entry[0]) / 3;
            tz = (h[1] * 2 + entry[1]) / 3;
            ty = s.y + 0.1f;
        }
        float[] sol = mgr.throwsSolver.solve(p.x, p.eyeY() - 0.1f, p.z, tx, ty, tz, type == Weapon.FLASH);
        if (DBG) System.out.printf("  solve %s from %.0f,%.0f to %.0f,%.1f,%.0f -> %s%n", type, p.x, p.z, tx, ty, tz, sol == null ? "null" : java.util.Arrays.toString(sol));
        if (sol == null) return;
        startThrow(type, sol);
    }

    private void checkCombatNade(Input in, Player t, float d) {
        if (nadeCooldown > 0 || rng.nextFloat() > sk.nades * 0.02f) return;
        if (p.he > 0 && d > 6 && d < 22) {
            int cluster = team.enemiesNear(t.x, t.z, 4, 2);
            if (cluster >= 2 || rng.nextFloat() < 0.3f) {
                float[] sol = mgr.throwsSolver.solve(p.x, p.eyeY() - 0.1f, p.z, t.x, t.y + 0.3f, t.z, true);
                if (sol != null) startThrow(Weapon.HE, sol);
            }
        }
    }

    static final boolean DBG = Boolean.getBoolean("fps.dbg");

    private void startThrow(Weapon type, float[] sol) {
        if (DBG) System.out.printf("THROW-START %s %s at %.0f,%.0f sol=%s%n", p.name, type, p.x, p.z, java.util.Arrays.toString(sol));
        throwType = type;
        throwYaw = sol[0];
        throwPitch = sol[1];
        throwStrength = sol[2];
        throwPhase = 0;
        nadeCooldown = 6f;
        Radio r = switch (type) {
            case FLASH -> Radio.FLASH_OUT;
            case SMOKE -> Radio.SMOKE_OUT;
            case HE -> Radio.NADE_OUT;
            default -> Radio.MOLLY_OUT;
        };
        radio(r, null, 0.9f);
    }

    private void doThrow(Input in, float dt) {
        // выбрать нужную гранату
        if (p.current != 3) {
            in.selectSlot = 3;
            throwPhase += dt;
            if (throwPhase > 1.5f) throwStrength = -1;
            return;
        }
        m.selectGrenade(p, throwType == Weapon.INCENDIARY ? Weapon.MOLOTOV : throwType);
        Weapon gw = p.grenadeWeapon();
        if (p.count(throwType) == 0) {
            throwStrength = -1;
            return;
        }
        aimYaw = MathUtil.approachAngle(aimYaw, throwYaw, dt * MathUtil.DEG * sk.aimSpeed);
        aimPitch = MathUtil.approach(aimPitch, throwPitch, dt * MathUtil.DEG * sk.aimSpeed);
        applyAim(in, dt, 1f);
        boolean aligned = Math.abs(MathUtil.wrap(p.yaw - throwYaw)) < 0.02f && Math.abs(p.pitch - throwPitch) < 0.02f;
        throwPhase += dt;
        boolean right = throwStrength < 0.5f, both = throwStrength > 0.5f && throwStrength < 0.9f;
        if (throwPhase > 3f) {
            throwStrength = -1;
            return;
        }
        if (!aligned || p.switchLeft > 0 || p.throwHold < 0.25f) {
            in.fire = !right || both;
            in.aim = right || both;
        } else {
            // отпускаем — бросок
            throwStrength = -1;
            if (throwType == Weapon.FLASH) {
                // отвернуться от своей флешки
                lookYaw = p.yaw + MathUtil.PI * 0.8f;
            }
        }
    }

    // ================================================================== движение

    void goTo(float x, float z, boolean quick) {
        int start = nav.nearestWalkable(p.x, p.z), goal = nav.nearestWalkable(x, z);
        if (start < 0 || goal < 0) {
            path.clear();
            return;
        }
        if (goal == goalCell && !path.isEmpty() && pathIdx < path.size() && repath > 0) return;
        goalCell = goal;
        List<Integer> cells = nav.path(start, goal, 1f, 6000);
        path = nav.smooth(cells);
        pathIdx = 0;
        repath = 1.5f + rng.nextFloat();
    }

    private void move(Input in, float dt) {
        repath -= dt;
        if (path.isEmpty() || pathIdx >= path.size()) return;
        float[] wp = path.get(pathIdx);
        float dx = wp[0] - p.x, dz = wp[2] - p.z;
        float d = (float) Math.sqrt(dx * dx + dz * dz);
        if (d < 0.7f) {
            pathIdx++;
            if (pathIdx >= path.size()) return;
            wp = path.get(pathIdx);
            dx = wp[0] - p.x;
            dz = wp[2] - p.z;
            d = (float) Math.sqrt(dx * dx + dz * dz);
        }
        if (d < 1e-3f) return;
        dx /= d;
        dz /= d;
        float fx = MathUtil.dirX(p.yaw, 0), fz = MathUtil.dirZ(p.yaw, 0);
        float rx = (float) Math.cos(p.yaw), rz = (float) Math.sin(p.yaw);
        in.forward = MathUtil.clamp(dx * fx + dz * fz, -1, 1);
        in.strafe = MathUtil.clamp(dx * rx + dz * rz, -1, 1);
        float len = (float) Math.sqrt(in.forward * in.forward + in.strafe * in.strafe);
        if (len > 1e-3f) {
            in.forward /= len;
            in.strafe /= len;
        }
        in.sprint = !careful && target == null;
        // прыжок на уступ
        if (wp[3] > 0.5f && d < 1.6f && jumpCooldown <= 0 && p.onGround) {
            in.jump = true;
            jumpCooldown = 0.8f;
        }
        // застревание
        float moved = MathUtil.dist2(p.x, p.z, lastX, lastZ);
        lastX = p.x;
        lastZ = p.z;
        if (moved < 0.02f) {
            stuckTimer += dt;
            if (stuckTimer > 0.6f && jumpCooldown <= 0) {
                in.jump = true;
                jumpCooldown = 1f;
            }
            if (stuckTimer > 1.4f) {
                stuckTimer = 0;
                repath = 0;
                in.strafe = rng.nextBoolean() ? 1 : -1;
                if (goalCell >= 0) {
                    float gx = nav.cx(goalCell), gz = nav.cz(goalCell);
                    goalCell = -1;
                    goTo(gx, gz, false);
                }
            }
        } else stuckTimer = 0;
    }

    // ================================================================== взгляд

    private void lookAt(float x, float y, float z) {
        float dx = x - p.x, dy = y - p.eyeY(), dz = z - p.z;
        aimYaw = MathUtil.yawOf(dx, dz);
        aimPitch = MathUtil.pitchOf(dx, dy, dz);
    }

    private void lookAround(float dt, Input in) {
        lookAroundTimer -= dt;
        int heard = recentHeard(4f);
        if (heard >= 0) {
            lookAt(memX[heard], memY[heard] + 1.5f, memZ[heard]);
            return;
        }
        if (lookAroundTimer <= 0) {
            lookAroundTimer = 0.8f + rng.nextFloat() * 1.6f;
            // по ходу движения, иногда «проверяем углы»
            float base = p.yaw;
            if (!path.isEmpty() && pathIdx < path.size()) {
                float[] wp = path.get(Math.min(pathIdx + 1, path.size() - 1));
                base = MathUtil.yawOf(wp[0] - p.x, wp[2] - p.z);
            }
            lookYaw = base + (rng.nextFloat() - 0.5f) * (careful ? 1.6f : 0.6f);
            lookPitch = (rng.nextFloat() - 0.5f) * 0.12f;
        }
        aimYaw = lookYaw;
        aimPitch = lookPitch;
    }

    /** Повернуть взгляд к цели с ограниченной скоростью. Возвращает оставшуюся ошибку (радианы). */
    private float applyAim(Input in, float dt, float speedMul) {
        float max = sk.aimSpeed * MathUtil.DEG * dt * speedMul;
        if (p.flashAmount > 0.5f) max *= 0.3f;
        // плавный разгон/торможение: быстрее при большой ошибке, медленнее у цели (как рука)
        float dy = MathUtil.wrap(aimYaw - p.yaw), dp = aimPitch - p.pitch;
        float err = (float) Math.sqrt(dy * dy + dp * dp);
        float step = Math.min(max, err * (0.35f + 18f * dt));
        if (err > 1e-5f) {
            in.yaw = MathUtil.wrap(p.yaw + dy / err * step);
            in.pitch = MathUtil.clamp(p.pitch + dp / err * step, -1.4f, 1.4f);
        } else {
            in.yaw = p.yaw;
            in.pitch = p.pitch;
        }
        return Math.max(0, err - step);
    }

    // ================================================================== рация

    void radio(Radio r, String arg, float chance) {
        if (radioCooldown > 0 || rng.nextFloat() > chance) return;
        radioCooldown = 5f + rng.nextFloat() * 4f;
        mgr.say(p, r, arg);
    }

    public String debug() {
        return p.name + " " + task + (route != null ? " route=" + route.name + "#" + routeIdx : "") + " hp=" + p.health
                + " w=" + p.weapon() + String.format(java.util.Locale.ROOT, " @%.0f,%.0f", p.x, p.z) + (target != null ? " -> " + target.name : "");
    }

    public static boolean STATS;
    private final boolean[] headVis = new boolean[16], bodyVis = new boolean[16];
    public static final java.util.Map<String, Long> TASKSHOTS = new java.util.TreeMap<>();
    public static final long[] SHOTS = new long[4], MOVING = new long[4];
    public static final double[] ERR = new double[4], SPREAD = new double[4];

    /** Название зоны по ключу маршрута (для фраз по рации). */
    private String zoneTitle(String key) {
        for (var z : m.map.zones) if (z.key.equals(key)) return z.name(m.cfg.russian);
        return key;
    }
}
