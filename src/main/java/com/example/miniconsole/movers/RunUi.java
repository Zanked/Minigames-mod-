package com.example.miniconsole.movers;


import com.example.miniconsole.diner.Tr;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;
import com.example.miniconsole.diner.net.Wire;


import java.io.DataInputStream;
import java.io.IOException;

/** Экраны «Лапки прочь!»: меню, выбор забега, лавка, сам забег, итоги и гонка с друзьями. */
public final class RunUi implements MSoft {
    static final int MENU = 0;
    static final int SETUP = 1;
    static final int PLAY = 2;
    static final int PAUSE = 3;
    static final int END = 4;
    static final int LOBBY = 5;
    static final int SHOP = 6;
    static final int HELP = 7;
    static final int CHEST = 8;
    static final int RECORDS = 9;
    static final String[] TRAILS = {Tr.t("Без следа"), Tr.t("Искорки"), Tr.t("Огонёк"), Tr.t("Сердечки"), Tr.t("Снежинки"),
            Tr.t("Неон"), Tr.t("Пузыри"), Tr.t("Звёздочки"), Tr.t("Радуга")};

    private static final String[] MODES = {Tr.t("Бесконечный"), Tr.t("Испытания"), Tr.t("Рыбный час"), Tr.t("Гонка")};
    private static final String[] MODE_INFO = {Tr.t("Беги, пока пылесос не догонит"), Tr.t("Пробеги цель и собери рыбок"),
            Tr.t("60 секунд: кто соберёт больше рыбок"), Tr.t("700 метров против трёх соперников")};
    private static final String[] MAPS = {Tr.t("Депо на закате"), Tr.t("Неоновый город"), Tr.t("Конфетный парк"), Tr.t("Зимняя ветка")};
    private static final String[] LEVELS = {Tr.t("Легко"), Tr.t("Нормально"), Tr.t("Сложно")};
    private static final String[] UP_NAMES = {Tr.t("Магнит"), Tr.t("Щит"), Tr.t("Ракета")};
    private static final String[] UP_INFO = {Tr.t("Дольше тянет рыбок"), Tr.t("Щит заряжает турбо"), Tr.t("Полёт дольше")};
    private static final String[] BOT_NAMES = {Tr.t("Пончик"), Tr.t("Ириска"), Tr.t("Бублик")};

    private final RunProgress p;
    private final MAudio audio;
    private final KWid w;
    private final PartyClient net;
    private final PartyLobby lobby;
    private final RunView view = new RunView();
    int screen = MENU;
    RunGame game;
    private RunGame demo;
    private RunBot demoBot;
    private final RunGame[] rivals = new RunGame[4];
    private final RunBot[] rivalBots = new RunBot[4];
    /** Гонка в сети: последние присланные состояния соперников. */
    private final float[][] peer = new float[4][8];
    private final boolean[] peerSeen = new boolean[4];
    private final String[] names = new String[4];
    private boolean online;
    private int me;
    private int mapNow;
    private int seenMatch;
    private float sendT;
    private float acc;
    private boolean exit;
    private boolean recorded;
    private final boolean[] wasKey = new boolean[5];
    private float scale = 2;
    private float t;
    private boolean swiping;
    private int swipeX;
    private int swipeY;
    private float sockT;
    private final java.util.Random botRnd = new java.util.Random();
    private String sockFrom = "";
    private float sockFromT;
    private final Meta.Chest chest = new Meta.Chest();
    private final java.util.Random chestRnd = new java.util.Random();
    private int chestBack = MENU;
    private int levelBefore;
    private int xpGain;
    private int chestsGain;
    private boolean serverBest;
    private final int[] levels = new int[4];
    private float recT;

    public RunUi(RunProgress p, MAudio audio, PartyClient net) {
        this.p = p;
        this.audio = audio;
        this.net = net;
        this.w = new KWid(audio);
        this.lobby = new PartyLobby(w, new PartyLobby.Option[]{
                new PartyLobby.Option(Tr.t("Локация"), MAPS),
                new PartyLobby.Option(Tr.t("Сложность"), new String[]{Tr.t("Нормально"), Tr.t("Сложно"), Tr.t("Легко")})});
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
        boolean[] now = {up, left, down, right, run};
        if (screen == PLAY && game != null) {
            if (now[1] && !wasKey[1]) {
                game.move(-1);
            }
            if (now[3] && !wasKey[3]) {
                game.move(1);
            }
            if (now[0] && !wasKey[0]) {
                game.jump();
            }
            if (now[2] && !wasKey[2]) {
                game.duck();
            }
            if (now[4] && !wasKey[4]) {
                game.turbo();
            }
        }
        System.arraycopy(now, 0, wasKey, 0, 5);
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

    /**
     * Во сколько раз кадр крупнее окна в единицах интерфейса: по пикселю кадра на каждый пиксель экрана (без «квадратиков»),
     * но не больше 2560x1440 — на огромных окнах кадр слегка уменьшается и растягивается со сглаживанием.
     */
    static float fullRes(float guiScale, int w, int h) {
        float k = Math.max(1.0F, guiScale);
        return Math.min(k, Math.min((float) MRaster.MAXW / Math.max(1, w), (float) MRaster.MAXH / Math.max(1, h)));
    }

    @Override
    public void pixelScale(float k) {
        scale = k;
    }

    @Override
    public void key(int code) {
        if (screen == PLAY && game != null) {
            if (code == 32) {
                game.jump();
            } else if (code == 69) {
                throwSock();
            }
        }
        if (code == 256) {
            switch (screen) {
                case PLAY -> screen = PAUSE;
                case PAUSE -> screen = PLAY;
                case SETUP, HELP, SHOP, RECORDS -> screen = MENU;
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

    // ------------------------------------------------------------------ забег
    private void toMenu() {
        game = null;
        online = false;
        view.ghosts.clear();
        screen = MENU;
        audio.music("music_menu");
    }

    void startSolo() {
        online = false;
        me = 0;
        mapNow = p.map;
        long seed = System.nanoTime();
        game = new RunGame(seed, p.mode, p.level, p.mission, p.ups);
        clearRivals();
        if (p.mode == RunGame.RACE) {
            // соперники разной силы вокруг выбранной сложности
            for (int i = 1; i < 4; i++) {
                rivals[i] = new RunGame(seed, RunGame.RACE, p.level, 0, new int[3]);
                rivalBots[i] = new RunBot(Math.max(0, Math.min(2, p.level + (i == 1 ? 0 : i == 2 ? -1 : 0))), seed + i);
                names[i] = BOT_NAMES[i - 1];
            }
        }
        begin();
    }

    private void clearRivals() {
        for (int i = 0; i < 4; i++) {
            rivals[i] = null;
            rivalBots[i] = null;
            names[i] = null;
            peerSeen[i] = false;
        }
    }

    private void begin() {
        recorded = false;
        acc = 0;
        view.ghosts.clear();
        view.camX = 0;
        screen = PLAY;
        audio.music("music_play");
    }

    private void startOnline() {
        java.util.Arrays.fill(levels, 0);
        online = true;
        me = net.slot;
        mapNow = Math.max(0, Math.min(MAPS.length - 1, net.settings.length > 0 ? net.settings[0] : 0));
        int[] lv = {1, 2, 0};
        int level = lv[Math.max(0, Math.min(2, net.settings.length > 1 ? net.settings[1] : 0))];
        game = new RunGame(net.seed, RunGame.RACE, level, 0, new int[3]);
        clearRivals();
        for (int i = 0; i < 4; i++) {
            if (i != me && net.present(i)) {
                names[i] = net.name(i);
                peer[i] = new float[8];
            }
        }
        begin();
    }

    private void throwSock() {
        if (game == null || game.mode != RunGame.RACE || game.socks <= 0 || game.over || game.countdown > 0) {
            return;
        }
        game.socks--;
        audio.sfx("kick", 1.3F, 0.8F);
        sockT = 1.2F;
        if (online) {
            net.data(PartyMsg.ALL, Wire.pack(o -> o.writeByte(2)));
        } else {
            for (int i = 1; i < 4; i++) {
                if (rivals[i] != null) {
                    rivals[i].sockHit();
                }
            }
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
            view.ghosts.clear();
            screen = LOBBY;
            audio.music("music_menu");
            return;
        }
        for (PartyClient.Data d = net.poll(); d != null; d = net.poll()) {
            int from = d.from();
            if (from < 0 || from > 3 || from == me) {
                continue;
            }
            try {
                DataInputStream in = Wire.read(d.data());
                int type = in.readUnsignedByte();
                if (type == 1) {
                    float[] s = peer[from];
                    s[0] = in.readFloat();      // z
                    s[1] = in.readFloat();      // x
                    s[2] = in.readFloat();      // y
                    s[3] = in.readUnsignedByte();
                    s[4] = in.readShort();      // рыбки
                    s[5] = in.readFloat();      // время финиша
                    s[6] = in.readFloat();      // скорость
                    if (in.available() > 0) {
                        levels[from] = in.readUnsignedByte();
                    }
                    if (!peerSeen[from]) {
                        view.ghosts.removeIf(o -> o.slot == from);
                    }
                    peerSeen[from] = true;
                } else if (type == 2) {
                    game.sockHit();
                    audio.sfx("out", 0.8F, 0.8F);
                }
            } catch (IOException ignored) {
                // битый пакет пропускаем
            }
        }
        sendT -= dt;
        if (sendT <= 0) {
            sendT = 0.08F;
            RunGame g = game;
            net.data(PartyMsg.ALL, Wire.pack(o -> {
                o.writeByte(1);
                o.writeFloat(g.z);
                o.writeFloat(g.x);
                o.writeFloat(g.y);
                o.writeByte((g.slide > 0 ? 1 : 0) | (!g.grounded ? 2 : 0) | (g.over ? 4 : 0));
                o.writeShort(g.fish);
                o.writeFloat(g.finishTime);
                o.writeFloat(g.over || g.countdown > 0 ? 0 : g.speed);
                o.writeByte(Math.min(255, Meta.level(p.xp)));
            }));
        }
    }

    private void simulate(float dt) {
        acc = Math.min(0.2F, acc + dt);
        float step = 1 / 90.0F;
        while (acc >= step) {
            acc -= step;
            game.tick(step);
            for (int i = 1; i < 4; i++) {
                if (rivals[i] != null) {
                    rivalBots[i].tick(rivals[i], step);
                    rivals[i].tick(step);
                    rivals[i].events = 0;
                    // отстающий бот кидает носок в лидера (в тебя)
                    RunGame rv = rivals[i];
                    if (rv.socks > 0 && !rv.over && rv.countdown <= 0 && game.z > rv.z + 3 && botRnd.nextFloat() < step * 0.5F) {
                        rv.socks--;
                        game.sockHit();
                        audio.sfx("out", 0.8F, 0.8F);
                        sockFrom = names[i];
                        sockFromT = 2.0F;
                    }
                }
            }
        }
        view.ghosts.removeIf(o -> o.slot != me && names[o.slot] == null);
        for (int i = 0; i < 4; i++) {
            boolean bot = rivals[i] != null;
            if (i == me || !bot && !(online && peerSeen[i])) {
                continue;
            }
            if (online && !net.present(i)) {
                names[i] = null;
                peerSeen[i] = false;
                continue;
            }
            RunView.Ghost o = null;
            for (RunView.Ghost q : view.ghosts) {
                if (q.slot == i) {
                    o = q;
                }
            }
            if (o == null) {
                o = new RunView.Ghost();
                o.slot = i;
                view.ghosts.add(o);
                if (!bot) {
                    o.z = peer[i][0];
                }
            }
            o.name = !bot && levels[i] > 0 ? "[" + levels[i] + "] " + names[i] : names[i];
            if (bot) {
                RunGame g = rivals[i];
                o.x = g.x + (i - 2) * 0.12F;
                o.y = g.y;
                o.z = g.z;
                o.slide = g.slide > 0;
                o.air = !g.grounded;
                o.out = g.over && g.overT > 1.0F;
            } else {
                float[] s = peer[i];
                s[0] += s[6] * dt;
                o.z += s[6] * dt;
                o.z += (s[0] - o.z) * Math.min(1, dt * 8);
                o.x += (s[1] - o.x) * Math.min(1, dt * 14);
                o.y += (s[2] - o.y) * Math.min(1, dt * 14);
                o.slide = ((int) s[3] & 1) != 0;
                o.air = ((int) s[3] & 2) != 0;
                o.out = ((int) s[3] & 4) != 0;
            }
        }
        sound(game);
        // гонка не ждёт отставших: после финиша всех соперников можно смотреть итоги сразу
        if (game.over && game.overT > (game.caught ? 1.4F : 0.9F)) {
            record();
        }
    }

    private void sound(RunGame g) {
        int ev = g.events;
        g.events = 0;
        if ((ev & RunGame.E_JUMP) != 0) {
            audio.sfx("jump", 1.0F, 0.6F);
        }
        if ((ev & RunGame.E_SLIDE) != 0) {
            audio.sfx("slide", 1.4F, 0.5F);
        }
        if ((ev & RunGame.E_LANE) != 0) {
            audio.sfx("lane", 1.7F, 0.3F);
        }
        if ((ev & RunGame.E_COIN) != 0) {
            audio.sfx("coin", 1.0F + (g.fish % 8) * 0.06F, 0.55F);
            view.burst(g.x, g.y + 0.7F, g.z + 0.3F, 2, 0xFFE060);
        }
        if ((ev & RunGame.E_BONUS) != 0) {
            audio.sfx("item", 1.0F, 0.9F);
            view.burst(g.x, g.y + 0.8F, g.z + 0.5F, 18, 0xFFFFFF);
        }
        if ((ev & (RunGame.E_BUMP | RunGame.E_CRASH)) != 0) {
            audio.sfx("fall", 1.0F, 1.0F);
            view.burst(g.x, g.y + 0.6F, g.z + 0.4F, 14, 0xF2B24C);
        }
        if ((ev & (RunGame.E_SMASH | RunGame.E_SHIELD)) != 0) {
            audio.sfx("boom", 1.4F, 0.6F);
            view.burst(g.x, g.y + 0.6F, g.z + 0.8F, 24, 0xFFC060);
        }
        if ((ev & RunGame.E_TURBO) != 0) {
            audio.sfx("round", 1.3F, 0.9F);
        }
        if ((ev & RunGame.E_CAUGHT) != 0) {
            audio.sfx("out", 0.7F, 1.0F);
        }
        if ((ev & RunGame.E_BOSS) != 0) {
            audio.sfx("round", 0.7F, 1.0F);
            audio.sfx("out", 0.6F, 0.7F);
        }
        if ((ev & RunGame.E_BOSS_END) != 0) {
            audio.sfx("fanfare", 1.1F, 0.9F);
            view.burst(g.x, g.y + 1.0F, g.z + 1.0F, 30, 0xFFD23F);
        }
        if ((ev & RunGame.E_SHOT) != 0) {
            audio.sfx("kick", 0.7F, 0.6F);
        }
        if ((ev & RunGame.E_LANDED) != 0) {
            audio.sfx("fall", 1.3F, 0.5F);
        }
        if ((ev & RunGame.E_SECRET) != 0) {
            audio.sfx("item", 0.7F, 1.0F);
            audio.sfx("fanfare", 1.4F, 0.6F);
        }
        if ((ev & RunGame.E_GOLD) != 0) {
            audio.sfx("coin", 1.5F, 0.8F);
            view.burst(g.x, g.y + 0.7F, g.z + 0.3F, 8, 0xFFD23F);
        }
        if ((ev & RunGame.E_CHEST) != 0) {
            audio.sfx("fanfare", 1.3F, 0.8F);
        }
        if ((ev & RunGame.E_FINISH) != 0) {
            audio.sfx(g.success ? "fanfare" : "fail", 1.0F, 0.9F);
        }
    }

    /** Место в гонке: 1 — первое. */
    int place() {
        int n = 1;
        for (int i = 0; i < 4; i++) {
            if (i == me) {
                continue;
            }
            float z = 0;
            float ft = 0;
            if (rivals[i] != null) {
                z = rivals[i].z;
                ft = rivals[i].finishTime;
            } else if (online && peerSeen[i] && names[i] != null) {
                z = peer[i][0];
                ft = peer[i][5];
            } else {
                continue;
            }
            boolean ahead = ft > 0 ? game.finishTime <= 0 || ft < game.finishTime : game.finishTime <= 0 && z > game.z;
            n += ahead ? 1 : 0;
        }
        return n;
    }

    private void record() {
        if (recorded) {
            return;
        }
        recorded = true;
        RunGame g = game;
        levelBefore = Meta.level(p.xp);
        boolean win = g.mode == RunGame.RACE && g.success && place() == 1 || g.mode == RunGame.MISSION && g.success;
        xpGain = (int) (g.z / 8) + g.fish + g.bossesBeaten * 40 + g.secrets * 25 + (win ? 60 : 0) + g.perfectBosses * 30;
        p.xp += xpGain;
        p.chestPts += (int) (g.z / 20) + g.fish / 2 + (win ? 40 : 0);
        chestsGain = g.chests;
        while (p.chestPts >= 100) {
            p.chestPts -= 100;
            chestsGain++;
        }
        p.chests = Math.min(99, p.chests + chestsGain);
        p.bosses += g.bossesBeaten;
        p.secrets += g.secrets;
        p.bestDistance = Math.max(p.bestDistance, (int) g.z);
        serverBest = false;
        if (g.mode == RunGame.ENDLESS && net != null && g.score > p.sentBest) {
            p.sentBest = g.score;
            net.submitRecord(com.example.miniconsole.diner.net.PartyMsg.B_RUN_SCORE, g.score);
            serverBest = true;
        }
        p.runs++;
        p.totalDistance += (int) g.z;
        p.fish += g.fish;
        p.bestFish = Math.max(p.bestFish, g.fish);
        if (g.mode == RunGame.ENDLESS) {
            p.best = Math.max(p.best, g.score);
        }
        if (g.mode == RunGame.MISSION && g.success && g.mission == p.mission) {
            p.fish += 20 + p.mission * 5;
            if (p.mission < RunProgress.MISSIONS - 1) {
                p.mission++;
            }
        }
        if (g.mode == RunGame.RACE && g.success && place() == 1) {
            p.fish += 30;
            if (online) {
                p.onlineWins++;
            } else {
                p.raceWins++;
            }
        }
        p.save();
        screen = END;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void frame(FCanvas c, float dt) {
        t += dt;
        sockT -= dt;
        w.begin(c);
        network(dt);
        if (game != null) {
            if (screen == PLAY || screen == END || online) {
                simulate(dt);
            }
        } else {
            demoTick(dt);
        }
        int W = c.w();
        int H = c.h();
        RunGame shown = game != null ? game : demo;
        float k = fullRes(scale, W, H);
        int rw = Math.round(W * k);
        int rh = Math.round(H * k);
        boolean frozen = screen == PAUSE && !online;
        view.trail = p.trail;
        view.render(shown, game != null ? mapNow : p.map, rw, rh, frozen ? 0 : dt, me, p.fur, p.hat, game == null);
        c.pixels(0, view.r.px(), view.r.w, view.r.h, 0, 0, W, H);
        switch (screen) {
            case MENU -> menu(c);
            case SETUP -> setup(c);
            case SHOP -> shop(c);
            case HELP -> help(c);
            case PLAY -> play(c);
            case PAUSE -> {
                play(c);
                pause(c);
            }
            case END -> end(c);
            case CHEST -> chestScreen(c, dt);
            case RECORDS -> {
                recT -= dt;
                if (recT <= 0 && net != null) {
                    recT = 4.0F;
                    net.askRecords(com.example.miniconsole.diner.net.PartyMsg.B_RUN_SCORE);
                }
                if (Meta.records(c, w, net, com.example.miniconsole.diner.net.PartyMsg.B_RUN_SCORE, Tr.t("Рекорды сервера"), Tr.t(" очков"), t)) {
                    screen = MENU;
                }
            }
            default -> {
                if (lobby.frame(c, net, dt) == PartyLobby.BACK) {
                    screen = MENU;
                }
            }
        }
    }

    /** Открыть сундучок: награда сразу записывается в прогресс. */
    private void openChest(int back) {
        if (p.chests <= 0) {
            return;
        }
        chestBack = back;
        p.chests--;
        Meta.Reward r = Meta.roll(chestRnd, p.hats, p.trails, TRAILS, Tr.t("рыбок"));
        switch (r.kind()) {
            case Meta.R_CASH -> p.fish += r.amount();
            case Meta.R_XP -> p.xp += r.amount();
            case Meta.R_HAT -> {
                if (!p.hats.contains(r.id())) {
                    p.hats.add(r.id());
                }
            }
            default -> {
                if (!p.trails.contains(r.id())) {
                    p.trails.add(r.id());
                }
                p.trail = r.id();
            }
        }
        p.save();
        chest.start(r, p.chests);
        screen = CHEST;
        audio.sfx("click", 0.8F, 0.8F);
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

    private void demoTick(float dt) {
        if (demo == null || demo.over || demo.z > 900) {
            demo = new RunGame(System.nanoTime(), RunGame.ENDLESS, 0, 0, new int[3]);
            demo.countdown = 0;
            demoBot = new RunBot(2, 5);
        }
        acc = Math.min(0.2F, acc + dt);
        while (acc >= 1 / 60.0F) {
            acc -= 1 / 60.0F;
            demoBot.tick(demo, 1 / 60.0F);
            demo.tick(1 / 60.0F);
        }
        demo.events = 0;
    }

    private void menu(FCanvas c) {
        int W = c.w();
        int H = c.h();
        String title = Tr.t("ЛАПКИ ПРОЧЬ!");
        w.logo(title, 8, 3.0F, KWid.BUTTER);
        int ly = 12 + Math.round(9 * KWid.logoK(c, title, 3.0F));
        w.centeredS(Tr.t("Убеги от робота-пылесоса"), W / 2, ly, W - 10, KWid.WHITE);
        int bw = Math.min(170, W - 20);
        int x = Math.max(6, Math.min((W - bw) / 2, W / 12));
        int y = Math.min(ly + 16, H - 134);
        if (w.iconBtn(Tr.t("Бежать!"), KWid.I_PLAY, x, y, bw, 18, KWid.BUTTER)) {
            screen = SETUP;
        }
        if (w.iconBtn(Tr.t("Гонка с друзьями"), KWid.I_CAT, x, y + 20, bw, 18, KWid.MINT) && net != null) {
            screen = LOBBY;
        }
        if (w.iconBtn(Tr.t("Лавка"), KWid.I_CART, x, y + 40, bw, 18, KWid.PINK)) {
            screen = SHOP;
        }
        if (w.iconBtn(Tr.t("Как играть"), KWid.I_STAR, x, y + 60, bw, 18, KWid.SKY)) {
            screen = HELP;
        }
        int half = (bw - 4) / 2;
        String ch = p.chests > 0 ? Tr.t("Сундучки: ") + p.chests : Tr.t("Сундучков нет");
        if (w.btn(ch, x, y + 80, half, 16, p.chests > 0, p.chests > 0 && ((int) (t * 3) & 1) == 0 ? KWid.BUTTER : KWid.LAV)) {
            openChest(MENU);
        }
        if (w.btn(Tr.t("Рекорды"), x + half + 4, y + 80, half, 16, true, KWid.LAV)) {
            recT = 0;
            screen = RECORDS;
        }
        if (w.btn(p.music ? Tr.t("Музыка: да") : Tr.t("Музыка: нет"), x, y + 98, half, 16, true, KWid.PAPER)) {
            p.music = !p.music;
            p.save();
            audio.music("music_menu");
        }
        if (w.btn(Tr.t("Выход"), x + half + 4, y + 98, half, 16, true, KWid.PAPER)) {
            exit = true;
        }
        // уровень игрока справа сверху (если есть место рядом с кнопками)
        int lw = Math.min(130, W - x - bw - 16);
        if (lw >= 90) {
            Meta.levelPill(c, w, W - lw - 6, y, lw, p.xp);
        } else if (y + 120 < H - 34) {
            Meta.levelPill(c, w, x, y + 118, bw, p.xp);
        }
        String s = Tr.t("Рекорд: ") + p.best + "   " + Tr.t("Рыбки: ") + p.fish;
        w.centeredS(s, W / 2, H - 11, W - 8, KWid.WHITE);
    }

    private int row(FCanvas c, int x, int y, int pw, String label, String value, int v, int n) {
        int lw = pw * 34 / 100;
        c.text(c.ell(label, lw - 4), x + 8, y + 4, KWid.INK);
        int bx = x + lw + 6;
        int bw = pw - lw - 14;
        if (w.btn("<", bx, y, 16, 15, true, KWid.SKY)) {
            v = (v + n - 1) % n;
        }
        if (w.btn(">", bx + bw - 16, y, 16, 15, true, KWid.SKY)) {
            v = (v + 1) % n;
        }
        w.centered(value, bx + bw / 2, y + 4, bw - 36, KWid.INK);
        return v;
    }

    private void setup(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Новый забег"));
        int pw = Math.min(290, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 28, 128);
        int y = Math.max(25, (H - ph) / 2 + 6);
        y = Math.min(y, H - ph - 3);
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        p.mode = row(c, x, yy, pw, Tr.t("Режим"), MODES[p.mode], p.mode, 4);
        yy += 17;
        String info = p.mode == RunGame.MISSION ? Tr.t("Цель ") + (p.mission + 1) + ": " + RunGame.missionDistance(p.mission) + Tr.t(" м и рыбок: ")
                + RunGame.missionFish(p.mission) : MODE_INFO[p.mode];
        w.centered(info, W / 2, yy, pw - 10, KWid.MUTED);
        yy += 12;
        p.map = row(c, x, yy, pw, Tr.t("Локация"), MAPS[p.map], p.map, 4);
        yy += 18;
        p.level = row(c, x, yy, pw, Tr.t("Сложность"), LEVELS[p.level], p.level, 3);
        int by = y + ph - 22;
        int half = (pw - 18) / 2;
        if (w.btn(Tr.t("Назад"), x + 6, by, half, 17, true, KWid.PAPER)) {
            p.save();
            screen = MENU;
        }
        if (w.btn(Tr.t("Старт!"), x + 12 + half, by, half, 17, true, KWid.BUTTER)) {
            p.save();
            startSolo();
        }
    }

    private void shop(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Лавка · рыбки: ") + p.fish);
        int pw = Math.min(300, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 28, 196);
        int y = 25;
        w.sticker(x, y, pw, ph, KWid.PAPER);
        int yy = y + 6;
        for (int i = 0; i < 3; i++) {
            int lvl = p.ups[i];
            int price = 100 * (lvl + 1);
            c.text(c.ell(UP_NAMES[i] + "  " + lvl + "/3", pw - 90), x + 8, yy + 1, KWid.INK);
            c.text(c.ell(UP_INFO[i], pw - 90), x + 8, yy + 10, KWid.MUTED);
            boolean can = lvl < 3 && p.fish >= price;
            if (w.btn(lvl >= 3 ? Tr.t("Максимум") : String.valueOf(price), x + pw - 76, yy + 2, 68, 15, can, KWid.MINT)) {
                p.fish -= price;
                p.ups[i]++;
                p.save();
                audio.sfx("coin", 1.0F, 0.8F);
            }
            yy += 23;
        }
        yy += 2;
        p.fur = row(c, x, yy, pw, Tr.t("Окрас"), "№ " + (Math.floorMod(p.fur, KArt.CAT_FUR.length) + 1), Math.floorMod(p.fur, KArt.CAT_FUR.length), KArt.CAT_FUR.length);
        yy += 17;
        int hats = MArt.HAT_NAME.length;
        int shown = row(c, x, yy, pw, Tr.t("Шапка"), MArt.hatName(hatPick), hatPick, hats);
        hatPick = shown;
        yy += 17;
        boolean owned = hatPick == 0 || p.hats.contains(hatPick);
        int cost = 60 + hatPick * 20;
        String label = p.hat == hatPick ? Tr.t("Надета") : owned ? Tr.t("Надеть") : Tr.t("Купить: ") + cost;
        if (yy + 36 <= y + ph && w.btn(label, x + 8, yy, pw - 16, 15, p.hat != hatPick && (owned || p.fish >= cost), KWid.BUTTER)) {
            if (!owned) {
                p.fish -= cost;
                p.hats.add(hatPick);
            }
            p.hat = hatPick;
            p.save();
        }
        yy += 17;
        if (yy + 38 <= y + ph) {
            trailPick = row(c, x, yy, pw, Tr.t("След"), TRAILS[trailPick], trailPick, TRAILS.length);
            yy += 17;
            boolean has = trailPick == 0 || p.trails.contains(trailPick);
            String tl = p.trail == trailPick ? Tr.t("Выбран") : has ? Tr.t("Выбрать") : Tr.t("Только из сундучка");
            if (yy + 36 <= y + ph && w.btn(tl, x + 8, yy, pw - 16, 15, has && p.trail != trailPick, KWid.LAV)) {
                p.trail = trailPick;
                p.save();
            }
        }
        if (w.btn(Tr.t("Назад"), W / 2 - 45, y + ph - 19, 90, 15, true, KWid.PAPER)) {
            p.save();
            screen = MENU;
        }
    }

    private int hatPick;
    private int trailPick;

    private void help(FCanvas c) {
        int W = c.w();
        int H = c.h();
        w.header(Tr.t("Как играть"));
        int pw = Math.min(310, W - 12);
        int x = (W - pw) / 2;
        int ph = Math.min(H - 28, 230);
        w.sticker(x, 25, pw, ph, KWid.PAPER);
        String[] lines = {Tr.t("A и D: смена полосы. W или пробел: прыжок. S: подкат."),
                Tr.t("Можно и мышью: проведи в нужную сторону с зажатой кнопкой."),
                Tr.t("Споткнулся? Пылесос рядом. Второй раз подряд он догонит."),
                Tr.t("25 рыбок заряжают турбо: Shift, и котик сносит всё на пути."),
                Tr.t("По трапу забегай на крышу вагона. Мигающий вагон едет навстречу."),
                Tr.t("В гонке носок (клавиша E) насылает пыль на соперников."),
                Tr.t("Каждые 1000 м пылесос злится и стреляет носками: следи за красными метками!"),
                Tr.t("Золотая арка ведёт в секретный проход: золотые рыбки и сундучок."),
                Tr.t("Скейт держит один удар, клубок отвлекает пылесос, часы замедляют время.")};
        int y = 31;
        int limit = 25 + ph - 22;
        for (String s : lines) {
            int room = (limit - y) / 10;
            if (room <= 0) {
                break;
            }
            y += w.para(s, x + 8, y, pw - 16, Math.min(2, room), KWid.INK, false) + 2;
        }
        if (w.btn(Tr.t("Понятно"), W / 2 - 45, 25 + ph - 20, 90, 16, true, KWid.BUTTER)) {
            screen = MENU;
        }
    }

    private String popText(RunGame g) {
        return switch (g.pop) {
            case "turbo" -> Tr.t("ТУРБО!");
            case "combo" -> Tr.t("Ловко! x") + g.combo;
            case "watch" -> Tr.t("Пылесос рядом!");
            case "magnet" -> Tr.t("Магнит");
            case "shield" -> Tr.t("Щит");
            case "rocket" -> Tr.t("Ракета!");
            case "double" -> Tr.t("Двойные очки и рыбки");
            case "sock" -> Tr.t("Носок! Жми E");
            case "clean" -> Tr.t("Носок отвлёк пылесос");
            case "boss" -> Tr.t("ПЫЛЕСОС ЗЛИТСЯ!");
            case "boss_win" -> Tr.t("Пылесос выдохся! +сундучок");
            case "boss_perfect" -> Tr.t("Ни царапины! Бонус очков");
            case "secret" -> Tr.t("Секретный проход!");
            case "chest" -> Tr.t("Сундучок!");
            case "board" -> Tr.t("Скейт!");
            case "board_broke" -> Tr.t("Скейт спас! И сломался");
            case "yarn" -> Tr.t("Клубок! Пылесосу не до тебя");
            case "slowmo" -> Tr.t("Замедление времени");
            default -> "";
        };
    }

    private void swipe(FCanvas c) {
        if (!c.down()) {
            swiping = false;
            return;
        }
        if (!swiping) {
            swiping = true;
            swipeX = c.mx();
            swipeY = c.my();
            return;
        }
        int dx = c.mx() - swipeX;
        int dy = c.my() - swipeY;
        if (swipeX > -500 && Math.max(Math.abs(dx), Math.abs(dy)) > 18) {
            if (Math.abs(dx) > Math.abs(dy)) {
                game.move(dx > 0 ? 1 : -1);
            } else if (dy < 0) {
                game.jump();
            } else {
                game.duck();
            }
            swipeX = -1000;
        }
    }

    private void play(FCanvas c) {
        int W = c.w();
        int H = c.h();
        RunGame g = game;
        if (g == null) {
            screen = MENU;
            return;
        }
        if (screen == PLAY) {
            swipe(c);
        }
        if (g.dust > 0) {
            int a = (int) (Math.min(1.0F, g.dust) * 70);
            c.fill(0, 0, W, H, a << 24 | 0xC8BCA8);
            for (int i = 0; i < 26; i++) {
                int x = Math.floorMod(i * 97 + (int) (t * 40), W);
                int y = Math.floorMod(i * 53 + (int) (t * (20 + i)), H);
                c.fill(x, y, 3 + i % 4, 3 + i % 4, a * 2 << 24 | 0xE8DCC8);
            }
        }
        // верхние плашки
        int pill = Math.min(96, (W - 30) / 3);
        w.pill(4, 4, pill, 24);
        c.text(c.ell(Tr.t("Очки ") + g.score, pill - 8), 8, 7, KWid.WHITE);
        String dist = g.mode == RunGame.MISSION ? (int) g.z + "/" + RunGame.missionDistance(g.mission) + Tr.t(" м")
                : g.mode == RunGame.RACE ? (int) g.z + "/" + (int) RunGame.RACE_LENGTH + Tr.t(" м") : (int) g.z + Tr.t(" м");
        c.text(c.ell(dist, pill - 8), 8, 17, 0xFFBFE8FF);
        w.pill(W - pill - 24, 4, pill, 24);
        String fish = g.mode == RunGame.MISSION ? Tr.t("Рыбки ") + g.fish + "/" + RunGame.missionFish(g.mission) : Tr.t("Рыбки ") + g.fish;
        c.text(c.ell(fish, pill - 8), W - pill - 20, 7, KWid.BUTTER);
        String goal = switch (g.mode) {
            case RunGame.MISSION -> Tr.t("Цель ") + (g.mission + 1);
            case RunGame.FRENZY -> Tr.t("Время ") + (int) Math.ceil(Math.max(0, RunGame.FRENZY_TIME - g.time));
            case RunGame.RACE -> Tr.t("Место ") + place();
            default -> g.combo > 1 ? Tr.t("Серия x") + g.combo : Tr.t("Рекорд ") + p.best;
        };
        c.text(c.ell(goal, pill - 8), W - pill - 20, 17, KWid.WHITE);
        if (w.btn("II", W - 18, 4, 15, 14, true, KWid.PAPER)) {
            screen = PAUSE;
        }
        // полоса гонки
        if (g.mode == RunGame.RACE) {
            int bx = pill + 10;
            int bw = W - pill * 2 - 42;
            if (bw > 30) {
                c.fill(bx, 12, bw, 3, 0xAA201838);
                for (RunView.Ghost o : view.ghosts) {
                    c.fill(bx + (int) (Math.min(1, o.z / RunGame.RACE_LENGTH) * (bw - 4)), 10, 4, 7, RunColors.PLAYER[o.slot]);
                }
                c.fill(bx + (int) (Math.min(1, g.z / RunGame.RACE_LENGTH) * (bw - 6)) - 1, 8, 7, 11, 0xFFFFFFFF);
                c.fill(bx + (int) (Math.min(1, g.z / RunGame.RACE_LENGTH) * (bw - 6)), 9, 5, 9, RunColors.PLAYER[me]);
            }
        }
        float[] o = new float[3];
        for (RunView.Ghost q : view.ghosts) {
            if (!q.out && q.z > g.z - 2 && q.z < g.z + 30 && q.name != null && view.r.project(q.x, q.y + 1.5F, q.z, o)) {
                int sx = (int) (o[0] * W / view.r.w);
                int sy = (int) (o[1] * H / view.r.h);
                String n = c.ell(q.name, 70);
                if (sy > 32 && sy < H - 30) {
                    w.centeredS(n, Math.max(36, Math.min(W - 36, sx)), sy, 70, RunColors.PLAYER[q.slot]);
                }
            }
        }
        // активные призы
        int yy = 32;
        if (g.mode == RunGame.RACE && g.socks > 0) {
            w.pill(4, yy, 66, 13);
            c.text(c.ell(Tr.t("Носки: ") + g.socks, 60), 7, yy + 3, KWid.BUTTER);
            yy += 15;
        }
        yy = timer(c, Tr.t("Магнит"), g.magnet, 13.0F, 0xFFFF7068, yy);
        yy = timer(c, Tr.t("Ракета"), g.rocket, 7.1F, 0xFF7C9AFF, yy);
        yy = timer(c, "x2", g.doubleT, 9.0F, 0xFFC08CFF, yy);
        yy = timer(c, Tr.t("Скейт"), g.board, 15.0F, 0xFF3CB4A0, yy);
        yy = timer(c, Tr.t("Клубок"), g.yarnT, 8.0F, 0xFFE0609A, yy);
        yy = timer(c, Tr.t("Замедление"), g.slowT, 6.0F, 0xFF4FA8E8, yy);
        timer(c, Tr.t("Турбо"), g.turboT, 3.0F, 0xFFFFC040, yy);
        if (g.slowT > 0) {
            int a = (int) (Math.min(1.0F, g.slowT) * 60);
            c.fill(0, 30, 4, H - 30, a << 24 | 0x4FA8E8);
            c.fill(W - 4, 30, 4, H - 30, a << 24 | 0x4FA8E8);
        }
        // босс: полоса «сколько ещё злиться»
        if (g.bossT > 0) {
            int bw = Math.min(160, W - pill * 2 - 60);
            if (bw > 50) {
                int bx = (W - bw) / 2;
                w.pill(bx - 3, 4, bw + 6, 22);
                w.centered(Tr.t("БОСС: пылесос ") + g.bossNo, W / 2, 6, bw, ((int) (t * 4) & 1) == 0 ? KWid.RED : KWid.WHITE);
                float total = RunTrack.BOSS_LEN / Math.max(8.0F, g.speed) + 0.5F;
                w.bar(bx, 17, bw, 6, g.bossT / Math.max(1.0F, total), 0xFFFF5050);
            }
        } else if (g.secretT > 0) {
            int bw = Math.min(160, W - pill * 2 - 60);
            if (bw > 50) {
                w.pill((W - bw) / 2 - 3, 4, bw + 6, 13);
                w.centered(Tr.t("Секретный проход"), W / 2, 6, bw, KWid.BUTTER);
            }
        }
        // турбо-шкала
        int tw = Math.min(110, W / 3);
        boolean ready = g.turbo >= RunGame.TURBO_NEED;
        w.pill(W / 2 - tw / 2 - 3, H - 22, tw + 6, 19);
        w.centered(ready ? Tr.t("Shift: турбо!") : Tr.t("Турбо"), W / 2, H - 20, tw, ready && ((int) (t * 4) & 1) == 0 ? KWid.BUTTER : KWid.WHITE);
        w.bar(W / 2 - tw / 2, H - 10, tw, 5, g.turbo / (float) RunGame.TURBO_NEED, 0xFFFFB030);
        if (g.countdown > 0) {
            String s = g.countdown > 2 ? "3" : g.countdown > 1 ? "2" : g.countdown > 0.35F ? "1" : Tr.t("БЕГИ!");
            w.logo(s, H / 2 - 30, 4.0F, KWid.BUTTER);
            w.centeredS(Tr.t("A D: полоса   W: прыжок   S: подкат"), W / 2, H / 2 + 16, W - 12, KWid.WHITE);
        } else if (g.popT > 0 && !g.pop.isEmpty()) {
            w.centeredS(popText(g), W / 2, H / 4, W - 20, g.pop.equals("watch") || g.pop.equals("boss") ? KWid.RED : KWid.BUTTER);
        }
        if (g.danger > 0 && !g.over) {
            int a = (int) (70 + 50 * Math.sin(t * 9));
            c.fill(0, H - 3, W, 3, a * 2 << 24 | 0xFF4040);
            c.fill(0, 30, 3, H - 33, a << 24 | 0xFF4040);
            c.fill(W - 3, 30, 3, H - 33, a << 24 | 0xFF4040);
        }
        if (sockT > 0) {
            w.centeredS(Tr.t("Носок брошен!"), W / 2, H / 4 + 14, W - 20, KWid.WHITE);
        }
        sockFromT -= 1 / 60.0F;
        if (sockFromT > 0 && sockFrom != null) {
            w.centeredS(sockFrom + Tr.t(" кинул в тебя носок!"), W / 2, H / 4 + 26, W - 20, KWid.RED);
        }
    }

    private int timer(FCanvas c, String name, float v, float max, int col, int y) {
        if (v <= 0) {
            return y;
        }
        w.pill(4, y, 66, 17);
        c.text(c.ell(name, 60), 7, y + 2, KWid.WHITE);
        w.bar(7, y + 11, 60, 4, v / max, col);
        return y + 19;
    }

    private void pause(FCanvas c) {
        int W = c.w();
        int H = c.h();
        c.fill(0, 0, W, H, 0x99181428);
        int pw = Math.min(180, W - 20);
        int x = (W - pw) / 2;
        int y = H / 2 - 40;
        w.sticker(x, y, pw, 80, KWid.PAPER);
        w.centered(online ? Tr.t("Гонка идёт дальше!") : Tr.t("Пауза"), W / 2, y + 8, pw - 10, KWid.INK);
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
        RunGame g = game;
        if (g == null) {
            screen = MENU;
            return;
        }
        c.fill(0, 0, W, H, 0x66181428);
        String title = switch (g.mode) {
            case RunGame.RACE -> place() == 1 ? Tr.t("Первое место!") : Tr.t("Место: ") + place();
            case RunGame.MISSION -> g.success ? Tr.t("Цель взята!") : Tr.t("Почти получилось");
            case RunGame.FRENZY -> Tr.t("Время вышло!");
            default -> g.score >= p.best && g.score > 0 ? Tr.t("Новый рекорд!") : Tr.t("Пылесос догнал!");
        };
        w.logo(title, 8, 3.0F, KWid.BUTTER);
        int pw = Math.min(250, W - 12);
        int x = (W - pw) / 2;
        int y = 14 + Math.round(9 * KWid.logoK(c, title, 3.0F));
        y = Math.min(y, H - 108);
        w.sticker(x, y, pw, 104, KWid.PAPER);
        int yy = y + 8;
        if (g.mode == RunGame.RACE) {
            if (g.finishTime > 0) {
                w.centered(Tr.t("Твоё время: ") + String.format(java.util.Locale.ROOT, "%.1f", g.finishTime) + Tr.t(" с"), W / 2, yy, pw - 10, KWid.INK);
            }
            yy += 13;
            for (int i = 0; i < 4; i++) {
                if (i == me || names[i] == null) {
                    continue;
                }
                float ft = rivals[i] != null ? rivals[i].finishTime : peer[i][5];
                float z = rivals[i] != null ? rivals[i].z : peer[i][0];
                String r = ft > 0 ? String.format(java.util.Locale.ROOT, "%.1f", ft) + Tr.t(" с") : (int) z + Tr.t(" м");
                c.fill(x + 10, yy + 1, 7, 7, RunColors.PLAYER[i]);
                c.text(c.ell(names[i], pw - 90), x + 22, yy, KWid.INK);
                c.text(r, x + pw - 10 - c.tw(r), yy, KWid.MUTED);
                yy += 11;
            }
        } else {
            w.centered(Tr.t("Дистанция: ") + (int) g.z + Tr.t(" м"), W / 2, yy, pw - 10, KWid.INK);
            w.centered(Tr.t("Рыбки: ") + g.fish + (g.lost > 0 ? Tr.t("  (рассыпано ") + g.lost + ")" : ""), W / 2, yy + 14, pw - 10, KWid.INK);
            w.centered(Tr.t("Очки: ") + g.score, W / 2, yy + 28, pw - 10, KWid.INK);
            w.centered(Tr.t("Всего в копилке: ") + p.fish, W / 2, yy + 42, pw - 10, KWid.MUTED);
        }
        // опыт, уровень, сундучки
        int lvl = Meta.level(p.xp);
        String xl = "+" + xpGain + Tr.t(" опыта") + (lvl > levelBefore ? Tr.t(" · новый уровень ") + lvl + "!" : "");
        int infoY = y + 108;
        if (infoY + 46 < H) {
            w.pill(x, infoY, pw, 46);
            w.centered(xl, W / 2, infoY + 3, pw - 8, lvl > levelBefore ? KWid.BUTTER : KWid.WHITE);
            w.bar(x + 8, infoY + 14, pw - 16, 5, Meta.progress(p.xp), Meta.rankColor(lvl));
            String extra = (g.bossesBeaten > 0 ? Tr.t("Боссов: ") + g.bossesBeaten + "  " : "") + (g.secrets > 0 ? Tr.t("Тайников: ") + g.secrets + "  " : "")
                    + (chestsGain > 0 ? Tr.t("Сундучков: +") + chestsGain : "");
            if (serverBest) {
                int[] mine = net == null ? null : net.myPlace.get(com.example.miniconsole.diner.net.PartyMsg.B_RUN_SCORE);
                extra = mine != null && mine[0] == 1 && mine[1] == g.score ? Tr.t("Лучший результат на сервере!") : Tr.t("Новый личный рекорд отправлен на сервер");
            }
            if (!extra.isEmpty()) {
                w.centered(extra.trim(), W / 2, infoY + 22, pw - 8, KWid.WHITE);
            }
            if (p.chests > 0 && w.btn(Tr.t("Открыть сундучок (") + p.chests + ")", x + 20, infoY + 31, pw - 40, 13, true, KWid.BUTTER)) {
                openChest(END);
                return;
            }
        }
        int by = y + 104 - 23;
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
        } else if (w.btn(g.mode == RunGame.MISSION && g.success ? Tr.t("Дальше") : Tr.t("Ещё раз"), x + 14 + half, by, half, 18, true, KWid.BUTTER)) {
            startSolo();
        }
    }
}
