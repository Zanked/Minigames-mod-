package com.example.miniconsole.murder.core;

import com.example.miniconsole.bedwars.core.ChatPhrases;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** Фразы ботов Murder Mystery (русский/английский). {@code %s} — имя игрока. */
public final class MurderPhrases {
    private MurderPhrases() {}

    public enum Topic {
        START, ACCUSE, SUSPECT, FOUND_BODY, SCARED, GOT_BOW, DETECTIVE_DOWN, RELIEF, WIN, LOSE,
        MURDERER_BLUFF, INFECTED_GROWL, LAST_ALIVE, GG, GREET, BOT_ACCUSED, DENY, REMIND, NEAR, ALIBI
    }

    private static final Map<Topic, List<ChatPhrases.Line>> LINES = new EnumMap<>(Topic.class);

    private static void add(Topic t, String... pairs) {
        ChatPhrases.Line[] out = new ChatPhrases.Line[pairs.length / 2];
        for (int i = 0; i < out.length; i++) out[i] = new ChatPhrases.Line(pairs[i * 2], pairs[i * 2 + 1]);
        LINES.put(t, List.of(out));
    }

    static {
        add(Topic.START, "кто убийца?)", "who is it?)", "удачи всем", "gl", "я собираю золото", "farming gold", "не подходите ко мне", "stay away from me");
        add(Topic.ACCUSE, "%s УБИЙЦА!!", "%s IS THE MURDERER!!", "это %s!", "its %s!", "%s с мечом!", "%s has a sword!", "бегите от %s", "run from %s");
        add(Topic.SUSPECT, "%s подозрительный", "%s is sus", "кажется это %s", "i think its %s", "%s стоял у тела", "%s was near the body");
        add(Topic.FOUND_BODY, "тут труп", "found a body", "кого-то убили", "someone died", "аааа тело", "body here", "кто это сделал?", "who did this?");
        add(Topic.SCARED, "мне страшно", "im scared", "не убивай", "dont kill me", "помогите", "help", "я прячусь", "hiding");
        add(Topic.GOT_BOW, "у меня лук", "i got a bow", "я с луком, не бойтесь", "i have a bow", "лук мой)", "bow is mine)");
        add(Topic.DETECTIVE_DOWN, "детектива убили!", "detective is dead!", "лук выпал, кто возьмёт?", "who grabs the bow?", "без детектива плохо", "we lost the detective");
        add(Topic.RELIEF, "фух", "phew", "спасибо", "thanks", "ура", "yay", "гг убийца всё", "murderer down gg");
        add(Topic.WIN, "гг", "gg", "ез", "ez", "мы выиграли", "we won", "гг вп", "gg wp");
        add(Topic.LOSE, "гг", "gg", "эх", "oh well", "почти", "close one", "гг вп", "gg wp");
        add(Topic.MURDERER_BLUFF, "это не я", "not me", "я невиновный", "im innocent", "я с вами", "im with you", "кто убийца вообще", "who even is it");
        add(Topic.INFECTED_GROWL, "ррр", "grrr", "иду за вами", "coming for you", "мозги...", "brains...", "вас не спасти", "you cant hide");
        add(Topic.LAST_ALIVE, "я последний?", "am i the last one?", "держусь", "holding on", "только не меня", "please not me");
        add(Topic.GG, "гг", "gg", "гг вп", "gg wp", "ггвп", "ggwp");
        add(Topic.GREET, "привет", "hi", "хай", "hey", "ку", "yo");
        add(Topic.BOT_ACCUSED, "я не бот лол", "im not a bot lol", "сам бот", "you are the bot", "обидно", "rude");
        add(Topic.REMIND, "напоминаю: убийца — %s", "reminder: %s is the murderer", "%s всё ещё жив, это он", "%s is still alive, its him",
                "не подходите к %s", "stay away from %s", "детектив, стреляй в %s", "detective shoot %s", "я видел, %s убил", "i saw %s kill");
        add(Topic.NEAR, "%s рядом, осторожно!", "%s is close, careful!", "%s идёт сюда", "%s is coming",
                "бегите, %s тут", "run, %s is here", "%s за нами", "%s behind us");
        add(Topic.ALIBI, "я был в другом конце города", "i was across town", "я всё время собирал золото", "i was farming gold",
                "я был с вами", "i was with you guys", "проверьте меня, я чист", "check me, im clean");
        add(Topic.DENY, "это не я!", "its not me!", "врёт он", "hes lying", "я невиновный!", "im innocent!", "проверьте меня", "watch me then");
    }

    public static List<ChatPhrases.Line> all(Topic t) {
        return LINES.get(t);
    }

    public static ChatPhrases.Line pick(Topic t, Random rng) {
        List<ChatPhrases.Line> l = LINES.get(t);
        return l.get(rng.nextInt(l.size()));
    }

    /**
     * Обвинение в чате: «X убийца», «это X», «X murderer», «its X» и т.п.
     * Возвращает индекс найденного имени из {@code names} или -1.
     */
    public static int accusation(String message, List<String> names) {
        String m = message.toLowerCase(Locale.ROOT).replace('ё', 'е');
        boolean key = m.contains("убийц") || m.contains("убивает") || m.contains("murder") || m.contains("killer")
                || m.contains("это ") || m.contains("its ") || m.contains("it's ") || m.contains("с мечом") || m.contains("sword")
                || m.contains("мардер") || m.contains("маньяк");
        if (!key) return -1;
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i).toLowerCase(Locale.ROOT);
            if (n.length() >= 3 && m.contains(n)) return i;
        }
        return -1;
    }
}
