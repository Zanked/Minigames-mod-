package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;
import com.example.miniconsole.diner.net.Wire;

import java.io.DataInputStream;
import java.io.IOException;

/**
 * «Тайна особняка»: меню, выбор матча, игра от первого лица (мышь — взгляд, WASD — ходьба), пауза, итоги,
 * сундучки, гардероб, рекорды сервера и игра с друзьями (до 8 котиков, свободные места занимают боты).
 */
public final class MysteryUi implements MSoft {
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

    static final String[] STYLES = {Tr.t("Белые перья"), Tr.t("Розовые перья"), Tr.t("Золотые перья"), Tr.t("Радужные перья"), Tr.t("Звёздные перья")};
    private static final String[] LEVELS = {Tr.t("Новички"), Tr.t("Обычные"), Tr.t("Хитрые"), Tr.t("Мастера")};
    private static final String[] BOT_NAMES = {Tr.t("Пончик"), Tr.t("Ириска"), Tr.t("Бублик"), Tr.t("Кекс"), Tr.t("Зефирка"), Tr.t("Шарлотка"),
            Tr.t("Пряник"), Tr.t("Маффин")};
    /** Победные фразы-«коронки»: в конце ночи победители говорят свою фразу и танцуют. */
    static final String[] PHRASES = {Tr.t("Мяу-ха-ха!"), Tr.t("Ещё ночь?"), Tr.t("Это было слишком легко!"), Tr.t("Перья — моя стихия"),
            Tr.t("Не благодарите"), Tr.t("Я же говорил!"), Tr.t("Мур-мур, победа"), Tr.t("Сухой и счастливый"), Tr.t("Все монетки мои"),
            Tr.t("Я просто котик"), Tr.t("Подушка не подвела"), Tr.t("Кто тут детектив? Я!")};
    /** Цвета игроков (метка в таблице, имя над головой). */
    static final int[] COLORS = {0xFFF08AB4, 0xFF6C8FD9, 0xFF6FC98A, 0xFFF2B24C, 0xFFB08AE8, 0xFF5CC8C8, 0xFFE87A5A, 0xFFC8C8D8};
    static final int C_INNOCENT = 0xFF9FE0B8;
    static final int C_DETECTIVE = 0xFF9CC8F0;
    static final int C_KILLER = 0xFFFF7A8A;
    static final int C_SPIRIT = 0xFFCDBDF2;
    static final int C_FIGHTER = 0xFFF2B05A;
    static final int C_HOT = 0xFFFF8A3A;

    private final MysteryProgress p;
    private final MAudio audio;
    private final KWid w;
    private final PartyClient net;
    private final String playerName;
    private final MysteryView view = new MysteryView();
    private final PartyLobby lobby;
    int screen = MENU;
    MysteryGame game;
    private final MysteryBot[] bots = new MysteryBot[MysteryGame.MAX];
    private MysteryGame demo;
    private final MysteryBot[] demoBots = new MysteryBot[MysteryGame.MAX];
    private boolean exit;
    private boolean online;
    private int me;
    private int seenMatch;
    private float sendT;
    private float rosterT;
    private float acc;
    private boolean recorded;
    private float scale = 2;
    private float t;
    private String toast = "";
    private float toastT;
    private int toastCol = KWid.WHITE;
    // ввод
    private boolean kUp;
    private boolean kDown;
    private boolean kLeft;
    private boolean kRight;
    private boolean kShift;
    private boolean kSpace;
    private int attackNo;
    private int throwNo;
    private int actNo;
    private int emoteNo;
    private int emoteId = -1;
    private final int[] lastAttack = new int[MysteryGame.MAX];
    private final int[] lastThrow = new int[MysteryGame.MAX];
    private final int[] lastAct = new int[MysteryGame.MAX];
    private final int[] lastEmote = new int[MysteryGame.MAX];
    private final boolean[] rolesAll = new boolean[MysteryGame.MAX];
    private final float[] silentT = new float[MysteryGame.MAX];
    private boolean gotRoster;
    // мета
    private final Meta.Chest chest = new Meta.Chest();
    private final java.util.Random chestRnd = new java.util.Random();
    private int chestBack = MENU;
    private int levelBefore;
    private int xpGain;
    private int chestsGain;
    private String serverNote = "";
    private int recBoard = PartyMsg.B_MYS_KILLER;
    private float recT;
    private int hatPick;
    private int phrasePick;
    private boolean phrasesSaid;
    private boolean tideSound;
    private int stylePick;
    private float profileT;
    private float huntBanner;
    private int lastRole = -1;
    private int seenFeed;
    private boolean wasAlive = true;
    private int lastCoins;
    private float tourT;
    // чат
    private MysteryTalk talk;
    private boolean chatOpen;
    private final StringBuilder chatBuf = new StringBuilder();
    private float chatOpenedAt = -1;
    private final int[] sentChat = new int[MysteryGame.MAX];
    private final float[] chatCd = new float[MysteryGame.MAX];
    private int heardChat;
    private int heardFx;
    private float mySayCd;
    static final String[] MODE_DESC = {Tr.t("Один злодей, один детектив"), Tr.t("Два злодея-напарника и два детектива"),
            Tr.t("Все злодеи, кроме одного героя с водомётом"), Tr.t("Темнота: у всех фонарики, а злодей видит как кот"), Tr.t("Все быстрые, а пол скользкий"),
            Tr.t("Все против всех, 4 сердечка"), Tr.t("Один ищет, остальные прячутся"), Tr.t("Передай подушку, пока не взорвалась")};
    /** Режим текущей игры (для названий ролей). */
    static int modeNow;
    private float goBanner;
    static final String[] I_HEART = {".#.#.", "#####", "#####", ".###.", "..#.."};
    private float tickAcc;
    private int beepSec = -1;

    public MysteryUi(MysteryProgress p, MAudio audio, PartyClient net, String playerName) {
        this.p = p;
        this.audio = audio;
        this.net = net;
        this.playerName = playerName == null || playerName.isEmpty() ? Tr.t("Ты") : playerName;
        this.w = new KWid(audio);
        this.lobby = new PartyLobby(w, new PartyLobby.Option[]{
                new PartyLobby.Option(Tr.t("Боты на свободных местах"), new String[]{Tr.t("До 8 котиков"), Tr.t("До 6 котиков"), Tr.t("Без ботов")}),
                new PartyLobby.Option(Tr.t("Боты"), LEVELS),
                new PartyLobby.Option(Tr.t("Режим"), modeNames()),
                new PartyLobby.Option(Tr.t("Карта"), mapNames())});
        audio.music("music_menu");
    }

    static String[] mapNames() {
        String[] s = new String[MysteryView.MAPS_COUNT + 1];
        for (int i = 0; i < MysteryView.MAPS_COUNT; i++) {
            s[i] = Tr.t(MysteryView.MAP_NAMES[i]);
        }
        s[MysteryView.MAPS_COUNT] = Tr.t("Случайная");
        return s;
    }

    static int pickMap(int choice, long seed) {
        if (choice >= 0 && choice < MysteryView.MAPS_COUNT) {
            return choice;
        }
        return (int) Math.floorMod(seed * 31 + 7, MysteryView.MAPS_COUNT);
    }

    static String[] modeNames() {
        String[] s = new String[MysteryGame.MODES + 1];
        for (int i = 0; i < MysteryGame.MODES; i++) {
            s[i] = Tr.t(MysteryGame.MODE_NAMES[i]);
        }
        s[MysteryGame.MODES] = Tr.t("Случайный");
        return s;
    }

    /** Режим ночи: «случайный» выбирает из подходящих по числу котиков. */
    private static int pickMode(int choice, int count, long seed) {
        if (choice >= 0 && choice < MysteryGame.MODES) {
            return choice == MysteryGame.M_DOUBLE && count < 5 ? MysteryGame.M_CLASSIC : choice;
        }
        java.util.Random r = new java.util.Random(seed);
        int m;
        do {
            m = r.nextInt(MysteryGame.MODES);
        } while (m == MysteryGame.M_DOUBLE && count < 5);
        return m;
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
        return screen == PLAY && game != null;
    }

    @Override
    public boolean mouseLook() {
        return inPlay();
    }

    @Override
    public boolean inMatch() {
        return screen == PLAY || screen == PAUSE && game != null;
    }

    @Override
    public boolean wantsKeys() {
        return screen == PLAY && !chatOpen;
    }

    @Override
    public void typed(char ch) {
        if (!chatOpen || t == chatOpenedAt) {
            return;   // буква, которой открыли чат, в поле не попадает
        }
        if (ch >= ' ' && ch != 127 && !Character.isISOControl(ch) && chatBuf.length() < MysteryGame.CHAT_MAX) {
            chatBuf.append(ch);
        }
    }

    private void openChat() {
        if (game == null || chatOpen) {
            return;
        }
        chatOpen = true;
        chatOpenedAt = t;
        chatBuf.setLength(0);
        kUp = kDown = kLeft = kRight = kShift = kSpace = false;
    }

    private void sendChat() {
        String text = chatBuf.toString().trim();
        chatBuf.setLength(0);
        chatOpen = false;
        if (text.isEmpty() || game == null || mySayCd > 0) {
            return;
        }
        mySayCd = 0.6F;
        if (remoteGuest()) {
            net.data(0, Wire.pack(o -> {
                o.writeByte(5);
                o.writeUTF(text.length() > MysteryGame.CHAT_MAX ? text.substring(0, MysteryGame.CHAT_MAX) : text);
            }));
        } else {
            game.say(me, text);
        }
    }

    @Override
    public void keys(boolean up, boolean left, boolean down, boolean right, boolean run) {
        kUp = up;
        kLeft = left;
        kDown = down;
        kRight = right;
        kShift = run;
    }

    @Override
    public void space(boolean down) {
        kSpace = down && !chatOpen;
    }

    @Override
    public void look(float dx, float dy) {
        if (screen != PLAY || game == null) {
            return;
        }
        MysteryGame.Player pl = game.players[me];
        if (!pl.alive && !pl.spirit) {
            return;
        }
        float k = 0.0026F * p.sens;
        pl.yaw += dx * k;
        pl.yaw = (float) Math.atan2(Math.sin(pl.yaw), Math.cos(pl.yaw));
        pl.pitch = Math.max(-1.45F, Math.min(1.45F, pl.pitch + dy * k));
    }

    @Override
    public void mouseGrab() {
        if (screen == PLAY && game != null) {
            attack();
        }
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
        if (chatOpen) {
            switch (code) {
                case 256 -> {          // Esc — закрыть чат
                    chatOpen = false;
                    chatBuf.setLength(0);
                }
                case 257, 335 -> sendChat();
                case 259 -> {          // Backspace
                    if (chatBuf.length() > 0) {
                        chatBuf.setLength(chatBuf.length() - 1);
                    }
                }
                default -> {
                }
            }
            return;
        }
        if ((screen == PLAY || screen == END) && game != null && (code == 84 || code == 257 || code == 335)) {
            openChat();            // T или Enter — написать в чат
            return;
        }
        if (screen == PLAY && game != null) {
            switch (code) {
                case 69 -> {           // E
                    actNo++;
                    if (!remoteGuest()) {
                        game.players[me].wantAct = true;
                    }
                    return;
                }
                case 81 -> {           // Q
                    throwNo++;
                    if (!remoteGuest()) {
                        game.players[me].wantThrow = true;
                    }
                    return;
                }
                case 258 -> {          // Tab — список котиков
                    showList = !showList;
                    return;
                }
                case 32 -> {           // пробел: прыжок
                    game.players[me].inJump = true;
                    return;
                }
                case 70 -> {           // F — тоже удар (если мышь недоступна)
                    attack();
                    return;
                }
                default -> {
                    if (code >= 49 && code <= 52) {
                        emoteNo++;
                        emoteId = code - 49;
                        if (!remoteGuest()) {
                            game.players[me].wantEmote = emoteId;
                        }
                        return;
                    }
                }
            }
        }
        if (code == 256) {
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

    private boolean remoteGuest() {
        return online && net != null && !net.host();
    }

    private void attack() {
        attackNo++;
        if (!remoteGuest()) {
            game.players[me].wantAttack = true;
        }
    }

    // ------------------------------------------------------------------ матч
    private void toMenu() {
        game = null;
        talk = null;
        chatOpen = false;
        online = false;
        screen = MENU;
        audio.music("music_menu");
    }

    void startSolo() {
        online = false;
        me = 0;
        long seed0 = System.nanoTime();
        game = new MysteryGame(MysteryView.map(pickMap(p.map, seed0 >>> 7)), seed0);
        game.mode = pickMode(p.mode, Math.max(4, Math.min(MysteryGame.MAX, p.players)), System.nanoTime());
        game.add(0, playerName, false, p.fur, p.hat);
        game.players[0].level = Meta.level(p.xp);
        game.players[0].style = p.style;
        java.util.Arrays.fill(bots, null);
        java.util.Arrays.fill(game.remote, false);
        int n = Math.max(4, Math.min(MysteryGame.MAX, p.players));
        long seed = System.nanoTime();
        for (int i = 1; i < n; i++) {
            game.add(i, BOT_NAMES[i - 1], true, (p.fur + i * 3) % KArt.CAT_FUR.length, (i * 5) % MArt.HAT_NAME.length);
            game.players[i].style = i % STYLES.length;
            bots[i] = new MysteryBot(i, p.level, seed + i);
        }
        begin();
    }

    private void begin() {
        game.start();
        for (MysteryBot b : bots) {
            if (b != null) {
                b.reset();
            }
        }
        MysteryGame g0 = game;
        g0.players[me].phrase = Math.max(0, Math.min(PHRASES.length - 1, p.phrase));
        phrasesSaid = false;
        talk = new MysteryTalk(g0, bots, System.nanoTime());
        g0.voter = i -> bots[i] != null ? bots[i].prime(g0) : -1;
        chatOpen = false;
        heardChat = 0;
        heardFx = 0;
        java.util.Arrays.fill(sentChat, 0);
        recorded = false;
        acc = 0;
        screen = PLAY;
        toast = "";
        huntBanner = 0;
        lastRole = -1;
        seenFeed = 0;
        wasAlive = true;
        lastCoins = 0;
        java.util.Arrays.fill(rolesAll, false);
        audio.music("music_play");
        if (!p.helpSeen) {
            p.helpSeen = true;
            p.save();
        }
    }

    private void startOnline() {
        online = true;
        me = net.slot;
        java.util.Arrays.fill(bots, null);
        java.util.Arrays.fill(lastAttack, 0);
        java.util.Arrays.fill(lastThrow, 0);
        java.util.Arrays.fill(lastAct, 0);
        java.util.Arrays.fill(lastEmote, 0);
        java.util.Arrays.fill(silentT, 0);
        attackNo = 0;
        throwNo = 0;
        actNo = 0;
        emoteNo = 0;
        gotRoster = net.host();
        game = new MysteryGame(MysteryView.map(pickMap(PartyLobby.value(net.settings, 3, lobbyOptions()), net.seed)), net.seed);
        if (net.host()) {
            int fill = PartyLobby.value(net.settings, 0, lobbyOptions());
            int lv = PartyLobby.value(net.settings, 1, lobbyOptions());
            int md = PartyLobby.value(net.settings, 2, lobbyOptions());
            int target = fill == 0 ? 8 : fill == 1 ? 6 : 0;
            int count = 0;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (net.present(i)) {
                    count++;
                }
            }
            game.mode = pickMode(md, Math.max(count, target), net.seed);
            long seed = net.seed;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (net.present(i)) {
                    game.add(i, net.name(i), false, i == me ? p.fur : i * 3, i == me ? p.hat : 0);
                    game.remote[i] = i != me;
                    if (i == me) {
                        game.players[i].level = Meta.level(p.xp);
                        game.players[i].style = p.style;
                    }
                } else if (count < target) {
                    count++;
                    game.add(i, BOT_NAMES[i % BOT_NAMES.length], true, (i * 3 + 1) % KArt.CAT_FUR.length, (i * 5) % MArt.HAT_NAME.length);
                    game.players[i].style = i % STYLES.length;
                    bots[i] = new MysteryBot(i, lv, seed + i);
                }
            }
            begin();
            sendRoster();
            sendRoles();
        } else {
            recorded = false;
            screen = PLAY;
            audio.music("music_play");
            lastRole = -1;
            seenFeed = 0;
            wasAlive = true;
            talk = null;
            chatOpen = false;
            heardChat = 0;
            heardFx = 0;
        }
    }

    private static PartyLobby.Option[] lobbyOptions() {
        return new PartyLobby.Option[]{new PartyLobby.Option("", new String[3]), new PartyLobby.Option("", LEVELS),
                new PartyLobby.Option("", new String[MysteryGame.MODES + 1]), new PartyLobby.Option("", new String[MysteryView.MAPS_COUNT + 1])};
    }

    private void sendRoster() {
        MysteryGame g = game;
        net.data(PartyMsg.ALL, Wire.pack(o -> {
            o.writeByte(3);
            g.writeRoster(o);
        }));
    }

    /** Каждому гостю — его роль; духам — все. */
    private void sendRoles() {
        MysteryGame g = game;
        for (int i = 1; i < MysteryGame.MAX; i++) {
            if (!g.players[i].here || g.players[i].bot || !net.present(i)) {
                continue;
            }
            boolean all = g.players[i].spirit || g.phase == MysteryGame.END;
            byte[] roles = g.roles(all, i);
            rolesAll[i] = all;
            net.data(i, Wire.pack(o -> {
                o.writeByte(4);
                o.write(roles);
            }));
        }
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
                int from = d.from();
                if (type == 1 && net.host() && from > 0 && from < MysteryGame.MAX && game.players[from].here && !game.players[from].bot) {
                    int lvl = in.readUnsignedByte();
                    float x = in.readFloat();
                    float y = in.readFloat();
                    float z = in.readFloat();
                    float yaw = in.readFloat();
                    float pitch = in.readFloat();
                    float jy = in.readFloat();
                    float sy = in.readFloat();
                    int fl = in.readUnsignedByte();
                    int at = in.readInt();
                    int th = in.readInt();
                    int ac = in.readInt();
                    int em = in.readInt();
                    int emId = in.readByte();
                    float sdt = Math.max(0.03F, silentT[from]);
                    silentT[from] = 0;
                    if (Float.isFinite(x) && Float.isFinite(z) && Float.isFinite(y) && Float.isFinite(yaw) && Float.isFinite(pitch)) {
                        game.acceptRemote(from, lvl, x, y, z, yaw, pitch, jy, sy, (fl & 1) != 0, (fl & 2) != 0, sdt);
                    }
                    MysteryGame.Player pl = game.players[from];
                    if (at != lastAttack[from]) {
                        lastAttack[from] = at;
                        pl.wantAttack = true;
                    }
                    if (th != lastThrow[from]) {
                        lastThrow[from] = th;
                        pl.wantThrow = true;
                    }
                    if (ac != lastAct[from]) {
                        lastAct[from] = ac;
                        pl.wantAct = true;
                    }
                    if (em != lastEmote[from] && emId >= 0 && emId < 4) {
                        lastEmote[from] = em;
                        pl.wantEmote = emId;
                    }
                } else if (type == 2 && !net.host() && from == 0) {
                    game.read(in, me);
                } else if (type == 3 && !net.host() && from == 0) {
                    game.readRoster(in);
                    gotRoster = true;
                } else if (type == 4 && !net.host() && from == 0) {
                    byte[] r = new byte[MysteryGame.MAX];
                    in.readFully(r);
                    game.applyRoles(r);
                } else if (type == 5 && net.host() && from > 0 && from < MysteryGame.MAX && game.players[from].here && !game.players[from].bot) {
                    String text = in.readUTF();
                    if (chatCd[from] <= 0) {
                        chatCd[from] = 0.5F;
                        game.say(from, text);
                    }
                } else if (type == 6 && !net.host() && from == 0) {
                    int n = in.readUnsignedByte();
                    for (int k = 0; k < n; k++) {
                        MysteryGame.Chat ch = new MysteryGame.Chat();
                        ch.id = in.readInt();
                        ch.from = in.readByte();
                        ch.ghost = in.readBoolean();
                        ch.text = in.readUTF();
                        if (ch.from >= 0 && ch.from < MysteryGame.MAX && ch.text.length() <= MysteryGame.CHAT_MAX + 8) {
                            game.chat.add(ch);
                            if (game.chat.size() > 40) {
                                game.chat.remove(0);
                            }
                        }
                    }
                } else if (type == 9 && from >= 0 && from < MysteryGame.MAX) {
                    int lv = in.readUnsignedByte();
                    int fur = in.readUnsignedByte();
                    int hat = in.readUnsignedByte();
                    int st = in.readUnsignedByte();
                    int phr = in.available() > 0 ? in.readUnsignedByte() : 0;
                    if (net.host() && game.players[from].here && !game.players[from].bot) {
                        MysteryGame.Player pl = game.players[from];
                        pl.phrase = phr % PHRASES.length;
                        pl.level = lv;
                        pl.fur = fur % KArt.CAT_FUR.length;
                        pl.hat = hat % MArt.HAT_NAME.length;
                        pl.style = st % STYLES.length;
                    }
                }
            } catch (IOException ignored) {
                // битый пакет пропускаем
            }
        }
        if (net.host()) {
            for (int i = 1; i < MysteryGame.MAX; i++) {
                chatCd[i] -= dt;
                MysteryGame.Player pl = game.players[i];
                silentT[i] += dt;
                if (pl.here && !pl.bot && !net.present(i)) {
                    game.botTakeOver(i);
                    bots[i] = new MysteryBot(i, MysteryBot.NORMAL, i);
                    say(Tr.t("Игрок вышел, за него играет бот"), KWid.WHITE);
                }
            }
        }
    }

    private void simulate(float dt) {
        MysteryGame g = game;
        MysteryGame.Player mine = g.players[me];
        boolean control = screen == PLAY;
        mine.inF = control ? (kUp ? 1 : 0) - (kDown ? 1 : 0) : 0;
        mine.inS = control ? (kRight ? 1 : 0) - (kLeft ? 1 : 0) : 0;
        mine.inSneak = control && kShift;
        mine.inUp = control && kSpace;
        mine.inDown = control && kShift;
        if (remoteGuest()) {
            g.guestTick(dt, me);
            sendT -= dt;
            if (sendT <= 0 && mine.here) {
                sendT = 0.066F;
                int lvl = mine.b.lvl;
                float x = mine.b.x;
                float y = mine.b.y;
                float z = mine.b.z;
                float yaw = mine.yaw;
                float pitch = mine.pitch;
                float jy = mine.jy;
                float sy = mine.spiritY;
                int fl = (mine.sneak ? 1 : 0) | (mine.moving ? 2 : 0);
                int at = attackNo;
                int th = throwNo;
                int ac = actNo;
                int em = emoteNo;
                int eid = emoteId;
                net.data(0, Wire.pack(o -> {
                    o.writeByte(1);
                    o.writeByte(lvl);
                    o.writeFloat(x);
                    o.writeFloat(y);
                    o.writeFloat(z);
                    o.writeFloat(yaw);
                    o.writeFloat(pitch);
                    o.writeFloat(jy);
                    o.writeFloat(sy);
                    o.writeByte(fl);
                    o.writeInt(at);
                    o.writeInt(th);
                    o.writeInt(ac);
                    o.writeInt(em);
                    o.writeByte(eid);
                }));
            }
            profile(dt);
            sound(g.events);
            g.events = 0;
            return;
        }
        // мелкие шаги: на любой частоте кадров игра идёт одинаково
        acc = Math.min(0.2F, acc + dt);
        while (acc >= 1 / 60.0F) {
            acc -= 1 / 60.0F;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (bots[i] != null && g.players[i].bot) {
                    bots[i].tick(g, 1 / 60.0F);
                }
            }
            g.tick(1 / 60.0F);
            if (online) {
                g.remoteSlide(1 / 60.0F);
            }
        }
        if (talk != null) {
            talk.tick(dt);
        }
        if (online) {
            sendT -= dt;
            if (sendT <= 0) {
                sendT = 0.066F;
                net.data(PartyMsg.ALL, Wire.pack(o -> {
                    o.writeByte(2);
                    g.write(o);
                }));
                // духам и в конце — все роли (после снимка: гость сначала узнаёт, что выбыл)
                for (int i = 1; i < MysteryGame.MAX; i++) {
                    MysteryGame.Player pl = g.players[i];
                    if (pl.here && !pl.bot && (pl.spirit || g.phase == MysteryGame.END) && !rolesAll[i]) {
                        sendRoles();
                        break;
                    }
                }
            }
            sendChats();
            rosterT -= dt;
            if (rosterT <= 0) {
                rosterT = 2.0F;
                sendRoster();
            }
        }
        sound(g.events);
        g.events = 0;
    }

    /** Хозяин: новые сообщения чата — каждому гостю те, что ему можно читать (духи — только духам). */
    private void sendChats() {
        MysteryGame g = game;
        for (int i = 1; i < MysteryGame.MAX; i++) {
            MysteryGame.Player pl = g.players[i];
            if (!pl.here || pl.bot || !net.present(i)) {
                continue;
            }
            java.util.List<MysteryGame.Chat> out = new java.util.ArrayList<>();
            for (MysteryGame.Chat ch : g.chat) {
                if (ch.id > sentChat[i]) {
                    sentChat[i] = ch.id;
                    if (g.canRead(i, ch) && out.size() < 20) {
                        out.add(ch);
                    }
                }
            }
            if (!out.isEmpty()) {
                net.data(i, Wire.pack(o -> {
                    o.writeByte(6);
                    o.writeByte(out.size());
                    for (MysteryGame.Chat ch : out) {
                        o.writeInt(ch.id);
                        o.writeByte(ch.from);
                        o.writeBoolean(ch.ghost);
                        o.writeUTF(ch.text);
                    }
                }));
            }
        }
    }

    /** Раз в несколько секунд рассказываем хозяину свой уровень и внешность. */
    private void profile(float dt) {
        profileT -= dt;
        if (profileT <= 0) {
            profileT = 3.0F;
            int lv = Math.min(255, Meta.level(p.xp));
            int fur = p.fur;
            int hat = p.hat;
            int st = p.style;
            int phr = Math.max(0, Math.min(PHRASES.length - 1, p.phrase));
            net.data(0, Wire.pack(o -> {
                o.writeByte(9);
                o.writeByte(lv);
                o.writeByte(fur);
                o.writeByte(hat);
                o.writeByte(st);
                o.writeByte(phr);
            }));
        }
    }

    /** Звуки с места: мяуканье, шипение, писк уточки, шкурка, коробка — тише издалека и через этаж. */
    /** Перекличка в прятках слышна далеко (на 35 м), чтобы ищущий мог идти на звук. */
    private float tauntVol(MysteryGame.Fx f) {
        float d = (float) Math.sqrt((f.x - view.camX) * (f.x - view.camX) + (f.y - view.camY) * (f.y - view.camY) * 2 + (f.z - view.camZ) * (f.z - view.camZ));
        float v = Math.max(0, 1 - d / 36.0F);
        return v * v;
    }

    private void placeSounds() {
        MysteryGame g = game;
        if (g == null) {
            return;
        }
        for (MysteryGame.Fx f : g.fx) {
            if (f.id <= heardFx) {
                continue;
            }
            heardFx = Math.max(heardFx, f.id);
            if (f.t > 0.5F) {
                continue;
            }
            float d = (float) Math.sqrt((f.x - view.camX) * (f.x - view.camX) + (f.y - view.camY) * (f.y - view.camY) * 4 + (f.z - view.camZ) * (f.z - view.camZ));
            float vol = Math.max(0, 1 - d / 20.0F);
            vol *= vol;
            if (vol < 0.03F && f.type != MysteryGame.X_TAUNT && f.type != MysteryGame.X_BOOM) {
                continue;
            }
            int who = f.who >= 0 && f.who < MysteryGame.MAX ? f.who : 0;
            // у каждого котика свой голос: высота от окраса и номера
            float voice = 0.88F + ((g.players[who].fur * 37 + who * 53) % 29) / 29.0F * 0.3F;
            switch (f.type) {
                case MysteryGame.X_MEOW -> audio.sfx("meow" + (1 + (who + g.players[who].fur) % 4), voice, 0.85F * vol);
                case MysteryGame.X_MEOW_ANGRY -> audio.sfx("meow_angry", voice, 1.0F * vol);
                case MysteryGame.X_HISS -> audio.sfx("hiss", voice, 0.9F * vol);
                case MysteryGame.X_SQUEAK -> audio.sfx("squeak", 0.9F + (f.id % 5) * 0.06F, 0.8F * vol);
                case MysteryGame.X_PEEL -> audio.sfx("peel", 1.0F, 0.9F * vol);
                case MysteryGame.X_BOX -> audio.sfx("box", 0.9F + (f.id % 3) * 0.1F, 0.7F * vol);
                case MysteryGame.X_DISGUISE -> audio.sfx("disguise", 1.0F, 0.7F * vol);
                case MysteryGame.X_SNEEZE -> audio.sfx("sneeze", voice, 1.0F * vol);
                case MysteryGame.X_PURR -> audio.sfx("purr", voice, 0.8F * vol);
                case MysteryGame.X_EAT -> audio.sfx("eat", 1.0F, 0.8F * vol);
                case MysteryGame.X_YARN -> audio.sfx("pop", 0.6F, 0.5F * vol);
                case MysteryGame.X_BOOM -> audio.sfx("pboom", 0.95F + (f.id % 3) * 0.05F, Math.max(0.35F, vol));
                case MysteryGame.X_PASS -> audio.sfx("pass", 1.0F + (f.id % 4) * 0.05F, Math.max(0.3F, vol) * 0.8F);
                case MysteryGame.X_FOUND -> audio.sfx("found", 1.0F, Math.max(0.35F, vol));
                case MysteryGame.X_TAUNT -> audio.sfx("meow" + (1 + (who + g.players[who].fur) % 4), voice, 0.9F * Math.max(vol, tauntVol(f)));
                default -> {
                }
            }
        }
        boolean high = g.tide() > 0.5F;
        if (high && !tideSound) {
            audio.sfx("splash", 0.55F, 0.9F);
        }
        tideSound = high;
        for (MysteryGame.Chat ch : g.chat) {
            if (ch.id > heardChat) {
                heardChat = ch.id;
                if (ch.from != me && g.canRead(me, ch) && ch.t < 1) {
                    audio.sfx("chat", ch.ghost ? 1.3F : 1.0F, 0.35F);
                }
            }
        }
    }

    private void sound(int ev) {
        placeSounds();
        if (ev == 0) {
            return;
        }
        if ((ev & MysteryGame.E_START) != 0) {
            audio.sfx("round", 1.0F, 0.8F);
        }
        if ((ev & MysteryGame.E_SWING) != 0) {
            audio.sfx("swing", 1.0F, 0.6F);
        }
        if ((ev & MysteryGame.E_KNOCK) != 0) {
            audio.sfx("knock", 0.9F + (t * 7 % 1) * 0.2F, 0.9F);
        }
        if ((ev & MysteryGame.E_SHOOT) != 0) {
            audio.sfx("squirt", 1.0F, 0.7F);
        }
        if ((ev & MysteryGame.E_SOAK) != 0) {
            audio.sfx("splash", 1.0F, 0.9F);
        }
        if ((ev & MysteryGame.E_THROW) != 0) {
            audio.sfx("throw", 1.0F, 0.7F);
        }
        if ((ev & MysteryGame.E_SECRET) != 0) {
            audio.sfx("secret", 1.0F, 0.8F);
        }
        if ((ev & MysteryGame.E_THUNDER) != 0) {
            audio.sfx("thunder", 0.85F + (t * 3 % 1) * 0.3F, 0.85F);
        }
        if ((ev & MysteryGame.E_SLIP) != 0) {
            audio.sfx("slip", 1.0F, 0.8F);
        }
        if ((ev & MysteryGame.E_GUN_DROP) != 0) {
            audio.sfx("gun", 0.7F, 0.8F);
        }
        if ((ev & MysteryGame.E_GUN_PICK) != 0) {
            audio.sfx("gun", 1.2F, 0.8F);
        }
        if ((ev & MysteryGame.E_HUNT) != 0) {
            audio.sfx("hunt", 1.0F, 1.0F);
            huntBanner = 3.5F;
        }
        if ((ev & MysteryGame.E_EMOTE) != 0) {
            audio.sfx("pop", 1.0F + (t * 5 % 1) * 0.3F, 0.5F);
        }
        if ((ev & (MysteryGame.E_SPRINKLER | MysteryGame.E_PILLOW_BACK)) != 0) {
            audio.sfx("poof", 1.0F, 0.6F);
        }
        if ((ev & MysteryGame.E_BLACKOUT) != 0) {
            audio.sfx("thunder", 0.6F, 1.0F);
        }
        if ((ev & MysteryGame.E_GO) != 0) {
            audio.sfx("go", 1.0F, 0.9F);
            goBanner = 3.0F;
        }
        if ((ev & MysteryGame.E_HOT) != 0) {
            audio.sfx("pass", 0.7F, 0.8F);
        }
    }

    /** Тиканье горячей подушки (чем меньше осталось, тем чаще) и писк счёта в прятках. */
    private void partySounds(float dt) {
        MysteryGame g = game;
        if (g == null || g.phase != MysteryGame.PLAY) {
            tickAcc = 0;
            beepSec = -1;
            return;
        }
        if (g.mode == MysteryGame.M_HOT && g.hot >= 0 && g.hot < MysteryGame.MAX) {
            float k = Math.max(0, Math.min(1, g.hotT / g.hotMax));
            float interval = 0.14F + 0.75F * k;
            tickAcc += dt;
            if (tickAcc >= interval) {
                tickAcc = 0;
                MysteryGame.Player h = g.players[g.hot];
                float d = (float) Math.hypot(h.b.x - view.camX, h.b.z - view.camZ) + Math.abs(h.b.y - view.camY) * 2;
                float vol = g.hot == me ? 0.9F : Math.max(0.12F, 0.7F * (1 - d / 25.0F));
                audio.sfx("tick", k < 0.3F ? 1.25F : 1.0F, vol);
            }
        }
        if (g.mode == MysteryGame.M_HIDE && g.counting()) {
            int sec = (int) Math.ceil(MysteryGame.HIDE_TIME - g.time);
            if (sec != beepSec && sec <= 5 && sec > 0) {
                audio.sfx("beep", sec == 1 ? 1.3F : 1.0F, g.players[me].role == MysteryGame.KILLER ? 0.7F : 0.35F);
            }
            beepSec = sec;
        }
    }

    private void say(String s, int col) {
        toast = s;
        toastT = 2.8F;
        toastCol = col;
    }

    /** Хозяин: победители говорят свою фразу и танцуют (боты — случайную). */
    private void victoryPhrases() {
        MysteryGame g = game;
        if (g.phase != MysteryGame.END) {
            phrasesSaid = false;
            return;
        }
        if (phrasesSaid || remoteGuest() || g.phaseT < 0.8F) {
            return;
        }
        phrasesSaid = true;
        java.util.Random r = new java.util.Random(g.time > 0 ? (long) (g.time * 1000) : 7);
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player q = g.players[i];
            if (!q.here || !g.won(i)) {
                continue;
            }
            int ph = q.bot ? r.nextInt(6) : Math.max(0, q.phrase);
            g.say(i, PHRASES[ph % PHRASES.length]);
            if (q.alive) {
                q.wantEmote = 1;   // победный танец
            }
        }
    }

    private void record() {
        if (recorded || game == null || game.phase != MysteryGame.END) {
            return;
        }
        if (remoteGuest() && game.players[me].role == MysteryGame.UNKNOWN) {
            return;   // роли ещё не пришли
        }
        recorded = true;
        MysteryGame g = game;
        MysteryGame.Player mine = g.players[me];
        levelBefore = Meta.level(p.xp);
        boolean won = g.won(me);
        xpGain = 20 + mine.stars * 12 + (won ? 40 : 0);
        p.xp += xpGain;
        p.chestPts += 25 + (won ? 35 : 0);
        chestsGain = 0;
        while (p.chestPts >= 100) {
            p.chestPts -= 100;
            chestsGain++;
        }
        p.chests = Math.min(99, p.chests + chestsGain);
        p.matches++;
        p.knocks += mine.role == MysteryGame.KILLER && !g.party() ? mine.kills : 0;
        p.coins += mine.coinsTotal;
        serverNote = "";
        if (won) {
            p.wins++;
            if (online) {
                p.onlineWins++;
            }
            if (mine.role == MysteryGame.KILLER && !g.party()) {
                p.killerWins++;
                if (net != null && p.killerWins > p.sentKiller) {
                    p.sentKiller = p.killerWins;
                    net.submitRecord(PartyMsg.B_MYS_KILLER, p.killerWins);
                    serverNote = Tr.t("Рекорд злодея отправлен на сервер");
                }
            } else if (mine.role == MysteryGame.DETECTIVE) {
                p.detectiveWins++;
            }
            audio.sfx("fanfare", 1.0F, 1.0F);
        } else {
            audio.sfx("fail", 1.0F, 0.8F);
        }
        boolean iSoaked = false;
        for (MysteryGame.Player q : g.players) {
            iSoaked |= q.here && q.role == MysteryGame.KILLER && !q.alive && q.cause == MysteryGame.C_WATER && q.knockedBy == me;
        }
        if (g.winReason == MysteryGame.R_SOAKED && iSoaked) {
            p.soaks++;
            p.heroWins++;
            if (net != null && p.soaks > p.sentSoaks) {
                p.sentSoaks = p.soaks;
                net.submitRecord(PartyMsg.B_MYS_SOAKS, p.soaks);
                serverNote = Tr.t("Рекорд героя отправлен на сервер");
            }
        }
        p.save();
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void frame(FCanvas c, float dt) {
        t += dt;
        mySayCd -= dt;
        if (game == null || screen != PLAY && screen != END) {
            chatOpen = false;
        }
        w.begin(c);
        network(dt);
        if (game != null) {
            if (screen == PLAY || screen == END || online) {
                simulate(dt);
                if (game != null) {
                    victoryPhrases();
                    record();
                    if (game.phase == MysteryGame.END && screen == PLAY && game.phaseT > 3.5F) {
                        screen = END;
                    }
                }
            }
        } else {
            demoTick(dt);
        }
        if (game == null && (screen == PLAY || screen == PAUSE || screen == END)) {
            screen = MENU;
        }
        int W = c.w();
        int H = c.h();
        float k = RunUi.fullRes(scale, W, H);
        // 3D от первого лица: не больше ~1 млн пикселей (дальше кадр растягивается со сглаживанием) — плавно и на больших экранах
        float maxPix = 1.0E6F;
        if (W * k * H * k > maxPix) {
            k = (float) Math.sqrt(maxPix / ((float) W * H));
        }
        MysteryGame shown = game != null ? game : demo;
        boolean ready = game == null || game.players[me].here;
        if (ready && shown != null) {
            view.render(shown, game != null ? me : -1, Math.max(1, Math.round(W * k)), Math.max(1, Math.round(H * k)), screen == PAUSE && !online ? 0 : dt);
            c.pixels(0, view.r.px(), view.r.w, view.r.h, 0, 0, W, H);
        } else {
            c.fill(0, 0, W, H, 0xFF100C1C);
            w.centeredS(Tr.t("Подключаемся к особняку..."), W / 2, H / 2 - 4, W - 10, KWid.WHITE);
        }
        modeNow = shown != null ? shown.mode : MysteryGame.M_CLASSIC;
        if (game != null && ready && (screen == PLAY || screen == PAUSE || screen == END)) {
            overlays(c);
            if (screen == PLAY) {
                hud(c, dt);
            }
        } else if (game == null) {
            c.fill(0, 0, W, H, 0x4A0A0818);
        }
        switch (screen) {
            case MENU -> menu(c);
            case SETUP -> setup(c);
            case HELP -> help(c);
            case PAUSE -> pause(c);
            case END -> {
                end(c);
                if (screen == END && game != null) {
                    chatBox(c, true);
                }
            }
            case CHEST -> chestScreen(c, dt);
            case WARDROBE -> wardrobe(c);
            case RECORDS -> {
                recT -= dt;
                if (recT <= 0 && net != null) {
                    recT = 4.0F;
                    net.askRecords(recBoard);
                }
                boolean killer = recBoard == PartyMsg.B_MYS_KILLER;
                if (Meta.records(c, w, net, recBoard, killer ? Tr.t("Рекорды: победы злодея") : Tr.t("Рекорды: злодей промок"),
                        killer ? Tr.t(" побед") : Tr.t(" раз"), t)) {
                    screen = MENU;
                }
                if (w.btn(killer ? Tr.t("Герои") : Tr.t("Злодеи"), 6, 4, 70, 16, true, KWid.LAV)) {
                    recBoard = killer ? PartyMsg.B_MYS_SOAKS : PartyMsg.B_MYS_KILLER;
                    recT = 0;
                }
            }
            case LOBBY -> {
                if (lobby.frame(c, net, dt) == PartyLobby.BACK) {
                    screen = MENU;
                }
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ заставка меню: котики гуляют, камера облетает дом
    private static final float[][] TOUR = {
            {23.5F, 1.25F, 25.6F, (float) Math.PI, 0.05F},
            {23.5F, 1.35F, 17.0F, (float) Math.PI * 0.75F, 0.1F},
            {36.5F, 1.2F, 13.0F, (float) Math.PI, 0.02F},
            {36.0F, 1.3F, 24.5F, -2.4F, 0.08F},
            {36.0F, 1.3F, 7.0F, 0.5F, 0.06F},
            {10.5F, 4.4F, 20.5F, 0.6F, 0.12F},
            {36.0F, 4.4F, 18.0F, -2.6F, 0.15F}};
    private static final float[][] TOUR_ISLAND = {
            {12.5F, 1.3F, 18.5F, 1.96F, -0.12F},
            {38.0F, 1.3F, 30.0F, -3.05F, -0.2F},
            {23.5F, 1.3F, 34.5F, (float) Math.PI, -0.06F},
            {29.0F, 4.5F, 13.0F, 0.78F, 0.08F},
            {14.0F, 1.3F, 15.5F, -2.5F, 0.05F},
            {20.0F, -1.9F, 20.0F, 0.98F, 0.05F}};

    private void demoTick(float dt) {
        if (demo == null || demo.phase == MysteryGame.END && demo.phaseT > 4 || demo.map.id != (p.map == 1 ? 1 : 0)) {
            demo = new MysteryGame(MysteryView.map(p.map == 1 ? 1 : 0), System.nanoTime());
            for (int i = 0; i < 6; i++) {
                demo.add(i, BOT_NAMES[i], true, i * 2, (i * 5) % MArt.HAT_NAME.length);
                demoBots[i] = new MysteryBot(i, MysteryBot.HARD, i + 7);
            }
            demo.start();
        }
        float step = Math.min(0.05F, dt);
        for (int i = 0; i < 6; i++) {
            demoBots[i].tick(demo, step);
        }
        demo.tick(step);
        demo.events = 0;
        // камера: медленный проезд между точками
        tourT += dt;
        float seg = 9.0F;
        float[][] tour = demo.map.id == 1 ? TOUR_ISLAND : TOUR;
        int a = (int) (tourT / seg) % tour.length;
        float u = (tourT % seg) / seg;
        float[] q = tour[a];
        view.tourX = q[0] + (float) Math.sin(q[3]) * u * 1.6F;
        view.tourY = q[1];
        view.tourZ = q[2] + (float) Math.cos(q[3]) * u * 1.6F;
        view.tourYaw = q[3] + (u - 0.5F) * 0.5F;
        view.tourPitch = q[4];
    }

    // ------------------------------------------------------------------ экраны меню
    private void menu(FCanvas c) {
        int W = c.w();
        int H = c.h();
        String title = Tr.t("ТАЙНА ОСОБНЯКА");
        w.logo(title, 8, 3.0F, 0xFFCDBDF2);
        int ly = 12 + Math.round(9 * KWid.logoK(c, title, 3.0F));
        w.centeredS(Tr.t("Кто из котиков прячет подушку?"), W / 2, ly, W - 10, KWid.WHITE);
        int bw = Math.min(170, W - 20);
        int x = (W - bw) / 2;
        int y = Math.min(ly + 16, H - 132);
        if (w.iconBtn(Tr.t("Играть с ботами"), KWid.I_PLAY, x, y, bw, 18, KWid.LAV)) {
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
            phrasePick = p.phrase;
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
        if (y + 122 < H - 10) {
            w.centeredS(Tr.t("Побед: ") + p.wins + "   " + Tr.t("Матчей: ") + p.matches, W / 2, H - 11, W - 8, KWid.WHITE);
        }
    }

    private void setup(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t(p.map == 1 ? "Новая ночь на острове" : p.map == 2 ? "Новая ночь" : "Новая ночь в особняке"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 185);
        int y = Math.max(24, (H - ph) / 2 + 8);
        y = Math.min(y, H - ph - 3);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        String[] counts = {"4", "5", "6", "7", "8"};
        p.players = row(c, x, yy, pw, Tr.t("Котиков"), counts, p.players - 4) + 4;
        yy += 17;
        String sub = p.mode == MysteryGame.M_FIGHT ? Tr.t("Ты и боты; подушки достанутся всем!")
                : p.mode == MysteryGame.M_HIDE ? Tr.t("Ты и боты; кто-то будет искать, остальные прятаться")
                : p.mode == MysteryGame.M_HOT ? Tr.t("Ты и боты; горячую подушку передают по кругу")
                : Tr.t("Ты и боты; одному из вас достанется подушка");
        w.centered(sub, W / 2, yy, pw - 10, KWid.MUTED);
        yy += 12;
        p.level = row(c, x, yy, pw, Tr.t("Боты"), LEVELS, p.level);
        yy += 17;
        p.fur = row(c, x, yy, pw, Tr.t("Окрас"), furNames(), Math.floorMod(p.fur, KArt.CAT_FUR.length));
        yy += 17;
        String[] sens = {"30%", "50%", "75%", "100%", "130%", "170%", "220%"};
        float[] sv = {0.3F, 0.5F, 0.75F, 1.0F, 1.3F, 1.7F, 2.2F};
        int si = 3;
        for (int i = 0; i < sv.length; i++) {
            if (Math.abs(sv[i] - p.sens) < Math.abs(sv[si] - p.sens)) {
                si = i;
            }
        }
        p.sens = sv[row(c, x, yy, pw, Tr.t("Мышь"), sens, si)];
        yy += 17;
        p.mode = row(c, x, yy, pw, Tr.t("Режим"), modeNames(), p.mode);
        yy += 17;
        p.map = row(c, x, yy, pw, Tr.t("Карта"), mapNames(), p.map);
        int by = y + ph - 22;
        int half = (pw - 18) / 2;
        if (w.btn(Tr.t("Назад"), x + 6, by, half, 17, true, KWid.PAPER)) {
            p.save();
            screen = MENU;
        }
        if (w.btn(Tr.t("Начать ночь"), x + 12 + half, by, half, 17, true, KWid.LAV)) {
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
        v = Math.floorMod(v, n);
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
        int pw = Math.min(310, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 28, 330);
        w.sticker(x, 25, pw, ph, KWid.PAPER);
        String[] lines = {Tr.t("Ночь, гроза, особняк. Каждому котику тайно выдаётся роль."),
                Tr.t("Невинные: собирайте монетки и выживайте. 10 монеток — водомёт на один выстрел."),
                Tr.t("Детектив: у тебя водомёт. Облей злодея! Облил невинного — выбываешь сам."),
                Tr.t("Злодей: ЛКМ — удар подушкой, Q — бросок. Брошенную подушку надо подобрать."),
                Tr.t("Мышь — смотреть, WASD — ходить, Shift — красться, пробел — прыжок."),
                Tr.t("E у шкафа или камина — тайный ход. Замри в шторах или кустах — тебя не видно."),
                Tr.t("1–4 — эмоции, «Это он!» показывает на котика под прицелом."),
                Tr.t("Выбили? Ты дух: летай, смотри роли и дуй перьями (E)."),
                Tr.t("Последняя минута — охота: злодей бегает быстрее."),
                Tr.t("У каждого котика шарфик своего цвета — тот же цвет у ника и в чате. Tab — список котиков."),
                Tr.t("T или Enter — чат. Боты понимают: «это Пончик!», «кто злодей?», «где ты?», «пошли со мной», «помогите!»."),
                Tr.t("Банан (Q) — кинь шкурку под лапы. Уточка пищит, если на неё наступить. Коробка (E) — спрячься и ползи."),
                Tr.t("Злодей может надеть шапку выбитого котика (E у тела) и притвориться им."),
                Tr.t("После выбивания у злодея 5 секунд перезарядки, а из-за аллергии на перья он вскоре чихнёт — прислушивайся!"),
                Tr.t("Кошачья мята заставляет танцевать, клубок укатывается от пинка, рыбка (E) ускоряет. Боты за ними бегают."),
                Tr.t("Режимы: два злодея, последний герой, ночь без света, тараканьи бега."),
                Tr.t("Остров с маяком: прилив заливает пляж — там скользко и медленно. Луч маяка выдаёт всех, на кого упал."),
                Tr.t("Подушечная битва: все против всех, у каждого 4 сердечка, рыбка лечит. Последний на ногах — чемпион."),
                Tr.t("Прятки: ищущий считает до 20. Прячься в шторах, кустах, коробке или нажми E и стань вазой. Найденные ищут вместе с ним."),
                Tr.t("Горячая подушка: она тикает всё чаще. Передай её касанием или ЛКМ, пока не взорвалась у тебя!")};
        int y = 31;
        int limit = 25 + ph - 24;
        helpPage = Math.max(0, Math.min(lines.length - 1, helpPage));
        int next = lines.length;
        for (int k = helpPage; k < lines.length; k++) {
            int need = c.wrap(lines[k], pw - 16).size();
            if (y + Math.min(3, need) * 10 > limit) {
                next = k;
                break;
            }
            y += w.para(lines[k], x + 8, y, pw - 16, 3, KWid.INK, false) + 3;
        }
        int by = 25 + ph - 21;
        boolean more = next < lines.length;
        if (more || helpPage > 0) {
            if (w.btn(Tr.t("Понятно"), x + 6, by, 80, 16, true, KWid.BUTTER)) {
                helpPage = 0;
                screen = MENU;
            }
            if (w.btn(more ? Tr.t("Дальше") : Tr.t("Сначала"), x + pw - 86, by, 80, 16, true, KWid.LAV)) {
                helpPage = more ? next : 0;
            }
        } else if (w.btn(Tr.t("Понятно"), W / 2 - 45, by, 90, 16, true, KWid.BUTTER)) {
            screen = MENU;
        }
    }

    private void openChest(int back) {
        if (p.chests <= 0) {
            return;
        }
        chestBack = back;
        p.chests--;
        Meta.Reward r = Meta.roll(chestRnd, p.hats, p.styles, STYLES, null);
        if (r.kind() == Meta.R_XP && chestRnd.nextFloat() < 0.45F) {
            // вместо опыта — новая победная фраза
            java.util.List<Integer> miss = new java.util.ArrayList<>();
            for (int i = 2; i < PHRASES.length; i++) {
                if (!p.phrases.contains(i)) {
                    miss.add(i);
                }
            }
            if (!miss.isEmpty()) {
                int ph = miss.get(chestRnd.nextInt(miss.size()));
                p.phrases.add(ph);
                p.phrase = ph;
                p.save();
                chest.start(new Meta.Reward(9, ph, 0, Meta.RARE, Tr.t("Фраза: ") + "«" + PHRASES[ph] + "»"), p.chests);
                screen = CHEST;
                return;
            }
        }
        switch (r.kind()) {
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

    private void wardrobe(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Гардероб"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 158);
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
        stylePick = row(c, x, yy, pw, Tr.t("Перья"), STYLES, stylePick);
        yy += 17;
        boolean st = stylePick == 0 || p.styles.contains(stylePick);
        if (w.btn(p.style == stylePick ? Tr.t("Выбрано") : st ? Tr.t("Выбрать") : Tr.t("Только из сундучка"), x + 8, yy, pw - 16, 15, st && p.style != stylePick, KWid.LAV)) {
            p.style = stylePick;
            p.save();
        }
        yy += 19;
        phrasePick = row(c, x, yy, pw, Tr.t("Фраза"), PHRASES, phrasePick);
        yy += 17;
        boolean ph2 = phrasePick <= 1 || p.phrases.contains(phrasePick);
        if (w.btn(p.phrase == phrasePick ? Tr.t("Выбрана") : ph2 ? Tr.t("Выбрать") : Tr.t("Только из сундучка"), x + 8, yy, pw - 16, 15, ph2 && p.phrase != phrasePick,
                KWid.MINT)) {
            p.phrase = phrasePick;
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

    // ------------------------------------------------------------------ игра
    static String roleName(int role) {
        if (modeNow == MysteryGame.M_FIGHT && role == MysteryGame.KILLER) {
            return Tr.t("Боец");
        }
        if (modeNow == MysteryGame.M_HIDE && role == MysteryGame.KILLER) {
            return Tr.t("Ищущий");
        }
        if (modeNow == MysteryGame.M_HIDE && role == MysteryGame.INNOCENT) {
            return Tr.t("Прячется");
        }
        if (modeNow == MysteryGame.M_HOT && role == MysteryGame.INNOCENT) {
            return Tr.t("Игрок");
        }
        return switch (role) {
            case MysteryGame.KILLER -> Tr.t("Злодей");
            case MysteryGame.DETECTIVE -> Tr.t("Детектив");
            case MysteryGame.INNOCENT -> Tr.t("Невинный");
            default -> "?";
        };
    }

    static int roleColor(int role) {
        if (modeNow == MysteryGame.M_FIGHT && role == MysteryGame.KILLER) {
            return C_FIGHTER;
        }
        return switch (role) {
            case MysteryGame.KILLER -> C_KILLER;
            case MysteryGame.DETECTIVE -> C_DETECTIVE;
            case MysteryGame.INNOCENT -> C_INNOCENT;
            default -> KWid.WHITE;
        };
    }

    private String nameOf(int i) {
        MysteryGame.Player pl = game.players[i];
        String n = pl.name == null || pl.name.isEmpty() ? Tr.t("Котик") + " " + (i + 1) : pl.name;
        return pl.level > 0 && !pl.bot ? n + " [" + pl.level + "]" : n;
    }

    /** Прятки: я ищущий и ещё считаю — экран тёмный, ничего не видно. */
    private boolean blind() {
        MysteryGame g = game;
        return g != null && g.mode == MysteryGame.M_HIDE && g.counting() && g.players[me].alive && g.players[me].role == MysteryGame.KILLER;
    }

    /** Затемнение, вспышка молнии, красная рамка охоты. */
    private void overlays(FCanvas c) {
        MysteryGame g = game;
        int W = c.w();
        int H = c.h();
        if (g.blackoutT > 0) {
            c.fill(0, 0, W, H, 0x9A000004);
        }
        if (g.flashT > 0) {
            int a = Math.min(150, (int) (g.flashT * 420));
            c.fill(0, 0, W, H, (a << 24) | 0xDCE0FF);
        }
        if (g.hunt && g.phase == MysteryGame.PLAY && ((int) (t * 2.5F) & 1) == 0) {
            int col = 0x88FF3050;
            c.fill(0, 0, W, 3, col);
            c.fill(0, H - 3, W, 3, col);
            c.fill(0, 3, 3, H - 6, col);
            c.fill(W - 3, 3, 3, H - 6, col);
        }
        MysteryGame.Player my = g.players[me];
        // горячая подушка в лапах: красная пульсирующая рамка
        if (g.mode == MysteryGame.M_HOT && g.hot == me && my.alive && g.phase == MysteryGame.PLAY) {
            float k = Math.max(0, Math.min(1, g.hotT / g.hotMax));
            float pulse = 0.5F + 0.5F * (float) Math.sin(t * (6 + (1 - k) * 18));
            int a = (int) (0x14 + pulse * (0x24 + (1 - k) * 0x40));
            int band = Math.max(3, Math.min(W, H) / 20);
            for (int q = 0; q < 2; q++) {
                int aa = a * (2 - q) / 2;
                int b = band * (q + 1) / 2;
                int col = (aa << 24) | 0xFF4A1A;
                c.fill(0, 0, W, b, col);
                c.fill(0, H - b, W, b, col);
                c.fill(0, b, b, H - 2 * b, col);
                c.fill(W - b, b, b, H - 2 * b, col);
            }
        }
        // прятки: ищущий считает с закрытыми глазами
        if (blind()) {
            c.fill(0, 0, W, H, 0xF4100C18);
            int left = (int) Math.ceil(g.phase == MysteryGame.ROLES ? MysteryGame.HIDE_TIME : MysteryGame.HIDE_TIME - g.time);
            if (g.phase == MysteryGame.PLAY) {
                w.logo(String.valueOf(Math.max(1, left)), Math.round(H * 0.36F), 3.5F, KWid.BUTTER);
                w.centeredS(Tr.t("Ты считаешь с закрытыми глазами. Котики прячутся!"), W / 2, Math.round(H * 0.36F) + 40, W - 16, KWid.WHITE);
            }
            return;
        }
        // в укрытии: по краям экрана листья / ткань штор / шарики
        if (my.alive && g.onHideSpot(my)) {
            int hc = MysteryMap.idx(my.b.lvl, (int) Math.floor(my.b.x), (int) Math.floor(my.b.z));
            int f = g.map.furn[hc];
            int col = f == MysteryMap.F_CURTAIN ? 0x8A1E2A : f == MysteryMap.F_BUSH ? 0x2E5A34 : f == MysteryMap.F_BOXES ? 0x9A7048 : 0x9A6AC8;
            int band = Math.max(6, Math.min(W, H) / 7);
            for (int k = 0; k < 4; k++) {
                int a = (my.hidden ? 0xB0 : 0x60) * (4 - k) / 4;
                int b = band * (k + 1) / 4;
                c.fill(0, 0, W, b, (a << 24) | col);
                c.fill(0, H - b, W, b, (a << 24) | col);
                c.fill(0, b, b, H - 2 * b, (a << 24) | col);
                c.fill(W - b, b, b, H - 2 * b, (a << 24) | col);
            }
            if (f == MysteryMap.F_BALLPIT) {
                int[] balls = {0xFFF08AB4, 0xFF9FE0B8, 0xFFF7D774, 0xFFE2554F, 0xFF8CC8F0};
                for (int k = 0; k < 24; k++) {
                    int x = (k * 97) % W;
                    int y = H - 4 - (k * 37) % Math.max(1, band);
                    c.fill(x, y, 6, 6, balls[k % balls.length]);
                }
            }
        }
        if (my.inBox && my.alive) {
            // взгляд из коробки: картон со всех сторон и щёлочка
            int top = H * 30 / 100;
            int bot = H * 30 / 100;
            int side = W * 10 / 100;
            c.fill(0, 0, W, top, 0xF0A87A44);
            c.fill(0, H - bot, W, bot, 0xF0A87A44);
            c.fill(0, top, side, H - top - bot, 0xF09A6E3A);
            c.fill(W - side, top, side, H - top - bot, 0xF09A6E3A);
            for (int k = 0; k < 6; k++) {
                c.fill(0, top - 3 - k * 9, W, 1, 0x40000000);
                c.fill(0, H - bot + 3 + k * 9, W, 1, 0x40000000);
            }
            c.fill(side, top, W - 2 * side, 2, 0x80301A08);
            c.fill(side, H - bot - 2, W - 2 * side, 2, 0x80301A08);
        }
        if (my.wetT > 0 && my.alive) {
            // капли на «объективе»
            for (int k = 0; k < 10; k++) {
                int x = (int) ((k * 97 + (int) (t * 7)) % W);
                int y = (int) ((k * 53 + t * 60 + k * 11) % H);
                c.fill(x, y, 2, 3, 0x509CD8FF);
            }
        }
    }

    private void hud(FCanvas c, float dt) {
        MysteryGame g = game;
        int W = c.w();
        int H = c.h();
        MysteryGame.Player my = g.players[me];
        int role = my.role;
        boolean seeRoles = my.spirit || !my.alive || g.phase == MysteryGame.END || g.party();
        boolean hotMe = g.mode == MysteryGame.M_HOT && g.hot == me;
        partySounds(dt);
        // ---- прицел
        int cx = W / 2;
        int cy = H / 2;
        if (my.alive && g.phase != MysteryGame.END && !blind()) {
            boolean armed = my.armed() || role == MysteryGame.KILLER && my.pillow || hotMe;
            int cc = view.aimed >= 0 && armed ? 0xFFFF8A8A : 0xDDFFFFFF;
            c.fill(cx - 4, cy, 3, 1, cc);
            c.fill(cx + 2, cy, 3, 1, cc);
            c.fill(cx, cy - 4, 1, 3, cc);
            c.fill(cx, cy + 2, 1, 3, cc);
            // перезарядка — колечко вокруг прицела (заполняется по часовой)
            float gunMax = g.mode == MysteryGame.M_SURVIVOR ? 1.15F : g.mode == MysteryGame.M_RACE ? MysteryGame.GUN_CD * 1.2F : MysteryGame.GUN_CD;
            float cd = role == MysteryGame.KILLER ? (g.truce() ? 1 : my.atkCd / Math.max(0.05F, my.atkMax)) : my.armed() ? my.gunCd / gunMax
                    : hotMe ? my.atkCd / Math.max(0.05F, my.atkMax) : 0;
            cd = Math.max(0, Math.min(1, cd));
            if (cd > 0) {
                int dots = 16;
                for (int k = 0; k < dots; k++) {
                    double a = -Math.PI / 2 + k * Math.PI * 2 / dots;
                    int px = cx + (int) Math.round(Math.cos(a) * 9);
                    int py = cy + (int) Math.round(Math.sin(a) * 9);
                    boolean done = k < Math.round(dots * (1 - cd));
                    c.fill(px - 1, py - 1, 2, 2, done ? 0xEEFFFFFF : 0x55FFFFFF);
                }
            }
        }
        // ---- верх: роль, время, комната
        String rn = my.spirit || !my.alive ? Tr.t("Дух") : role == MysteryGame.UNKNOWN ? "..." : roleName(role);
        int rc = my.spirit || !my.alive ? C_SPIRIT : roleColor(role);
        int rw = Math.min(W / 3, c.tw(rn) + 10);
        w.pill(4, 4, rw, 13);
        c.text(c.ell(rn, rw - 8), 8, 7, rc);
        int left = (int) Math.ceil(g.timeLeft());
        String clock = left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60;
        if (g.mode == MysteryGame.M_HOT) {
            // вместо часов — у кого подушка и сколько ей до взрыва
            boolean has = g.hot >= 0 && g.hot < MysteryGame.MAX && g.players[g.hot].here;
            clock = has ? (hotMe ? Tr.t("Подушка у тебя!") : Tr.t("Подушка: ") + nameOf(g.hot)) : Tr.t("Новая подушка...");
            clock = c.ell(clock, Math.max(60, W / 3));
            int tw = c.tw(clock) + 12;
            w.pill(cx - tw / 2, 4, tw, 13);
            float k = has ? Math.max(0, Math.min(1, g.hotT / g.hotMax)) : 0;
            boolean blink = k < 0.3F && ((int) (t * 6) & 1) == 0;
            c.text(clock, cx - c.tw(clock) / 2, 7, hotMe || blink ? C_HOT : KWid.WHITE);
            if (has) {
                w.bar(cx - tw / 2, 18, tw, 2, k, k < 0.3F ? KWid.RED : C_HOT);
            }
        } else {
            int tw = c.tw(clock) + 12;
            w.pill(cx - tw / 2, 4, tw, 13);
            c.text(clock, cx - c.tw(clock) / 2, 7, g.hunt ? KWid.RED : KWid.WHITE);
        }
        int room = g.map.roomAt(my.spirit ? my.b.lvl : my.b.lvl, my.b.x, my.b.z);
        if (room >= 0 && (my.alive || my.spirit) && !blind()) {
            String rname = c.ell(Tr.t(g.map.roomName(room)), Math.min(150, W / 3));
            c.shade(rname, cx - c.tw(rname) / 2, g.mode == MysteryGame.M_HOT ? 22 : 20, 0xFFE8E0F8);
        }
        int alive = 0;
        int hiders = 0;
        for (MysteryGame.Player q : g.players) {
            alive += q.here && q.alive ? 1 : 0;
            hiders += q.here && q.alive && q.role != MysteryGame.KILLER ? 1 : 0;
        }
        String al = g.mode == MysteryGame.M_HIDE ? Tr.t("Прячутся: ") + hiders : Tr.t("Котиков: ") + alive;
        int aw = Math.min(W / 3, c.tw(al) + 10);
        w.pill(W - aw - 4, 4, aw, 13);
        c.text(c.ell(al, aw - 8), W - aw, 7, KWid.WHITE);
        if (showList) {
            playerList(c);   // список поверх всего: остальной интерфейс не рисуем, чтобы ничего не налезало
            return;
        }
        // ---- лента событий (справа, под счётчиком; не ниже баннера охоты)
        occ.clear();
        int fy = 34;
        int feedLimit = Math.round(H * 0.42F) - 32;   // лента не залезает на баннеры охоты, «Ищу!» и конца
        for (int k = g.feed.size() - 1; k >= 0 && fy + 11 <= feedLimit && g.phase != MysteryGame.END; k--) {
            MysteryGame.Feed f = g.feed.get(k);
            String s = feedText(f);
            if (s.isEmpty()) {
                continue;
            }
            int fw = Math.min(W / 2 - 10, c.tw(s) + 8);
            int a = f.t > 6 ? Math.max(0, (int) ((7 - f.t) * 255)) : 255;
            if (a < 20) {
                continue;
            }
            c.fill(W - fw - 4, fy, fw, 11, (Math.min(0xB4, a * 0xB4 / 255) << 24) | 0x302A40);
            c.text(c.ell(s, fw - 6), W - fw, fy + 2, feedColor(f));
            occ.add(new int[]{W - fw - 4, fy, fw, 11});
            fy += 12;
        }
        // занятые места: верхняя полоса, низ, баннеры
        occ.add(new int[]{0, 0, W, 31});
        occ.add(new int[]{0, H - 64, W, 64});
        if (huntBanner > 0 || goBanner > 0 || g.phase == MysteryGame.END) {
            occ.add(new int[]{0, Math.round(H * 0.42F) - 30, W, 44});
        }
        if (g.phase == MysteryGame.ROLES) {
            occ.add(new int[]{0, Math.max(30, H / 2 - 90), W, 92});
        }
        chatBox(c, false);
        // ---- подписи над котиками (ближние первыми, без наложений)
        view.tags.sort((x1, x2) -> Float.compare(x1.dist, x2.dist));
        for (MysteryView.Tag tg : view.tags) {
            if (blind()) {
                break;   // ищущий с закрытыми глазами никого не видит
            }
            MysteryGame.Player q = g.players[tg.who];
            int sx = Math.round(tg.x * W);
            int sy = Math.round(tg.y * H);
            String name = c.ell(nameOf(tg.who), 90);
            if (tg.shownAs >= 0 && tg.shownAs < MysteryGame.MAX) {
                boolean knows = seeRoles || my.role == MysteryGame.KILLER && q.role == MysteryGame.KILLER;
                name = knows ? c.ell(nameOf(tg.who) + " → " + nameOf(tg.shownAs), 120) : c.ell(nameOf(tg.shownAs), 90);
            }
            int col = KWid.WHITE;
            int qr = q.role;
            if (tg.shownAs >= 0 && !seeRoles && !(my.role == MysteryGame.KILLER && qr == MysteryGame.KILLER)) {
                qr = MysteryGame.UNKNOWN;
            }
            if (my.role == MysteryGame.KILLER && qr == MysteryGame.KILLER && !seeRoles) {
                col = C_KILLER;   // напарник по злодейству
            }
            if (seeRoles && qr != MysteryGame.UNKNOWN || q.gun && q.alive) {
                col = q.gun && !seeRoles ? C_DETECTIVE : roleColor(qr);
            }
            if (q.spirit) {
                col = C_SPIRIT;
            }
            if (g.mode == MysteryGame.M_HOT && g.hot == tg.who && q.alive) {
                col = C_HOT;   // у кого горячая подушка — видно издалека
            }
            if (tg.dist > 12) {
                name = c.ell(name, 60);   // далеко — имя покороче
            }
            int nw = c.tw(name);
            // ник: цветная метка (как шарфик и цвет в чате) + имя
            int shown = tg.shownAs >= 0 && tg.shownAs < MysteryGame.MAX ? tg.shownAs : tg.who;
            int hearts = g.mode == MysteryGame.M_FIGHT && q.alive && !q.spirit ? Math.min(MysteryGame.FIGHT_LIVES, q.lives) : 0;
            int[] nr = {sx - nw / 2 - 7, sy - 10, nw + 10 + (hearts > 0 ? hearts * 4 + 2 : 0), 10};
            nr[0] = Math.max(1, Math.min(W - nr[2] - 1, nr[0]));
            if (free(nr)) {
                occ.add(nr);
                w.pill(nr[0], nr[1], nr[2], nr[3]);
                c.fill(nr[0] + 2, nr[1] + 2, 5, 6, COLORS[shown % COLORS.length]);
                c.text(name, nr[0] + 8, sy - 9, col);
                for (int h = 0; h < hearts; h++) {
                    int hx = nr[0] + 8 + nw + 2 + h * 4;
                    c.fill(hx, sy - 7, 3, 3, q.invulT > 0 && ((int) (t * 8) & 1) == 0 ? 0xFFFFFFFF : 0xFFFF5A6A);
                }
            }
            if (tg.bubble != null) {
                String b = tg.bubble;
                if (!tg.chat && q.emote == 3 && q.pointAt >= 0 && q.pointAt < MysteryGame.MAX && g.players[q.pointAt].here) {
                    b = b + " " + c.ell(nameOf(q.pointAt), 70);
                }
                int maxW = Math.min(tg.chat ? 170 : 150, W - 8);
                java.util.List<String> lines = tg.chat ? c.wrap(b, maxW - 8) : java.util.List.of(c.ell(b, maxW - 8));
                if (lines.size() > 2) {
                    lines = java.util.List.of(lines.get(0), c.ell(lines.get(1) + " " + lines.get(2), maxW - 8));
                }
                int bw = 8;
                for (String ln : lines) {
                    bw = Math.max(bw, c.tw(ln) + 8);
                }
                int bh = 4 + lines.size() * 10;
                int bx = Math.max(2, Math.min(W - bw - 2, sx - bw / 2));
                int by = Math.max(2, sy - 14 - bh);
                int[] rr = {bx, by, bw, bh};
                if (free(rr)) {
                    occ.add(rr);
                    w.sticker(bx, by, bw, bh, q.emote == 3 && !tg.chat ? 0xFFFFD6DC : tg.chat ? 0xFFFFFFFF : KWid.PAPER);
                    for (int li = 0; li < lines.size(); li++) {
                        c.text(lines.get(li), bx + 4, by + 3 + li * 10, KWid.INK);
                    }
                }
            }
        }
        // ---- низ слева: монетки
        int by = H - 18;
        if (my.alive && g.party()) {
            String info = "";
            int ic = KWid.WHITE;
            if (g.mode == MysteryGame.M_FIGHT) {
                info = Tr.t("Сердечки:");
                ic = 0xFFFF8A9A;
            } else if (g.mode == MysteryGame.M_HIDE && role == MysteryGame.KILLER) {
                info = Tr.t("Нашёл: ") + my.kills;
                ic = C_KILLER;
            } else if (g.mode == MysteryGame.M_HIDE && !g.counting()) {
                info = Tr.t("Перекличка через ") + (int) Math.ceil(Math.max(0, g.meowIn));
                ic = C_INNOCENT;
            } else if (g.mode == MysteryGame.M_HOT) {
                info = Tr.t("Передач: ") + my.stars;
            }
            if (!info.isEmpty()) {
                int hearts = g.mode == MysteryGame.M_FIGHT ? MysteryGame.FIGHT_LIVES : 0;
                int iw = Math.min(W / 3, c.tw(info) + 10 + hearts * 7);
                w.pill(4, by, iw, 14);
                c.text(c.ell(info, iw - 8 - hearts * 7), 8, by + 3, ic);
                for (int h = 0; h < hearts; h++) {
                    int hx = 8 + c.tw(info) + 3 + h * 7;
                    if (hx + 5 <= 4 + iw) {
                        w.icon(I_HEART, hx, by + 4, h < my.lives ? 0xFFFF5A6A : 0x55FFFFFF);
                    }
                }
            }
        } else if (my.alive) {
            String coins;
            float prog;
            if (role == MysteryGame.KILLER) {
                coins = Tr.t("Монетки: ") + my.coinsTotal;
                prog = 0;
            } else if (my.armed()) {
                coins = Tr.t("Монетки: ") + my.coins;
                prog = 0;
            } else {
                coins = Tr.t("Монетки: ") + my.coins + "/" + MysteryGame.COINS_FOR_GUN;
                prog = my.coins / (float) MysteryGame.COINS_FOR_GUN;
            }
            int cw = Math.min(W / 3, c.tw(coins) + 22);
            w.pill(4, by, cw, 14);
            w.icon(KWid.I_COIN, 7, by + 3, 0xFFF2C94C);
            c.text(c.ell(coins, cw - 20), 17, by + 3, KWid.WHITE);
            if (prog > 0) {
                w.bar(4, by + 15, cw, 2, prog, 0xFFF2C94C);
            }
            if (my.coins != lastCoins) {
                if (my.coins > lastCoins) {
                    audio.sfx("coin", 1.0F + Math.min(0.5F, my.coins * 0.04F), 0.6F);
                }
                lastCoins = my.coins;
            }
        }
        // ---- низ справа: что в лапах
        String held = "";
        if (my.alive && g.mode == MysteryGame.M_HOT) {
            held = hotMe ? Tr.t("ЛКМ или касание — передать подушку") : Tr.t("Не дай себя догнать!");
            if (my.held == MysteryGame.I_BANANA) {
                held = Tr.t("Q: бросить банан") + " · " + held;
            }
        } else if (my.alive && g.mode == MysteryGame.M_HIDE && role != MysteryGame.KILLER) {
            held = my.prop > 0 ? Tr.t("E — снова стать котиком") : my.inBox ? Tr.t("Ты в коробке") : Tr.t("E — превратиться в предмет");
        } else if (my.alive) {
            if (role == MysteryGame.KILLER) {
                String a = g.truce() ? (g.mode == MysteryGame.M_HIDE ? Tr.t("Считаешь... ") : Tr.t("Подушка через ")) + fmt(g.truceEnd() - g.time)
                        : my.pillow ? (my.atkCd > 0 ? Tr.t("Перезарядка ") + fmt(my.atkCd) : Tr.t("ЛКМ: удар подушкой"))
                        : Tr.t("Подушка улетела, скоро вернётся");
                String b = my.held == MysteryGame.I_BANANA ? Tr.t("Q: банан") : my.held == MysteryGame.I_FISH ? Tr.t("Q: рыбка")
                        : my.pillow && !g.truce() ? (my.throwCd > 0 ? "Q: " + fmt(my.throwCd) : Tr.t("Q: бросок")) : "";
                held = b.isEmpty() ? a : a + " · " + b;
            } else if (my.gun && my.ammo >= 0) {
                held = Tr.t("Вода: ") + my.ammo + " · " + Tr.t("Жизни: ") + my.lives + (my.ammo == 0 ? " · " + Tr.t("собери монетки!") : "");
            } else if (my.gun) {
                held = my.gunCd > 0 ? Tr.t("Водомёт: ") + fmt(my.gunCd) : Tr.t("ЛКМ: облить водой");
            } else if (my.oneShot) {
                held = Tr.t("ЛКМ: водомёт (1 выстрел)");
            } else {
                held = Tr.t("Собирай монетки");
            }
            if (my.held == MysteryGame.I_BANANA && role != MysteryGame.KILLER) {
                held = Tr.t("Q: бросить банан") + " · " + held;
            }
            if (my.held == MysteryGame.I_FISH && role != MysteryGame.KILLER) {
                held = Tr.t("Рыбка: Q — бросить, E — съесть");
            }
            if (my.inBox) {
                held = Tr.t("Ты в коробке");
            }
        }
        if (!held.isEmpty()) {
            int hw = Math.min(W / 2 - 8, c.tw(held) + 10);
            w.pill(W - hw - 4, by, hw, 14);
            c.text(c.ell(held, hw - 8), W - hw + 1, by + 3, KWid.WHITE);
        }
        // ---- подсказки по центру снизу
        String hint = "";
        int hc = KWid.WHITE;
        if (g.phase == MysteryGame.ROLES) {
            hint = "";
        } else if (my.spirit) {
            hint = Tr.t("Ты дух: пробел/Shift — вверх/вниз, E — дунуть перьями");
            hc = C_SPIRIT;
        } else if (!my.alive && my.cause == MysteryGame.C_BOOM) {
            hint = Tr.t("БАБАХ! Подушка взорвалась у тебя в лапах!");
            hc = C_HOT;
        } else if (!my.alive) {
            hint = my.cause == MysteryGame.C_OOPS ? Tr.t("Облил невинного — промок сам!")
                    : my.cause == MysteryGame.C_WATER ? Tr.t("Тебя облили водой!") : Tr.t("Бум! Тебя выбили подушкой!");
            hc = KWid.BUTTER;
        } else if (my.catnipT > 0) {
            hint = Tr.t("Кошачья мята! Танцуешь и не можешь остановиться");
            hc = 0xFFB8F0A8;
        } else if (hotMe && g.phase == MysteryGame.PLAY) {
            hint = Tr.t("У ТЕБЯ ГОРЯЧАЯ ПОДУШКА! Догони кого-нибудь!");
            hc = KWid.WHITE;
        } else if (g.mode == MysteryGame.M_HIDE && role != MysteryGame.KILLER && g.counting() && g.phase == MysteryGame.PLAY) {
            hint = Tr.t("Прячься! Ищущий откроет глаза через ") + (int) Math.ceil(MysteryGame.HIDE_TIME - g.time);
            hc = C_INNOCENT;
        } else if (my.prop > 0) {
            hint = my.hidden ? Tr.t("Замри — и тебя не отличить от мебели!") : Tr.t("Предмет шевелится — это подозрительно!");
            hc = 0xFFE0C890;
        } else if (my.inBox) {
            hint = Tr.t("Ты коробка. Ползи тихо! E — вылезти, ЛКМ — выскочить");
            hc = 0xFFE0C890;
        } else if (my.disguise >= 0 && my.disguise < MysteryGame.MAX) {
            hint = Tr.t("Ты в облике: ") + nameOf(my.disguise) + Tr.t(". Удар сбросит маскировку");
            hc = C_KILLER;
        } else if (role == MysteryGame.KILLER && g.phase == MysteryGame.PLAY && !g.party() && g.bodyNear(my) >= 0) {
            hint = Tr.t("E — надеть шапку ") + nameOf(g.bodyNear(my)) + Tr.t(" и притвориться");
            hc = C_KILLER;
        } else if (g.secretNear(my) >= 0) {
            hint = Tr.t("E — тайный ход");
            hc = 0xFFCDBDF2;
        } else if (g.boxNear(my) != null) {
            hint = Tr.t("E — залезть в коробку");
            hc = 0xFFE0C890;
        } else if (my.hidden) {
            hint = Tr.t("Ты спрятался. Не двигайся!");
            hc = C_INNOCENT;
        } else if (g.onHideSpot(my)) {
            hint = Tr.t("Замри или крадись (Shift) — спрячешься");
        } else if (my.slipT > 0) {
            hint = Tr.t("Скользко!");
            hc = 0xFF9CD8FF;
        } else if (g.gunDropped && role != MysteryGame.KILLER && !my.gun) {
            hint = Tr.t("Водомёт детектива выпал! Найди и подбери");
            hc = C_DETECTIVE;
        }
        if (!hint.isEmpty() && !chatOpen) {
            w.centeredS(hint, cx, H - 34, W - 16, hc);
        }
        if (toastT > 0) {
            toastT -= dt;
            if (!chatOpen) {
                w.centeredS(toast, cx, H - 46, W - 16, toastCol);
            }
        }
        if (goBanner > 0 && g.phase == MysteryGame.PLAY) {
            goBanner -= dt;
            int hy = Math.round(H * 0.42F) - 28;
            w.logo(Tr.t("ИЩУ!"), hy, 2.5F, KWid.BUTTER);
            w.centeredS(Tr.t("Кто не спрятался — я не виноват!"), cx, hy + 26, W - 16, KWid.WHITE);
        }
        if (huntBanner > 0 && g.phase == MysteryGame.PLAY) {
            huntBanner -= dt;
            int hy = Math.round(H * 0.42F) - 28;
            w.logo(Tr.t("ОХОТА!"), hy, 2.5F, KWid.RED);
            w.centeredS(role == MysteryGame.KILLER ? Tr.t("Ты стал быстрее. Успей!") : Tr.t("Злодей ускорился. Продержись минуту!"),
                    cx, hy + 26, W - 16, KWid.WHITE);
        }
        // ---- карточка роли в начале
        if (g.phase == MysteryGame.ROLES && role != MysteryGame.UNKNOWN) {
            roleCard(c, role, g.phaseT);
        } else if (g.phase == MysteryGame.ROLES) {
            w.centeredS(Tr.t("Раздаём роли..."), cx, H / 3, W - 16, KWid.WHITE);
        }
        if (g.phase == MysteryGame.END) {
            String s = winTitle(g);
            w.logo(s, Math.round(H * 0.42F) - 28, 2.5F, g.won(me) ? KWid.BUTTER : KWid.WHITE);
        }
        // реакция на свою смерть/подбор
        if (wasAlive && !my.alive) {
            say(Tr.t("Ты выбыл. Скоро станешь духом"), KWid.BUTTER);
        }
        wasAlive = my.alive;
        if (lastRole != role && role != MysteryGame.UNKNOWN) {
            lastRole = role;
        }
        if (W >= 300 && my.alive && g.phase == MysteryGame.PLAY && g.time < 25 && !chatOpen) {
            w.centeredS(Tr.t("T: чат · Tab: кто есть кто · 1–4: эмоции · Shift: красться"), cx, H - 58, W - 16, 0xCCFFFFFF);
        }
        if (chatOpen) {
            chatInput(c);
        }

    }

    private final java.util.List<int[]> occ = new java.util.ArrayList<>();
    private int endTop = 40;
    private int helpPage;
    private boolean showList;

    /** Окно чата слева над нижней полосой: свежие сообщения (с открытым полем ввода — больше и с фоном). */
    private void chatBox(FCanvas c, boolean endScreen) {
        MysteryGame g = game;
        int W = c.w();
        int H = c.h();
        if (endScreen) {
            occ.clear();
            if (!chatOpen) {
                return;
            }
        }
        int cw = Math.min(260, W / 2 - 10);
        if (cw < 80) {
            return;
        }
        int bottom = endScreen ? H - 40 : H - 66;
        int top = endScreen ? endTop : 34;
        java.util.List<String[]> lines = new java.util.ArrayList<>();
        java.util.List<Integer> cols = new java.util.ArrayList<>();
        int shown = 0;
        for (int k = g.chat.size() - 1; k >= 0 && shown < (chatOpen ? 10 : 5); k--) {
            MysteryGame.Chat ch = g.chat.get(k);
            if (!g.canRead(me, ch) || !chatOpen && ch.t > 14) {
                continue;
            }
            shown++;
            String who = ch.from >= 0 && ch.from < MysteryGame.MAX && g.players[ch.from].here ? nameOf(ch.from) : "?";
            if (ch.from >= 0 && ch.from < MysteryGame.MAX && g.players[ch.from].disguise >= 0 && ch.from != me && !ch.ghost) {
                who = nameOf(g.players[ch.from].disguise);   // переодетый пишет под чужим именем
            }
            String head = (ch.ghost ? Tr.t("[дух] ") : "") + c.ell(who, cw / 2) + ": ";
            java.util.List<String> wrapped = c.wrap(head + ch.text, cw - 8);
            for (int li = wrapped.size() - 1; li >= 0; li--) {
                lines.add(new String[]{wrapped.get(li), li == 0 ? head : ""});
                cols.add(ch.ghost ? C_SPIRIT : ch.from >= 0 && ch.from < COLORS.length ? COLORS[ch.from] : KWid.WHITE);
            }
        }
        int y = bottom;
        for (int k = 0; k < lines.size(); k++) {
            int ly = y - 10;
            if (ly < top) {
                break;
            }
            int[] rr = {4, ly, cw, 10};
            if (!free(rr)) {
                break;
            }
            occ.add(rr);
            String[] ln = lines.get(k);
            c.fill(4, ly, cw, 10, chatOpen ? 0xB0201A30 : 0x70201A30);
            String text = ln[0];
            if (!ln[1].isEmpty() && text.startsWith(ln[1])) {
                c.text(ln[1], 7, ly + 1, cols.get(k) | 0xFF000000);
                c.text(c.ell(text.substring(ln[1].length()), cw - 8 - c.tw(ln[1])), 7 + c.tw(ln[1]), ly + 1, KWid.WHITE);
            } else {
                c.text(c.ell(text, cw - 6), 7, ly + 1, KWid.WHITE);
            }
            y = ly;
        }
        if (endScreen && chatOpen) {
            chatInput(c);
        }
    }

    /** Tab: кто в особняке — цвет шарфика, ник, жив или выбит (роли видны только духам). */
    private void playerList(FCanvas c) {
        MysteryGame g = game;
        int W = c.w();
        int H = c.h();
        MysteryGame.Player my = g.players[me];
        boolean seeRoles = my.spirit || !my.alive || g.phase == MysteryGame.END || g.party();
        int n = g.count();
        int rowH = 11;
        int pw = Math.min(220, W - 16);
        int ph = 16 + n * rowH + 4;
        int x = (W - pw) / 2;
        int y = Math.max(32, (H - ph) / 2);
        if (y + ph > H - 4) {
            rowH = Math.max(9, (H - 4 - y - 20) / Math.max(1, n));
            ph = 16 + n * rowH + 4;
        }
        c.fill(0, 31, W, H - 31, 0x70100C1C);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        w.centered(Tr.t(g.map.id == 1 ? "Котики на острове (Tab)" : "Котики в особняке (Tab)"), W / 2, y + 4, pw - 10, KWid.MUTED);
        int yy = y + 16;
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player q = g.players[i];
            if (!q.here) {
                continue;
            }
            if (i == me) {
                c.fill(x + 3, yy - 1, pw - 6, rowH, 0x40B08AE8);
            }
            c.fill(x + 8, yy + (rowH - 7) / 2, 7, 7, COLORS[i % COLORS.length]);
            String st = q.spirit || !q.alive ? Tr.t("выбит") : g.mode == MysteryGame.M_FIGHT ? Tr.t("сердечек: ") + q.lives
                    : g.mode == MysteryGame.M_HOT && g.hot == i ? Tr.t("с подушкой!") : Tr.t("в игре");
            if (seeRoles && q.role != MysteryGame.UNKNOWN && g.mode != MysteryGame.M_HOT) {
                st = roleName(q.role) + " · " + st;
            }
            int sw = Math.min(pw / 2 - 10, c.tw(st));
            c.text(c.ell(nameOf(i) + (i == me ? Tr.t(" (ты)") : ""), pw - sw - 34), x + 19, yy + (rowH - 9) / 2 + 1, q.alive ? KWid.INK : KWid.MUTED);
            c.text(c.ell(st, sw), x + pw - sw - 7, yy + (rowH - 9) / 2 + 1, seeRoles ? KWid.mul(roleColor(q.role), 0.65F) : KWid.MUTED);
            yy += rowH;
        }
    }

    /** Поле ввода: хвост длинного текста, мигающий курсор, счётчик. */
    private void chatInput(FCanvas c) {
        int W = c.w();
        int H = c.h();
        int iw = Math.min(320, W - 8);
        int iy = screen == END ? H - 38 : H - 62;
        MysteryGame.Player my = game.players[me];
        boolean ghost = !my.alive && game.phase == MysteryGame.PLAY;
        c.fill(4, iy, iw, 13, 0xE0181428);
        c.fill(4, iy + 12, iw, 1, ghost ? C_SPIRIT : 0xFFF08AB4);
        String count = chatBuf.length() + "/" + MysteryGame.CHAT_MAX;
        int cwid = c.tw(count) + 6;
        String pre = ghost ? Tr.t("Духам: ") : "> ";
        String s = chatBuf + (((int) (t * 2.5F) & 1) == 0 ? "_" : " ");
        int room = iw - 10 - c.tw(pre) - cwid;
        while (s.length() > 1 && c.tw(s) > room) {
            s = s.substring(1);
        }
        c.text(pre, 7, iy + 3, ghost ? C_SPIRIT : 0xFFF7D774);
        c.text(s, 7 + c.tw(pre), iy + 3, KWid.WHITE);
        c.text(count, 4 + iw - cwid + 2, iy + 3, chatBuf.length() >= MysteryGame.CHAT_MAX ? KWid.RED : 0xFF9A90B0);
        if (chatBuf.length() == 0) {
            String help = c.ell(Tr.t("Enter — отправить, Esc — закрыть"), room - 10);
            c.text(help, 7 + c.tw(pre) + 8, iy + 3, 0xFF7A7090);
        }
    }

    /** Прямоугольник не задевает уже занятые места. */
    private boolean free(int[] r) {
        for (int[] o : occ) {
            if (r[0] < o[0] + o[2] && o[0] < r[0] + r[2] && r[1] < o[1] + o[3] && o[1] < r[1] + r[3]) {
                return false;
            }
        }
        return true;
    }

    private static String fmt(float s) {
        return String.format(java.util.Locale.ROOT, "%.1f", s) + Tr.t(" с");
    }

    private void roleCard(FCanvas c, int role, float left) {
        int W = c.w();
        int H = c.h();
        int pw = Math.min(260, W - 16);
        int ph = 70;
        int x = (W - pw) / 2;
        int y = Math.max(44, H / 2 - ph - 10);
        int col = roleColor(role);
        MysteryGame g = game;
        // режим ночи — плашкой над карточкой
        String mn = Tr.t(MysteryGame.MODE_NAMES[Math.max(0, Math.min(MysteryGame.MODES - 1, g.mode))]);
        String md = MODE_DESC[Math.max(0, Math.min(MysteryGame.MODES - 1, g.mode))];
        String ml = c.ell(mn + " · " + md, pw - 10);
        int mw = c.tw(ml) + 10;
        w.pill(W / 2 - mw / 2, y - 14, mw, 12);
        c.text(ml, W / 2 - mw / 2 + 5, y - 12, 0xFFF7D774);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        c.fill(x + 3, y + 3, pw - 6, 4, col);
        String title = Tr.t("Ты — ") + roleName(role).toUpperCase(java.util.Locale.ROOT);
        w.centered(title, W / 2, y + 11, pw - 12, KWid.mul(col, 0.6F));
        String desc = g.mode == MysteryGame.M_FIGHT ? Tr.t("Все против всех! 4 сердечка, рыбка лечит. Последний на ногах — чемпион.")
                : g.mode == MysteryGame.M_HIDE && role == MysteryGame.KILLER ? Tr.t("Считай до 20, потом найди всех. Найденные ищут вместе с тобой!")
                : g.mode == MysteryGame.M_HIDE ? Tr.t("Спрячься за 20 секунд! Шторы, кусты, коробка или E — стать вазой.")
                : g.mode == MysteryGame.M_HOT ? Tr.t("Подушка вот-вот взорвётся! Передай её касанием или ЛКМ.")
                : switch (role) {
            case MysteryGame.KILLER -> g.mode == MysteryGame.M_SURVIVOR ? Tr.t("Вы все злодеи! Догоните героя с водомётом.")
                    : Tr.t("Выбей всех подушкой и не попадись под струю водомёта.");
            case MysteryGame.DETECTIVE -> g.mode == MysteryGame.M_SURVIVOR ? Tr.t("Ты один против всех. Облей каждого и продержись!")
                    : Tr.t("Найди злодея и облей водой. Ошибёшься — выбываешь сам.");
            default -> Tr.t("Собирай монетки, держись вместе и выживи до утра.");
        };
        if (role == MysteryGame.KILLER && g.mode == MysteryGame.M_DOUBLE) {
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (i != me && g.players[i].here && g.players[i].role == MysteryGame.KILLER) {
                    desc = Tr.t("Твой напарник: ") + nameOf(i) + Tr.t(". Выбейте всех вдвоём!");
                }
            }
        }
        w.para(desc, x + 10, y + 25, pw - 20, 2, KWid.INK, false);
        w.centered((g.party() ? Tr.t("Начинаем через ") : Tr.t("Свет включат через ")) + (int) Math.ceil(left), W / 2, y + ph - 14, pw - 12, KWid.MUTED);
    }

    /** Крупная надпись в конце раунда. */
    private String winTitle(MysteryGame g) {
        if (g.winner == MysteryGame.W_SOLO) {
            return g.champ >= 0 && g.champ < MysteryGame.MAX ? (g.champ == me ? Tr.t("Ты чемпион!") : Tr.t("Чемпион: ") + nameOf(g.champ))
                    : Tr.t("Время вышло!");
        }
        if (g.mode == MysteryGame.M_HIDE) {
            return g.winner == MysteryGame.W_KILLER ? Tr.t("Всех нашли!") : Tr.t("Прячущиеся победили!");
        }
        return g.winner == MysteryGame.W_KILLER ? Tr.t("Злодей победил!") : Tr.t("Невинные победили!");
    }

    private String feedText(MysteryGame.Feed f) {
        MysteryGame g = game;
        String a = f.a >= 0 && f.a < MysteryGame.MAX && g.players[f.a].here ? nameOf(f.a) : "";
        String b = f.b >= 0 && f.b < MysteryGame.MAX && g.players[f.b].here ? nameOf(f.b) : "";
        return switch (f.type) {
            case MysteryGame.F_KNOCK -> a + Tr.t(" выбит подушкой!");
            case MysteryGame.F_SOAKED -> Tr.t("Злодей ") + a + Tr.t(" промок! Облил: ") + b;
            case MysteryGame.F_OOPS -> a + Tr.t(" облил невинного и промок сам");
            case MysteryGame.F_GUN_DROP -> Tr.t("Водомёт детектива выпал!");
            case MysteryGame.F_GUN_PICK -> a + Tr.t(" подобрал водомёт");
            case MysteryGame.F_COIN_GUN -> a + Tr.t(" собрал монетки на водомёт");
            case MysteryGame.F_HUNT -> Tr.t("Последняя минута: охота!");
            case MysteryGame.F_BLACKOUT -> Tr.t("Молния! Свет погас");
            case MysteryGame.F_LEFT -> a + Tr.t(" ушёл, его заменил бот");
            case MysteryGame.F_SPRINKLER -> Tr.t("В оранжерее включился полив");
            case MysteryGame.F_TIDE -> Tr.t("Прилив! Пляж заливает водой");
            case MysteryGame.F_PEEL -> a + Tr.t(" поскользнулся на банане!");
            case MysteryGame.F_DISGUISE -> game.players[me].alive && g.phase == MysteryGame.PLAY ? "" : a + Tr.t(" переоделся в ") + b;
            case MysteryGame.F_FOUND -> b.isEmpty() ? a + Tr.t(" найден!") : b + Tr.t(" нашёл ") + a + "!";
            case MysteryGame.F_BOOM -> Tr.t("БАБАХ! ") + a + Tr.t(" взорвался перьями");
            case MysteryGame.F_HOT -> Tr.t("Горячая подушка у ") + a + "!";
            case MysteryGame.F_TAUNT -> Tr.t("Перекличка: все спрятавшиеся мяукают!");
            default -> "";
        };
    }

    private static int feedColor(MysteryGame.Feed f) {
        return switch (f.type) {
            case MysteryGame.F_KNOCK, MysteryGame.F_HUNT -> KWid.RED;
            case MysteryGame.F_BOOM, MysteryGame.F_HOT -> C_HOT;
            case MysteryGame.F_FOUND -> C_KILLER;
            case MysteryGame.F_TAUNT -> C_INNOCENT;
            case MysteryGame.F_SOAKED, MysteryGame.F_GUN_PICK, MysteryGame.F_COIN_GUN -> C_DETECTIVE;
            case MysteryGame.F_GUN_DROP -> KWid.BUTTER;
            default -> KWid.WHITE;
        };
    }

    private void pause(FCanvas c) {
        int W = c.w();
        int H = c.h();
        c.fill(0, 0, W, H, 0x99181428);
        int pw = Math.min(200, W - 20);
        int x = (W - pw) / 2;
        int ph = 104;
        int y = Math.max(4, H / 2 - ph / 2);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        w.centered(online ? Tr.t("Матч в сети идёт дальше") : Tr.t("Пауза"), W / 2, y + 8, pw - 10, KWid.INK);
        if (w.btn(Tr.t("Продолжить"), x + 10, y + 22, pw - 20, 18, true, KWid.LAV)) {
            screen = PLAY;
        }
        String[] sens = {"30%", "50%", "75%", "100%", "130%", "170%", "220%"};
        float[] sv = {0.3F, 0.5F, 0.75F, 1.0F, 1.3F, 1.7F, 2.2F};
        int si = 3;
        for (int i = 0; i < sv.length; i++) {
            if (Math.abs(sv[i] - p.sens) < Math.abs(sv[si] - p.sens)) {
                si = i;
            }
        }
        int ns = row(c, x, y + 46, pw, Tr.t("Мышь"), sens, si);
        if (ns != si) {
            p.sens = sv[ns];
            p.save();
        }
        if (w.btn(Tr.t("В меню"), x + 10, y + ph - 26, pw - 20, 18, true, KWid.PINK)) {
            if (online) {
                net.leave();
            }
            toMenu();
        }
    }

    private void end(FCanvas c) {
        int W = c.w();
        int H = c.h();
        MysteryGame g = game;
        if (g == null) {
            screen = MENU;
            return;
        }
        c.fill(0, 0, W, H, 0x88181428);
        boolean killerWon = g.winner == MysteryGame.W_KILLER;
        String title = g.won(me) ? (g.winner == MysteryGame.W_SOLO && g.champ == me ? Tr.t("Чемпион!") : Tr.t("Победа!")) : Tr.t("Проигрыш");
        w.logo(title, 6, 2.6F, g.won(me) ? KWid.BUTTER : KWid.WHITE);
        int ty = 10 + Math.round(9 * KWid.logoK(c, title, 2.6F));
        String why = switch (g.winReason) {
            case MysteryGame.R_SOAKED -> Tr.t("Злодей промок до усов!");
            case MysteryGame.R_TIME -> Tr.t("Утро! Невинные продержались");
            case MysteryGame.R_ALL_OUT -> Tr.t("Злодей выбил всех подушкой");
            default -> Tr.t("Злодей сбежал из особняка");
        };
        String line0 = (killerWon ? Tr.t("Злодей победил. ") : Tr.t("Невинные победили. ")) + why;
        if (g.winner == MysteryGame.W_SOLO) {
            String who = g.champ >= 0 && g.champ < MysteryGame.MAX ? Tr.t("Чемпион: ") + nameOf(g.champ) + ". " : "";
            line0 = who + (g.winReason == MysteryGame.R_TIME
                    ? (g.mode == MysteryGame.M_FIGHT ? Tr.t("Время вышло — побеждает тот, у кого больше сердечек") : Tr.t("Время вышло — победили все уцелевшие"))
                    : g.mode == MysteryGame.M_FIGHT ? Tr.t("Последний котик на ногах!") : Tr.t("Он один пережил все взрывы!"));
        } else if (g.mode == MysteryGame.M_HIDE) {
            line0 = killerWon ? Tr.t("Ищущие нашли всех до одного!") : Tr.t("Время вышло, а кто-то так и не нашёлся!");
        }
        w.centeredS(line0, W / 2, ty, W - 12, KWid.WHITE);
        // кто был злодеем и кто герой
        StringBuilder ks = new StringBuilder();
        int kn = 0;
        for (int i = 0; i < MysteryGame.MAX && !g.party(); i++) {
            if (g.players[i].here && g.players[i].role == MysteryGame.KILLER) {
                ks.append(kn++ > 0 ? ", " : "").append(nameOf(i));
            }
        }
        if (kn > 0) {
            ty += 11;
            int hero = g.hero();
            String line = (kn > 1 ? Tr.t("Злодеи: ") : Tr.t("Злодеем был: ")) + ks + (hero >= 0 ? " · " + Tr.t("Герой: ") + nameOf(hero) : "");
            w.centeredS(line, W / 2, ty, W - 12, C_KILLER);
        }
        endTop = ty + 12;
        if (chatOpen) {
            return;   // открыт чат: вместо таблицы — переписка (таблица вернётся после Esc/Enter)
        }
        int n = g.count();
        int rowH = H >= 300 ? 12 : 10;
        int pw = Math.min(330, W - 10);
        int x = (W - pw) / 2;
        int tableH = 14 + n * rowH + 4;
        int infoH = H >= 260 ? 30 : 0;
        int y = ty + 12;
        int bottom = H - 24;
        // награды ночи
        java.util.List<String> aw = new java.util.ArrayList<>();
        java.util.List<Integer> awc = new java.util.ArrayList<>();
        int[] medal = {0xFFFF8A8A, 0xFFF7D774, 0xFF9CC8F0, 0xFF9FE0B8};
        for (int k = 0; k < g.award.length; k++) {
            int who = g.award[k];
            if (who >= 0 && who < MysteryGame.MAX && g.players[who].here) {
                aw.add(Tr.t(MysteryGame.AWARDS[k]) + ": " + nameOf(who));
                awc.add(medal[k]);
            }
        }
        int cols2 = pw >= 300 ? 2 : 1;
        int awH = aw.isEmpty() ? 0 : ((aw.size() + cols2 - 1) / cols2) * 11 + 6;
        if (ty + 12 + tableH + awH + infoH + 2 > bottom) {
            infoH = 0;
        }
        if (ty + 12 + tableH + awH + 2 > bottom) {
            awH = 0;
        }
        y = Math.min(y, bottom - tableH - awH - infoH - 2);
        w.sticker(x, y, pw, tableH, KWid.PAPER);
        // заголовок таблицы
        int colRole = x + pw * 45 / 100;
        int colStat = x + pw * 72 / 100;
        c.text(c.ell(Tr.t("Котик"), colRole - x - 22), x + 18, y + 4, KWid.MUTED);
        c.text(c.ell(Tr.t("Роль"), colStat - colRole - 4), colRole, y + 4, KWid.MUTED);
        c.text(c.ell(Tr.t("Итог"), x + pw - colStat - 6), colStat, y + 4, KWid.MUTED);
        int yy = y + 14;
        for (int i = 0; i < MysteryGame.MAX; i++) {
            MysteryGame.Player q = g.players[i];
            if (!q.here) {
                continue;
            }
            if (i == me) {
                c.fill(x + 4, yy - 1, pw - 8, rowH, 0x40B08AE8);
            }
            c.fill(x + 8, yy + (rowH - 7) / 2, 6, 6, COLORS[i]);
            int nameCol = q.alive ? KWid.INK : KWid.MUTED;
            c.text(c.ell(nameOf(i), colRole - x - 24), x + 18, yy + (rowH - 9) / 2 + 1, nameCol);
            String rl = q.role == MysteryGame.UNKNOWN ? "?" : roleName(q.role);
            c.text(c.ell(rl, colStat - colRole - 4), colRole, yy + (rowH - 9) / 2 + 1, KWid.mul(roleColor(q.role), 0.65F));
            String st = g.mode == MysteryGame.M_HIDE ? (q.role == MysteryGame.KILLER ? Tr.t("нашёл ") + q.kills : Tr.t("не найден"))
                    : g.mode == MysteryGame.M_HOT ? (q.alive ? Tr.t("цел") : Tr.t("взорвался"))
                    : q.role == MysteryGame.KILLER ? Tr.t("выбил ") + q.kills : (q.alive ? Tr.t("цел") : Tr.t("выбит"))
                    + (q.tookGun ? " · " + Tr.t("водомёт") : "");
            st = st + " · ★" + q.stars;
            c.text(c.ell(st, x + pw - colStat - 6), colStat, yy + (rowH - 9) / 2 + 1, KWid.MUTED);
            yy += rowH;
        }
        if (awH > 0) {
            int ay = y + tableH + 1;
            w.pill(x, ay, pw, awH - 2);
            int colW = (pw - 8) / cols2;
            for (int k = 0; k < aw.size(); k++) {
                int ax = x + 4 + (k % cols2) * colW;
                int yy2 = ay + 3 + (k / cols2) * 11;
                w.icon(KWid.I_STAR, ax, yy2, awc.get(k));
                c.text(c.ell(aw.get(k), colW - 14), ax + 10, yy2 + 1, KWid.WHITE);
            }
        }
        int lvl = Meta.level(p.xp);
        int infoY = y + tableH + awH + 2;
        if (infoH > 0 && recorded) {
            w.pill(x, infoY, pw, 28);
            String xl = "+" + xpGain + Tr.t(" опыта") + (lvl > levelBefore ? Tr.t(" · новый уровень ") + lvl + "!" : "")
                    + (chestsGain > 0 ? " · " + Tr.t("сундучков +") + chestsGain : "");
            w.centered(xl, W / 2, infoY + 3, pw - 8, lvl > levelBefore ? KWid.BUTTER : KWid.WHITE);
            w.bar(x + 8, infoY + 14, pw - 16, 4, Meta.progress(p.xp), Meta.rankColor(lvl));
            if (!serverNote.isEmpty()) {
                w.centered(serverNote, W / 2, infoY + 19, pw - 8, KWid.WHITE);
            }
        }
        int by = H - 21;
        int nb = p.chests > 0 ? 3 : 2;
        int bw = (pw - 4 * (nb - 1)) / nb;
        int bx = x;
        if (w.btn(Tr.t("В меню"), bx, by, bw, 17, true, KWid.PAPER)) {
            if (online) {
                net.leave();
            }
            toMenu();
            return;
        }
        bx += bw + 4;
        if (p.chests > 0) {
            if (w.btn(Tr.t("Сундучок (") + p.chests + ")", bx, by, bw, 17, true, KWid.BUTTER)) {
                openChest(END);
                return;
            }
            bx += bw + 4;
        }
        if (online) {
            if (w.btn(net.host() ? Tr.t("В комнату") : Tr.t("Ждём хозяина"), bx, by, bw, 17, net.host(), KWid.LAV)) {
                net.reopen();
            }
        } else if (w.btn(Tr.t("Ещё ночь"), bx, by, bw, 17, true, KWid.LAV)) {
            startSolo();
        }
    }
}
