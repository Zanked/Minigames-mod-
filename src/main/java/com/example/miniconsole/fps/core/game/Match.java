package com.example.miniconsole.fps.core.game;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.world.Material;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Матч: игроки, правила режима, раунды, экономика, бомба, гранаты, выпавшее оружие, события.
 * Обновляется фиксированным шагом 1/64 с. Ничего не знает о Minecraft — легко гоняется в тестах.
 */
public final class Match implements Physics.Events {
    public static final float DT = 1f / 64f;

    public enum Phase { FREEZE, LIVE, ROUND_END, HALFTIME, MATCH_END }

    public enum EndReason { ELIMINATION, BOMB, DEFUSE, TIME, KILL_LIMIT, GUNGAME }

    /** Внешний «мозг» ботов. */
    public interface Controller {
        void update(float dt);

        void onEvent(GameEvent e);

        void onRoundStart();
    }

    public final MapData map;
    public final MatchConfig cfg;
    public final Random rng;
    public final List<Player> players = new ArrayList<>();
    public final Input[] inputs = new Input[16];
    public final Physics physics;
    public final Combat combat;
    public final Projectiles nades;
    public final List<GameEvent> events = new ArrayList<>();
    private final List<GameEvent> pool = new ArrayList<>();
    public final List<Drop> drops = new ArrayList<>();
    public Controller ai;
    public Player human;

    public Phase phase = Phase.FREEZE;
    public float phaseTime, roundTime, time;
    public int round, scoreBlue, scoreRed, lossStreakT, lossStreakCT;
    public Team lastWinner;
    public EndReason lastReason;
    public Player mvp;
    public Team.Squad winnerSquad;
    public final List<Team.Squad> history = new ArrayList<>();

    // бомба
    public boolean bombPlanted, bombDefused, bombExploded;
    public float bombX, bombY, bombZ, bombTimer, nextBeep;
    public char bombSite;
    public int bombCarrier = -1, planter = -1, defuser = -1;
    public boolean bombDropped;

    public static final float FREEZE = 7f, ROUND_TIME = 115f, BUY_TIME = 20f, BOMB_TIME = 40f, PLANT_TIME = 3.2f,
            DEFUSE_TIME = 10f, DEFUSE_KIT_TIME = 5f, ROUND_END_TIME = 5.5f, HALFTIME_TIME = 6f;

    /** Выпавшее оружие на земле. */
    public static final class Drop {
        public Weapon w;
        public float x, y, z, vy, age, yaw;
        public int ammo, reserve;
        public boolean active;
    }

    public Match(MapData map, MatchConfig cfg, long seed) {
        this.map = map;
        this.cfg = cfg;
        this.rng = new Random(seed);
        this.physics = new Physics(map.world);
        this.combat = new Combat(this);
        this.nades = new Projectiles(this);
        for (int i = 0; i < inputs.length; i++) inputs[i] = new Input();
    }

    // ================================================================== состав

    public Player addPlayer(String name, boolean bot, Team.Squad squad, Species sp, int fur) {
        Player p = new Player(players.size(), name, bot, squad);
        p.species = sp;
        p.furVariant = fur;
        p.difficulty = cfg.difficulty;
        players.add(p);
        return p;
    }

    public Player byId(int id) {
        return id >= 0 && id < players.size() ? players.get(id) : null;
    }

    public Team sideOf(Team.Squad s) {
        if (cfg.mode == Mode.FFA) return Team.FFA;
        boolean blueAttack = cfg.blueStartsAttack ^ (cfg.mode == Mode.COMPETITIVE && round > halfRound());
        if (s == Team.Squad.BLUE) return blueAttack ? Team.T : Team.CT;
        return blueAttack ? Team.CT : Team.T;
    }

    public int halfRound() {
        return cfg.roundsToWin - 1;
    }

    public void start() {
        round = 0;
        for (Player p : players) {
            p.money = cfg.mode == Mode.COMPETITIVE ? 800 : 0;
            p.stripAll();
        }
        if (cfg.mode == Mode.COMPETITIVE) startRound();
        else {
            phase = Phase.FREEZE;
            phaseTime = 3f;
            round = 1;
            for (Player p : players) {
                p.side = sideOf(p.squad);
                spawn(p, true);
            }
            if (ai != null) ai.onRoundStart();
        }
    }

    // ================================================================== события

    public GameEvent event(GameEvent.Type t, float x, float y, float z, int player) {
        GameEvent e = pool.isEmpty() ? new GameEvent() : pool.remove(pool.size() - 1);
        e.set(t, x, y, z, player);
        events.add(e);
        return e;
    }

    /** Вызвать после обработки событий клиентом/ботами. */
    public void recycleEvents() {
        pool.addAll(events);
        events.clear();
        dispatched = 0;
    }

    @Override
    public void footstep(Player p, Material.Step step, float loud) {
        if (loud <= 0) return;
        GameEvent e = event(GameEvent.Type.FOOTSTEP, p.x, p.y, p.z, p.id);
        e.f = loud;
        e.a = step.ordinal();
    }

    @Override
    public void landed(Player p, float fall) {
        if (fall > 0.6f) event(GameEvent.Type.LAND, p.x, p.y, p.z, p.id).f = fall;
        p.animLand = 1f;
        if (fall > 4.2f && p.alive) {
            float dmg = (fall - 4.2f) * 22f;
            damage(p, null, null, dmg, Combat.LEGS, p.x, p.y, p.z, 0, 0);
        }
    }

    @Override
    public void jumped(Player p) {
        event(GameEvent.Type.JUMP, p.x, p.y, p.z, p.id);
        p.animJump = 1f;
    }

    // ================================================================== главный цикл

    public void tick() {
        float dt = DT;
        time += dt;
        phaseTime -= dt;
        if (phase == Phase.LIVE) roundTime -= dt;
        if (ai != null) ai.update(dt);
        boolean frozen = phase == Phase.FREEZE && cfg.mode == Mode.COMPETITIVE || phase == Phase.HALFTIME || phase == Phase.MATCH_END;
        for (Player p : players) {
            Input in = inputs[p.id];
            if (p.alive) {
                physics.move(p, in, dt, frozen, this);
                weapons(p, in, dt, frozen);
                if (p.y < -15) damage(p, null, null, 1000, Combat.CHEST, p.x, p.y, p.z, 0, 0);
            } else if (cfg.mode.respawn() && phase == Phase.LIVE) {
                p.respawnIn -= dt;
                if (p.respawnIn <= 0) spawn(p, false);
            }
            decay(p, dt);
        }
        nades.tick(dt);
        tickDrops(dt);
        tickBomb(dt);
        tickPhase(dt);
        if (ai != null) {
            for (int i = dispatched; i < events.size(); i++) ai.onEvent(events.get(i));
        }
        dispatched = events.size();
    }

    private int dispatched;

    private void decay(Player p, float dt) {
        // отдача возвращается
        float rec = p.triggerHeld && time - p.lastShot < 0.25f ? 2.5f : 14f;
        p.punchPitch = MathUtil.approach(p.punchPitch, 0, dt * rec);
        p.punchYaw = MathUtil.approach(p.punchYaw, 0, dt * rec * 0.7f);
        if (time - p.lastShot > p.weapon().interval * 1.6f + 0.15f) p.sprayCount = 0;
        p.flashAmount = Math.max(0, p.flashAmount - dt);
        p.slowTime = Math.max(0, p.slowTime - dt);
        p.spawnProtect = Math.max(0, p.spawnProtect - dt);
        p.animShoot = Math.max(0, p.animShoot - dt * 6f);
        p.animLand = Math.max(0, p.animLand - dt * 4f);
        p.animJump = Math.max(0, p.animJump - dt * 3f);
        p.animSwitch = Math.max(0, p.animSwitch - dt * 3.5f);
        p.animThrow = Math.max(0, p.animThrow - dt * 3f);
        p.animKnife = Math.max(0, p.animKnife - dt * 3.5f);
        if (!p.alive) p.deathTime += dt;
    }

    // ================================================================== оружие

    private void weapons(Player p, Input in, float dt, boolean frozen) {
        p.nextAttack -= dt;
        // отпущенная граната улетает раньше смены оружия
        if (p.current == 3 && p.throwHold > 0.12f && !in.fire && !in.aim && p.switchLeft <= 0 && !frozen) {
            Weapon g = p.grenadeWeapon();
            if (g != null) throwGrenade(p, g, 1f);
        }
        // смена оружия
        if (in.selectSlot >= 0 && in.selectSlot != p.current) {
            int s = in.selectSlot;
            boolean ok = s == 3 ? p.grenadeCount() > 0 : s == 4 ? p.hasBomb : p.slots[s] != null;
            if (ok) switchTo(p, s);
        }
        if (in.nextGrenade && p.current == 3) cycleGrenade(p);
        if (p.current == 4 && !p.hasBomb) switchTo(p, bestSlot(p));
        if (p.current == 3 && p.grenadeCount() == 0) switchTo(p, bestSlot(p));
        if (p.switchLeft > 0) {
            p.switchLeft -= dt;
            if (p.switchLeft > 0) return;
        }
        if (p.slots[p.current] == null && p.current < 3) switchTo(p, bestSlot(p));
        Weapon w = p.weapon();
        if (w == null) {
            switchTo(p, 2);
            return;
        }
        // перезарядка
        Player.Slot slot = p.cur();
        if (p.reloadLeft > 0) {
            p.reloadLeft -= dt;
            if (w.cat == Weapon.Category.SHOTGUN) {
                // дробовик: по одному патрону, стрельба прерывает
                if (in.fire && slot.ammo > 0) p.reloadLeft = 0;
                else if (p.reloadLeft <= 0 && slot.reserve > 0 && slot.ammo < w.mag) {
                    slot.ammo++;
                    slot.reserve--;
                    p.animReload = 1f;
                    if (slot.ammo < w.mag && slot.reserve > 0) {
                        p.reloadLeft = w.reload;
                        event(GameEvent.Type.RELOAD, p.x, p.y, p.z, p.id).weapon = w;
                    }
                }
            } else if (p.reloadLeft <= 0) {
                int need = w.mag - slot.ammo;
                int take = Math.min(need, slot.reserve);
                slot.ammo += take;
                slot.reserve -= take;
            }
            if (p.reloadLeft > 0) return;
        }
        if (w.gun() && in.reload && slot.ammo < w.mag && slot.reserve > 0 && !frozen) startReload(p);
        // прицел: оптика у снайперок, у остального — прицеливание (точнее, но медленнее)
        p.ads = in.aim && w.gun() && w.scope == 0 && p.reloadLeft <= 0 && p.switchLeft <= 0 && !frozen;
        if (in.aimPressed && w.scope > 0 && p.reloadLeft <= 0) {
            p.zoom = p.zoom >= 2 ? 0 : p.zoom + 1;
            event(GameEvent.Type.SWITCH, p.x, p.y, p.z, p.id).a = 2;
        }
        // выброс
        if (in.drop && !frozen) {
            if (p.current == 4 && p.hasBomb) dropBomb(p);
            else if (p.current < 2 && p.slots[p.current] != null) dropWeapon(p, p.current, true);
        }
        if (frozen) return;
        // огонь
        boolean wants = w.auto ? in.fire : in.firePressed;
        if (w.cat == Weapon.Category.MELEE) {
            if ((in.fire || in.aim) && p.nextAttack <= 0) {
                boolean heavy = in.aim && !in.fire;
                combat.knife(p, heavy);
                p.nextAttack = heavy ? 1.0f : 0.45f;
                p.animKnife = 1f;
                event(GameEvent.Type.KNIFE_SWING, p.x, p.eyeY(), p.z, p.id);
            }
            return;
        }
        if (w.grenade()) {
            if (in.fire || in.aim) {
                p.throwHold += dt;
            } else if (p.throwHold > 0.12f && p.nextAttack <= 0) {
                float strength = p.throwHold > 0 && lastThrowRight(in) ? 0.45f : 1f;
                throwGrenade(p, w, strength);
            } else p.throwHold = 0;
            prevAim[p.id] = in.aim;
            prevFire[p.id] = in.fire;
            return;
        }
        if (w == Weapon.BOMB) {
            tryPlant(p, in, dt);
            return;
        }
        p.triggerHeld = in.fire;
        if (wants && p.nextAttack <= 0) {
            if (slot.ammo <= 0) {
                if (slot.reserve > 0) startReload(p);
                else if (in.firePressed) event(GameEvent.Type.DRY, p.x, p.y, p.z, p.id);
                p.nextAttack = 0.2f;
                return;
            }
            slot.ammo--;
            p.nextAttack = w.interval;
            p.lastShot = time;
            p.spawnProtect = 0;
            p.animShoot = 1f;
            GameEvent e = event(GameEvent.Type.SHOT, p.x, p.eyeY(), p.z, p.id);
            e.weapon = w;
            combat.fire(p, rng);
            // отдача: сначала вверх, потом «змейкой» в стороны
            p.sprayCount++;
            float up = w.recoilUp * (p.sprayCount < 4 ? 0.8f + p.sprayCount * 0.12f : 1f);
            if (p.crouch > 0.6f) up *= 0.85f;
            p.punchPitch = Math.min(p.punchPitch + up, 9f);
            float side = w.recoilSide * (float) Math.sin(p.sprayCount * 0.75f + p.id) * Math.min(1f, p.sprayCount / 5f);
            p.punchYaw = MathUtil.clamp(p.punchYaw + side + (rng.nextFloat() - 0.5f) * w.recoilSide * 0.4f, -4.5f, 4.5f);
            if (w.scope > 0) p.zoom = 0;
            if (slot.ammo == 0 && slot.reserve > 0) p.nextAttack = Math.max(p.nextAttack, 0.25f);
        }
    }

    private final boolean[] prevAim = new boolean[16], prevFire = new boolean[16];

    private boolean lastThrowRight(Input in) {
        return false;
    }

    private void throwGrenade(Player p, Weapon w, float strength) {
        float s = strength;
        if (prevAim[p.id] && !prevFire[p.id]) s = 0.42f;
        else if (prevAim[p.id] && prevFire[p.id]) s = 0.7f;
        nades.launch(p, w, s);
        switch (w) {
            case HE -> p.he--;
            case FLASH -> p.flash--;
            case SMOKE -> p.smoke--;
            default -> p.fire--;
        }
        p.throwHold = 0;
        p.animThrow = 1f;
        p.nextAttack = 0.6f;
        if (p.grenadeCount() == 0) switchTo(p, bestSlot(p));
    }

    private void cycleGrenade(Player p) {
        Weapon[] order = {Weapon.HE, Weapon.FLASH, Weapon.SMOKE, Weapon.MOLOTOV};
        Weapon cur = p.grenadeWeapon();
        int k = 0;
        for (int i = 0; i < order.length; i++) if (order[i] == cur || (cur == Weapon.INCENDIARY && order[i] == Weapon.MOLOTOV)) k = i;
        for (int s = 1; s <= order.length; s++) {
            Weapon w = order[(k + s) % order.length];
            if (p.count(w) > 0) {
                p.nadeSel = w;
                p.animSwitch = 1f;
                event(GameEvent.Type.SWITCH, p.x, p.y, p.z, p.id).weapon = p.grenadeWeapon();
                return;
            }
        }
    }

    /** Выбрать конкретную гранату (для ботов и колёсика). */
    public void selectGrenade(Player p, Weapon w) {
        if (p.count(w) > 0) p.nadeSel = w;
    }

    public int bestSlot(Player p) {
        if (p.slots[0] != null) return 0;
        if (p.slots[1] != null) return 1;
        return 2;
    }

    public void switchTo(Player p, int s) {
        if (s == p.current) return;
        p.previous = p.current;
        p.current = s;
        p.reloadLeft = 0;
        p.zoom = 0;
        p.throwHold = 0;
        p.plantProgress = 0;
        Weapon w = p.weapon();
        p.switchLeft = w == null ? 0.3f : (w.cat == Weapon.Category.MELEE ? 0.25f : w.grenade() ? 0.35f : 0.45f);
        p.animSwitch = 1f;
        p.sprayCount = 0;
        event(GameEvent.Type.SWITCH, p.x, p.y, p.z, p.id).weapon = w;
    }

    private void startReload(Player p) {
        Weapon w = p.weapon();
        if (!w.gun() || p.reloadLeft > 0) return;
        p.reloadLeft = w.reload;
        p.zoom = 0;
        p.animReload = 1f;
        event(GameEvent.Type.RELOAD, p.x, p.y, p.z, p.id).weapon = w;
    }

    // ================================================================== урон и смерть

    public boolean smokeBlocks(float ax, float ay, float az, float bx, float by, float bz) {
        for (Projectiles.Smoke s : nades.smokes) {
            if (!s.active || s.density() < 0.35f) continue;
            float r = s.radius() * 0.85f;
            // расстояние от центра дыма до отрезка
            float dx = bx - ax, dy = by - ay, dz = bz - az;
            float len2 = dx * dx + dy * dy + dz * dz;
            float t = len2 < 1e-6f ? 0 : MathUtil.clamp(((s.x - ax) * dx + (s.y - ay) * dy + (s.z - az) * dz) / len2, 0, 1);
            float px = ax + dx * t - s.x, py = ay + dy * t - s.y, pz = az + dz * t - s.z;
            if (px * px + py * py * 2.2f + pz * pz < r * r) return true;
        }
        return false;
    }

    public void damage(Player v, Player attacker, Weapon w, float raw, int part, float hx, float hy, float hz, float dirX, float dirZ) {
        if (!v.alive || phase == Phase.MATCH_END) return;
        if (attacker != null && attacker != v && !attacker.enemyOf(v)) return; // без огня по своим
        if (v.spawnProtect > 0 && attacker != null) return;
        if (attacker == v && w != null && !w.grenade()) return;
        float dmg = raw * (w != null && w.gun() || w == Weapon.KNIFE ? Combat.MULT[part] : 1f);
        if (w == Weapon.KNIFE) dmg = raw; // нож — свой расчёт
        int armorLoss = 0;
        boolean armored = v.armor > 0 && (part != Combat.LEGS) && (part != Combat.HEAD || v.helmet);
        if (armored && w != null && w.armorPen > 0) {
            float hp = dmg * w.armorPen;
            float a = (dmg - hp) * 0.5f;
            if (a > v.armor) {
                hp = dmg - v.armor * 2f;
                a = v.armor;
            }
            dmg = hp;
            armorLoss = (int) a;
            v.armor = Math.max(0, v.armor - armorLoss);
        }
        int hpLoss = Math.max(1, Math.round(dmg));
        hpLoss = Math.min(hpLoss, v.health);
        v.health -= hpLoss;
        v.slowTime = Math.max(v.slowTime, 0.35f);
        if (attacker != null && attacker != v) {
            attacker.roundDamage += hpLoss;
            if (v.id < 16) v.damageTo[attacker.id] += hpLoss;
            v.lastAttacker = attacker.id;
            v.lastHurtTime = time;
        }
        GameEvent e = event(GameEvent.Type.HIT, hx, hy, hz, v.id);
        e.other = attacker == null ? -1 : attacker.id;
        e.a = hpLoss;
        e.b = part;
        e.weapon = w;
        e.f = MathUtil.yawOf(-dirX, -dirZ);
        if (armored && armorLoss > 0) event(GameEvent.Type.ARMOR_HIT, hx, hy, hz, v.id);
        if (part == Combat.HEAD && attacker != null && w != null && w.gun()) {
            GameEvent hs = event(GameEvent.Type.HEADSHOT_DING, hx, hy, hz, attacker.id);
            hs.other = v.id;
            hs.a = v.helmet && armored ? 1 : 0;
        }
        if (v.health <= 0) kill(v, attacker, w, part == Combat.HEAD);
    }

    private void kill(Player v, Player killer, Weapon w, boolean head) {
        v.alive = false;
        v.health = 0;
        v.deathTime = 0;
        v.deaths++;
        v.deathYaw = v.yaw;
        v.reloadLeft = 0;
        v.plantProgress = v.defuseProgress = 0;
        // выпадает основное (или пистолет) и бомба
        if (v.slots[0] != null) dropWeapon(v, 0, false);
        else if (v.slots[1] != null && cfg.mode == Mode.COMPETITIVE) dropWeapon(v, 1, false);
        if (v.hasBomb) dropBomb(v);
        GameEvent e = event(GameEvent.Type.KILL, v.x, v.y + 0.9f, v.z, v.id);
        e.other = killer == null ? -1 : killer.id;
        e.weapon = w;
        e.a = head ? 1 : 0;
        if (killer != null && killer != v) {
            killer.kills++;
            killer.roundKills++;
            killer.score += 2;
            if (head) killer.headshots++;
            if (cfg.mode == Mode.COMPETITIVE && w != null) addMoney(killer, w.killReward);
            if (cfg.mode == Mode.GUNGAME) gunGameKill(killer, v, w);
        } else if (killer == v || killer == null) {
            v.score = Math.max(0, v.score - 1);
        }
        // помощь
        for (Player p : players) {
            if (p != killer && p != v && v.damageTo[p.id] >= 40 && p.enemyOf(v)) {
                p.assists++;
                p.score++;
            }
        }
        if (cfg.mode.respawn()) v.respawnIn = cfg.mode == Mode.GUNGAME ? 1.6f : 2.2f;
        if (cfg.mode == Mode.TDM && killer != null && killer != v) {
            if (killer.squad == Team.Squad.BLUE) scoreBlue++;
            else scoreRed++;
        }
        checkEnd();
    }

    private void gunGameKill(Player killer, Player victim, Weapon w) {
        if (w == Weapon.KNIFE && killer.gunGameLevel < Weapon.GUN_GAME.length - 1) {
            victim.gunGameLevel = Math.max(0, victim.gunGameLevel - 1);
        }
        if (killer.gunGameLevel >= Weapon.GUN_GAME.length - 1) {
            if (w == Weapon.KNIFE) {
                killer.gunGameLevel = Weapon.GUN_GAME.length;
                endMatch(killer.squad, EndReason.GUNGAME, killer);
            }
            return;
        }
        if (w == Weapon.GUN_GAME[killer.gunGameLevel] || w == Weapon.KNIFE) {
            killer.gunGameLevel++;
            event(GameEvent.Type.LEVEL_UP, killer.x, killer.y, killer.z, killer.id).a = killer.gunGameLevel;
            if (killer.alive) giveGunGameWeapon(killer);
        }
    }

    private void giveGunGameWeapon(Player p) {
        p.stripAll();
        Weapon w = Weapon.GUN_GAME[Math.min(p.gunGameLevel, Weapon.GUN_GAME.length - 1)];
        if (w != Weapon.KNIFE) p.give(w);
        p.armor = 100;
        p.helmet = true;
        p.current = -1;
        switchTo(p, w == Weapon.KNIFE ? 2 : w.cat.slot());
        p.switchLeft = 0.2f;
    }

    public void addMoney(Player p, int amount) {
        if (cfg.mode != Mode.COMPETITIVE || amount == 0) return;
        p.money = MathUtil.clamp(p.money + amount, 0, 16000);
        if (!p.bot && amount > 0) event(GameEvent.Type.MONEY, p.x, p.y, p.z, p.id).a = amount;
    }

    // ================================================================== выпавшее оружие

    public void dropWeapon(Player p, int slot, boolean thrown) {
        Player.Slot s = p.slots[slot];
        if (s == null) return;
        p.slots[slot] = null;
        Drop d = newDrop();
        d.w = s.w;
        d.ammo = s.ammo;
        d.reserve = s.reserve;
        float f = thrown ? 3.2f : 0.6f;
        d.x = p.x + MathUtil.dirX(p.yaw, 0) * 0.5f;
        d.z = p.z + MathUtil.dirZ(p.yaw, 0) * 0.5f;
        d.y = p.eyeY() - 0.4f;
        d.vy = thrown ? 2f : 0;
        d.yaw = p.yaw;
        d.age = 0;
        pushDrop(d, MathUtil.dirX(p.yaw, 0) * f, MathUtil.dirZ(p.yaw, 0) * f);
        event(GameEvent.Type.DROP, d.x, d.y, d.z, p.id).weapon = s.w;
        if (p.current == slot) switchTo(p, bestSlot(p));
    }

    private float[] dropVel = new float[64];

    private void pushDrop(Drop d, float vx, float vz) {
        int i = drops.indexOf(d);
        if (i * 2 + 1 >= dropVel.length) dropVel = java.util.Arrays.copyOf(dropVel, dropVel.length * 2);
        dropVel[i * 2] = vx;
        dropVel[i * 2 + 1] = vz;
    }

    private Drop newDrop() {
        for (Drop d : drops) if (!d.active) {
            d.active = true;
            return d;
        }
        Drop d = new Drop();
        d.active = true;
        drops.add(d);
        return d;
    }

    private final World.Hit hit = new World.Hit();

    private void tickDrops(float dt) {
        for (int i = 0; i < drops.size(); i++) {
            Drop d = drops.get(i);
            if (!d.active) continue;
            d.age += dt;
            if (d.age > 60f && cfg.mode != Mode.COMPETITIVE) {
                d.active = false;
                continue;
            }
            float floor = map.world.floorBelow(d.x, d.z, d.y + 0.2f);
            float vx = dropVel[i * 2], vz = dropVel[i * 2 + 1];
            if (d.y > floor + 0.05f || d.vy > 0) {
                d.vy -= 15f * dt;
                d.y = Math.max(floor + 0.04f, d.y + d.vy * dt);
                if (d.y <= floor + 0.04f) d.vy = 0;
                float nx = d.x + vx * dt, nz = d.z + vz * dt;
                if (map.world.boxFree(nx - 0.1f, d.y + 0.05f, nz - 0.1f, nx + 0.1f, d.y + 0.2f, nz + 0.1f)) {
                    d.x = nx;
                    d.z = nz;
                }
            }
            dropVel[i * 2] = vx * (1 - dt * 3);
            dropVel[i * 2 + 1] = vz * (1 - dt * 3);
            if (d.age < 0.6f) continue;
            // подбор
            for (Player p : players) {
                if (!p.alive || MathUtil.dist2(p.x, p.z, d.x, d.z) > 0.9f || Math.abs(p.y - d.y) > 1.2f) continue;
                if (d.w == Weapon.BOMB) {
                    if (p.side == Team.T && cfg.mode == Mode.COMPETITIVE) {
                        p.hasBomb = true;
                        bombCarrier = p.id;
                        bombDropped = false;
                        d.active = false;
                        event(GameEvent.Type.PICKUP, d.x, d.y, d.z, p.id).weapon = Weapon.BOMB;
                    }
                    continue;
                }
                if (cfg.mode == Mode.GUNGAME) continue;
                int slot = d.w.cat.slot();
                if (slot < 0 || slot > 1 || p.slots[slot] != null) continue;
                Player.Slot s = new Player.Slot(d.w);
                s.ammo = d.ammo;
                s.reserve = d.reserve;
                p.slots[slot] = s;
                d.active = false;
                event(GameEvent.Type.PICKUP, d.x, d.y, d.z, p.id).weapon = d.w;
                if (p.current == 2 && !p.bot) switchTo(p, slot);
                break;
            }
        }
    }

    /** Подобрать оружие под прицелом (E) с обменом. */
    public boolean useDrop(Player p) {
        Drop best = null;
        float bd = 1.8f;
        for (Drop d : drops) {
            if (!d.active || d.w == Weapon.BOMB) continue;
            float dist = MathUtil.dist(p.x, p.y + 0.5f, p.z, d.x, d.y, d.z);
            if (dist < bd) {
                bd = dist;
                best = d;
            }
        }
        if (best == null || cfg.mode == Mode.GUNGAME) return false;
        int slot = best.w.cat.slot();
        if (slot < 0 || slot > 1) return false;
        if (p.slots[slot] != null) dropWeapon(p, slot, true);
        Player.Slot s = new Player.Slot(best.w);
        s.ammo = best.ammo;
        s.reserve = best.reserve;
        p.slots[slot] = s;
        best.active = false;
        switchTo(p, slot);
        event(GameEvent.Type.PICKUP, best.x, best.y, best.z, p.id).weapon = best.w;
        return true;
    }

    // ================================================================== бомба

    private void dropBomb(Player p) {
        p.hasBomb = false;
        bombCarrier = -1;
        bombDropped = true;
        Drop d = newDrop();
        d.w = Weapon.BOMB;
        d.x = p.x;
        d.y = p.y + 0.6f;
        d.z = p.z;
        d.vy = 1;
        d.age = 0;
        pushDrop(d, MathUtil.dirX(p.yaw, 0) * (p.alive ? 3f : 0.5f), MathUtil.dirZ(p.yaw, 0) * (p.alive ? 3f : 0.5f));
        event(GameEvent.Type.DROP, d.x, d.y, d.z, p.id).weapon = Weapon.BOMB;
        if (p.current == 4) switchTo(p, bestSlot(p));
    }

    public MapData.Site siteAt(float x, float z) {
        if (map.siteA != null && map.siteA.contains(x, z)) return map.siteA;
        if (map.siteB != null && map.siteB.contains(x, z)) return map.siteB;
        return null;
    }

    private void tryPlant(Player p, Input in, float dt) {
        MapData.Site site = siteAt(p.x, p.z);
        boolean can = phase == Phase.LIVE && !bombPlanted && p.hasBomb && p.onGround && site != null;
        if (in.fire && can) {
            if (p.plantProgress == 0) event(GameEvent.Type.BOMB_PLANT_START, p.x, p.y, p.z, p.id);
            p.plantProgress += dt;
            p.vx *= 0.2f;
            p.vz *= 0.2f;
            if (p.plantProgress >= PLANT_TIME) {
                bombPlanted = true;
                bombTimer = BOMB_TIME;
                nextBeep = 0;
                bombX = p.x + MathUtil.dirX(p.yaw, 0) * 0.35f;
                bombZ = p.z + MathUtil.dirZ(p.yaw, 0) * 0.35f;
                bombY = map.world.floorBelow(bombX, bombZ, p.y + 0.5f);
                if (bombY < p.y - 1) bombY = p.y;
                bombSite = site.letter;
                planter = p.id;
                p.hasBomb = false;
                bombCarrier = -1;
                p.plantProgress = 0;
                addMoney(p, 300);
                p.score += 2;
                event(GameEvent.Type.BOMB_PLANTED, bombX, bombY, bombZ, p.id).a = site.letter;
                switchTo(p, bestSlot(p));
            }
        } else p.plantProgress = 0;
    }

    private void tickBomb(float dt) {
        if (cfg.mode != Mode.COMPETITIVE || !bombPlanted || bombDefused || bombExploded) return;
        if (phase != Phase.LIVE) return;
        bombTimer -= dt;
        nextBeep -= dt;
        if (nextBeep <= 0) {
            nextBeep = Math.max(0.12f, bombTimer / BOMB_TIME * 1.1f);
            event(GameEvent.Type.BOMB_BEEP, bombX, bombY, bombZ, -1).f = bombTimer;
        }
        // разминирование
        for (Player p : players) {
            if (!p.alive || p.side != Team.CT) {
                p.defuseProgress = 0;
                continue;
            }
            Input in = inputs[p.id];
            float d = MathUtil.dist(p.x, p.y, p.z, bombX, bombY, bombZ);
            if (in.use && d < 1.9f && p.onGround) {
                if (p.defuseProgress == 0) event(GameEvent.Type.BOMB_DEFUSE_START, bombX, bombY, bombZ, p.id).a = p.defuser ? 1 : 0;
                p.defuseProgress += dt;
                p.vx = p.vz = 0;
                defuser = p.id;
                if (p.defuseProgress >= (p.defuser ? DEFUSE_KIT_TIME : DEFUSE_TIME)) {
                    bombDefused = true;
                    p.defuseProgress = 0;
                    addMoney(p, 300);
                    p.score += 2;
                    event(GameEvent.Type.BOMB_DEFUSED, bombX, bombY, bombZ, p.id);
                    endRound(Team.CT, EndReason.DEFUSE);
                    return;
                }
            } else p.defuseProgress = 0;
        }
        if (bombTimer <= 0) {
            bombExploded = true;
            event(GameEvent.Type.BOMB_EXPLODE, bombX, bombY, bombZ, planter);
            for (Player p : players) {
                if (!p.alive) continue;
                float d = MathUtil.dist(p.x, p.y + 0.9f, p.z, bombX, bombY, bombZ);
                float dmg = 500f * (float) Math.exp(-(d / 9f) * (d / 9f));
                if (dmg > 1) {
                    float a = Math.min(p.armor, dmg * 0.25f);
                    p.armor -= (int) a;
                    damage(p, null, null, dmg - a, Combat.CHEST, p.x, p.y + 1, p.z, 0, 0);
                }
            }
            endRound(Team.T, EndReason.BOMB);
        }
    }

    // ================================================================== покупки

    public boolean inBuyZone(Player p) {
        if (cfg.mode != Mode.COMPETITIVE) return true;
        List<float[]> sp = p.side == Team.T ? map.spawnsT : map.spawnsCT;
        float cx = 0, cz = 0;
        for (float[] s : sp) {
            cx += s[0];
            cz += s[2];
        }
        cx /= sp.size();
        cz /= sp.size();
        return MathUtil.dist2(p.x, p.z, cx, cz) < 17f;
    }

    public boolean canBuy(Player p) {
        if (!p.alive) return false;
        if (cfg.mode == Mode.COMPETITIVE) {
            boolean time = phase == Phase.FREEZE || (phase == Phase.LIVE && ROUND_TIME - roundTime < BUY_TIME);
            return time && inBuyZone(p);
        }
        return cfg.mode == Mode.TDM && phase != Phase.MATCH_END;
    }

    /** Покупка. Возвращает ключ ошибки или null. */
    public String buy(Player p, Weapon w, boolean ammoOnly) {
        if (!canBuy(p)) return "buy.closed";
        if (!w.allowed(p.side.side)) return "buy.team";
        if (ammoOnly) {
            int slot = w.cat.slot();
            Player.Slot s = slot >= 0 && slot < 2 ? p.slots[slot] : null;
            if (s == null || s.w != w) return "buy.none";
            if (s.reserve >= w.reserve) return "buy.full";
            int price = cfg.mode == Mode.COMPETITIVE ? w.ammoPrice() : 0;
            if (p.money < price) return "buy.money";
            p.money -= price;
            s.reserve = w.reserve;
            event(GameEvent.Type.BUY, p.x, p.y, p.z, p.id).weapon = w;
            return null;
        }
        int price = w.price;
        if (w == Weapon.HELMET && p.armor >= 100) price = 350;
        if (cfg.mode != Mode.COMPETITIVE) price = 0;
        switch (w) {
            case KEVLAR -> { if (p.armor >= 100) return "buy.full"; }
            case HELMET -> { if (p.armor >= 100 && p.helmet) return "buy.full"; }
            case DEFUSER -> { if (p.defuser) return "buy.full"; if (p.side != Team.CT) return "buy.team"; }
            case HE -> { if (p.he >= 1) return "buy.full"; }
            case FLASH -> { if (p.flash >= 2) return "buy.full"; }
            case SMOKE -> { if (p.smoke >= 1) return "buy.full"; }
            case MOLOTOV, INCENDIARY -> { if (p.fire >= 1) return "buy.full"; }
            default -> { }
        }
        if (w.grenade() && p.grenadeCount() >= 4) return "buy.full";
        if (p.money < price) return "buy.money";
        int slot = w.cat.slot();
        if (slot == 0 || slot == 1) {
            if (p.slots[slot] != null && p.slots[slot].w == w) return "buy.full";
            if (p.slots[slot] != null) dropWeapon(p, slot, false);
        }
        p.money -= price;
        p.give(w);
        if (slot == 0 || slot == 1) switchTo(p, slot);
        event(GameEvent.Type.BUY, p.x, p.y, p.z, p.id).weapon = w;
        return null;
    }

    // ================================================================== раунды

    private void startRound() {
        round++;
        if (round == halfRound() + 1 && round > 1) {
            // смена сторон: деньги и оружие с нуля
            for (Player p : players) {
                p.money = 800;
                p.stripAll();
            }
            lossStreakT = lossStreakCT = 0;
        }
        nades.clear();
        for (Drop d : drops) if (cfg.mode == Mode.COMPETITIVE) d.active = false;
        bombPlanted = bombDefused = bombExploded = bombDropped = false;
        bombCarrier = -1;
        planter = defuser = -1;
        mvp = null;
        List<Player> ts = new ArrayList<>();
        for (Player p : players) {
            p.side = sideOf(p.squad);
            boolean survived = p.alive && round > 1 && round != halfRound() + 1;
            if (!survived) {
                p.stripAll();
                p.give(p.side == Team.T ? Weapon.GLOCK : Weapon.USP);
            }
            spawn(p, true);
            if (p.side == Team.T) ts.add(p);
        }
        if (!ts.isEmpty()) {
            // бомбу — игроку, если он атакует (как в обычной игре — случайно, но не боту-«снайперу»)
            Player carrier = ts.get(rng.nextInt(ts.size()));
            carrier.hasBomb = true;
            bombCarrier = carrier.id;
        }
        phase = Phase.FREEZE;
        phaseTime = FREEZE;
        roundTime = ROUND_TIME;
        event(GameEvent.Type.ROUND_START, 0, 0, 0, -1).a = round;
        if (ai != null) ai.onRoundStart();
    }

    private void spawn(Player p, boolean roundStart) {
        float[] sp;
        if (cfg.mode == Mode.COMPETITIVE) {
            List<float[]> list = p.side == Team.T ? map.spawnsT : map.spawnsCT;
            int idx = 0;
            for (Player o : players) if (o != p && o.side == p.side && o.id < p.id) idx++;
            sp = list.get(idx % list.size());
        } else sp = safeSpawn(p);
        p.x = sp[0] + (rng.nextFloat() - 0.5f) * 0.4f;
        p.y = sp[1] + 0.05f;
        p.z = sp[2] + (rng.nextFloat() - 0.5f) * 0.4f;
        p.vx = p.vy = p.vz = 0;
        p.yaw = cfg.mode == Mode.COMPETITIVE ? (p.side == Team.T ? 0 : MathUtil.PI) : faceCenter(p);
        p.pitch = 0;
        p.alive = true;
        p.health = 100;
        p.onGround = true;
        p.crouch = 0;
        p.fallStartY = p.y;
        p.resetRound();
        p.deathTime = 0;
        Input in = inputs[p.id];
        in.yaw = p.yaw;
        in.pitch = 0;
        if (cfg.mode != Mode.COMPETITIVE) {
            p.spawnProtect = 1.6f;
            if (cfg.mode == Mode.GUNGAME) giveGunGameWeapon(p);
            else applyLoadout(p);
            if (!roundStart) event(GameEvent.Type.RESPAWN, p.x, p.y, p.z, p.id);
        } else {
            p.current = -1;
            switchTo(p, bestSlot(p));
            p.switchLeft = 0;
        }
    }

    private float faceCenter(Player p) {
        return MathUtil.yawOf(56 - p.x, 60 - p.z);
    }

    /** Выбор снаряжения в командном бою и FFA (без экономики). */
    public final Weapon[] loadoutPrimary = new Weapon[16], loadoutPistol = new Weapon[16];

    private void applyLoadout(Player p) {
        p.stripAll();
        Weapon prim = loadoutPrimary[p.id];
        if (prim == null) prim = p.side == Team.CT ? Weapon.M4 : Weapon.AK;
        if (prim == Weapon.M4 && p.side == Team.T) prim = Weapon.AK;
        if (prim == Weapon.AK && p.side == Team.CT) prim = Weapon.M4;
        Weapon pis = loadoutPistol[p.id];
        if (pis == null) pis = p.side == Team.CT ? Weapon.USP : Weapon.GLOCK;
        p.give(prim);
        p.give(pis);
        p.give(Weapon.HELMET);
        p.give(Weapon.HE);
        p.current = -1;
        switchTo(p, 0);
        p.switchLeft = 0;
    }

    /** Точка возрождения подальше от врагов и вне их видимости. */
    private float[] safeSpawn(Player p) {
        float[] best = null;
        float bestScore = -1e9f;
        List<float[]> cand = new ArrayList<>(map.spawnsAny);
        if (cfg.mode == Mode.TDM) cand.addAll(p.side == Team.T ? map.spawnsT : map.spawnsCT);
        for (float[] s : cand) {
            float minD = 200;
            boolean seen = false;
            for (Player o : players) {
                if (!o.alive || !o.enemyOf(p)) continue;
                float d = MathUtil.dist2(o.x, o.z, s[0], s[2]);
                minD = Math.min(minD, d);
                if (d < 40 && map.world.clear(o.x, o.eyeY(), o.z, s[0], s[1] + 1.6f, s[2], hit)) seen = true;
            }
            float score = Math.min(minD, 45f) - (seen ? 40 : 0) + rng.nextFloat() * 6;
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }

    private void tickPhase(float dt) {
        switch (phase) {
            case FREEZE -> {
                if (phaseTime <= 0) {
                    phase = Phase.LIVE;
                    phaseTime = 0;
                }
            }
            case LIVE -> {
                if (cfg.mode == Mode.COMPETITIVE) {
                    if (roundTime <= 0 && !bombPlanted) endRound(Team.CT, EndReason.TIME);
                } else if (time > 600f) {
                    // ограничение по времени 10 минут
                    Team.Squad w = scoreBlue >= scoreRed ? Team.Squad.BLUE : Team.Squad.RED;
                    if (cfg.mode == Mode.FFA || cfg.mode == Mode.GUNGAME) {
                        Player top = topPlayer();
                        endMatch(top.squad, EndReason.KILL_LIMIT, top);
                    } else endMatch(w, EndReason.KILL_LIMIT, null);
                }
            }
            case ROUND_END -> {
                if (phaseTime <= 0) {
                    if (winnerSquad != null) {
                        phase = Phase.MATCH_END;
                        phaseTime = 9999;
                    } else if (round == halfRound()) {
                        phase = Phase.HALFTIME;
                        phaseTime = HALFTIME_TIME;
                    } else startRound();
                }
            }
            case HALFTIME -> {
                if (phaseTime <= 0) startRound();
            }
            default -> { }
        }
    }

    public Player topPlayer() {
        Player best = players.get(0);
        for (Player p : players) {
            int a = cfg.mode == Mode.GUNGAME ? p.gunGameLevel * 1000 + p.kills : p.kills * 1000 - p.deaths;
            int b = cfg.mode == Mode.GUNGAME ? best.gunGameLevel * 1000 + best.kills : best.kills * 1000 - best.deaths;
            if (a > b) best = p;
        }
        return best;
    }

    private void checkEnd() {
        if (cfg.mode == Mode.COMPETITIVE) {
            if (phase != Phase.LIVE && phase != Phase.FREEZE) return;
            boolean tAlive = false, ctAlive = false;
            for (Player p : players) {
                if (!p.alive) continue;
                if (p.side == Team.T) tAlive = true;
                else ctAlive = true;
            }
            if (!ctAlive) endRound(Team.T, EndReason.ELIMINATION);
            else if (!tAlive && !bombPlanted) endRound(Team.CT, EndReason.ELIMINATION);
        } else if (cfg.mode == Mode.TDM) {
            if (scoreBlue >= cfg.killLimit) endMatch(Team.Squad.BLUE, EndReason.KILL_LIMIT, null);
            else if (scoreRed >= cfg.killLimit) endMatch(Team.Squad.RED, EndReason.KILL_LIMIT, null);
        } else if (cfg.mode == Mode.FFA) {
            for (Player p : players) if (p.kills >= cfg.ffaLimit) endMatch(p.squad, EndReason.KILL_LIMIT, p);
        }
    }

    private void endRound(Team winner, EndReason reason) {
        if (phase == Phase.ROUND_END || phase == Phase.MATCH_END) return;
        phase = Phase.ROUND_END;
        phaseTime = ROUND_END_TIME;
        lastWinner = winner;
        lastReason = reason;
        Team.Squad ws = null;
        for (Player p : players) if (p.side == winner) ws = p.squad;
        if (ws == Team.Squad.BLUE) scoreBlue++;
        else if (ws == Team.Squad.RED) scoreRed++;
        history.add(ws);
        // MVP
        Player best = null;
        for (Player p : players) {
            if (p.side != winner) continue;
            int sc = p.roundKills * 100 + p.roundDamage;
            if (reason == EndReason.DEFUSE && p.id == defuser) sc += 1000;
            if (reason == EndReason.BOMB && p.id == planter) sc += 1000;
            if (best == null || sc > best.roundKills * 100 + best.roundDamage + (reason == EndReason.DEFUSE && best.id == defuser ? 1000 : 0)
                    + (reason == EndReason.BOMB && best.id == planter ? 1000 : 0)) best = p;
        }
        mvp = best;
        if (best != null) best.mvps++;
        // экономика
        int winMoney = reason == EndReason.BOMB || reason == EndReason.DEFUSE ? 3500 : 3250;
        if (winner == Team.T) {
            lossStreakT = 0;
            lossStreakCT = Math.min(lossStreakCT + 1, 4);
        } else {
            lossStreakCT = 0;
            lossStreakT = Math.min(lossStreakT + 1, 4);
        }
        for (Player p : players) {
            if (p.side == winner) addMoney(p, winMoney);
            else {
                int streak = p.side == Team.T ? lossStreakT : lossStreakCT;
                int loss = Math.min(3400, 1400 + 500 * Math.max(0, streak - 1));
                if (p.side == Team.T && bombPlanted) loss += 800;
                // выжившие атакующие без закладки по таймеру не получают денег (как в классике)
                if (p.side == Team.T && reason == EndReason.TIME && p.alive) loss = 0;
                addMoney(p, loss);
            }
        }
        GameEvent e = event(GameEvent.Type.ROUND_END, 0, 0, 0, best == null ? -1 : best.id);
        e.a = winner.ordinal();
        e.b = reason.ordinal();
        int need = cfg.roundsToWin;
        if (scoreBlue >= need) winnerSquad = Team.Squad.BLUE;
        else if (scoreRed >= need) winnerSquad = Team.Squad.RED;
        else if (round >= halfRound() * 2) winnerSquad = scoreBlue >= scoreRed ? Team.Squad.BLUE : Team.Squad.RED; // ничья решается в пользу синих
        if (winnerSquad != null) {
            phaseTime = ROUND_END_TIME + 1;
            lastReason = reason;
        }
    }

    private void endMatch(Team.Squad w, EndReason reason, Player star) {
        if (phase == Phase.MATCH_END) return;
        phase = Phase.MATCH_END;
        phaseTime = 9999;
        winnerSquad = w;
        lastReason = reason;
        mvp = star != null ? star : topPlayer();
        GameEvent e = event(GameEvent.Type.ROUND_END, 0, 0, 0, mvp.id);
        e.a = -1;
        e.b = reason.ordinal();
    }

    public boolean over() {
        return phase == Phase.MATCH_END;
    }

    // ================================================================== вспомогательное

    public int alive(Team side) {
        int n = 0;
        for (Player p : players) if (p.alive && p.side == side) n++;
        return n;
    }

    public int aliveSquad(Team.Squad s) {
        int n = 0;
        for (Player p : players) if (p.alive && p.squad == s) n++;
        return n;
    }

    public void impact(float x, float y, float z, float nx, float ny, float nz, int mat) {
        GameEvent e = event(GameEvent.Type.IMPACT, x, y, z, -1);
        e.a = mat;
        e.f = nx;
        e.data = new float[]{nx, ny, nz};
    }

    public float roundSecondsLeft() {
        if (cfg.mode != Mode.COMPETITIVE) return Math.max(0, 600 - time);
        if (phase == Phase.FREEZE || phase == Phase.HALFTIME) return Math.max(0, phaseTime);
        if (bombPlanted && !bombDefused && !bombExploded) return Math.max(0, bombTimer);
        return Math.max(0, roundTime);
    }
}
