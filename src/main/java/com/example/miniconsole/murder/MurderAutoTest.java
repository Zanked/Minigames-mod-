package com.example.miniconsole.murder;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.murder.bot.MurderBot;
import com.example.miniconsole.murder.core.MurderCore.Mode;
import com.example.miniconsole.murder.core.MurderDifficulty;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * Автотест для CI: -Dminiconsole.autotest=murder. Сервер сам играет три раунда ботами —
 * Classic (10), Double Up (12), Infection (10) — в ускоренном времени и пишет в лог всё, что происходит.
 */
@EventBusSubscriber(modid = MiniConsole.MODID)
public final class MurderAutoTest {
    private MurderAutoTest() {}

    private static final Logger LOG = LogUtils.getLogger();
    private static final boolean ENABLED = "murder".equals(System.getProperty("miniconsole.autotest"));
    private static final Mode[] MODES = {Mode.CLASSIC, Mode.DOUBLE_UP, Mode.INFECTION, Mode.CLASSIC};
    private static final int[] SIZES = {12, 12, 10, 10};
    private static final String[] MAPS = {"town", "town", "town", "mansion"};
    private static int ticks, round = -1, roundTicks;
    private static boolean done;
    public static int errors;

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (!ENABLED || done) return;
        MinecraftServer server = e.getServer();
        MurderManager mm = MurderManager.get();
        if (mm == null) return;
        ticks++;
        if (ticks < 100) return;
        MurderMatch m = mm.match();
        if (m == null) {
            round++;
            if (round >= MODES.length) {
                done = true;
                LOG.info("MMTEST DONE errors={}", errors);
                server.halt(false);
                return;
            }
            String err = mm.startBotMatch(MODES[round], SIZES[round], MurderDifficulty.values()[round % 3 == 0 ? 1 : 2], MAPS[round]);
            if (err != null) {
                errors++;
                LOG.error("MMTEST ERROR cannot start: {}", err);
                done = true;
                server.halt(false);
                return;
            }
            roundTicks = 0;
            server.tickRateManager().requestGameToSprint(20 * 60 * 6);
            LOG.info("MMTEST START round={} mode={} map={} bots={}", round, MODES[round], MAPS[round], SIZES[round]);
            return;
        }
        roundTicks++;
        if (roundTicks % 400 == 0 || m.phase() == MurderMatch.Phase.ENDING && roundTicks % 100 == 0) report(server, m);
        if (roundTicks > 20 * 60 * 6) {
            LOG.error("MMTEST ERROR round did not finish");
            errors++;
            mm.forceStop();
        }
    }

    private static void report(MinecraftServer server, MurderMatch m) {
        int entities = 0;
        for (Entity ignored : m.level.getAllEntities()) entities++;
        MurderMatch.Stats s = m.stats;
        LOG.info("MMTEST t={}s phase={} outcome={} good={} bad={} kills={} throws={}/{} arrows={}/{} penalties={} gold={} bodies={} accuse={} infect={} events={} traps={} corpses={} entities={} tickMs={}",
                m.ticks() / 20, m.phase(), m.outcome(), m.aliveGood(), m.aliveBad(), s.kills, s.throwKills, s.throwsMade,
                s.arrowHits, s.arrows, s.penalties, s.gold, s.bodiesFound, s.accusations, s.infections, s.events, s.traps, m.corpses.size(), entities,
                String.format(java.util.Locale.ROOT, "%.2f", server.getAverageTickTimeNanos() / 1_000_000.0));
        for (MurderParticipant p : m.participants.values()) {
            MurderBot b = m.botBody(p);
            LOG.info("MMTEST   {}", b != null ? b.brain().debug() : p.name + " [" + p.startRole.ru + "] " + (p.alive ? "respawning" : "dead"));
        }
    }
}
