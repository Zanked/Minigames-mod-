package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.app.ui.Ui;
import com.example.miniconsole.fps.app.ui.Widgets;
import com.example.miniconsole.fps.core.ai.BotSkill;
import com.example.miniconsole.fps.core.anim.AnimalModel;
import com.example.miniconsole.fps.core.anim.GunModels;
import com.example.miniconsole.fps.core.anim.Species;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Weapon;

import java.text.SimpleDateFormat;
import java.util.Date;

import static com.example.miniconsole.fps.app.ui.Widgets.*;

/** Страницы меню: главная, лобби, настройки, коллекция, профиль, загрузка. */
public final class Menus {
    private final App app;
    private final Ui ui;
    private int settingsTab, collectionTab;
    private Weapon selWeapon = Weapon.AK;
    private boolean editingName;
    private float pageAnim;
    private App.Page lastPage;
    private int tip;

    private static final String[][] TIPS = {
            {"Шаги на бегу (Shift) слышны издалека — подходите шагом.", "Running footsteps (Shift) can be heard from afar — walk in."},
            {"Перед стрельбой остановитесь: так пули летят точнее.", "Stop before shooting: bullets are far more accurate."},
            {"Z, X, C — рация: отдавайте ботам команды!", "Z, X, C — radio: give your bots orders!"},
            {"Боты слышат стрельбу и шаги, но не видят сквозь стены.", "Bots hear shots and footsteps but can't see through walls."},
            {"Дымовая граната закрывает обзор и тушит огонь.", "A smoke grenade blocks vision and puts out fires."},
            {"Не хватает денег? Сыграйте эко-раунд и закупитесь в следующем.", "Short on money? Save this round and buy next one."},
            {"Ослепляющую гранату бросайте за угол, а не в себя.", "Throw flashbangs around corners, not at your feet."},
            {"Через тонкие ящики и двери можно простреливать.", "You can shoot through thin crates and doors."},
            {"Напишите в чат «привет» — боты ответят.", "Say hi in chat — the bots will answer."}};

    public Menus(App app) {
        this.app = app;
        this.ui = app.ui;
        tip = (int) (Math.random() * TIPS.length);
    }

    public void onShow() {
        tip = (tip + 1) % TIPS.length;
    }

    private String tr(String r, String e) {
        return app.tr(r, e);
    }

    public void draw(float dt) {
        if (lastPage != app.page) {
            pageAnim = 0;
            lastPage = app.page;
            editingName = false;
        }
        pageAnim = Math.min(1, pageAnim + dt * 4);
        // мягкое затемнение слева для читаемости
        ui.rectH(0, 0, Math.min(760, ui.W * 0.62f), ui.H, 0, 0xC0101420, 0x00101420);
        switch (app.page) {
            case LOADING -> loading();
            case MAIN -> main();
            case PLAY -> lobby();
            case SETTINGS -> settings();
            case COLLECTION -> collection();
            case PROFILE -> profile();
            default -> {
            }
        }
    }

    private float slide() {
        float k = 1 - pageAnim;
        return k * k * 40;
    }

    // ================================================================== загрузка

    private void loading() {
        ui.rect(0, 0, ui.W, ui.H, 0, 0xFF1A2030, 0xFF2A2236);
        logo(ui.W / 2, ui.H * 0.32f, Ui.CENTER);
        float cx = ui.W / 2, cy = ui.H * 0.58f;
        ui.ring(cx, cy, 26, 6, 1f, 0x33FFFFFF);
        float a = (ui.time * 1.4f) % 1f;
        ui.ring(cx, cy, 26, 6, 0.25f + 0.15f * (float) Math.sin(ui.time * 3), ACCENT);
        // вращающийся маркер
        float ang = a * 6.283f;
        ui.circle(cx + (float) Math.sin(ang) * 23, cy - (float) Math.cos(ang) * 23, 4, 0xFFFFFFFF);
        String err = app.loadError();
        if (err != null) {
            ui.textFit(tr("Ошибка загрузки карты: ", "Map loading failed: ") + err, cx, cy + 50, ui.W - 80, 18, RED, Ui.CENTER, false);
            if (button(ui, "exit", tr("Вернуться в Minecraft", "Back to Minecraft"), cx - 150, cy + 90, 300, 48, RED, true)) app.exitToMinecraft();
            return;
        }
        ui.text(tr("Строим город в пустыне…", "Building the desert town…"), cx, cy + 46, 20, SUB, Ui.CENTER, true);
        ui.wrap(TIPS[tip][app.russian ? 0 : 1], cx - 300, ui.H - 90, 600, 16, 22, DIM, Ui.CENTER, false, 2);
    }

    private void logo(float x, float y, int align) {
        String a = tr("ПУШИСТЫЙ", "FLUFFY"), b = tr("СТРАЙК", "STRIKE");
        float s = 58;
        float wa = ui.measure(a + " ", s, true), wb = ui.measure(b, s, true);
        float x0 = align == Ui.CENTER ? x - (wa + wb) / 2 : x;
        ui.textOutline(a, x0, y, s, 0xFFFFFFFF, 0xFF1A1426, Ui.LEFT, true);
        ui.textOutline(b, x0 + wa, y, s, ACCENT, 0xFF1A1426, Ui.LEFT, true);
        // ушки над буквой
        float ex = x0 + wa + wb - 22;
        ui.tri(ex - 14, y + 4, ex - 4, y - 16, ex + 4, y + 4, PINK);
        ui.tri(ex + 2, y + 4, ex + 12, y - 16, ex + 20, y + 4, PINK);
    }

    // ================================================================== главная

    private void main() {
        float x = 56 - slide(), y = 40;
        logo(x, y, Ui.LEFT);
        ui.textFitShadow(tr("Тактические перестрелки 5 на 5 · карта «Оазис»", "Tactical 5v5 shootouts · map \"Oasis\""), x + 2, y + 70, 520, 18, SUB, Ui.LEFT, false);
        float ty = 148, tw = 440, th = 58, gap = 9;
        Settings st = app.settings;
        if (tile(ui, "m-play", tr("Играть", "Play"), tr("Быстрый старт: ", "Quick start: ") + st.mode.name(app.russian) + " · "
                + skillName(st.difficulty), x, ty, tw, th, ACCENT, true)) app.startMatch(st.mode);
        ty += th + gap;
        if (tile(ui, "m-comp", tr("Соревновательный", "Competitive"), Mode.COMPETITIVE.desc(app.russian), x, ty, tw, th, BLUE, true)) {
            st.mode = Mode.COMPETITIVE;
            app.page = App.Page.PLAY;
        }
        ty += th + gap;
        if (tile(ui, "m-casual", tr("Обычный", "Casual"), tr("Командный бой, все против всех, гонка вооружений", "Team deathmatch, free for all, gun game"),
                x, ty, tw, th, MINT, true)) {
            if (st.mode == Mode.COMPETITIVE) st.mode = Mode.TDM;
            app.page = App.Page.PLAY;
        }
        ty += th + gap;
        if (tile(ui, "m-practice", tr("Тренировка с ботами", "Practice with bots"), tr("Лёгкие боты, без счёта — разогрейтесь", "Easy bots, no pressure — warm up"),
                x, ty, tw, th, PINK, true)) {
            st.mode = Mode.TDM;
            st.difficulty = 0;
            app.page = App.Page.PLAY;
        }
        ty += th + gap;
        if (tile(ui, "m-coll", tr("Коллекция", "Collection"), tr("Зверьки, окрасы, аксессуары, раскраски оружия", "Animals, furs, accessories, weapon skins"),
                x, ty, tw, th, LAVENDER, true)) app.page = App.Page.COLLECTION;
        ty += th + gap;
        if (tile(ui, "m-prof", tr("Профиль", "Profile"), tr("Уровень, статистика, история матчей", "Level, stats, match history"), x, ty, tw, th, GOLD, true))
            app.page = App.Page.PROFILE;
        ty += th + gap;
        if (tile(ui, "m-set", tr("Настройки", "Settings"), tr("Управление, графика, звук, интерфейс", "Controls, graphics, sound, interface"), x, ty, tw, th, SKY, true)) {
            app.settingsBack = App.Page.MAIN;
            app.page = App.Page.SETTINGS;
        }
        ty += th + gap + 4;
        if (button(ui, "m-exit", tr("Выйти в Minecraft", "Exit to Minecraft"), x, ty, 220, 42, 0xFF3A4157, true)) app.exitToMinecraft();
        playerCard(ui.W - 340, ui.H - 108, 300);
        ui.wrap(tr("Совет: ", "Tip: ") + TIPS[tip][app.russian ? 0 : 1], ui.W - 440, 34, 400, 15, 20, 0xDDFFFFFF, Ui.RIGHT, false, 2);
    }

    private String skillName(int d) {
        BotSkill s = BotSkill.values()[Math.max(0, Math.min(3, d))];
        return app.russian ? s.ru : s.en;
    }

    private void playerCard(float x, float y, float w) {
        Profile p = app.profile;
        panel(ui, x, y, w, 76);
        ui.circle(x + 38, y + 38, 24, ACCENT);
        ui.text(String.valueOf(p.level), x + 38, y + 26, 22, 0xFF2A2230, Ui.CENTER, true);
        ui.textFit(app.settings.name, x + 74, y + 12, w - 90, 20, TEXT, Ui.LEFT, true);
        ui.textFit(tr("Уровень ", "Level ") + p.level + " · " + p.xp + " / " + Profile.need(p.level) + " XP", x + 74, y + 37, w - 90, 14, SUB, Ui.LEFT, false);
        float k = p.xp / (float) Profile.need(p.level);
        ui.rect(x + 74, y + 58, w - 92, 7, 3.5f, 0x26FFFFFF);
        ui.rect(x + 74, y + 58, Math.max(7, (w - 92) * k), 7, 3.5f, ACCENT);
    }

    // ================================================================== лобби

    private void lobby() {
        Settings st = app.settings;
        float x = 50 - slide(), y = 30, w = 640;
        header(x, y, tr("Новая игра", "New game"), tr("Карта «Оазис» · вы + боты", "Map \"Oasis\" · you + bots"));
        y += 78;
        // режимы
        Mode[] modes = Mode.values();
        int[] colors = {BLUE, MINT, PINK, LAVENDER};
        float cw = (w - 12) / 2, ch = 78;
        for (int i = 0; i < modes.length; i++) {
            float bx = x + (i % 2) * (cw + 12), by = y + (i / 2) * (ch + 10);
            boolean sel = st.mode == modes[i];
            boolean hov = ui.hover(bx, by, cw, ch);
            if (hov) ui.markHover("mode" + i);
            float t = ui.anim("mode" + i, sel ? 1 : hov ? 0.5f : 0, 12);
            ui.shadow(bx, by + 4, cw, ch, R, 12, 0x66000000);
            ui.rect(bx, by, cw, ch, R, Ui.mix(PANEL2, Ui.darken(colors[i], 0.35f), t), Ui.mix(PANEL, Ui.darken(colors[i], 0.5f), t));
            if (sel) ui.outline(bx, by, cw, ch, R, 2.5f, colors[i]);
            ui.rect(bx + 14, by + 16, 6, ch - 32, 3, colors[i]);
            ui.textFit(modes[i].name(app.russian), bx + 32, by + 13, cw - 46, 20, TEXT, Ui.LEFT, true);
            ui.wrap(modes[i].desc(app.russian), bx + 32, by + 39, cw - 46, 14, 17, SUB, Ui.LEFT, false, 2);
            if (hov && ui.clicked[0] && !sel) {
                st.mode = modes[i];
                ui.clickSound = true;
            }
        }
        y += 2 * (ch + 10) + 8;
        panel(ui, x, y, w, 300);
        float ix = x + 22, iw = w - 44, iy = y + 16;
        String[] skills = new String[4];
        for (int i = 0; i < 4; i++) skills[i] = app.russian ? BotSkill.values()[i].ru : BotSkill.values()[i].en;
        st.difficulty = segments(ui, "diff", tr("Сложность ботов", "Bot difficulty"), skills, st.difficulty, ix, iy, iw);
        iy += 70;
        String[] diffDesc = {
                tr("Медленно реагируют, мажут, редко бросают гранаты.", "Slow reactions, miss a lot, rarely use grenades."),
                tr("Играют по плану, иногда раскидывают гранаты, разменивают.", "Follow a plan, use some grenades, trade kills."),
                tr("Быстрая реакция, контроль отдачи, финты и ротации.", "Fast reactions, recoil control, fakes and rotations."),
                tr("Почти как люди: префайры, раскидки, тайминги и обходы.", "Near-human: prefires, lineups, timings and flanks.")};
        ui.textFit(diffDesc[st.difficulty], ix, iy - 4, iw, 14, DIM, Ui.LEFT, false);
        iy += 20;
        boolean teams = st.mode.teams();
        if (teams) {
            st.team = segments(ui, "team", tr("Ваша команда", "Your team"), new String[]{tr("Синие", "Blue"), tr("Красные", "Red")}, st.team,
                    ix, iy, iw * 0.48f);
            if (st.mode == Mode.COMPETITIVE) {
                int side = segments(ui, "side", tr("Первая половина", "First half"), new String[]{tr("Атака", "Attack"), tr("Защита", "Defense")},
                        (st.blueAttack ^ st.team == 1) ? 0 : 1, ix + iw * 0.52f, iy, iw * 0.48f);
                st.blueAttack = (side == 0) ^ st.team == 1;
            }
            iy += 72;
            st.allies = stepper(ui, "allies", tr("Боты в вашей команде", "Bots on your team"), String.valueOf(st.allies), st.allies, 0, 4, ix, iy, iw);
            iy += 44;
            st.enemies = stepper(ui, "enemies", tr("Боты-противники", "Enemy bots"), String.valueOf(st.enemies), st.enemies, 1, 5, ix, iy, iw);
            iy += 44;
        } else {
            int total = st.allies + st.enemies;
            int nt = stepper(ui, "ffa", tr("Количество ботов", "Number of bots"), String.valueOf(total), total, 1, 9, ix, iy, iw);
            if (nt != total) {
                st.enemies = Math.min(5, Math.max(1, nt - st.allies));
                st.allies = Math.max(0, Math.min(4, nt - st.enemies));
            }
            iy += 116;
        }
        if (st.mode == Mode.COMPETITIVE) {
            int[] opts = {5, 9, 13};
            int idx = st.rounds <= 5 ? 0 : st.rounds <= 9 ? 1 : 2;
            idx = segments(ui, "rounds", null, new String[]{tr("до 5 побед", "first to 5"), tr("до 9 побед", "first to 9"), tr("до 13 побед", "first to 13")},
                    idx, ix, iy, iw);
            st.rounds = opts[idx];
        }
        float by = y + 312;
        if (button(ui, "l-back", tr("Назад", "Back"), x, by, 150, 52, 0xFF3A4157, true)) {
            app.saveSettings();
            app.page = App.Page.MAIN;
        }
        if (button(ui, "l-start", tr("Начать матч", "Start match"), x + 166, by, w - 166, 52, ACCENT, true)) {
            app.saveSettings();
            app.startMatch(st.mode);
        }
        // сводка справа
        float rx = ui.W - 330, ry = 40;
        panel(ui, rx, ry, 290, 150);
        ui.text(tr("Состав", "Lineup"), rx + 18, ry + 14, 18, TEXT, Ui.LEFT, true);
        String mine = teams ? (st.team == 0 ? tr("Синие", "Blue") : tr("Красные", "Red")) : tr("Все против всех", "Free for all");
        ui.textFit(mine + (teams ? ": " + tr("вы + ", "you + ") + st.allies : ""), rx + 18, ry + 46, 254, 16, st.team == 0 || !teams ? SKY : RED, Ui.LEFT, true);
        if (teams) ui.textFit(tr("Противники: ", "Enemies: ") + st.enemies, rx + 18, ry + 72, 254, 16, st.team == 0 ? RED : SKY, Ui.LEFT, true);
        else ui.textFit(tr("Соперников: ", "Opponents: ") + (st.allies + st.enemies), rx + 18, ry + 72, 254, 16, SUB, Ui.LEFT, true);
        ui.wrap(tr("Команды ботам: Z — приказы, X — ответы, C — тактика. Чат — T.", "Bot orders: Z — commands, X — replies, C — tactics. Chat — T."),
                rx + 18, ry + 100, 254, 14, 18, DIM, Ui.LEFT, false, 2);
    }

    private void header(float x, float y, String title, String sub) {
        ui.textOutline(title, x, y, 38, TEXT, 0xFF151020, Ui.LEFT, true);
        ui.textFitShadow(sub, x + 2, y + 46, 560, 16, SUB, Ui.LEFT, false);
    }

    // ================================================================== настройки

    private void settings() {
        Settings st = app.settings;
        float x = 50 - slide(), y = 30, w = 660;
        header(x, y, tr("Настройки", "Settings"), tr("Изменения применяются сразу", "Changes apply immediately"));
        y += 80;
        panel(ui, x, y, w, 500);
        settingsTab = tabs(ui, "stabs", new String[]{tr("Управление", "Controls"), tr("Графика", "Graphics"), tr("Звук", "Sound"),
                tr("Интерфейс", "Interface")}, settingsTab, x + 10, y + 8, w - 20);
        float ix = x + 28, iw = w - 56, iy = y + 66;
        switch (settingsTab) {
            case 0 -> {
                st.sensitivity = slider(ui, "sens", tr("Чувствительность мыши", "Mouse sensitivity"), String.format("%.2f", st.sensitivity),
                        st.sensitivity, 0.1f, 5f, ix, iy, iw);
                iy += 56;
                st.fov = Math.round(slider(ui, "fov", tr("Поле зрения", "Field of view"), Math.round(st.fov) + "°", st.fov, 65, 105, ix, iy, iw));
                iy += 56;
                st.invertY = toggle(ui, "inv", tr("Инвертировать мышь по вертикали", "Invert mouse Y"), st.invertY, ix, iy, iw);
                iy += 52;
                String[][] keys = {
                        {"WASD", tr("движение", "move")}, {"Shift", tr("бег", "run")}, {"Ctrl", tr("присесть", "crouch")},
                        {"Space", tr("прыжок", "jump")}, {tr("ЛКМ", "LMB"), tr("огонь", "fire")}, {tr("ПКМ", "RMB"), tr("прицел", "aim")},
                        {"R", tr("перезарядка", "reload")}, {"G", tr("выбросить", "drop")}, {"B", tr("магазин", "buy menu")},
                        {"E", tr("действие/подобрать", "use/pick up")}, {"1-5, Q", tr("оружие", "weapons")}, {"Tab", tr("счёт", "scoreboard")},
                        {"Z X C", tr("рация", "radio")}, {"T", tr("чат", "chat")}, {"Esc", tr("пауза", "pause")}, {"F1", tr("скрыть HUD", "hide HUD")}};
                float colW = iw / 2;
                for (int i = 0; i < keys.length; i++) {
                    float kx = ix + (i % 2) * colW, ky = iy + (i / 2) * 30;
                    float kw = Math.max(34, ui.measure(keys[i][0], 14, true) + 18);
                    ui.rect(kx, ky, kw, 24, 6, 0x30FFFFFF);
                    ui.text(keys[i][0], kx + kw / 2, ky + 4, 14, TEXT, Ui.CENTER, true);
                    ui.textFit(keys[i][1], kx + kw + 10, ky + 4, colW - kw - 20, 14, SUB, Ui.LEFT, false);
                }
            }
            case 1 -> {
                int p = segments(ui, "preset", tr("Качество", "Quality"), new String[]{tr("Низкое", "Low"), tr("Среднее", "Medium"), tr("Высокое", "High"),
                        tr("Ультра", "Ultra"), tr("Своё", "Custom")}, st.preset, ix, iy, iw);
                if (p != st.preset) st.applyPreset(p);
                iy += 74;
                int sh = segments(ui, "shadows", tr("Тени", "Shadows"), new String[]{tr("Выкл", "Off"), tr("Мягкие", "Soft"), tr("Чёткие", "Sharp")},
                        st.shadows, ix, iy, iw);
                if (sh != st.shadows) {
                    st.shadows = sh;
                    st.preset = 4;
                }
                iy += 74;
                float rs = slider(ui, "rscale", tr("Разрешение 3D", "3D resolution"), Math.round(st.renderScale * 100) + "%", st.renderScale, 0.5f, 1.5f, ix, iy, iw);
                rs = Math.round(rs * 20) / 20f;
                if (rs != st.renderScale) {
                    st.renderScale = rs;
                    st.preset = 4;
                }
                iy += 56;
                boolean fx = toggle(ui, "fxaa", tr("Сглаживание (FXAA)", "Anti-aliasing (FXAA)"), st.fxaa, ix, iy, iw);
                if (fx != st.fxaa) {
                    st.fxaa = fx;
                    st.preset = 4;
                }
                iy += 44;
                boolean pt = toggle(ui, "parts", tr("Частицы и пылинки", "Particles and dust"), st.particles, ix, iy, iw);
                if (pt != st.particles) {
                    st.particles = pt;
                    st.preset = 4;
                }
                iy += 44;
                st.showFps = toggle(ui, "fps", tr("Показывать FPS", "Show FPS"), st.showFps, ix, iy, iw);
                iy += 48;
                ui.textFit(tr("Сейчас: ", "Now: ") + Math.round(app.fps) + " FPS", ix, iy, iw, 15, DIM, Ui.LEFT, false);
            }
            case 2 -> {
                st.master = slider(ui, "master", tr("Общая громкость", "Master volume"), Math.round(st.master * 100) + "%", st.master, 0, 1, ix, iy, iw);
                iy += 56;
                st.sfx = slider(ui, "sfx", tr("Эффекты и выстрелы", "Effects and gunfire"), Math.round(st.sfx * 100) + "%", st.sfx, 0, 1, ix, iy, iw);
                iy += 56;
                float amb = slider(ui, "amb", tr("Окружение (ветер, птицы)", "Ambience (wind, birds)"), Math.round(st.ambient * 100) + "%", st.ambient, 0, 1, ix, iy, iw);
                if (amb != st.ambient) {
                    st.ambient = amb;
                    app.platform.sounds().ambient("ambient", st.ambient * st.master * 0.6f);
                }
                iy += 56;
                ui.wrap(tr("Шаги и выстрелы звучат с той стороны, откуда идут: играйте в наушниках.",
                        "Footsteps and shots come from their real direction: headphones recommended."), ix, iy, iw, 15, 20, DIM, Ui.LEFT, false, 3);
                app.platform.sounds().setMasterVolume(st.master);
            }
            default -> {
                int lang = segments(ui, "lang", tr("Язык", "Language"), new String[]{tr("Как в Minecraft", "Like Minecraft"), "Русский", "English"},
                        st.language, ix, iy, iw);
                if (lang != st.language) {
                    st.language = lang;
                    app.updateLanguage();
                }
                iy += 74;
                ui.text(tr("Прицел", "Crosshair"), ix, iy, 17, TEXT, Ui.LEFT, false);
                for (int i = 0; i < Settings.CROSS_COLORS.length; i++) {
                    float sx = ix + 130 + i * 44, sy = iy - 6;
                    boolean hov = ui.hover(sx, sy, 34, 34);
                    if (hov) ui.markHover("cc" + i);
                    ui.rect(sx, sy, 34, 34, 9, Settings.CROSS_COLORS[i]);
                    if (st.crossColor == i) ui.outline(sx - 3, sy - 3, 40, 40, 11, 2.5f, 0xFFFFFFFF);
                    if (hov && ui.clicked[0]) {
                        st.crossColor = i;
                        ui.clickSound = true;
                    }
                }
                // превью прицела
                float pcx = ix + iw - 40, pcy = iy + 10;
                ui.rect(pcx - 34, pcy - 30, 68, 60, 10, 0x40000000);
                Hud.crosshair(ui, pcx, pcy, st, 0);
                iy += 44;
                st.crossSize = slider(ui, "csize", tr("Размер прицела", "Crosshair size"), Math.round(st.crossSize * 100) + "%", st.crossSize, 0.5f, 2f, ix, iy, iw);
                iy += 56;
                st.crossGap = slider(ui, "cgap", tr("Зазор прицела", "Crosshair gap"), Math.round(st.crossGap * 100) + "%", st.crossGap, 0f, 3f, ix, iy, iw);
                iy += 54;
                st.crossDot = toggle(ui, "cdot", tr("Точка в центре", "Center dot"), st.crossDot, ix, iy, iw);
                iy += 42;
                st.botChat = toggle(ui, "bchat", tr("Сообщения ботов в чате", "Bot messages in chat"), st.botChat, ix, iy, iw);
            }
        }
        if (button(ui, "s-back", tr("Готово", "Done"), x, y + 512, 200, 50, ACCENT, true)) {
            app.saveSettings();
            app.page = app.settingsBack;
        }
    }

    // ================================================================== коллекция

    private void collection() {
        Settings st = app.settings;
        Profile pr = app.profile;
        float x = 50 - slide(), y = 30, w = 620;
        header(x, y, tr("Коллекция", "Collection"), tr("Украшения открываются с уровнями · ваш уровень: ", "Cosmetics unlock with levels · your level: ") + pr.level);
        y += 80;
        panel(ui, x, y, w, 520);
        collectionTab = tabs(ui, "ctabs", new String[]{tr("Зверёк", "Animal"), tr("Оружие", "Weapons")}, collectionTab, x + 10, y + 8, w - 20);
        float ix = x + 24, iw = w - 48, iy = y + 64;
        if (collectionTab == 0) {
            ui.text(tr("Вид", "Species"), ix, iy, 16, SUB, Ui.LEFT, true);
            iy += 26;
            Species[] sp = Species.values();
            float bw = (iw - 4 * 8) / 5;
            for (int i = 0; i < sp.length; i++) {
                float bx = ix + i * (bw + 8);
                boolean sel = st.species == sp[i];
                boolean hov = ui.hover(bx, iy, bw, 74);
                if (hov) ui.markHover("sp" + i);
                float t = ui.anim("sp" + i, sel ? 1 : hov ? 0.5f : 0, 12);
                ui.rect(bx, iy, bw, 74, 12, Ui.mix(0x22FFFFFF, 0x44FFFFFF, t));
                if (sel) ui.outline(bx, iy, bw, 74, 12, 2.5f, ACCENT);
                int fur = sp[i].furs[Math.min(st.fur, sp[i].furs.length - 1)][0];
                ui.circle(bx + bw / 2, iy + 28, 17, 0xFF000000 | fur);
                ui.circle(bx + bw / 2 - 6, iy + 25, 2.5f, 0xFF2A2224);
                ui.circle(bx + bw / 2 + 6, iy + 25, 2.5f, 0xFF2A2224);
                ui.textFit(sp[i].name(app.russian), bx + bw / 2, iy + 50, bw - 8, 15, TEXT, Ui.CENTER, true);
                if (hov && ui.clicked[0] && !sel) {
                    st.species = sp[i];
                    ui.clickSound = true;
                }
            }
            iy += 92;
            ui.text(tr("Окрас", "Fur"), ix, iy, 16, SUB, Ui.LEFT, true);
            iy += 26;
            for (int i = 0; i < 4; i++) {
                float bx = ix + i * 70;
                int[] c = st.species.furs[i];
                boolean open = pr.furOpen(i), sel = st.fur == i;
                boolean hov = ui.hover(bx, iy, 58, 58);
                if (hov) ui.markHover("fur" + i);
                ui.rect(bx, iy, 58, 58, 14, 0xFF000000 | c[0], 0xFF000000 | c[2]);
                ui.circle(bx + 29, iy + 34, 11, 0xFF000000 | c[1]);
                if (!open) {
                    ui.rect(bx, iy, 58, 58, 14, 0x99000000);
                    lock(ui, bx + 29, iy + 26, 18, 0xFFFFFFFF);
                    ui.text(tr("ур. ", "lv ") + Profile.FUR_LEVEL[i], bx + 29, iy + 40, 12, 0xFFFFFFFF, Ui.CENTER, true);
                }
                if (sel) ui.outline(bx - 3, iy - 3, 64, 64, 16, 2.5f, ACCENT);
                if (hov && ui.clicked[0] && open && !sel) {
                    st.fur = i;
                    ui.clickSound = true;
                }
            }
            iy += 78;
            ui.text(tr("Аксессуар", "Accessory"), ix, iy, 16, SUB, Ui.LEFT, true);
            iy += 26;
            String[] acc = app.russian ? AnimalModel.ACCESSORIES_RU : AnimalModel.ACCESSORIES_EN;
            float aw = (iw - 5 * 8) / 6;
            for (int i = 0; i < acc.length; i++) {
                float bx = ix + i * (aw + 8);
                boolean open = pr.accessoryOpen(i), sel = st.accessory == i;
                boolean hov = ui.hover(bx, iy, aw, 50);
                if (hov) ui.markHover("acc" + i);
                ui.rect(bx, iy, aw, 50, 12, sel ? 0x55FFB547 : hov ? 0x44FFFFFF : 0x22FFFFFF);
                if (sel) ui.outline(bx, iy, aw, 50, 12, 2.5f, ACCENT);
                ui.textFit(acc[i], bx + aw / 2, iy + (open ? 16 : 8), aw - 8, 15, open ? TEXT : DIM, Ui.CENTER, true);
                if (!open) ui.text(tr("ур. ", "lv ") + Profile.ACCESSORY_LEVEL[i], bx + aw / 2, iy + 28, 12, DIM, Ui.CENTER, false);
                if (hov && ui.clicked[0] && open && !sel) {
                    st.accessory = i;
                    ui.clickSound = true;
                }
            }
            iy += 70;
            ui.wrap(tr("Внешний вид не даёт преимуществ: у всех зверьков одинаковый размер и хитбоксы.",
                    "Looks give no advantage: all animals share the same size and hitboxes."), ix, iy, iw, 14, 19, DIM, Ui.LEFT, false, 2);
            // сам зверёк — на фоне справа (камера подлетает к нему)
            float px = ui.W * 0.79f, py = ui.H - 92;
            float tw = Math.min(380, ui.W * 0.36f);
            ui.rect(px - tw / 2, py, tw, 44, 12, 0xB0161B28);
            ui.textFit(st.species.name(app.russian) + " · " + acc[st.accessory], px, py + 11, tw - 24, 19, TEXT, Ui.CENTER, true);
        } else {
            // список оружия
            Weapon[] list = {Weapon.GLOCK, Weapon.USP, Weapon.DEAGLE, Weapon.REVOLVER, Weapon.MP5, Weapon.UMP, Weapon.P90, Weapon.AK,
                    Weapon.M4, Weapon.FAMAS, Weapon.GALIL, Weapon.AWP, Weapon.SCOUT, Weapon.PUMP, Weapon.AUTOSHOT, Weapon.KNIFE};
            float bw = (iw - 3 * 8) / 4, bh = 52;
            for (int i = 0; i < list.length; i++) {
                float bx = ix + (i % 4) * (bw + 8), by = iy + (i / 4) * (bh + 8);
                boolean sel = selWeapon == list[i];
                boolean hov = ui.hover(bx, by, bw, bh);
                if (hov) ui.markHover("cw" + i);
                ui.rect(bx, by, bw, bh, 10, sel ? 0x55FFB547 : hov ? 0x40FFFFFF : 0x20FFFFFF);
                if (sel) ui.outline(bx, by, bw, bh, 10, 2, ACCENT);
                float[] ic = app.platform.icons().weapon(list[i], st.skin(list[i]));
                if (ic != null) iconFit(ic, bx + 8, by + 4, bw - 16, bh - 22);
                ui.textFit(list[i].name(app.russian), bx + bw / 2, by + bh - 18, bw - 10, 13, TEXT, Ui.CENTER, true);
                if (hov && ui.clicked[0] && !sel) {
                    selWeapon = list[i];
                    ui.clickSound = true;
                }
            }
            iy += 4 * (bh + 8) + 10;
            ui.text(tr("Раскраска: ", "Skin: ") + selWeapon.name(app.russian), ix, iy, 16, SUB, Ui.LEFT, true);
            iy += 26;
            float sw = (iw - 7 * 8) / 8;
            for (int i = 0; i < GunModels.SKINS.length; i++) {
                GunModels.Skin sk = GunModels.SKINS[i];
                float bx = ix + i * (sw + 8);
                boolean open = pr.skinOpen(i), sel = st.skin(selWeapon) == i;
                boolean hov = ui.hover(bx, iy, sw, sw);
                if (hov) ui.markHover("sk" + i);
                int c1 = sk.body() < 0 ? 0xFF3B3F45 : 0xFF000000 | sk.body(), c2 = sk.accent() < 0 ? 0xFF9C6A40 : 0xFF000000 | sk.accent();
                ui.rect(bx, iy, sw, sw, 12, c1, c2);
                if (!open) {
                    ui.rect(bx, iy, sw, sw, 12, 0x99000000);
                    lock(ui, bx + sw / 2, iy + sw / 2 - 6, 15, 0xFFFFFFFF);
                    ui.text(tr("ур.", "lv") + Profile.SKIN_LEVEL[i], bx + sw / 2, iy + sw / 2 + 7, 11, 0xFFFFFFFF, Ui.CENTER, true);
                }
                if (sel) ui.outline(bx - 3, iy - 3, sw + 6, sw + 6, 14, 2.5f, ACCENT);
                if (hov && ui.clicked[0] && open && !sel) {
                    st.skins.put(selWeapon, i);
                    ui.clickSound = true;
                }
            }
            iy += sw + 8;
            GunModels.Skin cur = GunModels.SKINS[st.skin(selWeapon)];
            ui.textFit(app.russian ? cur.ru() : cur.en(), ix, iy, iw, 15, TEXT, Ui.LEFT, true);
            // превью оружия
            float px = ui.W - 440, py = 90, pw = 400, ph = 300;
            panel(ui, px, py, pw, ph + 170, 0x90202638);
            float[] img = app.platform.icons().preview(1, null, selWeapon, st.skin(selWeapon), app.time * 0.5f, Math.round(pw * ui.scale), Math.round(ph * ui.scale));
            if (img != null) ui.image((int) img[0], px, py, pw, ph, img[1], img[2], img[3], img[4], 0xFFFFFFFF);
            weaponStats(selWeapon, px + 24, py + ph + 6, pw - 48);
        }
        if (button(ui, "c-back", tr("Готово", "Done"), x, y + 532, 200, 50, ACCENT, true)) {
            app.saveSettings();
            app.page = App.Page.MAIN;
        }
    }

    /** Иконка с сохранением пропорций в прямоугольнике. */
    void iconFit(float[] ic, float x, float y, float w, float h) {
        float aspect = ic[5];
        float iw = w, ih = w / aspect;
        if (ih > h) {
            ih = h;
            iw = h * aspect;
        }
        ui.image((int) ic[0], x + (w - iw) / 2, y + (h - ih) / 2, iw, ih, ic[1], ic[2], ic[3], ic[4], 0xFFFFFFFF);
    }

    void weaponStats(Weapon w, float x, float y, float width) {
        if (!w.gun()) {
            ui.wrap(tr("Нож: бесшумен, быстрее бегать. Удар в спину — смертелен.", "Knife: silent, lets you run faster. A backstab is lethal."),
                    x, y + 10, width, 15, 20, SUB, Ui.LEFT, false, 4);
            return;
        }
        float rpm = 60f / w.interval;
        Widgets.bar(ui, tr("Урон", "Damage"), w.damage * w.pellets / 120f, x, y, width, RED);
        Widgets.bar(ui, tr("Скорострельность", "Fire rate"), rpm / 900f, x, y + 22, width, ACCENT);
        Widgets.bar(ui, tr("Точность", "Accuracy"), 1 - Math.min(1, w.spread * 18), x, y + 44, width, MINT);
        Widgets.bar(ui, tr("Отдача", "Recoil"), Math.min(1, w.recoilUp / 6f), x, y + 66, width, PINK);
        Widgets.bar(ui, tr("Подвижность", "Mobility"), (w.speed - 4.5f) / 1.8f, x, y + 88, width, SKY);
        Widgets.bar(ui, tr("Пробитие брони", "Armor pen."), w.armorPen, x, y + 110, width, LAVENDER);
        ui.textFit("$" + w.price + " · " + w.mag + "/" + w.reserve + " · " + Math.round(rpm) + tr(" выстр/мин", " RPM"), x, y + 134, width, 14, DIM, Ui.LEFT, false);
    }

    // ================================================================== профиль

    private void profile() {
        Profile p = app.profile;
        float x = 50 - slide(), y = 30, w = 640;
        header(x, y, tr("Профиль", "Profile"), tr("Ваш прогресс сохраняется между играми", "Your progress is saved between sessions"));
        y += 80;
        panel(ui, x, y, w, 520);
        // имя
        float ix = x + 24, iw = w - 48, iy = y + 18;
        ui.circle(ix + 34, iy + 34, 32, ACCENT);
        ui.text(String.valueOf(p.level), ix + 34, iy + 19, 28, 0xFF2A2230, Ui.CENTER, true);
        float nx = ix + 84;
        boolean hov = ui.hover(nx, iy, 300, 36);
        if (hov && ui.clicked[0]) editingName = true;
        else if (ui.clicked[0] && !hov) editingName = false;
        ui.rect(nx - 6, iy, 300, 36, 8, editingName ? 0x40FFFFFF : hov ? 0x26FFFFFF : 0);
        String nm = app.settings.name + (editingName && (ui.time % 1f) < 0.5f ? "|" : "");
        ui.textFit(nm, nx, iy + 7, 288, 22, TEXT, Ui.LEFT, true);
        if (!editingName) ui.text(tr("нажмите, чтобы изменить имя", "click to rename"), nx, iy + 40, 12, DIM, Ui.LEFT, false);
        float k = p.xp / (float) Profile.need(p.level);
        ui.rect(nx, iy + 58, iw - 84, 9, 4.5f, 0x26FFFFFF);
        ui.rect(nx, iy + 58, Math.max(9, (iw - 84) * k), 9, 4.5f, ACCENT);
        ui.textFit(p.xp + " / " + Profile.need(p.level) + " XP " + tr("до уровня ", "to level ") + (p.level + 1), nx + iw - 84, iy + 38, 260, 13, SUB, Ui.RIGHT, false);
        iy += 88;
        // статистика
        float kd = p.deaths == 0 ? p.kills : p.kills / (float) p.deaths;
        int wr = p.matches == 0 ? 0 : Math.round(p.wins * 100f / p.matches);
        int hs = p.kills == 0 ? 0 : Math.round(p.headshots * 100f / p.kills);
        Weapon best = p.bestWeapon();
        String[][] stats = {
                {tr("Матчи", "Matches"), String.valueOf(p.matches)}, {tr("Победы", "Wins"), p.wins + " (" + wr + "%)"},
                {tr("Поражения", "Losses"), String.valueOf(p.losses)}, {tr("Убийства", "Kills"), String.valueOf(p.kills)},
                {tr("Смерти", "Deaths"), String.valueOf(p.deaths)}, {"K/D", String.format("%.2f", kd)},
                {tr("В голову", "Headshots"), hs + "%"}, {"MVP", String.valueOf(p.mvps)},
                {tr("Урон", "Damage"), String.valueOf(p.damage)}, {tr("Бомбы", "Plants"), String.valueOf(p.plants)},
                {tr("Разминирования", "Defuses"), String.valueOf(p.defuses)},
                {tr("Любимое оружие", "Best weapon"), best == null ? "—" : best.name(app.russian)}};
        float cw = (iw - 16) / 3;
        for (int i = 0; i < stats.length; i++) {
            float bx = ix + (i % 3) * (cw + 8), by = iy + (i / 3) * 50;
            ui.rect(bx, by, cw, 44, 10, 0x1EFFFFFF);
            ui.textFit(stats[i][0], bx + 12, by + 5, cw - 24, 12, SUB, Ui.LEFT, false);
            ui.textFit(stats[i][1], bx + 12, by + 20, cw - 24, 18, TEXT, Ui.LEFT, true);
        }
        iy += 4 * 50 + 6;
        ui.text(tr("Последние матчи", "Recent matches"), ix, iy, 16, SUB, Ui.LEFT, true);
        iy += 24;
        if (p.history.isEmpty()) ui.text(tr("Пока пусто — сыграйте первый матч!", "Nothing yet — play your first match!"), ix, iy + 4, 15, DIM, Ui.LEFT, false);
        SimpleDateFormat df = new SimpleDateFormat("dd.MM HH:mm");
        for (int i = 0; i < Math.min(5, p.history.size()); i++) {
            Profile.Entry e = p.history.get(i);
            float by = iy + i * 30;
            int c = e.result() > 0 ? MINT : e.result() < 0 ? RED : GOLD;
            ui.rect(ix, by, 6, 24, 3, c);
            ui.textFit(e.result() > 0 ? tr("Победа", "Win") : e.result() < 0 ? tr("Поражение", "Loss") : tr("Ничья", "Draw"), ix + 14, by + 4, 100, 14, c, Ui.LEFT, true);
            ui.textFit(e.mode().name(app.russian), ix + 120, by + 4, 170, 14, TEXT, Ui.LEFT, false);
            ui.textFit(e.score(), ix + 300, by + 4, 60, 14, TEXT, Ui.LEFT, true);
            ui.textFit(e.kills() + "/" + e.deaths(), ix + 370, by + 4, 60, 14, SUB, Ui.LEFT, false);
            ui.textFit("+" + e.xp() + " XP", ix + 440, by + 4, 70, 14, ACCENT, Ui.LEFT, true);
            ui.textFit(df.format(new Date(e.time())), ix + iw, by + 4, 80, 13, DIM, Ui.RIGHT, false);
        }
        if (button(ui, "p-back", tr("Готово", "Done"), x, y + 532, 200, 50, ACCENT, true)) {
            editingName = false;
            app.saveSettings();
            app.page = App.Page.MAIN;
        }
    }

    // ================================================================== ввод

    public void key(int key) {
        if (editingName) {
            if (key == Keys.BACKSPACE && !app.settings.name.isEmpty()) app.settings.name = app.settings.name.substring(0, app.settings.name.length() - 1);
            else if (key == Keys.ENTER || key == Keys.KP_ENTER || key == Keys.ESCAPE) {
                editingName = false;
                if (app.settings.name.isBlank()) app.settings.name = app.platform.playerName();
                app.saveSettings();
            }
            return;
        }
        if (key == Keys.ESCAPE) {
            switch (app.page) {
                case MAIN -> app.exitToMinecraft();
                case SETTINGS -> {
                    app.saveSettings();
                    app.page = app.settingsBack;
                }
                case LOADING -> app.exitToMinecraft();
                default -> {
                    app.saveSettings();
                    app.page = App.Page.MAIN;
                }
            }
        }
    }

    public void charTyped(char c) {
        if (editingName && c >= 32 && app.settings.name.length() < 16 && c != ';' && c != '=') app.settings.name += c;
    }
}
