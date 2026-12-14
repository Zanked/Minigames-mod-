package com.example.miniconsole.bedwars.bot;

import com.example.miniconsole.bedwars.core.BotState;
import com.example.miniconsole.bedwars.core.ChatPhrases;
import com.example.miniconsole.bedwars.core.ChatPhrases.Intent;
import com.example.miniconsole.bedwars.core.ChatPhrases.Topic;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.Participant;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Чат ботов «как у людей»: пишут не на каждое событие, с задержкой на набор текста,
 * не флудят (личный и общий лимит), иногда с опечаткой. Каждый игрок видит фразу на языке своего клиента.
 * Отвечают на «привет», «гг», обвинения в «боте» и выполняют приказы тиммейтов (деф / раш / помогите / алмазы).
 */
public final class BotChat {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int GLOBAL_GAP = 50;      // не чаще раза в 2.5 с на весь чат
    private static final int PERSONAL_GAP = 400;   // один бот — не чаще раза в 20 с (кроме ответов)
    private static final int ORDER_TICKS = 20 * 90;

    private record Pending(int due, Participant who, ChatPhrases.Line line) {}

    private final Match m;
    private final List<Pending> queue = new ArrayList<>();
    private final Map<UUID, Integer> lastBy = new HashMap<>();
    private int lastGlobal = -1000;

    public BotChat(Match m) {
        this.m = m;
    }

    /** Бот, возможно, что-то скажет. {@code chance} — вероятность; ответы ({@code reply}) обходят личный лимит. */
    public void say(Participant bot, Topic topic, double chance, boolean reply) {
        if (bot == null || !bot.bot || m.rng.nextDouble() >= chance) return;
        int now = m.ticks();
        if (!reply && now - lastBy.getOrDefault(bot.id, -10000) < PERSONAL_GAP) return;
        for (Pending p : queue) if (p.who == bot) return; // уже что-то печатает
        ChatPhrases.Line line = ChatPhrases.pick(topic, m.rng);
        int typing = 15 + line.ru().length() * 2 + m.rng.nextInt(25);
        queue.add(new Pending(now + typing, bot, line));
        lastBy.put(bot.id, now);
    }

    public void tick() {
        if (queue.isEmpty()) return;
        int now = m.ticks();
        Iterator<Pending> it = queue.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.due > now) continue;
            if (now - lastGlobal < GLOBAL_GAP) {
                if (now - p.due > 200) it.remove(); // устарело — промолчим
                continue;
            }
            it.remove();
            if (p.who.eliminated && m.rng.nextDouble() < 0.5) continue;
            send(p.who, p.line);
            lastGlobal = now;
            return; // не больше одного сообщения за тик
        }
    }

    private void send(Participant who, ChatPhrases.Line line) {
        double typo = switch (who.difficulty) {
            case EASY -> 0.25;
            case NORMAL -> 0.15;
            default -> 0.07;
        };
        String ru = ChatPhrases.humanize(line.ru(), m.rng, typo);
        String en = ChatPhrases.humanize(line.en(), m.rng, typo);
        String name = who.team.chat + who.name + "§r";
        for (ServerPlayer sp : m.server.getPlayerList().getPlayers()) {
            if (sp.level() != m.level && !m.participants.containsKey(sp.getUUID())) continue;
            boolean russian = ChatPhrases.isRussian(sp.clientInformation().language());
            sp.sendSystemMessage(Component.literal("<" + name + "> " + (russian ? ru : en)));
        }
        LOG.info("[BedWars chat] <{}> {}", who.name, ru);
    }

    // ------------------------------------------------------------ сообщения игроков

    /** Игрок написал в чат во время матча. */
    public void onHumanChat(ServerPlayer sp, String text) {
        Participant author = m.participants.get(sp.getUUID());
        Intent intent = ChatPhrases.parse(text);
        if (intent == Intent.NONE) return;
        switch (intent) {
            case GREET -> say(randomBot(null), Topic.GREET_REPLY, 0.6, true);
            case GG -> say(randomBot(null), Topic.GG_REPLY, 0.7, true);
            case BOT_ACCUSE -> say(randomBot(null), Topic.BOT_ACCUSED, 0.7, true);
            case ORDER_DEFEND, ORDER_RUSH, ORDER_HELP, ORDER_DIAMONDS -> {
                if (author == null) return;
                BotState.Order order = switch (intent) {
                    case ORDER_DEFEND -> BotState.Order.DEFEND;
                    case ORDER_RUSH -> BotState.Order.RUSH;
                    case ORDER_HELP -> BotState.Order.HELP;
                    default -> BotState.Order.DIAMONDS;
                };
                List<Participant> mates = new ArrayList<>();
                for (Participant p : m.teams.get(author.team).members) if (p.bot && !p.eliminated) mates.add(p);
                if (mates.isEmpty()) return;
                // «помогите» и «алмазы» — одному-двум ближайшим, «деф» и «раш» — всем
                if (order == BotState.Order.HELP || order == BotState.Order.DIAMONDS) {
                    LivingEntity me = m.body(author);
                    if (me != null) mates.sort((a, b) -> Double.compare(dist(a, me), dist(b, me)));
                    mates = mates.subList(0, Math.min(order == BotState.Order.HELP ? 2 : 1, mates.size()));
                }
                for (Participant b : mates) {
                    b.order = order;
                    b.orderTicks = ORDER_TICKS;
                    b.helpTarget = author.id;
                }
                Topic ack = order == BotState.Order.HELP ? Topic.HELP_OK : order == BotState.Order.DIAMONDS ? Topic.DIAMONDS_OK : Topic.ORDER_OK;
                say(mates.get(0), ack, 0.9, true);
            }
            default -> { }
        }
    }

    private double dist(Participant p, LivingEntity to) {
        LivingEntity b = m.body(p);
        return b == null ? 9999 : b.distanceTo(to);
    }

    private Participant randomBot(com.example.miniconsole.bedwars.TeamColor team) {
        List<Participant> bots = new ArrayList<>();
        for (Participant p : m.all()) if (p.bot && (team == null || p.team == team)) bots.add(p);
        return bots.isEmpty() ? null : bots.get(m.rng.nextInt(bots.size()));
    }

    /** Случайный бот (для фраз «на всех»: старт, конец). */
    public Participant anyBot() {
        return randomBot(null);
    }
}
