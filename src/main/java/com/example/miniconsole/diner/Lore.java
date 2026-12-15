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
    static final int TELL_ORDER = 6;     // заказ-ловушка: сырое мясо или «для того, кто за тобой» (видно только по словам)

    /** Какие признаки «чужих» действуют в эту ночь (правило растёт от ночи к ночи). */
    static int[] tells(int night) {
        return switch (night) {
            case 1 -> new int[0];
            case 2 -> new int[]{TELL_EYES};
            case 3 -> new int[]{TELL_EYES, TELL_GRIN, TELL_ORDER};
            case 4 -> new int[]{TELL_GRIN, TELL_ORDER, TELL_BACK, TELL_EAR};
            default -> new int[]{TELL_EYES, TELL_ORDER, TELL_BACK, TELL_EAR, TELL_ARMS};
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
            case TELL_ORDER -> t("гость просит сырое мясо или еду «для того, кто стоит за тобой»",
                    "the guest asks for raw meat or food \"for the one standing behind you\"");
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
        b.append(t("5. Если свет стал красным и слышен шёпот — ОНА ищет. Спрячься под стойкой или за полками в подсобке (E). "
                        + "Когда шаги рядом — держи Shift и не дыши.\n",
                "5. If the light turns red and you hear whispers, SHE is searching. Hide under the counter or behind the back room shelves (E). "
                        + "When the steps are close, hold Shift and don't breathe.\n"));
        if (night >= 3) {
            b.append(t("6. На кухне не может быть второго зайчонка. Если у «напарника» нет тени — подойди и прогони его (E).\n",
                    "6. There can't be a second bunny in the kitchen. If your \"coworker\" casts no shadow, walk up and shoo it away (E).\n"));
        }
        b.append(t("7. Детей ночью здесь не бывает. Свет не выключаем ни по чьей просьбе.",
                "7. There are no children here at night. We don't turn off the lights, no matter who asks."));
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

    /** Заказ-ловушка: что говорит гость у кассы. */
    static String trapOrder(int seed) {
        String[] ru = {"Сырую котлету. Без булки. Без огня.", "Кофе. Для того, кто стоит за тобой.", "Две сырые. Он тоже голоден.",
                "Бургер для того, кто сидит у тебя на плечах."};
        String[] en = {"A raw patty. No bun. No fire.", "Coffee. For the one standing behind you.", "Two raw ones. He's hungry too.",
                "A burger for the one sitting on your shoulders."};
        return t(ru[Math.floorMod(seed, ru.length)], en[Math.floorMod(seed, en.length)]);
    }

    // ------------------------------------------------------------------ особые гости
    static final int SP_OLD = 1;      // старик «как в 1987-м» — принять
    static final int SP_DARK = 2;     // «выключите свет» — отказать
    static final int SP_GIRL = 3;     // девочка ищет маму — отказать
    static final int SP_COURIER = 4;  // курьер с посылкой — принять

    static String specialWho(int sp) {
        return switch (sp) {
            case SP_OLD -> t("Старик", "Old man");
            case SP_DARK -> t("Гость в очках", "Guest in shades");
            case SP_GIRL -> t("Девочка", "Little girl");
            case SP_COURIER -> t("Курьер", "Courier");
            default -> "";
        };
    }

    static String specialAsk(int sp) {
        return switch (sp) {
            case SP_OLD -> t("Мне то же, что и в восемьдесят седьмом. Ты ведь помнишь?", "The same as in eighty-seven. You remember, don't you?");
            case SP_DARK -> t("Глаза болят. Выключишь свет в зале? Всего на минутку.", "My eyes hurt. Turn off the lights in the hall? Just for a minute.");
            case SP_GIRL -> t("Вы не видели мою маму? Она пошла в ту дверь... Отведёте меня?", "Have you seen my mom? She went through that door... Will you take me?");
            case SP_COURIER -> t("Доставка! Посылка для ночного сотрудника. Распишитесь.", "Delivery! A package for the night worker. Sign here.");
            default -> "";
        };
    }

    static String specialLabel(int sp) {
        return switch (sp) {
            case SP_OLD -> t("Принять заказ старика", "Take the old man's order");
            case SP_DARK -> t("Выключить свет", "Turn off the lights");
            case SP_GIRL -> t("Отвести к маме", "Take her to mom");
            case SP_COURIER -> t("Расписаться", "Sign for it");
            default -> "";
        };
    }

    static String specialGood(int sp) {
        return switch (sp) {
            case SP_OLD -> t("В восемьдесят седьмом здесь работал зайчонок. Он тоже не ушёл до рассвета. Держи на чай.",
                    "A bunny worked here in eighty-seven. He didn't leave before dawn either. Here's a tip.");
            case SP_DARK -> t("...Жаль. В темноте было бы веселее.", "...Pity. It would've been more fun in the dark.");
            case SP_GIRL -> t("...Ты не мама. Ты не мама. ТЫ НЕ МАМА.", "...You're not mom. You're not mom. YOU'RE NOT MOM.");
            case SP_COURIER -> t("Внутри деньги и записка: «На новую плиту. Не открывай подсобку после пяти».",
                    "Inside: money and a note: \"For a new grill. Don't open the back room after five.\"");
            default -> "";
        };
    }

    static String specialBad(int sp) {
        return switch (sp) {
            case SP_OLD -> t("Ну и ладно. Раньше тут было приветливее.", "Fine. It used to be friendlier here.");
            case SP_DARK -> t("Спасибо. Так намного лучше.", "Thank you. That's much better.");
            case SP_GIRL -> t("Пойдём. Мама ждёт. Мама так долго ждёт.", "Come on. Mom is waiting. Mom has waited so long.");
            case SP_COURIER -> t("Как хотите. Посылка вернётся отправителю.", "Suit yourself. The package goes back to the sender.");
            default -> "";
        };
    }

    // ------------------------------------------------------------------ охота, прятки, двойник
    static String huntStart() {
        return t("Свет стал красным. ОНА ищет тебя. Спрячься: E под стойкой или за полками в подсобке!",
                "The light turned red. SHE is looking for you. Hide: E under the counter or behind the back room shelves!");
    }

    static String huntEnd() {
        return t("Шаги стихли. Она ушла... пока.", "The footsteps faded. She's gone... for now.");
    }

    static String hideLabel(int spot) {
        return spot == 0 ? t("Спрятаться под стойкой", "Hide under the counter") : t("Спрятаться за полками", "Hide behind the shelves");
    }

    static String hidden() {
        return t("Ты спрятался. E — вылезти. Шаги рядом — держи Shift, не дыши!", "You're hiding. E to get out. Steps nearby: hold Shift, don't breathe!");
    }

    static String gasp() {
        return t("Ты вдохнул слишком громко...", "You breathed too loudly...");
    }

    static String fakeLabel() {
        return t("Это не напарник! Прогнать", "That's not a coworker! Shoo it");
    }

    static String fakeArrives() {
        return t("На кухне кто-то в фартуке... но все на месте.", "Someone in an apron is in the kitchen... but everyone is here.");
    }

    static String fakeCaught() {
        return t("Двойник рассыпался. +$3", "The double crumbled. +$3");
    }

    static String fakeStole() {
        return t("Кто-то в фартуке стащил котлету и испачкал столик!", "Someone in an apron stole a patty and messed up a table!");
    }

    static String charmSaved() {
        return t("Заячья лапка защитила тебя. Больше она не поможет этой ночью.", "The rabbit's foot protected you. It won't help again tonight.");
    }

    // ------------------------------------------------------------------ бесконечная смена
    static String endlessTitle() {
        return t("Бесконечная смена", "Endless shift");
    }

    static String endlessFail(String why, int served, int best) {
        return why + t(" Обслужено: ", " Served: ") + served + t(". Рекорд: ", ". Best: ") + best + ".";
    }

    static String tooManyLost() {
        return t("Слишком много гостей ушли без заказа.", "Too many guests left without their order.");
    }

    static String tooManyScares() {
        return t("Тень достала тебя трижды.", "The Shadow got you three times.");
    }

    // ------------------------------------------------------------------ улучшения
    static final String[] UPGRADES = {"shoes", "grill", "coffee", "bell", "charm", "fuse"};
    static final int[] UPGRADE_PRICE = {60, 80, 50, 90, 120, 70};

    static String upgradeName(int i) {
        String[] ru = {"Мягкие кроссовки", "Новая плита", "Турбо-кофемашина", "Колокольчик-оберег", "Заячья лапка", "Запасные пробки"};
        String[] en = {"Soft sneakers", "New grill", "Turbo coffee maker", "Charm bell", "Rabbit's foot", "Spare fuses"};
        return t(ru[i], en[i]);
    }

    static String upgradeDesc(int i) {
        String[] ru = {"Бегаешь быстрее и меньше устаёшь.", "Котлеты жарятся быстрее.", "Кофе и газировка наливаются вдвое быстрее.",
                "Гости ждут дольше и меньше злятся.", "Один раз за ночь Тень тебя не достанет.", "Свет сам возвращается через 20 секунд."};
        String[] en = {"Run faster and tire less.", "Patties cook faster.", "Coffee and soda pour twice as fast.",
                "Guests wait longer before getting angry.", "Once per night the Shadow can't get you.", "Power comes back by itself after 20 seconds."};
        return t(ru[i], en[i]);
    }

    // ------------------------------------------------------------------ тайная концовка
    static String secretEnding() {
        return t("Шесть утра. Свет не гаснет. В подсобке пусто: на полке нет головы костюма.\n\n"
                        + "На стойке лежит старый бейдж: «Ночной сотрудник, 1987». Фото — зайчонок в красной бабочке. Твоё лицо.\n\n"
                        + "Тень была им — первым ночным сотрудником, которого не выпустили до рассвета. Каждую ночь она проверяла, "
                        + "заметит ли новый зайчонок чужих, не нарушит ли правила, не откроет ли дверь тем, кому нельзя.\n\n"
                        + "Ты не пустил ни одного. Ты читал все записки. Ты не взял трубку.\n\n"
                        + "Дверь подсобки открыта, а за ней — утро. Настоящее. Тень машет тебе с порога и растворяется в солнце.\n\n"
                        + "Тайная концовка: «Смена сдана».",
                "Six in the morning. The lights stay on. The back room is empty: the costume head is gone from the shelf.\n\n"
                        + "An old badge lies on the counter: \"Night worker, 1987\". The photo shows a bunny in a red bow tie. Your face.\n\n"
                        + "The Shadow was him, the first night worker who was never let out before dawn. Every night it tested whether "
                        + "the new bunny would spot the wrong ones, keep the rules, and not open the door to those who must not enter.\n\n"
                        + "You let none of them in. You read every note. You didn't answer the phone.\n\n"
                        + "The back room door is open, and behind it is morning. A real one. The Shadow waves from the doorway and melts in the sun.\n\n"
                        + "Secret ending: \"Shift handed over\".");
    }
}
