package com.example.miniconsole.murder.bot;

import com.example.miniconsole.bedwars.core.Geometry;
import com.example.miniconsole.murder.MurderMatch;
import com.example.miniconsole.murder.MurderParticipant;
import com.example.miniconsole.murder.core.MurderCore.Mode;
import com.example.miniconsole.murder.core.MurderCore.Role;
import com.example.miniconsole.murder.core.MurderDifficulty;
import com.example.miniconsole.murder.core.MurderPhrases.Topic;
import com.example.miniconsole.murder.core.Suspicion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Мозг бота Murder Mystery. Бот НЕ знает чужих ролей: только то, что видел сам (меч в руке, убийство, бросок,
 * кто последним был рядом с жертвой, кто ходит за ним хвостом), что услышал (крик, обвинения в чате) и что объявлено всем.
 * <p>
 * У каждого бота свой характер (общительный/одиночка, смелый/трус, жадный до золота, болтливый) и свои любимые места,
 * поэтому боты не ходят толпой по одному маршруту.
 * <ul>
 *   <li>Невиновный: золото, свои места, иногда держится приятеля, убегает и прячется в шкафы, жмёт ловушки на убийцу,
 *       запоминает убийцу и напоминает о нём в чате, подозревает «последнего рядом с жертвой».</li>
 *   <li>Детектив: патрулирует, расследует тела, «пасёт» подозреваемого на дистанции, стреляет при уверенности.</li>
 *   <li>Убийца: ведёт себя как все, ищет одиночек, не лезет в лоб на лук, охотится на детектива, если тот один,
 *       жмёт ловушки (темнота/липкий пол) перед ударом, бросает меч в убегающих, уходит и сваливает вину на других.</li>
 *   <li>Заражённый: охотится; выжившие убегают и отстреливаются.</li>
 * </ul>
 */
public final class MurderBrain {
    private enum Act { WANDER, GOLD, GROUP, FLEE, HIDE, GET_BOW, SHOOT, PATROL, INVESTIGATE, FOLLOW, BLEND, STALK, STRIKE, ESCAPE, EVADE, CHASE, HUNT, TRAP }

    private final MurderBot bot;
    private final MurderMatch m;
    private final MurderParticipant me;
    private final MurderDifficulty diff;
    private final RandomSource rng;
    private final ServerLevel level;
    private final Suspicion sus = new Suspicion();
    private final Set<UUID> armed = new HashSet<>();
    private final Set<UUID> knownBodies = new HashSet<>();
    private final Set<UUID> accused = new HashSet<>();
    private final Set<UUID> voiced = new HashSet<>();
    private final Map<UUID, Vec3> lastSeen = new HashMap<>();
    private final Map<UUID, Integer> lastSeenTick = new HashMap<>();
    private final Map<UUID, Integer> closeTicks = new HashMap<>();
    private final List<Seen> visible = new ArrayList<>();
    private final Deque<Vec3> recent = new ArrayDeque<>();

    private record Seen(MurderParticipant p, LivingEntity body, double dist) {}

    // характер
    private final double social, brave, greed, chatty;
    private final List<Vec3> favorites = new ArrayList<>();

    private Act act = Act.WANDER;
    private int age, thinkTimer, idleTimer;

    // угрозы и улики
    private LivingEntity threat;
    private UUID knownKiller;
    private int lastRemind = -10000, lastNear = -10000;
    private Vec3 danger;
    private int dangerTick = -10000;
    private Vec3 lastBody;
    private int lastBodyTick = -10000;
    private boolean investigated = true;
    private UUID buddy;
    private int buddyUntil;

    // движение
    private Vec3 navTarget, wanderTarget;
    private int repath, wanderUntil;

    // бой
    private LivingEntity shootTarget;
    private int draw, attackCd;

    // ловушки
    private int trapIdx = -1;
    private Act afterTrap = Act.FLEE;

    // убийца
    private MurderParticipant victim;
    private int stalkStart, strikeStart, killCooldownUntil, aggressiveUntil, blameAt = -1;
    private Vec3 escapeFrom, huntTarget;
    private int huntUntil, chasePause, throwCooldownUntil;

    MurderBrain(MurderBot bot, MurderMatch m, MurderParticipant me) {
        this.bot = bot;
        this.m = m;
        this.me = me;
        this.diff = me.difficulty;
        this.rng = bot.getRandom();
        this.level = m.level;
        this.thinkTimer = 5 + rng.nextInt(20);
        this.social = rng.nextDouble();
        this.brave = rng.nextDouble();
        this.greed = 0.3 + rng.nextDouble() * 0.7;
        this.chatty = 0.4 + rng.nextDouble() * 0.6;
        // любимые места: несколько точек вокруг случайного «своего» уголка карты
        if (!m.waypoints.isEmpty()) {
            Vec3 anchor = m.waypoints.get(rng.nextInt(m.waypoints.size()));
            List<Vec3> sorted = new ArrayList<>(m.waypoints);
            sorted.sort((a, b) -> Double.compare(a.distanceTo(anchor), b.distanceTo(anchor)));
            for (int i = 0; i < Math.min(6, sorted.size()); i++) favorites.add(sorted.get(i));
        }
    }

    private boolean good() {
        return me.role.good();
    }

    // ============================================================ главный цикл

    void tick() {
        age++;
        if (attackCd > 0) attackCd--;
        if (age % 5 == 0) pickup();
        if (--thinkTimer <= 0) {
            perceive();
            decide();
            talk();
            thinkTimer = diff.reactionTicks + rng.nextInt(4);
        }
        perform();
    }

    // ============================================================ восприятие

    private double viewDistance() {
        return diff.viewDistance * (bot.hasEffect(MobEffects.DARKNESS) || bot.hasEffect(MobEffects.BLINDNESS) ? 0.35 : 1.0);
    }

    /** Видит ли бот сущность: дальность, угол обзора, прямая видимость; присевшего видно хуже. */
    private boolean sees(LivingEntity e) {
        double d = bot.distanceTo(e);
        double range = viewDistance() * (e.isCrouching() ? 0.5 : 1.0);
        if (e.hasEffect(MobEffects.INVISIBILITY)) range = 3;
        if (d > range) return false;
        if (d > 2.5) {
            Vec3 look = bot.getViewVector(1f);
            Vec3 to = e.getEyePosition().subtract(bot.getEyePosition()).normalize();
            if (!diff.inFov(look.dot(to))) return false;
        }
        return bot.hasLineOfSight(e);
    }

    private boolean seesPos(Vec3 pos) {
        if (bot.position().distanceTo(pos) > viewDistance()) return false;
        Vec3 eye = bot.getEyePosition();
        return level.clip(new ClipContext(eye, pos.add(0, 0.4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot))
                .getType() == HitResult.Type.MISS;
    }

    private boolean partner(MurderParticipant p) {
        return !good() && p.role == me.role;
    }

    private void perceive() {
        visible.clear();
        threat = null;
        double threatD = 999;
        int now = m.ticks();
        for (MurderParticipant p : m.participants.values()) {
            if (p == me || !p.active()) continue;
            LivingEntity b = m.body(p);
            if (b == null || !sees(b)) continue;
            double d = bot.distanceTo(b);
            visible.add(new Seen(p, b, d));
            lastSeen.put(p.id, b.position());
            lastSeenTick.put(p.id, now);
            boolean sword = b.getMainHandItem().is(Items.IRON_SWORD);
            boolean bow = b.getMainHandItem().is(Items.BOW) || (b.isUsingItem() && b.getUseItem().is(Items.BOW));
            if (bow) armed.add(p.id);
            if (!good()) continue;
            if (bow && m.mode != Mode.INFECTION && !sus.isCertain(p.id)) sus.clear(p.id); // у убийцы лука не бывает
            if (sword || p.role == Role.INFECTED && m.mode == Mode.INFECTION) {
                boolean news = !sus.isCertain(p.id);
                sus.saw(p.id);
                if (m.mode != Mode.INFECTION) {
                    knownKiller = p.id;
                    if (news) accuse(p, true);
                }
                danger = b.position();
                dangerTick = age;
            }
            // поведение, которое настораживает живого игрока
            if (m.mode != Mode.INFECTION) {
                Vec3 v = b.getDeltaMovement().multiply(1, 0, 1);
                Vec3 toMe = bot.position().subtract(b.position()).multiply(1, 0, 1);
                if (d < 9 && b.isSprinting() && v.lengthSqr() > 0.01 && toMe.lengthSqr() > 0.01 && v.normalize().dot(toMe.normalize()) > 0.8) {
                    sus.add(p.id, 0.04); // бежит прямо на меня
                }
                int close = closeTicks.getOrDefault(p.id, 0);
                close = d < 8 ? close + diff.reactionTicks : Math.max(0, close - diff.reactionTicks * 2);
                if (close > 500) { // ходит за мной хвостом уже ~25 с
                    sus.add(p.id, 0.15);
                    close = 0;
                }
                closeTicks.put(p.id, close);
            }
            boolean dangerous = sus.isCertain(p.id) || (sus.of(p.id) >= 0.75 && d < 7);
            if (dangerous && d < threatD) {
                threatD = d;
                threat = b;
            }
        }
        if (knownKiller != null) {
            MurderParticipant k = m.participants.get(knownKiller);
            if (k == null || !k.active()) knownKiller = null;
        }
        // тела: вспоминаем, кто последним был рядом с жертвой
        for (MurderMatch.Corpse c : m.corpses) {
            if (knownBodies.contains(c.victim()) || !seesPos(c.pos())) continue;
            knownBodies.add(c.victim());
            sus.clear(c.victim());
            m.stats.bodiesFound++;
            lastBody = c.pos();
            lastBodyTick = age;
            investigated = false;
            if (!good()) continue;
            danger = c.pos();
            dangerTick = age;
            m.chat.say(me, Topic.FOUND_BODY, 0.3 * chatty, false);
            for (Map.Entry<UUID, Vec3> e : lastSeen.entrySet()) {
                if (e.getKey().equals(me.id) || e.getKey().equals(c.victim())) continue;
                int when = lastSeenTick.getOrDefault(e.getKey(), -10000);
                if (e.getValue().distanceTo(c.pos()) < 10 && Math.abs(when - c.tick()) < 600) {
                    sus.add(e.getKey(), 0.32 * (1.0 - Math.abs(when - c.tick()) / 600.0));
                }
            }
            for (Seen s : visible) {
                if (s.body.position().distanceTo(c.pos()) < 6 && now - c.tick() < 200) sus.add(s.p.id, 0.3);
            }
        }
        sus.decay(0.0012 * diff.reactionTicks);
    }

    private void accuse(MurderParticipant p, boolean sure) {
        if (!accused.add(p.id)) return;
        m.chat.say(me, sure ? Topic.ACCUSE : Topic.SUSPECT, sure ? 0.9 : 0.5 * chatty, true, p.name, p.id);
        lastRemind = age;
    }

    /** Живое общение: напомнить про убийцу, предупредить, поделиться подозрением. */
    private void talk() {
        if (!good() || m.mode == Mode.INFECTION) return;
        if (knownKiller != null) {
            MurderParticipant k = m.participants.get(knownKiller);
            if (k == null) return;
            boolean near = false;
            for (Seen s : visible) if (s.p == k && s.dist < 16) near = true;
            if (near && age - lastNear > 300) {
                lastNear = age;
                m.chat.say(me, Topic.NEAR, 0.6 * chatty, true, k.name, k.id);
            } else if (age - lastRemind > 700 + rng.nextInt(700)) {
                lastRemind = age;
                m.chat.say(me, Topic.REMIND, 0.5 * chatty, false, k.name, k.id);
            }
            return;
        }
        UUID top = sus.top();
        if (top != null && sus.of(top) >= 0.5 && voiced.add(top)) {
            MurderParticipant p = m.participants.get(top);
            if (p != null) m.chat.say(me, Topic.SUSPECT, 0.6 * chatty, false, p.name, p.id);
        }
    }

    // ============================================================ решения

    private boolean canShoot() {
        return me.hasBow && me.arrows > 0;
    }

    private void decide() {
        Act before = act;
        if (act == Act.TRAP && trapIdx >= 0 && m.trapReady(trapIdx)) return; // идём жать кнопку
        if (me.role == Role.MURDERER) decideMurderer();
        else if (me.role == Role.INFECTED) act = Act.CHASE;
        else decideGood();
        if (act != before) {
            navTarget = null;
            repath = 0;
            if (before == Act.SHOOT && bot.isUsingItem()) bot.stopUsingItem();
            if (before == Act.HIDE) bot.setShiftKeyDown(false);
            draw = 0;
        }
    }

    /** Готовая ловушка рядом со мной, в которой сейчас стоит {@code target} (а я — нет). */
    private int trapFor(MurderParticipant target, double maxDist) {
        for (int i = 0; i < m.map.traps.size(); i++) {
            if (!m.trapReady(i)) continue;
            String kind = m.map.traps.get(i).kind();
            if (!good() && kind.equals("glow")) continue; // убийце подсветка не нужна
            if (bot.position().distanceTo(m.trapButton(i)) > maxDist) continue;
            List<MurderParticipant> inside = m.inTrap(i);
            if (!inside.contains(target)) continue;
            if (inside.contains(me) && !kind.equals("glow")) continue;
            return i;
        }
        return -1;
    }

    private void decideGood() {
        if (threat != null && threat.isAlive() && bot.distanceTo(threat) < 24) {
            MurderParticipant tp = m.participant(threat);
            if (canShoot() && bot.distanceTo(threat) < 30 && bot.hasLineOfSight(threat)) {
                act = Act.SHOOT;
                shootTarget = threat;
            } else if (tp != null && (trapIdx = trapFor(tp, 10)) >= 0) {
                act = Act.TRAP;
                afterTrap = Act.FLEE;
            } else {
                if (act != Act.FLEE) m.chat.say(me, Topic.SCARED, 0.1 * chatty, false);
                act = Act.FLEE;
            }
            return;
        }
        if (canShoot()) {
            for (Seen s : visible) {
                double v = sus.of(s.p.id);
                if (v >= diff.shootConfidence && s.dist < 28 && !armed.contains(s.p.id)) {
                    act = Act.SHOOT;
                    shootTarget = s.body;
                    return;
                }
            }
        }
        Vec3 bow = m.bowDrop();
        if (bow != null && me.role == Role.INNOCENT && !me.hasBow && bot.position().distanceTo(bow) < 60
                && (brave > 0.3 || bot.position().distanceTo(bow) < 20)
                && (threat == null || threat.position().distanceTo(bow) > 10)) {
            act = Act.GET_BOW;
            return;
        }
        boolean scared = age - dangerTick < 200 + (int) ((1 - brave) * 300) && !canShoot();
        if (scared) {
            boolean few = m.aliveGood() <= 3;
            act = (few || brave < 0.4) ? Act.HIDE : (social > 0.5 && pickBuddy() ? Act.GROUP : Act.WANDER);
            return;
        }
        if (me.role == Role.DETECTIVE || (me.role == Role.SURVIVOR && canShoot())) {
            if (!investigated && lastBody != null && age - lastBodyTick < 900) {
                act = Act.INVESTIGATE;
                return;
            }
            UUID top = sus.top();
            if (top != null && sus.of(top) > 0.3 && lastSeen.containsKey(top)) {
                act = Act.FOLLOW;
                return;
            }
            act = nearestGold(14) != null && rng.nextDouble() < greed * 0.5 ? Act.GOLD : Act.PATROL;
            return;
        }
        if (act == Act.GROUP && age < buddyUntil) return;
        if (nearestGold(20) != null && rng.nextDouble() < greed * 0.85) {
            act = Act.GOLD;
            return;
        }
        if (rng.nextDouble() < social * 0.45 && pickBuddy()) {
            act = Act.GROUP;
            return;
        }
        act = Act.WANDER;
    }

    private boolean pickBuddy() {
        List<Seen> ok = new ArrayList<>();
        for (Seen s : visible) if (sus.of(s.p.id) < 0.3 && s.dist < 20) ok.add(s);
        if (ok.isEmpty()) return false;
        buddy = ok.get(rng.nextInt(ok.size())).p.id;
        buddyUntil = age + 300 + rng.nextInt(400);
        return true;
    }

    private void decideMurderer() {
        if (blameAt > 0 && age >= blameAt) {
            blameAt = -1;
            blame();
        }
        if (!m.prepared()) {
            act = nearestGold(20) != null ? Act.GOLD : Act.BLEND;
            return;
        }
        boolean aggressive = m.lastMinute() || age < aggressiveUntil;
        // кто-то с луком меня видит, пока я с мечом — спрятать меч и уйти
        if (bot.getMainHandItem().is(Items.IRON_SWORD)) {
            for (Seen s : visible) {
                if (armed.contains(s.p.id) && s.dist < 22 && s.body.hasLineOfSight(bot) && !aggressive) {
                    bot.hold(ItemStack.EMPTY);
                    act = Act.EVADE;
                    escapeFrom = s.body.position();
                    return;
                }
            }
        }
        if (act == Act.STRIKE && victim != null && victim.active() && age - strikeStart < 160) return;
        if (age < killCooldownUntil && !aggressive) {
            if (escapeFrom != null && age < killCooldownUntil - 80) act = Act.ESCAPE;
            else if (nearestGold(18) != null && rng.nextDouble() < greed) act = Act.GOLD;
            else act = social > 0.5 && pickBuddy() ? Act.GROUP : Act.BLEND;
            return;
        }
        MurderParticipant best = null;
        double bestScore = Double.MAX_VALUE;
        for (Seen s : visible) {
            if (!s.p.role.good()) continue;
            int witnesses = witnesses(s.body);
            boolean armedVictim = armed.contains(s.p.id);
            double score = s.dist + witnesses * 25;
            // детектив один — главный приоритет; с луком в толпе — опасен
            if (armedVictim) score += witnesses == 0 && diff != MurderDifficulty.EASY ? -12 : 18;
            boolean ok = witnesses == 0 || aggressive;
            if (ok && score < bestScore) {
                bestScore = score;
                best = s.p;
            }
        }
        if (best != null) {
            int trap = trapFor(best, 14);
            if (trap >= 0 && witnessesNear(m.trapButton(trap)) == 0 && rng.nextDouble() < 0.7) {
                victim = best;
                trapIdx = trap;
                afterTrap = Act.STALK;
                act = Act.TRAP;
                return;
            }
            if (victim != best) stalkStart = age;
            victim = best;
            act = Act.STALK;
            return;
        }
        if (act == Act.STALK && victim != null && victim.active() && age - stalkStart < 400) return;
        if (aggressive) {
            MurderParticipant near = null;
            double nd = 1e9;
            for (MurderParticipant p : m.participants.values()) {
                if (!p.active() || !p.role.good()) continue;
                LivingEntity b = m.body(p);
                if (b != null && bot.distanceTo(b) < nd) {
                    nd = bot.distanceTo(b);
                    near = p;
                }
            }
            if (near != null) {
                if (victim != near) stalkStart = age;
                victim = near;
                act = Act.STALK;
                return;
            }
        }
        if (act == Act.HUNT && huntTarget != null && age < huntUntil) return;
        if (rng.nextDouble() < greed * 0.4 && nearestGold(16) != null) {
            act = Act.GOLD;
            return;
        }
        List<Vec3> seen = new ArrayList<>();
        int now = m.ticks();
        for (MurderParticipant p : m.participants.values())
            if (p.active() && p.role.good() && lastSeen.containsKey(p.id) && now - lastSeenTick.getOrDefault(p.id, 0) < 900)
                seen.add(lastSeen.get(p.id));
        huntTarget = !seen.isEmpty() && rng.nextFloat() < 0.6f ? seen.get(rng.nextInt(seen.size())) : pickWaypoint(true);
        huntUntil = age + 200 + rng.nextInt(160);
        act = Act.HUNT;
    }

    /** После убийства — свалить вину на кого-то (как делают хитрые игроки) или придумать алиби. */
    private void blame() {
        List<MurderParticipant> cands = new ArrayList<>();
        for (MurderParticipant p : m.participants.values()) {
            if (p == me || !p.active() || partner(p) || !p.role.good()) continue;
            if (lastSeen.containsKey(p.id)) cands.add(p);
        }
        if (cands.isEmpty()) {
            m.chat.say(me, Topic.ALIBI, 0.3, false);
            return;
        }
        MurderParticipant p = cands.get(rng.nextInt(cands.size()));
        m.chat.say(me, Topic.SUSPECT, 0.7, false, p.name, p.id);
    }

    /** Сколько людей (кроме жертвы и напарника) увидят нападение. */
    private int witnesses(LivingEntity victimBody) {
        int n = 0;
        for (MurderParticipant p : m.participants.values()) {
            if (p == me || !p.active() || partner(p)) continue;
            LivingEntity b = m.body(p);
            if (b == null || b == victimBody) continue;
            if (b.hasEffect(MobEffects.DARKNESS) || b.hasEffect(MobEffects.BLINDNESS)) continue; // в темноте не видно
            double d = Math.min(b.distanceTo(victimBody), b.distanceTo(bot));
            if (d < 20 && (b.hasLineOfSight(victimBody) || b.hasLineOfSight(bot))) n++;
        }
        return n;
    }

    private int witnessesNear(Vec3 pos) {
        int n = 0;
        for (Seen s : visible) if (!partner(s.p) && s.body.position().distanceTo(pos) < 12) n++;
        return n;
    }

    // ============================================================ действия

    private void perform() {
        switch (act) {
            case SHOOT -> shoot();
            case FLEE -> flee();
            case HIDE -> hide();
            case GET_BOW -> {
                Vec3 bow = m.bowDrop();
                if (bow == null || me.hasBow) {
                    thinkTimer = 0;
                    return;
                }
                goTo(bow, 1.3, 0.6);
            }
            case GOLD, BLEND -> {
                ItemEntity g = nearestGold(act == Act.GOLD ? 24 : 14);
                if (g != null) goTo(g.position(), 1.0, 0.5);
                else wander(act == Act.BLEND);
            }
            case WANDER, PATROL -> wander(false);
            case GROUP -> group();
            case INVESTIGATE -> {
                if (lastBody == null || goTo(lastBody, 1.2, 2.5)) {
                    investigated = true;
                    look();
                    thinkTimer = Math.min(thinkTimer, 10);
                }
            }
            case FOLLOW -> follow();
            case STALK -> stalk();
            case STRIKE -> strike();
            case ESCAPE, EVADE -> escape();
            case CHASE -> chase();
            case HUNT -> {
                if (huntTarget == null || goTo(huntTarget, 1.05, 2.0)) {
                    look();
                    if (age % 20 == 0) thinkTimer = 0;
                }
            }
            case TRAP -> pressTrap();
        }
        if (act != Act.SHOOT && act != Act.STRIKE && act != Act.CHASE && me.role != Role.INFECTED) {
            if (!bot.getMainHandItem().isEmpty() && !bot.isUsingItem()) bot.hold(ItemStack.EMPTY);
        }
        avoidCrowd();
    }

    /** Живые игроки не стоят кучей: если вокруг толпа — отойти (кроме тех, кто держится приятеля). */
    private void avoidCrowd() {
        if (age % 20 != 7 || act == Act.GROUP || act == Act.STRIKE || act == Act.SHOOT || act == Act.FLEE || act == Act.TRAP) return;
        int close = 0;
        for (Seen s : visible) if (s.dist < 2.6) close++;
        if (close >= 2) {
            wanderTarget = pickWaypoint(false);
            wanderUntil = age + 200 + rng.nextInt(200);
            if (act == Act.GOLD || act == Act.INVESTIGATE) act = Act.WANDER;
            navTarget = null;
        }
    }

    private void pressTrap() {
        if (trapIdx < 0 || !m.trapReady(trapIdx)) {
            act = afterTrap;
            thinkTimer = 0;
            return;
        }
        Vec3 btn = m.trapButton(trapIdx);
        if (bot.getEyePosition().distanceTo(btn) < 3.2 || goTo(btn, 1.3, 1.6)) {
            bot.getLookControl().setLookAt(btn.x, btn.y, btn.z);
            bot.swing(InteractionHand.MAIN_HAND, true);
            m.triggerTrap(trapIdx, me);
            trapIdx = -1;
            act = afterTrap;
            if (act == Act.STALK) {
                stalkStart = age;
                aggressiveUntil = age + 100; // темнота/липкий пол — бить сразу
            }
            navTarget = null;
        }
    }

    // ---- движение

    private boolean goTo(Vec3 dest, double speed, double arrive) {
        double dx = dest.x - bot.getX(), dz = dest.z - bot.getZ();
        if (dx * dx + dz * dz < arrive * arrive && Math.abs(dest.y - bot.getY()) < 2) {
            bot.getNavigation().stop();
            return true;
        }
        if (--repath <= 0 || navTarget == null || navTarget.distanceToSqr(dest) > 4 || bot.getNavigation().isDone()) {
            if (!m.allowPath()) {
                repath = 1;
                return false;
            }
            navTarget = dest;
            repath = 20 + rng.nextInt(15);
            Path p = bot.getNavigation().createPath(BlockPos.containing(dest), 0);
            if (p != null) bot.getNavigation().moveTo(p, speed);
        }
        bot.setSprinting(speed > 1.1);
        if (speed > 1.1 && bot.onGround() && rng.nextFloat() < 0.05f) bot.getJumpControl().jump();
        return false;
    }

    /** Куда пойти: свои любимые места, не туда, где только что был, и не в толпу (если не общительный). */
    private Vec3 pickWaypoint(boolean anywhere) {
        if (m.waypoints.isEmpty()) return bot.position();
        Vec3 best = null;
        double bestScore = -1e9;
        int now = m.ticks();
        for (int tries = 0; tries < 12; tries++) {
            Vec3 w = !anywhere && !favorites.isEmpty() && rng.nextDouble() < 0.55
                    ? favorites.get(rng.nextInt(favorites.size()))
                    : m.waypoints.get(rng.nextInt(m.waypoints.size()));
            double score = rng.nextDouble() * 2;
            for (Vec3 r : recent) if (r.distanceTo(w) < 4) score -= 3;
            int crowd = 0;
            for (Map.Entry<UUID, Vec3> e : lastSeen.entrySet()) {
                if (now - lastSeenTick.getOrDefault(e.getKey(), -10000) < 300 && e.getValue().distanceTo(w) < 7) crowd++;
            }
            score += crowd * (social - 0.6) * 1.5;
            score -= w.distanceTo(bot.position()) / 45.0;
            if (w.distanceTo(bot.position()) < 3) score -= 4;
            if (score > bestScore) {
                bestScore = score;
                best = w;
            }
        }
        recent.addLast(best);
        if (recent.size() > 4) recent.removeFirst();
        return best;
    }

    private void wander(boolean casual) {
        if (wanderTarget == null || age > wanderUntil) {
            wanderTarget = pickWaypoint(false);
            wanderUntil = age + 300 + rng.nextInt(400);
        }
        double speed = casual ? 0.9 : 0.95 + social * 0.1;
        if (goTo(wanderTarget, speed, 1.8)) {
            look();
            if (rng.nextFloat() < 0.012f) wanderUntil = age; // постоял, осмотрелся — дальше
        }
    }

    private void look() {
        if (--idleTimer > 0) return;
        idleTimer = 15 + rng.nextInt(40);
        if (!visible.isEmpty() && rng.nextFloat() < 0.6f) {
            Seen s = visible.get(rng.nextInt(visible.size()));
            bot.getLookControl().setLookAt(s.body, 30f, 30f);
        } else {
            bot.getLookControl().setLookAt(bot.getX() + rng.nextGaussian() * 6, bot.getEyeY(), bot.getZ() + rng.nextGaussian() * 6);
        }
        if (rng.nextFloat() < 0.04f && bot.onGround()) bot.getJumpControl().jump();
    }

    private void group() {
        MurderParticipant bp = buddy == null ? null : m.participants.get(buddy);
        LivingEntity b = bp == null ? null : m.body(bp);
        if (b == null || sus.of(buddy) >= 0.4 || age > buddyUntil) {
            buddy = null;
            act = Act.WANDER;
            thinkTimer = 0;
            return;
        }
        double d = bot.distanceTo(b);
        if (d > 5) goTo(b.position(), d > 12 ? 1.15 : 1.0, 4.0);
        else look();
    }

    private void flee() {
        LivingEntity t = threat;
        Vec3 from = t != null ? t.position() : danger;
        if (from == null) {
            thinkTimer = 0;
            return;
        }
        if (navTarget == null || age % 40 == 0) navTarget = fleeTarget(from);
        if (navTarget != null && goTo(navTarget, 1.4, 1.5)) navTarget = null;
    }

    private Vec3 fleeTarget(Vec3 from) {
        Vec3 best = null;
        double bestScore = -1e9;
        List<Vec3> options = new ArrayList<>(m.waypoints);
        if (m.aliveGood() <= 4 || brave < 0.4) options.addAll(m.hidePoints);
        for (Vec3 w : options) {
            double s = w.distanceTo(from) - 0.6 * w.distanceTo(bot.position());
            Vec3 toW = w.subtract(bot.position()).normalize(), toT = from.subtract(bot.position()).normalize();
            if (toW.dot(toT) > 0.5) s -= 30; // не бежать сквозь угрозу
            if (s > bestScore) {
                bestScore = s;
                best = w;
            }
        }
        return best;
    }

    private void hide() {
        if (navTarget == null || age % 200 == 0) {
            Vec3 best = null;
            double bd = -1e9;
            List<Vec3> spots = m.hidePoints.isEmpty() ? m.waypoints : m.hidePoints;
            for (Vec3 h : spots) {
                double d = (danger == null ? 20 : h.distanceTo(danger)) - h.distanceTo(bot.position()) * 0.4 + rng.nextDouble() * 6;
                if (d > bd) {
                    bd = d;
                    best = h;
                }
            }
            navTarget = best;
        }
        if (navTarget != null && goTo(navTarget, 1.25, 0.8)) {
            look();
            if (!bot.isShiftKeyDown() && rng.nextFloat() < 0.3f) bot.setShiftKeyDown(true); // присел в шкафу
        } else if (bot.isShiftKeyDown()) {
            bot.setShiftKeyDown(false);
        }
    }

    private void follow() {
        UUID top = sus.top();
        Vec3 at = top == null ? null : lastSeen.get(top);
        if (at == null) {
            act = Act.PATROL;
            return;
        }
        // держать дистанцию: не подходить вплотную к возможному убийце
        double d = bot.position().distanceTo(at);
        if (d > 11) goTo(at, 1.1, 9);
        else if (d < 6) goTo(bot.position().add(bot.position().subtract(at).normalize().scale(4)), 1.1, 1.0);
        else {
            bot.getNavigation().stop();
            bot.getLookControl().setLookAt(at.x, at.y + 1.5, at.z);
        }
        if (canShoot() && sus.of(top) >= diff.shootConfidence) thinkTimer = 0;
    }

    // ---- стрельба

    private void shoot() {
        LivingEntity t = shootTarget;
        if (t == null || !t.isAlive() || !canShoot() || bot.distanceTo(t) > 34) {
            if (bot.isUsingItem()) bot.stopUsingItem();
            draw = 0;
            thinkTimer = 0;
            act = Act.WANDER;
            return;
        }
        bot.getNavigation().stop();
        bot.getLookControl().setLookAt(t, 40f, 40f);
        if (draw == 0) {
            bot.hold(new ItemStack(Items.BOW));
            bot.startUsingItem(InteractionHand.MAIN_HAND);
        }
        draw++;
        int need = switch (diff) {
            case EASY -> 26;
            case NORMAL -> 19;
            case HARD -> 14;
        };
        if (draw < need) return;
        if (!bot.hasLineOfSight(t)) return;
        // не стрелять, если на линии огня кто-то другой
        Vec3 toT = t.position().subtract(bot.position()).normalize();
        for (Seen s : visible) {
            if (s.body == t || s.dist > bot.distanceTo(t)) continue;
            if (toT.dot(s.body.position().subtract(bot.position()).normalize()) > 0.985) return;
        }
        Arrow a = new Arrow(level, bot, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        double[] aim = Geometry.lead(bot.getX(), bot.getEyeY(), bot.getZ(), t.getX(), t.getY() + t.getBbHeight() * 0.55, t.getZ(),
                t.getDeltaMovement().x, 0, t.getDeltaMovement().z, 2.8);
        double dx = aim[0] - bot.getX(), dy = aim[1] - a.getY(), dz = aim[2] - bot.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        a.shoot(dx, dy + h * 0.12, dz, 3.0f, diff.aimError);
        a.pickup = AbstractArrow.Pickup.DISALLOWED;
        level.addFreshEntity(a);
        level.playSound(null, bot.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f, 1f);
        me.arrows--;
        m.shot(me);
        bot.stopUsingItem();
        draw = 0;
        thinkTimer = Math.min(thinkTimer, 6);
    }

    // ---- убийца

    private void stalk() {
        if (victim == null || !victim.active()) {
            act = Act.BLEND;
            return;
        }
        LivingEntity vb = m.body(victim);
        if (vb == null) {
            act = Act.BLEND;
            return;
        }
        double d = bot.distanceTo(vb);
        double strikeRange = switch (diff) {
            case EASY -> 3.5;
            case NORMAL -> 5;
            case HARD -> 6.5;
        };
        boolean rush = m.lastMinute() || age < aggressiveUntil;
        // вооружённая жертва смотрит прямо на меня — не лезть в лоб, обойти сбоку
        Vec3 toMe = bot.position().subtract(vb.position()).normalize();
        boolean facing = vb.getViewVector(1f).dot(toMe) > 0.6;
        if (facing && armed.contains(victim.id) && !rush && d < 10) {
            Vec3 side = new Vec3(-toMe.z, 0, toMe.x).scale((victim.id.hashCode() & 1) == 0 ? 5 : -5);
            goTo(vb.position().add(side).subtract(toMe.scale(3)), 1.0, 1.5);
            return;
        }
        if (d < strikeRange && age % 8 == 0 && (rush || okToStrike(vb))) {
            act = Act.STRIKE;
            strikeStart = age;
            return;
        }
        goTo(vb.position(), d > 14 ? 1.15 : 0.95, 2.0);
        if (rng.nextFloat() < 0.05f) look();
    }

    private boolean okToStrike(LivingEntity vb) {
        int w = witnesses(vb);
        return w == 0 || w == 1 && rng.nextDouble() > diff.murderPatience + 0.55;
    }

    private void strike() {
        LivingEntity vb = victim == null ? null : m.body(victim);
        if (vb == null || !victim.active()) {
            afterKill();
            return;
        }
        me.hasSword = true;
        bot.hold(new ItemStack(Items.IRON_SWORD));
        double d = bot.distanceTo(vb);
        bot.getLookControl().setLookAt(vb, 40f, 40f);
        boolean fleeing = vb.getDeltaMovement().horizontalDistance() > 0.15;
        if (d > 5 && d < 15 && bot.hasLineOfSight(vb) && age >= throwCooldownUntil && (fleeing || armed.contains(victim.id))
                && rng.nextDouble() < (diff == MurderDifficulty.HARD ? 0.5 : diff == MurderDifficulty.NORMAL ? 0.25 : 0.1)) {
            throwAt(vb);
            return;
        }
        if (d > 2.6) goTo(vb.position(), 1.35, 1.5);
        else bot.getNavigation().stop();
        if (d <= 2.9 && attackCd <= 0) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            attackCd = 10 + rng.nextInt(4);
            if (rng.nextDouble() < (diff == MurderDifficulty.EASY ? 0.7 : 0.92)) {
                m.melee(me, victim);
                if (!victim.alive || victim.role == Role.INFECTED) afterKill();
            }
        }
        if (d > 20 || age - strikeStart > 200) {
            bot.hold(ItemStack.EMPTY);
            act = Act.BLEND;
        }
    }

    private void throwAt(LivingEntity t) {
        double[] aim = Geometry.lead(bot.getX(), bot.getEyeY(), bot.getZ(), t.getX(), t.getY() + 1, t.getZ(),
                t.getDeltaMovement().x, 0, t.getDeltaMovement().z, 1.9);
        double dx = aim[0] - bot.getX(), dy = aim[1] - bot.getEyeY(), dz = aim[2] - bot.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0) + (float) rng.nextGaussian() * diff.aimError * 0.5f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        if (m.throwSword(me, bot, pitch, yaw)) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            throwCooldownUntil = age + 100;
        }
    }

    private void afterKill() {
        bot.hold(ItemStack.EMPTY);
        escapeFrom = bot.position();
        int calm = switch (diff) {
            case EASY -> 520;
            case NORMAL -> 440;
            case HARD -> 360;
        };
        killCooldownUntil = age + (m.lastMinute() ? 60 : calm + rng.nextInt(200));
        victim = null;
        act = Act.ESCAPE;
        navTarget = null;
        if (diff != MurderDifficulty.EASY && rng.nextDouble() < 0.45) blameAt = age + 200 + rng.nextInt(300);
    }

    private void escape() {
        Vec3 from = escapeFrom != null ? escapeFrom : bot.position();
        if (navTarget == null) navTarget = fleeTarget(from);
        if (navTarget == null || goTo(navTarget, act == Act.EVADE ? 1.25 : 1.1, 1.5)) {
            navTarget = null;
            act = Act.BLEND;
        }
    }

    // ---- заражённый

    private void chase() {
        LivingEntity best = null;
        double bd = 999;
        for (MurderParticipant p : m.participants.values()) {
            if (!p.role.good()) continue;
            LivingEntity b = m.body(p);
            if (b == null) continue;
            double d = bot.distanceTo(b);
            boolean known = sees(b) || d < 10;
            if (known && d < bd) {
                bd = d;
                best = b;
            }
        }
        bot.hold(new ItemStack(Items.IRON_SWORD));
        if (best == null) {
            if (huntTarget == null || age > huntUntil || goTo(huntTarget, 1.05, 2.0)) {
                huntTarget = pickWaypoint(true);
                huntUntil = age + 300;
            }
            return;
        }
        if (age < chasePause) {
            look();
            return;
        }
        goTo(best.position(), bd < 8 ? 1.25 : 1.05, 1.2);
        if (bd <= 2.8 && attackCd <= 0) {
            bot.swing(InteractionHand.MAIN_HAND, true);
            attackCd = 14 + rng.nextInt(6);
            MurderParticipant target = m.participant(best);
            if (rng.nextDouble() < (diff == MurderDifficulty.EASY ? 0.5 : 0.7)) {
                m.melee(me, target);
                if (target != null && target.role == Role.INFECTED) chasePause = age + 40 + rng.nextInt(40);
            }
            if (rng.nextFloat() < 0.1f) m.chat.say(me, Topic.INFECTED_GROWL, 0.3, false);
        }
    }

    // ============================================================ подбор

    private ItemEntity goldCache;
    private int goldCacheAge = -100;
    private double goldCacheRadius;

    /** Ближайшее золото; поиск сущностей не чаще раза в 10 тиков. */
    private ItemEntity nearestGold(double radius) {
        if (age - goldCacheAge < 10 && goldCacheRadius == radius && (goldCache == null || goldCache.isAlive())) return goldCache;
        goldCacheAge = age;
        goldCacheRadius = radius;
        return goldCache = findGold(radius);
    }

    private ItemEntity findGold(double radius) {
        ItemEntity best = null;
        double bd = radius;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, bot.getBoundingBox().inflate(radius, 4, radius),
                e -> e.getItem().is(Items.GOLD_INGOT))) {
            double d = e.distanceTo(bot);
            // к этому золоту уже кто-то ближе — не бежим наперегонки толпой
            for (Seen s : visible) if (s.body.distanceTo(e) < d - 3) d += 6;
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    private void pickup() {
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, bot.getBoundingBox().inflate(0.8, 0.5, 0.8))) {
            if (!e.isAlive() || e.hasPickUpDelay()) continue;
            if (e.getItem().is(Items.GOLD_INGOT)) {
                int n = e.getItem().getCount();
                bot.take(e, n);
                e.discard();
                m.gold(me, n);
            } else if (e.getTags().contains("mm_bow") && m.canPickBow(me)) {
                bot.take(e, 1);
                e.discard();
                m.bowPicked(me);
            }
        }
    }

    // ============================================================ что бот узнаёт со стороны

    /** Кто-то погиб. Бот узнаёт, только если видел или слышал. */
    public void witnessDeath(MurderParticipant victimP, MurderParticipant killer, MurderMatch.Cause cause, Vec3 pos) {
        boolean saw = seesPos(pos);
        boolean heard = bot.position().distanceTo(pos) < 14;
        if (victimP == victim) victim = null;
        if (!saw && !heard) return;
        if (good()) {
            danger = pos;
            dangerTick = age;
            lastBody = pos;
            lastBodyTick = age;
            investigated = false;
            if (killer != null && (cause == MurderMatch.Cause.SWORD || cause == MurderMatch.Cause.THROW)) {
                LivingEntity kb = m.body(killer);
                if (kb != null && sees(kb)) {
                    sus.saw(killer.id);
                    knownKiller = killer.id;
                    accuse(killer, true);
                } else if (kb != null && bot.distanceTo(kb) < 10) {
                    sus.add(killer.id, 0.35);
                }
            }
            if (victimP.startRole == Role.MURDERER && saw) {
                m.chat.say(me, Topic.RELIEF, 0.5, true);
                if (victimP.id.equals(knownKiller)) knownKiller = null;
            }
            thinkTimer = Math.min(thinkTimer, 2);
        }
    }

    /** Видел, как кто-то бросил меч. */
    public void sawThrow(MurderParticipant thrower, LivingEntity from) {
        if (!good() || !sees(from)) return;
        sus.saw(thrower.id);
        if (m.mode != Mode.INFECTION) knownKiller = thrower.id;
        accuse(thrower, true);
        danger = from.position();
        dangerTick = age;
        thinkTimer = Math.min(thinkTimer, 2);
    }

    /** Услышал обвинение в чате. */
    public void heardAccusation(UUID accuser, UUID target) {
        if (target.equals(me.id)) {
            if (!good()) {
                aggressiveUntil = age + 400; // раскрыли — терять нечего
                m.chat.say(me, Topic.MURDERER_BLUFF, 0.5, true);
            } else {
                m.chat.say(me, rng.nextBoolean() ? Topic.DENY : Topic.ALIBI, 0.5, true);
                sus.add(accuser, 0.15); // обвинили меня, невиновного — подозрительно
            }
            return;
        }
        if (!good()) return;
        if (sus.isCertain(accuser) || sus.of(accuser) > 0.5) return; // убийце и подозрительным не верим
        sus.add(target, diff.chatTrust * (0.7 + chatty * 0.3));
        if (sus.of(target) >= 0.75) { // обвинили уже несколько человек — держаться подальше
            dangerTick = age;
            thinkTimer = Math.min(thinkTimer, 3);
        }
    }

    public void gotBow() {
        m.chat.say(me, Topic.GOT_BOW, 0.4 * chatty, false);
    }

    public String debug() {
        UUID top = sus.top();
        MurderParticipant kk = knownKiller == null ? null : m.participants.get(knownKiller);
        return me.name + "[" + me.role.ru + "] " + act + " bow=" + me.hasBow + "/" + me.arrows
                + " gold=" + me.goldTotal + " kills=" + me.kills + " sees=" + visible.size()
                + (top != null ? String.format(java.util.Locale.ROOT, " sus=%.2f", sus.of(top)) : "")
                + (kk != null ? " knows=" + kk.name : "")
                + String.format(java.util.Locale.ROOT, " soc=%.1f @%.0f,%.0f,%.0f", social, bot.getX(), bot.getY(), bot.getZ());
    }
}
