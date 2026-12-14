package com.example.miniconsole.bedwars.match;

import com.example.miniconsole.bedwars.TeamColor;
import com.example.miniconsole.bedwars.core.BotDifficulty;
import com.example.miniconsole.bedwars.core.BotRole;
import com.example.miniconsole.bedwars.shop.ButtonMenu;
import com.example.miniconsole.bedwars.shop.ShopScreens;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.bedwars.world.ArenaMap;
import com.example.miniconsole.bedwars.world.ArenaWorld;
import com.example.miniconsole.bedwars.world.MapRegistry;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Лобби у телевизора и единственный активный матч сервера.
 * Игроки собираются через окно у ТВ, выбирают команды, жмут «Старт» — приставка «включается» и всех переносит на арену.
 */
public final class MatchManager {
    private static final Logger LOG = LogUtils.getLogger();
    private static MatchManager instance;

    public static MatchManager get() {
        return instance;
    }

    public static void init(MinecraftServer server) {
        instance = new MatchManager(server);
    }

    public static void shutdown() {
        if (instance != null) instance.stopAll();
        instance = null;
    }

    /** Ники ботов — как у обычных игроков. */
    private static final String[] BOT_NAMES = {
            "Pixel_Kot", "kubik228", "Zefirka", "LunaMC", "bublik_pro", "iriska_", "Marmeladka", "donut_god", "Keksik",
            "snickers_77", "Lavanda", "mint_tea", "Persik_YT", "karamelka", "vanilla_sky", "Kometa", "iskra_x", "oblachko",
            "fistashka", "businka_", "xXSlimeXx", "bedbreaker", "NoobMaster3000", "KaktusPvP", "Tapok", "Shrek_228",
            "Sosiska", "Gromik", "Tvorog", "Ryzhik"};

    private final MinecraftServer server;
    private final Map<UUID, TeamColor> lobby = new LinkedHashMap<>();   // null = любая команда
    private final Set<UUID> spectators = new HashSet<>();
    private final Random rng = new Random();
    private int teamSize = 2;
    private boolean fillBots = true;
    private BotDifficulty difficulty = BotDifficulty.NORMAL;
    private int mapIndex;
    private int countdown = -1;
    private Match match;

    private MatchManager(MinecraftServer server) {
        this.server = server;
    }

    public Match match() {
        return match;
    }

    // =========================================================== телевизор

    public void onTvUse(ServerPlayer p, BlockPos tv) {
        if (ArenaWorld.isArena(p.level())) return;
        if (match != null) {
            openRunning(p);
            return;
        }
        if (!lobby.containsKey(p.getUUID())) {
            lobby.put(p.getUUID(), null);
            for (ServerPlayer o : lobbyPlayers()) if (o != p) Msg.chat(o, "§f" + p.getGameProfile().getName() + " §7сел за приставку");
            Msg.sound(p, SoundEvents.NOTE_BLOCK_BELL, 0.7f, 1.4f);
        }
        openLobby(p);
    }

    private List<ServerPlayer> lobbyPlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : lobby.keySet()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null) out.add(sp);
        }
        return out;
    }

    private void refreshLobbyMenus() {
        for (ServerPlayer sp : lobbyPlayers()) {
            if (sp.containerMenu instanceof ButtonMenu bm) bm.rebuild();
        }
    }

    private void openLobby(ServerPlayer viewer) {
        ButtonMenu.open(viewer, "BedWars — лобби", 3, menu -> {
            ServerPlayer me = menu.viewer();
            if (me == null) return;
            List<ArenaMap> maps = MapRegistry.all();
            int slot = 1;
            for (TeamColor c : TeamColor.values()) {
                List<String> lore = new ArrayList<>();
                int n = 0;
                for (Map.Entry<UUID, TeamColor> e : lobby.entrySet()) {
                    if (e.getValue() != c) continue;
                    ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
                    lore.add("§f• " + (sp != null ? sp.getGameProfile().getName() : "?"));
                    n++;
                }
                if (fillBots && n < teamSize) lore.add("§8• боты: " + (teamSize - n));
                lore.add("");
                lore.add(lobby.get(me.getUUID()) == c ? "§aВы в этой команде" : "§eНажми, чтобы выбрать");
                menu.button(slot, ButtonMenu.icon(c.woolItem, Math.max(1, n), c.chat + "§l" + c.title, lore.toArray(new String[0])),
                        who -> {
                            if (countTeam(c) >= teamSize && lobby.get(who.getUUID()) != c) {
                                Msg.bar(who, "§cКоманда заполнена");
                                return;
                            }
                            lobby.put(who.getUUID(), c);
                            refreshLobbyMenus();
                        });
                slot += 2;
            }
            menu.button(18, ButtonMenu.icon(Items.BARRIER, 1, "§cВстать из-за приставки"), who -> {
                lobby.remove(who.getUUID());
                who.closeContainer();
                refreshLobbyMenus();
            });
            menu.button(19, ButtonMenu.icon(Items.PLAYER_HEAD, teamSize, "§fИгроков в команде: §e" + teamSize, "§7Нажми, чтобы изменить"),
                    who -> {
                        teamSize = teamSize % 4 + 1;
                        refreshLobbyMenus();
                    });
            menu.button(20, ButtonMenu.icon(fillBots ? Items.ZOMBIE_HEAD : Items.SKELETON_SKULL, 1,
                    "§fБоты: " + (fillBots ? "§aдобавлять" : "§cнет"), "§7Заполнять пустые места ботами"), who -> {
                fillBots = !fillBots;
                refreshLobbyMenus();
            });
            menu.button(21, ButtonMenu.icon(Items.REDSTONE_TORCH, difficulty.ordinal() + 1, "§fСложность ботов: §e" + difficulty.title,
                    "§7Нажми, чтобы изменить"), who -> {
                difficulty = difficulty.next();
                refreshLobbyMenus();
            });
            String mapName = maps.isEmpty() ? "§cнет карт" : maps.get(Math.floorMod(mapIndex, maps.size())).name;
            menu.button(23, ButtonMenu.icon(Items.FILLED_MAP, 1, "§fКарта: §d" + mapName, "§7Нажми, чтобы сменить"), who -> {
                mapIndex++;
                refreshLobbyMenus();
            });
            menu.button(26, ButtonMenu.icon(countdown >= 0 ? Items.CLOCK : Items.LIME_CONCRETE, 1,
                    countdown >= 0 ? "§eЗапуск..." : "§a§lСТАРТ", "§7Игроков: §f" + lobby.size()), who -> {
                String err = start();
                if (err != null) Msg.bar(who, "§c" + err);
                refreshLobbyMenus();
            });
        });
    }

    private int countTeam(TeamColor c) {
        int n = 0;
        for (TeamColor v : lobby.values()) if (v == c) n++;
        return n;
    }

    /** Окно у телевизора, когда матч уже идёт: посмотреть или выйти. */
    private void openRunning(ServerPlayer viewer) {
        ButtonMenu.open(viewer, "BedWars — идёт матч", 1, menu -> {
            menu.set(2, ButtonMenu.icon(Items.CLOCK, 1, match.summary()));
            menu.button(6, ButtonMenu.icon(Items.ENDER_EYE, 1, "§bСмотреть матч", "§7Выйти: /bw leave"), who -> {
                who.closeContainer();
                spectate(who);
            });
        });
    }

    private void spectate(ServerPlayer p) {
        if (match == null || match.participants.containsKey(p.getUUID())) return;
        SnapshotStore.get(server).capture(p);
        spectators.add(p.getUUID());
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(match.level, match.center.x, match.surfaceY + 20, match.center.z, 0, 50);
        Msg.chat(p, "§7Вы смотрите матч. Выход: §f/bw leave");
    }

    // =========================================================== запуск

    private String start() {
        if (countdown >= 0) return null;
        if (match != null) return "Матч уже идёт";
        lobby.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        if (lobby.isEmpty()) return "Нет игроков";
        List<ArenaMap> maps = MapRegistry.all();
        if (maps.isEmpty()) return "Нет карт (data/*/bedwars/maps)";
        // команды должны быть хотя бы две
        Set<TeamColor> withHumans = new HashSet<>(lobby.values());
        withHumans.remove(null);
        int autos = Collections.frequency(lobby.values(), null);
        if (!fillBots && withHumans.size() + autos < 2) return "Нужно 2 команды: включите ботов";
        countdown = 100;
        for (ServerPlayer sp : lobbyPlayers()) sp.closeContainer();
        return null;
    }

    public void tick() {
        if (countdown >= 0) tickCountdown();
        if (match == null) return;
        try {
            match.tick();
        } catch (Exception e) {
            LOG.error("BedWars match crashed, ending it safely", e);
            com.example.miniconsole.bedwars.AutoTest.errors++;
            finish();
            return;
        }
        if (match.phase() == Match.Phase.DONE) finish();
    }

    /** «Включение приставки»: титры, звуки, отсчёт. На первом тике готовим арену. */
    private void tickCountdown() {
        List<ServerPlayer> players = lobbyPlayers();
        if (players.isEmpty()) {
            countdown = -1;
            return;
        }
        ArenaMap map = MapRegistry.all().get(Math.floorMod(mapIndex, MapRegistry.all().size()));
        if (countdown == 100) {
            for (ServerPlayer sp : players) {
                Msg.title(sp, "§f▶", "§7Загрузка диска...", 0, 30, 0);
                Msg.sound(sp, SoundEvents.BEACON_ACTIVATE, 1f, 1.6f);
            }
        } else if (countdown == 80) {
            ServerLevel arena = ArenaWorld.level(server);
            if (arena == null) {
                for (ServerPlayer sp : players) Msg.chat(sp, "§cНет измерения арены (datapack miniconsole:arena)");
                countdown = -1;
                return;
            }
            ArenaWorld.forceChunks(arena, true);
            if (!ArenaWorld.build(arena, map)) {
                for (ServerPlayer sp : players) Msg.chat(sp, "§cНе найдена структура карты " + map.structure());
                ArenaWorld.forceChunks(arena, false);
                countdown = -1;
                return;
            }
            for (ServerPlayer sp : players) {
                Msg.title(sp, "§d§lBED§f§lWARS", "§7" + map.name, 10, 40, 10);
                Msg.sound(sp, SoundEvents.NOTE_BLOCK_CHIME, 1f, 1f);
            }
        } else if (countdown == 60 || countdown == 40 || countdown == 20) {
            String n = String.valueOf(countdown / 20);
            for (ServerPlayer sp : players) {
                Msg.title(sp, "§e§l" + n, "§7" + map.name, 0, 20, 0);
                Msg.sound(sp, SoundEvents.NOTE_BLOCK_HAT, 1f, 1.4f);
            }
        } else if (countdown == 0) {
            countdown = -1;
            launch(map, players);
            return;
        }
        countdown--;
    }

    private void launch(ArenaMap map, List<ServerPlayer> players) {
        ServerLevel arena = ArenaWorld.level(server);
        Match m = new Match(server, arena, map);
        // команды: сначала выбравшие, потом «любые» — в самую маленькую
        Map<TeamColor, List<ServerPlayer>> plan = new EnumMap<>(TeamColor.class);
        for (TeamColor c : map.teams.keySet()) plan.put(c, new ArrayList<>());
        List<ServerPlayer> auto = new ArrayList<>();
        for (ServerPlayer sp : players) {
            TeamColor c = lobby.get(sp.getUUID());
            if (c != null && plan.containsKey(c) && plan.get(c).size() < teamSize) plan.get(c).add(sp);
            else auto.add(sp);
        }
        Collections.shuffle(auto, rng);
        for (ServerPlayer sp : auto) {
            TeamColor best = null;
            for (TeamColor c : plan.keySet()) {
                if (best == null || plan.get(c).size() < plan.get(best).size()) best = c;
            }
            plan.get(best).add(sp);
        }
        // участники
        List<String> names = new ArrayList<>(List.of(BOT_NAMES));
        Collections.shuffle(names, rng);
        int nameIdx = 0;
        for (Map.Entry<TeamColor, List<ServerPlayer>> e : plan.entrySet()) {
            MatchTeam t = m.teams.get(e.getKey());
            for (ServerPlayer sp : e.getValue()) {
                Participant part = Participant.human(sp.getUUID(), sp.getGameProfile().getName(), e.getKey());
                t.members.add(part);
                m.participants.put(part.id, part);
            }
            int humans = e.getValue().size();
            int bots = fillBots ? Math.max(0, teamSize - humans) : 0;
            List<BotRole> roles = BotRole.assign(bots, humans, rng);
            for (int i = 0; i < bots; i++) {
                String name = names.get(nameIdx++ % names.size());
                Participant part = Participant.bot(name, e.getKey(), roles.get(i), difficulty);
                t.members.add(part);
                m.participants.put(part.id, part);
            }
        }
        m.setup();
        SnapshotStore snaps = SnapshotStore.get(server);
        for (Participant p : m.participants.values()) {
            if (p.bot) {
                m.spawnBot(p);
            } else {
                ServerPlayer sp = server.getPlayerList().getPlayer(p.id);
                if (sp == null) continue;
                sp.closeContainer();
                snaps.capture(sp);
                m.bringIn(sp, p);
                Msg.title(sp, "§a§lВПЕРЁД!", "§7Защити кровать, сломай чужие", 5, 40, 10);
                Msg.sound(sp, SoundEvents.ENDER_DRAGON_GROWL, 0.5f, 1.6f);
            }
        }
        lobby.clear();
        match = m;
        m.broadcast("§fМатч начался! Карта §d" + map.name + "§f. Удачи!");
        for (Participant p : m.participants.values()) {
            if (p.bot) m.chat.say(p, com.example.miniconsole.bedwars.core.ChatPhrases.Topic.START, 0.25, false);
        }
        m.checkTeams();
    }

    /** Матч из одних ботов (для автотеста на сервере без игроков). */
    public String startBotMatch(int size, BotDifficulty diff) {
        if (match != null) return "match running";
        List<ArenaMap> maps = MapRegistry.all();
        if (maps.isEmpty()) return "no maps";
        ServerLevel arena = ArenaWorld.level(server);
        if (arena == null) return "no arena dimension";
        ArenaMap map = maps.get(0);
        ArenaWorld.forceChunks(arena, true);
        if (!ArenaWorld.build(arena, map)) return "no structure";
        Match m = new Match(server, arena, map);
        List<String> names = new ArrayList<>(List.of(BOT_NAMES));
        Collections.shuffle(names, rng);
        int i = 0;
        for (TeamColor c : map.teams.keySet()) {
            MatchTeam t = m.teams.get(c);
            List<BotRole> roles = BotRole.assign(size, 0, rng);
            for (BotRole r : roles) {
                Participant part = Participant.bot(names.get(i++ % names.size()), c, r, diff);
                t.members.add(part);
                m.participants.put(part.id, part);
            }
        }
        m.setup();
        for (Participant p : m.participants.values()) m.spawnBot(p);
        match = m;
        return null;
    }

    // =========================================================== конец

    private void finish() {
        Match m = match;
        match = null;
        if (m == null) return;
        SnapshotStore snaps = SnapshotStore.get(server);
        for (Participant p : m.participants.values()) {
            if (p.bot) continue;
            ServerPlayer sp = server.getPlayerList().getPlayer(p.id);
            if (sp != null) {
                ShopScreens.forget(sp.getUUID());
                if (!snaps.restore(sp)) sendHome(sp);
            }
        }
        for (UUID id : spectators) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null && !snaps.restore(sp)) sendHome(sp);
        }
        spectators.clear();
        try {
            m.dispose();
            ArenaWorld.clear(m.level, m.map);
        } catch (Exception e) {
            LOG.error("BedWars cleanup failed", e);
        }
        ArenaWorld.forceChunks(m.level, false);
    }

    private void sendHome(ServerPlayer sp) {
        ServerLevel ow = server.overworld();
        BlockPos spawn = ow.getSharedSpawnPos();
        sp.setGameMode(server.getDefaultGameType());
        sp.teleportTo(ow, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
    }

    private void stopAll() {
        if (match != null) {
            match.end(null);
            finish();
        }
        lobby.clear();
    }

    /** /bw stop */
    public boolean forceStop() {
        if (match == null) return false;
        match.broadcast("§cМатч остановлен администратором.");
        match.end(null);
        finish();
        return true;
    }

    // =========================================================== вход / выход

    public void leave(ServerPlayer p) {
        if (lobby.remove(p.getUUID()) != null) {
            Msg.chat(p, "§7Вы встали из-за приставки.");
            refreshLobbyMenus();
            return;
        }
        SnapshotStore snaps = SnapshotStore.get(server);
        if (spectators.remove(p.getUUID())) {
            if (!snaps.restore(p)) sendHome(p);
            return;
        }
        if (match != null) {
            Participant part = match.participants.get(p.getUUID());
            if (part != null) {
                match.leave(part, false);
                ShopScreens.forget(p.getUUID());
                if (!snaps.restore(p)) sendHome(p);
                return;
            }
        }
        if (snaps.restore(p)) return;
        Msg.chat(p, "§7Вы не в игре.");
    }

    public void onLogout(ServerPlayer p) {
        if (lobby.remove(p.getUUID()) != null) refreshLobbyMenus();
        spectators.remove(p.getUUID());
        if (match != null) {
            Participant part = match.participants.get(p.getUUID());
            if (part != null && !part.eliminated) match.leave(part, true);
        }
    }

    public void onLogin(ServerPlayer p) {
        if (match != null) {
            Participant part = match.participants.get(p.getUUID());
            if (part != null && !part.eliminated && part.offline) {
                match.rejoin(p, part);
                Msg.chat(p, "§aВы вернулись в матч!");
                return;
            }
        }
        // матч кончился, пока игрока не было, — возвращаем вещи
        SnapshotStore snaps = SnapshotStore.get(server);
        if (snaps.has(p.getUUID())) {
            server.execute(() -> {
                if (!snaps.restore(p)) sendHome(p);
                Msg.chat(p, "§7Ваши вещи возвращены после матча.");
            });
        } else if (ArenaWorld.isArena(p.level())) {
            server.execute(() -> sendHome(p));
        }
    }

    public boolean isPlaying(ServerPlayer p) {
        return match != null && match.participants.containsKey(p.getUUID());
    }

    /** Для отладки: /bw event */
    public boolean forceEvent() {
        if (match == null) return false;
        match.events.forceRandom();
        return true;
    }
}
