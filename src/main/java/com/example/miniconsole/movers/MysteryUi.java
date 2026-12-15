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
    /** Цвета игроков (метка в таблице, имя над головой). */
    static final int[] COLORS = {0xFFF08AB4, 0xFF6C8FD9, 0xFF6FC98A, 0xFFF2B24C, 0xFFB08AE8, 0xFF5CC8C8, 0xFFE87A5A, 0xFFC8C8D8};
    static final int C_INNOCENT = 0xFF9FE0B8;
    static final int C_DETECTIVE = 0xFF9CC8F0;
    static final int C_KILLER = 0xFFFF7A8A;
    static final int C_SPIRIT = 0xFFCDBDF2;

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
    private int stylePick;
    private float profileT;
    private float huntBanner;
    private int lastRole = -1;
    private int seenFeed;
    private boolean wasAlive = true;
    private int lastCoins;
    private float tourT;

    public MysteryUi(MysteryProgress p, MAudio audio, PartyClient net, String playerName) {
        this.p = p;
        this.audio = audio;
        this.net = net;
        this.playerName = playerName == null || playerName.isEmpty() ? Tr.t("Ты") : playerName;
        this.w = new KWid(audio);
        this.lobby = new PartyLobby(w, new PartyLobby.Option[]{
                new PartyLobby.Option(Tr.t("Боты на свободных местах"), new String[]{Tr.t("До 8 котиков"), Tr.t("До 6 котиков"), Tr.t("Без ботов")}),
                new PartyLobby.Option(Tr.t("Боты"), LEVELS)});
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
        return screen == PLAY;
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
        kSpace = down;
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
                case 32 -> {           // пробел: прыжок
                    game.players[me].inJump = true;
                    return;
                }
                case 70, 257 -> {      // F / Enter — тоже удар (если мышь недоступна)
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
        online = false;
        screen = MENU;
        audio.music("music_menu");
    }

    void startSolo() {
        online = false;
        me = 0;
        game = new MysteryGame(MysteryView.map(), System.nanoTime());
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
        game = new MysteryGame(MysteryView.map(), net.seed);
        if (net.host()) {
            int fill = PartyLobby.value(net.settings, 0, lobbyOptions());
            int lv = PartyLobby.value(net.settings, 1, lobbyOptions());
            int target = fill == 0 ? 8 : fill == 1 ? 6 : 0;
            int count = 0;
            for (int i = 0; i < MysteryGame.MAX; i++) {
                if (net.present(i)) {
                    count++;
                }
            }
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
        }
    }

    private static PartyLobby.Option[] lobbyOptions() {
        return new PartyLobby.Option[]{new PartyLobby.Option("", new String[3]), new PartyLobby.Option("", LEVELS)};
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
                } else if (type == 9 && from >= 0 && from < MysteryGame.MAX) {
                    int lv = in.readUnsignedByte();
                    int fur = in.readUnsignedByte();
                    int hat = in.readUnsignedByte();
                    int st = in.readUnsignedByte();
                    if (net.host() && game.players[from].here && !game.players[from].bot) {
                        MysteryGame.Player pl = game.players[from];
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
            rosterT -= dt;
            if (rosterT <= 0) {
                rosterT = 2.0F;
                sendRoster();
            }
        }
        sound(g.events);
        g.events = 0;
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
            net.data(0, Wire.pack(o -> {
                o.writeByte(9);
                o.writeByte(lv);
                o.writeByte(fur);
                o.writeByte(hat);
                o.writeByte(st);
            }));
        }
    }

    private void sound(int ev) {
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
    }

    private void say(String s, int col) {
        toast = s;
        toastT = 2.8F;
        toastCol = col;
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
        p.knocks += mine.role == MysteryGame.KILLER ? mine.kills : 0;
        p.coins += mine.coinsTotal;
        serverNote = "";
        if (won) {
            p.wins++;
            if (online) {
                p.onlineWins++;
            }
            if (mine.role == MysteryGame.KILLER) {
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
        if (g.winReason == MysteryGame.R_SOAKED && g.killer >= 0 && g.players[g.killer].knockedBy == me) {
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
        w.begin(c);
        network(dt);
        if (game != null) {
            if (screen == PLAY || screen == END || online) {
                simulate(dt);
                if (game != null) {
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
            case END -> end(c);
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
            {23.5F, 1.6F, 34.0F, (float) Math.PI, -0.06F},
            {10.5F, 4.4F, 20.5F, 0.6F, 0.12F},
            {36.0F, 4.4F, 18.0F, -2.6F, 0.15F}};

    private void demoTick(float dt) {
        if (demo == null || demo.phase == MysteryGame.END && demo.phaseT > 4) {
            demo = new MysteryGame(MysteryView.map(), System.nanoTime());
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
        int a = (int) (tourT / seg) % TOUR.length;
        float u = (tourT % seg) / seg;
        float[] q = TOUR[a];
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
        w.header(Tr.t("Новая ночь в особняке"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 30, 150);
        int y = Math.max(24, (H - ph) / 2 + 8);
        y = Math.min(y, H - ph - 3);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        String[] counts = {"4", "5", "6", "7", "8"};
        p.players = row(c, x, yy, pw, Tr.t("Котиков"), counts, p.players - 4) + 4;
        yy += 17;
        w.centered(Tr.t("Ты и боты; одному из вас достанется подушка"), W / 2, yy, pw - 10, KWid.MUTED);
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
        int ph = Math.min(H - 28, 250);
        w.sticker(x, 25, pw, ph, KWid.PAPER);
        String[] lines = {Tr.t("Ночь, гроза, особняк. Каждому котику тайно выдаётся роль."),
                Tr.t("Невинные: собирайте монетки и выживайте. 10 монеток — водомёт на один выстрел."),
                Tr.t("Детектив: у тебя водомёт. Облей злодея! Облил невинного — выбываешь сам."),
                Tr.t("Злодей: ЛКМ — удар подушкой, Q — бросок. Брошенную подушку надо подобрать."),
                Tr.t("Мышь — смотреть, WASD — ходить, Shift — красться, пробел — прыжок."),
                Tr.t("E у шкафа или камина — тайный ход. Замри в шторах или кустах — тебя не видно."),
                Tr.t("1–4 — эмоции, «Это он!» показывает на котика под прицелом."),
                Tr.t("Выбили? Ты дух: летай, смотри роли и дуй перьями (E)."),
                Tr.t("Последняя минута — охота: злодей бегает быстрее.")};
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

    private void openChest(int back) {
        if (p.chests <= 0) {
            return;
        }
        chestBack = back;
        p.chests--;
        Meta.Reward r = Meta.roll(chestRnd, p.hats, p.styles, STYLES, null);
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
        stylePick = row(c, x, yy, pw, Tr.t("Перья"), STYLES, stylePick);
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

    // ------------------------------------------------------------------ игра
    static String roleName(int role) {
        return switch (role) {
            case MysteryGame.KILLER -> Tr.t("Злодей");
            case MysteryGame.DETECTIVE -> Tr.t("Детектив");
            case MysteryGame.INNOCENT -> Tr.t("Невинный");
            default -> "?";
        };
    }

    static int roleColor(int role) {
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
        boolean seeRoles = my.spirit || !my.alive || g.phase == MysteryGame.END;
        // ---- прицел
        int cx = W / 2;
        int cy = H / 2;
        if (my.alive && g.phase != MysteryGame.END) {
            boolean armed = my.armed() || role == MysteryGame.KILLER && my.pillow;
            int cc = view.aimed >= 0 && armed ? 0xFFFF8A8A : 0xDDFFFFFF;
            c.fill(cx - 4, cy, 3, 1, cc);
            c.fill(cx + 2, cy, 3, 1, cc);
            c.fill(cx, cy - 4, 1, 3, cc);
            c.fill(cx, cy + 2, 1, 3, cc);
            float cd = role == MysteryGame.KILLER ? my.atkCd / MysteryGame.MELEE_CD : my.armed() ? my.gunCd / MysteryGame.GUN_CD : 0;
            if (cd > 0) {
                c.fill(cx - 6, cy + 7, Math.round(13 * (1 - cd)), 1, 0xCCFFFFFF);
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
        int tw = c.tw(clock) + 12;
        w.pill(cx - tw / 2, 4, tw, 13);
        c.text(clock, cx - c.tw(clock) / 2, 7, g.hunt ? KWid.RED : KWid.WHITE);
        int room = g.map.roomAt(my.spirit ? my.b.lvl : my.b.lvl, my.b.x, my.b.z);
        if (room >= 0 && (my.alive || my.spirit)) {
            String rname = c.ell(Tr.t(g.map.roomName(room)), Math.min(150, W / 3));
            c.shade(rname, cx - c.tw(rname) / 2, 20, 0xFFE8E0F8);
        }
        int alive = 0;
        for (MysteryGame.Player q : g.players) {
            alive += q.here && q.alive ? 1 : 0;
        }
        String al = Tr.t("Котиков: ") + alive;
        int aw = Math.min(W / 3, c.tw(al) + 10);
        w.pill(W - aw - 4, 4, aw, 13);
        c.text(c.ell(al, aw - 8), W - aw, 7, KWid.WHITE);
        // ---- лента событий (справа, под счётчиком; не ниже баннера охоты)
        occ.clear();
        int fy = 34;
        int feedLimit = Math.round(H * 0.42F) - 32;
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
        if (huntBanner > 0 || g.phase == MysteryGame.END) {
            occ.add(new int[]{0, Math.round(H * 0.42F) - 30, W, 44});
        }
        if (g.phase == MysteryGame.ROLES) {
            occ.add(new int[]{0, Math.max(30, H / 2 - 80), W, 74});
        }
        // ---- подписи над котиками (ближние первыми, без наложений)
        view.tags.sort((x1, x2) -> Float.compare(x1.dist, x2.dist));
        for (MysteryView.Tag tg : view.tags) {
            MysteryGame.Player q = g.players[tg.who];
            int sx = Math.round(tg.x * W);
            int sy = Math.round(tg.y * H);
            String name = c.ell(nameOf(tg.who), 90);
            int col = KWid.WHITE;
            int qr = q.role;
            if (seeRoles && qr != MysteryGame.UNKNOWN || q.gun && q.alive) {
                col = q.gun && !seeRoles ? C_DETECTIVE : roleColor(qr);
            }
            if (q.spirit) {
                col = C_SPIRIT;
            }
            int nw = c.tw(name);
            if (tg.dist < 11 || tg.bubble != null) {
                int[] rr = {sx - nw / 2 - 2, sy - 10, nw + 4, 10};
                if (rr[0] >= 0 && rr[0] + rr[2] <= W && free(rr)) {
                    occ.add(rr);
                    w.pill(rr[0], rr[1], rr[2], rr[3]);
                    c.text(name, sx - nw / 2, sy - 9, col);
                }
            }
            if (tg.bubble != null) {
                String b = tg.bubble;
                if (q.emote == 3 && q.pointAt >= 0 && q.pointAt < MysteryGame.MAX && g.players[q.pointAt].here) {
                    b = b + " " + c.ell(nameOf(q.pointAt), 70);
                }
                b = c.ell(b, Math.min(150, W - 8));
                int bw = c.tw(b) + 8;
                int bx = Math.max(2, Math.min(W - bw - 2, sx - bw / 2));
                int by = Math.max(2, sy - 24);
                int[] rr = {bx, by, bw, 13};
                if (free(rr)) {
                    occ.add(rr);
                    w.sticker(bx, by, bw, 13, q.emote == 3 ? 0xFFFFD6DC : KWid.PAPER);
                    c.text(b, bx + 4, by + 3, KWid.INK);
                }
            }
        }
        // ---- низ слева: монетки
        int by = H - 18;
        if (my.alive) {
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
        if (my.alive) {
            if (role == MysteryGame.KILLER) {
                String a = my.pillow ? (my.atkCd > 0 ? Tr.t("ЛКМ: удар ") + fmt(my.atkCd) : Tr.t("ЛКМ: удар подушкой")) : Tr.t("Подушка лежит — подбери");
                String b = my.pillow ? (my.throwCd > 0 ? "Q: " + fmt(my.throwCd) : Tr.t("Q: бросок")) : "";
                held = b.isEmpty() ? a : a + " · " + b;
            } else if (my.gun) {
                held = my.gunCd > 0 ? Tr.t("Водомёт: ") + fmt(my.gunCd) : Tr.t("ЛКМ: облить водой");
            } else if (my.oneShot) {
                held = Tr.t("ЛКМ: водомёт (1 выстрел)");
            } else {
                held = Tr.t("Собирай монетки");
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
        } else if (!my.alive) {
            hint = my.cause == MysteryGame.C_OOPS ? Tr.t("Облил невинного — промок сам!")
                    : my.cause == MysteryGame.C_WATER ? Tr.t("Тебя облили водой!") : Tr.t("Бум! Тебя выбили подушкой!");
            hc = KWid.BUTTER;
        } else if (g.secretNear(my) >= 0) {
            hint = Tr.t("E — тайный ход");
            hc = 0xFFCDBDF2;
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
        if (!hint.isEmpty()) {
            w.centeredS(hint, cx, H - 34, W - 16, hc);
        }
        if (toastT > 0) {
            toastT -= dt;
            w.centeredS(toast, cx, H - 46, W - 16, toastCol);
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
            String s = g.winner == MysteryGame.W_KILLER ? Tr.t("Злодей победил!") : Tr.t("Невинные победили!");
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
        if (W >= 300 && my.alive && g.phase == MysteryGame.PLAY && g.time < 25) {
            w.centeredS(Tr.t("1–4: эмоции · E: тайный ход · Shift: красться"), cx, H - 58, W - 16, 0xCCFFFFFF);
        }
    }

    private final java.util.List<int[]> occ = new java.util.ArrayList<>();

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
        int y = Math.max(30, H / 2 - ph - 10);
        int col = roleColor(role);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        c.fill(x + 3, y + 3, pw - 6, 4, col);
        String title = Tr.t("Ты — ") + roleName(role).toUpperCase(java.util.Locale.ROOT);
        w.centered(title, W / 2, y + 11, pw - 12, KWid.mul(col, 0.6F));
        String desc = switch (role) {
            case MysteryGame.KILLER -> Tr.t("Выбей всех подушкой и не попадись под струю водомёта.");
            case MysteryGame.DETECTIVE -> Tr.t("Найди злодея и облей водой. Ошибёшься — выбываешь сам.");
            default -> Tr.t("Собирай монетки, держись вместе и выживи до утра.");
        };
        w.para(desc, x + 10, y + 25, pw - 20, 2, KWid.INK, false);
        w.centered(Tr.t("Свет включат через ") + (int) Math.ceil(left), W / 2, y + ph - 14, pw - 12, KWid.MUTED);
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
            default -> "";
        };
    }

    private static int feedColor(MysteryGame.Feed f) {
        return switch (f.type) {
            case MysteryGame.F_KNOCK, MysteryGame.F_HUNT -> KWid.RED;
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
        String title = g.won(me) ? Tr.t("Победа!") : Tr.t("Проигрыш");
        w.logo(title, 6, 2.6F, g.won(me) ? KWid.BUTTER : KWid.WHITE);
        int ty = 10 + Math.round(9 * KWid.logoK(c, title, 2.6F));
        String why = switch (g.winReason) {
            case MysteryGame.R_SOAKED -> Tr.t("Злодей промок до усов!");
            case MysteryGame.R_TIME -> Tr.t("Утро! Невинные продержались");
            case MysteryGame.R_ALL_OUT -> Tr.t("Злодей выбил всех подушкой");
            default -> Tr.t("Злодей сбежал из особняка");
        };
        w.centeredS((killerWon ? Tr.t("Злодей победил. ") : Tr.t("Невинные победили. ")) + why, W / 2, ty, W - 12, KWid.WHITE);
        int n = g.count();
        int rowH = H >= 300 ? 12 : 10;
        int pw = Math.min(330, W - 10);
        int x = (W - pw) / 2;
        int tableH = 14 + n * rowH + 4;
        int infoH = H >= 260 ? 30 : 0;
        int y = ty + 12;
        int bottom = H - 24;
        y = Math.min(y, bottom - tableH - infoH - 2);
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
            String st = q.role == MysteryGame.KILLER ? Tr.t("выбил ") + q.kills : (q.alive ? Tr.t("цел") : Tr.t("выбит"))
                    + (q.tookGun ? " · " + Tr.t("водомёт") : "");
            st = st + " · ★" + q.stars;
            c.text(c.ell(st, x + pw - colStat - 6), colStat, yy + (rowH - 9) / 2 + 1, KWid.MUTED);
            yy += rowH;
        }
        int lvl = Meta.level(p.xp);
        int infoY = y + tableH + 2;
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
