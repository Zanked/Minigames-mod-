package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.ai.BotManager;
import com.example.miniconsole.fps.core.ai.Radio;
import com.example.miniconsole.fps.core.anim.AnimalModel;
import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.game.Combat;
import com.example.miniconsole.fps.core.game.GameEvent;
import com.example.miniconsole.fps.core.game.Input;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.MatchConfig;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.nav.NavGrid;
import com.example.miniconsole.fps.core.world.Material;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Идущий матч: фиксированный шаг симуляции 64 Гц, управление игрока, интерполяция для плавной картинки,
 * обработка событий (звук, эффекты, лента убийств, маркеры попаданий), наблюдение после смерти, итоги и опыт.
 */
public final class Session {
    public final App app;
    public final Match m;
    public final BotManager bots;
    public final Player human;
    public final Effects fx = new Effects();
    private final Random rng = new Random();
    private final boolean ru;

    // интерполяция
    private final float[] px = new float[16], py = new float[16], pz = new float[16];
    private float acc, alpha;
    public float renderTime;

    // взгляд
    public float lookYaw, lookPitch;
    private float swayYaw, swayPitch;
    public float vmSwayX, vmSwayY;

    // защёлки нажатий (между тиками)
    private boolean latchJump, latchFire, latchAim, latchReload, latchUse, latchDrop, latchNade;
    private int latchSlot = -1;

    // состояние интерфейса
    public boolean buyOpen, scoreOpen, chatOpen, paused, endShown;
    public int radioMenu = -1;
    public final StringBuilder chatText = new StringBuilder();

    // лента и маркеры
    public record Kill(float time, String killer, Team.Squad killerSquad, String victim, Team.Squad victimSquad, Weapon w,
                       boolean head, boolean you, boolean youDied, boolean wall) {}

    public final List<Kill> feed = new ArrayList<>();
    public float hitMarker, hitHead, killMarker, damageFlash, shake;
    public final List<float[]> damageDirs = new ArrayList<>(); // {время, угол}
    public String banner, bannerSub;
    public int bannerColor;
    public float bannerTime = -100;
    public String toast;
    public float toastTime = -100;
    public final List<float[]> moneyPops = new ArrayList<>();
    public int streak;
    public String streakText;
    public float streakTime = -100;
    private int chatSeen;

    // наблюдение
    public int spectate = -1;
    public boolean thirdPerson = true;
    public float orbitYaw, orbitPitch = 0.25f;
    public float deathCam;

    // итоги
    public boolean finished;
    private float overAt = -1;
    public int xpGained, levelsGained, resultCode; // 1 победа, 0 ничья, -1 поражение
    public final List<String[]> xpLines = new ArrayList<>();

    // камера
    public float camX, camY, camZ, camYaw, camPitch;
    /** Дуло оружия от первого лица в мире (для трассеров). */
    public final float[] vmMuzzle = new float[3];

    public static final String[] NAMES_RU = {"Барсик", "Рыжик", "Пушок", "Лапка", "Мурка", "Кекс", "Бублик", "Тоша", "Ириска",
            "Персик", "Шарик", "Фунтик", "Зефир", "Сырник", "Пряник", "Носок", "Тефтель", "Плюшка", "Комочек", "Пельмень"};
    public static final String[] NAMES_EN = {"Whiskers", "Ginger", "Fluffy", "Paws", "Biscuit", "Muffin", "Toffee", "Peach",
            "Bubbles", "Pepper", "Marshmallow", "Noodle", "Pickles", "Waffles", "Nugget", "Socks", "Meatball", "Cookie", "Pumpkin", "Dumpling"};

    public Session(App app, MapData map, NavGrid nav, MatchConfig cfg) {
        this.app = app;
        this.ru = cfg.russian;
        m = new Match(map, cfg, System.nanoTime());
        String[] names = ru ? NAMES_RU : NAMES_EN;
        List<String> pool = new ArrayList<>(List.of(names));
        java.util.Collections.shuffle(pool, rng);
        Team.Squad mine = cfg.humanSquad, other = mine == Team.Squad.BLUE ? Team.Squad.RED : Team.Squad.BLUE;
        Player h = null;
        if (cfg.humanPlays) {
            h = m.addPlayer(cfg.humanName, false, mine, cfg.humanSpecies, cfg.humanFur);
            h.accessory = cfg.humanAccessory;
        }
        human = h;
        int allies = cfg.mode == Mode.FFA ? 0 : (mine == Team.Squad.BLUE ? cfg.botsBlue : cfg.botsRed);
        int enemies = cfg.mode == Mode.FFA ? cfg.botsBlue + cfg.botsRed : (mine == Team.Squad.BLUE ? cfg.botsRed : cfg.botsBlue);
        Species[] sp = Species.values();
        int k = 0;
        for (int i = 0; i < allies; i++) {
            Player b = m.addPlayer(pool.get(k++ % pool.size()), true, mine, sp[rng.nextInt(sp.length)], rng.nextInt(4));
            b.accessory = rng.nextInt(6);
        }
        for (int i = 0; i < enemies; i++) {
            Player b = m.addPlayer(pool.get(k++ % pool.size()), true, cfg.mode == Mode.FFA ? (i % 2 == 0 ? other : mine) : other,
                    sp[rng.nextInt(sp.length)], rng.nextInt(4));
            b.accessory = rng.nextInt(6);
        }
        bots = new BotManager(m, nav, rng.nextLong());
        m.ai = bots;
        m.start();
        if (human != null) {
            lookYaw = human.yaw;
            lookPitch = 0;
        }
        snapshot();
        for (Player p : m.players) {
            px[p.id] = p.x;
            py[p.id] = p.y;
            pz[p.id] = p.z;
        }
    }

    // ================================================================== ввод

    public void look(float dx, float dy) {
        if (human == null) return;
        if (!human.alive || spectate >= 0) {
            orbitYaw += dx;
            orbitPitch = MathUtil.clamp(orbitPitch + dy, -0.6f, 1.2f);
            return;
        }
        lookYaw = MathUtil.wrap(lookYaw + dx);
        lookPitch = MathUtil.clamp(lookPitch + dy, -1.55f, 1.55f);
        swayYaw += dx;
        swayPitch += dy;
    }

    public void pressJump() { latchJump = true; }
    public void pressFire() { latchFire = true; }
    public void pressAim() { latchAim = true; }
    public void pressReload() { latchReload = true; }
    public void pressUse() { latchUse = true; }
    public void pressDrop() { latchDrop = true; }
    public void pressNade() { latchNade = true; }
    public void pressSlot(int s) { latchSlot = s; }

    /** Состояние клавиш на этот кадр. */
    public boolean kForward, kBack, kLeft, kRight, kJump, kCrouch, kSprint, kFire, kAim, kUse;

    private void fillInput() {
        if (human == null) return;
        Input in = m.inputs[human.id];
        in.clear();
        boolean menus = paused || chatOpen;
        in.forward = menus ? 0 : (kForward ? 1 : 0) - (kBack ? 1 : 0);
        in.strafe = menus ? 0 : (kRight ? 1 : 0) - (kLeft ? 1 : 0);
        in.yaw = lookYaw;
        in.pitch = lookPitch;
        boolean ui = buyOpen || menus;
        in.jump = !menus && (kJump || latchJump);
        in.crouch = !menus && kCrouch;
        in.sprint = !menus && kSprint;
        in.fire = !ui && (kFire || latchFire);
        in.firePressed = !ui && latchFire;
        in.aim = !ui && kAim;
        in.aimPressed = !ui && latchAim;
        in.reload = !ui && latchReload;
        in.use = !menus && (kUse || latchUse);
        in.drop = !ui && latchDrop;
        in.selectSlot = ui ? -1 : latchSlot;
        in.nextGrenade = !ui && latchNade;
        latchJump = latchFire = latchAim = latchReload = latchUse = latchDrop = latchNade = false;
        latchSlot = -1;
    }

    // ================================================================== шаг

    public void update(float dt) {
        if (!paused) {
            acc += Math.min(dt, 0.1f);
            int steps = 0;
            while (acc >= Match.DT && steps < 6) {
                snapshot();
                fillInput();
                m.tick();
                handleEvents();
                m.recycleEvents();
                acc -= Match.DT;
                steps++;
            }
            if (steps == 6) acc = 0;
            alpha = acc / Match.DT;
            fx.update(dt);
            renderTime += dt;
            for (int i = 0; i < m.nades.fires.length; i++) {
                var f = m.nades.fires[i];
                if (f != null && f.active) fx.flame(f.x, f.y, f.z, f.radius(), dt);
            }
        }
        hitMarker = Math.max(0, hitMarker - dt * 3.5f);
        hitHead = Math.max(0, hitHead - dt * 3.5f);
        killMarker = Math.max(0, killMarker - dt * 1.6f);
        damageFlash = Math.max(0, damageFlash - dt * 2.2f);
        shake = Math.max(0, shake - dt * 2.5f);
        swayYaw *= Math.max(0, 1 - dt * 10);
        swayPitch *= Math.max(0, 1 - dt * 10);
        vmSwayX += (MathUtil.clamp(-swayYaw * 0.35f, -0.05f, 0.05f) - vmSwayX) * Math.min(1, dt * 12);
        vmSwayY += (MathUtil.clamp(swayPitch * 0.35f, -0.04f, 0.04f) - vmSwayY) * Math.min(1, dt * 12);
        damageDirs.removeIf(d -> m.time - d[0] > 1.6f);
        moneyPops.removeIf(d -> m.time - d[0] > 2.2f);
        while (feed.size() > 6 || (!feed.isEmpty() && m.time - feed.get(0).time() > 8f)) feed.remove(0);
        updateSpectator(dt);
        if (m.over()) {
            if (overAt < 0) overAt = renderTime;
            if (!finished && renderTime - overAt > 4f) finish();
        }
    }

    private void snapshot() {
        for (Player p : m.players) {
            px[p.id] = p.x;
            py[p.id] = p.y;
            pz[p.id] = p.z;
        }
    }

    /** Интерполированная позиция игрока для отрисовки. */
    public float ix(Player p) { return MathUtil.lerp(px[p.id], p.x, alpha); }
    public float iy(Player p) { return MathUtil.lerp(py[p.id], p.y, alpha); }
    public float iz(Player p) { return MathUtil.lerp(pz[p.id], p.z, alpha); }

    // ================================================================== события

    private float vol() {
        return app.settings.sfx;
    }

    private void sound(String name, float x, float y, float z, float v, float pitch) {
        app.platform.sounds().play(name, x, y, z, v * vol(), pitch, false);
    }

    private void ui(String name, float v) {
        app.platform.sounds().play(name, 0, 0, 0, v * vol(), 1f, true);
    }

    private boolean isMe(int id) {
        return human != null && id == human.id;
    }

    /** Чей взгляд сейчас на экране (сам игрок или наблюдаемый). */
    public Player viewer() {
        if (human != null && human.alive) return human;
        Player s = m.byId(spectate);
        return s != null && s.alive ? s : human;
    }

    private boolean friendly(Player p) {
        return human != null && p != null && p.squad == human.squad && m.cfg.mode != Mode.FFA;
    }

    private void handleEvents() {
        for (GameEvent e : m.events) {
            Player p = m.byId(e.player);
            switch (e.type) {
                case SHOT -> {
                    String s = gunSound(e.weapon);
                    float pitch = 0.96f + rng.nextFloat() * 0.08f;
                    if (isMe(e.player)) ui(s, 0.85f);
                    else sound(s, e.x, e.y, e.z, 1f, pitch);
                    if (p != null && !isMe(e.player)) {
                        float[] mz = SceneBuilder.thirdPersonMuzzle(p, e.weapon);
                        fx.muzzle(mz[0], mz[1], mz[2], 1f);
                    }
                }
                case TRACER -> {
                    boolean own = isMe(e.player);
                    if (own) {
                        if (rng.nextFloat() < 0.5f) {
                            float[] s = SceneBuilder.viewMuzzleWorld(this);
                            fx.tracer(s[0], s[1], s[2], e.x2, e.y2, e.z2, true);
                        }
                    } else if (rng.nextFloat() < 0.6f && p != null) {
                        float[] s = SceneBuilder.thirdPersonMuzzle(p, e.weapon);
                        fx.tracer(s[0], s[1], s[2], e.x2, e.y2, e.z2, false);
                    }
                }
                case HIT -> {
                    if (p != null) fx.fluff(e.x, e.y, e.z, AnimalModel.furColor(p, 0), e.b == Combat.HEAD);
                    sound("hit", e.x, e.y, e.z, 0.7f, 0.9f + rng.nextFloat() * 0.2f);
                    if (isMe(e.other)) {
                        hitMarker = 1;
                        if (e.b == Combat.HEAD) hitHead = 1;
                    }
                    if (isMe(e.player)) {
                        damageFlash = Math.min(1, damageFlash + e.a / 60f + 0.2f);
                        damageDirs.add(new float[]{m.time, e.f});
                        ui("hurt", 0.6f);
                        shake = Math.min(1, shake + 0.25f);
                    }
                }
                case ARMOR_HIT -> sound("armor", e.x, e.y, e.z, 0.5f, 1f);
                case HEADSHOT_DING -> {
                    if (isMe(e.player)) ui("headshot", 0.7f);
                    else sound("headshot", e.x, e.y, e.z, 0.6f, 1f);
                }
                case KILL -> onKill(e);
                case FOOTSTEP -> {
                    String surf = Material.Step.values()[Math.max(0, Math.min(4, e.a))].name().toLowerCase();
                    float v = isMe(e.player) ? 0.35f : 0.25f + e.f * 0.9f;
                    sound("step_" + surf + rng.nextInt(3), e.x, e.y, e.z, v, 0.9f + rng.nextFloat() * 0.2f);
                    if (e.f > 0.8f && surf.equals("sand") && !isMe(e.player)) fx.puff(e.x, e.y + 0.05f, e.z, 0xE6D2A8, 0.12f, 0.35f);
                }
                case LAND -> {
                    sound("land", e.x, e.y, e.z, Math.min(1f, 0.3f + e.f * 0.25f), 1f);
                    fx.puff(e.x, e.y + 0.05f, e.z, 0xE6D2A8, 0.2f, 0.4f);
                    if (isMe(e.player)) shake = Math.min(1, shake + Math.min(0.4f, e.f * 0.1f));
                }
                case JUMP -> sound("jump", e.x, e.y, e.z, 0.35f, 1f);
                case RELOAD -> {
                    String s = e.weapon != null && e.weapon.cat == Weapon.Category.SHOTGUN ? "shell" : "reload";
                    if (isMe(e.player)) ui(s, 0.7f);
                    else sound(s, e.x, e.y, e.z, 0.6f, 1f);
                }
                case DRY -> {
                    if (isMe(e.player)) ui("dry", 0.6f);
                }
                case SWITCH -> {
                    if (isMe(e.player)) ui(e.a == 2 ? "zoom" : "draw", 0.5f);
                }
                case KNIFE_SWING -> sound("knife", e.x, e.y, e.z, 0.6f, 0.9f + rng.nextFloat() * 0.2f);
                case IMPACT -> {
                    float[] n = e.data instanceof float[] arr ? arr : new float[]{0, 1, 0};
                    fx.impact(e.x, e.y, e.z, n[0], n[1], n[2], e.a);
                    Material mat = Material.values()[Math.max(0, Math.min(Material.values().length - 1, e.a))];
                    String s = mat.step == Material.Step.METAL ? "impact_metal" : mat.step == Material.Step.WOOD ? "impact_wood"
                            : mat.step == Material.Step.SAND ? "impact_sand" : "impact_stone";
                    if (MathUtil.dist2(e.x, e.z, camX, camZ) < 35) sound(s, e.x, e.y, e.z, 0.45f, 0.9f + rng.nextFloat() * 0.2f);
                }
                case GRENADE_THROW -> sound("throw", e.x, e.y, e.z, 0.6f, 1f);
                case GRENADE_BOUNCE -> sound("bounce", e.x, e.y, e.z, 0.5f, 0.9f + rng.nextFloat() * 0.2f);
                case HE_BLAST -> {
                    fx.explosion(e.x, e.y, e.z);
                    sound("he", e.x, e.y, e.z, 1f, 1f);
                    nearShake(e.x, e.y, e.z, 14, 0.8f);
                }
                case FLASH_POP -> {
                    fx.flashPop(e.x, e.y, e.z);
                    sound("flash", e.x, e.y, e.z, 1f, 1f);
                }
                case SMOKE_POP -> sound("smoke", e.x, e.y, e.z, 0.8f, 1f);
                case FIRE_START -> sound("fire", e.x, e.y, e.z, 0.8f, 1f);
                case BOMB_BEEP -> sound("beep", e.x, e.y, e.z, 0.7f, e.f < 10 ? 1.15f : 1f);
                case BOMB_PLANT_START -> sound("plant", e.x, e.y, e.z, 0.6f, 1f);
                case BOMB_PLANTED -> {
                    ui("planted", 0.8f);
                    showBanner(tr("Бомба заложена", "Bomb has been planted") + " — " + (char) e.a, tr("40 секунд до взрыва", "40 seconds to detonation"), Widgets_RED);
                    if (isMe(e.player)) app.profile.plants++;
                }
                case BOMB_DEFUSE_START -> sound("defuse", e.x, e.y, e.z, 0.6f, 1f);
                case BOMB_DEFUSED -> {
                    ui("defused", 0.8f);
                    if (isMe(e.player)) app.profile.defuses++;
                }
                case BOMB_EXPLODE -> {
                    fx.explosion(e.x, e.y, e.z);
                    fx.explosion(e.x + 1, e.y + 1, e.z - 1);
                    sound("c4boom", e.x, e.y, e.z, 1f, 1f);
                    nearShake(e.x, e.y, e.z, 40, 1f);
                }
                case ROUND_START -> {
                    ui("roundstart", 0.6f);
                    streak = 0;
                    if (m.cfg.mode == Mode.COMPETITIVE) {
                        Team side = human != null ? m.sideOf(human.squad) : Team.T;
                        String goal = side == Team.T ? tr("Заложите бомбу на точке A или B", "Plant the bomb at site A or B")
                                : tr("Защитите точки A и B", "Defend sites A and B");
                        boolean half = m.round == m.halfRound() + 1;
                        showBanner((half ? tr("Смена сторон! ", "Sides switched! ") : "") + tr("Раунд ", "Round ") + m.round, goal,
                                side == Team.T ? Widgets_ACCENT : Widgets_SKY);
                    } else showBanner(m.cfg.mode.name(ru), m.cfg.mode.desc(ru), Widgets_ACCENT);
                }
                case ROUND_END -> onRoundEnd(e);
                case BUY -> {
                    if (isMe(e.player)) ui("buy", 0.6f);
                }
                case PICKUP -> {
                    if (isMe(e.player)) ui("pickup", 0.6f);
                    else sound("pickup", e.x, e.y, e.z, 0.4f, 1f);
                }
                case MONEY -> {
                    if (isMe(e.player)) moneyPops.add(new float[]{m.time, e.a});
                }
                case RESPAWN -> {
                    if (isMe(e.player)) {
                        ui("respawn", 0.6f);
                        lookYaw = human.yaw;
                        lookPitch = 0;
                        spectate = -1;
                    }
                }
                case LEVEL_UP -> {
                    if (isMe(e.player)) {
                        ui("levelup", 0.7f);
                        Weapon next = human.weapon();
                        toast(tr("Новое оружие: ", "New weapon: ") + next.name(ru));
                    }
                }
                default -> {
                }
            }
        }
        // новые сообщения чата/рации
        int fresh = Math.min(bots.chatTotal - chatSeen, bots.chat.size());
        chatSeen = bots.chatTotal;
        for (int i = bots.chat.size() - fresh; i < bots.chat.size(); i++) {
            BotManager.ChatLine c = bots.chat.get(i);
            if (human == null || c.player() == human.id) continue;
            if (c.radio() && c.squad() == human.squad) ui("radio", 0.35f);
            else if (!c.radio()) ui("ui_hover", 0.5f);
        }
    }

    private static final int Widgets_RED = 0xFFE05A4E, Widgets_ACCENT = 0xFFFFB547, Widgets_SKY = 0xFF6CC8FF, Widgets_MINT = 0xFF5BD6A0;

    private void nearShake(float x, float y, float z, float r, float amount) {
        float d = MathUtil.dist(x, y, z, camX, camY, camZ);
        if (d < r) shake = Math.min(1, shake + amount * (1 - d / r));
    }

    private void onKill(GameEvent e) {
        Player v = m.byId(e.player), k = m.byId(e.other);
        boolean wall = false;
        feed.add(new Kill(m.time, k == null ? null : k.name, k == null ? null : k.squad, v.name, v.squad, e.weapon, e.a == 1,
                isMe(e.other), isMe(e.player), wall));
        if (isMe(e.other) && !isMe(e.player)) {
            killMarker = 1;
            ui("kill", 0.7f);
            streak++;
            if (e.weapon != null) app.profile.weaponKills.merge(e.weapon, 1, Integer::sum);
            if (m.cfg.mode == Mode.COMPETITIVE && streak >= 2) {
                String[] ruS = {"", "", "Двойное убийство!", "Тройное убийство!", "Ультра!", "ЭЙС!"};
                String[] enS = {"", "", "Double kill!", "Triple kill!", "Ultra kill!", "ACE!"};
                streakText = (ru ? ruS : enS)[Math.min(5, streak)];
                streakTime = renderTime;
            }
        }
        if (isMe(e.player)) {
            deathCam = 0;
            spectate = -1;
            orbitYaw = human.yaw;
        }
    }

    private void onRoundEnd(GameEvent e) {
        if (e.a < 0) return; // конец матча в TDM/FFA/GG — итоговый экран
        Team winner = Team.values()[e.a];
        Match.EndReason reason = Match.EndReason.values()[Math.max(0, e.b)];
        boolean mine = human != null && m.sideOf(human.squad) == winner;
        String who = winner == Team.T ? tr("Атака победила", "Attackers win") : tr("Защита победила", "Defenders win");
        String why = switch (reason) {
            case BOMB -> tr("Бомба взорвалась", "The bomb exploded");
            case DEFUSE -> tr("Бомба обезврежена", "The bomb has been defused");
            case TIME -> tr("Время вышло", "Time ran out");
            default -> tr("Противник уничтожен", "All enemies eliminated");
        };
        Player mvp = m.mvp;
        if (mvp != null) why += " · MVP: " + mvp.name;
        showBanner(who, why, mine ? Widgets_MINT : Widgets_RED);
        if (human != null) {
            ui(mine ? "win" : "lose", 0.7f);
            app.profile.roundsPlayed++;
            if (mine) app.profile.roundsWon++;
        }
    }

    public void showBanner(String title, String sub, int color) {
        banner = title;
        bannerSub = sub;
        bannerColor = color;
        bannerTime = renderTime;
    }

    public void toast(String s) {
        toast = s;
        toastTime = renderTime;
    }

    String tr(String r, String e) {
        return ru ? r : e;
    }

    public static String gunSound(Weapon w) {
        if (w == null) return "glock";
        return switch (w) {
            case AK -> "ak";
            case M4 -> "m4";
            case FAMAS -> "famas";
            case GALIL -> "galil";
            case MP5 -> "mp5";
            case UMP -> "ump";
            case P90 -> "p90";
            case GLOCK -> "glock";
            case USP -> "usp";
            case DEAGLE -> "deagle";
            case REVOLVER -> "revolver";
            case AWP -> "awp";
            case SCOUT -> "scout";
            case PUMP -> "pump";
            case AUTOSHOT -> "autoshot";
            default -> "glock";
        };
    }

    // ================================================================== команды игрока

    public void radio(Radio r) {
        if (human == null) return;
        bots.humanRadio(human, r);
        ui("radio", 0.4f);
    }

    public void say(String text) {
        if (human == null || text.isBlank()) return;
        bots.humanChat(human, text.trim());
    }

    /** Покупка; ошибку показываем подсказкой. */
    public boolean buy(Weapon w, boolean ammo) {
        if (human == null) return false;
        String err = m.buy(human, w, ammo);
        if (err != null) {
            toast(switch (err) {
                case "buy.money" -> tr("Не хватает денег", "Not enough money");
                case "buy.closed" -> tr("Время закупки вышло", "Buy time is over");
                case "buy.zone" -> tr("Вы не в зоне закупки", "You are not in a buy zone");
                case "buy.team" -> tr("Недоступно вашей команде", "Not available to your team");
                case "buy.full" -> tr("Уже есть", "Already owned");
                case "buy.none" -> tr("Нечего покупать", "Nothing to buy");
                default -> err;
            });
            ui("dry", 0.6f);
            return false;
        }
        return true;
    }

    // ================================================================== наблюдение

    private void updateSpectator(float dt) {
        if (human == null || human.alive) {
            deathCam = 0;
            return;
        }
        deathCam += dt;
        if (deathCam > 2.4f && (spectate < 0 || m.byId(spectate) == null || !m.byId(spectate).alive)) cycleSpectate(1);
    }

    public void cycleSpectate(int dir) {
        List<Player> c = new ArrayList<>();
        for (Player p : m.players) if (p.alive && p != human && (friendly(p) || m.cfg.mode == Mode.FFA || noFriends())) c.add(p);
        if (c.isEmpty()) {
            spectate = -1;
            return;
        }
        int idx = 0;
        for (int i = 0; i < c.size(); i++) if (c.get(i).id == spectate) idx = i + dir;
        Player t = c.get(Math.floorMod(idx, c.size()));
        if (t.id != spectate) orbitYaw = t.yaw;
        spectate = t.id;
    }

    private boolean noFriends() {
        for (Player p : m.players) if (p != human && p.alive && friendly(p)) return false;
        return true;
    }

    // ================================================================== камера

    private final World.Hit camHit = new World.Hit();

    /** Поставить камеру кадра. */
    public void camera(Frame f, float baseFov) {
        f.time = renderTime;
        Player v = viewer();
        if (human == null) {
            freeCam(f);
            return;
        }
        float fov = baseFov;
        if (human.alive) {
            camX = ix(human);
            camY = iy(human) + eyeOffset(human);
            camZ = iz(human);
            camYaw = lookYaw - human.punchYaw * MathUtil.DEG * 0.5f;
            camPitch = lookPitch - human.punchPitch * MathUtil.DEG * 0.5f;
            Weapon w = human.weapon();
            if (human.zoom > 0 && w.scope > 0) fov = human.zoom >= 2 ? (w == Weapon.AWP ? 12 : 16) : 38;
            else if (human.ads) fov = baseFov * 0.8f;
            f.drawViewmodel = !(human.zoom > 0 && w.scope > 0);
            f.flash = human.flashAmount;
        } else if (deathCam < 2.4f || v == human) {
            // камера смерти: поднимается над телом и смотрит на убийцу
            float k = MathUtil.smooth(Math.min(1, deathCam / 1.2f));
            camX = human.x;
            camZ = human.z;
            camY = human.y + 1.5f + k * 1.4f;
            Player killer = m.byId(human.lastAttacker);
            float ty = camYaw, tp = 0.35f;
            if (killer != null && killer != human) {
                ty = MathUtil.yawOf(killer.x - camX, killer.z - camZ);
                tp = MathUtil.pitchOf(killer.x - camX, killer.y + 1.2f - camY, killer.z - camZ);
            }
            camYaw = MathUtil.approachAngle(camYaw, ty, 0.05f + k * 0.1f);
            camPitch += (tp - camPitch) * 0.08f;
            f.drawViewmodel = false;
            f.desat = 0.35f * k;
        } else {
            float tx = ix(v), ty = iy(v) + eyeOffset(v), tz = iz(v);
            if (thirdPerson) {
                float yaw = orbitYaw, pitch = orbitPitch;
                float dx = -MathUtil.dirX(yaw, pitch), dy = -MathUtil.dirY(pitch), dz = -MathUtil.dirZ(yaw, pitch);
                float dist = 2.8f;
                if (m.map.world.raycast(tx, ty, tz, dx, dy, dz, dist + 0.3f, camHit, false)) dist = Math.max(0.4f, camHit.t - 0.3f);
                camX = tx + dx * dist;
                camY = ty + dy * dist;
                camZ = tz + dz * dist;
                camYaw = yaw;
                camPitch = pitch;
                f.drawViewmodel = false;
            } else {
                camX = tx;
                camY = ty;
                camZ = tz;
                camYaw = v.yaw;
                camPitch = v.pitch;
                f.drawViewmodel = true;
            }
        }
        if (shake > 0) {
            float s = shake * shake * 0.03f;
            camYaw += (float) Math.sin(renderTime * 61) * s;
            camPitch += (float) Math.cos(renderTime * 53) * s;
        }
        f.x = camX;
        f.y = camY;
        f.z = camZ;
        f.yaw = camYaw;
        f.pitch = camPitch;
        f.fov = fov;
        f.damage = damageFlash;
    }

    private float eyeOffset(Player p) {
        return Player.EYE + (Player.CROUCH_EYE - Player.EYE) * p.crouch;
    }

    private void freeCam(Frame f) {
        // без игрока (наблюдение за ботами): облёт карты
        float t = renderTime * 0.05f;
        camX = 56 + (float) Math.cos(t) * 40;
        camZ = 60 + (float) Math.sin(t) * 40;
        camY = 24;
        camYaw = MathUtil.yawOf(56 - camX, 60 - camZ);
        camPitch = 0.45f;
        f.x = camX;
        f.y = camY;
        f.z = camZ;
        f.yaw = camYaw;
        f.pitch = camPitch;
        f.drawViewmodel = false;
    }

    // ================================================================== итоги

    private void finish() {
        finished = true;
        Profile pr = app.profile;
        if (human == null) return;
        Team.Squad mine = human.squad;
        int my, their;
        if (m.cfg.mode == Mode.FFA || m.cfg.mode == Mode.GUNGAME) {
            Player top = m.topPlayer();
            my = top == human ? 1 : 0;
            their = top == human ? 0 : 1;
        } else {
            my = mine == Team.Squad.BLUE ? m.scoreBlue : m.scoreRed;
            their = mine == Team.Squad.BLUE ? m.scoreRed : m.scoreBlue;
        }
        resultCode = Integer.compare(my, their);
        float diffK = new float[]{0.8f, 1f, 1.25f, 1.5f}[Math.max(0, Math.min(3, m.cfg.difficulty))];
        xpLines.clear();
        int total = 0;
        total += line(tr("Убийства", "Kills"), human.kills * 20);
        total += line(tr("Помощь", "Assists"), human.assists * 8);
        total += line(tr("В голову", "Headshots"), human.headshots * 6);
        total += line("MVP", human.mvps * 30);
        int base = resultCode > 0 ? 220 : resultCode == 0 ? 120 : 70;
        total += line(resultCode > 0 ? tr("Победа", "Victory") : resultCode == 0 ? tr("Ничья", "Draw") : tr("Участие", "Played"), base);
        int bonus = Math.round(total * (diffK - 1));
        if (bonus != 0) total += line(tr("Сложность ботов", "Bot difficulty"), bonus);
        xpGained = total;
        levelsGained = pr.addXp(total);
        pr.matches++;
        if (resultCode > 0) pr.wins++;
        else if (resultCode < 0) pr.losses++;
        else pr.draws++;
        pr.kills += human.kills;
        pr.deaths += human.deaths;
        pr.assists += human.assists;
        pr.headshots += human.headshots;
        pr.mvps += human.mvps;
        int dmg = 0;
        for (int d : human.damageTo) dmg += d;
        pr.damage += dmg;
        String score = m.cfg.mode == Mode.FFA || m.cfg.mode == Mode.GUNGAME ? human.kills + "" : my + ":" + their;
        pr.history.add(0, new Profile.Entry(System.currentTimeMillis(), m.cfg.mode, resultCode, score, human.kills, human.deaths, total,
                m.cfg.difficulty));
        while (pr.history.size() > 20) pr.history.remove(pr.history.size() - 1);
        app.saveProfile();
        if (levelsGained > 0) ui("levelup", 0.8f);
    }

    private int line(String name, int xp) {
        if (xp != 0) xpLines.add(new String[]{name, (xp > 0 ? "+" : "") + xp});
        return xp;
    }
}
