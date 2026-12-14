package com.example.miniconsole.murder;

import com.example.miniconsole.murder.core.MurderCore;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Статистика Murder Mystery: победы за каждую роль, убийства, смерти, золото, точность, время выживания. */
public final class MurderStats extends SavedData {
    private static final String NAME = "miniconsole_murder_stats";

    public static final class Entry {
        public String name = "?";
        public int games, roundsWon, kills, deaths, gold, arrowsShot, arrowsHit;
        public long survivalTicks;
        public final int[] winsByRole = new int[MurderCore.Role.values().length];

        public String line() {
            double acc = arrowsShot == 0 ? 0 : 100.0 * arrowsHit / arrowsShot;
            StringBuilder roles = new StringBuilder();
            for (MurderCore.Role r : MurderCore.Role.values()) {
                if (winsByRole[r.ordinal()] > 0) roles.append(" ").append(r.color).append(r.ru).append(" ").append(winsByRole[r.ordinal()]);
            }
            return "§d" + name + "§7: игр §f" + games + "§7, побед §a" + roundsWon + "§7, убийств §c" + kills + "§7, смертей §f" + deaths
                    + "§7, золота §6" + gold + "§7, точность §f" + String.format(Locale.ROOT, "%.0f%%", acc)
                    + "§7, в среднем жив §f" + (games == 0 ? 0 : survivalTicks / 20 / games) + " с§7. Победы:" + roles;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("name", name);
            t.putInt("games", games);
            t.putInt("won", roundsWon);
            t.putInt("kills", kills);
            t.putInt("deaths", deaths);
            t.putInt("gold", gold);
            t.putInt("shot", arrowsShot);
            t.putInt("hit", arrowsHit);
            t.putLong("survival", survivalTicks);
            t.putIntArray("roles", winsByRole);
            return t;
        }

        static Entry load(CompoundTag t) {
            Entry e = new Entry();
            e.name = t.getString("name");
            e.games = t.getInt("games");
            e.roundsWon = t.getInt("won");
            e.kills = t.getInt("kills");
            e.deaths = t.getInt("deaths");
            e.gold = t.getInt("gold");
            e.arrowsShot = t.getInt("shot");
            e.arrowsHit = t.getInt("hit");
            e.survivalTicks = t.getLong("survival");
            int[] r = t.getIntArray("roles");
            System.arraycopy(r, 0, e.winsByRole, 0, Math.min(r.length, e.winsByRole.length));
            return e;
        }
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static MurderStats get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MurderStats::new, MurderStats::load, null), NAME);
    }

    private static MurderStats load(CompoundTag tag, HolderLookup.Provider r) {
        MurderStats s = new MurderStats();
        CompoundTag all = tag.getCompound("players");
        for (String k : all.getAllKeys()) {
            try {
                s.entries.put(UUID.fromString(k), Entry.load(all.getCompound(k)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider r) {
        CompoundTag all = new CompoundTag();
        entries.forEach((k, v) -> all.put(k.toString(), v.save()));
        tag.put("players", all);
        return tag;
    }

    public void record(MurderParticipant p, boolean won, MurderCore.Mode mode, int roundTicks) {
        Entry e = entries.computeIfAbsent(p.id, k -> new Entry());
        e.name = p.name;
        e.games++;
        if (won) {
            e.roundsWon++;
            e.winsByRole[p.startRole.ordinal()]++;
        }
        e.kills += p.kills;
        if (!p.alive) e.deaths++;
        e.gold += p.goldTotal;
        e.arrowsShot += p.arrowsShot;
        e.arrowsHit += p.arrowsHit;
        e.survivalTicks += p.alive ? roundTicks : Math.max(0, p.deathTick);
        setDirty();
    }

    public Entry find(String name) {
        for (Entry e : entries.values()) if (e.name.equalsIgnoreCase(name)) return e;
        return null;
    }
}
