package com.example.miniconsole.bedwars.match;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Статистика игроков за все матчи: игры, победы, убийства, финальные убийства, кровати, смерти. */
public final class StatsStore extends SavedData {
    private static final String NAME = "miniconsole_bedwars_stats";

    public static final class Stats {
        public String name = "?";
        public int games, wins, kills, finals, beds, deaths;

        public double kd() {
            return deaths == 0 ? kills + finals : (kills + finals) / (double) deaths;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("name", name);
            t.putInt("games", games);
            t.putInt("wins", wins);
            t.putInt("kills", kills);
            t.putInt("finals", finals);
            t.putInt("beds", beds);
            t.putInt("deaths", deaths);
            return t;
        }

        static Stats load(CompoundTag t) {
            Stats s = new Stats();
            s.name = t.getString("name");
            s.games = t.getInt("games");
            s.wins = t.getInt("wins");
            s.kills = t.getInt("kills");
            s.finals = t.getInt("finals");
            s.beds = t.getInt("beds");
            s.deaths = t.getInt("deaths");
            return s;
        }
    }

    private final Map<UUID, Stats> stats = new HashMap<>();

    public static StatsStore get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StatsStore::new, StatsStore::load, null), NAME);
    }

    private static StatsStore load(CompoundTag tag, HolderLookup.Provider registries) {
        StatsStore s = new StatsStore();
        CompoundTag all = tag.getCompound("players");
        for (String key : all.getAllKeys()) {
            try {
                s.stats.put(UUID.fromString(key), Stats.load(all.getCompound(key)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        stats.forEach((id, s) -> all.put(id.toString(), s.save()));
        tag.put("players", all);
        return tag;
    }

    public Stats of(UUID id, String name) {
        Stats s = stats.computeIfAbsent(id, k -> new Stats());
        if (name != null) s.name = name;
        setDirty();
        return s;
    }

    public Stats find(String name) {
        for (Stats s : stats.values()) if (s.name.equalsIgnoreCase(name)) return s;
        return null;
    }

    public List<Stats> top(int n) {
        List<Stats> list = new ArrayList<>(stats.values());
        list.sort(Comparator.comparingInt((Stats s) -> s.wins).thenComparingInt(s -> s.finals).reversed());
        return list.subList(0, Math.min(n, list.size()));
    }
}
