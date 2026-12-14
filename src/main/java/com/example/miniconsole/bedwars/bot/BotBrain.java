package com.example.miniconsole.bedwars.bot;

import com.example.miniconsole.bedwars.core.Balance;
import com.example.miniconsole.bedwars.core.BotDifficulty;
import com.example.miniconsole.bedwars.core.BotRole;
import com.example.miniconsole.bedwars.core.BotState;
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
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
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
 * Мозг бота. Раз в «время реакции» оценивает ситуацию и выбирает цель ({@link GoalPlanner}),
 * а каждый тик выполняет её: ходит (и строит мосты через пустоту), дерётся, стреляет, копает, строит защиту,
 * покупает. Умеет «клатч» — поставить блок под себя при падении — и бросить жемчуг домой.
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
    private int eatTicks;
    private int strafeDir = 1;
    private int strafeTimer;
    private LivingEntity alarmTarget;
    private int alarmTicks;
    private LivingEntity unreachable;      // враг за пустотой — пешком не достать
    private int unreachableUntil;

    // движение и мосты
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
    private boolean clutchDecided, clutchWill;

    BotBrain(BotEntity bot, Match m, Participant me) {
        this.bot = bot;
        this.m = m;
        this.me = me;
        this.diff = me.difficulty;
        this.s = me.botState;
        this.rng = bot.getRandom();
        this.level = m.level;
        this.approachAngle = rng.nextDouble() * Math.PI * 2;
        this.thinkTimer = 5 + rng.nextInt(10);
        computeDefense();
    }

    private MatchTeam team() {
        return m.team(me);
    }

    // ============================================================ главный цикл

    void tick() {
        age++;
        if (attackCd > 0) attackCd--;
        if (alarmTicks > 0) alarmTicks--;
        if (eatTicks > 0) {
            tickEat();
            return;
        }
        clutch();
        if (age % 4 == 0) pickup();
        if (--thinkTimer <= 0) {
            think();
            thinkTimer = diff.reactionTicks + rng.nextInt(4);
        }
        execute();
        if (age % 40 == 0) checkStuck();
    }

    /** Ловушка сработала у нашей кровати — бежим защищать. */
    public void alarm(LivingEntity intruder) {
        alarmTarget = intruder;
        alarmTicks = 200;
        thinkTimer = 0;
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
        Vec3 bed = t.bedCenter();
        s.atHome = bot.position().distanceTo(t.spawn) < Balance.BASE_RADIUS;

        // враги
        LivingEntity nearest = null;
        double nearestD = 999;
        int nearBed = 0;
        boolean visible = false;
        for (Participant p : m.all()) {
            if (p.team == me.team) continue;
            LivingEntity e = m.body(p);
            if (e == null) continue;
            if (e.position().distanceTo(bed) < Balance.BASE_RADIUS) nearBed++;
            double d = bot.distanceTo(e);
            if (e.hasEffect(MobEffects.INVISIBILITY) && d > 4) continue; // невидимых видно только вплотную
            boolean ranged = (s.bowTier > 0 && s.arrows > 0) || s.fireballs > 0;
            if (e == unreachable && age < unreachableUntil && !ranged) continue;
            if (d < nearestD) {
                nearestD = d;
                nearest = e;
            }
        }
        if (nearest != null) visible = bot.hasLineOfSight(nearest);
        // кто нас бил — приоритетная цель
        LivingEntity hurtBy = bot.getLastHurtByMob();
        if (hurtBy != null && hurtBy.isAlive() && m.participant(hurtBy) != null && m.participant(hurtBy).team != me.team
                && bot.distanceTo(hurtBy) < 12 && bot.tickCount - bot.getLastHurtByMobTimestamp() < 100) {
            nearest = hurtBy;
            nearestD = bot.distanceTo(hurtBy);
            visible = bot.hasLineOfSight(hurtBy);
        }
        target = nearest;
        s.nearestEnemyDist = nearestD;
        s.nearestEnemyVisible = visible;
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
        s.diamondIslandDist = nearestDiamond() == null ? 999 : bot.position().distanceTo(nearestDiamond());
        s.resourcesAtGenerator = itemsNear(t.generator, 2.0) >= 6;
        if (age % 40 < diff.reactionTicks + 4) s.defenseMissing = countMissingDefense();

        // яблоко, если мало здоровья
        if (s.health < 9 && s.gapples > 0 && (target == null || nearestD > 2.5 || s.health < 5)) {
            startEat();
            return;
        }
        // зелье скорости охотнику перед охотой
        if (s.potionsSpeed > 0 && me.role == BotRole.HUNTER && target != null && nearestD < 20 && !bot.hasEffect(MobEffects.MOVEMENT_SPEED)) {
            s.potionsSpeed--;
            bot.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Balance.SPEED_TICKS, 1));
            level.playSound(null, bot.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.8f, 1f);
        }

        boolean canItem = PurchasePlanner.nextItem(s) != null;
        boolean canUpgrade = PurchasePlanner.nextUpgrade(s) != null;
        Goal next = GoalPlanner.choose(s, canItem, canUpgrade, goal);
        if (alarmTicks > 0 && t.bedAlive && next != Goal.FIGHT) next = Goal.DEFEND;
        if (next != goal) {
            goal = next;
            resetMotor();
            shopTimer = 0;
            stayTicks = 0;
        }
    }

    private void resetMotor() {
        bridging = false;
        bridgeBuilding = false;
        navTarget = null;
        repathTimer = 0;
        bowCharge = 0;
        if (digPos != null) {
            level.destroyBlockProgress(bot.getId(), digPos, -1);
            digPos = null;
        }
        bot.getNavigation().stop();
        bot.hold(ItemStack.EMPTY);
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
                bot.setSprinting(true);
                goTo(t.spawn, 1.25);
                if (target != null && bot.distanceTo(target) < 2.5) combat(target);
            }
            case DEFEND -> {
                LivingEntity intruder = intruder(t);
                if (intruder != null) combat(intruder);
                else goTo(bedStand(t), 1.15);
            }
            case FORTIFY -> fortify(t);
            case COLLECT -> {
                if (goTo(t.generator, 1.0)) idleLook();
            }
            case SHOP -> {
                if (goTo(t.itemShop, 1.1)) {
                    bot.getLookControl().setLookAt(t.itemShop.x, t.itemShop.y + 1.5, t.itemShop.z);
                    if (++shopTimer >= 8) {
                        int bought = 0;
                        PurchasePlanner.Purchase p;
                        while (bought < 6 && (p = PurchasePlanner.nextItem(s)) != null && ShopLogic.botBuy(m, me, p.offer())) bought++;
                        shopTimer = -20;
                        thinkTimer = 0;
                    }
                }
            }
            case UPGRADE -> {
                if (goTo(t.upgradeShop, 1.1)) {
                    bot.getLookControl().setLookAt(t.upgradeShop.x, t.upgradeShop.y + 1.5, t.upgradeShop.z);
                    if (++shopTimer >= 8) {
                        PurchasePlanner.Purchase p = PurchasePlanner.nextUpgrade(s);
                        if (p != null) ShopLogic.upgrade(m, me, null, p.upgrade());
                        shopTimer = -20;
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
                if (goTo(g, 1.15)) {
                    idleLook();
                    if (++stayTicks > 900 || s.money(Currency.DIAMOND) >= diamondGoal()) {
                        stayTicks = 0;
                        thinkTimer = 0;
                    }
                }
            }
            case ATTACK_BED -> attackBed();
            case HUNT -> hunt();
        }
    }

    private int diamondGoal() {
        Upgrade[] wish = {Upgrade.SHARPNESS, Upgrade.PROTECTION, Upgrade.FORGE};
        for (Upgrade u : wish) {
            int price = u.priceFor(s.level(u));
            if (price > 0) return price;
        }
        return 6;
    }

    private void idleLook() {
        if (age % 30 == 0) {
            bot.getLookControl().setLookAt(bot.getX() + rng.nextGaussian() * 4, bot.getEyeY(), bot.getZ() + rng.nextGaussian() * 4);
        }
    }

    // ============================================================ ходьба и мосты

    /** Идёт к точке. Если пешком не дойти — строит мост по прямой. true — уже на месте. */
    private boolean goTo(Vec3 dest, double speed) {
        double dx = dest.x - bot.getX(), dz = dest.z - bot.getZ();
        if (dx * dx + dz * dz < 1.6 && Math.abs(dest.y - bot.getY()) < 2.5) {
            bot.getNavigation().stop();
            bridging = false;
            return true;
        }
        if (bridging) {
            tickBridge(speed);
            return false;
        }
        PathNavigation nav = bot.getNavigation();
        if (--repathTimer <= 0 || navTarget == null || navTarget.distanceToSqr(dest) > 4) {
            navTarget = dest;
            repathTimer = 20 + rng.nextInt(10);
            Path path = nav.createPath(BlockPos.containing(dest), 1);
            if (path != null && path.canReach()) {
                nav.moveTo(path, speed);
            } else if (!startBridge(dest)) {
                if (path != null) nav.moveTo(path, speed); // хотя бы ближе
            }
        }
        bot.setSprinting(speed > 1.05);
        return false;
    }

    private boolean solid(int x, int y, int z) {
        BlockState st = level.getBlockState(new BlockPos(x, y, z));
        return !st.isAir() && !st.canBeReplaced();
    }

    private boolean startBridge(Vec3 dest) {
        if (s.blocks() <= 0) return false;
        int floor = m.surfaceY;
        Geometry.BridgePlan plan = Geometry.planBridge(Mth.floor(bot.getX()), Mth.floor(bot.getZ()),
                Mth.floor(dest.x), Mth.floor(dest.z), floor, this::solid);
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

    private void tickBridge(double speed) {
        int floor = m.surfaceY;
        if (!bridgeBuilding) {
            // сначала к краю острова
            Vec3 launch = new Vec3(bridgeLaunch[0] + 0.5, floor + 1, bridgeLaunch[1] + 0.5);
            double d = horiz(bot.position(), launch);
            if (d < 0.7) {
                bridgeBuilding = true;
                bot.getNavigation().stop();
            } else {
                if (bridgeLaunchTimer++ % 20 == 0) bot.getNavigation().moveTo(launch.x, launch.y, launch.z, speed);
                if (bridgeLaunchTimer > 160) bridging = false; // не дошли — пересчитаем
                return;
            }
        }
        if (bridgeIdx >= bridgeCells.size()) {
            bridging = false;
            repathTimer = 0;
            return;
        }
        int[] cell = bridgeCells.get(bridgeIdx);
        int[] stand = bridgeIdx == 0 ? bridgeLaunch : bridgeCells.get(bridgeIdx - 1);
        Vec3 standPos = new Vec3(stand[0] + 0.5, floor + 1, stand[1] + 0.5);
        if (horiz(bot.position(), standPos) > 0.45) {
            bot.getMoveControl().setWantedPosition(standPos.x, standPos.y, standPos.z, 0.7);
            return;
        }
        bot.getLookControl().setLookAt(cell[0] + 0.5, floor + 0.5, cell[1] + 0.5);
        BlockPos target = new BlockPos(cell[0], floor, cell[1]);
        if (solid(target.getX(), target.getY(), target.getZ())) {
            bridgeIdx++;
            return;
        }
        bot.hold(new ItemStack(me.team.woolItem));
        if (++bridgeTimer < diff.bridgeTicksPerBlock) return;
        bridgeTimer = 0;
        if (!placeBlock(target, Material.BRIDGE, false)) {
            bridging = false; // нет блоков или нельзя ставить
            bot.hold(ItemStack.EMPTY);
            thinkTimer = 0;
            return;
        }
        bridgeIdx++;
        Vec3 next = new Vec3(cell[0] + 0.5, floor + 1, cell[1] + 0.5);
        bot.getMoveControl().setWantedPosition(next.x, next.y, next.z, 0.7);
    }

    private static double horiz(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void checkStuck() {
        Vec3 now = bot.position();
        boolean busy = eatTicks > 0 || digPos != null || bridgeBuilding || goal == Goal.COLLECT || goal == Goal.FIGHT
                || (goal == Goal.DIAMONDS && stayTicks > 0) || shopTimer != 0;
        if (!busy && navTarget != null && now.distanceTo(lastPos) < 0.6 && horiz(now, navTarget) > 2) {
            if (++stuckChecks >= 2) {
                stuckChecks = 0;
                bot.getJumpControl().jump();
                if (!bridging) startBridge(navTarget);
                repathTimer = 0;
            }
        } else stuckChecks = 0;
        lastPos = now;
    }

    // ============================================================ блоки

    /** Ставит блок из своего запаса. {@code underSelf} — для клатча, можно ставить под собой. */
    private boolean placeBlock(BlockPos pos, Material mat, boolean underSelf) {
        if (m.placeDenied(pos) != null) return false;
        BlockState here = level.getBlockState(pos);
        if (!here.canBeReplaced()) return false;
        if (!underSelf && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) return false;
        BlockState st = takeMaterial(mat);
        if (st == null) return false;
        level.setBlock(pos, st, Block.UPDATE_ALL);
        m.placed.add(pos.asLong());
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

    /** Сколько тиков копать блок; -1 — нельзя. */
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
            case 1 -> 2f + 2f;   // дерево + Эффективность I
            case 2 -> 4f + 2f;
            case 3 -> 6f + 5f;
            case 4 -> 8f + 10f;
            default -> 1f;
        };
    }

    /** Копает блок по тику. true — сломан. false — ещё копаем. Null-проверка: нельзя — вернёт false и сбросит. */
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
        if (digProgress % 5 == 0) bot.swing(InteractionHand.MAIN_HAND, true);
        digProgress++;
        level.destroyBlockProgress(bot.getId(), pos, Math.min(9, digProgress * 10 / Math.max(1, digTotal)));
        if (digProgress < digTotal) return false;
        level.destroyBlockProgress(bot.getId(), pos, -1);
        digPos = null;
        if (st.getBlock() instanceof BedBlock) {
            MatchTeam owner = m.bedOwner(pos);
            if (owner != null && owner.color != me.team) {
                m.destroyBed(owner, me);
                if (rng.nextFloat() < 0.35f) say(new String[]{"Кровать готова!", "Минус кровать", "Хе-хе", "Следующая!"});
            }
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
        defenseInner = toPos(Geometry.defenseLayer(bed, 1, mapSolid));
        defenseOuter = toPos(Geometry.defenseLayer(bed, 2, mapSolid));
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
        if (cell == null || s.blocks() == 0) {
            s.defenseMissing = 0;
            thinkTimer = 0;
            return;
        }
        Vec3 c = Vec3.atCenterOf(cell);
        if (bot.getEyePosition().distanceTo(c) > 4.3) {
            // встаём снаружи, со стороны клетки
            Vec3 out = c.subtract(t.bedCenter()).multiply(1, 0, 1);
            if (out.lengthSqr() < 1e-3) out = new Vec3(1, 0, 0);
            Vec3 stand = c.add(out.normalize().scale(2.2));
            goTo(new Vec3(stand.x, m.surfaceY + 1, stand.z), 1.0);
            return;
        }
        bot.getNavigation().stop();
        bot.getLookControl().setLookAt(c.x, c.y, c.z);
        bot.hold(new ItemStack(defenseInner.contains(cell) ? me.team.woolItem : Items.END_STONE));
        if (++buildTimer < Math.max(2, diff.bridgeTicksPerBlock / 2)) return;
        buildTimer = 0;
        if (!placeBlock(cell, defenseInner.contains(cell) ? Material.INNER : Material.OUTER, false)) {
            // клетку занял кто-то — попробуем позже
            buildTimer = -10;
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
        LivingEntity best = null;
        double bestD = Balance.BASE_RADIUS + 4;
        if (alarmTarget != null && alarmTarget.isAlive() && alarmTarget.position().distanceTo(bed) < bestD) return alarmTarget;
        for (Participant p : m.all()) {
            if (p.team == me.team) continue;
            LivingEntity e = m.body(p);
            if (e == null) continue;
            double d = e.position().distanceTo(bed);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    // ============================================================ атака кровати

    private void attackBed() {
        if (rushTarget == null || !rushTarget.bedAlive || rushTarget.eliminated) rushTarget = pickRushTarget();
        if (rushTarget == null) {
            thinkTimer = 0;
            return;
        }
        MatchTeam t = rushTarget;
        Vec3 bed = t.bedCenter();
        double d = bot.getEyePosition().distanceTo(bed);
        if (d > 4.4) {
            // подходим к кровати с выбранной стороны
            Vec3 dir = new Vec3(Math.cos(approachAngle), 0, Math.sin(approachAngle));
            Vec3 toBot = bot.position().subtract(bed).multiply(1, 0, 1);
            if (toBot.lengthSqr() > 1e-3 && d > 12) dir = toBot.normalize();
            Vec3 stand = bed.add(dir.scale(3.0));
            goTo(new Vec3(stand.x, m.surfaceY + 1, stand.z), 1.2);
            // защита из обсидиана или долгая стройка — TNT / огненный шар
            if (d < 9 && (s.tnt > 0 || s.fireballs > 0) && age % 60 == 0) blastDefense(t);
            return;
        }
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
                else approachAngle += Math.PI / 2; // с другой стороны
                digPos = null;
                return;
            }
            dig(hp);
            return;
        }
        // мешает блок карты — заходим с другой стороны
        approachAngle += Math.PI / 2;
        repathTimer = 0;
    }

    private MatchTeam pickRushTarget() {
        MatchTeam best = null;
        double bestScore = Double.MAX_VALUE;
        for (MatchTeam o : m.activeTeams()) {
            if (o.color == me.team || !o.bedAlive || o.eliminated) continue;
            double score = bot.position().distanceTo(o.bedCenter());
            for (Participant p : o.members) if (m.body(p) != null && m.body(p).position().distanceTo(o.bedCenter()) < 12) score += 20;
            score += rng.nextDouble() * 15; // разные боты выбирают разные цели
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
            Vec3 at = bed.add(bot.position().subtract(bed).multiply(1, 0, 1).normalize().scale(1.5)).add(0, 1.2, 0);
            PrimedTnt tnt = new PrimedTnt(level, at.x, at.y, at.z, bot);
            tnt.setFuse(Balance.TNT_FUSE);
            level.addFreshEntity(tnt);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1f, 1f);
            // отходим от взрыва
            Vec3 back = bot.position().add(bot.position().subtract(bed).multiply(1, 0, 1).normalize().scale(4));
            bot.getNavigation().moveTo(back.x, m.surfaceY + 1, back.z, 1.3);
        } else if (s.fireballs > 0) {
            throwFireball(bed);
        }
    }

    // ============================================================ охота и бой

    private void hunt() {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (Participant p : m.all()) {
            if (p.team == me.team) continue;
            LivingEntity e = m.body(p);
            if (e == null) continue;
            double d = bot.distanceTo(e);
            if (e.getHealth() < 8) d -= 10; // добить раненого
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) {
            thinkTimer = 0;
            return;
        }
        if (bot.distanceTo(best) < 10 && bot.hasLineOfSight(best)) combat(best);
        else goTo(best.position(), 1.2);
    }

    private void combat(LivingEntity t) {
        double dist = bot.distanceTo(t);
        float err = diff.aimError;
        bot.getLookControl().setLookAt(t.getX() + rng.nextGaussian() * err * 0.01, t.getEyeY() - 0.3, t.getZ() + rng.nextGaussian() * err * 0.01);
        boolean see = bot.hasLineOfSight(t);

        // огненный шар по тому, кто строит мост к нам
        if (s.fireballs > 0 && see && dist > 8 && dist < 24 && standsOnPlaced(t) && rng.nextFloat() < 0.04f) {
            throwFireball(t.position().add(0, 0.5, 0));
            return;
        }
        // лук на дистанции
        if (s.bowTier > 0 && s.arrows > 0 && see && dist > 9 && dist < 34) {
            bot.getNavigation().stop();
            bot.hold(new ItemStack(Items.BOW));
            if (++bowCharge >= 20) {
                shootArrow(t);
                bowCharge = 0;
            }
            return;
        }
        bowCharge = 0;
        bot.hold(ItemStack.EMPTY);

        if (dist > 2.6) {
            if (repathTimer-- <= 0) {
                repathTimer = 5;
                Path path = bot.getNavigation().createPath(t, 1);
                if (path == null || (!path.canReach() && dist > 4)) {
                    // через пустоту не дойти: огненный шар, если есть, иначе забываем цель на 4 секунды
                    if (s.fireballs > 0 && see && dist > 6) throwFireball(t.position().add(0, 0.5, 0));
                    unreachable = t;
                    unreachableUntil = age + 80;
                    thinkTimer = 0;
                    return;
                }
                bot.getNavigation().moveTo(path, 1.25);
            }
            bot.setSprinting(true);
        } else {
            bot.getNavigation().stop();
            // стрейф, только если сбоку есть пол
            if (--strafeTimer <= 0) {
                strafeTimer = 15 + rng.nextInt(20);
                if (rng.nextDouble() < 0.5) strafeDir = -strafeDir;
            }
            if (rng.nextDouble() < diff.strafeSkill && safeSide(strafeDir)) {
                bot.getMoveControl().strafe(0.25f, strafeDir * 0.55f);
            }
            // прыжок для крита
            if (bot.onGround() && attackCd <= 4 && rng.nextDouble() < diff.strafeSkill * 0.12) bot.getJumpControl().jump();
        }
        if (dist <= diff.reach && attackCd <= 0 && see) {
            double hitChance = Math.max(0.35, 1.0 - err / 30.0);
            boolean crit = !bot.onGround() && bot.getDeltaMovement().y < 0 && bot.fallDistance > 0;
            if (rng.nextDouble() < hitChance) bot.strike(t, crit, bot.isSprinting());
            else bot.swing(InteractionHand.MAIN_HAND, true);
            attackCd = 10 + diff.extraAttackDelay + rng.nextInt(3);
            if (bot.isSprinting()) bot.setSprinting(false); // W-tap: сброс спринта для следующего отбрасывания
        }
    }

    private boolean standsOnPlaced(LivingEntity e) {
        BlockPos below = BlockPos.containing(e.getX(), e.getY() - 0.5, e.getZ());
        return m.isPlaced(below);
    }

    private boolean safeSide(int dir) {
        double yaw = Math.toRadians(bot.getYRot());
        double sx = Math.cos(yaw) * dir, sz = Math.sin(yaw) * dir;
        BlockPos below = BlockPos.containing(bot.getX() + sx * 1.2, bot.getY() - 0.5, bot.getZ() + sz * 1.2);
        for (int i = 0; i < 3; i++) if (!level.getBlockState(below.below(i)).isAir()) return true;
        return false;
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
        level.playSound(null, bot.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f, 1f / (rng.nextFloat() * 0.4f + 1.2f) + 0.5f);
    }

    private void throwFireball(Vec3 at) {
        if (s.fireballs <= 0) return;
        Vec3 eye = bot.getEyePosition();
        Vec3 dir = at.subtract(eye).normalize();
        LargeFireball f = new LargeFireball(level, bot, dir, 1);
        f.setPos(eye.x + dir.x * 1.2, eye.y + dir.y * 1.2 - 0.2, eye.z + dir.z * 1.2);
        f.setDeltaMovement(dir.scale(1.4));
        level.addFreshEntity(f);
        s.fireballs--;
        bot.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, bot.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 0.8f, 1f);
    }

    // ============================================================ выживание

    /** Падаем в пустоту: поставить блок под себя, иначе бросить жемчуг домой. */
    private void clutch() {
        if (bot.onGround()) {
            clutchDecided = false;
            return;
        }
        if (bot.getDeltaMovement().y > -0.2 || bot.fallDistance < 1.0f) return;
        BlockPos feet = bot.blockPosition();
        for (int i = 1; i <= 4; i++) if (!level.getBlockState(feet.below(i)).isAir()) return; // пол близко
        if (!clutchDecided) {
            clutchDecided = true;
            clutchWill = rng.nextDouble() < diff.clutchChance;
        }
        if (!clutchWill) return;
        if (s.blocks() > 0 && bot.getY() > m.surfaceY - 12) {
            BlockPos under = BlockPos.containing(bot.getX(), Math.floor(bot.getY()) - 1, bot.getZ());
            if (placeBlock(under, Material.BRIDGE, true)) {
                bot.setPos(bot.getX(), under.getY() + 1.0, bot.getZ());
                bot.setDeltaMovement(bot.getDeltaMovement().x * 0.2, 0, bot.getDeltaMovement().z * 0.2);
                bot.fallDistance = 0;
                bot.hurtMarked = true;
                clutchWill = false;
                resetMotor();
                thinkTimer = 0;
            }
        } else if (s.pearls > 0 && bot.getY() < m.surfaceY - 2) {
            s.pearls--;
            Vec3 home = team().spawn;
            ThrownEnderpearl pearl = new ThrownEnderpearl(level, bot);
            double dx = home.x - bot.getX(), dy = home.y - pearl.getY(), dz = home.z - bot.getZ();
            double h = Math.sqrt(dx * dx + dz * dz);
            pearl.shoot(dx, dy + h * 0.25, dz, 1.6f, 0.5f);
            level.addFreshEntity(pearl);
            clutchWill = false;
        }
    }

    private void startEat() {
        eatTicks = 32;
        s.gapples--;
        bot.getNavigation().stop();
        bot.hold(new ItemStack(Items.GOLDEN_APPLE));
    }

    private void tickEat() {
        eatTicks--;
        if (eatTicks % 4 == 0) level.playSound(null, bot.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.5f, 1f);
        // при угрозе всё равно отбиваемся
        if (target != null && target.isAlive() && bot.distanceTo(target) < 2.2 && attackCd <= 0) combat(target);
        if (eatTicks <= 0) {
            bot.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            bot.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
            level.playSound(null, bot.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.5f, 1f);
            bot.hold(ItemStack.EMPTY);
            thinkTimer = 0;
        }
    }

    // ============================================================ подбор ресурсов

    private void pickup() {
        AABB box = bot.getBoundingBox().inflate(1.0, 0.5, 1.0);
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (!e.isAlive() || e.hasPickUpDelay()) continue;
            ItemStack st = e.getItem();
            int n = st.getCount();
            boolean took = true;
            if (st.is(Items.IRON_INGOT)) s.wallet.merge(Currency.IRON, n, Integer::sum);
            else if (st.is(Items.GOLD_INGOT)) s.wallet.merge(Currency.GOLD, n, Integer::sum);
            else if (st.is(Items.DIAMOND)) s.wallet.merge(Currency.DIAMOND, n, Integer::sum);
            else if (st.is(Items.EMERALD)) s.wallet.merge(Currency.EMERALD, n, Integer::sum);
            else if (st.is(net.minecraft.tags.ItemTags.WOOL)) s.wool += n;
            else if (st.is(Items.END_STONE)) s.endStone += n;
            else if (st.is(Items.OAK_PLANKS)) s.planks += n;
            else if (st.is(Items.GOLDEN_APPLE)) s.gapples += n;
            else if (st.is(Items.ENDER_PEARL)) s.pearls += n;
            else if (st.is(Items.TNT)) s.tnt += n;
            else if (st.is(Items.FIRE_CHARGE)) s.fireballs += n;
            else if (st.is(Items.ARROW)) s.arrows += n;
            else took = false;
            if (took) {
                bot.take(e, n);
                e.discard();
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

    private void say(String[] phrases) {
        m.broadcast(me.display() + "§7: " + phrases[rng.nextInt(phrases.length)]);
    }

    public Goal goal() {
        return goal;
    }
}
