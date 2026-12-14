package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.app.ui.FontData;
import com.example.miniconsole.fps.app.ui.Ui;
import com.example.miniconsole.fps.core.game.MatchConfig;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.map.DustMap;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.nav.NavGrid;

import java.nio.file.Path;

/**
 * Игра целиком: загрузка карты в фоне, страницы меню, матч. Не зависит от Minecraft — клиент только передаёт
 * ввод и рисует то, что здесь собрано (3D-кадр и интерфейс).
 */
public final class App {
    public enum Page { LOADING, MAIN, PLAY, SETTINGS, COLLECTION, PROFILE, GAME }

    public final Platform platform;
    public final Settings settings = new Settings();
    public final Profile profile = new Profile();
    public final Ui ui;
    public final Frame frame = new Frame();
    private final SceneBuilder scene = new SceneBuilder();
    public final MenuScene menuScene = new MenuScene();
    public final Menus menus;
    public final Hud hud;

    // карта: общая на все матчи, строится один раз в фоне
    private static volatile MapData sharedMap;
    private static volatile NavGrid sharedNav;
    private static volatile Thread loader;
    private static volatile String loadError;

    public Page page = Page.LOADING, settingsBack = Page.MAIN;
    public Session session;
    public boolean russian;
    public boolean want3D;
    public float fps, fpsAcc;
    private int fpsFrames;
    public float time;
    private boolean cursorLocked;
    /** Для автотеста: принудительное состояние. */
    public String autotest;

    public App(Platform platform, FontData font) {
        this.platform = platform;
        settings.load(settingsFile());
        profile.load(profileFile());
        if (settings.name == null || settings.name.isBlank()) settings.name = platform.playerName();
        ui = new Ui(font);
        updateLanguage();
        menus = new Menus(this);
        hud = new Hud(this);
        platform.sounds().setMasterVolume(settings.master);
        startLoading();
    }

    public void updateLanguage() {
        russian = settings.language == 0 ? platform.russianLocale() : settings.language == 1;
    }

    public String tr(String r, String e) {
        return russian ? r : e;
    }

    private Path settingsFile() {
        return platform.configDir().resolve("fps_settings.properties");
    }

    private Path profileFile() {
        return platform.configDir().resolve("fps_profile.properties");
    }

    public void saveSettings() {
        settings.save(settingsFile());
    }

    public void saveProfile() {
        profile.save(profileFile());
    }

    private static synchronized void startLoading() {
        if (sharedMap != null || loader != null) return;
        loader = new Thread(() -> {
            try {
                MapData m = DustMap.build();
                NavGrid n = new NavGrid(m);
                sharedNav = n;
                sharedMap = m;
            } catch (Throwable t) {
                loadError = String.valueOf(t);
                t.printStackTrace();
            }
        }, "FluffyStrike-map");
        loader.setDaemon(true);
        loader.setPriority(Thread.NORM_PRIORITY - 1);
        loader.start();
    }

    public MapData map() {
        return sharedMap;
    }

    public String loadError() {
        return loadError;
    }

    // ================================================================== кадр

    /** Обновить и собрать кадр. Возвращает true, если нужно рисовать 3D-сцену. */
    public boolean frame(float dt, int fbW, int fbH) {
        time += dt;
        fpsAcc += dt;
        fpsFrames++;
        if (fpsAcc >= 0.5f) {
            fps = fpsFrames / fpsAcc;
            fpsAcc = 0;
            fpsFrames = 0;
        }
        ui.begin(fbW, fbH, dt);
        if (page == Page.LOADING && sharedMap != null) {
            menuScene.init(this, sharedMap);
            page = Page.MAIN;
            platform.sounds().ambient("ambient", settings.ambient * settings.master * 0.6f);
        }
        want3D = false;
        if (page == Page.GAME && session != null) {
            readMovementKeys();
            session.update(dt);
            scene.build(frame, session, settings, dt);
            platform.sounds().setListener(session.camX, session.camY, session.camZ, session.camYaw, session.camPitch);
            want3D = true;
            hud.draw(dt);
        } else if (session != null && page == Page.SETTINGS && settingsBack == Page.GAME) {
            // настройки из паузы: на фоне — замершая игра
            scene.build(frame, session, settings, 0);
            frame.blur = 1;
            want3D = true;
            ui.rect(0, 0, ui.W, ui.H, 0, 0x80080A10);
            menus.draw(dt);
        } else {
            if (sharedMap != null) {
                menuScene.build(frame, this, dt);
                want3D = true;
            }
            menus.draw(dt);
        }
        if (ui.clickSound) platform.sounds().play("ui_click", 0, 0, 0, 0.5f * settings.sfx, 1f, true);
        else if (ui.hoverTick) platform.sounds().play("ui_hover", 0, 0, 0, 0.18f * settings.sfx, 1f, true);
        boolean lock = page == Page.GAME && session != null && !session.paused && !session.buyOpen && !session.chatOpen
                && !session.finished;
        if (lock != cursorLocked) {
            cursorLocked = lock;
            platform.setCursorLocked(lock);
        }
        ui.inputBlocked = false;
        return want3D;
    }

    public boolean cursorLocked() {
        return cursorLocked;
    }

    private void readMovementKeys() {
        Session s = session;
        Platform p = platform;
        s.kForward = p.keyDown(Keys.W);
        s.kBack = p.keyDown(Keys.S);
        s.kLeft = p.keyDown(Keys.A);
        s.kRight = p.keyDown(Keys.D);
        s.kJump = p.keyDown(Keys.SPACE);
        s.kCrouch = p.keyDown(Keys.LCTRL);
        s.kSprint = p.keyDown(Keys.LSHIFT);
        s.kUse = p.keyDown(Keys.E);
        boolean locked = cursorLocked;
        s.kFire = locked && p.mouseDown(0);
        s.kAim = locked && p.mouseDown(1);
        s.scoreOpen = p.keyDown(Keys.TAB) || (s.m.over() && !s.finished);
    }

    // ================================================================== матч

    public void startMatch(Mode mode) {
        MapData map = sharedMap;
        if (map == null) return;
        MatchConfig cfg = new MatchConfig();
        cfg.mode = mode;
        cfg.difficulty = settings.difficulty;
        cfg.roundsToWin = settings.rounds;
        cfg.russian = russian;
        cfg.humanPlays = true;
        cfg.humanSquad = settings.team == 0 ? Team.Squad.BLUE : Team.Squad.RED;
        cfg.blueStartsAttack = settings.blueAttack;
        cfg.humanName = settings.name.isBlank() ? tr("Игрок", "Player") : settings.name;
        cfg.humanSpecies = settings.species;
        cfg.humanFur = settings.fur;
        cfg.humanAccessory = settings.accessory;
        int allies = mode == Mode.FFA ? 0 : settings.allies, enemies = settings.enemies;
        if (mode == Mode.FFA) {
            cfg.botsBlue = Math.max(1, settings.allies + settings.enemies) / 2;
            cfg.botsRed = Math.max(1, settings.allies + settings.enemies) - cfg.botsBlue;
        } else if (cfg.humanSquad == Team.Squad.BLUE) {
            cfg.botsBlue = allies;
            cfg.botsRed = enemies;
        } else {
            cfg.botsRed = allies;
            cfg.botsBlue = enemies;
        }
        session = new Session(this, map, sharedNav, cfg);
        page = Page.GAME;
        platform.sounds().ambient("ambient", settings.ambient * settings.master * 0.5f);
    }

    public void leaveMatch() {
        session = null;
        page = Page.MAIN;
        menus.onShow();
    }

    // ================================================================== ввод от клиента

    public void mouseMoved(float dx, float dy) {
        if (page == Page.GAME && session != null && cursorLocked) {
            float zoomK = frame.fov / settings.fov;
            float k = 0.0022f * settings.sensitivity * zoomK;
            session.look(dx * k, dy * k * (settings.invertY ? -1 : 1));
        }
    }

    public void cursor(float x, float y) {
        ui.mx = x / ui.scale;
        ui.my = y / ui.scale;
    }

    public void mouseButton(int button, boolean down) {
        if (button < 0 || button > 2) return;
        ui.down[button] = down;
        if (down) ui.clicked[button] = true;
        else ui.released[button] = true;
        if (page == Page.GAME && session != null && down) hud.mouseButton(button);
    }

    public void scroll(float d) {
        ui.scroll += d;
        if (page == Page.GAME && session != null) hud.scroll(d);
    }

    public void key(int key, boolean down, boolean repeat) {
        if (!down) return;
        if (page == Page.GAME && session != null) hud.key(key, repeat);
        else menus.key(key);
    }

    public void charTyped(char c) {
        if (page == Page.GAME && session != null) hud.charTyped(c);
        else menus.charTyped(c);
    }

    /** Окно Minecraft потеряло фокус — пауза. */
    public void focusLost() {
        if (session != null && page == Page.GAME && !session.finished) session.paused = true;
    }

    public void endFrameInput() {
        ui.endInput();
    }

    public void exitToMinecraft() {
        saveSettings();
        platform.sounds().ambient("ambient", 0);
        platform.exit();
    }
}
