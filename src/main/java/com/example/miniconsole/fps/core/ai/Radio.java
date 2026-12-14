package com.example.miniconsole.fps.core.ai;

/** Радиосообщения и фразы ботов (по-русски и по-английски). %s — зона/имя. */
public enum Radio {
    // команды (Z)
    COVER_ME("Прикройте меня!", "Cover me!", 0),
    HOLD("Держите позицию.", "Hold this position.", 0),
    REGROUP("Перегруппироваться!", "Regroup, team!", 0),
    FOLLOW_ME("За мной!", "Follow me!", 0),
    GO_A("Идём на A!", "Go A!", 0),
    GO_B("Идём на B!", "Go B!", 0),
    STORM("Штурмуем!", "Storm the front!", 0),
    FALL_BACK("Отходим!", "Fall back!", 0),
    // ответы (X)
    AFFIRM("Так точно.", "Affirmative.", 1),
    NEGATIVE("Отрицательно.", "Negative.", 1),
    ENEMY_SPOTTED("Вижу врага: %s", "Enemy spotted: %s", 1),
    NEED_BACKUP("Нужна помощь: %s!", "Need backup at %s!", 1),
    CLEAR("Чисто: %s", "Sector clear: %s", 1),
    IN_POSITION("На позиции: %s", "In position: %s", 1),
    REPORTING("Докладываю: %s", "Reporting in: %s", 1),
    // тактика (C)
    ECO("Экономим этот раунд.", "Eco round, save money.", 2),
    FULL_BUY("Закупаемся полностью!", "Full buy!", 2),
    STACK_A("Все на A.", "Stack A.", 2),
    STACK_B("Все на B.", "Stack B.", 2),
    SPLIT("Разделяемся.", "Split up.", 2),
    RUSH("Быстро в лоб, без остановок!", "Rush, don't stop!", 2),
    DEFAULT_PLAY("Играем от информации.", "Default, play for info.", 2),
    // только боты
    MANY("Их много на %s!", "Lots of them at %s!", 3),
    ROTATE("Иду на %s.", "Rotating to %s.", 3),
    TAKE("Беру %s.", "I'll take %s.", 3),
    BOMB_DOWN("Бомба упала: %s", "Bomb dropped: %s", 3),
    PLANTING("Ставлю бомбу!", "Planting the bomb!", 3),
    PLANTED("Бомба на %s!", "Bomb planted at %s!", 3),
    DEFUSING("Разминирую, прикройте!", "Defusing, cover me!", 3),
    NICE("Красиво!", "Nice shot!", 3),
    WP("Молодец.", "Well played.", 3),
    HURT("Он почти мёртв!", "He's one shot!", 3),
    LAST("Я последний, держусь.", "I'm the last one, holding.", 3),
    FLASH_OUT("Флешка!", "Flashbang out!", 3),
    SMOKE_OUT("Дым!", "Smoke out!", 3),
    NADE_OUT("Граната!", "Fire in the hole!", 3),
    MOLLY_OUT("Огонь!", "Molly out!", 3),
    SAVING("Сохраняю оружие.", "Saving my weapon.", 3),
    DROP("Держи, лови ствол!", "Here, take this gun!", 3),
    THANKS("Спасибо!", "Thanks!", 3),
    SORRY("Извини.", "Sorry.", 3),
    LURK("Обхожу через %s.", "Flanking through %s.", 3),
    WAITING("Жду команду на %s.", "Waiting at %s.", 3),
    GO_GO("Пошли, пошли!", "Go, go, go!", 3),
    RETAKE("Собираемся и возвращаем точку!", "Group up, let's retake!", 3),
    GG("gg", "gg", 3),
    NO_AMMO("Перезаряжаюсь!", "Reloading!", 3);

    public final String ru, en;
    public final int menu;

    Radio(String ru, String en, int menu) {
        this.ru = ru;
        this.en = en;
        this.menu = menu;
    }

    public String text(boolean russian, String arg) {
        String t = russian ? ru : en;
        return arg == null ? t.replace(": %s", "").replace(" %s", "") : String.format(t, arg);
    }

    public static Radio[] menu(int k) {
        java.util.List<Radio> out = new java.util.ArrayList<>();
        for (Radio r : values()) if (r.menu == k) out.add(r);
        return out.toArray(new Radio[0]);
    }
}
