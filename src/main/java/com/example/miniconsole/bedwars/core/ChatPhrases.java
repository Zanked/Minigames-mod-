package com.example.miniconsole.bedwars.core;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Что боты пишут в чат. У каждой фразы есть русский и английский вариант — игрок видит тот,
 * что соответствует языку его клиента. Стиль — как у живых игроков: строчные, сокращения, иногда опечатки.
 */
public final class ChatPhrases {
    private ChatPhrases() {}

    public enum Topic {
        START, WE_BROKE_BED, OUR_BED_LOST, FINAL_KILL, KILL, DIED, DIED_VOID, CLUTCH_SAVE,
        WIN, LOSE, GG_REPLY, GREET_REPLY, BOT_ACCUSED, ORDER_OK, HELP_OK, IDLE, TAUNT, NEED_HELP, DIAMONDS_OK, TEAM_PUSH, SPOTTED
    }

    /** Пара «по-русски / по-английски». */
    public record Line(String ru, String en) {
        public String in(boolean russian) {
            return russian ? ru : en;
        }
    }

    private static final Map<Topic, List<Line>> LINES = new EnumMap<>(Topic.class);

    private static void add(Topic t, String... pairs) {
        Line[] out = new Line[pairs.length / 2];
        for (int i = 0; i < out.length; i++) out[i] = new Line(pairs[i * 2], pairs[i * 2 + 1]);
        LINES.put(t, List.of(out));
    }

    static {
        add(Topic.START, "удачи всем", "gl hf", "го го", "lets go", "кто на алмазы?", "who gets diamonds?",
                "я дефаю кровать", "ill def bed", "погнали", "here we go", "всем удачи)", "good luck all");
        add(Topic.WE_BROKE_BED, "кровать есть", "bed gone", "минус кровать", "ez bed", "изи кровать", "bed destroyed lol",
                "следующая", "next one", "хаха", "xd", "го добивать", "lets finish them");
        add(Topic.OUR_BED_LOST, "НЕЕЕТ кровать", "noooo our bed", "кто сломал?!", "who broke it?!", "ну всё, играем аккуратно",
                "ok play safe now", "блин", "bruh", "без кровати, не умираем", "no bed, dont die");
        add(Topic.FINAL_KILL, "гг", "gg", "изи", "ez", "минус один", "one down", "финалка)", "final kill)", "дальше", "next");
        add(Topic.KILL, "лол", "lol", "ахах", "haha", "не успел", "too slow", "ещё раз?", "again?", "хех", "heh");
        add(Topic.DIED, "лаг", "lag", "ну и ладно", "whatever", "блин", "bruh", "как он попал", "how did he hit that",
                "ща вернусь", "brb respawn", "ок", "ok");
        add(Topic.DIED_VOID, "сбил гад", "knocked me off", "ааа пустота", "void again", "клатч не вышел", "clutch failed",
                "ну кто так кидает", "who even does that", "лол упал", "lol fell");
        add(Topic.CLUTCH_SAVE, "фух", "phew", "клатч)", "clutch)", "чуть не упал", "almost fell", "живой", "still alive");
        add(Topic.WIN, "гг вп", "gg wp", "ЕЕЕ", "LETS GO", "изи катка", "ez game", "гг всем", "gg all");
        add(Topic.LOSE, "гг", "gg", "гг вп", "gg wp", "ну почти", "so close", "реванш?", "rematch?");
        add(Topic.GG_REPLY, "гг", "gg", "гг вп", "gg wp", "ггвп", "ggwp");
        add(Topic.GREET_REPLY, "привет", "hi", "хай", "hey", "здарова", "yo", "ку", "hello");
        add(Topic.BOT_ACCUSED, "я не бот лол", "im not a bot lol", "сам ты бот", "you are the bot", "бот? где", "bot? where",
                "обидно", "rude");
        add(Topic.ORDER_OK, "ок", "ok", "понял", "got it", "иду", "omw", "+", "+", "окей", "okay");
        add(Topic.HELP_OK, "иду помогаю", "coming", "держись", "hold on", "бегу", "omw", "щас", "1 sec");
        add(Topic.IDLE, "у кого есть шерсть?", "anyone got wool?", "алмазы свободны", "diamonds are free",
                "кто идёт в мид?", "who goes mid?", "я на базе", "im at base", "смотрите пустоту", "watch the void");
        add(Topic.TAUNT, "кто следующий?", "whos next?", "сюда иди", "come here", "мост мой", "my bridge", "не убежишь", "cant run");
        add(Topic.NEED_HELP, "помогите на базе!", "help at base!", "у нас враг у кровати", "enemy at our bed",
                "деф деф", "def def");
        add(Topic.DIAMONDS_OK, "иду за алмазами", "getting diamonds", "ок алмазы", "ok diamonds");
        add(Topic.TEAM_PUSH, "го все вместе в атаку", "lets all push", "пушим вместе", "push together",
                "собираемся и идём", "group up and go", "кто со мной на кровать?", "who comes with me?");
        add(Topic.SPOTTED, "враг на мосту", "enemy on bridge", "к нам кто-то идёт", "someone is coming",
                "вижу врага", "i see one", "осторожно, сзади", "watch behind");
    }

    public static List<Line> all(Topic t) {
        return LINES.get(t);
    }

    public static Line pick(Topic t, Random rng) {
        List<Line> l = LINES.get(t);
        return l.get(rng.nextInt(l.size()));
    }

    /** Иногда опечатка — меняем местами две соседние буквы. Как у живых людей. */
    public static String humanize(String s, Random rng, double typoChance) {
        if (s.length() < 4 || rng.nextDouble() >= typoChance) return s;
        int i = 1 + rng.nextInt(s.length() - 2);
        char a = s.charAt(i), b = s.charAt(i + 1);
        if (!Character.isLetter(a) || !Character.isLetter(b)) return s;
        return s.substring(0, i) + b + a + s.substring(i + 2);
    }

    public static boolean isRussian(String clientLanguage) {
        String l = clientLanguage == null ? "" : clientLanguage.toLowerCase(Locale.ROOT);
        return l.startsWith("ru") || l.startsWith("uk") || l.startsWith("be") || l.startsWith("kk");
    }

    // ------------------------------------------------------------ разбор сообщений игроков

    public enum Intent { NONE, GREET, GG, BOT_ACCUSE, ORDER_DEFEND, ORDER_RUSH, ORDER_HELP, ORDER_DIAMONDS }

    /** Что хотел сказать игрок (русский и английский). */
    public static Intent parse(String msg) {
        String m = " " + msg.toLowerCase(Locale.ROOT).replace('ё', 'е') + " ";
        if (has(m, " def", "деф", "защищ", "защит", "охраня", "дефа")) return Intent.ORDER_DEFEND;
        if (has(m, " rush", "раш", "атак", "attack", "go bed", "ломаем", "ломай", "на кровать")) return Intent.ORDER_RUSH;
        if (has(m, "help", "помог", "помощ", "спаси", "ко мне", "сюда")) return Intent.ORDER_HELP;
        if (has(m, "diamond", "dias", "алмаз")) return Intent.ORDER_DIAMONDS;
        if (has(m, " бот", " bot", "ботяра", "читер", "hacker", "hacks")) return Intent.BOT_ACCUSE;
        if (has(m, " gg", " гг", "ggwp", "ггвп")) return Intent.GG;
        if (has(m, " hi ", " hello", " hey", "привет", "здаров", " ку ", " хай", "салам", " yo ")) return Intent.GREET;
        return Intent.NONE;
    }

    private static boolean has(String m, String... keys) {
        for (String k : keys) if (m.contains(k)) return true;
        return false;
    }
}
