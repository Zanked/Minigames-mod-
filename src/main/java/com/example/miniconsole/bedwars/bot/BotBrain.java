package com.example.miniconsole.bedwars.bot;

import com.example.miniconsole.bedwars.core.Balance;
import com.example.miniconsole.bedwars.core.BotDifficulty;
import com.example.miniconsole.bedwars.core.BotRole;
import com.example.miniconsole.bedwars.core.BotState;
import com.example.miniconsole.bedwars.core.ChatPhrases.Topic;
import com.example.miniconsole.bedwars.core.Currency;
import com.example.miniconsole.bedwars.core.Geometry;
import com.example.miniconsole.bedwars.core.GoalPlanner;
import com.example.miniconsole.bedwars.core.GoalPlanner.Goal;
import com.example.miniconsole.bedwars.core.PurchasePlanner;
import com.example.miniconsole.bedwars.core.Upgrade;
import com.example.miniconsole.bedwars.match.Kit;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchTeam;
import com.example.miniconsole.bedwars.match.Participant;
import com.example.miniconsole.bedwars.shop.ShopLogic;
import com.example.miniconsole.bedwars.world.ArenaWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Мозг бота, который играет «как человек».
 * <ul>
 *   <li>Решения принимаются с задержкой реакции (по сложности), цель выбирает {@link GoalPlanner}.</li>
 *   <li>Мосты строит как игрок: присев, спиной вперёд, глядя вниз, блок за блоком у самого края.</li>
 *   <li>Клатч — с реакцией: смотрит вниз и ставит блок под ноги, иногда не успевает.</li>
 *   <li>Бегает спринт-прыжками, в бою стрейфит, бьёт криты в прыжке, делает W-tap и jump-reset.</li>
 *   <li>Ест яблоки и натягивает лук с настоящей анимацией, смотрит по сторонам, не стоит истуканом.</li>
 *   <li>Не «пылесосит» генератор: ресурсы делятся между стоящими рядом.</li>
 *   <li>Слушается приказов тиммейтов из чата и сам иногда пишет в чат.</li>
 * </ul>
 * Поиск пути ограничен общим бюджетом матча, чтобы сервер не лагал.
 */
public final class BotBrain {
    private enum Material { BRIDGE, INNER, OUTER }

    private final BotEntity bot;
    private final Match m;
    private final Participant me;
    private final BotDifficulty diff;
    private final BotState s;
    private final RandomSource rng;
    private final ServerLevel level;

    private Goal goal = Goal.COLLECT;
    private int thinkTimer;
    private int age;

    // бой
    private LivingEntity target;
    private int attackCd;
    private int bowCharge;
    private int useTicks;               // ест или пьёт
    private int strafeDir = 1;
    private int strafeTimer;
    private int wtap;
    private LivingEntity alarmTarget;
    private int alarmTicks;
    private LivingEntity unreachable;
    private int unreachableUntil;

    // ходьба и мосты
    private Vec3 navTarget;
    private int repathTimer;
    private boolean bridging;
    private boolean bridgeBuilding;
    private int[] bridgeLaunch;
    private List<int[]> bridgeCells = new ArrayList<>();
    private int bridgeIdx;
    private int bridgeTimer;
    private int bridgeLaunchTimer;
    private Vec3 lastPos = Vec3.ZERO;
    private int stuckChecks;

    // копание, постройка, покупки
    private BlockPos digPos;
    private int digProgress, digTotal;
    private int buildTimer;
    private List<BlockPos> defenseInner = List.of(), defenseOuter = List.of();
    private int shopTimer;
    private int stayTicks;
    private MatchTeam rushTarget;
    private double approachAngle;
    private final double collectSide;

    // клатч
    private boolean clutchDecided, clutchWill;
    private int clutchDelay;

    // «живость»
    private int idleTimer;

    // сторож прогресса: если 10 с ничего не происходит — сменить план
    private Vec3 progressPos = Vec3.ZERO;
    private int progressTick;
    private Goal bannedGoal;
    private int bannedUntil;
    private int recoveries;

    // выбраться наверх, если оказались ниже уровня островов (после клатча)
    private boolean climbing;
    private int climbStandY;
    private int climbSteps;

    BotBrain(BotEntity bot, Match m, Participant me) {
        this.bot = bot;
        this.m = m;
        this.me = me;
        this.diff = me.difficulty;
        this.s = me.botState;
        this.rng = bot.getRandom();
        this.level = m.level;
        this.approachAngle = rng.nextDouble() * Math.PI * 2;
        this.collectSide = rng.nextBoolean() ? 1 : -1;
        this.thinkTimer = 5 + rng.nextInt(15);
        computeDefense();
    }

    private MatchTeam team() {
        return m.team(me);
    }

    // ============================================================ главный цикл

    void tick() {
        age++;
        s.goalTicks++;
        if (attackCd > 0) attackCd--;
        if (alarmTicks > 0) alarmTicks--;
        if (wtap > 0) wtap--;
        if (me.orderTicks > 0 && --me.orderTicks == 0) me.order = BotState.Order.NONE;
        jumpReset();
        if (useTicks > 0) {
            tickUse();
            return;
        }
        clutch();
        if (climbing) {
            tickClimb();
            return;
        }
        if (age % 5 == 0) pickup();
        if (age % 100 == 37) shareWithMates();
        if (--thinkTimer <= 0) {
            think();
            thinkTimer = diff.reactionTicks + rng.nextInt(5);
        }
        execute();
        if (age % 40 == 0) checkStuck();
        if (age % 20 == 0) watchdog();
    }

    /** Отметить, что дело движется (поставил/сломал блок, купил, сдвинулся). */
    private void progress() {
        progressTick = age;
        progressPos = bot.position();
    }

    /**
     * Сторож: если бот 10 секунд не сдвинулся и ничего не сделал (а цель не «постоять»),
     * он сбрасывает план, на 15 секунд «обижается» на эту цель и при необходимости выбирается наверх.
     */
    private void watchdog() {
        if (bot.position().distanceTo(progressPos) > 1.2) progress();
        boolean stationary = goal == Goal.COLLECT || ((goal == Goal.DIAMONDS || goal == Goal.MID) && stayTicks > 0) || goal == Goal.DEFEND
                || goal == Goal.HELP || useTicks > 0;
        if (stationary) {
            progressTick = Math.max(progressTick, age - 100);
            return;
        }
        if (age - progressTick < 200) return;
        recoveries++;
        bannedGoal = goal;
        bannedUntil = age + 300;
        resetMotor();
        progress();
        if (bot.onGround() && bot.getY() < m.surfaceY + 0.6) startClimb();
        thinkTimer = 0;
    }

    /** Ловушка сработала у нашей кровати — бежим защищать. */
    public void alarm(LivingEntity intruder) {
        alarmTarget = intruder;
        alarmTicks = 200;
        thinkTimer = Math.min(thinkTimer, diff.reactionTicks);
    }

    /** Получили удар — подпрыгнуть в момент удара, чтобы уменьшить отбрасывание (как опытные игроки). */
    private void jumpReset() {
        if (bot.hurtTime == bot.hurtDuration - 1 && bot.onGround() && rng.nextDouble() < diff.strafeSkill * 0.7) {
            bot.getJumpControl().jump();
        }
    }

    // ============================================================ восприятие и решение

    private void think() {
        MatchTeam t = team();
        s.health = bot.getHealth();
        s.second = m.second();
        s.ownBedAlive = t.bedAlive;
        s.role = me.role;
        s.armorTier = me.armorTier;
        s.pickTier = me.pickTier;
        s.axeTier = me.axeTier;
        s.shears = me.shears;
        s.order = me.order;
        Vec3 bed = t.bedCenter();
        s.atHome = bot.position().distanceTo(t.spawn) < Balance.BASE_RADIUS;

        LivingEntity nearest = null;
        double nearestD = 999;
        int nearBed = 0;
        boolean ranged = (s.bowTier > 0 && s.arrows > 0) || s.fireballs > 0;
        long now = level.getGameTime();
        for (Participant p : m.all()) {
            if (p.team == me.team) continue;
            LivingEntity e = m.body(p);
            if (e == null) continue;
            boolean seen = perceives(e);
            if (seen) t.sightings.put(p.id, new MatchTeam.Sighting(e.getX(), e.getY(), e.getZ(), now));
            // о врагах у кровати знаем, только если их кто-то из команды заметил недавно
            MatchTeam.Sighting known = t.sightings.get(p.id);
            boolean fresh = known != null && now - known.tick() < 60;
            if (fresh && known.pos().distanceTo(bed) < Balance.BASE_RADIUS) nearBed++;
            if (!seen) continue;
            double d = bot.distanceTo(e);
            if (e == unreachable && age < unreachableUntil && !ranged) continue;
            if (d < nearestD) {
                nearestD = d;
                nearest = e;
            }
        }
        if (nearBed > 0) {
            if (now - t.bedThreatTick > 400) m.chat.say(me, Topic.SPOTTED, 0.4, false);
            t.bedThreatTick = now;
        }
        s.bedThreatRecent = now - t.bedThreatTick < 1200;
        s.teamRush = t.rushTarget != null && now < t.rushUntil && t.rushTarget.bedAlive && !t.rushTarget.eliminated;
        Vec3 mid = nearestEmerald();
        s.midDist = mid == null ? 999 : bot.position().distanceTo(mid);
        LivingEntity hurtBy = bot.getLastHurtByMob();
        Participant hp = hurtBy == null ? null : m.participant(hurtBy);
        if (hurtBy != null && hurtBy.isAlive() && hp != null && hp.team != me.team
                && bot.distanceTo(hurtBy) < 12 && bot.tickCount - bot.getLastHurtByMobTimestamp() < 100) {
            nearest = hurtBy;
            nearestD = bot.distanceTo(hurtBy);
        }
        target = nearest;
        s.nearestEnemyDist = nearestD;
        s.nearestEnemyVisible = nearest != null && bot.hasLineOfSight(nearest);
        s.enemiesNearOwnBed = t.bedAlive ? nearBed : 0;

        int enemyTeams = 0;
        boolean beds = false;
        for (MatchTeam o : m.activeTeams()) {
            if (o.color == me.team || o.eliminated) continue;
            enemyTeams++;
            if (o.bedAlive) beds = true;
        }
        s.aliveEnemyTeams = enemyTeams;
        s.enemyBedsAlive = beds;
        Vec3 dia = nearestDiamond();
        s.diamondIslandDist = dia == null ? 999 : bot.position().distanceTo(dia);
        s.resourcesAtGenerator = itemsNear(t.generator, 2.0) >= 6;
        if (age % 40 < diff.reactionTicks + 5) s.defenseMissing = countMissingDefense();
        LivingEntity helpBody = helpTarget();
        s.helpDist = helpBody == null ? 999 : bot.distanceTo(helpBody);

        if (s.health < 9 && s.gapples > 0 && (target == null || nearestD > 3 || s.health < 5)) {
            startUse(new ItemStack(Items.GOLDEN_APPLE));
            s.gapples--;
            return;
        }
        if (s.potionsSpeed > 0 && me.role == BotRole.HUNTER && target != null && nearestD < 20
                && !bot.hasEffect(MobEffects.MOVEMENT_SPEED)) {
            s.potionsSpeed--;
            bot.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Balance.SPEED_TICKS, 1));
            level.playSound(null, bot.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.8f, 1f);
        }

        boolean canItem = PurchasePlanner.nextItem(s) != null;
        boolean canUpgrade = PurchasePlanner.nextUpgrade(s) != null;
        Goal next = chooseGoal(canItem, canUpgrade);
        if (alarmTicks > 0 && t.bedAlive && next != Goal.FIGHT) next = Goal.DEFEND;
        if (next != goal) {
            goal = next;
            s.goalTicks = 0;
            resetMotor();
            shopTimer = 0;
            stayTicks = 0;
        }
    }

    private Goal chooseGoal(boolean canItem, boolean canUpgrade) {
        if (bannedGoal == null || age >= bannedUntil) return GoalPlanner.choose(s, canItem, canUpgrade, goal);
        Goal best = Goal.COLLECT;
        double bestScore = -1;
        for (var e : GoalPlanner.score(s, canItem, canUpgrade, goal == bannedGoal ? null : goal).entrySet()) {
            if (e.getKey() == bannedGoal) continue;
            if (e.getValue() > bestScore) {
                bestScore = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    /**
     * Видит ли бот врага как живой игрок: дальность, угол обзора, прямая видимость.
     * Присевший (шифт) за укрытием не виден и не слышен; бегущего рядом слышно и за спиной.
     */
    private boolean perceives(LivingEntity e) {
        double d = bot.distanceTo(e);
        boolean sneaking = e.isCrouching();
        if (e.hasEffect(MobEffects.INVISIBILITY)) return d < (sneaking ? 1.5 : 3.5);
        boolean hurtByIt = e == bot.getLastHurtByMob() && bot.tickCount - bot.getLastHurtByMobTimestamp() < 60;
        if (hurtByIt) return true;
        double range = diff.viewDistance * (sneaking ? 0.35 : 1.0);
        if (d > range) return false;
        // шаги: не присевшего слышно и за спиной
        if (!sneaking && d < diff.hearing) return true;
        Vec3 look = bot.getViewVector(1f);
        Vec3 to = e.getEyePosition().subtract(bot.getEyePosition());
        if (to.lengthSqr() > 1e-4 && look.dot(to.normalize()) < diff.fovCos) return false;
        if (!bot.hasLineOfSight(e)) return false;
        // присевшего у края или за блоком видно хуже: заметить можно не сразу
        return !sneaking || d < 4 || rng.nextFloat() < 0.35f;
    }

    private Vec3 nearestEmerald() {
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        for (Vec3 v : m.map.emeraldGens) {
            Vec3 w = ArenaWorld.world(m.map, v);
            double d = w.distanceTo(bot.position());
            if (d < bestD) {
                bestD = d;
                best = w;
            }
        }
        return best;
    }

    private LivingEntity helpTarget() {
        if (me.order != BotState.Order.HELP || me.helpTarget == null) return null;
        Participant who = m.participants.get(me.helpTarget);
        return who == null ? null : m.body(who);
    }

    private void resetMotor() {
        bridging = false;
        bridgeBuilding = false;
        navTarget = null;
        repathTimer = 0;
        if (bowCharge > 0) bot.stopUsingItem();
        bowCharge = 0;
        if (digPos != null) {
            level.destroyBlockProgress(bot.getId(), digPos, -1);
            digPos = null;
        }
        stand();
        bot.getNavigation().stop();
        bot.hold(ItemStack.EMPTY);
    }

    private void crouch() {
        if (bot.getPose() != Pose.CROUCHING) {
            bot.setPose(Pose.CROUCHING);
            bot.setShiftKeyDown(true);
        }
    }

    private void stand() {
        if (bot.getPose() == Pose.CROUCHING) {
            bot.setPose(Pose.STANDING);
            bot.setShiftKeyDown(false);
        }
    }

    // ============================================================ исполнение целей

    private void execute() {
        MatchTeam t = team();
        switch (goal) {
            case FIGHT -> {
                if (target != null && target.isAlive()) combat(target);
                else thinkTimer = 0;
            }
            case RETREAT -> {
                goTo(t.spawn, 1.3, 1.5);
                if (target != null && bot.distanceTo(target) < 2.5) combat(target);
            }
            case DEFEND -> {
                LivingEntity intruder = intruder(t);
                if (intruder != null) combat(intruder);
                else if (goTo(bedStand(t), 1.15, 1.5)) idle(true);
            }
            case FORTIFY -> fortify(t);
            case COLLECT -> collect(t);
            case SHOP -> {
                if (goTo(t.itemShop, 1.15, 2.6)) {
                    bot.getLookControl().setLookAt(t.itemShop.x, t.itemShop.y + 1.5, t.itemShop.z);
                    if (++shopTimer >= 10 + rng.nextInt(6)) {
                        int bought = 0;
                        PurchasePlanner.Purchase p;
                        while (bought < 6 && (p = PurchasePlanner.nextItem(s)) != null && ShopLogic.botBuy(m, me, p.offer())) {
                            bought++;
                            m.stats.purchases++;
                        }
                        shopTimer = -30;
                        thinkTimer = 0;
                        progress();
                    }
                }
            }
            case UPGRADE -> {
                if (goTo(t.upgradeShop, 1.15, 2.6)) {
                    bot.getLookControl().setLookAt(t.upgradeShop.x, t.upgradeShop.y + 1.5, t.upgradeShop.z);
                    if (++shopTimer >= 10) {
                        PurchasePlanner.Purchase p = PurchasePlanner.nextUpgrade(s);
                        if (p != null && ShopLogic.upgrade(m, me, null, p.upgrade()) == null) m.stats.purchases++;
                        shopTimer = -30;
                        thinkTimer = 0;
                    }
                }
            }
            case DIAMONDS -> {
                Vec3 g = nearestDiamond();
                if (g == null) {
                    thinkTimer = 0;
                    return;
                }
                if (goTo(g, 1.2, 1.3)) {
                    idle(false);
                    if (++stayTicks > 900 || s.money(Currency.DIAMOND) >= diamondGoal()) {
                        stayTicks = 0;
                        if (me.order == BotState.Order.DIAMONDS) me.order = BotState.Order.NONE;
                        thinkTimer = 0;
                    }
                }
            }
            case MID -> {
                Vec3 g = nearestEmerald();
                if (g == null) {
                    thinkTimer = 0;
                    return;
                }
                // не стоять прямо на генераторе — рядом, по-разному у разных ботов
                Vec3 spot = g.add(Math.cos(approachAngle) * 1.6, 0, Math.sin(approachAngle) * 1.6);
                if (goTo(spot, 1.2, 1.3)) {
                    idle(true);
                    if (++stayTicks > 500 + rng.nextInt(200) || s.money(Currency.EMERALD) >= 8) {
                        stayTicks = 0;
                        bannedGoal = Goal.MID;
                        bannedUntil = age + 1200;
                        thinkTimer = 0;
                    }
                }
            }
            case ATTACK_BED -> attackBed();
            case HUNT -> hunt();
            case HELP -> {
                LivingEntity who = helpTarget();
                if (who == null) {
                    me.order = BotState.Order.NONE;
                    thinkTimer = 0;
                    return;
                }
                LivingEntity enemy = nearestEnemyTo(who.position(), 10);
                if (enemy != null) combat(enemy);
                else if (goTo(who.position(), 1.3, 3.0)) idle(true);
            }
        }
    }

    /** Постоять у генератора, но сбоку — чтобы и игрок мог подойти. Ресурсы всё равно делятся. */
    private void collect(MatchTeam t) {
        double yaw = Math.toRadians(t.yaw);
        Vec3 side = new Vec3(Math.cos(yaw) * collectSide, 0, Math.sin(yaw) * collectSide);
        Vec3 spot = t.generator.add(side.scale(0.9));
        if (goTo(spot, 1.0, 0.8)) idle(false);
    }

    private int diamondGoal() {
        Upgrade[] wish = {Upgrade.SHARPNESS, Upgrade.PROTECTION, Upgrade.FORGE};
        for (Upgrade u : wish) {
            int price = u.priceFor(s.level(u));
            if (price > 0) return price;
        }
        return 6;
    }

    /** Ожидание «по-человечески»: смотрит на тиммейтов и по сторонам, иногда прыгает и переминается. */
    private void idle(boolean watchful) {
        if (--idleTimer > 0) return;
        idleTimer = 15 + rng.nextInt(45);
        double r = rng.nextDouble();
        LivingEntity mate = nearestMate(10);
        if (mate != null && r < 0.3) {
            bot.getLookControl().setLookAt(mate, 30f, 30f);
        } else if (watchful && target != null) {
            bot.getLookControl().setLookAt(target, 30f, 30f);
        } else {
            bot.getLookControl().setLookAt(bot.getX() + rng.nextGaussian() * 6, bot.getEyeY() + rng.nextGaussian(), bot.getZ() + rng.nextGaussian() * 6);
        }
        if (r > 0.85 && bot.onGround()) bot.getJumpControl().jump();
        else if (r > 0.7 && safeSide(strafeDir)) bot.getMoveControl().strafe(0f, strafeDir * 0.3f);
    }

    private LivingEntity nearestMate(double radius) {
        LivingEntity best = null;
        double bestD = radius;
        for (Participant p : team().members) {
            if (p == me) continue;
            LivingEntity b = m.body(p);
            if (b == null) continue;
            double d = bot.distanceTo(b);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    private LivingEntity nearestEnemyTo(Vec3 pos, double radius) {
        LivingEntity best = null;
        double bestD = radius;
        for (Participant p : m.all()) {
            if (p.team == me.team) continue;
            LivingEntity b = m.body(p);
            if (b == null) continue;
            double d = b.position().distanceTo(pos);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    // ============================================================ ходьба и мосты

    /** Идёт к точке; если пешком не дойти — строит мост. true — уже на месте (в радиусе {@code arrive}). */
    private boolean goTo(Vec3 dest, double speed, double arrive) {
        double dx = dest.x - bot.getX(), dz = dest.z - bot.getZ();
        if (dx * dx + dz * dz < arrive * arrive && Math.abs(dest.y - bot.getY()) < 2.5) {
            if (!bridging) bot.getNavigation().stop();
            bridging = false;
            stand();
            return true;
        }
        if (bridging) {
            tickBridge();
            return false;
        }
        stand();
        PathNavigation nav = bot.getNavigation();
        if (--repathTimer <= 0 || navTarget == null || navTarget.distanceToSqr(dest) > 4) {
            if (!m.allowPath()) {
                repathTimer = 1;
                return false;
            }
            navTarget = dest;
            repathTimer = 25 + rng.nextInt(15);
            Path path = nav.createPath(BlockPos.containing(dest), 1);
            if (path != null && path.canReach()) nav.moveTo(path, speed);
            else if (path != null && partialHelps(path, dest)) nav.moveTo(path, speed); // по уже готовому мосту
            else if (!startBridge(dest) && path != null) nav.moveTo(path, speed);
        }
        // спринт-прыжки по твёрдой земле на длинной дистанции — как живой игрок
        boolean longWay = dx * dx + dz * dz > 49;
        bot.setSprinting(speed > 1.05 && longWay);
        if (longWay && bot.onGround() && !nav.isDone() && speed > 1.05 && !onPlacedBlock()
                && rng.nextDouble() < 0.12 + diff.strafeSkill * 0.1) {
            bot.getJumpControl().jump();
        }
        return false;
    }

    /** Недостроенный путь всё равно ведёт заметно ближе к цели (чужой или старый мост) — сначала пройти по нему. */
    private boolean partialHelps(Path path, Vec3 dest) {
        if (path.getNodeCount() < 3) return false;
        BlockPos end = path.getTarget();
        var last = path.getEndNode();
        if (last == null) return false;
        double now = horiz(bot.position(), dest);
        double after = Math.sqrt(Math.pow(last.x + 0.5 - dest.x, 2) + Math.pow(last.z + 0.5 - dest.z, 2));
        return end != null && now - after > 5;
    }

    private boolean onPlacedBlock() {
        return m.isPlaced(BlockPos.containing(bot.getX(), bot.getY() - 0.5, bot.getZ()));
    }

    private boolean solid(int x, int y, int z) {
        BlockState st = level.getBlockState(new BlockPos(x, y, z));
        return !st.isAir() && !st.canBeReplaced();
    }

    private boolean startBridge(Vec3 dest) {
        if (s.blocks() <= 0) return false;
        Geometry.BridgePlan plan = Geometry.planBridge(Mth.floor(bot.getX()), Mth.floor(bot.getZ()),
                Mth.floor(dest.x), Mth.floor(dest.z), m.surfaceY, this::solid);
        if (!plan.needed()) return false;
        bridging = true;
        bridgeBuilding = false;
        bridgeLaunch = plan.launch();
        bridgeCells = plan.cells();
        bridgeIdx = 0;
        bridgeTimer = 0;
        bridgeLaunchTimer = 0;
        return true;
    }

    private double backSpeed() {
        return switch (diff) {
            case EASY -> 0.22;
            case NORMAL -> 0.3;
            case HARD -> 0.38;
            case INSANE -> 0.45;
        };
    }

    /**
     * Мост «как у игрока»: присесть, встать спиной к пустоте, смотреть вниз и пятиться к самому краю,
     * поставить блок, шаг назад — и так дальше. По диагонали получается «лесенка».
     */
    private void tickBridge() {
        int floor = m.surfaceY;
        if (!bridgeBuilding) {
            Vec3 launch = new Vec3(bridgeLaunch[0] + 0.5, floor + 1, bridgeLaunch[1] + 0.5);
            if (horiz(bot.position(), launch) < 0.6) {
                bridgeBuilding = true;
                bot.getNavigation().stop();
            } else {
                if (bridgeLaunchTimer++ % 20 == 0) {
                    if (m.allowPath()) bot.getNavigation().moveTo(launch.x, launch.y, launch.z, 1.0);
                    else bridgeLaunchTimer--;
                }
                if (bridgeLaunchTimer > 200) bridging = false;
                return;
            }
        }
        if (bridgeIdx >= bridgeCells.size()) {
            bridging = false;
            stand();
            repathTimer = 0;
            return;
        }
        int[] cell = bridgeCells.get(bridgeIdx);
        int[] stand = bridgeIdx == 0 ? bridgeLaunch : bridgeCells.get(bridgeIdx - 1);
        double dirX = cell[0] - stand[0], dirZ = cell[1] - stand[1];
        Vec3 standC = new Vec3(stand[0] + 0.5, floor + 1, stand[1] + 0.5);
        // не на своей клетке (сбило, снесли блок): ниже моста — выбираться, далеко — пересчитать
        if (bot.onGround() && bot.getY() < floor + 0.6) {
            bridging = false;
            startClimb();
            return;
        }
        if (horiz(bot.position(), standC) > 0.95) {
            stand();
            if (horiz(bot.position(), standC) > 3 || ++bridgeTimer > 60) {
                bridging = false;
                bridgeTimer = 0;
                repathTimer = 0;
                return;
            }
            bot.getMoveControl().setWantedPosition(standC.x, standC.y, standC.z, 0.8);
            return;
        }
        BlockPos target = new BlockPos(cell[0], floor, cell[1]);
        if (solid(target.getX(), target.getY(), target.getZ())) {
            bridgeIdx++;
            return;
        }
        crouch();
        bot.hold(new ItemStack(s.wool > 0 ? me.team.woolItem : s.planks > 0 ? Items.OAK_PLANKS : Items.END_STONE));
        // спиной к пустоте, взгляд вниз перед собой
        float facing = (float) (Math.toDegrees(Math.atan2(-dirZ, -dirX)) - 90.0);
        bot.setYRot(facing);
        bot.yBodyRot = facing;
        bot.setYHeadRot(facing);
        bot.getLookControl().setLookAt(bot.getX() - dirX * 0.5, bot.getY() - 1.4, bot.getZ() - dirZ * 0.5);
        double progress = (bot.getX() - standC.x) * dirX + (bot.getZ() - standC.z) * dirZ;
        // присед держит на краю, как у игрока: дальше ~0.3 блока за край не уехать
        if (progress > 0.3) {
            Vec3 v = bot.getDeltaMovement();
            double out = v.x * dirX + v.z * dirZ;
            if (out > 0) bot.setDeltaMovement(v.x - out * dirX, v.y, v.z - out * dirZ);
            if (progress > 0.45) bot.setPos(bot.getX() - (progress - 0.4) * dirX, bot.getY(), bot.getZ() - (progress - 0.4) * dirZ);
        }
        if (progress < 0.24) {
            bot.getMoveControl().strafe((float) -backSpeed(), 0f); // назад, к краю
            return;
        }
        // у края: стоп, пауза на «прицеливание», блок
        bot.getMoveControl().strafe(0f, 0f);
        bot.setDeltaMovement(bot.getDeltaMovement().multiply(0.2, 1, 0.2));
        if (++bridgeTimer < diff.bridgeTicksPerBlock) return;
        bridgeTimer = 0;
        if (!placeBlock(target, Material.BRIDGE, false)) {
            bridging = false;
            stand();
            bot.hold(ItemStack.EMPTY);
            thinkTimer = 0;
            return;
        }
        bridgeIdx++;
    }

    private static double horiz(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void checkStuck() {
        Vec3 now = bot.position();
        boolean waiting = useTicks > 0 || digPos != null || bridgeBuilding || goal == Goal.COLLECT || goal == Goal.FIGHT
                || stayTicks > 0 || shopTimer != 0 || goal == Goal.FORTIFY;
        if (!waiting && navTarget != null && now.distanceTo(lastPos) < 0.6 && horiz(now, navTarget) > 2.5) {
            if (++stuckChecks >= 2) {
                stuckChecks = 0;
                bot.getJumpControl().jump();
                bot.getNavigation().stop();
                if (!bridging) startBridge(navTarget);
                repathTimer = 0;
                if (rng.nextDouble() < 0.3) thinkTimer = 0; // пусть подумает о другой цели
            }
        } else stuckChecks = 0;
        lastPos = now;
    }

    // ============================================================ блоки

    private boolean placeBlock(BlockPos pos, Material mat, boolean underSelf) {
        if (m.placeDenied(pos) != null) return false;
        BlockState here = level.getBlockState(pos);
        if (!here.canBeReplaced()) return false;
        if (!underSelf && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) return false;
        BlockState st = takeMaterial(mat);
        if (st == null) return false;
        level.setBlock(pos, st, Block.UPDATE_ALL);
        m.placed.add(pos.asLong());
        m.stats.botBlocks++;
        progress();
        level.playSound(null, pos, st.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.8f);
        bot.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    private BlockState takeMaterial(Material mat) {
        if (mat == Material.OUTER) {
            if (s.obsidian > 0 && diff.ordinal() >= BotDifficulty.HARD.ordinal()) { s.obsidian--; return Blocks.OBSIDIAN.defaultBlockState(); }
            if (s.endStone > 0) { s.endStone--; return Blocks.END_STONE.defaultBlockState(); }
            if (s.planks > 0) { s.planks--; return Blocks.OAK_PLANKS.defaultBlockState(); }
        }
        if (s.wool > 0) { s.wool--; return me.team.woolBlock.defaultBlockState(); }
        if (s.planks > 0) { s.planks--; return Blocks.OAK_PLANKS.defaultBlockState(); }
        if (s.endStone > 0) { s.endStone--; return Blocks.END_STONE.defaultBlockState(); }
        return null;
    }

    private int digTime(BlockPos pos, BlockState st) {
        if (st.getBlock() instanceof BedBlock) return 6;
        if (!m.isPlaced(pos)) return -1;
        float hardness = st.getDestroySpeed(level, pos);
        if (hardness < 0) return -1;
        float speed = 1f;
        boolean correct = !st.requiresCorrectToolForDrops();
        if (st.is(net.minecraft.tags.BlockTags.WOOL)) {
            if (me.shears) speed = 5f;
        } else if (st.is(Blocks.OAK_PLANKS)) {
            speed = toolSpeed(me.axeTier);
        } else if (st.is(Blocks.OBSIDIAN)) {
            if (me.pickTier < 4) return -1;
            speed = toolSpeed(4);
            correct = true;
        } else if (st.is(Blocks.END_STONE)) {
            if (me.pickTier > 0) {
                speed = toolSpeed(me.pickTier);
                correct = true;
            }
        }
        int haste = s.level(Upgrade.HASTE);
        float t = hardness * (correct ? 30f : 100f) / speed / (1f + 0.2f * haste);
        return Math.max(1, Mth.ceil(t));
    }

    private static float toolSpeed(int tier) {
        return switch (tier) {
            case 1 -> 4f;
            case 2 -> 6f;
            case 3 -> 11f;
            case 4 -> 18f;
            default -> 1f;
        };
    }

    private boolean dig(BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.isAir()) {
            digPos = null;
            return true;
        }
        if (!pos.equals(digPos)) {
            if (digPos != null) level.destroyBlockProgress(bot.getId(), digPos, -1);
            digPos = pos;
            digProgress = 0;
            digTotal = digTime(pos, st);
            if (st.is(net.minecraft.tags.BlockTags.WOOL) && me.shears) bot.hold(new ItemStack(Items.SHEARS));
            else if (st.is(Blocks.OAK_PLANKS) && me.axeTier > 0) bot.hold(Kit.axe(level, me.axeTier));
            else if (me.pickTier > 0) bot.hold(Kit.pickaxe(level, me.pickTier));
        }
        if (digTotal < 0) return false;
        bot.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (digProgress % 4 == 0) bot.swing(InteractionHand.MAIN_HAND, true);
        digProgress++;
        level.destroyBlockProgress(bot.getId(), pos, Math.min(9, digProgress * 10 / Math.max(1, digTotal)));
        if (digProgress < digTotal) return false;
        level.destroyBlockProgress(bot.getId(), pos, -1);
        digPos = null;
        progress();
        if (st.getBlock() instanceof BedBlock) {
            MatchTeam owner = m.bedOwner(pos);
            if (owner != null && owner.color != me.team) m.destroyBed(owner, me);
        } else {
            level.destroyBlock(pos, false, bot);
            m.placed.remove(pos.asLong());
        }
        bot.hold(ItemStack.EMPTY);
        return true;
    }

    // ============================================================ защита кровати

    private void computeDefense() {
        MatchTeam t = team();
        List<int[]> bed = List.of(new int[]{t.bedFoot.getX(), t.bedFoot.getY(), t.bedFoot.getZ()},
                new int[]{t.bedHead.getX(), t.bedHead.getY(), t.bedHead.getZ()});
        Geometry.SolidTest mapSolid = (x, y, z) -> {
            BlockPos p = new BlockPos(x, y, z);
            BlockState st = level.getBlockState(p);
            return !st.isAir() && !st.canBeReplaced() && !m.isPlaced(p);
        };
        defenseInner = new ArrayList<>(toPos(Geometry.defenseLayer(bed, 1, mapSolid)));
        defenseOuter = new ArrayList<>(toPos(Geometry.defenseLayer(bed, 2, mapSolid)));
    }

    private static List<BlockPos> toPos(List<int[]> cells) {
        List<BlockPos> out = new ArrayList<>();
        for (int[] c : cells) out.add(new BlockPos(c[0], c[1], c[2]));
        return out;
    }

    private int countMissingDefense() {
        if (!team().bedAlive) return 0;
        int n = 0;
        for (BlockPos p : defenseInner) if (level.getBlockState(p).canBeReplaced() && m.placeDenied(p) == null) n++;
        for (BlockPos p : defenseOuter) if (level.getBlockState(p).canBeReplaced() && m.placeDenied(p) == null) n++;
        return n;
    }

    private BlockPos nextDefenseCell() {
        for (BlockPos p : defenseInner) if (level.getBlockState(p).canBeReplaced() && m.placeDenied(p) == null) return p;
        for (BlockPos p : defenseOuter) if (level.getBlockState(p).canBeReplaced() && m.placeDenied(p) == null) return p;
        return null;
    }

    private void fortify(MatchTeam t) {
        BlockPos cell = nextDefenseCell();
        if (cell == null || s.blocks() == 0 || !t.bedAlive) {
            s.defenseMissing = 0;
            thinkTimer = 0;
            return;
        }
        Vec3 c = Vec3.atCenterOf(cell);
        if (bot.getEyePosition().distanceTo(c) > 4.3) {
            Vec3 out = c.subtract(t.bedCenter()).multiply(1, 0, 1);
            if (out.lengthSqr() < 1e-3) out = new Vec3(1, 0, 0);
            Vec3 stand = c.add(out.normalize().scale(2.2));
            goTo(new Vec3(stand.x, m.surfaceY + 1, stand.z), 1.0, 1.0);
            return;
        }
        // стоим в этой клетке сами — отойти наружу
        if (bot.getBoundingBox().intersects(new AABB(cell))) {
            Vec3 out = bot.position().subtract(t.bedCenter()).multiply(1, 0, 1);
            if (out.lengthSqr() < 1e-3) out = new Vec3(0, 0, 1);
            Vec3 away = bot.position().add(out.normalize().scale(2.5));
            goTo(new Vec3(away.x, m.surfaceY + 1, away.z), 1.0, 0.6);
            return;
        }
        bot.getNavigation().stop();
        bot.getLookControl().setLookAt(c.x, c.y, c.z);
        boolean inner = defenseInner.contains(cell);
        bot.hold(new ItemStack(inner ? me.team.woolItem : s.endStone > 0 ? Items.END_STONE : Items.OAK_PLANKS));
        if (++buildTimer < diff.bridgeTicksPerBlock) return;
        buildTimer = rng.nextFloat() < 0.15f ? -15 - rng.nextInt(20) : -rng.nextInt(4); // иногда отвлекается
        if (!placeBlock(cell, inner ? Material.INNER : Material.OUTER, false)) {
            buildTimer = -10;
            // клетку занял кто-то другой — поставим её позже, сначала остальные
            if (defenseInner.remove(cell)) defenseInner.add(cell);
            else if (defenseOuter.remove(cell)) defenseOuter.add(cell);
        }
    }

    private Vec3 bedStand(MatchTeam t) {
        Vec3 dir = t.spawn.subtract(t.bedCenter()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-3) dir = new Vec3(0, 0, 1);
        Vec3 p = t.bedCenter().add(dir.normalize().scale(3.0));
        return new Vec3(p.x, m.surfaceY + 1, p.z);
    }

    private LivingEntity intruder(MatchTeam t) {
        Vec3 bed = t.bedCenter();
        if (alarmTarget != null && alarmTarget.isAlive() && alarmTarget.position().distanceTo(bed) < Balance.BASE_RADIUS + 4) return alarmTarget;
        LivingEntity e = nearestEnemyTo(bed, Balance.BASE_RADIUS + 4);
        if (e == null) return null;
        Participant ep = m.participant(e);
        MatchTeam.Sighting sg = ep == null ? null : t.sightings.get(ep.id);
        boolean known = perceives(e) || sg != null && level.getGameTime() - sg.tick() < 60;
        return known ? e : null;
    }

    // ============================================================ атака кровати

    private void attackBed() {
        MatchTeam home = team();
        long now = level.getGameTime();
        if (home.rushTarget != null && now < home.rushUntil && home.rushTarget.bedAlive && !home.rushTarget.eliminated) {
            rushTarget = home.rushTarget;
        }
        if (rushTarget == null || !rushTarget.bedAlive || rushTarget.eliminated) {
            rushTarget = pickRushTarget();
            // позвать ботов-тиммейтов в совместную атаку (иногда идут в одиночку)
            int mates = 0;
            for (Participant p : home.members) if (p != me && p.bot && p.alive()) mates++;
            if (rushTarget != null && mates > 0 && now >= home.rushUntil + 900 && m.second() > 120 && rng.nextDouble() < 0.5) {
                home.rushTarget = rushTarget;
                home.rushUntil = now + 1200;
                m.chat.say(me, Topic.TEAM_PUSH, 0.45, false);
            }
        }
        if (rushTarget == null) {
            if (me.order == BotState.Order.RUSH) me.order = BotState.Order.NONE;
            thinkTimer = 0;
            return;
        }
        MatchTeam t = rushTarget;
        Vec3 bed = t.bedCenter();
        double d = bot.getEyePosition().distanceTo(bed);
        if (home.rushTarget == t && now < home.rushUntil - 900 && bot.position().distanceTo(home.spawn) < 22) {
            // сбор: подождать тиммейтов у края своей базы, смотря на цель
            Vec3 edge = home.spawn.add(bed.subtract(home.spawn).multiply(1, 0, 1).normalize().scale(9));
            if (goTo(new Vec3(edge.x, m.surfaceY + 1, edge.z), 1.1, 2.0)) {
                idle(true);
                progress();
            }
            return;
        }
        if (d > 4.4) {
            Vec3 dir = new Vec3(Math.cos(approachAngle), 0, Math.sin(approachAngle));
            Vec3 toBot = bot.position().subtract(bed).multiply(1, 0, 1);
            if (toBot.lengthSqr() > 1e-3 && d > 12) dir = toBot.normalize();
            Vec3 stand = bed.add(dir.scale(3.0));
            goTo(new Vec3(stand.x, m.surfaceY + 1, stand.z), 1.25, 1.2);
            if (d < 9 && (s.tnt > 0 || s.fireballs > 0) && age % 60 == 0) blastDefense(t);
            return;
        }
        stand();
        bot.getNavigation().stop();
        Vec3 eye = bot.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, bed, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot));
        BlockPos hp = hit.getType() == HitResult.Type.MISS ? t.bedFoot : hit.getBlockPos();
        BlockState st = level.getBlockState(hp);
        if (t.isBed(hp) || st.getBlock() instanceof BedBlock) {
            dig(hp);
            return;
        }
        if (m.isPlaced(hp)) {
            int time = hp.equals(digPos) ? digTotal : digTime(hp, st);
            if (time < 0 || time > 200) {
                if (s.tnt > 0 || s.fireballs > 0) blastDefense(t);
                else approachAngle += Math.PI / 2;
                digPos = null;
                return;
            }
            dig(hp);
            return;
        }
        approachAngle += Math.PI / 2;
        repathTimer = 0;
    }

    private MatchTeam pickRushTarget() {
        MatchTeam best = null;
        double bestScore = Double.MAX_VALUE;
        for (MatchTeam o : m.activeTeams()) {
            if (o.color == me.team || !o.bedAlive || o.eliminated) continue;
            double score = bot.position().distanceTo(o.bedCenter());
            for (Participant p : o.members) {
                LivingEntity b = m.body(p);
                if (b != null && b.position().distanceTo(o.bedCenter()) < 12) score += 20;
            }
            score += rng.nextDouble() * 15;
            if (score < bestScore) {
                bestScore = score;
                best = o;
            }
        }
        return best;
    }

    private void blastDefense(MatchTeam t) {
        Vec3 bed = t.bedCenter();
        if (s.tnt > 0 && bot.getEyePosition().distanceTo(bed) < 5.5) {
            s.tnt--;
            Vec3 away = bot.position().subtract(bed).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-3) away = new Vec3(1, 0, 0);
            Vec3 at = bed.add(away.normalize().scale(1.5)).add(0, 1.2, 0);
            PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, bot);
            tnt.setFuse(Balance.TNT_FUSE);
            level.addFreshEntity(tnt);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1f, 1f);
            Vec3 back = bot.position().add(away.normalize().scale(4));
            if (m.allowPath()) bot.getNavigation().moveTo(back.x, m.surfaceY + 1, back.z, 1.3);
        } else if (s.fireballs > 0) {
            throwFireball(bed);
        }
    }

    // ============================================================ охота и бой

    /**
     * Охота без «волхаков»: бот идёт туда, где врага последний раз видел он или тиммейты.
     * Не знает, где враги, — идёт к их базе, как живой игрок.
     */
    private void hunt() {
        if (target != null && target.isAlive() && bot.distanceTo(target) < 12) {
            combat(target);
            return;
        }
        MatchTeam t = team();
        long now = level.getGameTime();
        Vec3 best = null;
        java.util.UUID bestId = null;
        double bestD = Double.MAX_VALUE;
        for (Participant p : m.all()) {
            if (p.team == me.team || !p.alive()) continue;
            MatchTeam.Sighting sg = t.sightings.get(p.id);
            if (sg == null || now - sg.tick() > 600) continue;
            double d = bot.position().distanceTo(sg.pos()) + (now - sg.tick()) / 20.0;
            if (d < bestD) {
                bestD = d;
                best = sg.pos();
                bestId = p.id;
            }
        }
        if (best == null) {
            MatchTeam enemy = null;
            double ed = Double.MAX_VALUE;
            for (MatchTeam o : m.activeTeams()) {
                if (o.color == me.team || o.eliminated) continue;
                double d = bot.position().distanceTo(o.spawn) + (o.color.ordinal() == Math.floorMod(me.id.hashCode(), 4) ? -15 : 0);
                if (d < ed) {
                    ed = d;
                    enemy = o;
                }
            }
            if (enemy == null) {
                thinkTimer = 0;
                return;
            }
            best = enemy.spawn;
        }
        if (goTo(best, 1.25, 2.5)) {
            if (bestId != null) t.sightings.remove(bestId); // пришли — никого, забываем
            idle(true);
            thinkTimer = Math.min(thinkTimer, 5);
        }
    }

    private void combat(LivingEntity t) {
        stand();
        double dist = bot.distanceTo(t);
        float err = diff.aimError;
        // прицел «плавает» тем сильнее, чем проще бот
        bot.getLookControl().setLookAt(t.getX() + rng.nextGaussian() * err * 0.012, t.getEyeY() - 0.25 + rng.nextGaussian() * err * 0.01,
                t.getZ() + rng.nextGaussian() * err * 0.012);
        boolean see = bot.hasLineOfSight(t);

        if (s.fireballs > 0 && see && dist > 8 && dist < 24 && standsOnPlaced(t) && rng.nextFloat() < 0.04f) {
            throwFireball(t.position().add(0, 0.5, 0));
            return;
        }
        if (s.bowTier > 0 && s.arrows > 0 && see && dist > 9 && dist < 34) {
            bot.getNavigation().stop();
            if (bowCharge == 0) {
                bot.hold(new ItemStack(Items.BOW));
                bot.startUsingItem(InteractionHand.MAIN_HAND);
            }
            if (++bowCharge >= 20) {
                shootArrow(t);
                bot.stopUsingItem();
                bowCharge = 0;
            }
            return;
        }
        if (bowCharge > 0) {
            bot.stopUsingItem();
            bowCharge = 0;
        }
        bot.hold(ItemStack.EMPTY);

        if (dist > 2.6) {
            if (repathTimer-- <= 0) {
                if (!m.allowPath()) {
                    repathTimer = 1;
                    return;
                }
                repathTimer = 8;
                Path path = bot.getNavigation().createPath(t, 1);
                if (path == null || (!path.canReach() && dist > 4)) {
                    if (s.fireballs > 0 && see && dist > 6) throwFireball(t.position().add(0, 0.5, 0));
                    unreachable = t;
                    unreachableUntil = age + 80;
                    thinkTimer = 0;
                    return;
                }
                bot.getNavigation().moveTo(path, 1.3);
            }
            bot.setSprinting(wtap == 0);
            if (bot.onGround() && dist > 5 && !onPlacedBlock() && rng.nextDouble() < 0.15) bot.getJumpControl().jump();
        } else {
            bot.getNavigation().stop();
            if (--strafeTimer <= 0) {
                strafeTimer = 12 + rng.nextInt(20);
                if (rng.nextDouble() < 0.5) strafeDir = -strafeDir;
            }
            float forward = wtap > 0 ? -0.2f : (dist > 2.0 ? 0.35f : 0f);
            if (rng.nextDouble() < diff.strafeSkill && safeSide(strafeDir) && safeAhead(forward)) {
                bot.getMoveControl().strafe(forward, strafeDir * 0.5f);
            }
            if (bot.onGround() && attackCd <= 4 && rng.nextDouble() < diff.strafeSkill * 0.14) bot.getJumpControl().jump();
        }
        if (dist <= diff.reach && attackCd <= 0 && see) {
            double hitChance = Math.max(0.35, 1.0 - err / 30.0);
            boolean crit = !bot.onGround() && bot.getDeltaMovement().y < 0 && bot.fallDistance > 0;
            if (rng.nextDouble() < hitChance) bot.strike(t, crit, bot.isSprinting());
            else bot.swing(InteractionHand.MAIN_HAND, true);
            attackCd = 10 + diff.extraAttackDelay + rng.nextInt(3);
            // W-tap: чуть отпустить «вперёд» после удара, чтобы следующий снова отбросил
            if (rng.nextDouble() < diff.strafeSkill) {
                wtap = 3;
                bot.setSprinting(false);
            }
        }
    }

    private boolean standsOnPlaced(LivingEntity e) {
        return m.isPlaced(BlockPos.containing(e.getX(), e.getY() - 0.5, e.getZ()));
    }

    private boolean hasFloor(double x, double y, double z) {
        BlockPos below = BlockPos.containing(x, y - 0.5, z);
        for (int i = 0; i < 3; i++) if (!level.getBlockState(below.below(i)).isAir()) return true;
        return false;
    }

    private boolean safeSide(int dir) {
        double yaw = Math.toRadians(bot.getYRot());
        return hasFloor(bot.getX() + Math.cos(yaw) * dir * 1.2, bot.getY(), bot.getZ() + Math.sin(yaw) * dir * 1.2);
    }

    private boolean safeAhead(float forward) {
        if (Math.abs(forward) < 0.01f) return true;
        double yaw = Math.toRadians(bot.getYRot());
        double sign = Math.signum(forward);
        return hasFloor(bot.getX() - Math.sin(yaw) * sign * 1.2, bot.getY(), bot.getZ() + Math.cos(yaw) * sign * 1.2);
    }

    private void shootArrow(LivingEntity t) {
        ItemStack bow = new ItemStack(Items.BOW);
        Arrow a = new Arrow(level, bot, new ItemStack(Items.ARROW), bow);
        double[] aim = Geometry.lead(bot.getX(), bot.getEyeY(), bot.getZ(), t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(),
                t.getDeltaMovement().x, 0, t.getDeltaMovement().z, 2.6);
        double dx = aim[0] - bot.getX(), dy = aim[1] - a.getY(), dz = aim[2] - bot.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        a.shoot(dx, dy + h * 0.16, dz, 3.0f, diff.aimError * 0.6f);
        if (s.bowTier >= 2) a.setBaseDamage(a.getBaseDamage() + 1.0);
        if (s.bowTier >= 3) a.igniteForSeconds(100);
        a.pickup = AbstractArrow.Pickup.DISALLOWED;
        level.addFreshEntity(a);
        s.arrows--;
        m.stats.arrows++;
        level.playSound(null, bot.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f, 1f / (rng.nextFloat() * 0.4f + 1.2f) + 0.5f);
    }

    private void throwFireball(Vec3 at) {
        if (s.fireballs <= 0) return;
        Vec3 eye = bot.getEyePosition();
        Vec3 dir = at.subtract(eye).normalize();
        bot.getLookControl().setLookAt(at.x, at.y, at.z);
        LargeFireball f = new LargeFireball(level, bot, dir, 1);
        f.setPos(eye.x + dir.x * 1.2, eye.y + dir.y * 1.2 - 0.2, eye.z + dir.z * 1.2);
        f.setDeltaMovement(dir.scale(1.4));
        level.addFreshEntity(f);
        s.fireballs--;
        m.stats.fireballs++;
        bot.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, bot.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 0.8f, 1f);
    }

    // ============================================================ выживание

    /**
     * Падение в пустоту. Как живой игрок: заметить (реакция), посмотреть вниз, поставить блок под ноги.
     * Без телепортов — бот приземляется на блок сам. Иногда не успевает. Нет блоков — жемчуг домой.
     */
    private void clutch() {
        if (bot.onGround()) {
            clutchDecided = false;
            return;
        }
        if (bot.getDeltaMovement().y > -0.15 || bot.fallDistance < 0.8f) return;
        if (bot.fallDistance > 3.5f) return; // поздно: человек тоже не успеет
        BlockPos feet = bot.blockPosition();
        for (int i = 1; i <= 5; i++) if (!level.getBlockState(feet.below(i)).isAir()) return;
        if (!clutchDecided) {
            clutchDecided = true;
            clutchWill = rng.nextDouble() < diff.clutchChance;
            clutchDelay = 1 + rng.nextInt(Math.max(1, diff.reactionTicks / 2 + 1));
            if (!clutchWill) m.stats.clutchFails++;
        }
        if (!clutchWill) return;
        bot.getLookControl().setLookAt(bot.getX() + bot.getDeltaMovement().x, bot.getY() - 3, bot.getZ() + bot.getDeltaMovement().z);
        if (clutchDelay-- > 0) return;
        if (s.blocks() > 0 && bot.getY() > m.surfaceY - 10) {
            bot.hold(new ItemStack(s.wool > 0 ? me.team.woolItem : Items.OAK_PLANKS));
            int by = Mth.floor(bot.getY()) - 1;
            if (bot.getY() - (by + 1) < 0.15) by--;
            BlockPos under = new BlockPos(Mth.floor(bot.getX()), by, Mth.floor(bot.getZ()));
            if (!touchesSolid(under)) return; // в воздухе блок не к чему приставить
            if (placeBlock(under, Material.BRIDGE, true)) {
                clutchWill = false;
                m.stats.clutches++;
                resetMotor();
                thinkTimer = 2;
                m.chat.say(me, Topic.CLUTCH_SAVE, 0.15, false);
            }
        } else if (s.pearls > 0 && bot.getY() < m.surfaceY - 2) {
            s.pearls--;
            Vec3 home = team().spawn;
            ThrownEnderpearl pearl = new ThrownEnderpearl(level, bot);
            double dx = home.x - bot.getX(), dy = home.y - pearl.getY(), dz = home.z - bot.getZ();
            double h = Math.sqrt(dx * dx + dz * dz);
            pearl.shoot(dx, dy + h * 0.25, dz, 1.6f, 0.5f);
            level.addFreshEntity(pearl);
            bot.swing(InteractionHand.MAIN_HAND, true);
            clutchWill = false;
        }
    }

    private boolean touchesSolid(BlockPos p) {
        for (var d : net.minecraft.core.Direction.values()) {
            BlockState st = level.getBlockState(p.relative(d));
            if (!st.isAir() && !st.canBeReplaced()) return true;
        }
        return false;
    }

    /** Еда/питьё с настоящей анимацией: ванильное использование предмета сам применит эффекты. */
    private void startUse(ItemStack stack) {
        resetMotor();
        bot.hold(stack);
        bot.startUsingItem(InteractionHand.MAIN_HAND);
        useTicks = 36;
    }

    private void tickUse() {
        useTicks--;
        // отходим назад от врага, пока едим
        if (target != null && target.isAlive() && bot.distanceTo(target) < 4 && safeAhead(-0.3f)) {
            bot.getMoveControl().strafe(-0.3f, 0f);
        }
        if (!bot.isUsingItem() || useTicks <= 0) {
            useTicks = 0;
            if (bot.isUsingItem()) bot.stopUsingItem();
            bot.hold(ItemStack.EMPTY);
            thinkTimer = 0;
        }
    }

    // ============================================================ выбраться наверх

    private void startClimb() {
        if (s.blocks() <= 0) return;
        climbing = true;
        climbStandY = Mth.floor(bot.getY());
        climbSteps = 0;
        bot.getNavigation().stop();
    }

    /**
     * Как игрок: если над головой пусто — «столбом» вверх (прыжок, блок под ноги в верхней точке),
     * если над головой остров — сначала пара блоков вбок, наружу от центра карты.
     */
    private void tickClimb() {
        int top = m.surfaceY + 1;
        if (bot.onGround() && bot.getY() >= top - 0.01) {
            climbing = false;
            bot.hold(ItemStack.EMPTY);
            repathTimer = 0;
            thinkTimer = 0;
            progress();
            return;
        }
        if (++climbSteps > 400 || s.blocks() <= 0) {
            climbing = false;
            return;
        }
        bot.hold(new ItemStack(s.wool > 0 ? me.team.woolItem : Items.OAK_PLANKS));
        BlockPos feet = BlockPos.containing(bot.getX(), bot.getY() + 0.1, bot.getZ());
        boolean roof = !level.getBlockState(feet.above(2)).isAir() || !level.getBlockState(feet.above(3)).isAir();
        if (roof && bot.onGround()) {
            // наружу: от центра карты
            Vec3 out = bot.position().multiply(1, 0, 1);
            if (out.lengthSqr() < 1e-3) out = new Vec3(1, 0, 0);
            out = out.normalize();
            int dx = Math.abs(out.x) > Math.abs(out.z) ? (int) Math.signum(out.x) : 0;
            int dz = dx == 0 ? (int) Math.signum(out.z) : 0;
            BlockPos next = feet.offset(dx, -1, dz);
            bot.getLookControl().setLookAt(next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5);
            if (level.getBlockState(next).canBeReplaced()) {
                if (climbSteps % 6 == 0) placeBlock(next, Material.BRIDGE, false);
            } else {
                bot.getMoveControl().setWantedPosition(next.getX() + 0.5, next.getY() + 1, next.getZ() + 0.5, 0.6);
            }
            climbStandY = feet.getY();
            return;
        }
        bot.getLookControl().setLookAt(bot.getX(), bot.getY() - 2, bot.getZ());
        if (bot.onGround()) {
            climbStandY = Mth.floor(bot.getY() + 0.01);
            bot.getJumpControl().jump();
        } else if (bot.getY() > climbStandY + 1.05) {
            BlockPos under = new BlockPos(Mth.floor(bot.getX()), climbStandY, Mth.floor(bot.getZ()));
            if (placeBlock(under, Material.BRIDGE, true)) climbStandY++;
        }
    }

    /** Богатый бот делится с бедным тиммейтом рядом — как игроки, которые кидают друг другу железо. */
    private void shareWithMates() {
        int iron = s.money(Currency.IRON), gold = s.money(Currency.GOLD);
        if (iron < 120 && gold < 30) return;
        for (Participant p : team().members) {
            if (p == me || !p.bot || p.botState == null) continue;
            BotEntity b = m.botEntity(p);
            if (b == null || b.distanceTo(bot) > 8) continue;
            BotState o = p.botState;
            boolean gave = false;
            if (iron >= 120 && o.money(Currency.IRON) < 40) {
                s.wallet.merge(Currency.IRON, -64, Integer::sum);
                o.wallet.merge(Currency.IRON, 64, Integer::sum);
                gave = true;
            }
            if (gold >= 30 && o.money(Currency.GOLD) < 12) {
                s.wallet.merge(Currency.GOLD, -16, Integer::sum);
                o.wallet.merge(Currency.GOLD, 16, Integer::sum);
                gave = true;
            }
            if (gave) {
                bot.getLookControl().setLookAt(b, 30f, 30f);
                bot.swing(InteractionHand.MAIN_HAND, true);
                level.playSound(null, bot.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.2f);
                return;
            }
        }
    }

    // ============================================================ подбор ресурсов

    private void pickup() {
        AABB box = bot.getBoundingBox().inflate(0.9, 0.5, 0.9);
        String genTag = Match.genTag(team());
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (!e.isAlive() || e.hasPickUpDelay()) continue;
            ItemStack st = e.getItem();
            Item item = st.getItem();
            int n = st.getCount();
            boolean took = true;
            if (item == Items.IRON_INGOT) s.wallet.merge(Currency.IRON, n, Integer::sum);
            else if (item == Items.GOLD_INGOT) s.wallet.merge(Currency.GOLD, n, Integer::sum);
            else if (item == Items.DIAMOND) s.wallet.merge(Currency.DIAMOND, n, Integer::sum);
            else if (item == Items.EMERALD) s.wallet.merge(Currency.EMERALD, n, Integer::sum);
            else if (st.is(net.minecraft.tags.ItemTags.WOOL)) s.wool += n;
            else if (item == Items.END_STONE) s.endStone += n;
            else if (item == Items.OAK_PLANKS) s.planks += n;
            else if (item == Items.GOLDEN_APPLE) s.gapples += n;
            else if (item == Items.ENDER_PEARL) s.pearls += n;
            else if (item == Items.TNT) s.tnt += n;
            else if (item == Items.FIRE_CHARGE) s.fireballs += n;
            else if (item == Items.ARROW) s.arrows += n;
            else took = false;
            if (took) {
                boolean shared = e.getTags().contains(genTag);
                bot.take(e, n);
                e.discard();
                if (shared) m.shareGenerator(me, item, n);
            }
        }
    }

    // ============================================================ разное

    private Vec3 nearestDiamond() {
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        for (Vec3 v : m.map.diamondGens) {
            Vec3 w = ArenaWorld.world(m.map, v);
            double d = w.distanceTo(team().spawn);
            if (d < bestD) {
                bestD = d;
                best = w;
            }
        }
        return best;
    }

    private int itemsNear(Vec3 at, double r) {
        int n = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(at.x - r, at.y - 1, at.z - r, at.x + r, at.y + 2, at.z + r))) {
            n += e.getItem().getCount();
        }
        return n;
    }

    public Goal goal() {
        return goal;
    }

    /** Короткая строка состояния для автотеста. */
    public String debug() {
        return me.name + "[" + me.role.title + "] " + goal + " wool=" + s.wool + " iron=" + s.money(Currency.IRON)
                + " gold=" + s.money(Currency.GOLD) + " armor=" + me.armorTier + " sword=" + s.swordTier
                + String.format(java.util.Locale.ROOT, " @%.0f,%.0f,%.0f", bot.getX(), bot.getY(), bot.getZ())
                + (bridging ? " BRIDGING " + bridgeIdx + "/" + bridgeCells.size() : "")
                + (climbing ? " CLIMB" : "") + " hp=" + (int) bot.getHealth() + " rec=" + recoveries
                + " idle=" + (age - progressTick) / 20 + "s";
    }
}
