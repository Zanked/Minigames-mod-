package com.example.miniconsole.murder;

import com.example.miniconsole.bedwars.match.SnapshotStore;
import com.example.miniconsole.bedwars.shop.ButtonMenu;
import com.example.miniconsole.bedwars.ui.Msg;
import com.example.miniconsole.murder.core.MurderCore;
import com.example.miniconsole.murder.core.MurderCore.Mode;
import com.example.miniconsole.murder.core.MurderDifficulty;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Лобби Murder Mystery у телевизора и единственный активный раунд. Независим от BedWars. */
public final class MurderManager {
    private static final Logger LOG = LogUtils.getLogger();
    private static MurderManager instance;

    public static MurderManager get() {
        return instance;
    }

    public static void init(MinecraftServer s) {
        instance = new MurderManager(s);
    }

    public static void shutdown() {
        if (instance != null) instance.stopAll();
        instance = null;
    }

    private static final String[] BOT_NAMES = {
            "Pixel_Kot", "kubik228", "Zefirka", "LunaMC", "bublik_pro", "iriska_", "Marmeladka", "donut_god", "Keksik",
            "snickers_77", "Lavanda", "mint_tea", "Persik_YT", "karamelka", "vanilla_sky", "Kometa", "iskra_x", "oblachko",
            "fistashka", "businka_", "xXSlimeXx", "NoobMaster3000", "KaktusPvP", "Tapok", "Shrek_228", "Sosiska", "Gromik",
            "Tvorog", "Ryzhik", "Sherlock_mc", "BigBoss", "tihonya"};

    private final MinecraftServer server;
    private final Set<UUID> lobby = new LinkedHashSet<>();
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private final Random rng = new Random();
    private Mode mode = Mode.CLASSIC;
    private MurderDifficulty difficulty = MurderDifficulty.NORMAL;
    private int players = 10;
    private int mapIndex;
    private int countdown = -1;
    private MurderMatch match;

    private MurderManager(MinecraftServer server) {
        this.server = server;
    }

    public MurderMatch match() {
        return match;
    }

    public boolean isPlaying(ServerPlayer p) {
        return match != null && match.participants.containsKey(p.getUUID()) || lobby.contains(p.getUUID());
    }

    // ------------------------------------------------------------ лобби

    public void onTvUse(ServerPlayer p, BlockPos tv) {
        if (MurderWorld.isArena(p.level())) return;
        if (match != null) {
            ButtonMenu.open(p, "Murder Mystery — идёт раунд", 1, menu -> {
                menu.set(2, ButtonMenu.icon(Items.CLOCK, 1, match.summary()));
                menu.button(6, ButtonMenu.icon(Items.ENDER_EYE, 1, "§bСмотреть", "§7Выйти: /bw leave"), who -> {
                    who.closeContainer();
                    spectate(who);
                });
            });
            return;
        }
        if (lobby.add(p.getUUID())) {
            for (ServerPlayer o : lobbyPlayers()) if (o != p) Msg.chat(o, "§f" + p.getGameProfile().getName() + " §7сел за Murder Mystery");
        }
        openLobby(p);
    }

    private List<ServerPlayer> lobbyPlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : lobby) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null) out.add(sp);
        }
        return out;
    }

    private void refresh() {
        for (ServerPlayer sp : lobbyPlayers()) if (sp.containerMenu instanceof ButtonMenu bm) bm.rebuild();
    }

    private void openLobby(ServerPlayer viewer) {
        ButtonMenu.open(viewer, "Murder Mystery — лобби", 3, menu -> {
            List<MurderMap> maps = MurderMap.Registry.all();
            List<String> names = new ArrayList<>();
            for (ServerPlayer sp : lobbyPlayers()) names.add("§f• " + sp.getGameProfile().getName());
            names.add("§8• боты: " + Math.max(0, players - lobby.size()));
            menu.set(4, ButtonMenu.icon(Items.PLAYER_HEAD, Math.max(1, lobby.size()), "§fИгроки за приставками", names.toArray(new String[0])));
            menu.button(10, ButtonMenu.icon(mode == Mode.INFECTION ? Items.ZOMBIE_HEAD : mode == Mode.DOUBLE_UP ? Items.GOLDEN_SWORD : Items.IRON_SWORD, 1,
                    "§fРежим: §c" + mode.title, "§7" + mode.description, "§7Раунд: " + MurderCore.clock(mode.roundSeconds), "", "§eНажми, чтобы сменить"),
                    who -> { mode = mode.next(); refresh(); });
            String mapName = maps.isEmpty() ? "§cнет карт" : maps.get(Math.floorMod(mapIndex, maps.size())).name;
            menu.button(12, ButtonMenu.icon(Items.FILLED_MAP, 1, "§fКарта: §d" + mapName, "§eНажми, чтобы сменить"),
                    who -> { mapIndex++; refresh(); });
            menu.button(14, ButtonMenu.icon(Items.REDSTONE_TORCH, difficulty.ordinal() + 1, "§fБоты: §e" + difficulty.title, "§eНажми, чтобы сменить"),
                    who -> { difficulty = difficulty.next(); refresh(); });
            menu.button(16, ButtonMenu.icon(Items.ARMOR_STAND, players, "§fУчастников: §e" + players, "§78–12, недостающих заменят боты", "§eНажми, чтобы сменить"),
                    who -> { players = players >= MurderCore.Balance.MAX_PLAYERS ? MurderCore.Balance.MIN_PLAYERS : players + 1; refresh(); });
            menu.button(18, ButtonMenu.icon(Items.BARRIER, 1, "§cВстать из-за приставки"), who -> {
                lobby.remove(who.getUUID());
                who.closeContainer();
                refresh();
            });
            menu.button(26, ButtonMenu.icon(countdown >= 0 ? Items.CLOCK : Items.LIME_CONCRETE, 1,
                    countdown >= 0 ? "§eЗапуск..." : "§a§lСТАРТ", "§7Игроков: §f" + lobby.size()), who -> {
                String err = start();
                if (err != null) Msg.bar(who, "§c" + err);
                refresh();
            });
        });
    }

    private String start() {
        if (countdown >= 0) return null;
        if (match != null) return "Раунд уже идёт";
        lobby.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        if (lobby.isEmpty()) return "Нет игроков";
        if (MurderMap.Registry.all().isEmpty()) return "Нет карт";
        if (lobby.size() > players) players = Math.min(MurderCore.Balance.MAX_PLAYERS, lobby.size());
        countdown = 100;
        for (ServerPlayer sp : lobbyPlayers()) sp.closeContainer();
        return null;
    }

    // ------------------------------------------------------------ тик

    public void tick() {
        if (countdown >= 0) tickCountdown();
        if (match == null) return;
        try {
            match.tick();
        } catch (Exception e) {
            LOG.error("Murder round crashed, ending it safely", e);
            MurderAutoTest.errors++;
            finish();
            return;
        }
        if (match.phase() == MurderMatch.Phase.DONE) finish();
    }

    private void tickCountdown() {
        List<ServerPlayer> ps = lobbyPlayers();
        if (ps.isEmpty()) {
            countdown = -1;
            return;
        }
        List<MurderMap> maps = MurderMap.Registry.all();
        MurderMap map = maps.get(Math.floorMod(mapIndex, maps.size()));
        if (countdown == 100) {
            for (ServerPlayer sp : ps) {
                Msg.title(sp, "§f▶", "§7Загрузка диска...", 0, 30, 0);
                Msg.sound(sp, SoundEvents.BEACON_ACTIVATE, 1f, 1.4f);
            }
        } else if (countdown == 80) {
            ServerLevel arena = MurderWorld.level(server);
            if (arena == null || !prepare(arena, map)) {
                for (ServerPlayer sp : ps) Msg.chat(sp, "§cНе удалось подготовить арену");
                countdown = -1;
                return;
            }
            for (ServerPlayer sp : ps) {
                Msg.title(sp, "§c§lMURDER §f§lMYSTERY", "§7" + map.name + " · " + mode.title, 10, 40, 10);
                Msg.sound(sp, SoundEvents.AMBIENT_CAVE.value(), 1f, 1f);
            }
        } else if (countdown == 60 || countdown == 40 || countdown == 20) {
            for (ServerPlayer sp : ps) {
                Msg.title(sp, "§c§l" + countdown / 20, "§7" + map.name, 0, 20, 0);
                Msg.sound(sp, SoundEvents.NOTE_BLOCK_BASEDRUM, 1f, 0.8f);
            }
        } else if (countdown == 0) {
            countdown = -1;
            launch(map, ps);
            return;
        }
        countdown--;
    }

    private boolean prepare(ServerLevel arena, MurderMap map) {
        MurderWorld.forceChunks(arena, true);
        return MurderWorld.build(arena, map);
    }

    private void launch(MurderMap map, List<ServerPlayer> humans) {
        ServerLevel arena = MurderWorld.level(server);
        MurderMatch m = new MurderMatch(server, arena, map, mode, difficulty);
        for (ServerPlayer sp : humans) {
            m.participants.put(sp.getUUID(), new MurderParticipant(sp.getUUID(), sp.getGameProfile().getName(), false, difficulty));
        }
        addBots(m, Math.max(0, players - humans.size()));
        lobby.clear();
        match = m;
        m.start(humans);
    }

    private void addBots(MurderMatch m, int n) {
        List<String> names = new ArrayList<>(List.of(BOT_NAMES));
        Collections.shuffle(names, rng);
        for (int i = 0; i < n; i++) {
            UUID id = UUID.randomUUID();
            m.participants.put(id, new MurderParticipant(id, names.get(i % names.size()), true, m.difficulty));
        }
    }

    /** Раунд из одних ботов (для автотеста). */
    public String startBotMatch(Mode mode, int count, MurderDifficulty diff, String mapPath) {
        if (match != null) return "match running";
        List<MurderMap> maps = MurderMap.Registry.all();
        if (maps.isEmpty()) return "no maps";
        MurderMap map = maps.get(0);
        for (MurderMap mm : maps) if (mm.id.getPath().equals(mapPath)) map = mm;
        ServerLevel arena = MurderWorld.level(server);
        if (arena == null) return "no arena";
        if (!prepare(arena, map)) return "no structure";
        MurderMatch m = new MurderMatch(server, arena, map, mode, diff);
        addBots(m, count);
        match = m;
        m.start(List.of());
        return null;
    }

    private void finish() {
        MurderMatch m = match;
        match = null;
        if (m == null) return;
        SnapshotStore snaps = SnapshotStore.get(server);
        for (MurderParticipant p : m.participants.values()) {
            if (p.bot) continue;
            ServerPlayer sp = server.getPlayerList().getPlayer(p.id);
            if (sp != null && !snaps.restore(sp)) sendHome(sp);
        }
        for (UUID id : spectators) {
            ServerPlayer sp = server.getPlayerList().getPlayer(id);
            if (sp != null && !snaps.restore(sp)) sendHome(sp);
        }
        spectators.clear();
        try {
            m.dispose();
            MurderWorld.clear(m.level);
        } catch (Exception e) {
            LOG.error("Murder cleanup failed", e);
        }
        MurderWorld.forceChunks(m.level, false);
    }

    private void sendHome(ServerPlayer sp) {
        ServerLevel ow = server.overworld();
        BlockPos s = ow.getSharedSpawnPos();
        sp.setGameMode(server.getDefaultGameType());
        sp.teleportTo(ow, s.getX() + 0.5, s.getY() + 1, s.getZ() + 0.5, 0, 0);
    }

    private void spectate(ServerPlayer p) {
        if (match == null || match.participants.containsKey(p.getUUID())) return;
        SnapshotStore.get(server).capture(p);
        spectators.add(p.getUUID());
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(match.level, 0.5, MurderWorld.BASE_Y + 14, 0.5, 0, 60);
    }

    private void stopAll() {
        if (match != null) {
            match.end();
            finish();
        }
        lobby.clear();
    }

    public boolean forceStop() {
        if (match == null) return false;
        match.end();
        finish();
        return true;
    }

    /** /bw leave. true — если игрок был в Murder Mystery. */
    public boolean leave(ServerPlayer p) {
        if (lobby.remove(p.getUUID())) {
            Msg.chat(p, "§7Вы встали из-за приставки.");
            refresh();
            return true;
        }
        SnapshotStore snaps = SnapshotStore.get(server);
        if (spectators.remove(p.getUUID())) {
            if (!snaps.restore(p)) sendHome(p);
            return true;
        }
        if (match != null) {
            MurderParticipant part = match.participants.get(p.getUUID());
            if (part != null) {
                match.leave(part);
                if (!snaps.restore(p)) sendHome(p);
                return true;
            }
        }
        return false;
    }

    public void onLogout(ServerPlayer p) {
        if (lobby.remove(p.getUUID())) refresh();
        spectators.remove(p.getUUID());
        if (match != null) {
            MurderParticipant part = match.participants.get(p.getUUID());
            if (part != null) match.leave(part);
        }
    }
}
