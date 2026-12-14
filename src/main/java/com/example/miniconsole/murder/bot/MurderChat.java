package com.example.miniconsole.murder.bot;

import com.example.miniconsole.bedwars.core.ChatPhrases;
import com.example.miniconsole.murder.MurderMatch;
import com.example.miniconsole.murder.MurderParticipant;
import com.example.miniconsole.murder.core.MurderCore;
import com.example.miniconsole.murder.core.MurderCore.Role;
import com.example.miniconsole.murder.core.MurderPhrases;
import com.example.miniconsole.murder.core.MurderPhrases.Topic;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Чат ботов Murder Mystery. Как люди: с задержкой «на печать», без флуда, на языке клиента каждого игрока.
 * Обвинения в чате слышат и другие боты — и верят им по-разному (по сложности). Игроки тоже могут обвинять.
 */
public final class MurderChat {
    private static final Logger LOG = LogUtils.getLogger();

    private record Pending(int due, MurderParticipant who, ChatPhrases.Line line, String arg, UUID accused) {}

    private final MurderMatch m;
    private final List<Pending> queue = new ArrayList<>();
    private final Map<UUID, Integer> lastBy = new HashMap<>();
    private int lastGlobal = -1000;

    public MurderChat(MurderMatch m) {
        this.m = m;
    }

    public void say(MurderParticipant bot, Topic topic, double chance, boolean urgent) {
        say(bot, topic, chance, urgent, null, null);
    }

    /** {@code accused} — кого обвиняет фраза (её «услышат» другие боты). */
    public void say(MurderParticipant bot, Topic topic, double chance, boolean urgent, String arg, UUID accused) {
        if (bot == null || !bot.bot || m.rng.nextDouble() >= chance) return;
        int now = m.ticks();
        if (!urgent && now - lastBy.getOrDefault(bot.id, -10000) < 300) return;
        for (Pending p : queue) if (p.who == bot) return;
        ChatPhrases.Line line = MurderPhrases.pick(topic, m.rng);
        int typing = (urgent ? 8 : 20) + line.ru().length() * (urgent ? 1 : 2) + m.rng.nextInt(urgent ? 10 : 30);
        queue.add(new Pending(now + typing, bot, line, arg, accused));
        lastBy.put(bot.id, now);
    }

    public void tick() {
        if (queue.isEmpty()) return;
        int now = m.ticks();
        Iterator<Pending> it = queue.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.due > now) continue;
            if (now - lastGlobal < 30) {
                if (now - p.due > 200) it.remove();
                continue;
            }
            it.remove();
            if (!p.who.alive && m.phase() == MurderMatch.Phase.RUNNING) continue; // мёртвые молчат
            send(p.who, p.line, p.arg);
            if (p.accused != null) heardAccusation(p.who, p.accused);
            lastGlobal = now;
            return;
        }
    }

    private void send(MurderParticipant who, ChatPhrases.Line line, String arg) {
        double typo = who.difficulty == com.example.miniconsole.murder.core.MurderDifficulty.EASY ? 0.2 : 0.08;
        String ru = ChatPhrases.humanize(arg == null ? line.ru() : line.ru().replace("%s", arg), m.rng, typo);
        String en = ChatPhrases.humanize(arg == null ? line.en() : line.en().replace("%s", arg), m.rng, typo);
        for (ServerPlayer sp : m.server.getPlayerList().getPlayers()) {
            if (sp.level() != m.level && !m.participants.containsKey(sp.getUUID())) continue;
            boolean russian = ChatPhrases.isRussian(sp.clientInformation().language());
            sp.sendSystemMessage(Component.literal("<" + who.name + "> " + (russian ? ru : en)));
        }
        LOG.info("[Murder chat] <{}> {}", who.name, ru);
    }

    /** Другие боты «слышат» обвинение и становятся подозрительнее к обвинённому. */
    private void heardAccusation(MurderParticipant accuser, UUID accused) {
        m.stats.accusations++;
        for (MurderParticipant p : m.participants.values()) {
            MurderBot b = m.botBody(p);
            if (b != null && p != accuser) b.brain().heardAccusation(accuser.id, accused);
        }
    }

    // ------------------------------------------------------------ события матча

    public void atStart() {
        for (MurderParticipant p : m.participants.values()) {
            if (!p.bot) continue;
            if (p.role == Role.INFECTED) say(p, Topic.INFECTED_GROWL, 0.6, false);
            else say(p, Topic.START, 0.2, false);
        }
    }

    public void detectiveDown() {
        List<MurderParticipant> bots = new ArrayList<>();
        for (MurderParticipant p : m.participants.values()) if (p.bot && p.alive) bots.add(p);
        if (!bots.isEmpty()) say(bots.get(m.rng.nextInt(bots.size())), Topic.DETECTIVE_DOWN, 0.8, true);
    }

    public void atEnd(MurderCore.Outcome o) {
        for (MurderParticipant p : m.participants.values()) {
            if (!p.bot) continue;
            boolean won = p.role.good() == o.goodWon();
            say(p, won ? Topic.WIN : Topic.LOSE, 0.35, true);
        }
    }

    /** Игрок написал в чат: обвинение, приветствие, «гг», «ты бот?». */
    public void onHumanChat(ServerPlayer sp, String text) {
        MurderParticipant author = m.participants.get(sp.getUUID());
        List<MurderParticipant> others = new ArrayList<>(m.participants.values());
        List<String> names = new ArrayList<>();
        for (MurderParticipant p : others) names.add(p.name);
        int idx = MurderPhrases.accusation(text, names);
        if (idx >= 0 && author != null && author.alive) {
            MurderParticipant accused = others.get(idx);
            if (accused != author) {
                heardAccusation(author, accused.id);
                if (accused.bot && accused.alive) say(accused, Topic.DENY, 0.8, true);
            }
            return;
        }
        ChatPhrases.Intent intent = ChatPhrases.parse(text);
        MurderParticipant any = randomAliveBot();
        switch (intent) {
            case GREET -> say(any, Topic.GREET, 0.6, true);
            case GG -> say(any, Topic.GG, 0.6, true);
            case BOT_ACCUSE -> say(any, Topic.BOT_ACCUSED, 0.7, true);
            default -> { }
        }
    }

    private MurderParticipant randomAliveBot() {
        List<MurderParticipant> bots = new ArrayList<>();
        for (MurderParticipant p : m.participants.values()) if (p.bot && p.alive) bots.add(p);
        return bots.isEmpty() ? null : bots.get(m.rng.nextInt(bots.size()));
    }
}
