package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Чат ботов «Тайны особняка» (работает у хозяина). Боты пишут как живые котики: строчными буквами, с опечатками,
 * смайликами и капсом, у каждого свой характер (паникёр, всезнайка, молчун, шутник, добряк). Они понимают простые
 * фразы игроков по ключевым словам и именам: обвинения, «кто злодей?», «где ты?», «пошли вместе», «у кого водомёт?»,
 * «помогите!», приветствия и шутки, — и не только отвечают, но и действуют: следят за обвинённым, идут следом, бегут
 * на помощь. Злодей-бот врёт: сваливает на невинных, придумывает алиби. Выбывшие болтают только с выбывшими.
 */
final class MysteryTalk {
    private final MysteryGame g;
    private final MysteryBot[] bots;
    private final Random rnd;
    private int seenChat;
    private int seenFeed;
    private int lastPhase = -1;
    private boolean wasDark;
    private float clock;
    private float globalCd;
    private float idleT = 18;
    private final float[] cd = new float[MysteryGame.MAX];
    private final List<Pending> pending = new ArrayList<>();
    /** Кто кого обвинял и когда (чтобы потом верить или нет). */
    private final List<float[]> accusations = new ArrayList<>();

    private static final class Pending {
        int bot;
        String text;
        float at;
        boolean ghostOnly;
        boolean alive;
    }

    MysteryTalk(MysteryGame g, MysteryBot[] bots, long seed) {
        this.g = g;
        this.bots = bots;
        this.rnd = new Random(seed ^ 0x5EED);
    }

    static boolean en() {
        return Tr.isEnglish();
    }

    // ------------------------------------------------------------------ главный цикл
    void tick(float dt) {
        clock += dt;
        globalCd -= dt;
        for (int i = 0; i < cd.length; i++) {
            cd[i] -= dt;
        }
        if (g.phase != lastPhase) {
            onPhase(g.phase);
            lastPhase = g.phase;
        }
        boolean dark = g.blackoutT > 0;
        if (dark && !wasDark) {
            chorus(DARK, 2, 0.5F);
        }
        wasDark = dark;
        for (MysteryGame.Feed f : g.feed) {
            if (f.id > seenFeed) {
                seenFeed = f.id;
                onFeed(f);
            }
        }
        for (MysteryGame.Chat c : g.chat) {
            if (c.id > seenChat) {
                seenChat = c.id;
                onChat(c);
            }
        }
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryBot b = bot(i);
            if (b != null && !b.news.isEmpty() && cd[i] < 2) {
                onNews(i, b, b.news.poll());
            }
        }
        if (g.phase == MysteryGame.PLAY) {
            idleT -= dt;
            if (idleT <= 0) {
                idleT = 22 + rnd.nextFloat() * 30;
                idleChat();
            }
        }
        // отправить созревшие сообщения
        for (int k = pending.size() - 1; k >= 0; k--) {
            Pending p = pending.get(k);
            MysteryGame.Player pl = g.players[p.bot];
            if (!pl.here || !pl.bot) {
                pending.remove(k);
                continue;
            }
            if (clock >= p.at) {
                pending.remove(k);
                if (p.ghostOnly && pl.alive && g.phase == MysteryGame.PLAY || p.alive && !pl.alive && g.phase == MysteryGame.PLAY) {
                    continue;   // успели выбить, пока печатал — живая реплика уже не к месту
                }
                g.say(p.bot, p.text);
            } else {
                pl.chatT = Math.max(pl.chatT, 0.3F);   // «печатает…»
            }
        }
    }

    private MysteryBot bot(int i) {
        return i >= 0 && i < bots.length && bots[i] != null && g.players[i].here && g.players[i].bot ? bots[i] : null;
    }

    // ------------------------------------------------------------------ события
    private void onPhase(int phase) {
        if (phase == MysteryGame.ROLES || phase == MysteryGame.PLAY && lastPhase == MysteryGame.END) {
            pending.clear();
            accusations.clear();
            chorus(g.mode == MysteryGame.M_FIGHT ? FIGHT_START : g.mode == MysteryGame.M_HIDE ? HIDE_START
                    : g.mode == MysteryGame.M_HOT ? HOT_START : START, 1 + rnd.nextInt(2), 1.2F);
            if (g.mode == MysteryGame.M_HIDE) {
                // ищущий считает вслух
                for (int i = 0; i < MysteryGame.MAX; i++) {
                    if (bot(i) != null && g.players[i].role == MysteryGame.KILLER && rnd.nextFloat() < 0.7F) {
                        queue(i, fill(pick(SEEK_COUNT), -1, -1, -1, bots[i]), 2.0F, false);
                    }
                }
            }
        } else if (phase == MysteryGame.END && g.party()) {
            pending.clear();
            for (int i = 0; i < MysteryGame.MAX; i++) {
                MysteryBot b = bot(i);
                if (b == null || rnd.nextFloat() > 0.6F) {
                    continue;
                }
                MysteryGame.Player p = g.players[i];
                String[][] pool;
                if (g.mode == MysteryGame.M_HIDE) {
                    pool = g.won(i) ? (p.role == MysteryGame.KILLER ? HIDE_SEEK_WIN : HIDE_HIDE_WIN) : END_LOSE;
                } else {
                    pool = g.won(i) ? (g.champ == i ? CHAMP : END_WIN) : PARTY_LOSE;
                }
                queue(i, fill(pick(pool), g.champ, -1, -1, b), 1.0F + rnd.nextFloat() * 3, false);
            }
        } else if (phase == MysteryGame.END) {
            pending.clear();
            int k = -1;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (g.players[i].here && g.players[i].role == MysteryGame.KILLER) {
                    k = i;
                }
            }
            for (int i = 0; i < MysteryGame.MAX; i++) {
                MysteryBot b = bot(i);
                if (b == null || rnd.nextFloat() > 0.55F) {
                    continue;
                }
                MysteryGame.Player p = g.players[i];
                String[][] pool = p.role == MysteryGame.KILLER ? (g.won(i) ? END_KILLER_WIN : END_KILLER_LOSE) : g.won(i) ? END_WIN : END_LOSE;
                if (p.role != MysteryGame.KILLER && k >= 0 && b.prime(g) == k && rnd.nextFloat() < 0.6F) {
                    pool = END_KNEW;
                }
                queue(i, fill(pick(pool), k, -1, -1, b), 1.0F + rnd.nextFloat() * 3, false);
            }
        }
    }

    private void onFeed(MysteryGame.Feed f) {
        if (g.phase != MysteryGame.PLAY) {
            return;
        }
        if (g.party()) {
            partyFeed(f);
            return;
        }
        switch (f.type) {
            case MysteryGame.F_KNOCK -> {
                int v = f.a;
                // обвинения проверяются жизнью: выбитый — точно не злодей
                for (float[] a : accusations) {
                    if ((int) a[1] == v) {
                        trustAll((int) a[0], -18);
                    }
                }
                MysteryBot vb = bot(v);
                if (vb != null && rnd.nextFloat() < 0.8F) {
                    // выбитый пишет духам, кто это был
                    int by = g.players[v].knockedBy;
                    queue(v, fill(pick(by >= 0 ? GHOST_KNOCKED : GHOST_SAD), by, v, -1, vb), 1.5F + rnd.nextFloat() * 2, true);
                }
                if (rnd.nextFloat() < 0.75F) {
                    int s = someone(i -> i != v && g.players[i].alive && cd[i] < 0, true);
                    if (s >= 0) {
                        queue(s, fill(pick(KNOCKED), v, -1, -1, bots[s]), 1.2F + rnd.nextFloat() * 2.5F, false);
                    }
                }
            }
            case MysteryGame.F_SOAKED -> {
                for (float[] a : accusations) {
                    if ((int) a[1] == f.a) {
                        trustAll((int) a[0], 25);
                    }
                }
                chorus(CAUGHT, 1 + rnd.nextInt(2), 0.8F, f.a, f.b);
            }
            case MysteryGame.F_OOPS -> {
                trustAll(f.a, -30);
                chorus(OOPS, 1, 1.0F, f.a, f.b);
            }
            case MysteryGame.F_GUN_DROP -> chorus(GUN_DROP, 1, 1.0F);
            case MysteryGame.F_GUN_PICK -> {
                MysteryBot b = bot(f.a);
                if (b != null && b.persona != MysteryBot.P_QUIET && rnd.nextFloat() < 0.6F) {
                    queue(f.a, fill(pick(GUN_MINE), -1, -1, -1, b), 1.0F + rnd.nextFloat() * 2, false);
                }
            }
            case MysteryGame.F_HUNT -> chorus(HUNT, 1 + rnd.nextInt(2), 0.6F);
            case MysteryGame.F_SPRINKLER -> chorus(SPRINKLER, 1, 1.0F);
            case MysteryGame.F_PEEL -> {
                MysteryBot b = bot(f.a);
                if (b != null && rnd.nextFloat() < 0.8F) {
                    queue(f.a, fill(pick(I_SLIPPED), -1, -1, -1, b), 1.6F + rnd.nextFloat(), false);
                } else {
                    chorus(LAUGH_AT, 1, 1.0F, f.a, -1);
                }
            }
            case MysteryGame.F_COIN_GUN -> {
                MysteryBot b = bot(f.a);
                if (b != null && b.persona == MysteryBot.P_JOKER && rnd.nextFloat() < 0.5F) {
                    queue(f.a, fill(pick(RICH), -1, -1, -1, b), 1.0F, false);
                }
            }
            default -> {
            }
        }
    }

    private void onNews(int i, MysteryBot b, int[] n) {
        if (g.phase != MysteryGame.PLAY || !g.players[i].alive) {
            return;
        }
        if (g.party() && n[0] != MysteryBot.N_CATNIP && n[0] != MysteryBot.N_FISH && n[0] != MysteryBot.N_SLIPPED) {
            return;   // в весёлых режимах некого разоблачать
        }
        MysteryGame.Player p = g.players[i];
        switch (n[0]) {
            case MysteryBot.N_SAW_KNOCK -> {
                accuse(i, n[1]);
                queue(i, fill(pick(b.persona == MysteryBot.P_PANIC ? SAW_KNOCK_PANIC : SAW_KNOCK), n[1], n[2], -1, b), 0.6F + rnd.nextFloat() * 0.8F, false);
            }
            case MysteryBot.N_FOUND_BODY -> {
                int room = g.map.roomAt(p.b.lvl, p.b.x, p.b.z);
                int near = n[1];
                if (p.role == MysteryGame.KILLER) {
                    // злодей «нашёл тело» и подставляет того, кто рядом, или своего козла отпущения
                    int lie = near >= 0 && near != i && g.players[near].role != MysteryGame.KILLER ? near : b.lieTarget;
                    if (lie >= 0 && rnd.nextFloat() < 0.7F) {
                        accuse(i, lie);
                        queue(i, fill(pick(BODY_BLAME), lie, n[2], room, b), 1.5F + rnd.nextFloat() * 2, false);
                    }
                    return;
                }
                if (near >= 0 && near != i && b.sus(near) > 15 && rnd.nextFloat() < 0.6F) {
                    accuse(i, near);
                    queue(i, fill(pick(BODY_BLAME), near, n[2], room, b), 1.0F + rnd.nextFloat() * 1.5F, false);
                } else if (rnd.nextFloat() < 0.7F) {
                    queue(i, fill(pick(BODY), -1, n[2], room, b), 1.0F + rnd.nextFloat() * 1.5F, false);
                }
            }
            case MysteryBot.N_HEARD -> {
                if (rnd.nextFloat() < 0.5F && b.persona != MysteryBot.P_QUIET) {
                    queue(i, fill(pick(HEARD), n[1], -1, n[2], b), 0.8F + rnd.nextFloat(), false);
                }
            }
            case MysteryBot.N_SNEEZE_SAW -> {
                accuse(i, n[1]);
                queue(i, fill(pick(SNEEZE_SAW), n[1], -1, -1, b), 0.5F + rnd.nextFloat(), false);
            }
            case MysteryBot.N_SNEEZE_HEARD -> {
                if (rnd.nextFloat() < 0.6F) {
                    queue(i, fill(pick(SNEEZE_HEARD), -1, -1, n[2], b), 0.6F + rnd.nextFloat(), false);
                }
            }
            case MysteryBot.N_CATNIP -> queue(i, fill(pick(CATNIP), -1, -1, -1, b), 0.4F, false);
            case MysteryBot.N_FISH -> queue(i, fill(pick(FISH), -1, -1, -1, b), 0.4F, false);
            case MysteryBot.N_SAW_DISGUISE -> {
                accuse(i, n[1]);
                queue(i, fill(pick(DISGUISE), n[1], n[2], -1, b), 0.8F + rnd.nextFloat(), false);
            }
            default -> {
            }
        }
    }

    /** Время от времени кто-нибудь просто болтает (где он, что делает, как ему страшно). */
    private void idleChat() {
        if (g.party()) {
            partyIdle();
            return;
        }
        int s = someone(i -> g.players[i].alive && cd[i] < 0 && bots[i].persona != MysteryBot.P_QUIET, false);
        if (s < 0) {
            // выбывшие болтают между собой
            int d = someone(i -> !g.players[i].alive && cd[i] < 0, false);
            if (d >= 0) {
                queue(d, fill(pick(GHOST_IDLE), -1, -1, -1, bots[d]), 0.5F, true);
            }
            return;
        }
        MysteryBot b = bots[s];
        MysteryGame.Player p = g.players[s];
        int room = g.map.roomAt(p.b.lvl, p.b.x, p.b.z);
        float r = rnd.nextFloat();
        if (p.role == MysteryGame.KILLER && r < 0.35F && b.lieTarget >= 0) {
            accuse(s, b.lieTarget);
            queue(s, fill(pick(SUS_SOFT), b.lieTarget, -1, -1, b), 0.5F, false);
        } else if (p.role != MysteryGame.KILLER && b.prime(g) >= 0 && r < 0.4F) {
            int t = b.prime(g);
            queue(s, fill(pick(b.sus(t) > 200 ? SAW_IT : SUS_SOFT), t, -1, -1, b), 0.5F, false);
            accuse(s, t);
        } else if (r < 0.6F && room >= 0) {
            queue(s, fill(pick(p.inBox ? IN_BOX : WHERE_I_AM), -1, -1, room, b), 0.5F, false);
        } else {
            String[][] pool = switch (b.persona) {
                case MysteryBot.P_PANIC -> IDLE_PANIC;
                case MysteryBot.P_JOKER -> IDLE_JOKE;
                case MysteryBot.P_SMART -> IDLE_SMART;
                default -> IDLE;
            };
            queue(s, fill(pick(pool), -1, -1, room, b), 0.5F, false);
        }
    }

    // ------------------------------------------------------------------ весёлые режимы
    private void partyFeed(MysteryGame.Feed f) {
        switch (f.type) {
            case MysteryGame.F_KNOCK -> {
                MysteryBot vb = bot(f.a);
                if (vb != null && rnd.nextFloat() < 0.7F) {
                    queue(f.a, fill(pick(FIGHT_OUT), g.players[f.a].knockedBy, -1, -1, vb), 1.2F + rnd.nextFloat() * 2, true);
                }
                if (rnd.nextFloat() < 0.5F) {
                    chorus(FIGHT_KNOCK, 1, 1.0F, f.a, -1);
                }
            }
            case MysteryGame.F_FOUND -> {
                MysteryBot vb = bot(f.a);
                if (vb != null && rnd.nextFloat() < 0.75F) {
                    queue(f.a, fill(pick(I_WAS_FOUND), f.b, -1, -1, vb), 1.0F + rnd.nextFloat() * 1.5F, false);
                }
                MysteryBot sb = bot(f.b);
                if (sb != null && rnd.nextFloat() < 0.5F) {
                    queue(f.b, fill(pick(GOTCHA), f.a, -1, -1, sb), 0.6F + rnd.nextFloat(), false);
                }
            }
            case MysteryGame.F_BOOM -> {
                MysteryBot vb = bot(f.a);
                if (vb != null && rnd.nextFloat() < 0.8F) {
                    queue(f.a, fill(pick(BOOM_ME), f.b, -1, -1, vb), 1.0F + rnd.nextFloat() * 1.5F, true);
                }
                chorus(BOOM_SEEN, 1 + (rnd.nextFloat() < 0.3F ? 1 : 0), 0.8F, f.a, -1);
            }
            case MysteryGame.F_HOT -> {
                MysteryBot hb = bot(f.a);
                if (hb != null && rnd.nextFloat() < 0.6F) {
                    queue(f.a, fill(pick(HOT_MINE), -1, -1, -1, hb), 0.5F, false);
                } else if (rnd.nextFloat() < 0.5F) {
                    chorus(HOT_RUN, 1, 0.6F, f.a, -1);
                }
            }
            case MysteryGame.F_TAUNT -> {
                if (rnd.nextFloat() < 0.35F) {
                    int s = someone(i -> g.players[i].alive && cd[i] < 0 && g.players[i].role != MysteryGame.KILLER, false);
                    if (s >= 0) {
                        queue(s, fill(pick(TAUNT), -1, -1, -1, bots[s]), 0.6F, false);
                    }
                }
            }
            case MysteryGame.F_PEEL -> chorus(LAUGH_AT, 1, 1.0F, f.a, -1);
            default -> {
            }
        }
    }

    private void partyIdle() {
        int s = someone(i -> g.players[i].alive && cd[i] < 0 && bots[i].persona != MysteryBot.P_QUIET, false);
        if (s < 0) {
            int d = someone(i -> !g.players[i].alive && cd[i] < 0, false);
            if (d >= 0) {
                queue(d, fill(pick(GHOST_IDLE), -1, -1, -1, bots[d]), 0.5F, true);
            }
            return;
        }
        MysteryGame.Player p = g.players[s];
        String[][] pool = switch (g.mode) {
            case MysteryGame.M_FIGHT -> p.lives <= 1 ? FIGHT_LOW : FIGHT_IDLE;
            case MysteryGame.M_HIDE -> p.role == MysteryGame.KILLER ? SEEK_IDLE : p.prop > 0 ? PROP_IDLE : HIDE_IDLE;
            default -> g.hot == s ? HOT_MINE : HOT_IDLE;
        };
        if (g.mode == MysteryGame.M_HIDE && g.counting()) {
            return;
        }
        queue(s, fill(pick(pool), g.hot, -1, -1, bots[s]), 0.5F, false);
    }

    // ------------------------------------------------------------------ понимание чата
    static final int I_ACCUSE = 1;
    static final int I_WHO = 2;
    static final int I_WHERE = 3;
    static final int I_FOLLOW = 4;
    static final int I_GUN = 5;
    static final int I_HELP = 6;
    static final int I_GREET = 7;
    static final int I_LAUGH = 8;
    static final int I_MEOW = 9;
    static final int I_DENY = 10;
    static final int I_ARE_YOU = 11;
    static final int I_BOT = 12;
    static final int I_THANKS = 13;
    static final int I_RUDE = 14;
    static final int I_QUESTION = 15;
    static final int I_WHERE_IS = 16;
    static final int I_CLAIM_DET = 17;
    static final int I_BYE = 18;

    /** Разбор фразы: намерение, кого упомянули, к кому обращаются. */
    static final class Parse {
        int intent;
        final List<Integer> names = new ArrayList<>();
        int addressed = -1;
        boolean plural;
    }

    Parse parse(int from, String text) {
        Parse r = new Parse();
        String s = norm(text);
        String[] tok = s.split("[^\\p{L}\\p{N}]+");
        int[] at = new int[MysteryGame.MAX];
        java.util.Arrays.fill(at, -1);
        for (int j = 0; j < MysteryGame.MAX; j++) {
            MysteryGame.Player q = g.players[j];
            if (!q.here || j == from) {
                continue;
            }
            String full = stem(q.name, 99);
            String stem = stem(q.name, 0);
            // общий корень у двух имён (Guest1/Guest2) — тогда только полное имя
            for (int o = 0; o < MysteryGame.MAX; o++) {
                if (o != j && g.players[o].here && stem(g.players[o].name, 99).startsWith(stem)) {
                    stem = full;
                }
            }
            if (stem.length() < 3) {
                continue;
            }
            for (int k = 0; k < tok.length; k++) {
                if (tok[k].startsWith(stem)) {
                    at[j] = k;
                    break;
                }
            }
        }
        // по порядку в тексте; живые — вперёд (обвиняют живых, выбитые — это жертвы)
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < tok.length; k++) {
                for (int j = 0; j < MysteryGame.MAX; j++) {
                    if (at[j] == k && g.players[j].alive == (pass == 0) && !r.names.contains(j)) {
                        r.names.add(j);
                        if (k <= 1 && r.addressed < 0) {
                            r.addressed = j;
                        }
                    }
                }
            }
        }
        boolean q = text.contains("?");
        boolean you = has(tok, "ты", "тебя", "тебе", "you", "u", "ur");
        r.plural = has(tok, "вы", "все", "всем", "кто", "народ", "ребят", "ребята", "guys", "everyone", "anyone", "all", "yall");
        if (r.addressed < 0 && r.names.size() == 1 && (you || q)) {
            r.addressed = r.names.get(0);
        }
        // порядок важен: от конкретного к общему
        if (any(s, "у кого водомет", "у кого пистолет", "кто детектив", "у кого пушка", "кто с водометом", "who has the gun", "who has gun", "who is detective",
                "whos detective", "who's detective", "who is the detective", "where is the gun", "где водомет") || has(tok, "водомет", "gun", "detective", "детектив") && q) {
            r.intent = I_GUN;
        } else if (any(s, "я детектив", "im detective", "i am detective", "i'm detective", "im the detective", "i'm the detective", "у меня водомет", "i have the gun",
                "i have gun")) {
            r.intent = I_CLAIM_DET;
        } else if (any(s, "спасиб", "спс ", "thank", "thx")) {
            r.intent = I_THANKS;
        } else if (any(s, "помоги", "спасите", "спаси меня", "help", "меня ловят", "за мной гонятся", "он за мной", "убивают", "бьют меня", "chasing me", "save me", "сюда скорее",
                "на помощь")) {
            r.intent = I_HELP;
        } else if (any(s, "ты бот", "вы боты", "ты робот", "are you a bot", "are you bot", "r u a bot", "u a bot", "you are a bot", "ur a bot")) {
            r.intent = I_BOT;
        } else if (any(s, "ты злодей", "ты убийца", "ты маньяк", "это ты", "ты киллер", "are you the killer", "are you killer", "r u the killer", "is it you",
                "was it you", "you are the killer", "ты выбил")) {
            r.intent = r.names.isEmpty() && r.addressed < 0 ? I_ARE_YOU : I_ACCUSE;
            if (r.intent == I_ACCUSE && r.addressed >= 0 && !r.names.contains(r.addressed)) {
                r.names.add(0, r.addressed);
            }
        } else if (any(s, "не я", "я не злодей", "я не убийца", "это не я", "not me", "i'm not", "im not", "i am not", "wasnt me", "wasn't me", "не виноват")) {
            r.intent = I_DENY;
        } else if (!r.names.isEmpty() && any(s, "злод", "убий", "маньяк", "киллер", "подозр", "странн", "это он", "это она", "он выбил", "она выбила", "видел как",
                "видела как", "не верьте", "стреляй", "облей", "лови", "killer", "murder", "sus", "it's", "its", "kill", "shoot", "suspicious", "liar", "врет", "врёт",
                "предател", "imposter", "impostor", "это ", "it was", "рядом был", "у тела", "near the body")
                || !r.names.isEmpty() && tok.length <= 3 && text.contains("!")) {
            r.intent = I_ACCUSE;
        } else if (any(s, "кто злодей", "кто убийца", "кто маньяк", "кто это", "кто что видел", "что видели", "кто видел", "кого подозр", "кто подозр", "who is the killer",
                "who's the killer", "whos the killer", "who is killer", "who did", "anyone see", "who was it", "who killer", "кто киллер", "who is it", "кто выбил")) {
            r.intent = I_WHO;
        } else if (!r.names.isEmpty() && !you && any(s, "где ", "where is", "where's", "wheres", "кто видел", "видел ли")) {
            r.intent = I_WHERE_IS;
        } else if (any(s, "где ты", "ты где", "где вы", "вы где", "where are you", "where r u", "where are u", "where u at", "where you", "где все")) {
            r.intent = I_WHERE;
        } else if (any(s, "пошли", "пойдем", "пойдём", "за мной", "идем вместе", "идём вместе", "иди сюда", "иди ко мне", "со мной", "follow", "come with", "come here",
                "come to me", "lets go", "let's go", "давай вместе", "го вместе", "го со мной")) {
            r.intent = I_FOLLOW;
        } else if (has(tok, "мяу", "мяяу", "мур", "мрр", "meow", "mew", "nya", "мяв", "purr")) {
            r.intent = I_MEOW;
        } else if (any(s, "пока", "bye", "я пошел", "gtg", "ухожу")) {
            r.intent = I_BYE;
        } else if (any(s, "привет", "прив", "здаров", "здрав", "хай", "ку ", "салам", "hello", "hi ", "hey", "yo ", "sup") || s.equals("hi") || s.equals("ку")
                || s.equals("yo")) {
            r.intent = I_GREET;
        } else if (has(tok, "лол", "ору", "кек", "lol", "xd", "хд", "lmao", "rofl") || any(s, "ахах", "хаха", "haha", "hahа", ")))")) {
            r.intent = I_LAUGH;
        } else if (any(s, "дурак", "тупой", "нуб", "лох", "idiot", "noob", "stupid", "dumb", "бесишь")) {
            r.intent = I_RUDE;
        } else if (q) {
            r.intent = I_QUESTION;
        }
        return r;
    }

    private void onChat(MysteryGame.Chat c) {
        int from = c.from;
        if (from < 0 || from >= MysteryGame.MAX || !g.players[from].here) {
            return;
        }
        boolean fromBot = g.players[from].bot;
        Parse r = parse(from, c.text);
        if (r.intent == 0) {
            return;
        }
        // бот на бота отвечает редко (иначе бесконечная болтовня), на людей — почти всегда
        if (fromBot && rnd.nextFloat() > 0.35F) {
            if (r.intent == I_ACCUSE && !r.names.isEmpty()) {
                believe(from, r.names.get(0), 0.6F);
            }
            return;
        }
        if (c.ghost) {
            ghostReply(from, r);
            return;
        }
        if (g.phase == MysteryGame.END) {
            if (r.intent == I_GREET || r.intent == I_LAUGH || r.intent == I_THANKS || r.intent == I_BYE || r.intent == I_MEOW) {
                int s = responder(r, from, false);
                if (s >= 0) {
                    queue(s, fill(pick(r.intent == I_MEOW ? MEOW : r.intent == I_LAUGH ? LAUGH : r.intent == I_BYE ? BYE : END_WIN), from, -1, -1, bots[s]), 0, false);
                }
            }
            return;
        }
        switch (r.intent) {
            case I_ACCUSE -> onAccuse(from, r);
            case I_WHO -> {
                int n = 1 + (rnd.nextFloat() < 0.5F ? 1 : 0);
                for (int k = 0; k < n; k++) {
                    int s = responder(r, from, true);
                    if (s < 0) {
                        break;
                    }
                    MysteryBot b = bots[s];
                    int t = b.prime(g);
                    if (t == from && g.players[s].role != MysteryGame.KILLER && b.sus(t) < 200) {
                        t = -1;   // в лицо не обвиняют без уверенности
                    }
                    String[][] pool = t < 0 ? WHO_NONE : b.sus(t) > 200 ? SAW_IT : g.players[s].role == MysteryGame.KILLER ? WHO_LIE : SUS_SOFT;
                    if (t >= 0) {
                        accuse(s, t);
                    }
                    queue(s, fill(pick(pool), t, -1, t >= 0 ? b.lastSeenRoom(g, t) : -1, b), k * 1.5F, false);
                }
            }
            case I_WHERE -> {
                int s = r.addressed >= 0 && bot(r.addressed) != null ? r.addressed : responder(r, from, false);
                if (s >= 0 && g.players[s].alive) {
                    MysteryGame.Player p = g.players[s];
                    int room = g.map.roomAt(p.b.lvl, p.b.x, p.b.z);
                    if (p.role == MysteryGame.KILLER && rnd.nextFloat() < 0.6F) {
                        room = rnd.nextInt(g.map.rooms.size());   // ложное алиби
                    }
                    String[][] pool = p.inBox ? IN_BOX : bots[s].persona == MysteryBot.P_QUIET && rnd.nextFloat() < 0.5F ? WHERE_SECRET : WHERE_I_AM;
                    queue(s, fill(pick(pool), -1, -1, room, bots[s]), 0, false);
                }
            }
            case I_WHERE_IS -> {
                int t = r.names.get(0);
                int best = -1;
                float ago = 40;
                for (int i = 0; i < MysteryGame.MAX; i++) {
                    MysteryBot b = bot(i);
                    if (b != null && i != t && g.players[i].alive && b.lastSeenAgo(t) < ago) {
                        ago = b.lastSeenAgo(t);
                        best = i;
                    }
                }
                if (best >= 0) {
                    MysteryBot b = bots[best];
                    queue(best, fill(pick(b.sees(t) ? SEE_HIM_NOW : SAW_HIM), t, -1, b.lastSeenRoom(g, t), b), 0, false);
                } else {
                    int s = responder(r, from, false);
                    if (s >= 0) {
                        queue(s, fill(pick(DUNNO_WHERE), t, -1, -1, bots[s]), 0, false);
                    }
                }
                if (bot(t) != null && g.players[t].alive && rnd.nextFloat() < 0.6F) {
                    MysteryGame.Player p = g.players[t];
                    queue(t, fill(pick(WHERE_I_AM), -1, -1, g.map.roomAt(p.b.lvl, p.b.x, p.b.z), bots[t]), 1.5F, false);
                }
            }
            case I_FOLLOW -> {
                int s = r.addressed >= 0 && bot(r.addressed) != null ? r.addressed : nearestBot(from, 14);
                if (s >= 0 && g.players[s].alive) {
                    MysteryBot b = bots[s];
                    boolean killerBot = g.players[s].role == MysteryGame.KILLER;
                    if (!killerBot && (b.sus(from) > 40 || b.trust[from] < 30)) {
                        queue(s, fill(pick(FOLLOW_NO), from, -1, -1, b), 0, false);
                    } else if (b.followCmd(g, from, 25)) {
                        queue(s, fill(pick(killerBot ? FOLLOW_EVIL : FOLLOW_OK), from, -1, -1, b), 0, false);
                    }
                }
            }
            case I_GUN -> {
                int det = -1;
                for (int i = 0; i < MysteryGame.MAX; i++) {
                    if (g.players[i].here && g.players[i].alive && g.players[i].armed()) {
                        det = i;
                    }
                }
                MysteryBot db = bot(det);
                if (db != null && rnd.nextFloat() < (db.trust[from] > 55 && db.persona != MysteryBot.P_SMART ? 0.6F : 0.2F)) {
                    queue(det, fill(pick(GUN_ME), from, -1, -1, db), 0, false);
                } else {
                    int s = responder(r, from, false);
                    if (s >= 0 && s != det) {
                        MysteryBot b = bots[s];
                        boolean saw = det >= 0 && b.lastSeenAgo(det) < 30 && g.players[det].gun;
                        if (g.players[s].role == MysteryGame.KILLER && b.lieTarget >= 0 && rnd.nextFloat() < 0.5F) {
                            queue(s, fill(pick(GUN_SAW), b.lieTarget, -1, -1, b), 0, false);
                        } else {
                            queue(s, fill(pick(saw ? GUN_SAW : GUN_DUNNO), det, -1, -1, b), 0, false);
                        }
                    } else if (det == s && s >= 0) {
                        queue(s, fill(pick(GUN_DUNNO), -1, -1, -1, bots[s]), 0, false);
                    }
                }
            }
            case I_CLAIM_DET -> {
                for (int i = 0; i < MysteryGame.MAX; i++) {
                    MysteryBot b = bot(i);
                    if (b != null) {
                        boolean liar = g.players[i].armed() && i != from || b.lastSeenAgo(from) < 10 && !g.players[from].armed() && b.sees(from);
                        b.trust[from] += liar ? -15 : 6;
                        if (liar) {
                            b.suspicion[from] += 25;
                        }
                    }
                }
                int s = responder(r, from, false);
                if (s >= 0) {
                    boolean doubt = bots[s].trust[from] < 45 || g.players[s].armed();
                    queue(s, fill(pick(doubt ? CLAIM_DOUBT : CLAIM_OK), from, -1, -1, bots[s]), 0, false);
                }
            }
            case I_HELP -> {
                MysteryGame.Player hp = g.players[from];
                int helped = 0;
                for (int i = 0; i < MysteryGame.MAX && helped < 2; i++) {
                    MysteryBot b = bot(i);
                    MysteryGame.Player p = g.players[i];
                    if (b == null || !p.alive || i == from || p.b.lvl != hp.b.lvl || Math.hypot(p.b.x - hp.b.x, p.b.z - hp.b.z) > 22) {
                        continue;
                    }
                    if (b.goLook(g, hp.b.lvl, hp.b.x, hp.b.z, b.brave(g))) {
                        helped++;
                        queue(i, fill(pick(HELP_GO), from, -1, -1, b), 0, false);
                    } else if (cd[i] < 0 && rnd.nextFloat() < 0.4F) {
                        queue(i, fill(pick(HELP_SCARED), from, -1, -1, b), 0, false);
                    }
                }
                if (helped == 0) {
                    int s = responder(r, from, false);
                    if (s >= 0) {
                        queue(s, fill(pick(HELP_WHERE), from, -1, -1, bots[s]), 0, false);
                    }
                }
            }
            case I_DENY -> {
                int s = responder(r, from, false);
                if (s >= 0) {
                    MysteryBot b = bots[s];
                    queue(s, fill(pick(b.sus(from) > 60 ? DENY_NO : DENY_OK), from, -1, -1, b), 0, false);
                }
            }
            case I_ARE_YOU -> {
                int s = r.addressed >= 0 && bot(r.addressed) != null ? r.addressed : responder(r, from, false);
                if (s >= 0) {
                    MysteryBot b = bots[s];
                    if (g.players[s].role == MysteryGame.KILLER && b.lieTarget >= 0 && rnd.nextFloat() < 0.5F) {
                        accuse(s, b.lieTarget);
                        queue(s, fill(pick(DEFLECT), b.lieTarget, -1, -1, b), 0, false);
                    } else {
                        queue(s, fill(pick(NOT_ME), from, -1, -1, b), 0, false);
                    }
                    b.trust[from] -= 3;
                }
            }
            case I_BOT -> reply(r, from, BOT_ME);
            case I_GREET -> {
                int n = 1 + (rnd.nextFloat() < 0.4F ? 1 : 0);
                for (int k = 0; k < n; k++) {
                    reply(r, from, GREET);
                }
            }
            case I_LAUGH -> {
                if (rnd.nextFloat() < 0.5F) {
                    reply(r, from, LAUGH);
                }
            }
            case I_MEOW -> {
                int s = reply(r, from, MEOW);
                if (s >= 0 && g.players[s].alive) {
                    g.players[s].wantEmote = 0;
                }
            }
            case I_THANKS -> reply(r, from, WELCOME);
            case I_BYE -> reply(r, from, BYE);
            case I_RUDE -> {
                int s = reply(r, from, RUDE_BACK);
                if (s >= 0) {
                    bots[s].trust[from] -= 8;
                }
            }
            case I_QUESTION -> {
                if (r.addressed >= 0 || rnd.nextFloat() < 0.4F) {
                    reply(r, from, DUNNO);
                }
            }
            default -> {
            }
        }
    }

    private int reply(Parse r, int from, String[][] pool) {
        int s = r.addressed >= 0 && bot(r.addressed) != null ? r.addressed : responder(r, from, false);
        if (s >= 0) {
            queue(s, fill(pick(pool), from, -1, -1, bots[s]), 0, false);
        }
        return s;
    }

    /** Обвинение: обвинённый спорит, остальные верят или нет — и это влияет на их поступки. */
    private void onAccuse(int from, Parse r) {
        int t = r.names.get(0);
        if (t == from) {
            return;
        }
        accuse(from, t);
        int answered = 0;
        // сам обвинённый
        MysteryBot tb = bot(t);
        if (tb != null && g.players[t].alive) {
            tb.trust[from] -= 15;
            boolean killer = g.players[t].role == MysteryGame.KILLER;
            if (killer && tb.lieTarget >= 0 && tb.lieTarget != t && rnd.nextFloat() < 0.5F) {
                int x = tb.lieTarget == from ? from : tb.lieTarget;
                accuse(t, x);
                queue(t, fill(pick(x == from ? COUNTER : DEFLECT), x, from, -1, tb), 0, false);
            } else {
                queue(t, fill(pick(tb.persona == MysteryBot.P_PANIC ? ACCUSED_PANIC : tb.persona == MysteryBot.P_JOKER ? ACCUSED_JOKE : ACCUSED), from, -1, -1, tb), 0,
                        false);
            }
            answered++;
        }
        believe(from, t, 1.0F);
        // кто-то из остальных высказывается
        for (int k = 0; k < 2 && answered < 2; k++) {
            int s = someone(i -> i != t && i != from && g.players[i].alive && cd[i] < 1, true);
            if (s < 0) {
                break;
            }
            MysteryBot b = bots[s];
            boolean killer = g.players[s].role == MysteryGame.KILLER;
            String[][] pool;
            if (killer) {
                pool = g.players[t].role == MysteryGame.KILLER ? DEFEND : AGREE;   // злодей подливает масла или выгораживает напарника
            } else if (b.sus(t) > 200) {
                pool = AGREE_SAW;
            } else if (b.sus(from) > 200) {
                pool = DONT_BELIEVE_KILLER;
            } else if (b.trust[from] < 35) {
                pool = DOUBT;
            } else if (b.lastSeenAgo(t) < 15 && b.sus(t) < 10 && rnd.nextFloat() < 0.5F) {
                pool = ALIBI;
            } else {
                pool = b.sus(t) > 30 ? AGREE : rnd.nextFloat() < 0.5F ? HMM : DOUBT;
            }
            queue(s, fill(pick(pool), t, from, b.lastSeenRoom(g, t), b), k * 1.2F, false);
            answered++;
        }
    }

    /** Боты учитывают обвинение: насколько верят говорящему. */
    private void believe(int from, int t, float k) {
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryBot b = bot(i);
            if (b == null || i == t || i == from || g.players[i].role == MysteryGame.KILLER) {
                continue;
            }
            float tr = Math.max(0, Math.min(100, b.trust[from])) / 50.0F;
            if (b.sus(from) > 200) {
                tr = 0;
            }
            b.suspicion[t] += 22 * tr * k * (b.persona == MysteryBot.P_SMART ? 0.7F : b.persona == MysteryBot.P_PANIC ? 1.3F : 1.0F);
        }
    }

    private void accuse(int from, int t) {
        if (t < 0) {
            return;
        }
        accusations.add(new float[] {from, t, clock});
        if (accusations.size() > 30) {
            accusations.remove(0);
        }
        g.players[t].accused++;
    }

    private void trustAll(int who, float d) {
        if (who < 0) {
            return;
        }
        for (MysteryBot b : bots) {
            if (b != null) {
                b.trust[who] = Math.max(0, Math.min(100, b.trust[who] + d));
            }
        }
    }

    private void ghostReply(int from, Parse r) {
        int s = someone(i -> !g.players[i].alive && cd[i] < 1, true);
        if (s < 0) {
            return;
        }
        if (r.intent == I_WHO || r.intent == I_ACCUSE) {
            int k = -1;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (g.players[i].here && g.players[i].role == MysteryGame.KILLER && g.players[i].alive) {
                    k = i;
                }
            }
            queue(s, fill(pick(GHOST_KNOW), k, -1, -1, bots[s]), 0, true);
        } else {
            queue(s, fill(pick(r.intent == I_GREET ? GREET : r.intent == I_LAUGH ? LAUGH : GHOST_IDLE), from, -1, -1, bots[s]), 0, true);
        }
    }

    // ------------------------------------------------------------------ кто ответит
    private interface Pick {
        boolean ok(int i);
    }

    private int someone(Pick f, boolean chatty) {
        int n = 0;
        int best = -1;
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryBot b = bot(i);
            if (b == null || !f.ok(i)) {
                continue;
            }
            if (chatty && b.persona == MysteryBot.P_QUIET && rnd.nextFloat() < 0.6F) {
                continue;
            }
            n++;
            if (rnd.nextInt(n) == 0) {
                best = i;
            }
        }
        return best;
    }

    /** Ответчик: живые боты, ближе к говорящему — охотнее (слышат «вживую»). */
    private int responder(Parse r, int from, boolean question) {
        MysteryGame.Player fp = g.players[from];
        int best = -1;
        float bs = -1e9F;
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryBot b = bot(i);
            if (b == null || i == from || !g.players[i].alive || cd[i] > 2) {
                continue;
            }
            MysteryGame.Player p = g.players[i];
            float d = (float) Math.hypot(p.b.x - fp.b.x, p.b.z - fp.b.z) + (p.b.lvl != fp.b.lvl ? 15 : 0);
            float score = -d * 0.3F + rnd.nextFloat() * 8 - Math.max(0, cd[i]) * 3 + (b.persona == MysteryBot.P_QUIET ? -6 : 0)
                    + (question && b.persona == MysteryBot.P_SMART ? 4 : 0) + (b.sees(from) ? 3 : 0);
            if (score > bs) {
                bs = score;
                best = i;
            }
        }
        return best;
    }

    private int nearestBot(int from, float max) {
        MysteryGame.Player fp = g.players[from];
        int best = -1;
        float bd = max;
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryBot b = bot(i);
            MysteryGame.Player p = g.players[i];
            if (b == null || i == from || !p.alive || p.b.lvl != fp.b.lvl) {
                continue;
            }
            float d = (float) Math.hypot(p.b.x - fp.b.x, p.b.z - fp.b.z);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void chorus(String[][] pool, int n, float delay) {
        chorus(pool, n, delay, -1, -1);
    }

    private void chorus(String[][] pool, int n, float delay, int a, int b) {
        for (int k = 0; k < n; k++) {
            int s = someone(i -> g.players[i].alive && cd[i] < 0 && i != a && i != b, true);
            if (s < 0) {
                return;
            }
            queue(s, fill(pick(pool), a, b, -1, bots[s]), delay + k * (0.8F + rnd.nextFloat()), false);
        }
    }

    /** Есть ли в тексте имя как отдельное слово (с любым окончанием: «Пончик», «Пончика»). */
    private static boolean mentions(String text, String name) {
        if (name == null || name.length() < 2) {
            return false;
        }
        String t = text.toLowerCase();
        String n = name.toLowerCase();
        int i = t.indexOf(n);
        while (i >= 0) {
            boolean startOk = i == 0 || !Character.isLetterOrDigit(t.charAt(i - 1));
            if (startOk) {
                return true;
            }
            i = t.indexOf(n, i + 1);
        }
        return false;
    }

    private void queue(int bot, String text, float extra, boolean ghostOnly) {
        if (text == null || text.isEmpty() || bot(bot) == null) {
            return;
        }
        // котик не говорит о себе в третьем лице («рядом был Пончик» от самого Пончика),
        // а переодетый злодей — о том, чью шкуру надел (в чате он подписан чужим именем)
        MysteryGame.Player sp = g.players[bot];
        if (mentions(text, sp.name) || sp.disguise >= 0 && sp.disguise < MysteryGame.MAX && mentions(text, g.players[sp.disguise].name)) {
            return;
        }
        for (Pending p : pending) {
            if (p.bot == bot) {
                return;   // уже что-то печатает
            }
        }
        MysteryBot b = bots[bot];
        float speed = b.persona == MysteryBot.P_PANIC ? 0.035F : b.persona == MysteryBot.P_SMART ? 0.05F : 0.06F;
        float delay = 0.7F + rnd.nextFloat() * 1.1F + text.length() * speed + extra;
        delay = Math.max(delay, globalCd + 0.4F);
        globalCd = Math.max(globalCd, delay - 0.5F);
        Pending p = new Pending();
        p.bot = bot;
        p.text = text;
        p.at = clock + delay;
        p.ghostOnly = ghostOnly;
        p.alive = g.players[bot].alive;
        pending.add(p);
        cd[bot] = delay + (b.persona == MysteryBot.P_QUIET ? 14 : 5) + rnd.nextFloat() * 4;
    }

    // ------------------------------------------------------------------ текст «как у живых»
    private String[] pick(String[][] pool) {
        return pool[rnd.nextInt(pool.length)];
    }

    /** Подставить имена ({A}, {B}, {Aa} — винительный), комнату ({R}) и очеловечить. */
    String fill(String[] pair, int a, int b, int room, MysteryBot bot) {
        boolean en = en();
        String s = en ? pair[1] : pair[0];
        if ((s.contains("{A") && a < 0) || (s.contains("{B") && b < 0) || (s.contains("{R}") && room < -1)) {
            // нет данных для шаблона — заменить нейтральной фразой
            String[] alt = pick(DUNNO);
            s = en ? alt[1] : alt[0];
        }
        s = human(s, bot);
        if (a >= 0) {
            String n = g.players[a].name;
            s = s.replace("{Aa}", acc(n)).replace("{AA}", n.toUpperCase(Locale.ROOT)).replace("{A}", n);
        }
        if (b >= 0) {
            String n = g.players[b].name;
            s = s.replace("{Ba}", acc(n)).replace("{B}", n);
        }
        s = s.replace("{R}", roomPhrase(room));
        return s.length() > MysteryGame.CHAT_MAX ? s.substring(0, MysteryGame.CHAT_MAX) : s;
    }

    private String human(String s, MysteryBot b) {
        int persona = b == null ? MysteryBot.P_KIND : b.persona;
        boolean caps = s.equals(s.toUpperCase(Locale.ROOT)) && s.chars().anyMatch(Character::isLetter);
        if (!caps && rnd.nextFloat() < (persona == MysteryBot.P_SMART ? 0.3F : 0.8F)) {
            s = lowerOutsideTags(s);
        }
        float typo = switch (persona) {
            case MysteryBot.P_PANIC -> 0.3F;
            case MysteryBot.P_JOKER -> 0.15F;
            case MysteryBot.P_SMART -> 0.03F;
            default -> 0.1F;
        };
        if (rnd.nextFloat() < typo) {
            s = typo(s);
        }
        if (s.endsWith(".") && rnd.nextFloat() < 0.8F) {
            s = s.substring(0, s.length() - 1);
        }
        if (persona == MysteryBot.P_JOKER && rnd.nextFloat() < 0.25F && !caps) {
            s += en() ? " lol" : rnd.nextBoolean() ? ")))" : " лол";
        } else if (persona == MysteryBot.P_PANIC && rnd.nextFloat() < 0.3F) {
            s += "!!";
        } else if (persona == MysteryBot.P_KIND && rnd.nextFloat() < 0.25F && !caps) {
            s += " :)";
        }
        return s;
    }

    private static String lowerOutsideTags(String s) {
        StringBuilder b = new StringBuilder();
        boolean tag = false;
        for (char ch : s.toCharArray()) {
            if (ch == '{') {
                tag = true;
            }
            b.append(tag ? ch : Character.toLowerCase(ch));
            if (ch == '}') {
                tag = false;
            }
        }
        return b.toString();
    }

    /** Одна опечатка в длинном слове (не в именах-шаблонах). */
    private String typo(String s) {
        String[] words = s.split(" ");
        List<Integer> ok = new ArrayList<>();
        for (int i = 0; i < words.length; i++) {
            if (words[i].length() >= 5 && !words[i].contains("{") && words[i].chars().allMatch(Character::isLetter)) {
                ok.add(i);
            }
        }
        if (ok.isEmpty()) {
            return s;
        }
        int wi = ok.get(rnd.nextInt(ok.size()));
        StringBuilder w = new StringBuilder(words[wi]);
        int p = 1 + rnd.nextInt(w.length() - 2);
        switch (rnd.nextInt(3)) {
            case 0 -> {
                char c = w.charAt(p);
                w.setCharAt(p, w.charAt(p + 1));
                w.setCharAt(p + 1, c);
            }
            case 1 -> w.insert(p, w.charAt(p));
            default -> w.deleteCharAt(p);
        }
        words[wi] = w.toString();
        return String.join(" ", words);
    }

    /** Винительный падеж русского имени (Бублик → Бублика, Ириска → Ириску). Латиница — как есть. */
    static String acc(String n) {
        if (n.isEmpty() || en()) {
            return n;
        }
        char last = n.charAt(n.length() - 1);
        if (last < 0x0400 || last > 0x04FF) {
            return n;
        }
        String base = n.substring(0, n.length() - 1);
        return switch (Character.toLowerCase(last)) {
            case 'а' -> base + "у";
            case 'я' -> base + "ю";
            case 'й' -> base + "я";
            case 'ь', 'о', 'е', 'и', 'у', 'ы', 'э', 'ю' -> n;
            default -> n + "а";
        };
    }

    private static final String[][] ROOMS = {
            {"Кухня", "на кухне", "in the kitchen"}, {"Столовая", "в столовой", "in the dining room"}, {"Библиотека", "в библиотеке", "in the library"},
            {"Гостиная", "в гостиной", "in the living room"}, {"Холл", "в холле", "in the hall"}, {"Оранжерея", "в оранжерее", "in the greenhouse"},
            {"Детская спальня", "в детской", "in the nursery"}, {"Спальня хозяина", "в спальне хозяина", "in the master bedroom"},
            {"Ванная", "в ванной", "in the bathroom"}, {"Гостевая спальня", "в гостевой", "in the guest room"}, {"Галерея", "в галерее", "in the gallery"},
            {"Игровая", "в игровой", "in the playroom"}, {"Чердак", "на чердаке", "in the attic"}, {"Винный погреб", "в погребе", "in the wine cellar"},
            {"Котельная", "в котельной", "in the boiler room"}, {"Кладовая", "в кладовой", "in the storeroom"}, {"Тайная комната", "в тайной комнате", "in the secret room"},
            {"Маяк", "в маяке", "in the lighthouse"}, {"Подвал маяка", "в подвале маяка", "in the lighthouse cellar"}, {"Таверна", "в таверне", "in the tavern"},
            {"Комнаты таверны", "наверху в таверне", "upstairs in the tavern"}, {"Рыбацкий домик", "в домике рыбака", "in the fisher's hut"},
            {"Лавка", "в лавке", "in the shop"}, {"Лодочный сарай", "в лодочном сарае", "in the boathouse"},
            {"Пещера контрабандистов", "в пещере", "in the cave"}, {"Подземное озеро", "у подземного озера", "by the underground lake"},
            {"Сокровищница", "в сокровищнице", "in the treasure room"}, {"Деревня", "в деревне", "in the village"}, {"Лес", "в лесу", "in the woods"},
            {"Пляж", "на пляже", "on the beach"}, {"Причал", "на причале", "on the pier"}, {"Утёс", "на утёсе", "on the cliff"}};

    String roomPhrase(int room) {
        boolean en = en();
        if (room < 0 || room >= g.map.rooms.size()) {
            return g.map.id != 0 ? (en ? "on the island" : "на острове") : en ? "outside" : "во дворе";
        }
        String name = g.map.rooms.get(room).name;
        for (String[] r : ROOMS) {
            if (r[0].equals(name)) {
                return en ? r[2] : r[1];
            }
        }
        return en ? "somewhere" : "где-то тут";
    }

    static String norm(String s) {
        return " " + s.toLowerCase(Locale.ROOT).replace('ё', 'е').replace("’", "'") + " ";
    }

    /** Корень имени для поиска в тексте (Пончик → «понч»: подходит «пончика», «пончику»); full ≥ длины — всё имя. */
    static String stem(String name, int full) {
        String n = name.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
        int sp = n.indexOf(' ');
        if (sp > 0) {
            n = n.substring(0, sp);
        }
        int len = n.length() <= 4 || full >= n.length() ? n.length() : Math.max(4, n.length() - 2);
        return n.substring(0, len);
    }

    private static boolean has(String[] tok, String... words) {
        for (String t : tok) {
            for (String w : words) {
                if (t.equals(w)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean any(String s, String... parts) {
        for (String p : parts) {
            if (s.contains(p)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ фразы (русский, английский)
    static final String[][] START = {{"всем удачи", "good luck everyone"}, {"кто злодей признавайтесь)", "who's the killer, confess :)"},
            {"погнали", "let's goo"}, {"чур я не злодей", "not it. not the killer"}, {"ну держитесь", "ok here we go"}, {"мне уже страшно", "i'm already scared"},
            {"всем привет", "hi all"}, {"я за монетками", "going for coins"}};
    static final String[][] DARK = {{"свет погас мне страшно", "lights are out im scared"}, {"ААА ТЕМНО", "AAA ITS DARK"}, {"кто выключил свет??", "who turned off the lights??"},
            {"ничего не вижу", "can't see anything"}, {"держитесь вместе!!", "stay together!!"}};
    static final String[][] KNOCKED = {{"{AA} ВЫБИЛИ", "{AA} GOT KNOCKED OUT"}, {"нет!! {A}!!", "noo!! {A}!!"}, {"{Aa} выбили...", "they got {A}..."},
            {"кто это был??", "who was that??"}, {"ааа {Aa} выбили", "aaa {A} is out"}, {"покойся с миром {A}", "rip {A}"}, {"бежим отсюда", "run!!"}};
    static final String[][] SAW_KNOCK = {{"это {A}!! я видел как {A} выбил {Ba}", "it's {A}!! i saw {A} knock out {B}"}, {"{A} ЗЛОДЕЙ я видел", "{A} IS THE KILLER i saw it"},
            {"я видел! это {A}", "i saw it! it was {A}"}, {"{A} выбил {Ba} подушкой!!", "{A} hit {B} with a pillow!!"}};
    static final String[][] SAW_KNOCK_PANIC = {{"ААА {AA} ЗЛОДЕЙ", "AAA {AA} IS THE KILLER"}, {"{A} {A} это {A}!!!", "{A} {A} its {A}!!!"},
            {"бегите от {A}!!!", "run from {A}!!!"}};
    static final String[][] BODY = {{"тут {B} лежит {R}", "{B} is down {R}"}, {"нашел {Ba} {R}...", "found {B} {R}..."}, {"{B} выбит! {R}", "{B} is out! {R}"},
            {"ой {B}...", "oh no {B}..."}};
    static final String[][] BODY_BLAME = {{"{B} лежит {R}, а рядом стоял {A}", "{B} is down {R} and {A} was right there"},
            {"нашел {Ba}, рядом был {A}. подозрительно", "found {B}, {A} was standing next to them. sus"},
            {"{A} стоял у тела {B}!!", "{A} was standing over {B}!!"}};
    static final String[][] HEARD = {{"кто-то кричал {R}", "someone screamed {R}"}, {"что это было??", "what was that??"}, {"слышали?? {R}", "did you hear that?? {R}"},
            {"там кто-то мяукнул {R}", "somebody yowled {R}"}};
    static final String[][] SNEEZE_SAW = {{"{A} чихнул! злодей же весь в перьях!!", "{A} sneezed! the killer is covered in feathers!!"},
            {"апчхи?? {A}, а ну покажи лапы", "achoo?? {A}, show me your paws"}, {"{A} чихает... подозрительно", "{A} is sneezing... sus"}};
    static final String[][] SNEEZE_HEARD = {{"кто-то чихнул {R}!", "someone sneezed {R}!"}, {"слышали чих? {R}", "did you hear that sneeze? {R}"},
            {"будь здоров... кто бы ты ни был", "bless you... whoever you are"}};
    static final String[][] CATNIP = {{"мррр мята", "purrr catnip"}, {"я танцую и не могу остановиться", "i'm dancing and can't stop"}, {"МЯТАААА", "CATNIIIP"}};
    static final String[][] FISH = {{"ням рыбка", "nom fish"}, {"кто-то уронил рыбку, теперь она моя", "someone dropped a fish, it's mine now"},
            {"рыбка! теперь я быстрый", "fish! now i'm fast"}};
    static final String[][] DISGUISE = {{"{A} переоделся в {Ba}!! это злодей", "{A} is dressed as {B}!! killer!!"},
            {"стоп, {B} же выбит... это {A} в шапке!", "wait, {B} is out... thats {A} in a hat!"}};
    static final String[][] CAUGHT = {{"ПОЙМАЛИ!!", "GOT HIM!!"}, {"ура!!", "yay!!"}, {"так ему", "serves him right"}, {"мокрый злодей лол", "soggy villain lol"},
            {"красава {B}", "nice one {B}"}};
    static final String[][] OOPS = {{"ты зачем {Ba} облил??", "why did you soak {B}??"}, {"{A} промахнулся лол", "{A} missed lol"}, {"ну {A}...", "bruh {A}..."}};
    static final String[][] GUN_DROP = {{"водомет упал!!", "the gun dropped!!"}, {"кто подберет водомет?", "someone grab the gun!"},
            {"детектива выбили((", "detective is down :("}};
    static final String[][] GUN_MINE = {{"я взял водомет", "i got the gun"}, {"водомет у меня, не бойтесь", "i have the gun, don't worry"},
            {"теперь я детектив", "i'm the detective now"}};
    static final String[][] HUNT = {{"он стал быстрее бегите", "he's faster now RUN"}, {"ОХОТА", "HUNT TIME"}, {"прячьтесь все!", "everyone hide!"},
            {"держимся вместе", "stick together"}};
    static final String[][] SPRINKLER = {{"оранжерея поливает лол", "greenhouse sprinklers lol"}, {"я весь мокрый", "i'm all wet"}};
    static final String[][] I_SLIPPED = {{"я поскользнулся на банане лол", "slipped on a banana lol"}, {"кто кинул шкурку??", "who threw a banana peel??"},
            {"ай моя попа", "ow my tail"}, {"БАНАН", "BANANA"}};
    static final String[][] LAUGH_AT = {{"ахахах {A}", "hahaha {A}"}, {"{A} поскользнулся))", "{A} slipped :D"}, {"лол", "lol"}};
    static final String[][] RICH = {{"я богатый котик", "i'm a rich cat"}, {"монетки мои", "my coins"}};
    static final String[][] SUS_SOFT = {{"мне кажется это {A}", "i think it's {A}"}, {"{A} какой-то странный", "{A} is acting weird"},
            {"я бы следил за {A}", "keep an eye on {A}"}, {"{A} подозрительный", "{A} is sus"}, {"{A} ходит один, хм", "{A} keeps walking alone, hmm"}};
    static final String[][] SAW_IT = {{"это {A}! я видел", "it's {A}! i saw it"}, {"{A} злодей, точно", "{A} is the killer, 100%"},
            {"я своими глазами видел {Aa}", "saw {A} with my own eyes"}};
    static final String[][] WHO_NONE = {{"хз", "idk"}, {"никого не видел", "didn't see anything"}, {"я монетки собирал", "i was collecting coins"},
            {"понятия не имею", "no idea"}, {"не знаю, всех боюсь", "dunno, scared of everyone"}};
    static final String[][] WHO_LIE = {{"по-моему {A}, он у тела стоял", "i think {A}, they were near the body"}, {"{A} точно что-то скрывает", "{A} is hiding something"},
            {"я видел {Aa} {R}, странно себя вел", "saw {A} {R}, acting weird"}};
    static final String[][] WHERE_I_AM = {{"я {R}", "i'm {R}"}, {"{R}", "{R}"}, {"я сейчас {R}", "currently {R}"}, {"{R}, тут никого", "{R}, nobody here"},
            {"{R} монетки собираю", "{R} collecting coins"}};
    static final String[][] WHERE_SECRET = {{"не скажу", "not telling"}, {"секрет", "secret"}, {"а тебе зачем?", "why do you want to know?"}};
    static final String[][] IN_BOX = {{"я коробка", "i am a box"}, {"меня тут нет, я коробка", "i'm not here, i'm a box"},
            {"никто меня не найдет)", "nobody will find me :)"}};
    static final String[][] SEE_HIM_NOW = {{"{A} рядом со мной {R}", "{A} is right next to me {R}"}, {"вижу {Aa}, {R}", "i see {A}, {R}"}};
    static final String[][] SAW_HIM = {{"видел {Aa} {R} недавно", "saw {A} {R} a bit ago"}, {"{A} был {R}", "{A} was {R}"}};
    static final String[][] DUNNO_WHERE = {{"не видел {Aa}", "haven't seen {A}"}, {"хз где {A}", "no clue where {A} is"}};
    static final String[][] FOLLOW_OK = {{"ок иду", "ok coming"}, {"давай", "sure"}, {"иду за тобой", "following you"}, {"вместе не страшно", "safer together"}};
    static final String[][] FOLLOW_EVIL = {{"конечно)", "of course :)"}, {"давай, вдвоем веселее)", "sure, more fun together :)"}, {"иду-иду", "coming coming"}};
    static final String[][] FOLLOW_NO = {{"неа, тебе я не верю", "nope, don't trust you"}, {"а вдруг ты злодей??", "what if you're the killer??"},
            {"я лучше сам", "i'll go alone"}};
    static final String[][] GUN_ME = {{"у меня, не бойся", "me, don't worry"}, {"водомет у меня тсс", "i have it, shh"}};
    static final String[][] GUN_SAW = {{"видел водомет у {A}", "saw {A} with the gun"}, {"у {A} вроде", "{A} i think"}};
    static final String[][] GUN_DUNNO = {{"не у меня", "not me"}, {"хз", "idk"}, {"детектив молчит, правильно делает", "detective is staying quiet, smart"},
            {"секрет)", "secret :)"}};
    static final String[][] CLAIM_OK = {{"ок, я с тобой", "ok i'm with you"}, {"круто, береги нас", "nice, protect us"}};
    static final String[][] CLAIM_DOUBT = {{"докажи)", "prove it :)"}, {"ага, конечно", "yeah right"}, {"злодей так и сказал бы", "that's what a killer would say"}};
    static final String[][] HELP_GO = {{"бегу!!", "coming!!"}, {"держись, иду", "hold on, on my way"}, {"где ты? иду", "where are you? coming"}};
    static final String[][] HELP_SCARED = {{"ааа я прячусь", "aaa i'm hiding"}, {"прости, мне страшно", "sorry i'm scared"}, {"беги!!", "run!!"}};
    static final String[][] HELP_WHERE = {{"где ты??", "where are you??"}, {"кто тебя ловит??", "who is chasing you??"}};
    static final String[][] DENY_OK = {{"верю", "i believe you"}, {"ок", "ok"}, {"ну ладно", "alright"}};
    static final String[][] DENY_NO = {{"ага, так все говорят", "yeah, everyone says that"}, {"не верю", "don't believe you"}, {"подозрительно", "sus"}};
    static final String[][] NOT_ME = {{"нет конечно", "no of course not"}, {"я??", "me??"}, {"нееет ты что", "nooo what"}, {"не я!", "not me!"},
            {"я просто котик", "i'm just a cat"}};
    static final String[][] DEFLECT = {{"не я, а вот {A} подозрительный", "not me, but {A} is sus"}, {"я? лучше за {A} последи", "me? watch {A} instead"}};
    static final String[][] COUNTER = {{"это ты злодей {A}, раз на других сваливаешь", "you're the killer {A}, blaming others"},
            {"сам ты злодей {A}", "you're the killer {A}"}};
    static final String[][] ACCUSED = {{"я?? нет!!", "me?? no!!"}, {"я вообще монетки собирал", "i was just collecting coins"}, {"не я, честно", "not me, honest"},
            {"с чего ты взял?", "what makes you think that?"}, {"я не злодей!", "i'm not the killer!"}};
    static final String[][] ACCUSED_PANIC = {{"ЧТО?? НЕТ", "WHAT?? NO"}, {"не стреляйте я свой!!", "don't shoot i'm innocent!!"}, {"это не я ааа", "not me aaa"}};
    static final String[][] ACCUSED_JOKE = {{"да, я злодей, мой план - собрать все монетки", "yes i'm the killer, my plan is to collect all the coins"},
            {"я максимум злодей для мышек", "i'm only a villain to mice"}, {"лол нет", "lol no"}};
    static final String[][] AGREE = {{"да, {A} подозрительный", "yeah, {A} is sus"}, {"согласен, {A}", "agreed, {A}"}, {"я тоже так думаю", "i think so too"}};
    static final String[][] AGREE_SAW = {{"да!! я тоже видел, это {A}", "yes!! i saw it too, it's {A}"}, {"точно {A}", "definitely {A}"}};
    static final String[][] DEFEND = {{"да не, {A} со мной был", "nah, {A} was with me"}, {"{A} не злодей, я видел", "{A} isn't the killer, i saw"}};
    static final String[][] DONT_BELIEVE_KILLER = {{"не верьте {B}, это {B} злодей!", "don't trust {B}, {B} is the killer!"},
            {"{B} врет, я видел", "{B} is lying, i saw it"}};
    static final String[][] DOUBT = {{"сомневаюсь", "doubt it"}, {"а доказательства?", "proof?"}, {"{A} же со мной был", "{A} was with me though"},
            {"не верю", "nah"}};
    static final String[][] ALIBI = {{"{A} был {R}, я видел", "{A} was {R}, i saw"}, {"не, {A} все время был рядом", "nah, {A} was near me the whole time"}};
    static final String[][] HMM = {{"хм", "hmm"}, {"буду следить за {A}", "i'll watch {A}"}, {"посмотрим", "we'll see"}, {"запомню", "noted"}};
    static final String[][] BOT_ME = {{"сам ты бот", "you're a bot"}, {"я не бот я котик", "i'm not a bot, i'm a cat"}, {"бип-буп... шучу)", "beep boop... jk :)"},
            {"обидно вообще-то", "rude"}};
    static final String[][] GREET = {{"привет", "hi"}, {"прив)", "hey :)"}, {"хай", "yo"}, {"приветик", "hiii"}, {"здарова", "sup"}};
    static final String[][] LAUGH = {{"ахах", "haha"}, {")))", "lol"}, {"лол", "lmao"}, {"ору", "dying"}};
    static final String[][] MEOW = {{"мяу", "meow"}, {"мяу)", "meow :)"}, {"мррр", "purr"}, {"мяу мяу", "meow meow"}};
    static final String[][] WELCOME = {{"не за что", "np"}, {"обращайся", "anytime"}, {")", ":)"}};
    static final String[][] BYE = {{"пока", "bye"}, {"давай", "cya"}, {"пока-пока", "bye bye"}};
    static final String[][] RUDE_BACK = {{"сам такой", "takes one to know one"}, {"ну и ладно", "whatever"}, {"обидно(", "that hurt :("}};
    static final String[][] DUNNO = {{"не знаю", "don't know"}, {"хз", "idk"}, {"может быть", "maybe"}, {"хм", "hmm"}};
    static final String[][] IDLE = {{"тут кто-нибудь есть?", "anyone here?"}, {"тихо как-то", "it's too quiet"}, {"где все?", "where is everyone?"},
            {"я {R}, тут пусто", "i'm {R}, empty here"}, {"кто со мной?", "who's with me?"}};
    static final String[][] IDLE_PANIC = {{"мне страшно", "i'm scared"}, {"кто-то шуршит {R}", "something is rustling {R}"}, {"не подходите ко мне!!", "stay away from me!!"},
            {"ааааа", "aaaaa"}};
    static final String[][] IDLE_JOKE = {{"а у злодея подушка с перьями или с пухом?", "is the killer's pillow feather or memory foam?"},
            {"я нашел банан, теперь я опасен", "found a banana, now i'm dangerous"}, {"кто хочет потанцевать", "who wants to dance"},
            {"если меня выбьют - это был сюжетный поворот", "if i get knocked out it was a plot twist"}};
    static final String[][] IDLE_SMART = {{"держитесь парами, одиночек выбивают", "stay in pairs, loners get picked off"},
            {"смотрите, кто ходит один", "watch who walks alone"}, {"злодей любит тайные ходы", "the killer loves secret passages"},
            {"не стойте у тел, это подозрительно", "don't stand near bodies, it looks sus"}};
    static final String[][] GHOST_KNOCKED = {{"меня выбил {A}!!", "{A} got me!!"}, {"это был {A}(", "it was {A} :("}, {"{A} злодей, а я теперь дух", "{A} is the killer and i'm a ghost now"}};
    static final String[][] GHOST_SAD = {{"эх меня выбили", "welp i'm out"}, {"я даже не понял кто", "didn't even see who"}};
    static final String[][] GHOST_IDLE = {{"смотреть со стороны даже интереснее", "spectating is kinda fun"}, {"бууу", "boooo"},
            {"я летаю)", "i can fly :)"}, {"они не догадаются", "they'll never guess"}};
    static final String[][] GHOST_KNOW = {{"злодей - {A}", "the killer is {A}"}, {"это {A}, жаль живые не слышат", "it's {A}, too bad the living can't hear us"}};
    static final String[][] FIGHT_START = {{"подушечная битва!!", "pillow fight!!"}, {"всех вынесу", "i'll take you all down"}, {"ну держитесь", "get ready"},
            {"мяу, в атаку!", "meow, charge!"}, {"кто первый получит подушкой?", "who wants a pillow first?"}};
    static final String[][] HIDE_START = {{"чур я в шкафу", "dibs on the closet"}, {"я знаю отличное место", "i know a great spot"}, {"не подглядывай!", "no peeking!"},
            {"бегу прятаться", "running to hide"}, {"меня никогда не найдут", "they'll never find me"}};
    static final String[][] SEEK_COUNT = {{"раз, два, три, четыре, пять...", "one, two, three, four, five..."}, {"считаю до двадцати", "counting to twenty"},
            {"кто не спрятался, я не виноват", "ready or not, here i come"}};
    static final String[][] HOT_START = {{"горячо горячо горячо", "hot hot hot"}, {"только не мне", "not me please"}, {"кто первый взорвется?", "who explodes first?"},
            {"не подходите ко мне", "stay away from me"}};
    static final String[][] FIGHT_KNOCK = {{"{A} всё!", "{A} is out!"}, {"минус {A}", "bye {A}"}, {"{A} улетел лол", "{A} went flying lol"}, {"ПЕРЬЯ", "FEATHERS"}};
    static final String[][] FIGHT_OUT = {{"меня выбил {A}...", "{A} got me..."}, {"эх, все сердечки кончились", "out of hearts"}, {"я вернусь", "i'll be back"}};
    static final String[][] FIGHT_IDLE = {{"бей его!", "get him!"}, {"кто кинул в меня подушку??", "who threw that pillow??"}, {"рыбка лечит, кстати", "fish heals btw"},
            {"АААА", "AAAA"}, {"иди сюда", "come here"}, {"я непобедимый", "i'm unbeatable"}};
    static final String[][] FIGHT_LOW = {{"одно сердечко помогите", "one heart left help"}, {"мне нужна рыбка", "i need a fish"}, {"не бейте меня(", "don't hit me :("}};
    static final String[][] I_WAS_FOUND = {{"нашли(", "found me :("}, {"как ты меня нашел??", "how did you find me??"}, {"ну вот...", "aw man..."},
            {"теперь я ищу!", "now i'm seeking!"}, {"я же был ВАЗОЙ", "i was a VASE"}};
    static final String[][] GOTCHA = {{"попался!", "gotcha!"}, {"нашел {Aa}", "found {A}"}, {"ха, {A}", "haha, {A}"}, {"тук-тук", "knock knock"}};
    static final String[][] TAUNT = {{"мяу)", "meow :)"}, {"не найдешь", "you won't find me"}, {"я тут... или нет", "i'm here... or not"}, {"ну где же я?", "where am i?"}};
    static final String[][] HIDE_IDLE = {{"тсс", "shh"}, {"я точно не в шкафу", "i'm definitely not in the closet"}, {"не найдешь", "you won't find me"},
            {"тут уютно", "it's cozy here"}};
    static final String[][] PROP_IDLE = {{"я ваза", "i'm a vase"}, {"я просто бочка", "i'm just a barrel"}, {"мебель не разговаривает", "furniture doesn't talk"},
            {"я цветочек", "i'm a flower"}};
    static final String[][] SEEK_IDLE = {{"где вы все?", "where is everyone?"}, {"выходите, я не кусаюсь", "come out, i don't bite"}, {"слышу тебя!", "i can hear you!"},
            {"эта ваза какая-то подозрительная", "that vase looks suspicious"}, {"я найду вас всех", "i'll find you all"}};
    static final String[][] HOT_MINE = {{"ааа у меня подушка!!", "aaa i have the pillow!!"}, {"кому подушечку?", "who wants a pillow?"}, {"горячо!!", "hot!!"},
            {"лови!", "catch!"}};
    static final String[][] HOT_RUN = {{"беги от {Aa}!!", "run from {A}!!"}, {"у {Aa} подушка!", "{A} has the pillow!"}, {"не подходи, {A}!", "stay away, {A}!"}};
    static final String[][] HOT_IDLE = {{"у кого подушка?", "who has the pillow?"}, {"не подходи ко мне", "stay away from me"}, {"пахнет жареными перьями", "smells like burnt feathers"},
            {"я быстрый, не догонишь", "i'm fast, can't catch me"}};
    static final String[][] BOOM_SEEN = {{"БАБАХ", "KABOOM"}, {"{A} взорвался лол", "{A} exploded lol"}, {"перья везде", "feathers everywhere"}, {"ахахах {A}", "hahaha {A}"}};
    static final String[][] BOOM_ME = {{"ну и зачем мне её дали", "why did they give it to me"}, {"это {A} виноват", "it's {A}'s fault"}, {"бабах(", "boom :("}};
    static final String[][] CHAMP = {{"ЧЕМПИОН", "CHAMPION"}, {"гг изи)", "gg ez :)"}, {"я лучший котик", "i'm the best cat"}, {"кто следующий?", "who's next?"}};
    static final String[][] PARTY_LOSE = {{"гг", "gg"}, {"еще раз!", "again!"}, {"в следующий раз точно", "next time for sure"}, {"было весело", "that was fun"}};
    static final String[][] HIDE_SEEK_WIN = {{"всех нашли!", "found everyone!"}, {"от нас не спрячешься", "you can't hide from us"}, {"гг", "gg"}};
    static final String[][] HIDE_HIDE_WIN = {{"не нашли меня))", "you didn't find me :D"}, {"лучшее место", "best spot ever"}, {"ура!!", "yay!!"}};
    static final String[][] END_WIN = {{"гг", "gg"}, {"изи", "ez"}, {"ура!!", "yay!!"}, {"мы смогли", "we did it"}};
    static final String[][] END_LOSE = {{"эх", "ugh"}, {"гг", "gg"}, {"в следующий раз", "next time"}, {"ну как так", "how"}};
    static final String[][] END_KNEW = {{"я так и знал что это {A}", "i knew it was {A}"}, {"говорил же, {A}!", "told you, {A}!"}};
    static final String[][] END_KILLER_WIN = {{"это был я))", "it was me :)"}, {"хе-хе", "hehe"}, {"гг, вы не догадались", "gg, you never guessed"}};
    static final String[][] END_KILLER_LOSE = {{"почти получилось", "so close"}, {"ну вот, промок", "and now i'm soaked"}, {"гг", "gg"}};
}
