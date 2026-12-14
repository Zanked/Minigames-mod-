package com.example.miniconsole.murder;

import com.example.miniconsole.bedwars.match.SnapshotStore;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.bedwars.ui.Sidebar;
import com.example.miniconsole.murder.bot.MurderBot;
import com.example.miniconsole.murder.bot.MurderChat;
import com.example.miniconsole.murder.core.MurderCore;
import com.example.miniconsole.murder.core.MurderCore.Balance;
import com.example.miniconsole.murder.core.MurderCore.Mode;
import com.example.miniconsole.murder.core.MurderCore.Outcome;
import com.example.miniconsole.murder.core.MurderCore.Role;
import com.example.miniconsole.murder.core.MurderDifficulty;
import com.example.miniconsole.murder.core.MurderPhrases.Topic;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Один раунд Murder Mystery. Сервер решает всё: роли, смерти, золото, луки, бросок меча, конец раунда.
 * Клиенту ничего своего не нужно, кроме модели бота.
 */
public final class MurderMatch {
    private static final Logger LOG = LogUtils.getLogger();
    public enum Phase { RUNNING, ENDING, DONE }
    public enum Cause { SWORD, THROW, ARROW, PENALTY, LEFT }

    /** Тело погибшего — видно всем, боты его «находят». */
    public record Corpse(UUID victim, Vec3 pos, int tick, Entity entity) {}

    public final MinecraftServer server;
    public final ServerLevel level;
    public final MurderMap map;
    public final Mode mode;
    public final MurderDifficulty difficulty;
    public final Map<UUID, MurderParticipant> participants = new LinkedHashMap<>();
    public final Random rng = new Random();
    public final MurderChat chat;
    public final List<Corpse> corpses = new ArrayList<>();
    public final List<Vec3> goldPoints = new ArrayList<>(), hidePoints = new ArrayList<>(), waypoints = new ArrayList<>(), spawns = new ArrayList<>();
    public final Stats stats = new Stats();

    public static final class Stats {
        public int kills, throwsMade, throwKills, arrows, arrowHits, penalties, gold, bodiesFound, accusations, infections, events, traps;
    }

    private Phase phase = Phase.RUNNING;
    private int ticks, endTicks;
    private Outcome outcome = Outcome.NONE;
    private int goldTimer;
    private int pathBudget;
    private int nextEvent = Balance.EVENT_FIRST, eventsDone;
    private Vec3 bowDrop;                       // где лежит лук погибшего детектива
    private ItemEntity bowItem;
    private final Map<UUID, UUID> botOwner = new HashMap<>();         // сущность -> участник
    private final List<Snowball> thrown = new ArrayList<>();
    private final Map<Snowball, Integer> thrownAt = new HashMap<>();
    private final Map<Integer, Integer> secretCloseAt = new HashMap<>();
    private final Map<Integer, Integer> trapReadyAt = new HashMap<>();
    private final Map<Integer, Integer> gateOpenAt = new HashMap<>();
    private final Sidebar sidebar = new Sidebar("§c§lMURDER §f§lMYSTERY");
    private final ServerBossEvent bossBar = new ServerBossEvent(Component.literal("Murder Mystery"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private boolean lastMinuteGiven;

    MurderMatch(MinecraftServer server, ServerLevel level, MurderMap map, Mode mode, MurderDifficulty difficulty) {
        this.server = server;
        this.level = level;
        this.map = map;
        this.mode = mode;
        this.difficulty = difficulty;
        this.chat = new MurderChat(this);
        for (Vec3 v : map.gold) goldPoints.add(MurderWorld.world(map, v));
        for (Vec3 v : map.hide) hidePoints.add(MurderWorld.world(map, v));
        for (Vec3 v : map.waypoints) waypoints.add(MurderWorld.world(map, v));
        for (Vec3 v : map.spawns) spawns.add(MurderWorld.world(map, v));
    }

    // =========================================================== старт

    /** Раздать роли, расставить всех по точкам. */
    void start(List<ServerPlayer> humans) {
        List<MurderParticipant> all = new ArrayList<>(participants.values());
        List<Role> roles = MurderCore.assign(all.size(), mode, rng);
        for (int i = 0; i < all.size(); i++) {
            all.get(i).role = roles.get(i);
            all.get(i).startRole = roles.get(i);
        }
        List<Vec3> pts = new ArrayList<>(spawns);
        Collections.shuffle(pts, rng);
        ServerScoreboard sb = server.getScoreboard();
        PlayerTeam hidden = sb.getPlayerTeam("mm_hidden");
        if (hidden == null) hidden = sb.addPlayerTeam("mm_hidden");
        hidden.setNameTagVisibility(Team.Visibility.NEVER);
        hidden.setCollisionRule(Team.CollisionRule.NEVER);
        hidden.setAllowFriendlyFire(true);
        SnapshotStore snaps = SnapshotStore.get(server);
        int i = 0;
        for (MurderParticipant p : all) {
            Vec3 at = pts.get(i++ % pts.size()).add(rng.nextDouble() - 0.5, 0, rng.nextDouble() - 0.5);
            float yaw = rng.nextFloat() * 360;
            if (p.bot) {
                spawnBot(p, at, yaw);
            } else {
                ServerPlayer sp = server.getPlayerList().getPlayer(p.id);
                if (sp == null) {
                    p.left = true;
                    p.alive = false;
                    continue;
                }
                sp.closeContainer();
                snaps.capture(sp);
                sp.setGameMode(GameType.ADVENTURE);
                sp.removeAllEffects();
                sp.setHealth(sp.getMaxHealth());
                sp.getFoodData().setFoodLevel(20);
                sp.setExperienceLevels(0);
                sp.setExperiencePoints(0);
                sp.teleportTo(level, at.x, at.y, at.z, yaw, 0);
                sb.addPlayerToTeam(sp.getScoreboardName(), hidden);
                bossBar.addPlayer(sp);
                equip(sp, p, false);
                revealRole(sp, p);
            }
        }
        // напарники-убийцы в Double Up знают друг друга
        List<MurderParticipant> murderers = byRole(Role.MURDERER);
        if (murderers.size() > 1) {
            for (MurderParticipant m : murderers) {
                ServerPlayer sp = player(m);
                if (sp == null) continue;
                for (MurderParticipant o : murderers) if (o != m) Msg.chat(sp, "§cВаш напарник-убийца: §f" + o.name);
            }
        }
        chat.atStart();
    }

    private void spawnBot(MurderParticipant p, Vec3 at, float yaw) {
        MurderBot b = MurderBot.create(level, this, p, at, yaw);
        if (b == null) return;
        p.entityId = b.getUUID();
        botOwner.put(b.getUUID(), p.id);
        PlayerTeam hidden = server.getScoreboard().getPlayerTeam("mm_hidden");
        if (hidden != null) server.getScoreboard().addPlayerToTeam(b.getScoreboardName(), hidden);
        if (p.role == Role.DETECTIVE || p.role == Role.SURVIVOR) {
            p.hasBow = true;
            p.arrows = 1;
        }
        refreshBotHands(p);
    }

    private void revealRole(ServerPlayer sp, MurderParticipant p) {
        String sub = switch (p.role) {
            case MURDERER -> "§7Убейте всех. Меч через 10 с. ПКМ мечом — бросок";
            case DETECTIVE -> "§7Найдите убийцу и застрелите его";
            case INNOCENT -> "§7Выживите. 10 золота = лук";
            case SURVIVOR -> "§7Продержитесь до конца. Стреляйте в заражённых";
            case INFECTED -> "§7Заразите всех до конца раунда";
        };
        Msg.title(sp, p.role.color + "§l" + p.role.ru.toUpperCase(), sub, 10, 70, 20);
        Msg.sound(sp, p.role.killer() ? SoundEvents.WITHER_SPAWN : SoundEvents.PLAYER_LEVELUP, 0.6f, 1.2f);
    }

    // =========================================================== снаряжение игроков

    public static final String TAG = "mm_item";

    private static ItemStack kit(ItemStack s) {
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        CompoundTag t = new CompoundTag();
        t.putBoolean(TAG, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    private void equip(ServerPlayer sp, MurderParticipant p, boolean swordNow) {
        var inv = sp.getInventory();
        inv.clearContent();
        inv.selected = 0;
        sp.connection.send(new ClientboundSetCarriedItemPacket(0));
        switch (p.role) {
            case DETECTIVE -> {
                inv.setItem(1, kit(new ItemStack(Items.BOW)));
                inv.setItem(2, new ItemStack(Items.ARROW));
            }
            case SURVIVOR -> {
                inv.setItem(1, kit(new ItemStack(Items.BOW)));
                inv.setItem(2, new ItemStack(Items.ARROW));
            }
            case MURDERER -> {
                if (swordNow) inv.setItem(1, kit(new ItemStack(Items.IRON_SWORD)));
            }
            case INFECTED -> {
                inv.setItem(0, kit(new ItemStack(Items.IRON_SWORD)));
                ItemStack chest = kit(new ItemStack(Items.LEATHER_CHESTPLATE));
                chest.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3F8F2F, false));
                ItemStack helm = kit(new ItemStack(Items.LEATHER_HELMET));
                helm.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3F8F2F, false));
                sp.setItemSlot(EquipmentSlot.CHEST, chest);
                sp.setItemSlot(EquipmentSlot.HEAD, helm);
            }
            default -> { }
        }
        sp.inventoryMenu.broadcastChanges();
    }

    /** Что бот держит в руках и носит (заражённые — в зелёной коже). */
    public void refreshBotHands(MurderParticipant p) {
        MurderBot b = botBody(p);
        if (b == null) return;
        if (p.role == Role.INFECTED) {
            ItemStack chest = new ItemStack(Items.LEATHER_CHESTPLATE);
            chest.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3F8F2F, false));
            ItemStack helm = new ItemStack(Items.LEATHER_HELMET);
            helm.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3F8F2F, false));
            b.setItemSlot(EquipmentSlot.CHEST, chest);
            b.setItemSlot(EquipmentSlot.HEAD, helm);
            b.hold(new ItemStack(Items.IRON_SWORD));
            p.hasSword = true;
        }
    }

    // =========================================================== поиск

    public Phase phase() {
        return phase;
    }

    public int ticks() {
        return ticks;
    }

    public int secondsLeft() {
        return Math.max(0, mode.roundSeconds - ticks / 20);
    }

    public boolean prepared() {
        return ticks >= Balance.PREPARE_TICKS;
    }

    public boolean lastMinute() {
        return secondsLeft() <= Balance.LAST_MINUTE;
    }

    public boolean allowPath() {
        if (pathBudget >= 4) return false;
        pathBudget++;
        return true;
    }

    public MurderParticipant participant(Entity e) {
        if (e == null) return null;
        if (e instanceof ServerPlayer p) return participants.get(p.getUUID());
        UUID owner = botOwner.get(e.getUUID());
        return owner == null ? null : participants.get(owner);
    }

    public ServerPlayer player(MurderParticipant p) {
        return p == null || p.bot ? null : server.getPlayerList().getPlayer(p.id);
    }

    public MurderBot botBody(MurderParticipant p) {
        if (p == null || !p.bot || p.entityId == null) return null;
        Entity e = level.getEntity(p.entityId);
        return e instanceof MurderBot b && b.isAlive() ? b : null;
    }

    /** Тело участника в мире, если он сейчас играет. */
    public LivingEntity body(MurderParticipant p) {
        if (p == null || !p.active()) return null;
        if (p.bot) return botBody(p);
        ServerPlayer sp = player(p);
        return sp != null && sp.level() == level && !sp.isSpectator() ? sp : null;
    }

    public List<MurderParticipant> byRole(Role r) {
        List<MurderParticipant> out = new ArrayList<>();
        for (MurderParticipant p : participants.values()) if (p.role == r) out.add(p);
        return out;
    }

    public List<ServerPlayer> onlinePlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (MurderParticipant p : participants.values()) {
            ServerPlayer sp = player(p);
            if (sp != null && sp.level() == level) out.add(sp);
        }
        return out;
    }

    public void broadcast(String s) {
        for (ServerPlayer p : onlinePlayers()) Msg.chat(p, s);
    }

    public void titleAll(String t, String sub) {
        for (ServerPlayer p : onlinePlayers()) Msg.title(p, t, sub, 5, 50, 15);
    }

    /** Держит ли участник меч в руке (это видят все вокруг). */
    public boolean holdingSword(MurderParticipant p) {
        LivingEntity b = body(p);
        return b != null && b.getMainHandItem().is(Items.IRON_SWORD);
    }

    public boolean hasBow(MurderParticipant p) {
        if (p.bot) return p.hasBow;
        ServerPlayer sp = player(p);
        return sp != null && sp.getInventory().countItem(Items.BOW) > 0;
    }

    public Vec3 bowDrop() {
        return bowItem != null && bowItem.isAlive() ? bowItem.position() : null;
    }

    public int aliveGood() {
        int n = 0;
        for (MurderParticipant p : participants.values()) if (p.alive && !p.left && p.role.good()) n++;
        return n;
    }

    public int aliveBad() {
        int n = 0;
        for (MurderParticipant p : participants.values()) if (p.alive && !p.left && p.role.killer()) n++;
        return n;
    }

    // =========================================================== убийства

    /** Удар мечом вплотную (игрок или бот). */
    public void melee(MurderParticipant attacker, MurderParticipant victim) {
        if (attacker == null || victim == null || attacker == victim || !attacker.active() || !victim.active()) return;
        if (!attacker.role.killer() || !victim.role.good()) return;
        if (!prepared() && attacker.role.killer()) return;
        kill(victim, attacker, Cause.SWORD);
    }

    /** Брошенный меч попал. */
    public void swordHit(MurderParticipant thrower, MurderParticipant victim) {
        if (thrower == null || victim == null || !victim.active() || !victim.role.good()) return;
        stats.throwKills++;
        kill(victim, thrower, Cause.THROW);
    }

    /** Стрела попала. Невиновный, застреливший невиновного, погибает сам. */
    public void arrowHit(MurderParticipant shooter, MurderParticipant victim) {
        if (victim == null || !victim.active() || shooter == victim) return;
        if (shooter != null) {
            shooter.arrowsHit++;
            stats.arrowHits++;
        }
        if (mode == Mode.INFECTION) {
            if (victim.role == Role.INFECTED) kill(victim, shooter, Cause.ARROW);
            return; // выжившие друг друга не ранят
        }
        kill(victim, shooter, Cause.ARROW);
        if (shooter != null && shooter.active() && shooter.role.good() && victim.role.good()) {
            stats.penalties++;
            ServerPlayer sp = player(shooter);
            if (sp != null) Msg.title(sp, "§c§lВЫ УБИЛИ НЕВИНОВНОГО", "§7За это — смерть", 5, 50, 15);
            kill(shooter, null, Cause.PENALTY);
        }
    }

    public void kill(MurderParticipant victim, MurderParticipant killer, Cause cause) {
        if (victim == null || !victim.active() || phase != Phase.RUNNING) return;
        LivingEntity body = body(victim);
        Vec3 pos = body != null ? body.position() : spawns.get(0);
        float yaw = body != null ? body.getYRot() : 0;
        if (killer != null && killer != victim) {
            killer.kills++;
            stats.kills++;
        }
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1.2f, 0.9f + rng.nextFloat() * 0.2f);

        // ---- заражение
        if (mode == Mode.INFECTION) {
            if (victim.role == Role.SURVIVOR && killer != null && killer.role == Role.INFECTED) {
                stats.infections++;
                victim.role = Role.INFECTED;
                victim.hasBow = false;
                victim.arrows = 0;
                broadcast("§2" + victim.name + " §7заражён! Выживших: §a" + aliveGood());
                infectedRespawn(victim, 60);
                checkOutcome();
                return;
            }
            if (victim.role == Role.INFECTED) {
                infectedRespawn(victim, Balance.INFECTED_RESPAWN);
                return;
            }
        }

        // ---- настоящая смерть
        victim.alive = false;
        victim.deathTick = ticks;
        if (body != null) {
            MurderBot c = MurderBot.corpse(level, victim.name, pos, yaw);
            if (c != null) corpses.add(new Corpse(victim.id, pos, ticks, c));
        }
        if (victim.role == Role.DETECTIVE || (hasBow(victim) && victim.role == Role.INNOCENT)) dropBow(pos, victim.role == Role.DETECTIVE);
        for (MurderParticipant w : participants.values()) {
            MurderBot wb = botBody(w);
            if (wb != null && w != killer && w != victim) wb.brain().witnessDeath(victim, killer, cause, pos);
        }
        if (victim.bot) {
            MurderBot b = botBody(victim);
            if (b != null) {
                botOwner.remove(b.getUUID());
                b.discard();
            }
            victim.entityId = null;
        } else {
            ServerPlayer sp = player(victim);
            if (sp != null) {
                sp.getInventory().clearContent();
                sp.removeAllEffects();
                sp.setGameMode(GameType.SPECTATOR);
                if (cause != Cause.PENALTY) Msg.title(sp, "§c§lВЫ ПОГИБЛИ", killer != null ? "§7Вас убил " + killer.name : "", 5, 60, 15);
            }
        }
        for (ServerPlayer sp : onlinePlayers()) {
            if (sp.getUUID().equals(victim.id)) continue;
            Msg.bar(sp, "§7Осталось " + (mode == Mode.INFECTION ? "выживших" : "невиновных") + ": §a" + aliveGood());
        }
        checkOutcome();
    }

    private void infectedRespawn(MurderParticipant p, int delay) {
        p.respawnTicks = delay;
        if (p.bot) {
            MurderBot b = botBody(p);
            if (b != null) {
                botOwner.remove(b.getUUID());
                b.discard();
            }
            p.entityId = null;
        } else {
            ServerPlayer sp = player(p);
            if (sp != null) {
                sp.setGameMode(GameType.SPECTATOR);
                Msg.title(sp, "§2§lЗАРАЖЕНЫ", "§7Возрождение через " + (delay / 20 + 1) + " с", 5, 30, 10);
            }
        }
    }

    private void respawnInfected(MurderParticipant p) {
        p.respawnTicks = -1;
        Vec3 at = spawns.get(rng.nextInt(spawns.size()));
        if (p.bot) {
            spawnBot(p, at, rng.nextFloat() * 360);
            return;
        }
        ServerPlayer sp = player(p);
        if (sp == null) return;
        sp.teleportTo(level, at.x, at.y, at.z, sp.getYRot(), 0);
        sp.setGameMode(GameType.ADVENTURE);
        equip(sp, p, true);
        Msg.title(sp, "§2§lЗАРАЖЁННЫЙ", "§7Догоните выживших", 5, 40, 10);
    }

    private void dropBow(Vec3 pos, boolean detective) {
        if (bowItem != null && bowItem.isAlive()) return;
        ItemEntity e = new ItemEntity(level, pos.x, pos.y + 0.3, pos.z, kit(new ItemStack(Items.BOW)));
        e.setDeltaMovement(Vec3.ZERO);
        e.setUnlimitedLifetime();
        e.setGlowingTag(true);
        e.addTag("mm_bow");
        e.setPickUpDelay(20);
        level.addFreshEntity(e);
        bowItem = e;
        bowDrop = pos;
        if (detective) {
            titleAll("§b§lДЕТЕКТИВ ПОГИБ", "§7Его лук лежит на полу — подберите!");
            chat.detectiveDown();
        }
    }

    /** Кто-то подобрал лук погибшего детектива. */
    public void bowPicked(MurderParticipant p) {
        bowItem = null;
        bowDrop = null;
        if (p.bot) {
            p.hasBow = true;
            p.arrows = Math.max(p.arrows, 1);
            MurderBot b = botBody(p);
            if (b != null) b.brain().gotBow();
        } else {
            ServerPlayer sp = player(p);
            if (sp != null && sp.getInventory().countItem(Items.ARROW) == 0) sp.getInventory().add(new ItemStack(Items.ARROW));
        }
        broadcast("§bКто-то подобрал лук детектива!");
    }

    public boolean canPickBow(MurderParticipant p) {
        return p != null && p.active() && (p.role == Role.INNOCENT) && !hasBow(p);
    }

    // =========================================================== золото

    private void tickGold() {
        if (goldPoints.isEmpty() || ++goldTimer < Balance.GOLD_INTERVAL) return;
        goldTimer = 0;
        int lying = level.getEntitiesOfClass(ItemEntity.class, arenaBox(), e -> e.getItem().is(Items.GOLD_INGOT)).size();
        if (lying >= goldPoints.size() * Balance.GOLD_MAX_SHARE) return;
        for (int tries = 0; tries < 6; tries++) {
            Vec3 at = goldPoints.get(rng.nextInt(goldPoints.size()));
            if (!level.getEntitiesOfClass(ItemEntity.class, new AABB(at, at).inflate(0.8)).isEmpty()) continue;
            spawnGold(at);
            return;
        }
    }

    private void spawnGold(Vec3 at) {
        ItemEntity e = new ItemEntity(level, at.x, at.y + 0.2, at.z, new ItemStack(Items.GOLD_INGOT));
        e.setDeltaMovement(Vec3.ZERO);
        e.setUnlimitedLifetime();
        level.addFreshEntity(e);
    }

    private AABB arenaBox() {
        return new AABB(-60, MurderWorld.BASE_Y - 10, -60, 60, MurderWorld.BASE_Y + 40, 60);
    }

    /** Подобрано золото (игрок — уже в инвентаре, бот — счётчик). Каждые 10 — лук или стрела. */
    public void gold(MurderParticipant p, int n) {
        if (p == null || n <= 0) return;
        p.goldTotal += n;
        stats.gold += n;
        if (p.bot) {
            p.gold += n;
            while (p.gold >= Balance.GOLD_FOR_BOW) {
                p.gold -= Balance.GOLD_FOR_BOW;
                if (!p.role.good()) continue;
                if (!p.hasBow) {
                    p.hasBow = true;
                    MurderBot b = botBody(p);
                    if (b != null) b.brain().gotBow();
                }
                p.arrows++;
            }
            return;
        }
        ServerPlayer sp = player(p);
        if (sp == null) return;
        while (sp.getInventory().countItem(Items.GOLD_INGOT) >= Balance.GOLD_FOR_BOW) {
            if (!p.role.good()) break;
            com.example.miniconsole.bedwars.match.Kit.take(sp, Items.GOLD_INGOT, Balance.GOLD_FOR_BOW);
            if (sp.getInventory().countItem(Items.BOW) == 0) {
                sp.getInventory().add(kit(new ItemStack(Items.BOW)));
                Msg.title(sp, "", "§a+ Лук и стрела", 0, 30, 10);
            } else {
                Msg.bar(sp, "§a+ Стрела");
            }
            sp.getInventory().add(new ItemStack(Items.ARROW));
            Msg.sound(sp, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.6f);
        }
        p.gold = sp.getInventory().countItem(Items.GOLD_INGOT);
    }

    // =========================================================== бросок меча

    public boolean throwSword(MurderParticipant p, LivingEntity from, float xRot, float yRot) {
        if (!p.active() || p.role != Role.MURDERER || !prepared()) return false;
        Snowball s = new Snowball(level, from);
        s.setItem(new ItemStack(Items.IRON_SWORD));
        s.shootFromRotation(from, xRot, yRot, 0f, 1.9f, 0.2f);
        s.setNoGravity(true);
        s.addTag("mm_sword");
        level.addFreshEntity(s);
        thrown.add(s);
        thrownAt.put(s, ticks);
        stats.throwsMade++;
        level.playSound(null, from.getX(), from.getY(), from.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.8f, 1.3f);
        // бросок видят все рядом: это улика
        for (MurderParticipant w : participants.values()) {
            MurderBot wb = botBody(w);
            if (wb != null && w != p) wb.brain().sawThrow(p, from);
        }
        return true;
    }

    private void tickThrown() {
        Iterator<Snowball> it = thrown.iterator();
        while (it.hasNext()) {
            Snowball s = it.next();
            if (!s.isAlive() || ticks - thrownAt.getOrDefault(s, ticks) > Balance.SWORD_FLIGHT_TICKS) {
                s.discard();
                thrownAt.remove(s);
                it.remove();
            }
        }
    }

    // =========================================================== тайные комнаты и проходы

    /** Рычаг тайника: открыть на 8 секунд. */
    public boolean useLever(BlockPos lever) {
        for (int i = 0; i < map.secrets.size(); i++) {
            if (MurderWorld.world(map, map.secrets.get(i).lever()).equals(lever)) {
                openSecret(i, Balance.SECRET_OPEN_TICKS);
                return true;
            }
        }
        return false;
    }

    // =========================================================== ловушки

    public int trapAt(BlockPos button) {
        for (int i = 0; i < map.traps.size(); i++) if (MurderWorld.world(map, map.traps.get(i).button()).equals(button)) return i;
        return -1;
    }

    public boolean trapReady(int i) {
        return ticks >= trapReadyAt.getOrDefault(i, 0);
    }

    /** Мировые координаты кнопки ловушки. */
    public Vec3 trapButton(int i) {
        return Vec3.atCenterOf(MurderWorld.world(map, map.traps.get(i).button()));
    }

    /** Кто сейчас внутри области ловушки. */
    public List<MurderParticipant> inTrap(int i) {
        MurderMap.Trap t = map.traps.get(i);
        List<MurderParticipant> out = new ArrayList<>();
        for (MurderParticipant p : participants.values()) {
            LivingEntity b = body(p);
            if (b != null && t.contains(MurderWorld.local(map, b.blockPosition()))) out.add(p);
        }
        return out;
    }

    /** Нажать ловушку. false — ещё перезаряжается. */
    public boolean triggerTrap(int i, MurderParticipant by) {
        if (phase != Phase.RUNNING || !trapReady(i)) return false;
        MurderMap.Trap t = map.traps.get(i);
        trapReadyAt.put(i, ticks + Balance.TRAP_COOLDOWN);
        stats.traps++;
        BlockPos btn = MurderWorld.world(map, t.button());
        level.playSound(null, btn, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 1f, 1f);
        for (MurderParticipant p : inTrap(i)) {
            LivingEntity b = body(p);
            if (b == null) continue;
            switch (t.kind()) {
                case "dark" -> {
                    b.addEffect(new MobEffectInstance(MobEffects.DARKNESS, Balance.TRAP_DARK, 0, false, false));
                    b.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
                }
                case "slow" -> b.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.TRAP_SLOW, 3, false, true));
                default -> b.addEffect(new MobEffectInstance(MobEffects.GLOWING, Balance.TRAP_GLOW, 0, false, false));
            }
            ServerPlayer sp = player(p);
            if (sp != null) Msg.bar(sp, "§c⚠ Ловушка: §f" + t.name());
        }
        switch (t.kind()) {
            case "dark" -> level.playSound(null, btn, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1f, 0.7f);
            case "slow" -> level.playSound(null, btn, SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.BLOCKS, 1.2f, 0.8f);
            default -> level.playSound(null, btn, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5f, 1.2f);
        }
        return true;
    }

    public void openSecret(int i, int duration) {
        MurderMap.Secret s = map.secrets.get(i);
        for (BlockPos b : s.blocks()) level.setBlock(MurderWorld.world(map, b), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        secretCloseAt.put(i, ticks + duration);
        BlockPos l = MurderWorld.world(map, s.lever());
        level.playSound(null, l, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.8f, 0.8f);
    }

    public boolean secretOpen(int i) {
        return secretCloseAt.containsKey(i);
    }

    private void tickSecrets() {
        Iterator<Map.Entry<Integer, Integer>> it = secretCloseAt.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> e = it.next();
            if (ticks < e.getValue()) continue;
            MurderMap.Secret s = map.secrets.get(e.getKey());
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(s.block()));
            boolean blocked = false;
            for (BlockPos b : s.blocks()) {
                if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(MurderWorld.world(map, b))).isEmpty()) blocked = true;
            }
            if (blocked) {
                e.setValue(ticks + 20); // кто-то в проходе — подождём
                continue;
            }
            for (BlockPos b : s.blocks()) level.setBlock(MurderWorld.world(map, b), block.defaultBlockState(), Block.UPDATE_ALL);
            level.playSound(null, MurderWorld.world(map, s.lever()), SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.8f, 0.8f);
            it.remove();
        }
        Iterator<Map.Entry<Integer, Integer>> gi = gateOpenAt.entrySet().iterator();
        while (gi.hasNext()) {
            Map.Entry<Integer, Integer> e = gi.next();
            if (ticks < e.getValue()) continue;
            for (BlockPos b : map.gates.get(e.getKey()).blocks()) {
                BlockPos w = MurderWorld.world(map, b);
                if (level.getBlockState(w).is(Blocks.IRON_BARS)) level.setBlock(w, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            gi.remove();
        }
    }

    // =========================================================== случайные события

    private void tickEvents() {
        if (eventsDone >= Balance.EVENT_MAX || ticks < nextEvent || lastMinute()) return;
        eventsDone++;
        stats.events++;
        nextEvent = ticks + Balance.EVENT_GAP_MIN + rng.nextInt(Balance.EVENT_GAP_MAX - Balance.EVENT_GAP_MIN);
        int kind = rng.nextInt(5);
        switch (kind) {
            case 0 -> { // отключение света — для всех, без исключений
                titleAll("§8§lСВЕТ ПОГАС", "§7Держитесь вместе...");
                for (MurderParticipant p : participants.values()) {
                    LivingEntity b = body(p);
                    if (b != null) b.addEffect(new MobEffectInstance(MobEffects.DARKNESS, Balance.BLACKOUT_TICKS, 0, false, false));
                }
                level.playSound(null, 0, MurderWorld.BASE_Y + 3, 0, SoundEvents.LEVER_CLICK, SoundSource.MASTER, 2f, 0.5f);
            }
            case 1 -> { // золотой дождь
                titleAll("§6§lЗОЛОТОЙ ДОЖДЬ", "§7Золото появилось по всей карте");
                for (Vec3 g : goldPoints) {
                    if (level.getEntitiesOfClass(ItemEntity.class, new AABB(g, g).inflate(0.8)).isEmpty() && rng.nextFloat() < 0.6f) spawnGold(g);
                }
            }
            case 2 -> { // закрытие прохода
                if (map.gates.isEmpty()) return;
                int gi = rng.nextInt(map.gates.size());
                for (BlockPos b : map.gates.get(gi).blocks()) {
                    BlockPos w = MurderWorld.world(map, b);
                    if (level.getBlockState(w).isAir() && level.getEntitiesOfClass(LivingEntity.class, new AABB(w)).isEmpty()) {
                        level.setBlock(w, Blocks.IRON_BARS.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
                gateOpenAt.put(gi, ticks + Balance.GATE_TICKS);
                titleAll("§7§lПРОХОД ЗАКРЫТ", "§f" + map.gates.get(gi).name() + " §7— на 30 с");
            }
            case 3 -> { // тайные комнаты открываются
                if (map.secrets.isEmpty()) return;
                for (int i = 0; i < map.secrets.size(); i++) openSecret(i, Balance.SECRET_EVENT_TICKS);
                titleAll("§d§lТАЙНИКИ ОТКРЫТЫ", "§7Ищите скрытые комнаты");
            }
            default -> { // сигнализация: все подсвечены на 4 секунды
                titleAll("§c§lСИГНАЛИЗАЦИЯ", "§7Все видны сквозь стены");
                for (MurderParticipant p : participants.values()) {
                    LivingEntity b = body(p);
                    if (b != null) b.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, false));
                }
                for (ServerPlayer sp : onlinePlayers()) Msg.sound(sp, SoundEvents.BELL_BLOCK, 1f, 1f);
            }
        }
        LOG.info("Murder event #{} kind={} at {}s", eventsDone, kind, ticks / 20);
    }

    // =========================================================== тик

    public void tick() {
        ticks++;
        pathBudget = 0;
        chat.tick();
        if (phase == Phase.ENDING) {
            if (++endTicks >= 160) phase = Phase.DONE;
            return;
        }
        if (phase != Phase.RUNNING) return;
        if (ticks == Balance.PREPARE_TICKS) giveSwords();
        tickGold();
        tickArrows();
        tickThrown();
        tickSecrets();
        tickEvents();
        if (!lastMinuteGiven && lastMinute()) giveLastMinute();
        if (ticks % 20 == 0) {
            tickCompass();
            for (ServerPlayer sp : onlinePlayers()) {
                sp.getFoodData().setFoodLevel(20);
            }
            updateUi();
        }
        for (MurderParticipant p : participants.values()) {
            if (p.respawnTicks > 0 && --p.respawnTicks == 0) respawnInfected(p);
        }
        // выпали за карту — вернуть на спавн
        for (MurderParticipant p : participants.values()) {
            LivingEntity b = body(p);
            if (b != null && b.getY() < MurderWorld.BASE_Y - 6) {
                Vec3 at = spawns.get(rng.nextInt(spawns.size()));
                b.teleportTo(at.x, at.y, at.z);
            }
        }
        if (ticks / 20 >= mode.roundSeconds) {
            outcome = MurderCore.outcome(mode, aliveGood(), aliveBad(), true);
            end();
        }
    }

    private void giveSwords() {
        for (MurderParticipant p : byRole(Role.MURDERER)) {
            p.hasSword = true;
            ServerPlayer sp = player(p);
            if (sp != null) {
                sp.getInventory().setItem(1, kit(new ItemStack(Items.IRON_SWORD)));
                Msg.title(sp, "", "§cМеч получен. ПКМ — бросок", 0, 40, 10);
                Msg.sound(sp, SoundEvents.ARMOR_EQUIP_IRON.value(), 1f, 0.8f);
            }
        }
        broadcast("§7Убийца получил меч. Будьте осторожны...");
    }

    private void giveLastMinute() {
        lastMinuteGiven = true;
        titleAll("§c§lПОСЛЕДНЯЯ МИНУТА", mode == Mode.INFECTION ? "§7Держитесь!" : "§7Убийца получил компас");
        for (MurderParticipant p : participants.values()) {
            if (!p.role.killer() || !p.active()) continue;
            ServerPlayer sp = player(p);
            if (sp != null) sp.getInventory().add(kit(new ItemStack(Items.COMPASS)));
        }
    }

    /** Компас убийцы указывает на ближайшую жертву. */
    private void tickCompass() {
        if (!lastMinuteGiven) return;
        for (MurderParticipant p : participants.values()) {
            ServerPlayer sp = player(p);
            if (sp == null || !p.active() || !p.role.killer()) continue;
            LivingEntity best = null;
            double bd = Double.MAX_VALUE;
            for (MurderParticipant o : participants.values()) {
                if (!o.role.good()) continue;
                LivingEntity b = body(o);
                if (b != null && b.distanceTo(sp) < bd) {
                    bd = b.distanceTo(sp);
                    best = b;
                }
            }
            if (best == null) continue;
            LodestoneTracker tr = new LodestoneTracker(Optional.of(GlobalPos.of(level.dimension(), best.blockPosition())), false);
            var inv = sp.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.COMPASS)) inv.getItem(i).set(DataComponents.LODESTONE_TRACKER, tr);
        }
    }

    /** Стрела детектива (и выживших в заражении) восстанавливается. */
    private void tickArrows() {
        for (MurderParticipant p : participants.values()) {
            if (!p.active()) continue;
            boolean regen = p.role == Role.DETECTIVE || p.role == Role.SURVIVOR;
            if (!regen) continue;
            int cd = p.role == Role.SURVIVOR ? Balance.SURVIVOR_ARROW_COOLDOWN : Balance.DETECTIVE_ARROW_COOLDOWN;
            if (p.bot) {
                if (p.hasBow && p.arrows == 0 && ++p.arrowCooldown >= cd) {
                    p.arrows = 1;
                    p.arrowCooldown = 0;
                }
                continue;
            }
            ServerPlayer sp = player(p);
            if (sp == null || sp.getInventory().countItem(Items.BOW) == 0) continue;
            if (sp.getInventory().countItem(Items.ARROW) > 0) {
                p.arrowCooldown = 0;
                continue;
            }
            if (++p.arrowCooldown >= cd) {
                p.arrowCooldown = 0;
                sp.getInventory().add(new ItemStack(Items.ARROW));
            } else if (p.arrowCooldown % 20 == 0) {
                Msg.bar(sp, "§7Стрела через §e" + ((cd - p.arrowCooldown) / 20 + 1) + " с");
            }
        }
    }

    /** Бот выстрелил — учёт. */
    public void shot(MurderParticipant p) {
        p.arrowsShot++;
        stats.arrows++;
    }

    // =========================================================== конец

    private void checkOutcome() {
        if (phase != Phase.RUNNING) return;
        Outcome o = MurderCore.outcome(mode, aliveGood(), aliveBad(), false);
        if (o != Outcome.NONE) {
            outcome = o;
            end();
        }
    }

    public void end() {
        if (phase != Phase.RUNNING) return;
        phase = Phase.ENDING;
        endTicks = 0;
        if (outcome == Outcome.NONE) outcome = MurderCore.outcome(mode, aliveGood(), aliveBad(), true);
        String title = switch (outcome) {
            case INNOCENTS_WIN -> "§a§lНЕВИНОВНЫЕ ПОБЕДИЛИ";
            case MURDERERS_WIN -> "§c§lУБИЙЦА ПОБЕДИЛ";
            case SURVIVORS_WIN -> "§a§lВЫЖИВШИЕ ПРОДЕРЖАЛИСЬ";
            case INFECTED_WIN -> "§2§lЗАРАЖЕНЫ ВСЕ";
            default -> "§7§lРАУНД ОКОНЧЕН";
        };
        StringBuilder bad = new StringBuilder();
        for (MurderParticipant p : participants.values()) {
            if (p.startRole == Role.MURDERER || p.startRole == Role.INFECTED) bad.append(bad.length() > 0 ? ", " : "").append(p.name);
        }
        String sub = mode == Mode.INFECTION ? "§7Первый заражённый: §2" + bad : "§7Убийца: §c" + bad;
        for (ServerPlayer sp : onlinePlayers()) {
            MurderParticipant p = participants.get(sp.getUUID());
            boolean won = p != null && (p.role.good() == outcome.goodWon());
            Msg.title(sp, title, sub, 10, 80, 20);
            Msg.sound(sp, won ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.VILLAGER_NO, 1f, 1f);
        }
        broadcast("§6§l═══ ИТОГИ ═══");
        broadcast(sub);
        for (MurderParticipant p : participants.values()) {
            if (p.startRole == Role.DETECTIVE) broadcast("§7Детектив: §b" + p.name + (p.alive ? " §a(выжил)" : ""));
        }
        MurderParticipant hero = null;
        for (MurderParticipant p : participants.values()) if (p.kills > 0 && p.startRole.good() && (hero == null || p.kills > hero.kills)) hero = p;
        if (hero != null && mode != Mode.INFECTION) broadcast("§e★ Герой раунда: §f" + hero.name);
        MurderStats stats = MurderStats.get(server);
        for (MurderParticipant p : participants.values()) {
            if (p.bot) continue;
            boolean won = p.role.good() == outcome.goodWon();
            stats.record(p, won, mode, ticks);
        }
        chat.atEnd(outcome);
        LOG.info("Murder round ended at {}s: {} (mode {})", ticks / 20, outcome, mode);
    }

    public Outcome outcome() {
        return outcome;
    }

    // =========================================================== табло

    private void updateUi() {
        int left = secondsLeft();
        bossBar.setName(Component.literal("§f" + mode.title + " §7— §e" + MurderCore.clock(left)));
        bossBar.setProgress(Math.max(0f, Math.min(1f, left / (float) mode.roundSeconds)));
        bossBar.setColor(lastMinute() ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.WHITE);
        boolean detAlive = false;
        for (MurderParticipant p : participants.values()) if (p.startRole == Role.DETECTIVE && p.alive) detAlive = true;
        for (ServerPlayer sp : onlinePlayers()) {
            MurderParticipant me = participants.get(sp.getUUID());
            List<String> lines = new ArrayList<>();
            lines.add("§7" + map.name + " · " + mode.title);
            lines.add("§1");
            lines.add("§fРоль: " + (me == null ? "§7зритель" : me.role.color + me.role.ru + (me.alive ? "" : " §8(мёртв)")));
            lines.add("§2");
            lines.add("§fОсталось: §e" + MurderCore.clock(left));
            lines.add("§f" + (mode == Mode.INFECTION ? "Выживших" : "Невиновных") + ": §a" + aliveGood());
            if (mode == Mode.INFECTION) lines.add("§fЗаражённых: §2" + aliveBad());
            else lines.add("§fДетектив: " + (detAlive ? "§aжив" : bowDrop() != null ? "§cлук на полу" : "§cпогиб"));
            lines.add("§3");
            if (me != null && me.role.good()) lines.add("§fЗолото: §6" + sp.getInventory().countItem(Items.GOLD_INGOT) + "§7/10");
            if (me != null) lines.add("§fУбийства: §c" + me.kills);
            lines.add("§4");
            lines.add("§dminiconsole");
            sidebar.show(sp, lines);
        }
    }

    // =========================================================== выход и уборка

    public void leave(MurderParticipant p) {
        if (p.bot || p.left) return;
        ServerPlayer sp = player(p);
        if (sp != null) {
            sidebar.hide(sp);
            bossBar.removePlayer(sp);
        }
        if (p.active() && phase == Phase.RUNNING) {
            p.left = true;
            p.alive = false;
            broadcast("§7" + p.name + " вышел из игры");
            checkOutcome();
        }
        p.left = true;
    }

    void dispose() {
        for (MurderParticipant p : participants.values()) {
            MurderBot b = botBody(p);
            if (b != null) b.discard();
            ServerPlayer sp = player(p);
            if (sp != null) {
                sidebar.hide(sp);
                bossBar.removePlayer(sp);
            }
        }
        for (Corpse c : corpses) c.entity().discard();
        for (Snowball s : thrown) s.discard();
        bossBar.removeAllPlayers();
        PlayerTeam t = server.getScoreboard().getPlayerTeam("mm_hidden");
        if (t != null) server.getScoreboard().removePlayerTeam(t);
    }

    public String summary() {
        return "§c" + map.name + " §7" + mode.title + " §e" + MurderCore.clock(secondsLeft()) + " §7живых: §a" + aliveGood();
    }

    public BlockState blockAt(BlockPos p) {
        return level.getBlockState(p);
    }
}
