package com.example.miniconsole.movers;



import com.example.miniconsole.diner.Tr;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;
import com.example.miniconsole.diner.net.Wire;

import java.io.DataInputStream;
import java.io.IOException;

/** Экраны «Хлопушек»: меню, выбор арены, матч, пауза, итоги и игра с друзьями. */
public final class BoomUi implements MSoft {
    static final int MENU = 0;
    static final int SETUP = 1;
    static final int PLAY = 2;
    static final int PAUSE = 3;
    static final int END = 4;
    static final int LOBBY = 5;
    static final int HELP = 6;
    static final int CHEST = 7;
    static final int RECORDS = 8;
    static final int WARDROBE = 9;
    static final String[] STYLES = {Tr.t("Обычное"), Tr.t("Огненное"), Tr.t("Ледяное"), Tr.t("Сердечки"), Tr.t("Неон"), Tr.t("Звёздное"), Tr.t("Золото")};
    static final String[] ITEM_NAMES = {"", Tr.t("Ещё хлопушка"), Tr.t("Дальше взрыв"), Tr.t("Скорость"), Tr.t("Пинок"), Tr.t("Щит"), Tr.t("Призрак"), Tr.t("Монетка"),
            Tr.t("Липучка x3"), Tr.t("Пульт"), Tr.t("Перчатка"), Tr.t("Зеркало")};
    static final String[] ITEM_INFO = {"", Tr.t("Можно ставить на одну больше"), Tr.t("Луч конфетти длиннее"), Tr.t("Бегаешь быстрее"),
            Tr.t("Толкай хлопушки"), Tr.t("Спасёт от одного взрыва"), Tr.t("Проходишь сквозь коробки"), "",
            Tr.t("Хлопушка прилипает к тому, в кого попала"), Tr.t("E — взорвать свои хлопушки, когда захочешь"),
            Tr.t("E — бросить хлопушку через стены"), Tr.t("Отражает взрыв обратно")};

    private static final String[] MAPS = {Tr.t("Лужайка"), Tr.t("Каток"), Tr.t("Фабрика"), Tr.t("Порталы"), Tr.t("Кондитерская"),
            Tr.t("Тёмный сад"), Tr.t("Поршни"), Tr.t("Батуты")};
    private static final String[] MAP_INFO = {Tr.t("Классическая арена среди клумб"), Tr.t("Скользкий лёд посередине: тормозить поздно"),
            Tr.t("Ленты конвейера везут котиков и хлопушки"), Tr.t("Шаг в портал переносит на другой край"),
            Tr.t("Много коробок и крупные сладкие островки"), Tr.t("Темно: видно только вокруг тебя и огней"),
            Tr.t("Плиты выезжают из пола и толкают всех"), Tr.t("Батут перебрасывает через стены")};
    private static final String[] MODE_NAMES = {Tr.t("Классика"), Tr.t("Команды 2 на 2"), Tr.t("Корона"), Tr.t("Монетки"), Tr.t("Волны")};
    private static final String[] MODE_INFO = {Tr.t("Останься последним. Игра до 3 побед"), Tr.t("Ты и сосед по цвету против пары. До 3 побед"),
            Tr.t("Удержи корону 25 секунд. Выбыл? Вернёшься"), Tr.t("Собери 20 монет или больше всех за 2:30"),
            Tr.t("Вместе против волн пылесосов. Между волнами лавка")};
    private static final String[] LEVELS = {Tr.t("Новичок"), Tr.t("Обычный"), Tr.t("Ловкий"), Tr.t("Мастер")};

    private final BoomProgress p;
    private final MAudio audio;
    private final KWid w;
    private final PartyClient net;
    private final String playerName;
    private final BoomView view = new BoomView();
    private final PartyLobby lobby;
    int screen = MENU;
    BoomGame game;
    private final BoomBot[] bots = new BoomBot[4];
    private BoomGame demo;
    private final BoomBot[] demoBots = new BoomBot[4];
    private boolean exit;
    private boolean online;
    private int me;
    private int seenMatch;
    private float sendT;
    private float acc;
    private final int[] held = new int[5];
    private int stamp;
    private int pressNo;
    private final int[] lastPress = new int[4];
    private final int[] netDir = new int[4];
    private boolean recorded;
    private float scale = 2;
    private float t;
    private String toast = "";
    private float toastT;
    private int actNo;
    private int buyNo;
    private int buyPick = -1;
    private final int[] lastAct = new int[4];
    private final int[] lastBuy = new int[4];
    private final int[] levels = new int[4];
    private final Meta.Chest chest = new Meta.Chest();
    private final java.util.Random chestRnd = new java.util.Random();
    private int chestBack = MENU;
    private int levelBefore;
    private int xpGain;
    private int chestsGain;
    private String serverNote = "";
    private int recBoard = com.example.miniconsole.diner.net.PartyMsg.B_BOOM_WINS;
    private float recT;
    private int hatPick;
    private int stylePick;
    /** Мои силы в прошлом кадре — чтобы подсказать, что подобрал. */
    private int powersSeen = -1;
    private float profileT;

    public BoomUi(BoomProgress p, MAudio audio, PartyClient net, String playerName) {
        this.p = p;
        this.audio = audio;
        this.net = net;
        this.playerName = playerName == null || playerName.isEmpty() ? Tr.t("Ты") : playerName;
        this.w = new KWid(audio);
        this.lobby = new PartyLobby(w, new PartyLobby.Option[]{
                new PartyLobby.Option(Tr.t("Арена"), MAPS),
                new PartyLobby.Option(Tr.t("Режим"), MODE_NAMES),
                new PartyLobby.Option(Tr.t("Боты на свободных местах"), new String[]{Tr.t("Обычные"), Tr.t("Ловкие"), Tr.t("Мастера"), Tr.t("Новички"), Tr.t("Без ботов")})});
        audio.music("music_menu");
    }

    // ------------------------------------------------------------------ MSoft
    @Override
    public boolean exitRequested() {
        boolean e = exit;
        exit = false;
        return e;
    }

    @Override
    public boolean inPlay() {
        return false;
    }

    @Override
    public boolean inMatch() {
        return screen == PLAY;
    }

    @Override
    public boolean wantsKeys() {
        return screen == PLAY;
    }

    @Override
    public void keys(boolean up, boolean left, boolean down, boolean right, boolean run) {
        boolean[] now = {false, left, right, up, down};
        for (int d = 1; d <= 4; d++) {
            if (!now[d]) {
                held[d] = 0;
            } else if (held[d] == 0) {
                held[d] = ++stamp;
            }
        }
    }

    /** Из зажатых направлений действует нажатое последним. */
    private int direction() {
        int d = 0;
        int best = 0;
        for (int i = 1; i <= 4; i++) {
            if (held[i] > best) {
                best = held[i];
                d = i;
            }
        }
        return d;
    }

    @Override
    public void look(float dx, float dy) {
    }

    @Override
    public void mouseGrab() {
    }

    @Override
    public void scrolled(double dy) {
    }

    @Override
    public void pixelScale(float k) {
        scale = k;
    }

    @Override
    public void key(int code) {
        if (screen == PLAY && game != null && game.phase == BoomGame.SHOP && code >= 49 && code <= 52) {
            buy(code - 49);
        } else if (screen == PLAY && (code == 32 || code == 257)) {
            if (online && !net.host()) {
                pressNo++;
                sendT = 0;
            } else if (game != null && game.players[me].alive) {
                game.players[me].wantBomb = true;
            }
        } else if (screen == PLAY && code == 69) {
            // E — действие: пульт, перчатка, дуновение призрака (без особых сил — поставить хлопушку)
            if (online && !net.host()) {
                actNo++;
                sendT = 0;
            } else if (game != null && (game.players[me].alive || game.players[me].spirit)) {
                game.players[me].wantAct = true;
            }
        } else if (code == 256) {
            switch (screen) {
                case PLAY -> screen = PAUSE;
                case PAUSE -> screen = PLAY;
                case SETUP, HELP, RECORDS, WARDROBE -> screen = MENU;
                case CHEST -> {
                    if (!chest.active()) {
                        screen = chestBack;
                    }
                }
                case LOBBY -> {
                    net.leave();
                    screen = MENU;
                }
                case END -> toMenu();
                default -> exit = true;
            }
        } else if (code == 257) {
            if (screen == MENU) {
                screen = SETUP;
            } else if (screen == SETUP) {
                startSolo();
            }
        }
    }

    @Override
    public void closed() {
        if (net != null) {
            net.leave();
        }
        if (online) {
            toMenu();
        } else if (screen == PLAY) {
            screen = PAUSE;
        }
    }

    // ------------------------------------------------------------------ матч
    private void toMenu() {
        game = null;
        online = false;
        screen = MENU;
        audio.music("music_menu");
    }

    /** Покупка в лавке «Волн». */
    private void buy(int k) {
        if (game == null || game.phase != BoomGame.SHOP) {
            return;
        }
        if (online && !net.host()) {
            buyNo++;
            buyPick = k;
            sendT = 0;
        } else {
            game.players[me].wantBuy = k;
        }
    }

    void startSolo() {
        online = false;
        me = 0;
        java.util.Arrays.fill(levels, 0);
        levels[0] = Meta.level(p.xp);
        game = new BoomGame(p.map, p.mode, System.nanoTime());
        game.add(0, playerName, false);
        // в командах 0 и 1 — напарники, поэтому бот-напарник садится первым
        int count = p.mode == BoomGame.TEAMS ? 3 : p.mode == BoomGame.WAVES ? p.allies : p.bots;
        String[] names = {Tr.t("Пончик"), Tr.t("Ириска"), Tr.t("Бублик")};
        for (int i = 0; i < 4; i++) {
            bots[i] = null;
        }
        int[] order = {2, 1, 3};
        for (int k = 0; k < count; k++) {
            int s = p.mode == BoomGame.TEAMS || p.mode == BoomGame.WAVES ? k + 1 : order[k];
            game.add(s, names[k], true);
            // в «Волнах» напарники — всегда толковые
            bots[s] = new BoomBot(s, p.mode == BoomGame.WAVES ? Math.max(BoomBot.HARD, p.level) : p.level, System.nanoTime() + k);
        }
        begin();
    }

    private void begin() {
        game.startRound();
        recorded = false;
        acc = 0;
        screen = PLAY;
        toast = "";
        powersSeen = -1;
        profileT = 0;
        audio.music("music_play");
    }

    private void startOnline() {
        online = true;
        me = net.slot;
        java.util.Arrays.fill(levels, 0);
        levels[me] = Meta.level(p.xp);
        java.util.Arrays.fill(lastAct, 0);
        java.util.Arrays.fill(lastBuy, 0);
        actNo = 0;
        buyNo = 0;
        int map = PartyLobby.value(net.settings, 0, optionsMap());
        int mode = PartyLobby.value(net.settings, 1, optionsMode());
        int bi = net.settings.length > 2 ? net.settings[2] : 0;
        game = new BoomGame(map, mode, net.seed);
        int[] botLevels = {BoomBot.NORMAL, BoomBot.HARD, BoomBot.MASTER, BoomBot.EASY, -1};
        int level = botLevels[Math.max(0, Math.min(4, bi))];
        String[] names = {Tr.t("Пончик"), Tr.t("Ириска"), Tr.t("Бублик"), Tr.t("Кекс")};
        for (int i = 0; i < 4; i++) {
            bots[i] = null;
            lastPress[i] = 0;
            netDir[i] = 0;
            if (net.present(i)) {
                game.add(i, net.name(i), false);
            } else if (level >= 0) {
                game.add(i, names[i], true);
                bots[i] = new BoomBot(i, level, net.seed + i);
            }
        }
        pressNo = 0;
        begin();
    }

    private static PartyLobby.Option[] optionsMap() {
        return new PartyLobby.Option[]{new PartyLobby.Option("", MAPS)};
    }

    private static PartyLobby.Option[] optionsMode() {
        return new PartyLobby.Option[]{new PartyLobby.Option("", MODE_NAMES), new PartyLobby.Option("", MODE_NAMES)};
    }

    private void network(float dt) {
        if (net == null) {
            return;
        }
        net.tick(dt, screen == LOBBY);
        if (net.inRoom() && net.started && net.matchNo != seenMatch) {
            seenMatch = net.matchNo;
            startOnline();
        }
        if (!online || game == null) {
            return;
        }
        if (!net.inRoom()) {
            toMenu();
            screen = LOBBY;
            return;
        }
        if (!net.started) {
            game = null;
            online = false;
            screen = LOBBY;
            audio.music("music_menu");
            return;
        }
        for (PartyClient.Data d = net.poll(); d != null; d = net.poll()) {
            try {
                DataInputStream in = Wire.read(d.data());
                int type = in.readUnsignedByte();
                if (type == 1 && net.host() && d.from() > 0 && d.from() < 4) {
                    int dir = in.readUnsignedByte();
                    int press = in.readInt();
                    int act = in.readInt();
                    int buyN = in.readInt();
                    int buyK = in.readByte();
                    netDir[d.from()] = dir <= 4 ? dir : 0;
                    if (press != lastPress[d.from()]) {
                        lastPress[d.from()] = press;
                        game.players[d.from()].wantBomb = true;
                    }
                    if (act != lastAct[d.from()]) {
                        lastAct[d.from()] = act;
                        game.players[d.from()].wantAct = true;
                    }
                    if (buyN != lastBuy[d.from()]) {
                        lastBuy[d.from()] = buyN;
                        game.players[d.from()].wantBuy = buyK;
                    }
                } else if (type == 2 && !net.host() && d.from() == 0) {
                    int ev = in.readInt();
                    game.read(in, me);
                    sound(ev);
                } else if (type == 9 && d.from() >= 0 && d.from() < 4) {
                    levels[d.from()] = in.readUnsignedByte();
                }
            } catch (IOException ignored) {
                // битый пакет пропускаем
            }
        }
        if (net.host()) {
            for (int i = 1; i < 4; i++) {
                if (game.players[i].here && !game.players[i].bot && !net.present(i)) {
                    game.botTakeOver(i);
                    bots[i] = new BoomBot(i, BoomBot.NORMAL, i);
                    say(Tr.t("Игрок вышел, за него играет бот"));
                }
            }
        }
    }

    private void simulate(float dt) {
        BoomGame g = game;
        if (online && !net.host()) {
            g.players[me].dir = screen == PLAY ? direction() : 0;
            g.guestTick(dt, me);
            sendT -= dt;
            if (sendT <= 0) {
                sendT = 0.066F;
                int dir = g.players[me].dir;
                int press = pressNo;
                int act = actNo;
                int bn = buyNo;
                int bk = buyPick;
                net.data(0, Wire.pack(o -> {
                    o.writeByte(1);
                    o.writeByte(dir);
                    o.writeInt(press);
                    o.writeInt(act);
                    o.writeInt(bn);
                    o.writeByte(bk);
                }));
            }
            profile(dt);
            return;
        }
        g.players[me].dir = screen == PLAY ? direction() : 0;
        if (online) {
            for (int i = 1; i < 4; i++) {
                if (g.players[i].here && !g.players[i].bot) {
                    g.players[i].dir = netDir[i];
                }
            }
        }
        // мелкие шаги: на любой частоте кадров игра идёт одинаково
        acc = Math.min(0.2F, acc + dt);
        while (acc >= 1 / 60.0F) {
            acc -= 1 / 60.0F;
            for (int i = 0; i < 4; i++) {
                if (bots[i] != null && g.players[i].bot) {
                    bots[i].tick(g, 1 / 60.0F);
                }
            }
            g.tick(1 / 60.0F);
        }
        if (online) {
            sendT -= dt;
            if (sendT <= 0) {
                sendT = 0.066F;
                int ev = g.events;
                g.events = 0;
                net.data(PartyMsg.ALL, Wire.pack(o -> {
                    o.writeByte(2);
                    o.writeInt(ev);
                    g.write(o);
                }));
                sound(ev);
            }
            profile(dt);
        } else {
            sound(g.events);
            g.events = 0;
        }
    }

    /** Раз в несколько секунд рассказываем остальным свой уровень (для значка у имени). */
    private void profile(float dt) {
        profileT -= dt;
        if (profileT <= 0) {
            profileT = 4.0F;
            int lv = Math.min(255, Meta.level(p.xp));
            net.data(PartyMsg.ALL, Wire.pack(o -> {
                o.writeByte(9);
                o.writeByte(lv);
            }));
        }
    }

    /** Имя игрока с уровнем в квадратных скобках (у ботов уровня нет). */
    private String nameOf(int i) {
        BoomGame.Player pl = game.players[i];
        String n = i == me ? Tr.t("Ты") : pl.name;
        return levels[i] > 0 && !pl.bot ? "[" + levels[i] + "] " + n : n;
    }

    private void sound(int ev) {
        if ((ev & BoomGame.E_THROW) != 0) {
            audio.sfx("kick", 0.8F, 0.8F);
        }
        if ((ev & BoomGame.E_MIRROR) != 0) {
            audio.sfx("shield", 1.6F, 1.0F);
        }
        if ((ev & BoomGame.E_STICK) != 0) {
            audio.sfx("place", 0.6F, 1.0F);
        }
        if ((ev & BoomGame.E_WAVE) != 0) {
            audio.sfx("hurry", 1.2F, 0.9F);
            if (game != null) {
                say(Tr.t("Волна ") + game.wave + (game.wave % 5 == 0 ? Tr.t(": король пылесосов!") : ""));
            }
        }
        if ((ev & BoomGame.E_ENEMY) != 0) {
            audio.sfx("coin", 0.9F, 0.9F);
        }
        if ((ev & BoomGame.E_HIT) != 0) {
            audio.sfx("kick", 1.5F, 0.6F);
        }
        if ((ev & BoomGame.E_BLOW) != 0) {
            audio.sfx("portal", 0.8F, 0.6F);
        }
        if ((ev & BoomGame.E_JUMP) != 0) {
            audio.sfx("portal", 1.7F, 0.8F);
        }
        if ((ev & BoomGame.E_PISTON) != 0) {
            audio.sfx("fall", 1.4F, 0.5F);
        }
        if ((ev & BoomGame.E_BUY) != 0) {
            audio.sfx("coin", 1.3F, 0.9F);
        }
        if ((ev & BoomGame.E_BOOM) != 0) {
            audio.sfx("boom", 1.0F, 0.9F);
        }
        if ((ev & BoomGame.E_PLACE) != 0) {
            audio.sfx("place", 1.0F, 0.7F);
        }
        if ((ev & BoomGame.E_ITEM) != 0) {
            audio.sfx("item", 1.0F, 0.8F);
        }
        if ((ev & BoomGame.E_COIN) != 0) {
            audio.sfx("coin", 1.1F, 0.8F);
        }
        if ((ev & BoomGame.E_OUT) != 0) {
            audio.sfx("out", 1.0F, 0.9F);
        }
        if ((ev & BoomGame.E_KICK) != 0) {
            audio.sfx("kick", 1.2F, 0.8F);
        }
        if ((ev & BoomGame.E_SHIELD) != 0) {
            audio.sfx("shield", 1.3F, 0.8F);
        }
        if ((ev & BoomGame.E_CROWN) != 0) {
            audio.sfx("star", 1.0F, 0.9F);
        }
        if ((ev & BoomGame.E_PORTAL) != 0) {
            audio.sfx("portal", 1.4F, 0.7F);
        }
        if ((ev & BoomGame.E_FALL) != 0) {
            audio.sfx("fall", 0.8F, 0.6F);
        }
        if ((ev & BoomGame.E_ROUND) != 0) {
            audio.sfx("round", 1.0F, 0.8F);
        }
        if ((ev & BoomGame.E_HURRY) != 0) {
            audio.sfx("hurry", 1.0F, 0.9F);
            say(game != null && game.mode == BoomGame.WAVES ? Tr.t("Пылесосы злятся и едят коробки!") : Tr.t("Стены падают!"));
        }
    }

    private void say(String s) {
        toast = s;
        toastT = 2.5F;
    }

    private void record() {
        if (recorded || game == null || game.phase != BoomGame.MATCH_END) {
            return;
        }
        recorded = true;
        levelBefore = Meta.level(p.xp);
        boolean won = game.won(me);
        BoomGame.Player mine = game.players[me];
        xpGain = 30 + mine.blasted * 15 + (won ? 80 : 0) + (game.mode == BoomGame.WAVES ? game.wave * 25 : mine.wins * 15);
        p.xp += xpGain;
        p.chestPts += 25 + (won ? 45 : 0) + game.wave * 12;
        chestsGain = 0;
        while (p.chestPts >= 100) {
            p.chestPts -= 100;
            chestsGain++;
        }
        if (game.mode == BoomGame.WAVES && game.wave >= 5) {
            chestsGain++;
        }
        p.chests = Math.min(99, p.chests + chestsGain);
        serverNote = "";
        if (game.mode == BoomGame.WAVES) {
            p.bestWave = Math.max(p.bestWave, game.wave);
            if (net != null && game.wave > p.sentWave) {
                p.sentWave = game.wave;
                net.submitRecord(PartyMsg.B_BOOM_WAVE, game.wave);
                serverNote = Tr.t("Рекорд волн отправлен на сервер");
            }
        }
        p.matches++;
        p.blasted += game.players[me].blasted;
        if (game.won(me)) {
            p.wins++;
            if (net != null && p.wins > p.sentWins) {
                p.sentWins = p.wins;
                net.submitRecord(PartyMsg.B_BOOM_WINS, p.wins);
            }
            if (online) {
                p.onlineWins++;
            } else {
                p.mapsWon |= 1 << game.map;
                p.bestLevel = Math.max(p.bestLevel, p.level + 1);
            }
            audio.sfx("fanfare", 1.0F, 1.0F);
        } else {
            audio.sfx("fail", 1.0F, 0.8F);
        }
        p.save();
        screen = END;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void frame(FCanvas c, float dt) {
        t += dt;
        w.begin(c);
        network(dt);
        if (game != null) {
            // в сети пауза не останавливает матч
            if (screen == PLAY || screen == END || online) {
                simulate(dt);
                if (screen != END) {
                    record();
                }
            }
        } else {
            demoTick(dt);
        }
        int W = c.w();
        int H = c.h();
        boolean hud = game != null;
        int top = hud ? 30 : 0;
        BoomGame shown = game != null ? game : demo;
        float k = RunUi.fullRes(scale, W, H - top);
        view.myHat = p.hat;
        view.myStyle = p.style;
        view.render(shown, Math.round(W * k), Math.round((H - top) * k), screen == PAUSE && !online ? 0 : dt, p.fur, game != null ? me : -1);
        c.pixels(0, view.r.px(), view.r.w, view.r.h, 0, top, W, H - top);
        if (hud) {
            hud(c);
        }
        switch (screen) {
            case MENU -> menu(c);
            case SETUP -> setup(c);
            case HELP -> help(c);
            case PAUSE -> pause(c);
            case END -> end(c);
            case CHEST -> chestScreen(c, dt);
            case WARDROBE -> wardrobe(c);
            case RECORDS -> {
                recT -= dt;
                if (recT <= 0 && net != null) {
                    recT = 4.0F;
                    net.askRecords(recBoard);
                }
                boolean waves = recBoard == PartyMsg.B_BOOM_WAVE;
                if (Meta.records(c, w, net, recBoard, waves ? Tr.t("Рекорды: волны") : Tr.t("Рекорды: победы"), waves ? Tr.t(" волн") : Tr.t(" побед"), t)) {
                    screen = MENU;
                }
                if (w.btn(waves ? Tr.t("Победы") : Tr.t("Волны"), 6, 4, 70, 16, true, KWid.LAV)) {
                    recBoard = waves ? PartyMsg.B_BOOM_WINS : PartyMsg.B_BOOM_WAVE;
                    recT = 0;
                }
            }
            case LOBBY -> {
                if (lobby.frame(c, net, dt) == PartyLobby.BACK) {
                    screen = MENU;
                }
            }
            default -> play(c, dt);
        }
    }

    private void openChest(int back) {
        if (p.chests <= 0) {
            return;
        }
        chestBack = back;
        p.chests--;
        Meta.Reward r = Meta.roll(chestRnd, p.hats, p.styles, STYLES, null);
        switch (r.kind()) {
            case Meta.R_XP -> p.xp += r.amount();
            case Meta.R_HAT -> {
                if (!p.hats.contains(r.id())) {
                    p.hats.add(r.id());
                }
                p.hat = r.id();
            }
            case Meta.R_STYLE -> {
                if (!p.styles.contains(r.id())) {
                    p.styles.add(r.id());
                }
                p.style = r.id();
            }
            default -> p.xp += r.amount();
        }
        p.save();
        chest.start(r, p.chests);
        screen = CHEST;
    }

    private void chestScreen(FCanvas c, float dt) {
        if (!chest.active()) {
            screen = chestBack;
            return;
        }
        if (chest.frame(c, w, audio, dt, false)) {
            if (p.chests > 0) {
                openChest(chestBack);
            } else {
                screen = chestBack;
            }
        }
    }

    /** Гардероб: шапки и конфетти из сундучков. */
    private void wardrobe(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Гардероб"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 120);
        int y = Math.max(25, (H - ph) / 2);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        hatPick = row(c, x, yy, pw, Tr.t("Шапка"), hatNames(), hatPick);
        yy += 17;
        boolean has = hatPick == 0 || p.hats.contains(hatPick);
        if (w.btn(p.hat == hatPick ? Tr.t("Надета") : has ? Tr.t("Надеть") : Tr.t("Только из сундучка"), x + 8, yy, pw - 16, 15, has && p.hat != hatPick, KWid.BUTTER)) {
            p.hat = hatPick;
            p.save();
        }
        yy += 19;
        stylePick = row(c, x, yy, pw, Tr.t("Конфетти"), STYLES, stylePick);
        yy += 17;
        boolean st = stylePick == 0 || p.styles.contains(stylePick);
        if (w.btn(p.style == stylePick ? Tr.t("Выбрано") : st ? Tr.t("Выбрать") : Tr.t("Только из сундучка"), x + 8, yy, pw - 16, 15, st && p.style != stylePick, KWid.LAV)) {
            p.style = stylePick;
            p.save();
        }
        if (w.btn(Tr.t("Назад"), W / 2 - 45, y + ph - 19, 90, 15, true, KWid.PAPER)) {
            p.save();
            screen = MENU;
        }
    }

    private static String[] hatNames() {
        String[] s = new String[MArt.HAT_NAME.length];
        for (int i = 0; i < s.length; i++) {
            s[i] = MArt.hatName(i);
        }
        return s;
    }

    private void demoTick(float dt) {
        if (demo == null || demo.phase == BoomGame.MATCH_END) {
            demo = new BoomGame(demo == null ? p.map : (demo.map + 1) % BoomGame.MAPS, BoomGame.CLASSIC, System.nanoTime());
            for (int i = 0; i < 4; i++) {
                demo.add(i, "", true);
                demoBots[i] = new BoomBot(i, BoomBot.HARD, i + 3);
            }
            demo.startRound();
        }
        if (screen == SETUP && demo.map != p.map) {
            demo = new BoomGame(p.map, BoomGame.CLASSIC, 3);
            for (int i = 0; i < 4; i++) {
                demo.add(i, "", true);
            }
            demo.startRound();
        }
        float step = Math.min(0.05F, dt);
        for (int i = 0; i < 4; i++) {
            demoBots[i].tick(demo, step);
        }
        demo.tick(step);
        demo.events = 0;
    }

    private void menu(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.logo(Tr.t("ХЛОПУШКИ"), 8, 3.0F, KWid.BUTTER);
        int ly = 12 + Math.round(9 * KWid.logoK(c, Tr.t("ХЛОПУШКИ"), 3.0F));
        w.centeredS(Tr.t("Котики, конфетти и хитрые ловушки"), W / 2, ly, W - 10, KWid.WHITE);
        int bw = Math.min(170, W - 20);
        int x = (W - bw) / 2;
        int y = Math.min(ly + 18, H - 130);
        if (w.iconBtn(Tr.t("Играть с ботами"), KWid.I_PLAY, x, y, bw, 18, KWid.BUTTER)) {
            screen = SETUP;
        }
        if (w.iconBtn(Tr.t("Играть с друзьями"), KWid.I_CAT, x, y + 20, bw, 18, KWid.MINT) && net != null) {
            screen = LOBBY;
        }
        if (w.iconBtn(Tr.t("Как играть"), KWid.I_STAR, x, y + 40, bw, 18, KWid.SKY)) {
            screen = HELP;
        }
        int half = (bw - 4) / 2;
        String ch = p.chests > 0 ? Tr.t("Сундучки: ") + p.chests : Tr.t("Сундучков нет");
        if (w.btn(ch, x, y + 60, half, 16, p.chests > 0, p.chests > 0 && ((int) (t * 3) & 1) == 0 ? KWid.BUTTER : KWid.LAV)) {
            openChest(MENU);
        }
        if (w.btn(Tr.t("Рекорды"), x + half + 4, y + 60, half, 16, true, KWid.LAV)) {
            recT = 0;
            screen = RECORDS;
        }
        if (w.btn(Tr.t("Гардероб"), x, y + 78, half, 16, true, KWid.PINK)) {
            hatPick = p.hat;
            stylePick = p.style;
            screen = WARDROBE;
        }
        if (w.btn(p.music ? Tr.t("Музыка: вкл") : Tr.t("Музыка: выкл"), x + half + 4, y + 78, half, 16, true, KWid.PAPER)) {
            p.music = !p.music;
            p.save();
            audio.music("music_menu");
        }
        if (w.iconBtn(Tr.t("Выход"), KWid.I_DOOR, x, y + 96, bw, 18, KWid.PAPER)) {
            exit = true;
        }
        int lw = Math.min(130, (W - bw) / 2 - 12);
        if (lw >= 90) {
            Meta.levelPill(c, w, W - lw - 6, y, lw, p.xp);
        } else if (y + 140 < H - 12) {
            Meta.levelPill(c, w, x, y + 118, bw, p.xp);
        }
        if (y + 120 < H) {
            w.centeredS(Tr.t("Побед: ") + p.wins + "   " + Tr.t("Матчей: ") + p.matches, W / 2, H - 11, W - 8, KWid.WHITE);
        }
    }

    private void setup(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Новый матч"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 168);
        int y = Math.max(24, (H - ph) / 2 + 8);
        y = Math.min(y, H - ph - 3);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        p.map = row(c, x, yy, pw, Tr.t("Арена"), MAPS, p.map);
        yy += 17;
        w.centered(MAP_INFO[p.map], W / 2, yy, pw - 10, KWid.MUTED);
        yy += 12;
        p.mode = row(c, x, yy, pw, Tr.t("Режим"), MODE_NAMES, p.mode);
        yy += 17;
        w.centered(MODE_INFO[p.mode], W / 2, yy, pw - 10, KWid.MUTED);
        yy += 12;
        p.level = row(c, x, yy, pw, p.mode == BoomGame.WAVES ? Tr.t("Боты") : Tr.t("Соперники"), LEVELS, p.level);
        yy += 17;
        if (p.mode == BoomGame.TEAMS) {
            w.centered(Tr.t("В командах всегда четыре котика"), W / 2, yy + 3, pw - 10, KWid.MUTED);
        } else if (p.mode == BoomGame.WAVES) {
            p.allies = row(c, x, yy, pw, Tr.t("Напарники"), new String[]{Tr.t("Один"), "+1", "+2", "+3"}, Math.max(0, Math.min(3, p.allies)));
        } else {
            p.bots = row(c, x, yy, pw, Tr.t("Ботов"), new String[]{"1", "2", "3"}, p.bots - 1) + 1;
        }
        yy += 17;
        int fur = row(c, x, yy, pw, Tr.t("Окрас"), furNames(), Math.floorMod(p.fur, KArt.CAT_FUR.length));
        p.fur = fur;
        int by = y + ph - 22;
        int half = (pw - 18) / 2;
        if (w.btn(Tr.t("Назад"), x + 6, by, half, 17, true, KWid.PAPER)) {
            p.save();
            screen = MENU;
        }
        if (w.btn(Tr.t("В бой!"), x + 12 + half, by, half, 17, true, KWid.BUTTER)) {
            p.save();
            startSolo();
        }
    }

    private static String[] furNames() {
        String[] s = new String[KArt.CAT_FUR.length];
        for (int i = 0; i < s.length; i++) {
            s[i] = "№ " + (i + 1);
        }
        return s;
    }

    /** Строка выбора «подпись  < значение >». */
    private int row(FCanvas c, int x, int y, int pw, String label, String[] values, int v) {
        int lw = pw * 34 / 100;
        c.text(c.ell(label, lw - 4), x + 8, y + 4, KWid.INK);
        int bx = x + lw + 6;
        int bw = pw - lw - 14;
        int n = values.length;
        if (w.btn("<", bx, y, 16, 15, true, KWid.SKY)) {
            v = (v + n - 1) % n;
        }
        if (w.btn(">", bx + bw - 16, y, 16, 15, true, KWid.SKY)) {
            v = (v + 1) % n;
        }
        w.centered(values[v], bx + bw / 2, y + 4, bw - 36, KWid.INK);
        return v;
    }

    private void help(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Как играть"));
        int pw = Math.min(300, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 28, 250);
        w.sticker(x, 25, pw, ph, KWid.PAPER);
        String[] lines = {Tr.t("WASD или стрелки: бегать. Пробел: поставить хлопушку."),
                Tr.t("Взрыв идёт крестом. Он ломает коробки и выбивает котиков, тебя тоже."),
                Tr.t("Из коробок падают призы: ещё хлопушка, дальний взрыв, скорость, пинок, щит и призрак."),
                Tr.t("С пинком толкни хлопушку, и она покатится к соперникам."),
                Tr.t("Через 70 секунд в классике и командах начинают падать стены."),
                Tr.t("E — особое действие: пульт взрывает твои хлопушки, перчатка бросает их через стены."),
                Tr.t("Липучка прилипает к котику, зеркало отражает взрыв обратно."),
                Tr.t("Выбыл? Ты призрак: лети к хлопушке и жми E, чтобы дунуть её в соперника."),
                Tr.t("Волны: вместе против пылесосов, за них монеты. Между волнами лавка: клавиши 1–4.")};
        int y = 31;
        int limit = 25 + ph - 24;
        for (String s : lines) {
            int room = (limit - y) / 10;
            if (room <= 0) {
                break;
            }
            y += w.para(s, x + 8, y, pw - 16, Math.min(3, room), KWid.INK, false) + 3;
        }
        if (w.btn(Tr.t("Понятно"), W / 2 - 45, 25 + ph - 21, 90, 16, true, KWid.BUTTER)) {
            screen = MENU;
        }
    }

    private void hud(FCanvas c) {
        int W = c.w();
        BoomGame g = game;
        c.fill(0, 0, W, 30, 0xFF2C2644);
        int n = 0;
        for (BoomGame.Player pl : g.players) {
            n += pl.here ? 1 : 0;
        }
        int timeW = g.mode == BoomGame.WAVES ? 58 : 40;
        int cw = (W - timeW - 4) / Math.max(1, n);
        int x = 2;
        for (int i = 0; i < 4; i++) {
            BoomGame.Player pl = g.players[i];
            if (!pl.here) {
                continue;
            }
            c.fill(x, 2, cw - 2, 26, pl.alive ? 0xFF453D66 : 0xFF38324E);
            c.fill(x, 2, 3, 26, RunColors.PLAYER[i]);
            String name = nameOf(i);
            int nameCol = !pl.alive ? 0xFF8A84A4 : levels[i] > 0 && !pl.bot ? Meta.rankColor(levels[i]) : KWid.WHITE;
            c.text(c.ell(name, cw - 11), x + 6, 5, nameCol);
            String score = switch (g.mode) {
                case BoomGame.CROWN -> (int) pl.crownTime + "/" + (int) BoomGame.CROWN_GOAL;
                case BoomGame.COINS -> pl.coins + "/" + BoomGame.COIN_GOAL;
                case BoomGame.WAVES -> pl.alive ? Tr.t("монет ") + pl.coins : Tr.t("призрак");
                default -> "★".repeat(pl.wins) + "☆".repeat(Math.max(0, BoomGame.ROUNDS_TO_WIN - pl.wins));
            };
            String powers = (g.mode == BoomGame.TEAMS ? (BoomGame.team(i) == 0 ? "A " : "B ") : "") + score;
            if (cw >= 96) {
                powers += "  x" + pl.bombs + " +" + pl.range;
            }
            c.text(c.ell(powers, cw - 11), x + 6, 18, 0xFFF7D774);
            x += cw;
        }
        if (g.mode == BoomGame.WAVES) {
            String wv = c.ell(Tr.t("Волна ") + g.wave, timeW - 4);
            c.text(wv, W - 2 - timeW / 2 - c.tw(wv) / 2, 5, KWid.BUTTER);
            String left = c.ell(Tr.t("ещё ") + (g.spawnLeft + g.enemies.size()), timeW - 4);
            c.text(left, W - 2 - timeW / 2 - c.tw(left) / 2, 17, g.angry() ? KWid.RED : KWid.WHITE);
            return;
        }
        float left = g.mode == BoomGame.CROWN || g.mode == BoomGame.COINS ? BoomGame.TIMED - g.time : BoomGame.SUDDEN - g.time;
        int s = (int) Math.max(0, Math.ceil(left));
        String clock = s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
        c.text(clock, W - 2 - timeW / 2 - c.tw(clock) / 2, 11, left < 15 ? KWid.RED : KWid.WHITE);
    }

    private void play(FCanvas c, float dt) {
        int W = c.w();
        int H = c.h();
        BoomGame g = game;
        if (g == null) {
            screen = MENU;
            return;
        }
        if (g.phase == BoomGame.READY) {
            String s = g.phaseT > 0.6F ? Tr.t("Раунд ") + g.round : Tr.t("Вперёд!");
            w.logo(s, H / 2 - 14, 3.0F, KWid.BUTTER);
            if (g.round == 1) {
                w.centeredS(MODE_INFO[g.mode], W / 2, H / 2 + 20, W - 12, KWid.WHITE);
                w.centeredS(Tr.t("Пробел: поставить хлопушку. Твой котик с крупным кольцом"), W / 2, H / 2 + 32, W - 12, KWid.BUTTER);
            }
        } else if (g.phase == BoomGame.ROUND_END) {
            String s = g.winner < 0 ? Tr.t("Ничья!") : g.mode == BoomGame.TEAMS ? Tr.t("Раунд берёт команда ") + (g.winner == 0 ? "A" : "B")
                    : g.winner == me ? Tr.t("Раунд твой!") : Tr.t("Раунд берёт ") + g.players[g.winner].name;
            w.logo(s, H / 2 - 12, 2.5F, KWid.WHITE);
        } else if (g.phase == BoomGame.PLAY && !g.players[me].alive) {
            BoomGame.Player mp = g.players[me];
            String s = mp.respawn > 0 ? Tr.t("Вернёшься через ") + (int) Math.ceil(mp.respawn)
                    : mp.spirit ? (mp.blowCd <= 0 ? Tr.t("Ты призрак: подлети к хлопушке и жми E — дунуть") : Tr.t("Призрак набирает воздух: ") + (int) Math.ceil(mp.blowCd))
                    : Tr.t("Ты выбыл. Смотрим, чем кончится");
            w.centeredS(s, W / 2, H - 12, W - 8, KWid.BUTTER);
        } else if (g.phase == BoomGame.SHOP) {
            shopPanel(c);
        }
        if (g.phase == BoomGame.PLAY && g.players[me].alive) {
            powers(c, g.players[me]);
        }
        if (toastT > 0) {
            toastT -= dt;
            w.centeredS(toast, W / 2, 36, W - 8, KWid.RED);
        }
        if (w.btn("II", W - 20, 33, 17, 15, true, KWid.PAPER)) {
            screen = PAUSE;
        }
    }

    /** Значки моих особых сил внизу слева и подсказка про E. */
    private void powers(FCanvas c, BoomGame.Player pl) {
        int H = c.h();
        int mask = pl.sticky | (pl.remote ? 8 : 0) | (pl.glove ? 16 : 0) | (pl.mirror ? 32 : 0) | (pl.kick ? 64 : 0) | (pl.shield ? 128 : 0);
        if (powersSeen >= 0 && mask != powersSeen) {
            if (pl.glove && (powersSeen & 16) == 0) {
                say(Tr.t("Перчатка! E — бросить хлопушку"));
            } else if (pl.remote && (powersSeen & 8) == 0) {
                say(Tr.t("Пульт! E — взорвать свои хлопушки"));
            } else if (pl.mirror && (powersSeen & 32) == 0) {
                say(Tr.t("Зеркало отразит один взрыв"));
            } else if (pl.sticky > (powersSeen & 7)) {
                say(Tr.t("Липучки: ") + pl.sticky);
            }
        }
        powersSeen = mask;
        StringBuilder sb = new StringBuilder();
        if (pl.sticky > 0) {
            sb.append(Tr.t("Липучки ")).append(pl.sticky).append("  ");
        }
        if (pl.remote) {
            sb.append(Tr.t("Пульт  "));
        }
        if (pl.glove) {
            sb.append(Tr.t("Перчатка  "));
        }
        if (pl.mirror) {
            sb.append(Tr.t("Зеркало  "));
        }
        String s = sb.toString().trim();
        if (!s.isEmpty()) {
            String full = s + ((pl.remote || pl.glove) ? Tr.t(" · E") : "");
            int tw = Math.min(c.w() - 60, c.tw(full) + 8);
            w.pill(4, H - 16, tw, 13);
            c.text(c.ell(full, tw - 6), 7, H - 13, KWid.BUTTER);
        }
    }

    /** Лавка между волнами: четыре предложения, клавиши 1–4. */
    private void shopPanel(FCanvas c) {
        BoomGame g = game;
        int W = c.w();
        int H = c.h();
        int pw = Math.min(300, W - 12);
        int x = (W - pw) / 2;
        int ph = 4 * 24 + 30;
        int y = Math.max(34, Math.min(H - ph - 4, (H - ph) / 2 + 10));
        w.sticker(x, y, pw, ph, KWid.PAPER);
        BoomGame.Player mp = g.players[me];
        String head = Tr.t("Лавка · монет: ") + mp.coins + " · " + (int) Math.ceil(g.phaseT) + Tr.t(" с");
        w.centered(head, W / 2, y + 6, pw - 12, KWid.INK);
        for (int k = 0; k < 4; k++) {
            int o = g.offers[k];
            int it = BoomGame.SHOP_ITEMS[o];
            int price = BoomGame.SHOP_PRICE[o];
            int by = y + 18 + k * 24;
            boolean can = mp.alive && mp.coins >= price;
            String label = (k + 1) + ". " + ITEM_NAMES[it] + " — " + price;
            if (w.btn(label, x + 6, by, pw - 12, 14, can, can ? KWid.MINT : KWid.PAPER)) {
                buy(k);
            }
            w.centered(ITEM_INFO[it], W / 2, by + 14, pw - 16, KWid.MUTED);
        }
    }

    private void pause(FCanvas c) {
        int W = c.w();
        int H = c.h();
        c.fill(0, 0, W, H, 0x99181428);
        int pw = Math.min(180, W - 20);
        int x = (W - pw) / 2;
        int y = H / 2 - 40;
        w.sticker(x, y, pw, 80, KWid.PAPER);
        w.centered(online ? Tr.t("Матч в сети идёт дальше") : Tr.t("Пауза"), W / 2, y + 8, pw - 10, KWid.INK);
        if (w.btn(Tr.t("Продолжить"), x + 10, y + 24, pw - 20, 18, true, KWid.BUTTER)) {
            screen = PLAY;
        }
        if (w.btn(Tr.t("В меню"), x + 10, y + 48, pw - 20, 18, true, KWid.PINK)) {
            if (online) {
                net.leave();
            }
            toMenu();
        }
    }

    private void end(FCanvas c) {
        int W = c.w();
        int H = c.h();
        BoomGame g = game;
        if (g == null) {
            screen = MENU;
            return;
        }
        c.fill(0, 0, W, H, 0x77181428);
        String title = g.mode == BoomGame.WAVES ? Tr.t("Волна ") + g.wave + "!" : g.won(me) ? Tr.t("Победа!") : g.winner < 0 ? Tr.t("Ничья") : Tr.t("Проигрыш");
        w.logo(title, 8, 3.0F, g.won(me) ? KWid.BUTTER : KWid.WHITE);
        int pw = Math.min(260, W - 12);
        int x = (W - pw) / 2;
        int y = 14 + Math.round(9 * KWid.logoK(c, title, 3.0F));
        y = Math.min(y, H - 112);
        w.sticker(x, y, pw, 108, KWid.PAPER);
        int yy = y + 7;
        for (int i = 0; i < 4; i++) {
            BoomGame.Player pl = g.players[i];
            if (!pl.here) {
                continue;
            }
            c.fill(x + 8, yy + 1, 7, 7, RunColors.PLAYER[i]);
            String score = switch (g.mode) {
                case BoomGame.CROWN -> (int) pl.crownTime + " " + Tr.t("с");
                case BoomGame.COINS -> pl.coins + " " + Tr.t("монет");
                case BoomGame.WAVES -> Tr.t("монет: ") + pl.coins;
                default -> Tr.t("побед: ") + pl.wins;
            };
            String right = score + " · " + Tr.t("выбил: ") + pl.blasted;
            int rw = Math.min(pw / 2 + 20, c.tw(right));
            c.text(c.ell(nameOf(i), pw - rw - 34), x + 20, yy, g.won(i) ? 0xFFB0720A : KWid.INK);
            c.text(c.ell(right, rw), x + pw - 8 - rw, yy, KWid.MUTED);
            yy += 13;
        }
        int lvl = Meta.level(p.xp);
        int infoY = y + 112;
        if (infoY + 46 < H) {
            w.pill(x, infoY, pw, 46);
            String xl = "+" + xpGain + Tr.t(" опыта") + (lvl > levelBefore ? Tr.t(" · новый уровень ") + lvl + "!" : "");
            w.centered(xl, W / 2, infoY + 3, pw - 8, lvl > levelBefore ? KWid.BUTTER : KWid.WHITE);
            w.bar(x + 8, infoY + 14, pw - 16, 5, Meta.progress(p.xp), Meta.rankColor(lvl));
            String extra = !serverNote.isEmpty() ? serverNote : chestsGain > 0 ? Tr.t("Сундучков: +") + chestsGain : "";
            if (!extra.isEmpty()) {
                w.centered(extra, W / 2, infoY + 22, pw - 8, KWid.WHITE);
            }
            if (p.chests > 0 && w.btn(Tr.t("Открыть сундучок (") + p.chests + ")", x + 20, infoY + 31, pw - 40, 13, true, KWid.BUTTER)) {
                openChest(END);
                return;
            }
        }
        int by = y + 108 - 23;
        int half = (pw - 22) / 2;
        if (w.btn(Tr.t("В меню"), x + 8, by, half, 18, true, KWid.PAPER)) {
            if (online) {
                net.leave();
            }
            toMenu();
            return;
        }
        if (online) {
            if (w.btn(net.host() ? Tr.t("В комнату") : Tr.t("Ждём хозяина"), x + 14 + half, by, half, 18, net.host(), KWid.BUTTER)) {
                net.reopen();
            }
        } else if (w.btn(Tr.t("Ещё раз"), x + 14 + half, by, half, 18, true, KWid.BUTTER)) {
            startSolo();
        }
    }
}
