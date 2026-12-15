package com.example.miniconsole.diner.net;

/**
 * Одно сообщение мультиплеера Мяу Steam (в обе стороны). Не знает про Minecraft: в игре его оборачивают пакеты
 * {@code net/PartyPayload}, в проверках передают напрямую.
 *
 * @param op   действие ({@code C_*} — клиент → сервер, {@code S_*} — сервер → клиент)
 * @param game номер игры ({@code G_*})
 * @param arg  номер комнаты, место игрока или код отказа — зависит от действия
 * @param data полезная нагрузка (настройки комнаты, состояние игры)
 */
public record PartyMsg(int op, int game, int arg, byte[] data) {
    public static final int G_RUNNER = 0;
    public static final int G_BOOM = 1;
    public static final int G_COURIER = 2;
    public static final int G_DINER = 3;
    public static final int G_MYSTERY = 4;
    public static final int GAMES = 5;

    public static final int C_LIST = 0;       // список комнат игры (заодно «я жив»)
    public static final int C_CREATE = 1;     // data — настройки
    public static final int C_JOIN = 2;       // arg — комната
    public static final int C_LEAVE = 3;
    public static final int C_START = 4;      // только хозяин
    public static final int C_SETTINGS = 5;   // только хозяин; data — настройки
    public static final int C_DATA = 6;       // arg — кому: ALL, 0 — хозяину, иначе место игрока
    public static final int C_REOPEN = 7;     // хозяин: матч окончен, комната снова ждёт
    public static final int C_RECORD = 8;     // arg — таблица рекордов, data — int результат (сервер хранит лучший)
    public static final int C_RECORDS = 9;    // arg — таблица: прислать лучших

    public static final int S_ROOMS = 100;    // data — список комнат
    public static final int S_ROOM = 101;     // data — моя комната
    public static final int S_CLOSED = 102;   // меня больше нет в комнате; arg — причина R_*
    public static final int S_DENIED = 103;   // arg — причина R_*
    public static final int S_DATA = 104;     // arg — от кого (место)
    public static final int S_RECORDS = 105;  // arg — таблица, data — список лучших

    /** Таблицы рекордов сервера. */
    public static final int B_RUN_SCORE = 0;
    public static final int B_BOOM_WAVE = 1;
    public static final int B_BOOM_WINS = 2;
    public static final int B_MYS_KILLER = 3;
    public static final int B_MYS_SOAKS = 4;
    public static final int BOARDS = 5;

    public static final int ALL = -1;
    public static final int MAX_DATA = 6000;

    public static final int R_LEFT = 0;
    public static final int R_HOST_LEFT = 1;
    public static final int R_FULL = 2;
    public static final int R_STARTED = 3;
    public static final int R_GONE = 4;
    public static final int R_TIMEOUT = 5;
    public static final int R_BUSY = 6;       // на сервере слишком много комнат

    public static final byte[] EMPTY = new byte[0];

    public static int maxPlayers(int game) {
        return game == G_DINER ? 3 : game == G_MYSTERY ? 8 : 4;
    }
}
