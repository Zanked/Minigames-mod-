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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Мозг бота Murder Mystery. Бот НЕ знает чужих ролей: только то, что видел сам (меч в руке, убийство, бросок,
 * кто стоял у тела), что услышал (крик, обвинения в чате) и что объявлено всем (детектив погиб, лук на полу).
 * <ul>
 *   <li>Невиновный: собирает золото, держится людей, убегает и прячется, покупает/подбирает лук, стреляет в убийцу.</li>
 *   <li>Детектив: патрулирует, смотрит на игроков, идёт к телам, следит за подозрительными, стреляет при уверенности.</li>
 *   <li>Убийца: ведёт себя как все, ищет жертву без свидетелей, подходит шагом, достаёт меч в последний момент,
 *       бросает меч в убегающих, уходит другим маршрутом, избегает тех, у кого лук, «отмазывается» в чате.</li>
 *   <li>Заражённый: охотится; выжившие убегают и отстреливаются.</li>
 * </ul>
 */
public final class MurderBrain {
    private enum Act { WANDER, GOLD, GROUP, FLEE, HIDE, GET_BOW, SHOOT, PATROL, INVESTIGATE, FOLLOW, BLEND, STALK, STRIKE, ESCAPE, EVADE, CHASE, HUNT }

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
    private final Map<UUID, Vec3> lastSeen = new HashMap<>();
    private final List<Seen> visible = new ArrayList<>();

    private record Seen(MurderParticipant p, LivingEntity body, double dist) {}

    private Act act = Act.WANDER;
    private int age, thinkTimer, idleTimer;

    // угрозы и улики
    private LivingEntity threat;
    private Vec3 danger;
    private int dangerTick = -10000;
    private Vec3 lastBody;
    private int lastBodyTick = -10000;
    private boolean investigated = true;

    // движение
    private Vec3 navTarget, wanderTarget;
    private int repath, wanderUntil;

    // бой
    private LivingEntity shootTarget;
    private int draw, attackCd;

    // убийца
    private MurderParticipant victim;
    private int stalkStart, strikeStart, killCooldownUntil, aggressiveUntil;
    private Vec3 escapeFrom, huntTarget;
    private int huntUntil, chasePause;

    MurderBrain(MurderBot bot, MurderMatch m, MurderParticipant me) {
        this.bot = bot;
        this.m = m;
        this.me = me;
        this.diff = me.difficulty;
        this.rng = bot.getRandom();
        this.level = m.level;
        this.thinkTimer = 5 + rng.nextInt(20);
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
            thinkTimer = diff.reactionTicks + rng.nextInt(4);
        }
        perform();
    }

    // ============================================================ восприятие

    private double viewDistance() {
        return diff.viewDistance * (bot.hasEffect(MobEffects.DARKNESS) ? 0.4 : 1.0);
    }

    /** Видит ли бот сущность: дальность, угол обзора, прямая видимость. */
    private boolean sees(LivingEntity e) {
        double d = bot.distanceTo(e);
        if (d > viewDistance()) return false;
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
        return !good() && p.role.killer() == me.role.killer() && p.role == me.role;
    }

    private void perceive() {
        visible.clear();
        threat = null;
        double threatD = 999;
        for (MurderParticipant p : m.participants.values()) {
            if (p == me || !p.active()) continue;
            LivingEntity b = m.body(p);
            if (b == null || !sees(b)) continue;
            double d = bot.distanceTo(b);
            visible.add(new Seen(p, b, d));
            lastSeen.put(p.id, b.position());
            boolean sword = b.getMainHandItem().is(Items.IRON_SWORD);
            boolean bow = b.getMainHandItem().is(Items.BOW) || (b.isUsingItem() && b.getUseItem().is(Items.BOW));
            if (bow) armed.add(p.id);
            if (good()) {
                if (bow && m.mode != Mode.INFECTION) sus.clear(p.id); // у убийцы лука не бывает
                if (sword || p.role == Role.INFECTED && m.mode == Mode.INFECTION) {
                    boolean news = !sus.isCertain(p.id);
                    sus.saw(p.id);
                    if (news && m.mode != Mode.INFECTION) accuse(p, true);
                    danger = b.position();
                    dangerTick = age;
                }
                if (sus.isCertain(p.id) && d < threatD) {
                    threatD = d;
                    threat = b;
                }
            }
        }
        // тела
        for (MurderMatch.Corpse c : m.corpses) {
            if (knownBodies.contains(c.victim()) || !seesPos(c.pos())) continue;
            knownBodies.add(c.victim());
            m.stats.bodiesFound++;
            lastBody = c.pos();
            lastBodyTick = age;
            investigated = false;
            if (good()) {
                danger = c.pos();
                dangerTick = age;
                m.chat.say(me, Topic.FOUND_BODY, 0.35, false);
                // кто стоит над свежим телом — подозрителен
                for (Seen s : visible) {
                    if (s.body.position().distanceTo(c.pos()) < 6 && m.ticks() - c.tick() < 200) {
                        sus.add(s.p.id, diff == MurderDifficulty.EASY ? 0.2 : 0.35);
                        if (sus.of(s.p.id) > 0.5 && rng.nextFloat() < 0.4f) m.chat.say(me, Topic.SUSPECT, 0.6, false, s.p.name, s.p.id);
                    }
                }
            }
        }
        sus.decay(0.0015 * diff.reactionTicks);
    }

    private void accuse(MurderParticipant p, boolean sure) {
        if (!accused.add(p.id)) return;
        m.chat.say(me, sure ? Topic.ACCUSE : Topic.SUSPECT, sure ? 0.85 : 0.5, true, p.name, p.id);
    }

    // ============================================================ решения

    private boolean canShoot() {
        return me.hasBow && me.arrows > 0;
    }

    private void decide() {
        Act before = act;
        if (me.role == Role.MURDERER) decideMurderer();
        else if (me.role == Role.INFECTED) act = Act.CHASE;
        else decideGood();
        if (act != before) {
            navTarget = null;
            repath = 0;
            if (before == Act.SHOOT && bot.isUsingItem()) bot.stopUsingItem();
            draw = 0;
        }
    }

    private void decideGood() {
        if (threat != null && threat.isAlive() && bot.distanceTo(threat) < 24) {
            if (canShoot() && bot.distanceTo(threat) < 30 && bot.hasLineOfSight(threat)) {
                act = Act.SHOOT;
                shootTarget = threat;
            } else {
                if (act != Act.FLEE) m.chat.say(me, Topic.SCARED, 0.12, false);
                act = Act.FLEE;
            }
            return;
        }
        // уверенный (но не 100%) выстрел по подозреваемому
        if (canShoot()) {
            for (Seen s : visible) {
                double v = sus.of(s.p.id);
                if (v >= diff.shootConfidence && s.dist < 28) {
                    act = Act.SHOOT;
                    shootTarget = s.body;
                    return;
                }
            }
        }
        Vec3 bow = m.bowDrop();
        if (bow != null && me.role == Role.INNOCENT && !me.hasBow && bot.position().distanceTo(bow) < 50
                && (threat == null || threat.position().distanceTo(bow) > 10)) {
            act = Act.GET_BOW;
            return;
        }
        boolean scared = age - dangerTick < 300 && !canShoot();
        if (scared) {
            act = (m.aliveGood() <= 3 || rng.nextFloat() < 0.5f) ? Act.HIDE : Act.GROUP;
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
            act = nearestGold(16) != null && rng.nextFloat() < 0.4f ? Act.GOLD : Act.PATROL;
            return;
        }
        if (nearestGold(22) != null && rng.nextFloat() < 0.8f) {
            act = Act.GOLD;
            return;
        }
        act = rng.nextFloat() < 0.35f ? Act.GROUP : Act.WANDER;
    }

    private void decideMurderer() {
        if (!m.prepared()) {
            act = nearestGold(20) != null ? Act.GOLD : Act.BLEND;
            return;
        }
        boolean aggressive = m.lastMinute() || age < aggressiveUntil;
        // кто-то с луком меня видит, пока я с мечом — спрятать меч и уйти
        if (me.hasSword && bot.getMainHandItem().is(Items.IRON_SWORD)) {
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
            act = escapeFrom != null && age < killCooldownUntil - 80 ? Act.ESCAPE : (nearestGold(18) != null ? Act.GOLD : Act.BLEND);
            return;
        }
        MurderParticipant best = null;
        double bestScore = Double.MAX_VALUE;
        for (Seen s : visible) {
            if (!s.p.role.good()) continue;
            int witnesses = witnesses(s.body);
            boolean armedVictim = armed.contains(s.p.id);
            double score = s.dist + witnesses * 25 + (armedVictim ? 18 : 0);
            boolean ok = witnesses == 0 || aggressive;
            if (ok && score < bestScore) {
                bestScore = score;
                best = s.p;
            }
        }
        if (best != null) {
            if (victim != best) stalkStart = age;
            victim = best;
            act = Act.STALK;
            return;
        }
        if (act == Act.STALK && victim != null && victim.active() && age - stalkStart < 400) return; // идём по следу
        if (aggressive) {
            // компас последней минуты: идём к ближайшей жертве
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
        if (rng.nextFloat() < 0.3f && nearestGold(16) != null) {
            act = Act.GOLD;
            return;
        }
        // ищет людей там, где их видел, или обходит дом
        List<Vec3> seen = new ArrayList<>();
        for (MurderParticipant p : m.participants.values())
            if (p.active() && p.role.good() && lastSeen.containsKey(p.id)) seen.add(lastSeen.get(p.id));
        huntTarget = !seen.isEmpty() && rng.nextFloat() < 0.6f ? seen.get(rng.nextInt(seen.size()))
                : m.waypoints.get(rng.nextInt(m.waypoints.size()));
        huntUntil = age + 200 + rng.nextInt(160);
        act = Act.HUNT;
    }

    /** Сколько людей (кроме жертвы и напарника) увидят нападение. */
    private int witnesses(LivingEntity victimBody) {
        int n = 0;
        for (MurderParticipant p : m.participants.values()) {
            if (p == me || !p.active() || partner(p)) continue;
            LivingEntity b = m.body(p);
            if (b == null || b == victimBody) continue;
            double d = Math.min(b.distanceTo(victimBody), b.distanceTo(bot));
            if (d < 20 && (b.hasLineOfSight(victimBody) || b.hasLineOfSight(bot))) n++;
        }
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
        }
        if (act != Act.SHOOT && act != Act.STRIKE && act != Act.CHASE && !(me.role == Role.INFECTED)) {
            if (!bot.getMainHandItem().isEmpty() && !bot.isUsingItem()) bot.hold(ItemStack.EMPTY);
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
        if (speed > 1.1 && bot.onGround() && rng.nextFloat() < 0.06f) bot.getJumpControl().jump();
        return false;
    }

    private void wander(boolean casual) {
        if (wanderTarget == null || age > wanderUntil || goTo(wanderTarget, casual ? 0.9 : 1.0, 1.5)) {
            if (wanderTarget != null && rng.nextFloat() < 0.4f && age <= wanderUntil) {
                look();
                return;
            }
            wanderTarget = m.waypoints.get(rng.nextInt(m.waypoints.size()));
            wanderUntil = age + 300 + rng.nextInt(300);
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
    }

    private void group() {
        Seen near = null;
        for (Seen s : visible) {
            boolean safe = !sus.isCertain(s.p.id) && (!good() || sus.of(s.p.id) < 0.4);
            if (safe && (near == null || s.dist < near.dist)) near = s;
        }
        if (near == null) {
            wander(false);
            return;
        }
        if (near.dist > 4) goTo(near.body.position(), 1.05, 3.5);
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
        if (goTo(navTarget, 1.4, 1.5)) navTarget = null;
    }

    private Vec3 fleeTarget(Vec3 from) {
        Vec3 best = null;
        double bestScore = -1e9;
        List<Vec3> options = new ArrayList<>(m.waypoints);
        if (m.aliveGood() <= 4) options.addAll(m.hidePoints);
        for (Vec3 w : options) {
            double s = w.distanceTo(from) - 0.6 * w.distanceTo(bot.position());
            // не бежать сквозь угрозу
            Vec3 toW = w.subtract(bot.position()).normalize(), toT = from.subtract(bot.position()).normalize();
            if (toW.dot(toT) > 0.5) s -= 30;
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
            double bd = -1;
            List<Vec3> spots = m.hidePoints.isEmpty() ? m.waypoints : m.hidePoints;
            for (Vec3 h : spots) {
                double d = danger == null ? rng.nextDouble() * 10 : h.distanceTo(danger);
                if (d > bd) {
                    bd = d;
                    best = h;
                }
            }
            navTarget = best;
        }
        if (navTarget != null && goTo(navTarget, 1.25, 1.0)) look();
    }

    private void follow() {
        UUID top = sus.top();
        Vec3 at = top == null ? null : lastSeen.get(top);
        if (at == null) {
            act = Act.PATROL;
            return;
        }
        if (bot.position().distanceTo(at) > 8) goTo(at, 1.1, 7);
        else look();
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
        if (!bot.hasLineOfSight(t)) return; // ждём, пока выйдет из-за угла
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
        if (d < strikeRange && age % 8 == 0 && (m.lastMinute() || age < aggressiveUntil || okToStrike(vb))) {
            act = Act.STRIKE;
            strikeStart = age;
            return;
        }
        // подходит как обычный игрок: шагом, иногда глядя по сторонам
        goTo(vb.position(), d > 14 ? 1.15 : 0.95, 2.0);
        if (rng.nextFloat() < 0.05f) look();
    }

    /** Нет свидетелей — бьём; один свидетель — только нетерпеливый убийца и редко. */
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
        // убегает — бросок меча
        boolean fleeing = vb.getDeltaMovement().horizontalDistance() > 0.15;
        if (d > 5 && d < 15 && bot.hasLineOfSight(vb) && throwReady() && (fleeing || rng.nextFloat() < 0.15f)
                && rng.nextDouble() < (diff == MurderDifficulty.HARD ? 0.5 : diff == MurderDifficulty.NORMAL ? 0.25 : 0.1)) {
            throwAt(vb);
            return;
        }
        if (d > 2.6) {
            goTo(vb.position(), 1.35, 1.5);
        } else {
            bot.getNavigation().stop();
        }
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

    private int throwCooldownUntil;

    private boolean throwReady() {
        return age >= throwCooldownUntil;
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
    }

    private void escape() {
        Vec3 from = escapeFrom != null ? escapeFrom : bot.position();
        if (navTarget == null) navTarget = fleeTarget(from);
        if (navTarget == null || goTo(navTarget, act == Act.EVADE ? 1.25 : 1.15, 1.5)) {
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
            wander(false);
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
                if (target != null && target.role == Role.INFECTED) chasePause = age + 40 + rng.nextInt(40); // «попал», отдышался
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
                    accuse(killer, true);
                } else if (kb != null && bot.distanceTo(kb) < 10) {
                    sus.add(killer.id, 0.35);
                }
            }
            if ((victimP.startRole == Role.MURDERER) && saw) m.chat.say(me, Topic.RELIEF, 0.5, true);
            thinkTimer = Math.min(thinkTimer, 2);
        }
        if (me == victim) victim = null;
    }

    /** Видел, как кто-то бросил меч. */
    public void sawThrow(MurderParticipant thrower, LivingEntity from) {
        if (!good() || !sees(from)) return;
        sus.saw(thrower.id);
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
                m.chat.say(me, Topic.DENY, 0.5, true);
                sus.add(accuser, 0.15); // обвинили меня, невиновного — подозрительно
            }
            return;
        }
        if (!good()) return;
        if (sus.isCertain(accuser)) return; // убийца врёт — не верим
        sus.add(target, diff.chatTrust);
        if (sus.of(target) >= 0.9) thinkTimer = Math.min(thinkTimer, 3);
    }

    public void gotBow() {
        m.chat.say(me, Topic.GOT_BOW, 0.4, false);
    }

    public String debug() {
        UUID top = sus.top();
        return me.name + "[" + me.role.ru + "] " + act + " hp=" + (int) bot.getHealth() + " bow=" + me.hasBow + "/" + me.arrows
                + " gold=" + me.goldTotal + " kills=" + me.kills + " sees=" + visible.size()
                + (top != null ? String.format(java.util.Locale.ROOT, " sus=%.2f", sus.of(top)) : "")
                + String.format(java.util.Locale.ROOT, " @%.0f,%.0f,%.0f", bot.getX(), bot.getY(), bot.getZ());
    }
}
