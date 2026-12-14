package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.TeamColor;
import com.example.miniconsole.bedwars.bot.BotEntity;
import com.example.miniconsole.bedwars.core.Balance;
import com.example.miniconsole.bedwars.core.Currency;
import com.example.miniconsole.bedwars.core.Upgrade;
import com.example.miniconsole.bedwars.ui.Hologram;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.bedwars.ui.Sidebar;
import com.example.miniconsole.bedwars.world.ArenaMap;
import com.example.miniconsole.bedwars.world.ArenaWorld;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Один матч BedWars. Всё серверное: клиенту не нужно ничего, кроме ванильных окон, титров и табло. */
public final class Match {
    public enum Phase { RUNNING, ENDING, DONE }

    public final MinecraftServer server;
    public final ServerLevel level;
    public final ArenaMap map;
    public final Map<TeamColor, MatchTeam> teams = new EnumMap<>(TeamColor.class);
    public final Map<UUID, Participant> participants = new LinkedHashMap<>();
    public final LongOpenHashSet placed = new LongOpenHashSet();
    public final Random rng = new Random();
    public final int surfaceY;
    public final Vec3 center;
    public final GameEvents events;
    public final com.example.miniconsole.bedwars.bot.BotChat chat;
    /** Счётчики для автотеста и отладки. */
    public final Stats stats = new Stats();

    public static final class Stats {
        public int botBlocks, clutches, clutchFails, beds, kills, finals, paths, pathsDenied, fireballs, arrows, purchases;
    }

    private int pathBudget;
    private boolean firstBlood;

    private Phase phase = Phase.RUNNING;
    private int ticks;
    private int endTicks;
    private TeamColor winner;
    private final List<MapGenerator> mapGens = new ArrayList<>();
    private final Map<UUID, UUID> botEntities = new HashMap<>();       // entity -> participant
    private final Map<UUID, long[]> combatTags = new HashMap<>();      // жертва -> [hi, lo, tick] нападавшего
    private final List<long[]> scheduledTicks = new ArrayList<>();
    private final List<Runnable> scheduledTasks = new ArrayList<>();
    private final Set<UUID> hiddenArmor = new HashSet<>();
    private final List<Hologram> holograms = new ArrayList<>();
    private final List<Entity> dragons = new ArrayList<>();
    private final Sidebar sidebar = new Sidebar("§d§lBED§f§lWARS");
    private final ServerBossEvent bossBar = new ServerBossEvent(Component.literal("BedWars"),
            BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS);
    private int lastMilestoneSecond = -1;

    /** Генератор алмазов или изумрудов на карте. */
    private final class MapGenerator {
        final Vec3 pos;
        final boolean emerald;
        final Hologram holo;
        int timer;

        MapGenerator(Vec3 pos, boolean emerald) {
            this.pos = pos;
            this.emerald = emerald;
            this.holo = new Hologram(level, pos.add(0, 2.6, 0), "");
            holograms.add(holo);
        }

        int interval() {
            int[] table = emerald ? Balance.EMERALD_INTERVAL : Balance.DIAMOND_INTERVAL;
            return table[emerald ? Balance.emeraldLevel(second()) : Balance.diamondLevel(second())];
        }

        void tick() {
            int interval = interval();
            if (++timer >= interval) {
                timer = 0;
                spawnResource(pos, emerald ? Items.EMERALD : Items.DIAMOND, emerald ? Balance.EMERALD_CAP : Balance.DIAMOND_CAP);
            }
            if (ticks % 10 == 0) {
                int lvl = (emerald ? Balance.emeraldLevel(second()) : Balance.diamondLevel(second())) + 1;
                int left = (interval - timer + 19) / 20;
                holo.set((emerald ? "§2§lИзумруды " : "§b§lАлмазы ") + "§f" + Upgrade.roman(lvl) + "\n§7через §e" + left + " с");
            }
        }
    }

    Match(MinecraftServer server, ServerLevel level, ArenaMap map) {
        this.server = server;
        this.level = level;
        this.map = map;
        this.surfaceY = ArenaWorld.surface(map);
        this.center = new Vec3(0.5, surfaceY + 1, 0.5);
        for (Map.Entry<TeamColor, ArenaMap.TeamSpot> e : map.teams.entrySet()) {
            teams.put(e.getKey(), new MatchTeam(e.getKey(), e.getValue(),
                    v -> ArenaWorld.world(map, v), p -> ArenaWorld.world(map, p)));
        }
        this.events = new GameEvents(this);
        this.chat = new com.example.miniconsole.bedwars.bot.BotChat(this);
    }

    /**
     * Бюджет поиска пути: не больше 4 расчётов маршрута за тик на весь матч, чтобы боты не грузили сервер.
     * Бот, которому не хватило, просто попробует на следующем тике.
     */
    public boolean allowPath() {
        if (pathBudget >= 4) {
            stats.pathsDenied++;
            return false;
        }
        pathBudget++;
        stats.paths++;
        return true;
    }

    // =========================================================== запуск

    /** Ставит NPC, голограммы, команды на табло; убирает кровати пустых команд. */
    void setup() {
        for (Vec3 v : map.diamondGens) mapGens.add(new MapGenerator(ArenaWorld.world(map, v), false));
        for (Vec3 v : map.emeraldGens) mapGens.add(new MapGenerator(ArenaWorld.world(map, v), true));
        ServerScoreboard sb = server.getScoreboard();
        for (MatchTeam t : teams.values()) {
            if (t.members.isEmpty()) {
                t.bedAlive = false;
                t.eliminated = true;
                removeBedBlocks(t);
                continue;
            }
            placeTeamChest(t);
            spawnShopkeeper(t.itemShop, t, "§e§lМАГАЗИН", "item", VillagerProfession.ARMORER);
            spawnShopkeeper(t.upgradeShop, t, "§b§lУЛУЧШЕНИЯ", "upgrade", VillagerProfession.LIBRARIAN);
            holograms.add(new Hologram(level, t.generator.add(0, 1.6, 0), t.color.chat + "§lГенератор"));
            PlayerTeam pt = sb.getPlayerTeam(scoreTeam(t.color));
            if (pt == null) pt = sb.addPlayerTeam(scoreTeam(t.color));
            pt.setColor(t.color.chat);
            pt.setAllowFriendlyFire(false);
            pt.setSeeFriendlyInvisibles(true);
            pt.setPlayerPrefix(Component.literal(t.color.chat + "[" + t.color.letter + "] "));
        }
    }

    /** Сундук команды рядом со спавном: враги не могут открыть его, пока команда в игре. */
    private void placeTeamChest(MatchTeam t) {
        double yaw = Math.toRadians(t.yaw);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // взгляд со спавна
        double sx = -fz, sz = fx;                          // вбок
        BlockPos pos = BlockPos.containing(t.spawn.x + sx * 2 - fx, t.spawn.y, t.spawn.z + sz * 2 - fz);
        if (!level.getBlockState(pos).isAir() || level.getBlockState(pos.below()).isAir()) return;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState()
                .setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.fromYRot(t.yaw).getOpposite()), Block.UPDATE_ALL);
        t.chestPos = pos;
        holograms.add(new Hologram(level, Vec3.atCenterOf(pos).add(0, 0.9, 0), t.color.chat + "Сундук команды"));
    }

    public MatchTeam chestOwner(BlockPos pos) {
        for (MatchTeam t : teams.values()) if (pos.equals(t.chestPos)) return t;
        return null;
    }

    public static String scoreTeam(TeamColor c) {
        return "bw_" + c.id;
    }

    private void spawnShopkeeper(Vec3 pos, MatchTeam t, String name, String kind, VillagerProfession prof) {
        Villager v = new Villager(EntityType.VILLAGER, level);
        v.moveTo(pos.x, pos.y, pos.z, yawToward(pos, t.spawn), 0);
        v.setYHeadRot(v.getYRot());
        v.setYBodyRot(v.getYRot());
        v.setNoAi(true);
        v.setInvulnerable(true);
        v.setSilent(true);
        v.setPersistenceRequired();
        v.setCustomName(Component.literal(name));
        v.setCustomNameVisible(true);
        v.setVillagerData(new VillagerData(VillagerType.PLAINS, prof, 2));
        v.addTag("bw_shop_" + kind);
        level.addFreshEntity(v);
    }

    private static float yawToward(Vec3 from, Vec3 to) {
        return (float) (Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90.0);
    }

    /** Переносит живого игрока на арену. Снимок вещей уже сделан менеджером. */
    void bringIn(ServerPlayer p, Participant part) {
        MatchTeam t = teams.get(part.team);
        p.setGameMode(GameType.SURVIVAL);
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20f);
        p.setExperienceLevels(0);
        p.setExperiencePoints(0);
        p.teleportTo(level, t.spawn.x, t.spawn.y, t.spawn.z, t.yaw, 0);
        Kit.equipFresh(p, part, t);
        server.getScoreboard().addPlayerToTeam(p.getScoreboardName(), server.getScoreboard().getPlayerTeam(scoreTeam(t.color)));
        bossBar.addPlayer(p);
        part.protectionTicks = Balance.RESPAWN_PROTECTION_TICKS;
    }

    void spawnBot(Participant part) {
        MatchTeam t = teams.get(part.team);
        BotEntity bot = BotEntity.create(level, this, part, t.spawn, t.yaw);
        if (bot == null) return;
        part.entityId = bot.getUUID();
        botEntities.put(bot.getUUID(), part.id);
        PlayerTeam pt = server.getScoreboard().getPlayerTeam(scoreTeam(t.color));
        if (pt != null) server.getScoreboard().addPlayerToTeam(bot.getScoreboardName(), pt);
        part.protectionTicks = Balance.RESPAWN_PROTECTION_TICKS;
    }

    // =========================================================== поиск

    public Phase phase() {
        return phase;
    }

    public int second() {
        return ticks / 20;
    }

    public int ticks() {
        return ticks;
    }

    public Participant participant(Entity e) {
        if (e == null) return null;
        if (e instanceof ServerPlayer p) return participants.get(p.getUUID());
        UUID owner = botEntities.get(e.getUUID());
        return owner == null ? null : participants.get(owner);
    }

    public ServerPlayer player(Participant p) {
        return p == null || p.bot ? null : server.getPlayerList().getPlayer(p.id);
    }

    public BotEntity botEntity(Participant p) {
        if (p == null || !p.bot || p.entityId == null) return null;
        Entity e = level.getEntity(p.entityId);
        return e instanceof BotEntity b && b.isAlive() ? b : null;
    }

    /** Сущность участника в мире (игрок или бот), если он сейчас в игре. */
    public LivingEntity body(Participant p) {
        if (p == null || !p.alive()) return null;
        if (p.bot) return botEntity(p);
        ServerPlayer sp = player(p);
        return sp != null && sp.level() == level && !sp.isSpectator() ? sp : null;
    }

    public MatchTeam team(Participant p) {
        return p == null ? null : teams.get(p.team);
    }

    public Collection<MatchTeam> activeTeams() {
        List<MatchTeam> out = new ArrayList<>();
        for (MatchTeam t : teams.values()) if (!t.members.isEmpty()) out.add(t);
        return out;
    }

    public List<ServerPlayer> onlinePlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Participant p : participants.values()) {
            ServerPlayer sp = player(p);
            if (sp != null && sp.level() == level) out.add(sp);
        }
        return out;
    }

    public void broadcast(String s) {
        for (ServerPlayer p : onlinePlayers()) Msg.chat(p, s);
    }

    public void titleAll(String title, String sub, int in, int stay, int out) {
        for (ServerPlayer p : onlinePlayers()) Msg.title(p, title, sub, in, stay, out);
    }

    public void soundAll(net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        for (ServerPlayer p : onlinePlayers()) Msg.sound(p, s, vol, pitch);
    }

    public void later(int delayTicks, Runnable r) {
        scheduledTicks.add(new long[]{ticks + delayTicks, scheduledTasks.size()});
        scheduledTasks.add(r);
    }

    public static long key(BlockPos p) {
        return p.asLong();
    }

    public boolean isPlaced(BlockPos p) {
        return placed.contains(p.asLong());
    }

    // =========================================================== правила блоков

    /** Можно ли поставить блок здесь (защищённые зоны, границы). Возвращает текст причины или null. */
    public String placeDenied(BlockPos pos) {
        Vec3 c = Vec3.atCenterOf(pos);
        if (Math.abs(pos.getX()) > Balance.BUILD_RADIUS || Math.abs(pos.getZ()) > Balance.BUILD_RADIUS)
            return "Дальше строить нельзя";
        if (pos.getY() > surfaceY + Balance.BUILD_HEIGHT_ABOVE) return "Слишком высоко";
        if (pos.getY() < surfaceY - Balance.BUILD_DEPTH_BELOW) return "Слишком низко";
        for (MatchTeam t : teams.values()) {
            if (horiz(c, t.spawn) < Balance.SPAWN_PROTECT && Math.abs(c.y - t.spawn.y) < 4) return "Рядом с точкой возрождения";
            if (horiz(c, t.generator) < Balance.GENERATOR_PROTECT && Math.abs(c.y - t.generator.y) < 3) return "Рядом с генератором";
            if (horiz(c, t.itemShop) < Balance.SHOP_PROTECT || horiz(c, t.upgradeShop) < Balance.SHOP_PROTECT) return "Рядом с магазином";
        }
        for (MapGenerator g : mapGens) {
            if (horiz(c, g.pos) < Balance.GENERATOR_PROTECT && Math.abs(c.y - g.pos.y) < 3) return "Рядом с генератором";
        }
        return null;
    }

    private static double horiz(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public MatchTeam bedOwner(BlockPos pos) {
        for (MatchTeam t : teams.values()) if (t.bedAlive && t.isBed(pos)) return t;
        return null;
    }

    /** Ломает кровать команды {@code t}. {@code breaker} может быть null (кровати исчезают по таймеру). */
    public void destroyBed(MatchTeam t, Participant breaker) {
        if (!t.bedAlive) return;
        removeBedBlocks(t);
        t.bedAlive = false;
        Vec3 c = t.bedCenter();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.2f, 1.0f);
        stats.beds++;
        if (breaker != null) {
            breaker.beds++;
            chat.say(breaker, com.example.miniconsole.bedwars.core.ChatPhrases.Topic.WE_BROKE_BED, 0.45, false);
            broadcast("§lКРОВАТЬ " + t.color.colored() + "§f§l УНИЧТОЖЕНА§r §7— " + breaker.display());
        }
        for (Participant m : t.members) {
            ServerPlayer sp = player(m);
            if (sp == null) continue;
            Msg.title(sp, "§c§lКРОВАТЬ УНИЧТОЖЕНА", "§7Больше вы не возродитесь", 5, 50, 15);
            Msg.sound(sp, SoundEvents.WITHER_DEATH, 0.8f, 1.2f);
        }
        for (Participant m2 : t.members) {
            if (m2.bot) {
                chat.say(m2, com.example.miniconsole.bedwars.core.ChatPhrases.Topic.OUR_BED_LOST, 0.5, true);
                break;
            }
        }
        checkTeams();
    }

    private void removeBedBlocks(MatchTeam t) {
        int flags = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
        level.setBlock(t.bedHead, Blocks.AIR.defaultBlockState(), flags);
        level.setBlock(t.bedFoot, Blocks.AIR.defaultBlockState(), flags);
    }

    // =========================================================== бой и смерть

    public void tagCombat(Participant victim, Participant attacker) {
        if (victim == null || attacker == null || victim == attacker) return;
        combatTags.put(victim.id, new long[]{attacker.id.getMostSignificantBits(), attacker.id.getLeastSignificantBits(), ticks});
    }

    private Participant lastAttacker(Participant victim) {
        long[] tag = combatTags.get(victim.id);
        if (tag == null || ticks - tag[2] > Balance.COMBAT_TAG_TICKS) return null;
        return participants.get(new UUID(tag[0], tag[1]));
    }

    /**
     * Смерть участника: убийства, ресурсы убийце, возрождение или выбывание.
     * {@code killer} — кто нанёс смертельный удар (или null — тогда берём последнего ударившего).
     */
    public void kill(Participant victim, Participant killer, boolean voidDeath) {
        if (victim == null || !victim.alive()) return;
        if (killer == null || killer == victim) killer = lastAttacker(victim);
        combatTags.remove(victim.id);
        MatchTeam vt = teams.get(victim.team);
        boolean fin = !vt.bedAlive;

        // ресурсы жертвы -> убийце
        Map<Currency, Integer> loot = takeResources(victim);
        if (killer != null && killer.alive()) giveResources(killer, loot);

        victim.deaths++;
        LivingEntity killerBody = killer == null ? null : body(killer);
        if (killer != null) {
            if (fin) killer.finals++;
            else killer.kills++;
            stats.kills++;
            if (fin) stats.finals++;
            // первая кровь
            if (!firstBlood) {
                firstBlood = true;
                broadcast("§c§lПЕРВАЯ КРОВЬ! §r" + killer.display() + " §7+2 золота");
                giveResources(killer, Map.of(Currency.GOLD, 2));
            }
            // награда за голову: сорвал серию
            if (victim.streak >= 3) {
                broadcast(killer.display() + " §6сорвал награду за §r" + victim.display() + " §6(+6 золота)");
                giveResources(killer, Map.of(Currency.GOLD, 6));
            }
            killer.streak++;
            if (killer.streak == 3 || killer.streak == 5 || killer.streak == 8) {
                broadcast("§6§l" + killer.streak + " УБИЙСТВ ПОДРЯД! §r" + killer.display() + " §7— за голову назначена награда");
                if (killerBody != null) killerBody.addEffect(new MobEffectInstance(MobEffects.GLOWING, 400, 0, false, false));
            }
            chat.say(killer, fin ? com.example.miniconsole.bedwars.core.ChatPhrases.Topic.FINAL_KILL
                    : com.example.miniconsole.bedwars.core.ChatPhrases.Topic.KILL, fin ? 0.35 : 0.12, false);
        }
        victim.streak = 0;
        chat.say(victim, voidDeath ? com.example.miniconsole.bedwars.core.ChatPhrases.Topic.DIED_VOID
                : com.example.miniconsole.bedwars.core.ChatPhrases.Topic.DIED, 0.18, false);
        String how = killer != null
                ? (voidDeath ? " §7сброшен в пустоту " : " §7убит ") + killer.display()
                : (voidDeath ? " §7упал в пустоту" : " §7погиб");
        broadcast(victim.display() + how + (fin ? " §b§lФИНАЛ!" : ""));
        ServerPlayer killerPlayer = player(killer);
        if (killerPlayer != null) Msg.sound(killerPlayer, SoundEvents.EXPERIENCE_ORB_PICKUP, 1f, fin ? 0.6f : 1.4f);

        // кирка и топор теряют уровень, мечи пропадают
        if (victim.pickTier > 1) victim.pickTier--;
        if (victim.axeTier > 1) victim.axeTier--;

        if (fin) victim.eliminated = true;
        else victim.respawnTicks = Balance.RESPAWN_SECONDS * 20;

        if (victim.bot) {
            BotEntity b = botEntity(victim);
            if (b != null) {
                botEntities.remove(b.getUUID());
                b.discard();
            }
            victim.entityId = null;
            if (victim.botState != null) {
                victim.botState.swordTier = 0;
                victim.botState.pickTier = victim.pickTier;
                victim.botState.axeTier = victim.axeTier;
                victim.botState.wool = victim.botState.endStone = victim.botState.planks = 0;
                victim.botState.glass = victim.botState.obsidian = victim.botState.tnt = victim.botState.fireballs = 0;
                victim.botState.gapples = victim.botState.pearls = victim.botState.arrows = 0;
                victim.botState.bowTier = 0;
                victim.botState.potionsSpeed = 0;
            }
        } else {
            ServerPlayer sp = player(victim);
            if (sp != null) {
                sp.getInventory().clearContent();
                sp.removeAllEffects();
                sp.setHealth(sp.getMaxHealth());
                sp.clearFire();
                sp.fallDistance = 0;
                sp.setGameMode(GameType.SPECTATOR);
                sp.teleportTo(level, center.x, surfaceY + 18, center.z, sp.getYRot(), 45);
                // килл-кам: смотрим глазами убийцы до возрождения
                if (killerBody != null && killerBody.isAlive()) {
                    sp.setCamera(killerBody);
                    Msg.chat(sp, "§7Вас убил " + killer.display() + " §c❤ " + String.format(java.util.Locale.ROOT, "%.1f", killerBody.getHealth() / 2f));
                }
                if (fin) Msg.title(sp, "§c§lВЫ ВЫБЫЛИ", "§7Можно смотреть матч или /bw leave", 5, 60, 15);
                else Msg.title(sp, "§c§lВЫ ПОГИБЛИ", "§eВозрождение через " + Balance.RESPAWN_SECONDS + " с", 0, 30, 5);
            }
        }
        checkTeams();
    }

    private Map<Currency, Integer> takeResources(Participant p) {
        Map<Currency, Integer> loot = new EnumMap<>(Currency.class);
        if (p.bot) {
            for (Currency c : Currency.values()) {
                loot.put(c, p.botState.money(c));
                p.botState.wallet.put(c, 0);
            }
        } else {
            ServerPlayer sp = player(p);
            if (sp != null) for (Currency c : Currency.values()) loot.put(c, Kit.count(sp, Kit.currencyItem(c)));
        }
        return loot;
    }

    private void giveResources(Participant p, Map<Currency, Integer> loot) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Currency, Integer> e : loot.entrySet()) {
            int n = e.getValue();
            if (n <= 0) continue;
            if (p.bot) p.botState.wallet.merge(e.getKey(), n, Integer::sum);
            else {
                ServerPlayer sp = player(p);
                if (sp != null) Kit.give(sp, new ItemStack(Kit.currencyItem(e.getKey()), n));
            }
            sb.append(" ").append(e.getKey().price(n));
        }
        ServerPlayer sp = player(p);
        if (sp != null && sb.length() > 0) Msg.bar(sp, "§aТрофеи:" + sb);
    }

    private void respawn(Participant p) {
        p.respawnTicks = -1;
        MatchTeam t = teams.get(p.team);
        if (p.bot) {
            spawnBot(p);
            return;
        }
        ServerPlayer sp = player(p);
        if (sp == null) return;
        sp.setCamera(sp);
        sp.teleportTo(level, t.spawn.x, t.spawn.y, t.spawn.z, t.yaw, 0);
        sp.setGameMode(GameType.SURVIVAL);
        sp.setHealth(sp.getMaxHealth());
        sp.getFoodData().setFoodLevel(20);
        Kit.equipFresh(sp, p, t);
        applyTeamEffects(sp, t);
        p.protectionTicks = Balance.RESPAWN_PROTECTION_TICKS;
        Msg.title(sp, "§a§lВОЗРОЖДЕНИЕ", "", 0, 20, 10);
    }

    // =========================================================== выбывание и победа

    public void checkTeams() {
        if (phase != Phase.RUNNING) return;
        for (MatchTeam t : activeTeams()) {
            if (!t.eliminated && !t.hasHope()) {
                t.eliminated = true;
                broadcast("§lКОМАНДА " + t.color.colored() + "§f§l ВЫБЫЛА!");
                soundAll(SoundEvents.WITHER_SPAWN, 0.4f, 1.6f);
            }
        }
        List<MatchTeam> left = new ArrayList<>();
        for (MatchTeam t : activeTeams()) if (!t.eliminated) left.add(t);
        if (left.size() <= 1) end(left.isEmpty() ? null : left.get(0).color);
    }

    public void end(TeamColor win) {
        if (phase != Phase.RUNNING) return;
        phase = Phase.ENDING;
        winner = win;
        com.mojang.logging.LogUtils.getLogger().info("BedWars match ended at {}s, winner {}", second(), win == null ? "none" : win.id);
        endTicks = 0;
        for (Entity d : dragons) d.discard();
        dragons.clear();
        StatsStore stats = StatsStore.get(server);
        for (Participant p : participants.values()) {
            if (p.bot) continue;
            StatsStore.Stats s = stats.of(p.id, p.name);
            s.games++;
            if (p.team == win) s.wins++;
            s.kills += p.kills;
            s.finals += p.finals;
            s.beds += p.beds;
            s.deaths += p.deaths;
        }
        for (ServerPlayer sp : onlinePlayers()) {
            Participant p = participants.get(sp.getUUID());
            boolean won = p != null && p.team == win;
            if (win == null) Msg.title(sp, "§e§lНИЧЬЯ", "§7Время вышло", 10, 80, 20);
            else if (won) Msg.title(sp, "§6§lПОБЕДА!", "§7Команда " + win.colored() + " §7выиграла", 10, 80, 20);
            else Msg.title(sp, "§c§lИГРА ОКОНЧЕНА", "§7Победили " + win.colored(), 10, 80, 20);
            Msg.sound(sp, won ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.VILLAGER_NO, 1f, 1f);
        }
        for (Participant p : participants.values()) {
            if (p.bot) chat.say(p, p.team == win ? com.example.miniconsole.bedwars.core.ChatPhrases.Topic.WIN
                    : com.example.miniconsole.bedwars.core.ChatPhrases.Topic.LOSE, 0.45, true);
        }
        // итоги в чат: лучшие по финалам и убийствам
        List<Participant> all = new ArrayList<>(participants.values());
        all.sort((a, b) -> (b.finals * 3 + b.kills + b.beds * 2) - (a.finals * 3 + a.kills + a.beds * 2));
        broadcast("§6§l══════ ИТОГИ ══════");
        for (int i = 0; i < Math.min(3, all.size()); i++) {
            Participant p = all.get(i);
            broadcast("§e" + (i + 1) + ". " + p.display() + " §7— финалы §f" + p.finals + "§7, убийства §f" + p.kills + "§7, кровати §f" + p.beds);
        }
    }

    private void launchFireworks() {
        if (winner == null) return;
        MatchTeam t = teams.get(winner);
        if (t == null) return;
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(
                FireworkExplosion.Shape.LARGE_BALL, IntList.of(winner.leatherColor), IntList.of(0xFFFFFF), true, true))));
        for (Participant p : t.members) {
            LivingEntity body = p.bot ? botEntity(p) : player(p);
            Vec3 at = body != null && body.level() == level ? body.position() : t.spawn;
            level.addFreshEntity(new FireworkRocketEntity(level, at.x + rng.nextGaussian() * 2, at.y + 1, at.z + rng.nextGaussian() * 2, rocket.copy()));
        }
    }

    // =========================================================== тик

    public void tick() {
        ticks++;
        pathBudget = 0;
        runScheduled();
        chat.tick();
        if (phase == Phase.ENDING) {
            endTicks++;
            if (endTicks % 15 == 0 && endTicks < 160) launchFireworks();
            if (endTicks >= 200) phase = Phase.DONE;
            return;
        }
        if (phase != Phase.RUNNING) return;

        // возрождение и защита
        for (Participant p : participants.values()) {
            if (p.protectionTicks > 0) p.protectionTicks--;
            if (p.respawnTicks > 0) {
                p.respawnTicks--;
                ServerPlayer sp = player(p);
                if (sp != null && p.respawnTicks % 20 == 0 && p.respawnTicks > 0)
                    Msg.title(sp, "§c§lВЫ ПОГИБЛИ", "§eВозрождение через " + (p.respawnTicks / 20) + " с", 0, 25, 0);
                if (p.respawnTicks == 0 && !p.offline) respawn(p);
            }
        }

        // пустота
        double voidY = surfaceY - Balance.VOID_DEPTH;
        for (Participant p : participants.values()) {
            LivingEntity body = body(p);
            if (body != null && body.getY() < voidY) kill(p, null, true);
        }

        tickGenerators();
        for (MapGenerator g : mapGens) g.tick();
        if (ticks % 10 == 0) tickTraps();
        if (ticks % 20 == 0) tickTeamBuffs();
        if (ticks % 10 == 0) tickInvisibility();
        if (ticks % 20 == 0) tickMilestones();
        events.tick();
        if (ticks % 20 == 0) updateUi();
        if (ticks % 20 == 0) tickTrackers();
    }

    /** Компас-трекер: указывает на ближайшего живого врага, в руке показывает имя и дистанцию. */
    private void tickTrackers() {
        for (Participant p : participants.values()) {
            ServerPlayer sp = player(p);
            if (sp == null || !p.alive()) continue;
            LivingEntity target = null;
            double best = Double.MAX_VALUE;
            Participant who = null;
            for (Participant o : participants.values()) {
                if (o.team == p.team) continue;
                LivingEntity b = body(o);
                if (b == null) continue;
                double d = b.distanceTo(sp);
                if (d < best) {
                    best = d;
                    target = b;
                    who = o;
                }
            }
            if (target == null) continue;
            net.minecraft.world.item.component.LodestoneTracker tracker = new net.minecraft.world.item.component.LodestoneTracker(
                    java.util.Optional.of(net.minecraft.core.GlobalPos.of(level.dimension(), target.blockPosition())), false);
            boolean any = false;
            var inv = sp.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (Kit.isTracker(st)) {
                    st.set(DataComponents.LODESTONE_TRACKER, tracker);
                    any = true;
                }
            }
            if (any && Kit.isTracker(sp.getMainHandItem())) {
                Msg.bar(sp, "§fЦель: " + who.display() + " §e" + (int) best + " м");
            }
        }
    }

    /** Раздел ресурсов генератора базы: подобрал один — такую же порцию получают тиммейты рядом. */
    public void shareGenerator(Participant picker, Item item, int count) {
        if (count <= 0) return;
        MatchTeam t = teams.get(picker.team);
        for (Participant mate : t.members) {
            if (mate == picker || !mate.alive()) continue;
            LivingEntity b = body(mate);
            if (b == null || b.position().distanceTo(t.generator) > 2.6) continue;
            if (mate.bot) {
                Currency c = item == Items.IRON_INGOT ? Currency.IRON : item == Items.GOLD_INGOT ? Currency.GOLD : Currency.EMERALD;
                mate.botState.wallet.merge(c, count, Integer::sum);
            } else if (b instanceof ServerPlayer msp) {
                Kit.give(msp, new ItemStack(item, count));
            }
        }
    }

    private void runScheduled() {
        if (scheduledTicks.isEmpty()) return;
        List<Runnable> due = new ArrayList<>();
        Iterator<long[]> it = scheduledTicks.iterator();
        while (it.hasNext()) {
            long[] s = it.next();
            if (s[0] <= ticks) {
                due.add(scheduledTasks.get((int) s[1]));
                it.remove();
            }
        }
        if (scheduledTicks.isEmpty()) scheduledTasks.clear();
        for (Runnable r : due) r.run();
    }

    private void tickGenerators() {
        for (MatchTeam t : activeTeams()) {
            if (t.eliminated) continue;
            double mult = Balance.forgeMultiplier(t.level(Upgrade.FORGE));
            if (++t.ironTimer >= Balance.scaled(Balance.IRON_INTERVAL, mult)) {
                t.ironTimer = 0;
                spawnResource(t.generator, Items.IRON_INGOT, Balance.IRON_CAP, genTag(t));
            }
            double goldMult = mult * events.goldMultiplier();
            if (++t.goldTimer >= Balance.scaled(Balance.GOLD_INTERVAL, goldMult)) {
                t.goldTimer = 0;
                spawnResource(t.generator, Items.GOLD_INGOT, Balance.GOLD_CAP, genTag(t));
            }
            if (t.level(Upgrade.FORGE) >= 3 && ++t.emeraldTimer >= Balance.FORGE_EMERALD_INTERVAL) {
                t.emeraldTimer = 0;
                spawnResource(t.generator, Items.EMERALD, Balance.FORGE_EMERALD_CAP, genTag(t));
            }
        }
    }

    public static String genTag(MatchTeam t) {
        return "bw_gen_" + t.color.id;
    }

    public void spawnResource(Vec3 at, Item item, int cap) {
        spawnResource(at, item, cap, null);
    }

    /** Кладёт ресурс на генератор, если там ещё не лежит максимум. {@code tag} — метка генератора базы (для раздела). */
    public void spawnResource(Vec3 at, Item item, int cap, String tag) {
        AABB box = new AABB(at.x - 1.5, at.y - 1, at.z - 1.5, at.x + 1.5, at.y + 2, at.z + 1.5);
        int have = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (e.getItem().is(item)) have += e.getItem().getCount();
        }
        if (have >= cap) return;
        ItemEntity e = new ItemEntity(level, at.x, at.y + 0.1, at.z, new ItemStack(item));
        e.setDeltaMovement(Vec3.ZERO);
        e.setPickUpDelay(0);
        e.setUnlimitedLifetime();
        if (tag != null) e.addTag(tag);
        level.addFreshEntity(e);
    }

    private void tickTraps() {
        for (MatchTeam t : activeTeams()) {
            if (t.trapCooldown > 0) t.trapCooldown -= 10;
            if (!t.bedAlive || t.level(Upgrade.TRAP) <= 0 || t.trapCooldown > 0) continue;
            Vec3 bed = t.bedCenter();
            for (Participant p : participants.values()) {
                if (p.team == t.color || !p.alive()) continue;
                LivingEntity body = body(p);
                if (body == null || body.position().distanceTo(bed) > Balance.TRAP_RADIUS) continue;
                // сработала
                body.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, Balance.TRAP_EFFECT_TICKS, 0));
                body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Balance.TRAP_EFFECT_TICKS, 1));
                body.addEffect(new MobEffectInstance(MobEffects.GLOWING, Balance.TRAP_EFFECT_TICKS, 0));
                t.upgrades.merge(Upgrade.TRAP, -1, Integer::sum);
                t.trapCooldown = 200;
                ServerPlayer intruder = player(p);
                if (intruder != null) Msg.title(intruder, "§c§lЛОВУШКА!", "§7Вы попались", 0, 30, 10);
                for (Participant m : t.members) {
                    ServerPlayer sp = player(m);
                    if (sp != null) {
                        Msg.title(sp, "§c§lТРЕВОГА!", p.display() + " §7у вашей кровати", 0, 40, 10);
                        Msg.sound(sp, SoundEvents.NOTE_BLOCK_PLING, 1f, 0.6f);
                    }
                    BotEntity b = botEntity(m);
                    if (b != null) b.brain().alarm(body);
                }
                for (Participant m2 : t.members) {
                    if (m2.bot && m2.alive()) {
                        chat.say(m2, com.example.miniconsole.bedwars.core.ChatPhrases.Topic.NEED_HELP, 0.5, true);
                        break;
                    }
                }
                break;
            }
        }
    }

    private void tickTeamBuffs() {
        for (MatchTeam t : activeTeams()) {
            for (Participant p : t.members) {
                LivingEntity body = body(p);
                if (body == null) continue;
                if (!p.bot && body instanceof ServerPlayer sp) {
                    sp.getFoodData().setFoodLevel(20);
                    applyTeamEffects(sp, t);
                }
                if (t.level(Upgrade.HEAL_POOL) > 0 && body.position().distanceTo(t.spawn) < Balance.BASE_RADIUS) {
                    body.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
                }
                if (p.bot && t.level(Upgrade.HASTE) > 0) {
                    body.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, t.level(Upgrade.HASTE) - 1, true, false));
                }
            }
        }
    }

    private void applyTeamEffects(ServerPlayer sp, MatchTeam t) {
        if (t.level(Upgrade.HASTE) > 0) {
            sp.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, t.level(Upgrade.HASTE) - 1, true, false));
        }
    }

    /**
     * Невидимость прячет броню (как на серверах): другим игрокам отправляем пустые слоты брони,
     * а когда эффект кончился — настоящие.
     */
    private void tickInvisibility() {
        List<ServerPlayer> viewers = onlinePlayers();
        for (Participant p : participants.values()) {
            LivingEntity body = body(p);
            boolean invis = body != null && body.hasEffect(MobEffects.INVISIBILITY);
            if (body == null) {
                hiddenArmor.remove(p.id);
                continue;
            }
            if (!invis && !hiddenArmor.remove(p.id)) continue;
            if (invis) hiddenArmor.add(p.id);
            List<Pair<EquipmentSlot, ItemStack>> eq = new ArrayList<>();
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                eq.add(Pair.of(s, invis ? ItemStack.EMPTY : body.getItemBySlot(s).copy()));
            }
            ClientboundSetEquipmentPacket pkt = new ClientboundSetEquipmentPacket(body.getId(), eq);
            for (ServerPlayer v : viewers) {
                if (v != body) v.connection.send(pkt);
            }
        }
    }

    private void tickMilestones() {
        int s = second();
        for (Balance.Milestone m : Balance.Milestone.values()) {
            if (m.second != s || lastMilestoneSecond == s) continue;
            lastMilestoneSecond = s;
            switch (m) {
                case DIAMOND_II, DIAMOND_III -> {
                    broadcast("§bАлмазные генераторы теперь §f" + Upgrade.roman(Balance.diamondLevel(s) + 1));
                    soundAll(SoundEvents.PLAYER_LEVELUP, 0.6f, 1.4f);
                }
                case EMERALD_II, EMERALD_III -> {
                    broadcast("§2Изумрудные генераторы теперь §f" + Upgrade.roman(Balance.emeraldLevel(s) + 1));
                    soundAll(SoundEvents.PLAYER_LEVELUP, 0.6f, 1.2f);
                }
                case BEDS_GONE -> {
                    titleAll("§c§lКРОВАТИ ИСЧЕЗЛИ", "§7Теперь любая смерть — финальная", 10, 60, 20);
                    for (MatchTeam t : activeTeams()) {
                        if (t.bedAlive) {
                            removeBedBlocks(t);
                            t.bedAlive = false;
                        }
                    }
                    soundAll(SoundEvents.ENDER_DRAGON_GROWL, 0.8f, 0.8f);
                    checkTeams();
                }
                case DRAGON_RUSH -> startDragonRush();
                case GAME_END -> end(null);
            }
        }
    }

    private void startDragonRush() {
        titleAll("§5§lDRAGON RUSH", "§dДраконы разрушают острова!", 10, 70, 20);
        soundAll(SoundEvents.ENDER_DRAGON_GROWL, 1f, 1f);
        int count = Math.max(2, (int) activeTeams().stream().filter(t -> !t.eliminated).count());
        for (int i = 0; i < count; i++) {
            EnderDragon d = EntityType.ENDER_DRAGON.create(level);
            if (d == null) continue;
            double a = i * Math.PI * 2 / count;
            d.moveTo(Math.cos(a) * 40, surfaceY + 30, Math.sin(a) * 40, rng.nextFloat() * 360, 0);
            d.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
            level.addFreshEntity(d);
            dragons.add(d);
        }
    }

    // =========================================================== табло

    private void updateUi() {
        int s = second();
        Balance.Milestone next = Balance.Milestone.next(s);
        String nextLine = next == null ? "§7Финал!" : "§f" + next.title + " §a" + Balance.clock(next.second - s);
        GameEvents.Active ev = events.active();
        if (ev != null) {
            bossBar.setName(Component.literal(ev.title() + " §f" + Balance.clock(ev.secondsLeft())));
            bossBar.setColor(BossEvent.BossBarColor.YELLOW);
            bossBar.setProgress(Math.max(0f, Math.min(1f, ev.secondsLeft() / (float) ev.total())));
        } else {
            bossBar.setName(Component.literal(next == null ? "§dBedWars §7— " + map.name : "§d" + next.title + " §fчерез §a" + Balance.clock(next.second - s)));
            bossBar.setColor(BossEvent.BossBarColor.PINK);
            bossBar.setProgress(next == null ? 1f : Math.max(0f, Math.min(1f, 1f - (next.second - s) / 360f)));
        }
        for (ServerPlayer sp : onlinePlayers()) {
            Participant me = participants.get(sp.getUUID());
            List<String> lines = new ArrayList<>();
            lines.add("§7" + Balance.clock(s) + "  §8" + map.name);
            lines.add("§1");
            lines.add(nextLine);
            lines.add("§2");
            for (MatchTeam t : teams.values()) {
                String state;
                if (t.members.isEmpty() || t.eliminated) state = "§c✘";
                else if (t.bedAlive) state = "§a✔";
                else state = "§e" + aliveNow(t);
                String you = me != null && me.team == t.color ? " §7(вы)" : "";
                lines.add(t.color.chat + t.color.letter + " §f" + t.color.title + " " + state + you);
            }
            lines.add("§3");
            if (me != null) {
                lines.add("§fУбийства: §a" + me.kills);
                lines.add("§fФиналы: §a" + me.finals);
                lines.add("§fКровати: §a" + me.beds);
            }
            lines.add("§4");
            lines.add("§dminiconsole");
            sidebar.show(sp, lines);
        }
    }

    private int aliveNow(MatchTeam t) {
        int n = 0;
        for (Participant p : t.members) if (!p.eliminated && !p.offline) n++;
        return n;
    }

    // =========================================================== выход и уборка

    /** Игрок сам вышел (/bw leave или выход с сервера). */
    public void leave(Participant p, boolean disconnected) {
        if (p.bot) return;
        ServerPlayer sp = player(p);
        if (disconnected) {
            p.offline = true;
            if (!teams.get(p.team).bedAlive) p.eliminated = true;
        } else {
            p.eliminated = true;
        }
        if (sp != null) {
            sidebar.hide(sp);
            bossBar.removePlayer(sp);
            PlayerTeam pt = server.getScoreboard().getPlayersTeam(sp.getScoreboardName());
            if (pt != null && pt.getName().startsWith("bw_")) server.getScoreboard().removePlayerFromTeam(sp.getScoreboardName(), pt);
        }
        broadcast(p.display() + " §7покинул игру");
        checkTeams();
    }

    /** Игрок вернулся на сервер во время матча. */
    public void rejoin(ServerPlayer sp, Participant p) {
        p.offline = false;
        bossBar.addPlayer(sp);
        if (p.eliminated) {
            sp.setGameMode(GameType.SPECTATOR);
            sp.teleportTo(level, center.x, surfaceY + 18, center.z, 0, 45);
            return;
        }
        p.respawnTicks = Balance.RESPAWN_SECONDS * 20;
        sp.getInventory().clearContent();
        sp.setGameMode(GameType.SPECTATOR);
        sp.teleportTo(level, center.x, surfaceY + 18, center.z, 0, 45);
        PlayerTeam pt = server.getScoreboard().getPlayerTeam(scoreTeam(p.team));
        if (pt != null) server.getScoreboard().addPlayerToTeam(sp.getScoreboardName(), pt);
    }

    /** Полная уборка: ботов и NPC, табло, команды. Игроков возвращает менеджер. */
    void dispose() {
        for (Hologram h : holograms) h.remove();
        holograms.clear();
        for (Entity d : dragons) d.discard();
        dragons.clear();
        for (Participant p : participants.values()) {
            BotEntity b = botEntity(p);
            if (b != null) b.discard();
            ServerPlayer sp = player(p);
            if (sp != null) {
                sidebar.hide(sp);
                bossBar.removePlayer(sp);
            }
        }
        bossBar.removeAllPlayers();
        ServerScoreboard sb = server.getScoreboard();
        for (TeamColor c : TeamColor.values()) {
            PlayerTeam pt = sb.getPlayerTeam(scoreTeam(c));
            if (pt != null) sb.removePlayerTeam(pt);
        }
    }

    /** Для команды /bw: короткая сводка. */
    public String summary() {
        StringBuilder sb = new StringBuilder("§d" + map.name + " §7" + Balance.clock(second()) + "§r");
        for (MatchTeam t : activeTeams()) {
            sb.append("  ").append(t.color.chat).append(t.color.letter).append(t.bedAlive ? "§a✔" : t.eliminated ? "§c✘" : "§e" + aliveNow(t));
        }
        return sb.toString();
    }

    public Collection<Participant> all() {
        return participants.values();
    }
}
