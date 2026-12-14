package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Weapon;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Прогресс игрока: уровень, опыт, статистика, история матчей, открытые украшения. */
public final class Profile {
    public int xp, level = 1;
    public int matches, wins, losses, draws;
    public int kills, deaths, assists, headshots, mvps, damage, roundsWon, roundsPlayed, plants, defuses;
    public final Map<Weapon, Integer> weaponKills = new EnumMap<>(Weapon.class);
    public final List<Entry> history = new ArrayList<>();

    /** Запись в истории матчей. */
    public record Entry(long time, Mode mode, int result, String score, int kills, int deaths, int xp, int difficulty) {}

    /** Опыт до следующего уровня. */
    public static int need(int level) {
        return 400 + 150 * (level - 1);
    }

    /** Награды за уровни: украшения открываются по мере роста. */
    public static final int[] FUR_LEVEL = {1, 1, 3, 6};
    public static final int[] ACCESSORY_LEVEL = {1, 1, 2, 4, 7, 10};
    public static final int[] SKIN_LEVEL = {1, 2, 3, 5, 6, 15, 11, 8};

    public boolean furOpen(int i) {
        return level >= FUR_LEVEL[Math.max(0, Math.min(FUR_LEVEL.length - 1, i))];
    }

    public boolean accessoryOpen(int i) {
        return level >= ACCESSORY_LEVEL[Math.max(0, Math.min(ACCESSORY_LEVEL.length - 1, i))];
    }

    public boolean skinOpen(int i) {
        return level >= SKIN_LEVEL[Math.max(0, Math.min(SKIN_LEVEL.length - 1, i))];
    }

    /** Добавить опыт; вернуть число новых уровней. */
    public int addXp(int amount) {
        xp += amount;
        int ups = 0;
        while (xp >= need(level)) {
            xp -= need(level);
            level++;
            ups++;
        }
        return ups;
    }

    public Weapon bestWeapon() {
        Weapon best = null;
        int n = 0;
        for (Map.Entry<Weapon, Integer> e : weaponKills.entrySet()) {
            if (e.getValue() > n) {
                n = e.getValue();
                best = e.getKey();
            }
        }
        return best;
    }

    public void load(Path file) {
        if (!Files.exists(file)) return;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            return;
        }
        xp = Settings.i(p, "xp", 0, 0, Integer.MAX_VALUE);
        level = Settings.i(p, "level", 1, 1, 999);
        matches = Settings.i(p, "matches", 0, 0, Integer.MAX_VALUE);
        wins = Settings.i(p, "wins", 0, 0, Integer.MAX_VALUE);
        losses = Settings.i(p, "losses", 0, 0, Integer.MAX_VALUE);
        draws = Settings.i(p, "draws", 0, 0, Integer.MAX_VALUE);
        kills = Settings.i(p, "kills", 0, 0, Integer.MAX_VALUE);
        deaths = Settings.i(p, "deaths", 0, 0, Integer.MAX_VALUE);
        assists = Settings.i(p, "assists", 0, 0, Integer.MAX_VALUE);
        headshots = Settings.i(p, "headshots", 0, 0, Integer.MAX_VALUE);
        mvps = Settings.i(p, "mvps", 0, 0, Integer.MAX_VALUE);
        damage = Settings.i(p, "damage", 0, 0, Integer.MAX_VALUE);
        roundsWon = Settings.i(p, "roundsWon", 0, 0, Integer.MAX_VALUE);
        roundsPlayed = Settings.i(p, "roundsPlayed", 0, 0, Integer.MAX_VALUE);
        plants = Settings.i(p, "plants", 0, 0, Integer.MAX_VALUE);
        defuses = Settings.i(p, "defuses", 0, 0, Integer.MAX_VALUE);
        for (Weapon w : Weapon.values()) {
            int k = Settings.i(p, "wk." + w.name(), 0, 0, Integer.MAX_VALUE);
            if (k > 0) weaponKills.put(w, k);
        }
        history.clear();
        for (int i = 0; i < 20; i++) {
            String v = p.getProperty("h." + i);
            if (v == null) break;
            String[] t = v.split(";");
            if (t.length < 8) continue;
            try {
                history.add(new Entry(Long.parseLong(t[0]), Mode.valueOf(t[1]), Integer.parseInt(t[2]), t[3],
                        Integer.parseInt(t[4]), Integer.parseInt(t[5]), Integer.parseInt(t[6]), Integer.parseInt(t[7])));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save(Path file) {
        Properties p = new Properties();
        p.setProperty("xp", String.valueOf(xp));
        p.setProperty("level", String.valueOf(level));
        p.setProperty("matches", String.valueOf(matches));
        p.setProperty("wins", String.valueOf(wins));
        p.setProperty("losses", String.valueOf(losses));
        p.setProperty("draws", String.valueOf(draws));
        p.setProperty("kills", String.valueOf(kills));
        p.setProperty("deaths", String.valueOf(deaths));
        p.setProperty("assists", String.valueOf(assists));
        p.setProperty("headshots", String.valueOf(headshots));
        p.setProperty("mvps", String.valueOf(mvps));
        p.setProperty("damage", String.valueOf(damage));
        p.setProperty("roundsWon", String.valueOf(roundsWon));
        p.setProperty("roundsPlayed", String.valueOf(roundsPlayed));
        p.setProperty("plants", String.valueOf(plants));
        p.setProperty("defuses", String.valueOf(defuses));
        for (Map.Entry<Weapon, Integer> e : weaponKills.entrySet()) p.setProperty("wk." + e.getKey().name(), String.valueOf(e.getValue()));
        for (int i = 0; i < Math.min(20, history.size()); i++) {
            Entry e = history.get(i);
            p.setProperty("h." + i, e.time() + ";" + e.mode().name() + ";" + e.result() + ";" + e.score() + ";" + e.kills() + ";"
                    + e.deaths() + ";" + e.xp() + ";" + e.difficulty());
        }
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "Fluffy Strike profile");
            }
        } catch (IOException ignored) {
        }
    }
}
