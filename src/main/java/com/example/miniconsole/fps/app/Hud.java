package com.example.miniconsole.fps.app;

import com.example.miniconsole.fps.app.ui.Ui;
import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.ai.BotManager;
import com.example.miniconsole.fps.core.ai.Radio;
import com.example.miniconsole.fps.core.ai.TeamAI;
import com.example.miniconsole.fps.core.game.Match;
import com.example.miniconsole.fps.core.game.Mode;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;

import static com.example.miniconsole.fps.app.ui.Widgets.*;

/**
 * Интерфейс матча: прицел и маркеры попаданий, здоровье/броня/патроны/деньги, счёт и таймер с портретами,
 * радар, лента убийств, чат и рация, баннеры раундов, подсказки, таблица счёта, магазин, пауза, итоги.
 */
public final class Hud {
    private final App app;
    private final Ui ui;
    private boolean hidden;
    private boolean confirmLeave;
    private final World.Hit hit = new World.Hit();
    private float lastSwitchTime = -10;
    private int lastCurrent = -1;
    private final float[] proj = new float[3];
    private Weapon hoverBuy;
    private float endAnim;
    private final List<String> bubbleText = new ArrayList<>();

    public Hud(App app) {
        this.app = app;
        this.ui = app.ui;
    }

    private String tr(String r, String e) {
        return app.tr(r, e);
    }

    private Session s() {
        return app.session;
    }

    // ================================================================== отрисовка

    public void draw(float dt) {
        Session s = s();
        Match m = s.m;
        Player h = s.human;
        if (h.current != lastCurrent) {
            lastCurrent = h.current;
            lastSwitchTime = s.renderTime;
        }
        if (s.finished) {
            s.endShown = true;
            endScreen(dt);
            return;
        }
        boolean scoped = h.alive && h.zoom > 0 && h.weapon().scope > 0;
        if (scoped) scope();
        if (!hidden) {
            bubbles();
            if (h.alive) {
                if (!scoped) crosshair(ui, ui.W / 2, ui.H / 2, app.settings, crossGap(h));
                hitMarkers();
                damageDirs();
                vitals(h);
                ammo(h);
                money(h);
                interaction(h);
            } else spectatorBar();
            topBar();
            radar();
            killFeed();
            chat();
            banner();
            toast();
            if (app.settings.showFps) ui.textShadow(Math.round(app.fps) + " FPS", ui.W - 12, ui.H - 24, 13, 0xCCFFFFFF, Ui.RIGHT, false);
        }
        if (s.radioMenu >= 0) radioMenu();
        if (s.scoreOpen && !s.buyOpen && !s.paused) scoreboard();
        if (s.buyOpen) buyMenu();
        if (s.chatOpen) chatInput();
        if (s.paused) pauseMenu();
    }

    private float crossGap(Player h) {
        float sp = s().m.combat.spread(h);
        return MathUtil.clamp(sp * 260f, 0, 26);
    }

    /** Прицел: 4 штриха с зазором (растёт от разброса), опционально точка. */
    public static void crosshair(Ui ui, float cx, float cy, Settings st, float spreadGap) {
        int c = Settings.CROSS_COLORS[Math.max(0, Math.min(Settings.CROSS_COLORS.length - 1, st.crossColor))];
        float len = 7 * st.crossSize, th = 2.2f, gap = 3.5f * st.crossGap + spreadGap;
        int sh = 0x99000000;
        for (int k = 0; k < 2; k++) {
            int col = k == 0 ? sh : c;
            float o = k == 0 ? 1f : 0f, t = th + (k == 0 ? 2 : 0);
            ui.rect(cx - gap - len - o, cy - t / 2, len + o * 2, t, t / 2, col);
            ui.rect(cx + gap - o, cy - t / 2, len + o * 2, t, t / 2, col);
            ui.rect(cx - t / 2, cy - gap - len - o, t, len + o * 2, t / 2, col);
            ui.rect(cx - t / 2, cy + gap - o, t, len + o * 2, t / 2, col);
            if (st.crossDot) ui.circle(cx, cy, k == 0 ? 2.6f : 1.6f, col);
        }
    }

    private void hitMarkers() {
        Session s = s();
        float cx = ui.W / 2, cy = ui.H / 2;
        if (s.hitMarker > 0) {
            int c = Ui.alpha(s.hitHead > 0 ? 0xFFFF6A5A : 0xFFFFFFFF, s.hitMarker);
            float a = 7, b = 15;
            ui.line(cx - a, cy - a, cx - b, cy - b, 2.4f, c);
            ui.line(cx + a, cy - a, cx + b, cy - b, 2.4f, c);
            ui.line(cx - a, cy + a, cx - b, cy + b, 2.4f, c);
            ui.line(cx + a, cy + a, cx + b, cy + b, 2.4f, c);
        }
        if (s.killMarker > 0) {
            float k = s.killMarker;
            float r = 24 + (1 - k) * 18;
            ui.ring(cx, cy, r, 3, 1f, Ui.alpha(0xFFFF6A5A, k * 0.8f));
        }
        if (s.streakText != null && s.renderTime - s.streakTime < 2.2f) {
            float t = s.renderTime - s.streakTime;
            float a = Math.min(1, Math.min(t * 5, (2.2f - t) * 2));
            float sc = 1 + Math.max(0, 0.3f - t) * 1.2f;
            ui.textOutline(s.streakText, cx, ui.H * 0.3f, 34 * sc, Ui.alpha(ACCENT, a), Ui.alpha(0xFF1A1426, a), Ui.CENTER, true);
        }
    }

    private void damageDirs() {
        Session s = s();
        float cx = ui.W / 2, cy = ui.H / 2;
        for (float[] d : s.damageDirs) {
            float age = s.m.time - d[0];
            float a = Math.max(0, 1 - age / 1.6f);
            float rel = MathUtil.wrap(d[1] - s.camYaw);
            float r = 90;
            float x = cx + (float) Math.sin(rel) * r, y = cy - (float) Math.cos(rel) * r;
            float tx = (float) Math.sin(rel), ty = -(float) Math.cos(rel);
            float nx = -ty, ny = tx;
            int c = Ui.alpha(0xFFFF5A4A, a * 0.85f);
            ui.tri(x + tx * 16, y + ty * 16, x + nx * 22, y + ny * 22, x - nx * 22, y - ny * 22, c);
        }
    }

    private void vitals(Player h) {
        float x = 24, y = ui.H - 74;
        panel(ui, x, y, 290, 56, 0xB0161B28);
        // сердечко-крест
        int hc = h.health <= 25 ? 0xFFFF5A4A : 0xFFFFFFFF;
        float pulse = h.health <= 25 ? 0.5f + 0.5f * (float) Math.sin(ui.time * 8) : 1;
        ui.rect(x + 18, y + 22, 22, 8, 3, Ui.alpha(hc, 0.6f + 0.4f * pulse));
        ui.rect(x + 25, y + 15, 8, 22, 3, Ui.alpha(hc, 0.6f + 0.4f * pulse));
        ui.text(String.valueOf(h.health), x + 50, y + 11, 30, hc, Ui.LEFT, true);
        ui.rect(x + 50, y + 44, 90, 4, 2, 0x33FFFFFF);
        ui.rect(x + 50, y + 44, 90 * h.health / 100f, 4, 2, hc);
        // броня: щит
        float ax = x + 160;
        int ac = h.armor > 0 ? SKY : DIM;
        ui.rect(ax, y + 15, 20, 14, 4, ac);
        ui.tri(ax, y + 27, ax + 20, y + 27, ax + 10, y + 39, ac);
        if (h.helmet) ui.circle(ax + 10, y + 12, 5, ac);
        ui.text(String.valueOf(h.armor), ax + 28, y + 11, 30, h.armor > 0 ? TEXT : DIM, Ui.LEFT, true);
        if (h.defuser) {
            ui.rect(x + 262, y + 18, 14, 20, 4, MINT);
            ui.rect(x + 266, y + 14, 6, 6, 2, MINT);
        }
    }

    private void ammo(Player h) {
        Weapon w = h.weapon();
        float x = ui.W - 24, y = ui.H - 74;
        float pw = 260;
        panel(ui, x - pw, y, pw, 56, 0xB0161B28);
        Player.Slot sl = h.cur();
        if (w.gun() && sl != null) {
            int ac = sl.ammo == 0 ? RED : sl.ammo <= w.mag / 4 ? GOLD : TEXT;
            float aw = ui.text(String.valueOf(sl.ammo), x - pw + 18, y + 9, 34, ac, Ui.LEFT, true);
            ui.text("/ " + sl.reserve, x - pw + 24 + aw, y + 24, 17, SUB, Ui.LEFT, false);
            if (h.reloadLeft > 0) {
                float k = 1 - h.reloadLeft / Math.max(0.1f, w.reload);
                ui.ring(x - 36, y + 28, 15, 4, k, ACCENT);
            }
        } else if (w.grenade()) {
            ui.text("× " + h.count(w), x - pw + 18, y + 13, 28, TEXT, Ui.LEFT, true);
        }
        ui.textFit(w.name(app.russian), x - 18, y + 8, 120, 15, SUB, Ui.RIGHT, true);
        // гранаты
        float gx = x - 22;
        Weapon[] ns = {Weapon.HE, Weapon.FLASH, Weapon.SMOKE, Weapon.MOLOTOV};
        int[] cnt = {h.he, h.flash, h.smoke, h.fire};
        int[] col = {0xFF7FAF5A, 0xFFE8E8E8, 0xFF9AA0A8, 0xFFFF8A3A};
        for (int i = ns.length - 1; i >= 0; i--) {
            for (int k = 0; k < cnt[i]; k++) {
                ui.circle(gx - 6, y + 40, 6, col[i]);
                gx -= 16;
            }
        }
        // слоты оружия (появляются при смене)
        float age = s().renderTime - lastSwitchTime;
        float a = age < 2.2f ? 1 : Math.max(0, 1 - (age - 2.2f) * 2);
        if (a > 0) {
            float sy = y - 12;
            for (int sIdx = 4; sIdx >= 0; sIdx--) {
                Weapon sw = slotWeapon(h, sIdx);
                if (sw == null) continue;
                sy -= 44;
                boolean cur = h.current == sIdx;
                ui.rect(x - 190, sy, 190, 38, 10, Ui.alpha(cur ? 0xD0303A55 : 0x90161B28, a));
                if (cur) ui.rect(x - 190, sy, 4, 38, 2, Ui.alpha(ACCENT, a));
                ui.text(String.valueOf(sIdx + 1), x - 178, sy + 10, 15, Ui.alpha(cur ? ACCENT : DIM, a), Ui.LEFT, true);
                float[] ic = app.platform.icons().weapon(sw, app.settings.skin(sw));
                if (ic != null) iconInto(ic, x - 160, sy + 3, 92, 32, a);
                ui.textFit(sw.name(app.russian), x - 12, sy + 11, 72, 13, Ui.alpha(cur ? TEXT : SUB, a), Ui.RIGHT, false);
            }
        }
    }

    private Weapon slotWeapon(Player h, int slot) {
        if (slot < 3) return h.slots[slot] == null ? null : h.slots[slot].w;
        if (slot == 3) return h.grenadeCount() > 0 ? (h.current == 3 ? h.weapon() : h.grenadeWeapon()) : null;
        return h.hasBomb ? Weapon.BOMB : null;
    }

    void iconInto(float[] ic, float x, float y, float w, float h, float alpha) {
        float aspect = ic[5];
        float iw = w, ih = w / aspect;
        if (ih > h) {
            ih = h;
            iw = h * aspect;
        }
        ui.image((int) ic[0], x + (w - iw) / 2, y + (h - ih) / 2, iw, ih, ic[1], ic[2], ic[3], ic[4], Ui.alpha(0xFFFFFFFF, alpha));
    }

    private void money(Player h) {
        Session s = s();
        Match m = s.m;
        if (m.cfg.mode != Mode.COMPETITIVE) return;
        float x = 24, y = ui.H - 112;
        ui.textShadow("$ " + h.money, x + 4, y, 24, 0xFF8CE99A, Ui.LEFT, true);
        float py = y - 26;
        for (float[] p : s.moneyPops) {
            float age = m.time - p[0];
            float a = Math.min(1, (2.2f - age) * 2);
            ui.textShadow("+$" + (int) p[1], x + 4, py - age * 10, 17, Ui.alpha(0xFF8CE99A, a), Ui.LEFT, true);
            py -= 20;
        }
        if (m.canBuy(h)) {
            ui.textShadow(tr("B — магазин", "B — buy menu"), x + 110, y + 6, 15, 0xDDFFFFFF, Ui.LEFT, false);
        }
    }

    private void interaction(Player h) {
        Session s = s();
        Match m = s.m;
        float cx = ui.W / 2, y = ui.H * 0.64f;
        String hint = null;
        // закладка/разминирование
        if (h.plantProgress > 0) {
            float k = h.plantProgress / Match.PLANT_TIME;
            progress(tr("Закладка бомбы…", "Planting the bomb…"), k, RED);
            return;
        }
        if (h.defuseProgress > 0) {
            float total = h.defuser ? Match.DEFUSE_KIT_TIME : Match.DEFUSE_TIME;
            progress(tr("Разминирование…", "Defusing…"), h.defuseProgress / total, SKY);
            return;
        }
        if (h.hasBomb && m.siteAt(h.x, h.z) != null && m.phase == Match.Phase.LIVE)
            hint = tr("Выберите бомбу (5) и удерживайте ЛКМ, чтобы заложить", "Select the bomb (5) and hold LMB to plant");
        if (m.bombPlanted && !m.bombDefused && m.sideOf(h.squad) == Team.CT && MathUtil.dist2(h.x, h.z, m.bombX, m.bombZ) < 2.2f)
            hint = tr("Удерживайте E, чтобы разминировать", "Hold E to defuse");
        for (Match.Drop d : m.drops) {
            if (!d.active || MathUtil.dist2(h.x, h.z, d.x, d.z) > 1.6f || Math.abs(d.y - h.y) > 1.5f) continue;
            if (d.w == Weapon.BOMB) continue;
            hint = tr("E — подобрать ", "E — pick up ") + d.w.name(app.russian);
            break;
        }
        if (m.phase == Match.Phase.FREEZE && m.cfg.mode == Mode.COMPETITIVE) {
            ui.textShadow(tr("Закупка: ", "Buy time: ") + (int) Math.ceil(Math.max(0, m.phaseTime)), cx, ui.H * 0.24f, 22, ACCENT, Ui.CENTER, true);
        }
        if (hint != null) {
            float w = ui.measure(hint, 16, false) + 32;
            ui.rect(cx - w / 2, y, w, 32, 10, 0xB0161B28);
            ui.text(hint, cx, y + 7, 16, TEXT, Ui.CENTER, false);
        }
    }

    private void progress(String label, float k, int color) {
        float cx = ui.W / 2, y = ui.H * 0.62f;
        ui.rect(cx - 160, y, 320, 50, 12, 0xC0161B28);
        ui.text(label, cx, y + 7, 16, TEXT, Ui.CENTER, true);
        ui.rect(cx - 140, y + 32, 280, 8, 4, 0x33FFFFFF);
        ui.rect(cx - 140, y + 32, Math.max(8, 280 * MathUtil.clamp(k, 0, 1)), 8, 4, color);
    }

    // ---------------------------------------------------------------- верх: счёт, таймер, портреты

    private void topBar() {
        Session s = s();
        Match m = s.m;
        float cx = ui.W / 2, y = 10;
        Team.Squad mine = s.human.squad;
        String time;
        float secs = m.phase == Match.Phase.FREEZE ? Math.max(0, m.phaseTime) : m.phase == Match.Phase.LIVE ? Math.max(0, m.roundTime) : 0;
        if (m.cfg.mode != Mode.COMPETITIVE) secs = m.time; // без раундов — сколько идёт матч
        int sec = (int) Math.ceil(secs);
        time = (sec / 60) + ":" + String.format("%02d", sec % 60);
        panel(ui, cx - 60, y, 120, 46, 0xC0161B28);
        if (m.bombPlanted && !m.bombDefused && !m.bombExploded) {
            float p = 0.5f + 0.5f * (float) Math.sin(ui.time * (m.bombTimer < 10 ? 14 : 6));
            ui.rect(cx - 16, y + 12, 32, 22, 5, Ui.mix(0xFF7A2020, 0xFFFF4A3A, p));
            ui.rect(cx - 10, y + 17, 20, 6, 2, 0xFF2A1010);
        } else ui.text(time, cx, y + 9, 26, sec <= 10 && m.phase == Match.Phase.LIVE && m.cfg.mode == Mode.COMPETITIVE ? RED : TEXT, Ui.CENTER, true);
        if (m.cfg.mode == Mode.COMPETITIVE || m.cfg.mode == Mode.TDM) {
            int blue = m.cfg.mode == Mode.TDM ? teamKills(Team.Squad.BLUE) : m.scoreBlue;
            int red = m.cfg.mode == Mode.TDM ? teamKills(Team.Squad.RED) : m.scoreRed;
            Team.Squad left = mine, right = mine.other();
            int ls = left == Team.Squad.BLUE ? blue : red, rs = left == Team.Squad.BLUE ? red : blue;
            scoreBox(cx - 64 - 64, y, ls, left);
            scoreBox(cx + 64, y, rs, right);
            portraits(cx - 132, y + 4, left, false);
            portraits(cx + 132, y + 4, right, true);
            String sub = m.cfg.mode == Mode.COMPETITIVE ? tr("Раунд ", "Round ") + m.round + " · " + tr("до ", "to ") + m.cfg.roundsToWin
                    : tr("до ", "to ") + m.cfg.killLimit;
            ui.textShadow(sub, cx, y + 52, 13, SUB, Ui.CENTER, false);
        } else {
            Player top = m.topPlayer();
            int my = m.cfg.mode == Mode.GUNGAME ? s.human.gunGameLevel + 1 : s.human.kills;
            int best = top == null ? 0 : m.cfg.mode == Mode.GUNGAME ? top.gunGameLevel + 1 : top.kills;
            int limit = m.cfg.mode == Mode.GUNGAME ? Weapon.GUN_GAME.length : m.cfg.ffaLimit;
            scoreBox(cx - 128, y, my, s.human.squad);
            scoreBox(cx + 64, y, best, Team.Squad.RED);
            ui.textShadow(tr("Вы", "You"), cx - 96, y + 52, 13, SUB, Ui.CENTER, true);
            ui.textFitShadow(top == null ? "" : top.name, cx + 96, y + 52, 110, 13, SUB, Ui.CENTER, true);
            ui.textShadow(tr("до ", "to ") + limit, cx, y + 52, 13, SUB, Ui.CENTER, false);
        }
    }

    private int teamKills(Team.Squad sq) {
        int k = 0;
        for (Player p : s().m.players) if (p.squad == sq) k += p.kills;
        return k;
    }

    private void scoreBox(float x, float y, int score, Team.Squad sq) {
        ui.shadow(x, y + 3, 64, 46, 12, 10, 0x66000000);
        ui.rect(x, y, 64, 46, 12, 0xFF000000 | sq.color, 0xFF000000 | sq.dark);
        ui.text(String.valueOf(score), x + 32, y + 8, 28, TEXT, Ui.CENTER, true);
    }

    private void portraits(float x, float y, Team.Squad sq, boolean toRight) {
        Match m = s().m;
        float px = x;
        int n = 0;
        for (Player p : m.players) {
            if (p.squad != sq || n >= 6) continue;
            n++;
            float bx = toRight ? px : px - 34;
            float[] img = app.platform.icons().portrait(p);
            ui.rect(bx, y, 34, 38, 8, p.alive ? Ui.argb(200, sq.dark) : 0x90202020);
            if (img != null) ui.image((int) img[0], bx + 1, y + 1, 32, 36, img[1], img[2], img[3], img[4], p.alive ? 0xFFFFFFFF : 0x70FFFFFF);
            if (!p.alive) {
                ui.line(bx + 9, y + 11, bx + 25, y + 27, 3, 0xCCFF5A4A);
                ui.line(bx + 25, y + 11, bx + 9, y + 27, 3, 0xCCFF5A4A);
            } else if (p.health < 100) ui.rect(bx + 3, y + 34, 28 * p.health / 100f, 3, 1.5f, p.health < 30 ? RED : MINT);
            if (p == s().human) ui.outline(bx, y, 34, 38, 8, 2, ACCENT);
            px += toRight ? 37 : -37;
        }
    }

    // ---------------------------------------------------------------- радар

    private void radar() {
        Session s = s();
        Match m = s.m;
        float[] mm = app.platform.icons().minimap();
        float size = 196, x = 20, y = 18;
        float cx = x + size / 2, cy = y + size / 2;
        ui.shadow(x, y + 4, size, size, 18, 14, 0x77000000);
        ui.rect(x, y, size, size, 18, 0xD0202634);
        float range = 34f; // метров от центра до края
        float k = (size / 2) / range;
        float camYaw = s.camYaw;
        float px = s.camX, pz = s.camZ;
        float c = (float) Math.cos(camYaw), sn = (float) Math.sin(camYaw);
        ui.clip(x + 3, y + 3, size - 6, size - 6);
        if (mm != null) {
            float mx = mm[1] + mm[3] / 2 - px, mz = mm[2] + mm[3] / 2 - pz;
            float sx = (mx * c + mz * sn) * k, sy = (-mx * sn + mz * c) * k;
            ui.imageRot((int) mm[0], cx + sx, cy + sy, mm[3] * k, mm[3] * k, -camYaw, 0, 0, 1, 1, 0xE6FFFFFF);
        }
        // точки
        MapData map = m.map;
        siteLetter(map.siteA, 'A', cx, cy, k, c, sn, px, pz);
        siteLetter(map.siteB, 'B', cx, cy, k, c, sn, px, pz);
        TeamAI info = s.bots.team(s.human.squad);
        for (Player p : m.players) {
            if (!p.alive || p == s.viewer()) continue;
            boolean friend = p.squad == s.human.squad && m.cfg.mode != Mode.FFA;
            boolean shown = friend || (info != null && info.infoSeen[p.id] && m.time - info.infoTime[p.id] < 1.5f)
                    || (m.time - p.lastShot < 0.6f && p.weapon() != Weapon.USP);
            if (!shown) continue;
            float dx = s.ix(p) - px, dz = s.iz(p) - pz;
            float sx = (dx * c + dz * sn) * k, sy = (-dx * sn + dz * c) * k;
            float r = (float) Math.sqrt(sx * sx + sy * sy);
            if (r > size / 2 - 6) {
                sx *= (size / 2 - 6) / r;
                sy *= (size / 2 - 6) / r;
            }
            int col = friend ? 0xFF000000 | p.squad.color : 0xFFFF4A3A;
            ui.circle(cx + sx, cy + sy, 5.5f, 0xFF101010);
            ui.circle(cx + sx, cy + sy, 4.2f, col);
        }
        // бомба
        if (m.bombPlanted || m.bombDropped) {
            float bx = m.bombX, bz = m.bombZ;
            if (m.bombDropped) for (Match.Drop d : m.drops) if (d.active && d.w == Weapon.BOMB) { bx = d.x; bz = d.z; }
            if (m.bombPlanted || m.sideOf(s.human.squad) == Team.T) {
                float dx = bx - px, dz = bz - pz;
                float sx = (dx * c + dz * sn) * k, sy = (-dx * sn + dz * c) * k;
                float blink = m.bombPlanted ? 0.5f + 0.5f * (float) Math.sin(ui.time * 8) : 1;
                ui.rect(cx + sx - 6, cy + sy - 4, 12, 8, 2, Ui.alpha(0xFFFF4A3A, 0.4f + 0.6f * blink));
            }
        }
        ui.unclip();
        // игрок — стрелка
        ui.tri(cx, cy - 9, cx - 6.5f, cy + 7, cx + 6.5f, cy + 7, 0xFF101010);
        ui.tri(cx, cy - 7, cx - 4.8f, cy + 5, cx + 4.8f, cy + 5, 0xFFFFFFFF);
        var z = map.zoneAt(px, pz);
        if (z != null) ui.textFitShadow(z.name(app.russian), cx, y + size + 6, size, 14, TEXT, Ui.CENTER, true);
    }

    private void siteLetter(MapData.Site site, char l, float cx, float cy, float k, float c, float sn, float px, float pz) {
        if (site == null) return;
        float dx = site.cx() - px, dz = site.cz() - pz;
        float sx = (dx * c + dz * sn) * k, sy = (-dx * sn + dz * c) * k;
        if (Math.abs(sx) > 98 || Math.abs(sy) > 98) return;
        ui.textShadow(String.valueOf(l), cx + sx, cy + sy - 11, 22, 0xCCFFD166, Ui.CENTER, true);
    }

    // ---------------------------------------------------------------- лента убийств

    private void killFeed() {
        Session s = s();
        float x = ui.W - 16, y = 16;
        for (Session.Kill k : s.feed) {
            float age = s.m.time - k.time();
            float a = Math.min(1, (8 - age) * 1.5f);
            float size = 15;
            float vw = ui.measure(k.victim(), size, true), kw = k.killer() == null ? 0 : ui.measure(k.killer(), size, true);
            float iw = 58, hw = k.head() ? 20 : 0;
            float w = 20 + kw + 8 + iw + hw + 8 + vw + 12;
            float bx = x - w;
            ui.rect(bx, y, w, 30, 9, Ui.alpha(k.youDied() ? 0xD0501818 : 0xC0161B28, a));
            if (k.you()) ui.outline(bx, y, w, 30, 9, 2, Ui.alpha(RED, a));
            float tx = bx + 12;
            if (k.killer() != null) {
                ui.text(k.killer(), tx, y + 6, size, Ui.alpha(squadColor(k.killerSquad()), a), Ui.LEFT, true);
                tx += kw + 8;
            }
            float[] ic = k.w() == null ? null : app.platform.icons().weapon(k.w(), 0);
            if (ic != null) iconInto(ic, tx, y + 4, iw, 22, a);
            tx += iw + 4;
            if (k.head()) {
                ui.circle(tx + 8, y + 15, 7, Ui.alpha(0xFFFFD166, a));
                ui.circle(tx + 8, y + 15, 3, Ui.alpha(0xFF161B28, a));
                tx += hw;
            }
            tx += 4;
            ui.text(k.victim(), tx, y + 6, size, Ui.alpha(squadColor(k.victimSquad()), a), Ui.LEFT, true);
            y += 36;
        }
    }

    private int squadColor(Team.Squad s) {
        if (s == null) return TEXT;
        return Ui.lighten(0xFF000000 | s.color, 0.25f);
    }

    // ---------------------------------------------------------------- чат и рация

    private void chat() {
        Session s = s();
        BotManager bm = s.bots;
        float x = 24, y = ui.H - 150 - (s.m.cfg.mode == Mode.COMPETITIVE ? 36 : 0);
        int shown = 0;
        float w = 460;
        for (int i = bm.chat.size() - 1; i >= 0 && shown < 7; i--) {
            BotManager.ChatLine c = bm.chat.get(i);
            float age = s.m.time - c.time();
            if (age > 10 && !s.chatOpen) break;
            if (age < 0) continue;
            boolean friend = c.squad() == s.human.squad;
            if (c.radio() && !friend && s.m.cfg.mode != Mode.FFA) continue;
            if (!app.settings.botChat && c.player() != s.human.id) continue;
            float a = s.chatOpen ? 1 : Math.min(1, (10 - age) * 0.8f);
            String prefix = c.radio() ? tr("(рация) ", "(radio) ") : friend ? "" : tr("[все] ", "[all] ");
            String name = c.name() + ": ";
            float size = 15;
            List<String> lines = ui.wrapLines(prefix + name + c.text(), w, size, false);
            for (int l = lines.size() - 1; l >= 0; l--) {
                y -= 21;
                shown++;
                if (l == 0) {
                    // имя цветом команды
                    float pw = ui.measure(prefix, size, false);
                    ui.textShadow(prefix, x, y, size, Ui.alpha(DIM, a), Ui.LEFT, false);
                    float nw = ui.textShadow(name, x + pw, y, size, Ui.alpha(squadColor(c.squad()), a), Ui.LEFT, true);
                    String rest = lines.get(0).substring(Math.min(lines.get(0).length(), prefix.length() + name.length()));
                    ui.textShadow(rest, x + pw + nw, y, size, Ui.alpha(c.radio() ? 0xFFFFE6A8 : TEXT, a), Ui.LEFT, false);
                } else ui.textShadow(lines.get(l), x, y, size, Ui.alpha(c.radio() ? 0xFFFFE6A8 : TEXT, a), Ui.LEFT, false);
            }
        }
    }

    private void chatInput() {
        Session s = s();
        float x = 24, y = ui.H - 140 - (s.m.cfg.mode == Mode.COMPETITIVE ? 36 : 0), w = 470;
        ui.rect(x, y, w, 34, 9, 0xE0161B28);
        ui.outline(x, y, w, 34, 9, 1.5f, ACCENT);
        String t = s.chatText + ((ui.time % 1f) < 0.5f ? "|" : "");
        String label = tr("Чат: ", "Say: ");
        float lw = ui.text(label, x + 12, y + 8, 15, ACCENT, Ui.LEFT, true);
        // показываем хвост строки, если не влезает
        String shown = t;
        while (shown.length() > 1 && ui.measure(shown, 15, false) > w - lw - 30) shown = shown.substring(1);
        ui.text(shown, x + 14 + lw, y + 8, 15, TEXT, Ui.LEFT, false);
    }

    private void radioMenu() {
        Session s = s();
        Radio[] items = Radio.menu(s.radioMenu);
        String[] titles = {tr("Приказы (Z)", "Commands (Z)"), tr("Ответы (X)", "Replies (X)"), tr("Тактика (C)", "Tactics (C)")};
        float x = 24, w = 330, h = 52 + items.length * 30 + 34;
        float y = ui.H / 2 - h / 2 - 20;
        panel(ui, x, y, w, h, 0xE0161B28);
        ui.text(titles[s.radioMenu], x + 18, y + 14, 18, ACCENT, Ui.LEFT, true);
        for (int i = 0; i < items.length && i < 9; i++) {
            float iy = y + 50 + i * 30;
            boolean hov = ui.hover(x + 8, iy - 2, w - 16, 28);
            if (hov) {
                ui.rect(x + 8, iy - 3, w - 16, 28, 7, 0x30FFFFFF);
                if (ui.clicked[0]) {
                    s.radio(items[i]);
                    s.radioMenu = -1;
                    return;
                }
            }
            ui.text((i + 1) + ".", x + 20, iy + 2, 16, ACCENT, Ui.LEFT, true);
            ui.textFit(items[i].text(app.russian, null), x + 46, iy + 2, w - 64, 16, TEXT, Ui.LEFT, false);
        }
        ui.textFit(tr("Цифра — выбрать, Esc — закрыть", "Number — choose, Esc — close"), x + 18, y + h - 26, w - 36, 13, DIM, Ui.LEFT, false);
    }

    // ---------------------------------------------------------------- пузыри речи над головами

    private void bubbles() {
        Session s = s();
        Match m = s.m;
        BotManager bm = s.bots;
        float now = m.time;
        for (int i = bm.chat.size() - 1; i >= 0; i--) {
            BotManager.ChatLine c = bm.chat.get(i);
            if (now - c.time() > 3.5f) break;
            if (now - c.time() < 0) continue;
            Player p = m.byId(c.player());
            if (p == null || p == s.human || !p.alive) continue;
            boolean friend = p.squad == s.human.squad && m.cfg.mode != Mode.FFA;
            if (!app.settings.botChat) continue;
            if (c.radio() && !friend) continue;
            float hx = s.ix(p), hy = s.iy(p) + 2.15f, hz = s.iz(p);
            float d = MathUtil.dist(hx, hy, hz, s.camX, s.camY, s.camZ);
            if (d > 32) continue;
            if (!project(hx, hy, hz)) continue;
            if (!friend && !m.map.world.clear(s.camX, s.camY, s.camZ, hx, hy - 0.5f, hz, hit)) continue;
            float age = now - c.time();
            float a = Math.min(1, Math.min(age * 6, (3.5f - age) * 2));
            float size = MathUtil.clamp(16 - d * 0.18f, 11, 16);
            List<String> lines = ui.wrapLines(c.text(), 200, size, false);
            if (lines.size() > 2) lines = lines.subList(0, 2);
            float tw = 0;
            for (String l : lines) tw = Math.max(tw, ui.measure(l, size, false));
            float bw = tw + 20, bh = lines.size() * (size + 4) + 12;
            float bx = proj[0] - bw / 2, by = proj[1] - bh - 10;
            ui.shadow(bx, by + 2, bw, bh, 10, 6, Ui.alpha(0x55000000, a));
            int bg = Ui.alpha(c.radio() ? 0xF0FFF4D6 : 0xF0FFFFFF, a);
            ui.rect(bx, by, bw, bh, 10, bg);
            ui.tri(proj[0] - 7, by + bh - 1, proj[0] + 7, by + bh - 1, proj[0], by + bh + 8, bg);
            for (int l = 0; l < lines.size(); l++) ui.text(lines.get(l), proj[0], by + 6 + l * (size + 4), size, Ui.alpha(0xFF2A2230, a), Ui.CENTER, false);
        }
        // имена союзников над головами
        for (Player p : m.players) {
            if (p == s.human || !p.alive || p.squad != s.human.squad || m.cfg.mode == Mode.FFA) continue;
            float hx = s.ix(p), hy = s.iy(p) + 2.0f, hz = s.iz(p);
            float d = MathUtil.dist(hx, hy, hz, s.camX, s.camY, s.camZ);
            if (d > 45 || d < 1.5f || !project(hx, hy, hz)) continue;
            float a = MathUtil.clamp((45 - d) / 10, 0, 0.85f);
            ui.textShadow(p.name, proj[0], proj[1] - 6, 13, Ui.alpha(squadColor(p.squad), a), Ui.CENTER, true);
        }
    }

    /** Мировая точка → экран (виртуальные px). false — позади камеры или за краем. */
    private boolean project(float x, float y, float z) {
        Session s = s();
        Frame f = app.frame;
        float dx = x - f.x, dy = y - f.y, dz = z - f.z;
        float cy = (float) Math.cos(f.yaw), sy = (float) Math.sin(f.yaw);
        float x1 = cy * dx + sy * dz, z1 = -sy * dx + cy * dz;
        float cp = (float) Math.cos(f.pitch), sp = (float) Math.sin(f.pitch);
        float y2 = cp * dy - sp * z1, z2 = sp * dy + cp * z1;
        if (z2 > -0.2f) return false;
        float t = (float) Math.tan(Math.toRadians(f.fov / 2));
        float aspect = ui.W / ui.H;
        float nx = x1 / -z2 / (t * aspect), ny = y2 / -z2 / t;
        if (Math.abs(nx) > 1.1f || Math.abs(ny) > 1.1f) return false;
        proj[0] = (nx * 0.5f + 0.5f) * ui.W;
        proj[1] = (0.5f - ny * 0.5f) * ui.H;
        proj[2] = -z2;
        return true;
    }

    // ---------------------------------------------------------------- баннеры

    private void banner() {
        Session s = s();
        Match m = s.m;
        if (m.phase == Match.Phase.HALFTIME) {
            centerBanner(tr("Перерыв · смена сторон", "Halftime · switching sides"), m.scoreBlue + " : " + m.scoreRed, ACCENT, 1);
            return;
        }
        float age = s.renderTime - s.bannerTime;
        if (s.banner == null || age > 4.2f) return;
        float a = Math.min(1, Math.min(age * 4, (4.2f - age) * 2));
        centerBanner(s.banner, s.bannerSub, s.bannerColor, a);
    }

    private void centerBanner(String title, String sub, int color, float a) {
        float cx = ui.W / 2, y = ui.H * 0.2f;
        float w = Math.max(ui.measure(title, 30, true), sub == null ? 0 : ui.measure(sub, 16, false)) + 80;
        w = Math.min(w, ui.W - 80);
        ui.rectH(cx - w / 2, y, w / 2, 78, 0, Ui.alpha(color, 0), Ui.alpha(Ui.darken(color, 0.35f), a * 0.85f));
        ui.rectH(cx, y, w / 2, 78, 0, Ui.alpha(Ui.darken(color, 0.35f), a * 0.85f), Ui.alpha(color, 0));
        ui.textFitShadow(title, cx, y + 10, w - 40, 30, Ui.alpha(TEXT, a), Ui.CENTER, true);
        if (sub != null) ui.textFitShadow(sub, cx, y + 48, w - 40, 16, Ui.alpha(0xFFF0F0F0, a), Ui.CENTER, false);
    }

    private void toast() {
        Session s = s();
        float age = s.renderTime - s.toastTime;
        if (s.toast == null || age > 2.2f) return;
        float a = Math.min(1, (2.2f - age) * 3);
        float w = ui.measure(s.toast, 17, true) + 36;
        float cx = ui.W / 2, y = ui.H * 0.72f;
        ui.rect(cx - w / 2, y, w, 36, 10, Ui.alpha(0xE0161B28, a));
        ui.text(s.toast, cx, y + 8, 17, Ui.alpha(ACCENT, a), Ui.CENTER, true);
    }

    private void scope() {
        float cx = ui.W / 2, cy = ui.H / 2, r = ui.H * 0.46f;
        float big = (float) Math.sqrt(ui.W * ui.W + ui.H * ui.H);
        ui.ring(cx, cy, big, big - r, 1f, 0xFF0A0A0C);
        ui.ring(cx, cy, r + 2, 4, 1f, 0xFF0A0A0C);
        ui.rect(cx - r, cy - 0.75f, r * 2, 1.5f, 0, 0xFF0A0A0C);
        ui.rect(cx - 0.75f, cy - r, 1.5f, r * 2, 0, 0xFF0A0A0C);
        ui.rect(cx - r, cy - 2, r * 0.45f, 4, 0, 0xFF0A0A0C);
        ui.rect(cx + r * 0.55f, cy - 2, r * 0.45f, 4, 0, 0xFF0A0A0C);
        ui.rect(cx - 2, cy + r * 0.55f, 4, r * 0.45f, 0, 0xFF0A0A0C);
    }

    private void spectatorBar() {
        Session s = s();
        Match m = s.m;
        Player v = s.viewer();
        float cx = ui.W / 2, y = ui.H - 92;
        Player killer = m.byId(s.human.lastAttacker);
        if (s.deathCam < 2.4f && killer != null && killer != s.human) {
            String t = tr("Вас победил ", "You were taken out by ") + killer.name;
            float w = Math.max(ui.measure(t, 20, true), 260) + 40;
            panel(ui, cx - w / 2, y - 30, w, 76, 0xD0161B28);
            ui.text(t, cx, y - 18, 20, squadColor(killer.squad), Ui.CENTER, true);
            ui.text(killer.weapon().name(app.russian) + " · " + killer.health + " HP", cx, y + 12, 15, SUB, Ui.CENTER, false);
        } else if (v != null && v != s.human) {
            panel(ui, cx - 180, y, 360, 62, 0xD0161B28);
            ui.textFit(tr("Наблюдение: ", "Spectating: ") + v.name, cx, y + 8, 330, 18, squadColor(v.squad), Ui.CENTER, true);
            ui.textFit(v.health + " HP · " + v.weapon().name(app.russian) + " · " + tr("ЛКМ/ПКМ — сменить, Space — вид", "LMB/RMB — switch, Space — view"),
                    cx, y + 36, 330, 13, SUB, Ui.CENTER, false);
        }
        if (m.cfg.mode.respawn() && m.phase == Match.Phase.LIVE) {
            String t = tr("Возрождение через ", "Respawn in ") + (int) Math.ceil(Math.max(0, s.human.respawnIn));
            ui.textOutline(t, cx, ui.H * 0.3f, 26, TEXT, 0xFF1A1426, Ui.CENTER, true);
        }
    }

    // ---------------------------------------------------------------- таблица счёта

    private void scoreboard() {
        Session s = s();
        Match m = s.m;
        float w = Math.min(860, ui.W - 80), x = ui.W / 2 - w / 2, y = 70;
        List<Player> a = new ArrayList<>(), b = new ArrayList<>();
        Team.Squad mine = s.human.squad;
        for (Player p : m.players) (m.cfg.mode == Mode.FFA || p.squad == mine ? a : b).add(p);
        a.sort((p, q) -> q.score != p.score ? q.score - p.score : q.kills - p.kills);
        b.sort((p, q) -> q.score != p.score ? q.score - p.score : q.kills - p.kills);
        float h = 70 + (a.size() + b.size()) * 34 + (b.isEmpty() ? 0 : 56) + 20;
        panel(ui, x, y, w, h, 0xE6161B28);
        ui.textFit(m.cfg.mode.name(app.russian) + " · " + (app.russian ? m.map.nameRu : m.map.nameEn), x + 22, y + 16, 330, 20, TEXT, Ui.LEFT, true);
        if (m.cfg.mode == Mode.COMPETITIVE) {
            // история раундов
            float hx = x + w - 22;
            for (int i = m.history.size() - 1; i >= 0 && hx > x + 360; i--) {
                Team.Squad win = m.history.get(i);
                hx -= 14;
                ui.circle(hx, y + 28, 5, 0xFF000000 | win.color);
            }
        }
        float ty = y + 56;
        ty = table(a, x, ty, w, m.cfg.mode == Mode.FFA ? null : mine);
        if (!b.isEmpty()) table(b, x, ty + 12, w, mine.other());
    }

    private float table(List<Player> list, float x, float y, float w, Team.Squad sq) {
        Match m = s().m;
        boolean comp = m.cfg.mode == Mode.COMPETITIVE;
        int color = sq == null ? ACCENT : 0xFF000000 | sq.color;
        String title = sq == null ? tr("Игроки", "Players") : sq.name(app.russian) + (comp ? " · " + m.sideOf(sq).name(app.russian) : "");
        int score = sq == null ? 0 : comp ? (sq == Team.Squad.BLUE ? m.scoreBlue : m.scoreRed) : teamKills(sq);
        ui.rect(x + 14, y, 6, 22, 3, color);
        ui.textFit(title, x + 28, y + 2, 300, 17, TEXT, Ui.LEFT, true);
        if (sq != null) ui.text(String.valueOf(score), x + 340, y + 1, 19, color, Ui.LEFT, true);
        String[] cols = comp ? new String[]{"$", tr("У", "K"), tr("П", "A"), tr("С", "D"), "MVP", tr("Очки", "Score")}
                : new String[]{"", tr("У", "K"), tr("П", "A"), tr("С", "D"), "", tr("Очки", "Score")};
        float[] cx = {w - 390, w - 300, w - 240, w - 180, w - 120, w - 50};
        for (int i = 0; i < cols.length; i++) ui.text(cols[i], x + cx[i], y + 4, 13, DIM, Ui.CENTER, true);
        y += 30;
        for (Player p : list) {
            boolean me = p == s().human;
            ui.rect(x + 12, y, w - 24, 30, 8, me ? 0x40FFB547 : p.alive ? 0x18FFFFFF : 0x0CFFFFFF);
            float[] img = app.platform.icons().portrait(p);
            if (img != null) ui.image((int) img[0], x + 16, y + 2, 24, 26, img[1], img[2], img[3], img[4], p.alive ? 0xFFFFFFFF : 0x60FFFFFF);
            ui.textFit(p.name + (p.bot ? "" : tr(" (вы)", " (you)")), x + 48, y + 6, 260, 15, p.alive ? TEXT : DIM, Ui.LEFT, !p.bot);
            if (p.hasBomb && (sq == s().human.squad)) ui.rect(x + 320, y + 9, 16, 12, 3, RED);
            String money = comp && p.squad == s().human.squad ? "$" + p.money : "";
            String[] vals = {money, String.valueOf(p.kills), String.valueOf(p.assists), String.valueOf(p.deaths), comp && p.mvps > 0 ? String.valueOf(p.mvps) : "",
                    String.valueOf(p.score)};
            for (int i = 0; i < vals.length; i++) ui.textFit(vals[i], x + cx[i], y + 6, 70, 15, i == 0 ? 0xFF8CE99A : TEXT, Ui.CENTER, i == 5);
            y += 34;
        }
        return y;
    }

    // ---------------------------------------------------------------- магазин

    private void buyMenu() {
        Session s = s();
        Match m = s.m;
        Player h = s.human;
        ui.rect(0, 0, ui.W, ui.H, 0, 0x99080A10);
        float w = Math.min(1080, ui.W - 40), x = ui.W / 2 - w / 2, y = 40, hh = ui.H - 80;
        panel(ui, x, y, w, hh, 0xF0161B28);
        boolean comp = m.cfg.mode == Mode.COMPETITIVE;
        boolean ffa = m.cfg.mode == Mode.FFA;
        ui.text(comp ? tr("Магазин", "Buy menu") : tr("Снаряжение", "Loadout"), x + 24, y + 18, 26, TEXT, Ui.LEFT, true);
        if (comp) {
            ui.text("$ " + h.money, x + w - 24, y + 18, 26, 0xFF8CE99A, Ui.RIGHT, true);
            float left = Match.BUY_TIME - (Match.ROUND_TIME - m.roundTime);
            String tl = m.phase == Match.Phase.FREEZE ? tr("до начала раунда: ", "round starts in: ") + (int) Math.ceil(m.phaseTime)
                    : tr("время закупки: ", "buy time left: ") + Math.max(0, (int) Math.ceil(left));
            ui.text(tl, x + w - 24, y + 52, 14, SUB, Ui.RIGHT, false);
        } else ui.text(ffa ? tr("Выдаётся при следующем появлении", "Given on your next spawn") : tr("Бесплатно в командном бою", "Free in team deathmatch"),
                x + w - 24, y + 24, 15, SUB, Ui.RIGHT, false);
        Team side = m.sideOf(h.squad);
        int sd = side.side;
        Weapon[][] cats = {
                {Weapon.GLOCK, Weapon.USP, Weapon.DEAGLE, Weapon.REVOLVER},
                {Weapon.MP5, Weapon.UMP, Weapon.P90},
                {Weapon.GALIL, Weapon.FAMAS, Weapon.AK, Weapon.M4},
                {Weapon.SCOUT, Weapon.AWP},
                {Weapon.PUMP, Weapon.AUTOSHOT},
                {Weapon.HE, Weapon.FLASH, Weapon.SMOKE, Weapon.MOLOTOV, Weapon.INCENDIARY},
                {Weapon.KEVLAR, Weapon.HELMET, Weapon.DEFUSER}};
        String[] names = {tr("Пистолеты", "Pistols"), tr("Пистолеты-пулемёты", "SMGs"), tr("Винтовки", "Rifles"), tr("Снайперские", "Snipers"),
                tr("Дробовики", "Shotguns"), tr("Гранаты", "Grenades"), tr("Снаряжение", "Gear")};
        int nc = comp ? cats.length : 5;
        float colW = (w - 48 - (nc - 1) * 10) / nc;
        float cy0 = y + 84;
        hoverBuy = null;
        for (int c = 0; c < nc; c++) {
            float cx = x + 24 + c * (colW + 10);
            ui.textFit(names[c], cx + 2, cy0, colW - 4, 15, SUB, Ui.LEFT, true);
            float iy = cy0 + 26;
            for (Weapon wp : cats[c]) {
                if (!wp.allowed(sd)) continue;
                int price = comp ? (wp == Weapon.HELMET && h.armor >= 100 ? 350 : wp.price) : 0;
                boolean owned = owns(h, wp);
                boolean afford = h.money >= price || !comp;
                boolean hov = ui.hover(cx, iy, colW, 76);
                if (hov) {
                    ui.markHover("buy" + wp.name());
                    hoverBuy = wp;
                }
                float t = ui.anim("buy" + wp.name(), hov ? 1 : 0, 14);
                ui.rect(cx, iy, colW, 76, 10, owned ? 0x3A5BD6A0 : Ui.mix(0x22FFFFFF, 0x40FFFFFF, t));
                if (hov) ui.outline(cx, iy, colW, 76, 10, 2, afford ? ACCENT : RED);
                float[] ic = wp.gun() || wp.grenade() ? app.platform.icons().weapon(wp, app.settings.skin(wp)) : null;
                if (ic != null) iconInto(ic, cx + 8, iy + 4, colW - 16, 40, afford ? 1 : 0.45f);
                else gearIcon(wp, cx + colW / 2, iy + 24, afford);
                float pw = comp ? ui.measure("$" + price, 13, true) + 8 : 0;
                ui.textFit(wp.name(app.russian), cx + 8, iy + 50, colW - 16 - pw, 13, afford ? TEXT : DIM, Ui.LEFT, true);
                if (comp) ui.text("$" + price, cx + colW - 8, iy + 50, 13, afford ? 0xFF8CE99A : RED, Ui.RIGHT, true);
                if (owned) check(ui, cx + colW - 14, iy + 14, 14, MINT);
                if (hov && ui.clicked[0]) {
                    ui.clickSound = true;
                    if (ffa) {
                        if (wp.cat.slot() == 0) m.loadoutPrimary[h.id] = wp;
                        else if (wp.cat.slot() == 1) m.loadoutPistol[h.id] = wp;
                        s.toast(tr("Выбрано: ", "Selected: ") + wp.name(app.russian));
                    } else {
                        if (s.buy(wp, false) && !comp) {
                            if (wp.cat.slot() == 0) m.loadoutPrimary[h.id] = wp;
                            else if (wp.cat.slot() == 1) m.loadoutPistol[h.id] = wp;
                        }
                    }
                }
                iy += 84;
            }
        }
        // патроны и характеристики
        float by = y + hh - 150;
        if (comp) {
            for (int sl = 0; sl < 2; sl++) {
                Player.Slot ps = h.slots[sl];
                if (ps == null) continue;
                String label = tr("Патроны: ", "Ammo: ") + ps.w.name(app.russian) + " $" + ps.w.ammoPrice();
                if (button(ui, "ammo" + sl, label, x + 24 + sl * 250, by + 96, 236, 40, 0xFF3A4157, ps.reserve < ps.w.reserve))
                    s.buy(ps.w, true);
            }
        }
        if (hoverBuy != null) {
            float sx = x + w - 380;
            ui.rect(sx - 10, by - 6, 370, 150, 12, 0x30000000);
            ui.textFit(hoverBuy.name(app.russian), sx, by, 350, 18, TEXT, Ui.LEFT, true);
            if (hoverBuy.gun()) app.menus.weaponStats(hoverBuy, sx, by + 26, 350);
            else ui.wrap(gearInfo(hoverBuy), sx, by + 28, 350, 14, 19, SUB, Ui.LEFT, false, 5);
        }
        ui.text(tr("B или Esc — закрыть", "B or Esc — close"), x + 24, y + hh - 28, 13, DIM, Ui.LEFT, false);
    }

    private boolean owns(Player h, Weapon w) {
        return switch (w) {
            case KEVLAR -> h.armor >= 100;
            case HELMET -> h.armor >= 100 && h.helmet;
            case DEFUSER -> h.defuser;
            case HE, FLASH, SMOKE, MOLOTOV, INCENDIARY -> h.count(w) > 0;
            default -> {
                int sl = w.cat.slot();
                yield sl >= 0 && sl < 2 && h.slots[sl] != null && h.slots[sl].w == w;
            }
        };
    }

    private void gearIcon(Weapon w, float cx, float cy, boolean on) {
        int c = on ? SKY : DIM;
        switch (w) {
            case KEVLAR -> {
                ui.rect(cx - 14, cy - 14, 28, 20, 5, c);
                ui.tri(cx - 14, cy + 4, cx + 14, cy + 4, cx, cy + 18, c);
            }
            case HELMET -> {
                ui.rect(cx - 14, cy - 10, 28, 18, 5, c);
                ui.tri(cx - 14, cy + 6, cx + 14, cy + 6, cx, cy + 18, c);
                ui.circle(cx, cy - 14, 9, c);
            }
            default -> {
                ui.rect(cx - 9, cy - 12, 18, 26, 5, on ? MINT : DIM);
                ui.rect(cx - 4, cy - 17, 8, 8, 2, on ? MINT : DIM);
            }
        }
    }

    private String gearInfo(Weapon w) {
        return switch (w) {
            case KEVLAR -> tr("Снижает урон по телу. Без шлема выстрел в голову опасен.", "Reduces body damage. Without a helmet headshots hurt.");
            case HELMET -> tr("Жилет и шлем: защищают тело и голову.", "Vest and helmet: protects body and head.");
            case DEFUSER -> tr("Разминирование за 5 секунд вместо 10.", "Defuse in 5 seconds instead of 10.");
            case HE -> tr("Взрывается через секунду, наносит урон в радиусе.", "Explodes after a moment, damaging everyone nearby.");
            case FLASH -> tr("Ослепляет всех, кто смотрит на вспышку.", "Blinds everyone looking at it.");
            case SMOKE -> tr("Облако дыма на 18 секунд, тушит огонь.", "An 18-second smoke cloud, puts out fire.");
            case MOLOTOV, INCENDIARY -> tr("Поджигает землю: перекрывает проход на 7 секунд.", "Sets the ground on fire for 7 seconds.");
            default -> "";
        };
    }

    // ---------------------------------------------------------------- пауза и итоги

    private void pauseMenu() {
        ui.rect(0, 0, ui.W, ui.H, 0, 0xA0080A10);
        float w = 380, h = confirmLeave ? 230 : 300, x = ui.W / 2 - w / 2, y = ui.H / 2 - h / 2;
        panel(ui, x, y, w, h, 0xF0161B28);
        if (confirmLeave) {
            ui.text(tr("Покинуть матч?", "Leave the match?"), x + w / 2, y + 26, 24, TEXT, Ui.CENTER, true);
            ui.wrap(tr("Прогресс этого матча не засчитается.", "This match will not count."), x + 30, y + 66, w - 60, 15, 20, SUB, Ui.CENTER, false, 2);
            if (button(ui, "pl-yes", tr("Выйти", "Leave"), x + 30, y + 130, w - 60, 46, RED, true)) {
                confirmLeave = false;
                app.leaveMatch();
            }
            if (button(ui, "pl-no", tr("Остаться", "Stay"), x + 30, y + 130 + 54, w - 60, 40, 0xFF3A4157, true)) confirmLeave = false;
            return;
        }
        ui.text(tr("Пауза", "Paused"), x + w / 2, y + 22, 28, TEXT, Ui.CENTER, true);
        float by = y + 80;
        if (button(ui, "p-resume", tr("Продолжить", "Resume"), x + 30, by, w - 60, 50, ACCENT, true)) s().paused = false;
        by += 62;
        if (button(ui, "p-settings", tr("Настройки", "Settings"), x + 30, by, w - 60, 46, 0xFF3A4157, true)) {
            app.settingsBack = App.Page.GAME;
            app.page = App.Page.SETTINGS;
        }
        by += 58;
        if (button(ui, "p-leave", tr("Покинуть матч", "Leave match"), x + 30, by, w - 60, 46, 0xFF5A2E36, true)) confirmLeave = true;
    }

    private void endScreen(float dt) {
        Session s = s();
        Match m = s.m;
        Player h = s.human;
        endAnim = Math.min(1, endAnim + dt * 1.5f);
        ui.rect(0, 0, ui.W, ui.H, 0, 0xB0080A10);
        float w = Math.min(720, ui.W - 60), x = ui.W / 2 - w / 2, y = 50;
        int c = s.resultCode > 0 ? MINT : s.resultCode < 0 ? RED : GOLD;
        String title = s.resultCode > 0 ? tr("ПОБЕДА!", "VICTORY!") : s.resultCode < 0 ? tr("ПОРАЖЕНИЕ", "DEFEAT") : tr("НИЧЬЯ", "DRAW");
        float sc = 1 + (1 - endAnim) * 0.4f;
        ui.textOutline(title, ui.W / 2, y, 56 * sc, c, 0xFF1A1426, Ui.CENTER, true);
        String score = m.cfg.mode == Mode.COMPETITIVE || m.cfg.mode == Mode.TDM
                ? (h.squad == Team.Squad.BLUE ? scoreOf(Team.Squad.BLUE) + " : " + scoreOf(Team.Squad.RED) : scoreOf(Team.Squad.RED) + " : " + scoreOf(Team.Squad.BLUE))
                : tr("Лучший: ", "Top: ") + (m.topPlayer() == null ? "" : m.topPlayer().name);
        ui.textShadow(score, ui.W / 2, y + 74, 26, TEXT, Ui.CENTER, true);
        float py = y + 124;
        panel(ui, x, py, w, 330, 0xF0161B28);
        // личная статистика
        String[][] st = {{tr("Убийства", "Kills"), String.valueOf(h.kills)}, {tr("Смерти", "Deaths"), String.valueOf(h.deaths)},
                {tr("Помощь", "Assists"), String.valueOf(h.assists)}, {tr("В голову", "Headshots"), String.valueOf(h.headshots)},
                {"MVP", String.valueOf(h.mvps)}, {tr("Очки", "Score"), String.valueOf(h.score)}};
        float cw = (w - 48 - 50) / 6;
        for (int i = 0; i < st.length; i++) {
            float bx = x + 24 + i * (cw + 10);
            ui.rect(bx, py + 20, cw, 62, 10, 0x1EFFFFFF);
            ui.textFit(st[i][0], bx + cw / 2, py + 28, cw - 10, 12, SUB, Ui.CENTER, false);
            ui.textFit(st[i][1], bx + cw / 2, py + 46, cw - 10, 24, TEXT, Ui.CENTER, true);
        }
        // опыт
        float ly = py + 100;
        for (int i = 0; i < s.xpLines.size(); i++) {
            String[] l = s.xpLines.get(i);
            float a = MathUtil.clamp(endAnim * 6 - i * 0.6f, 0, 1);
            ui.textFit(l[0], x + 30, ly, w / 2, 16, Ui.alpha(SUB, a), Ui.LEFT, false);
            ui.text(l[1] + " XP", x + w - 30, ly, 16, Ui.alpha(ACCENT, a), Ui.RIGHT, true);
            ly += 24;
        }
        Profile p = app.profile;
        float by = py + 270;
        ui.textFit(tr("Уровень ", "Level ") + p.level + (s.levelsGained > 0 ? tr("  · новый уровень!", "  · level up!") : "") + "  ·  +" + s.xpGained + " XP",
                x + 30, by - 26, w - 60, 16, s.levelsGained > 0 ? GOLD : TEXT, Ui.LEFT, true);
        float k = p.xp / (float) Profile.need(p.level) * MathUtil.smooth(endAnim);
        ui.rect(x + 30, by, w - 60, 12, 6, 0x26FFFFFF);
        ui.rect(x + 30, by, Math.max(12, (w - 60) * k), 12, 6, ACCENT);
        float bty = py + 350;
        if (button(ui, "e-menu", tr("В меню", "Main menu"), x, bty, w / 2 - 6, 54, 0xFF3A4157, true)) {
            endAnim = 0;
            app.leaveMatch();
        }
        if (button(ui, "e-again", tr("Ещё матч", "Play again"), x + w / 2 + 6, bty, w / 2 - 6, 54, ACCENT, true)) {
            endAnim = 0;
            app.startMatch(m.cfg.mode);
        }
    }

    private int scoreOf(Team.Squad sq) {
        Match m = s().m;
        if (m.cfg.mode == Mode.TDM) return teamKills(sq);
        return sq == Team.Squad.BLUE ? m.scoreBlue : m.scoreRed;
    }

    // ================================================================== ввод

    public void key(int key, boolean repeat) {
        Session s = s();
        if (s.finished) return;
        if (s.chatOpen) {
            if (key == Keys.ENTER || key == Keys.KP_ENTER) {
                s.say(s.chatText.toString());
                s.chatText.setLength(0);
                s.chatOpen = false;
            } else if (key == Keys.ESCAPE) {
                s.chatText.setLength(0);
                s.chatOpen = false;
            } else if (key == Keys.BACKSPACE && s.chatText.length() > 0) s.chatText.setLength(s.chatText.length() - 1);
            return;
        }
        if (repeat) return;
        if (key == Keys.ESCAPE) {
            if (s.buyOpen) s.buyOpen = false;
            else if (s.radioMenu >= 0) s.radioMenu = -1;
            else if (confirmLeave) confirmLeave = false;
            else s.paused = !s.paused;
            return;
        }
        if (s.paused) return;
        Player h = s.human;
        switch (key) {
            case Keys.B -> {
                Mode md = s.m.cfg.mode;
                if (md == Mode.GUNGAME) s.toast(tr("В гонке вооружений оружие выдаётся за убийства", "Gun Game gives weapons for kills"));
                else if (md == Mode.COMPETITIVE && !s.m.canBuy(h) && !s.buyOpen)
                    s.toast(h.alive ? tr("Покупать можно только на базе в начале раунда", "You can only buy at spawn early in the round") : tr("Вы выбыли", "You are dead"));
                else s.buyOpen = !s.buyOpen;
            }
            case Keys.Z -> s.radioMenu = s.radioMenu == 0 ? -1 : 0;
            case Keys.X -> s.radioMenu = s.radioMenu == 1 ? -1 : 1;
            case Keys.C -> s.radioMenu = s.radioMenu == 2 ? -1 : 2;
            case Keys.T, Keys.Y, Keys.ENTER -> {
                s.chatOpen = true;
                s.chatText.setLength(0);
                skipChar = key != Keys.ENTER;
            }
            case Keys.F1 -> hidden = !hidden;
            case Keys.R -> s.pressReload();
            case Keys.G -> s.pressDrop();
            case Keys.E -> s.pressUse();
            case Keys.SPACE -> {
                if (!h.alive) s.thirdPerson = !s.thirdPerson;
                else s.pressJump();
            }
            case Keys.Q -> s.pressSlot(h.previous);
            default -> {
                if (key >= Keys.N1 && key <= Keys.N9) {
                    int n = key - Keys.N1;
                    if (s.radioMenu >= 0) {
                        Radio[] items = Radio.menu(s.radioMenu);
                        if (n < items.length) s.radio(items[n]);
                        s.radioMenu = -1;
                    } else if (n <= 4) {
                        if (n == 3 && h.current == 3) s.pressNade();
                        else s.pressSlot(n);
                    }
                }
            }
        }
    }

    private boolean skipChar;

    public void charTyped(char c) {
        Session s = s();
        if (skipChar) {
            skipChar = false;
            return;
        }
        if (s.chatOpen && c >= 32 && s.chatText.length() < 90) s.chatText.append(c);
    }

    public void mouseButton(int button) {
        Session s = s();
        if (!app.cursorLocked()) return;
        Player h = s.human;
        if (!h.alive) {
            s.cycleSpectate(button == 1 ? -1 : 1);
            return;
        }
        if (button == 0) s.pressFire();
        else if (button == 1) s.pressAim();
    }

    public void scroll(float d) {
        Session s = s();
        if (!app.cursorLocked() || !s.human.alive) return;
        Player h = s.human;
        int dir = d > 0 ? -1 : 1;
        int cur = h.current;
        for (int i = 1; i <= 5; i++) {
            int n = Math.floorMod(cur + dir * i, 5);
            boolean ok = n == 3 ? h.grenadeCount() > 0 : n == 4 ? h.hasBomb : h.slots[n] != null;
            if (ok) {
                s.pressSlot(n);
                return;
            }
        }
    }
}
