package com.example.miniconsole.diner;

/**
 * Новое содержимое BUNNY'S DINER: правила ночной смены, «не те» гости (подменыши), звонки ночного телефона.
 * Тексты на двух языках (язык — как у Minecraft).
 */
final class Lore {
    private Lore() {
    }

    static String t(String ru, String en) {
        return Tr.isEnglish() ? en : ru;
    }

    // ------------------------------------------------------------------ подменыши
    static final int TELL_NONE = 0;
    static final int TELL_EYES = 1;      // глаза светятся красным
    static final int TELL_GRIN = 2;      // слишком широкая чёрная улыбка
    static final int TELL_BACK = 3;      // голова повёрнута назад
    static final int TELL_EAR = 4;       // лишнее ухо посередине головы
    static final int TELL_ARMS = 5;      // руки до колен

    /** Какие признаки «чужих» действуют в эту ночь (правило растёт от ночи к ночи). */
    static int[] tells(int night) {
        return switch (night) {
            case 1 -> new int[0];
            case 2 -> new int[]{TELL_EYES};
            case 3 -> new int[]{TELL_EYES, TELL_GRIN};
            case 4 -> new int[]{TELL_GRIN, TELL_BACK, TELL_EAR};
            default -> new int[]{TELL_EYES, TELL_BACK, TELL_EAR, TELL_ARMS};
        };
    }

    /** Вероятность, что новый гость — «не тот». */
    static float mimicChance(int night) {
        return switch (night) {
            case 1 -> 0.0F;
            case 2 -> 0.2F;
            case 3 -> 0.24F;
            case 4 -> 0.28F;
            default -> 0.3F;
        };
    }

    static String tellRule(int tell) {
        return switch (tell) {
            case TELL_EYES -> t("у гостя светятся глаза (красным)", "the guest's eyes glow (red)");
            case TELL_GRIN -> t("у гостя слишком широкая чёрная улыбка", "the guest has a grin that is too wide and black");
            case TELL_BACK -> t("лицо гостя смотрит назад, а идёт он вперёд", "the guest's face looks backwards while walking forward");
            case TELL_EAR -> t("у гостя три уха (одно — посередине)", "the guest has three ears (one in the middle)");
            case TELL_ARMS -> t("у гостя руки до самых колен", "the guest's arms reach down to the knees");
            default -> "";
        };
    }

    /** Строка на карточке ночи о новом правиле. */
    static String nightRule(int night) {
        int[] ts = tells(night);
        if (ts.length == 0) {
            return t("Совет: у стены кухни висит телефон. Иногда он звонит.", "Tip: there is a phone on the kitchen wall. Sometimes it rings.");
        }
        return t("Новое правило: не обслуживай, если ", "New rule: don't serve them if ") + tellRule(ts[ts.length - 1]) + ".";
    }

    /** Полный лист правил у телефона. */
    static String rulesTitle() {
        return t("Правила ночной смены", "Night shift rules");
    }

    static String rulesText(int night) {
        StringBuilder b = new StringBuilder();
        b.append(t("1. Обслуживай гостей быстро и вежливо. Убирай столики.\n",
                "1. Serve guests quickly and politely. Clean the tables.\n"));
        b.append(t("2. Если погас свет — иди к щитку в подсобке. Не бегай в темноте без нужды.\n",
                "2. If the lights go out, go to the fuse box in the back room. Don't run in the dark for no reason.\n"));
        int[] ts = tells(night);
        if (ts.length > 0) {
            b.append(t("3. Иногда приходят НЕ ТЕ гости. Не принимай у них заказ: нажми R у кассы, чтобы отказать. Признаки этой ночи:\n",
                    "3. Sometimes the WRONG guests come in. Don't take their order: press R at the register to refuse. Tonight's signs:\n"));
            for (int tll : ts) {
                b.append("   • ").append(tellRule(tll)).append('\n');
            }
            b.append(t("   Откажешь обычному гостю — он обидится и уйдёт. Пустишь троих чужих — смена закончится.\n",
                    "   Refuse a normal guest and they will leave upset. Let three wrong ones in and the shift is over.\n"));
        }
        if (night >= 3) {
            b.append(t("4. После 3:00 НЕ БЕРИ ТРУБКУ. Кто бы ни звонил.\n", "4. After 3 AM DO NOT ANSWER THE PHONE. No matter who calls.\n"));
        } else {
            b.append(t("4. На звонки отвечай. Это может быть важно.\n", "4. Answer the phone. It may be important.\n"));
        }
        b.append(t("5. Если кто-то в зале смотрит на тебя слишком долго — не смотри в ответ.",
                "5. If someone in the hall stares at you for too long, don't stare back."));
        return b.toString();
    }

    static String caught(int i) {
        String[] ru = {"...Ты заметил.", "Как жаль. Я так хотел поесть.", "Ещё увидимся. Ночью.", "Хорошие глазки. Береги их."};
        String[] en = {"...You noticed.", "What a pity. I was so hungry.", "See you later. Tonight.", "Nice eyes. Take care of them."};
        return t(ru[i % ru.length], en[i % en.length]);
    }

    static String wrongRefuse() {
        return t("Обычный гость обиделся и ушёл. Присмотрись внимательнее.", "A normal guest got upset and left. Look more carefully.");
    }

    static String mimicReveal() {
        return t("Гость за столиком встал. Его лицо... это не он.", "The guest at the table stood up. Its face... that's not them.");
    }

    static String mimicFail() {
        return t("Слишком много чужих за столиками. Они больше не притворяются.", "Too many wrong guests at the tables. They stopped pretending.");
    }

    // ------------------------------------------------------------------ телефон
    static String phoneWho() {
        return t("Телефон", "Phone");
    }

    /** Обычный звонок: подсказки и история забегаловки. */
    static String call(int night, int n) {
        String[][] ru = {
                {"Алло? Это хозяин. Ты справишься. Просто не выходи на парковку после полуночи.",
                        "Привет, это прошлая смена. Если услышишь стук в подсобке — сходи проверь, сразу станет тише.",
                        "Ошиблись номером... хотя нет. Скажи, у вас ещё работает тот костюм кролика?"},
                {"Это хозяин. Сегодня приходят... разные. Глаза. Смотри им в глаза, прежде чем брать деньги.",
                        "Тише... Они не любят, когда их узнают. Но ещё больше не любят, когда их пускают за стол.",
                        "Проверка связи. Если свет погаснет — щиток справа в подсобке. Не перепутай с дверью."},
                {"Если у гостя улыбка шире лица — это не гость. Отказывай, даже если он вежлив.",
                        "Ты слышишь? На том конце кто-то дышит. Нет, это не я. Я звоню из дома.",
                        "Запомни: после трёх часов телефон звонит не люди."},
                {"Они учатся. Теперь они путают уши и поворачивают головы. Будь внимательнее.",
                        "Прошлый ночной сотрудник тоже читал правила. Потом перестал. Не будь как он.",
                        "Я видел твою смену на камере. Рядом с тобой стоял кто-то. Ты один?"},
                {"Последняя ночь. Если доживёшь до шести — уходи и не оглядывайся.",
                        "Руки. Смотри на руки. У настоящих гостей они короче.",
                        "Он придёт в пять. Он всегда заказывает одно и то же."}};
        String[][] en = {
                {"Hello? It's the owner. You'll be fine. Just don't go out to the parking lot after midnight.",
                        "Hi, it's the last shift. If you hear knocking in the back room, go check, it'll get quieter.",
                        "Wrong number... no, wait. Tell me, does that bunny costume still work?"},
                {"It's the owner. Different... ones come tonight. Eyes. Look at their eyes before taking money.",
                        "Shh... They don't like being recognized. But they like being let to a table even less.",
                        "Line check. If the lights go out, the fuse box is on the right in the back room. Don't confuse it with the door."},
                {"If a guest's smile is wider than their face, it's not a guest. Refuse, even if they're polite.",
                        "Do you hear that? Someone is breathing on the line. No, it's not me. I'm calling from home.",
                        "Remember: after three o'clock it's not people who call."},
                {"They are learning. Now they mix up ears and turn their heads. Be more careful.",
                        "The previous night worker read the rules too. Then he stopped. Don't be like him.",
                        "I saw your shift on the camera. Someone was standing next to you. Are you alone?"},
                {"Last night. If you make it to six, leave and don't look back.",
                        "Hands. Look at the hands. Real guests have shorter arms.",
                        "He'll come at five. He always orders the same thing."}};
        int i = Math.max(0, Math.min(4, night - 1));
        String[] a = Tr.isEnglish() ? en[i] : ru[i];
        return a[Math.floorMod(n, a.length)];
    }

    /** Звонок после 3:00 — его нельзя было брать. */
    static String badCall(int n) {
        String[] ru = {"...я вижу тебя. Ты стоишь у телефона.", "Не клади трубку. Обернись.", "*дыхание* ...двое за третьим столиком. Нет. Трое.",
                "Ты нарушил правило. Теперь моя очередь."};
        String[] en = {"...I see you. You're standing by the phone.", "Don't hang up. Turn around.", "*breathing* ...two at table three. No. Three.",
                "You broke the rule. Now it's my turn."};
        return t(ru[Math.floorMod(n, ru.length)], en[Math.floorMod(n, en.length)]);
    }

    static String ignoredBad() {
        return t("Телефон замолчал. Правильно, что не взял трубку.", "The phone went silent. Good thing you didn't answer.");
    }

    static String missedCall() {
        return t("Звонок пропущен.", "Missed call.");
    }
}
