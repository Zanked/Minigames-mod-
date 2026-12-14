package com.example.miniconsole.fps.core.ai;

import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Разговоры ботов: отвечают на сообщения игрока (приветствия, вопросы «где они?», «сколько осталось?»,
 * «сколько денег?», благодарности, похвалу, подколки) и понимают текстовые приказы («все на А», «раш Б»,
 * «эко», «за мной», «стоим», «назад»). После раундов перекидываются репликами.
 */
public final class BotTalk {
    private BotTalk() {}

    private static boolean has(String low, String... words) {
        for (String w : words) if (low.contains(w)) return true;
        return false;
    }

    /** Слово целиком (для коротких: «а», «б», «a», «b»). */
    private static boolean word(String low, String... words) {
        String[] toks = low.split("[^\\p{L}\\p{N}]+");
        for (String t : toks) for (String w : words) if (t.equals(w)) return true;
        return false;
    }

    private static String pick(Random r, String... s) {
        return s[r.nextInt(s.length)];
    }

    static String sound(Species sp, boolean ru, Random r) {
        return switch (sp) {
            case CAT -> ru ? pick(r, "Мяу!", "Мур.") : pick(r, "Meow!", "Purr.");
            case DOG -> ru ? pick(r, "Гав!", "Гав-гав!") : pick(r, "Woof!", "Arf!");
            case FOX -> ru ? "Фыр!" : "Yip!";
            case RABBIT -> ru ? "*шевелит ушами*" : "*wiggles ears*";
            case RACCOON -> ru ? "*потирает лапки*" : "*rubs paws*";
        };
    }

    /** Ответ на сообщение игрока. */
    public static void respond(BotManager bm, Player h, String text) {
        Match m = bm.m;
        boolean ru = m.cfg.russian;
        Random r = bm.rng;
        String low = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        List<BotBrain> mates = new ArrayList<>(), all = new ArrayList<>();
        for (BotBrain b : bm.brains) {
            all.add(b);
            if (b.p.squad == h.squad && m.cfg.mode != Mode.FFA) mates.add(b);
        }
        BotBrain mate = firstAlive(mates, r), any = firstAlive(all, r);
        Team side = m.sideOf(h.squad);

        // ---- приказы текстом (союзникам)
        Radio order = null;
        if (has(low, "за мной", "follow", "иди за", "идите за")) order = Radio.FOLLOW_ME;
        else if (has(low, "стоим", "стой", "держ", "hold")) order = Radio.HOLD;
        else if (has(low, "назад", "отход", "fall back", "retreat")) order = Radio.FALL_BACK;
        else if (has(low, "раш", "rush")) order = Radio.RUSH;
        else if (has(low, "эко", "eco", "save", "копим", "не покупа")) order = Radio.ECO;
        else if (has(low, "закуп", "фулл", "full buy", "покупаем")) order = Radio.FULL_BUY;
        else if (has(low, "сплит", "раздел", "split")) order = Radio.SPLIT;
        else if (has(low, "прикро", "cover")) order = Radio.COVER_ME;
        else if (has(low, "помог", "help", "backup", "сюда")) order = Radio.NEED_BACKUP;
        else if (has(low, "все на а", "все на a", "на точку а", "go a", "идем на а", "идём на а", "на а", "на a") || word(low, "a", "а") && !has(low, "как", "что"))
            order = side == Team.CT && has(low, "все", "stack") ? Radio.STACK_A : Radio.GO_A;
        else if (has(low, "все на б", "все на b", "на точку б", "go b", "идем на б", "на б", "на b") || word(low, "b", "б"))
            order = side == Team.CT && has(low, "все", "stack") ? Radio.STACK_B : Radio.GO_B;
        else if (has(low, "штурм", "go go", "погнали", "пошли", "вперед", "go!")) order = Radio.STORM;
        if (order != null && mate != null) {
            bm.applyOrder(h, order);
            String reply = switch (order) {
                case FOLLOW_ME -> ru ? pick(r, "Иду за тобой!", "Держусь рядом.", "Веди!") : pick(r, "Right behind you!", "Lead the way!");
                case HOLD -> ru ? pick(r, "Держу позицию.", "Стою, слушаю.") : pick(r, "Holding.", "Holding here.");
                case FALL_BACK -> ru ? pick(r, "Отходим!", "Понял, назад.") : pick(r, "Falling back!", "Got it, pulling back.");
                case RUSH -> ru ? pick(r, "Раш так раш!", "Быстро и громко, понял!") : pick(r, "Rush it is!", "Fast and loud!");
                case ECO -> ru ? pick(r, "Копим, беру пистолет.", "Эко, понял.") : pick(r, "Saving.", "Eco, got it.");
                case FULL_BUY -> ru ? pick(r, "Закупаюсь!", "Беру всё!") : pick(r, "Buying up!", "Full buy!");
                case SPLIT -> ru ? "Разделяемся, беру свою сторону." : "Splitting, taking my side.";
                case COVER_ME -> ru ? pick(r, "Прикрываю!", "Я за тобой, работай.") : pick(r, "Covering!", "Got your back.");
                case NEED_BACKUP -> ru ? pick(r, "Уже бегу!", "Держись, иду!") : pick(r, "On my way!", "Hang on, coming!");
                case GO_A, STACK_A -> ru ? pick(r, "Идём на A!", "A, понял!") : pick(r, "Going A!", "A it is!");
                case GO_B, STACK_B -> ru ? pick(r, "Идём на B!", "B, понял!") : pick(r, "Going B!", "B it is!");
                default -> ru ? pick(r, "Погнали!", "Вперёд!") : pick(r, "Let's go!", "Go go go!");
            };
            bm.botSay(mate.p, reply, 0.7f + r.nextFloat() * 0.6f);
            return;
        }

        // ---- вопросы
        if (has(low, "где", "where") && mate != null) {
            TeamAI t = bm.team(h.squad);
            Player best = null;
            float bestT = -1;
            for (Player p : m.players) {
                if (!p.alive || !p.enemyOf(h)) continue;
                if (t.infoTime[p.id] > bestT && m.time - t.infoTime[p.id] < 25) {
                    bestT = t.infoTime[p.id];
                    best = p;
                }
            }
            String ans;
            if (best == null) ans = ru ? pick(r, "Никого не видел.", "Пока тихо.") : pick(r, "Haven't seen anyone.", "Quiet so far.");
            else {
                var z = m.map.zoneAt(t.infoX[best.id], t.infoZ[best.id]);
                int ago = Math.round(m.time - bestT);
                String zn = z == null ? "?" : z.name(ru);
                ans = ru ? "Последний был: " + zn + (ago > 2 ? ", " + ago + " сек назад" : ", прямо сейчас") + "."
                        : "Last one: " + zn + (ago > 2 ? ", " + ago + "s ago" : ", right now") + ".";
            }
            bm.botSay(mate.p, ans, 0.8f + r.nextFloat() * 0.7f);
            return;
        }
        if (has(low, "сколько", "how many", "осталось") && !has(low, "денег", "money") && mate != null) {
            int n = 0;
            for (Player p : m.players) if (p.alive && p.enemyOf(h)) n++;
            String ans = ru ? (n == 0 ? "Никого не осталось!" : n == 1 ? "Остался один!" : "Их осталось " + n + ".")
                    : (n == 0 ? "None left!" : n == 1 ? "Just one left!" : n + " left.");
            bm.botSay(mate.p, ans, 0.6f + r.nextFloat() * 0.5f);
            return;
        }
        if (has(low, "денег", "деньги", "money", "$") && mate != null && m.cfg.mode == Mode.COMPETITIVE) {
            int said = 0;
            for (BotBrain b : mates) {
                if (said >= 2) break;
                bm.botSay(b.p, (ru ? "У меня $" : "I have $") + b.p.money + ".", 0.6f + said * 0.8f + r.nextFloat() * 0.4f);
                said++;
            }
            return;
        }

        // ---- общение
        if (has(low, "привет", "здаров", "хай", "hello", "hi ", "hey", "салам", "ку ") || low.equals("hi") || low.equals("ку")) {
            int n = 0;
            for (BotBrain b : all) {
                if (n >= 2 || r.nextFloat() < 0.4f) continue;
                String hi = ru ? pick(r, "Привет, " + h.name + "!", "Здарова!", "Хай!", "Привет-привет!") : pick(r, "Hi, " + h.name + "!", "Hey!", "Hello there!");
                bm.botSay(b.p, r.nextBoolean() ? hi : hi + " " + sound(b.p.species, ru, r), 0.6f + n * 0.9f + r.nextFloat() * 0.5f);
                n++;
            }
            return;
        }
        if (has(low, "спасиб", "thank", "thx", "сенкс")) {
            if (mate != null) bm.botSay(mate.p, ru ? pick(r, "Обращайся!", "Не за что!", "Всегда пожалуйста.") : pick(r, "Anytime!", "No problem!"), 0.7f);
            return;
        }
        if (has(low, "молодец", "красав", "класс", "круто", "nice", "good job", "gj", "wp", "лучш")) {
            if (mate != null) bm.botSay(mate.p, ru ? pick(r, "Спасибо!", "Стараюсь!", "Вместе сильнее!") : pick(r, "Thanks!", "Doing my best!"), 0.7f);
            return;
        }
        if (has(low, "нуб", "noob", "туп", "дурак", "idiot", "бот ", "боты")) {
            BotBrain b = mate != null ? mate : any;
            if (b != null) bm.botSay(b.p, ru ? pick(r, "Не ругайся, лучше прикрой.", "Спокойно, сейчас всё сделаем.", "Сам такой :)")
                    : pick(r, "Easy, let's focus.", "Calm down, we got this.", "Rude :)"), 0.9f);
            return;
        }
        if (has(low, "gg", "гг", "good game")) {
            int n = 0;
            for (BotBrain b : all) {
                if (n >= 3 || r.nextFloat() < 0.5f) continue;
                bm.botSay(b.p, pick(r, "gg", "gg wp", ru ? "Хорошая игра!" : "Good game!"), 0.5f + n * 0.7f);
                n++;
            }
            return;
        }
        if (has(low, "как дела", "how are you", "как ты")) {
            if (any != null) bm.botSay(any.p, ru ? pick(r, "Отлично, лапы чешутся пострелять!", "Нормально, жарко тут.") : pick(r, "Great, paws itching for action!", "Fine, it's hot here."), 0.8f);
            return;
        }
        if (has(low, "?")) {
            if (mate != null) bm.botSay(mate.p, ru ? pick(r, "Хм, не знаю.", "Спроси что попроще :)", "Давай по ходу разберёмся.") : pick(r, "Hmm, no idea.", "Let's figure it out as we go."), 0.9f);
            return;
        }
        if (mate != null && r.nextFloat() < 0.45f) bm.botSay(mate.p, ru ? pick(r, "Ага.", "Принял.", "Угу.", "Понял тебя.") : pick(r, "Yep.", "Copy.", "Got it."), 0.8f);
    }

    private static BotBrain firstAlive(List<BotBrain> list, Random r) {
        List<BotBrain> alive = new ArrayList<>();
        for (BotBrain b : list) if (b.p.alive) alive.add(b);
        if (alive.isEmpty()) return list.isEmpty() ? null : list.get(r.nextInt(list.size()));
        return alive.get(r.nextInt(alive.size()));
    }

    /** Реплики после раунда. */
    public static void roundEnd(BotManager bm, Team winner) {
        Match m = bm.m;
        boolean ru = m.cfg.russian;
        Random r = bm.rng;
        if (r.nextFloat() > 0.55f) return;
        BotBrain w = null, l = null;
        for (BotBrain b : bm.brains) {
            if (m.sideOf(b.p.squad) == winner) {
                if (w == null || r.nextBoolean()) w = b;
            } else if (l == null || r.nextBoolean()) l = b;
        }
        if (w != null) bm.botSay(w.p, ru ? pick(r, "Так держать!", "Отличный раунд!", "Изи!", "Ещё один наш.", "Красиво сыграли!")
                : pick(r, "Keep it up!", "Great round!", "Easy!", "One more for us.", "Nice play!"), 1.2f + r.nextFloat());
        if (l != null && r.nextFloat() < 0.7f) bm.botSay(l.p, ru ? pick(r, "Ничего, отыграемся.", "Соберёмся!", "Чуть-чуть не хватило.", "В следующем раунде точно!")
                : pick(r, "We'll get them next time.", "Regroup!", "So close.", "Next round for sure!"), 2.2f + r.nextFloat());
    }
}
