package com.example.miniconsole.bedwars;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.bedwars.bot.BotEntity;
import com.example.miniconsole.bedwars.core.BotDifficulty;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchManager;
import com.example.miniconsole.bedwars.match.MatchTeam;
import com.example.miniconsole.bedwars.match.Participant;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Автотест для CI: запускается с -Dminiconsole.autotest=true. Сервер сам начинает матч из ботов (4 команды по 2),
 * гонит время в ускоренном режиме (/tick sprint) и пишет в лог, что происходит: цели ботов, мосты, клатчи,
 * кровати, убийства, время тика. В конце — «AUTOTEST DONE» и выключение сервера.
 */
@EventBusSubscriber(modid = MiniConsole.MODID)
public final class AutoTest {
    private AutoTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ENABLED = Boolean.getBoolean("miniconsole.autotest");
    private static final int GAME_TICKS = 20 * 60 * 22;   // 22 игровые минуты
    private static int ticks;
    private static boolean started;
    private static boolean done;
    public static int errors;

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (!ENABLED || done) return;
        MinecraftServer server = e.getServer();
        MatchManager mm = MatchManager.get();
        if (mm == null) return;
        ticks++;
        if (!started && ticks == 100) {
            String err = mm.startBotMatch(2, BotDifficulty.HARD);
            if (err != null) {
                LOG.error("AUTOTEST ERROR cannot start: {}", err);
                errors++;
                finish(server, "not started");
                return;
            }
            started = true;
            server.tickRateManager().requestGameToSprint(GAME_TICKS);
            LOG.info("AUTOTEST START bots={}", mm.match().participants.size());
            return;
        }
        if (!started) return;
        Match m = mm.match();
        if (m == null) {
            finish(server, "match finished");
            return;
        }
        if (ticks % 1200 == 0) report(server, m);
        if (ticks > GAME_TICKS + 200) {
            report(server, m);
            finish(server, "time limit");
        }
    }

    private static void report(MinecraftServer server, Match m) {
        StringBuilder teams = new StringBuilder();
        for (MatchTeam t : m.activeTeams()) {
            int alive = 0;
            for (Participant p : t.members) if (p.alive()) alive++;
            teams.append(t.color.id).append(t.bedAlive ? "+bed" : "-bed").append(t.eliminated ? "(out)" : "").append(":").append(alive).append(' ');
        }
        int entities = 0;
        for (Entity ignored : m.level.getAllEntities()) entities++;
        Match.Stats s = m.stats;
        LOG.info("AUTOTEST t={}s phase={} teams=[{}] placed={} botBlocks={} clutch={}/{} beds={} kills={} finals={} buys={} fireballs={} arrows={} paths={} denied={} entities={} tickMs={}",
                m.second(), m.phase(), teams.toString().trim(), m.placed.size(), s.botBlocks, s.clutches, s.clutches + s.clutchFails,
                s.beds, s.kills, s.finals, s.purchases, s.fireballs, s.arrows, s.paths, s.pathsDenied, entities,
                String.format(java.util.Locale.ROOT, "%.2f", server.getAverageTickTimeNanos() / 1_000_000.0));
        for (Participant p : m.all()) {
            BotEntity b = m.botEntity(p);
            LOG.info("AUTOTEST   {}", b != null ? b.brain().debug() : p.name + " (" + (p.eliminated ? "out" : "respawning") + ")");
        }
    }

    private static void finish(MinecraftServer server, String why) {
        done = true;
        LOG.info("AUTOTEST DONE reason={} errors={}", why, errors);
        server.halt(false);
    }
}
