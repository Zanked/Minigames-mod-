package com.example.miniconsole.diner;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyLink;
import com.example.miniconsole.diner.net.PartyMsg;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * BUNNY'S DINER — ночная хоррор-смена в забегаловке на весь экран (запускается с ретро-телевизора). Движок (рендер «как на PS1», мир и логика) лежит в client/bunny и не знает про
 * Minecraft; здесь только связка: кадр уходит в одну динамическую текстуру, мышь и WASD опрашиваются напрямую, звук идёт
 * через DinerSounds.BUNNY, а весь текст интерфейса рисуется шрифтом Minecraft (кириллица и латиница без «квадратиков»).
 * <p>
 * Экраны: заставка с меню, карточка ночи, смена (HUD), пауза с настройками, записка, список записок, итоги ночи,
 * провал, концовка, подтверждение новой игры.
 */
final class DinerGame {
    // ------------------------------------------------------------------ цвета
    private static final int TXT = 0xFFE8E0D0;
    private static final int TXT_D = 0xFF9A90A8;
    private static final int ACC = 0xFFE07AF0;
    private static final int GOOD = 0xFFB8E0A0;
    private static final int BAD = 0xFFE87060;
    private static final int PANEL = 0xE0100C14;
    private static final int PAPER = 0xFFE4DECE;
    private static final int INK = 0xFF2A2420;

    // ------------------------------------------------------------------ экраны
    private static final int U_TITLE = 0;
    private static final int U_CARD = 1;
    private static final int U_PLAY = 2;
    private static final int U_PAUSE = 3;
    private static final int U_NOTE = 4;
    private static final int U_NOTES = 5;
    private static final int U_RESULT = 6;
    private static final int U_FAIL = 7;
    private static final int U_ENDING = 8;
    private static final int U_CONFIRM = 9;
    private static final int U_SETTINGS = 10;
    private static final int U_LOBBY = 11;
    private static final int U_ROOM = 12;
    private static final int U_SHOP = 13;

    // ---- кнопки
    private static final int B_CONTINUE = 1;
    private static final int B_NEW = 2;
    private static final int B_SOUND = 3;
    private static final int B_HINTS = 4;
    private static final int B_SENS = 5;
    private static final int B_INVERT = 6;
    private static final int B_EXIT = 7;
    private static final int B_RESUME = 8;
    private static final int B_NOTES = 9;
    private static final int B_MENU = 10;
    private static final int B_NEXT = 11;
    private static final int B_RETRY = 12;
    private static final int B_YES = 13;
    private static final int B_NO = 14;
    private static final int B_BACK = 15;
    private static final int B_SETTINGS = 16;
    private static final int B_NOTE0 = 20;   // 20..24
    private static final int B_COOP = 30;
    private static final int B_CREATE = 31;
    private static final int B_LEAVE = 32;
    private static final int B_START = 33;
    private static final int B_ROOMNIGHT = 34;
    private static final int B_LOBBYBACK = 35;
    private static final int B_REOPEN = 36;
    private static final int B_ENDLESS = 40;
    private static final int B_SHOP = 41;
    private static final int B_SHOPBACK = 42;
    private static final int B_UP0 = 50;     // 50..55
    private static final int B_ROOM0 = 100;  // 100 + номер комнаты в списке

    private record Btn(int id, int x, int y, int w, int h) {
    }

    // ------------------------------------------------------------------ состояние
    private static BunnyProgress P;
    private final DinerOs os;
    private BunnyEngine eng;
    private BunnyParty party;
    private int roomNight = 1;
    private int ui = U_TITLE;
    private int uiBack = U_PLAY;    // куда вернуться из записки
    private int settingsBack = U_TITLE;
    private int shopBack = U_TITLE;
    private int logoBottom;         // низ пиксельного заголовка в координатах окна
    private boolean exit;
    private GuiGraphics g;
    private int rx;
    private int ry;
    private int rw;
    private int rh;
    private int mx;
    private int my;
    private long lastMs;
    private long uiAt;
    private final List<Btn> btns = new ArrayList<>();
    private int sel;
    private int noteOpen;
    private int scroll;
    private int scrollMax;
    private boolean useQueued;
    private boolean refuseQueued;
    private boolean doneShown;
    private long phaseAt;
    private int lastPhase = -1;
    private final float[] md = new float[2];
    private int lastMx = Integer.MIN_VALUE;
    private int lastMy;

    // ---- кадр
    private DynamicTexture tex;
    /** Сколько GUI-единиц в одном пикселе кадра игры. */
    private float pxScale = 1.0F;
    private ResourceLocation texId;

    // ---- звук: петли по каналам
    private final Loop[] loops = new Loop[3];
    private final String[] loopIds = {"", "", ""};
    private volatile long lastFrameWall;

    DinerGame(DinerOs os) {
        this.os = os;
    }

    // ------------------------------------------------------------------ прогресс (общий с витриной Steam)
    static BunnyProgress progress() {
        if (P == null) {
            Minecraft mc = Minecraft.getInstance();
            String key = mc.player != null ? mc.player.getUUID().toString() : "local";
            Path dir = mc.gameDirectory.toPath().resolve("config").resolve("miniconsole");
            P = BunnyProgress.load(dir, key);
        }
        return P;
    }

    boolean exitRequested() {
        boolean e = exit;
        if (e) {
            exit = false;
            stopAll();
            BunnyMouse.release();
        }
        return e;
    }

    boolean hasFocus() {
        return false;
    }

    void opened(long nowMs) {
        progress();
        P.installed = true;
        P.save();
        exit = false;
        lastMs = nowMs;
        if (eng == null) {
            eng = new BunnyEngine(P, new BunnyEngine.Sound() {
                @Override
                public void sfx(String id, float pitch, float vol) {
                    playSfx(id, pitch, vol);
                }

                @Override
                public void loop(int channel, String id, float vol) {
                    playLoop(channel, id, vol);
                }

                @Override
                public void sfx3(String id, float pitch, float vol, float angle) {
                    playSfx3(id, pitch, vol, angle);
                }
            });
            party = new BunnyParty(eng, PartyLink.client(PartyMsg.G_DINER));
        }
        party.leave();
        eng.title();
        setUi(U_TITLE);
    }

    void closed() {
        if (party != null) {
            party.leave();
        }
        BunnyMouse.release();
        stopAll();
        if (P != null) {
            P.save();
        }
        if (tex != null) {
            Minecraft.getInstance().getTextureManager().release(texId);
            tex = null;
        }
    }

    private void setUi(int u) {
        ui = u;
        uiAt = Util.getMillis();
        sel = 0;
        scroll = 0;
        if (u != U_PLAY && u != U_NOTE) {
            BunnyMouse.release();
        }
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics gg, int[] c, int mouseX, int mouseY, long nowMs) {
        this.g = gg;
        this.rx = c[0];
        this.ry = c[1];
        this.rw = c[2];
        this.rh = c[3];
        this.mx = mouseX;
        this.my = mouseY;
        progress();
        lastFrameWall = Util.getMillis();
        float dt = Math.min(0.1F, Math.max(0.0F, (nowMs - lastMs) / 1000.0F));
        lastMs = nowMs;
        btns.clear();
        if (eng == null) {
            opened(nowMs);
        }
        step(dt);
        // размер кадра: целое число физических пикселей на пиксель игры (около 3.5), чтобы все «пиксели» были одной
        // ширины — при дробном масштабе часть столбцов шире других, и картинка рябит при повороте камеры
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        double physW = rw * gs;
        double physH = rh * gs;
        double target = Math.max(120.0, Math.min(BunnyEngine.MAX_H, physH / 3.5));
        int pk = Math.max(1, (int) Math.round(physH / target));
        while ((int) Math.ceil(physH / pk) > BunnyEngine.MAX_H || (int) Math.ceil(physW / pk) > BunnyEngine.MAX_W) {
            pk++;
        }
        int fh = Math.max(16, (int) Math.ceil(physH / pk));
        int fw = Math.max(16, (int) Math.ceil(physW / pk));
        float frameScale = (float) (pk / gs);
        this.pxScale = frameScale;
        RenderSystem.enableBlend();
        g.fill(rx, ry, rx + rw, ry + rh, 0xFF000000);
        if (ui != U_CARD) {
            eng.render(fw, fh);
            if (ui == U_TITLE || ui == U_CONFIRM || (ui == U_SETTINGS && settingsBack == U_TITLE)) {
                logo();
            }
            upload();
            int ew = eng.frameW();
            int eh = eng.frameH();
            if (ew == fw && eh == fh) {
                g.enableScissor(rx, ry, rx + rw, ry + rh);
                g.pose().pushPose();
                g.pose().translate(rx, ry, 0.0F);
                g.pose().scale(frameScale, frameScale, 1.0F);
                g.blit(texId, 0, 0, ew, eh, 0.0F, 0.0F, ew, eh, BunnyEngine.MAX_W, BunnyEngine.MAX_H);
                g.pose().popPose();
                g.disableScissor();
            } else {
                g.blit(texId, rx, ry, rw, rh, 0.0F, 0.0F, ew, eh, BunnyEngine.MAX_W, BunnyEngine.MAX_H);
            }
        }
        switch (ui) {
            case U_TITLE -> renderTitle();
            case U_CARD -> renderCard();
            case U_PLAY -> renderHud();
            case U_PAUSE -> renderPause();
            case U_NOTE -> renderNote();
            case U_NOTES -> renderNotes();
            case U_RESULT -> renderResult();
            case U_FAIL -> renderFail();
            case U_ENDING -> renderEnding();
            case U_CONFIRM -> renderConfirm();
            case U_SETTINGS -> renderSettings();
            case U_SHOP -> renderShop();
            case U_LOBBY -> renderLobby();
            case U_ROOM -> renderRoom();
            default -> {
            }
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        lastMx = mx;
        lastMy = my;
    }

    /** Ввод и шаг игры по текущему экрану. */
    private void step(float dt) {
        // комната живёт на всех экранах: сердцебиение, старт смены, уход хозяина
        int ev = party.tick(dt, ui == U_LOBBY);
        if (ev == BunnyParty.STARTED) {
            stopAll();
            lastPhase = -1;
            BunnyMouse.release();
            setUi(U_CARD);
            sfx("night_start", 1.0F, 0.9F);
        } else if (ev == BunnyParty.ROOM) {
            stopAll();
            setUi(U_ROOM);
        } else if (ev == BunnyParty.LOST) {
            stopAll();
            setUi(U_LOBBY);
        }
        if (ui == U_LOBBY && party.net.inRoom() && !party.net.started) {
            setUi(U_ROOM);
        } else if (ui == U_ROOM && !party.net.inRoom()) {
            setUi(U_LOBBY);
        }
        if (ui == U_TITLE || ui == U_CONFIRM || ui == U_LOBBY || ui == U_ROOM || (ui == U_SETTINGS && settingsBack == U_TITLE)) {
            eng.update(dt, 0, 0, false, 0, 0, false, false);
            playLoop(0, "amb_diner", 0.4F);
            return;
        }
        if (ui == U_CARD) {
            party.send(dt, false, false);
            if (Util.getMillis() - uiAt > 3800L) {
                beginPlay();
            }
            return;
        }
        if (ui != U_PLAY) {
            // пауза, записка, итоги: в одиночной игре мир стоит, в совместной смена идёт дальше
            if (party.online()) {
                eng.update(dt, 0, 0, false, 0, 0, false, false);
                party.send(dt, false, false);
                if (ui != U_RESULT && ui != U_FAIL && ui != U_ENDING) {
                    watchPhase();
                }
            }
            return;
        }
        long win = Minecraft.getInstance().getWindow().getWindow();
        float mxIn = 0.0F;
        float mzIn = 0.0F;
        if (down(win, 87)) {
            mzIn += 1.0F;
        }
        if (down(win, 83)) {
            mzIn -= 1.0F;
        }
        if (down(win, 68)) {
            mxIn += 1.0F;
        }
        if (down(win, 65)) {
            mxIn -= 1.0F;
        }
        boolean run = down(win, 340) || down(win, 344);
        boolean useHeld = down(win, 69);
        BunnyMouse.delta(md);
        float sens = 0.0032F * P.sens;
        float lookX = md[0] * sens;
        float lookY = md[1] * sens;
        if (down(win, 263)) {
            lookX -= dt * 2.2F;
        }
        if (down(win, 262)) {
            lookX += dt * 2.2F;
        }
        if (down(win, 265)) {
            lookY -= dt * 1.4F;
        }
        if (down(win, 264)) {
            lookY += dt * 1.4F;
        }
        boolean use = useQueued;
        useQueued = false;
        boolean refuse = refuseQueued;
        refuseQueued = false;
        eng.update(dt, mxIn, mzIn, run, lookX, lookY, use, useHeld, refuse);
        party.send(dt, use, useHeld, refuse);
        int n = eng.takeOpenNote();
        if (n >= 0) {
            noteOpen = n;
            uiBack = U_PLAY;
            setUi(U_NOTE);
            return;
        }
        watchPhase();
    }

    /** Смена закончилась — через мгновение показать итоги. */
    private void watchPhase() {
        int ph = eng.phase();
        if (ph != lastPhase) {
            lastPhase = ph;
            phaseAt = Util.getMillis();
        }
        if ((ph == BunnyEngine.DONE || ph == BunnyEngine.FAILED || ph == BunnyEngine.ENDING) && Util.getMillis() - phaseAt > 1300L) {
            setUi(ph == BunnyEngine.DONE ? U_RESULT : (ph == BunnyEngine.FAILED ? U_FAIL : U_ENDING));
        }
    }

    private static boolean down(long win, int key) {
        return InputConstants.isKeyDown(win, key);
    }

    private void beginPlay() {
        setUi(U_PLAY);
        lastPhase = -1;
        BunnyMouse.capture(rx + rw / 2.0, ry + rh / 2.0);
    }

    private void startEndlessCard() {
        eng.startEndless();
        P.started = true;
        P.save();
        setUi(U_CARD);
        sfx("night_start", 0.85F, 0.9F);
    }

    private void startCard(int night) {
        eng.startNight(night);
        P.started = true;
        P.save();
        setUi(U_CARD);
        sfx("night_start", 1.0F, 0.9F);
    }

    // ------------------------------------------------------------------ текстура кадра
    private void upload() {
        if (tex == null) {
            tex = new DynamicTexture(new NativeImage(BunnyEngine.MAX_W, BunnyEngine.MAX_H, false));
            texId = ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, "bunny_frame");
            Minecraft.getInstance().getTextureManager().register(texId, tex);
        }
        NativeImage img = tex.getPixels();
        if (img == null) {
            return;
        }
        int[] px = eng.pixels();
        int w = eng.frameW();
        int h = eng.frameH();
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int p = px[row + x];
                img.setPixelRGBA(x, y, 0xFF000000 | ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >> 16) & 0xFF));   // ARGB -> ABGR
            }
        }
        tex.upload();
    }

    /** Заголовок пиксельным шрифтом прямо в кадр (до заливки в текстуру). */
    private void logo() {
        String t = "BUNNY'S DINER";
        int fw = eng.frameW();
        int sc = Math.max(1, Math.min(3, (fw - 20) / BunnyEngine.pixelTextWidth(t, 1)));
        int tw = BunnyEngine.pixelTextWidth(t, sc);
        int x = (fw - tw) / 2;
        int y = 10;
        eng.pixelText(t, x + sc, y + sc, sc, 0xFF1A0820);
        eng.pixelText(t, x, y, sc, 0xFFF08CF8);
        logoBottom = Math.round((y + 8 * sc) * pxScale);
    }

    // ------------------------------------------------------------------ текст с обводкой
    private void out(String s, int x, int y, int color) {
        int sh = color & 0xFF000000;   // чёрная обводка той же прозрачности
        os.tx(g, s, x + 1, y, sh);
        os.tx(g, s, x - 1, y, sh);
        os.tx(g, s, x, y + 1, sh);
        os.tx(g, s, x, y - 1, sh);
        os.tx(g, s, x, y, color);
    }

    private void outF(String s, int x, int y, int maxW, int color) {
        out(os.ell(s, maxW), x, y, color);
    }

    private void outCenter(String s, int cx, int y, int maxW, int color) {
        String t = os.ell(s, maxW);
        out(t, cx - os.fnt().width(t) / 2, y, color);
    }

    /** Крупный текст (x2) по центру. */
    private void big(String s, int cx, int y, int color) {
        int maxW = rw - 16;
        float k = os.fnt().width(s) * 2 <= maxW ? 2.0F : 1.0F;
        g.pose().pushPose();
        g.pose().translate(cx, y, 0.0F);
        g.pose().scale(k, k, 1.0F);
        String t = os.ell(s, (int) (maxW / k));
        out(t, -os.fnt().width(t) / 2, 0, color);
        g.pose().popPose();
    }

    private static int alpha(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 255) * a)));
        return (al << 24) | (color & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ кнопки
    private int button(int id, String label, int cx, int y, int w) {
        int bw = Math.min(w, rw - 16);
        int x = cx - bw / 2;
        int h = 16;
        int idx = btns.size();
        btns.add(new Btn(id, x, y, bw, h));
        boolean over = DinerOs.in(mx, my, x, y, bw, h);
        if (over && (mx != lastMx || my != lastMy)) {
            sel = idx;   // мышь сдвинулась на кнопку — она и выбрана (одна подсветка на мышь и клавиатуру)
        }
        boolean hot = sel == idx;
        g.fill(x, y, x + bw, y + h, hot ? 0xE0402048 : 0xC0181220);
        g.fill(x, y, x + bw, y + 1, hot ? ACC : 0xFF3A2E44);
        g.fill(x, y + h - 1, x + bw, y + h, 0xFF0A060C);
        os.txfCenter(g, label, cx, y + 4, bw - 8, hot ? 0xFFFFFFFF : TXT);
        return y + h + 3;
    }

    private int menuW(String... labels) {
        return Math.max(120, os.maxW(labels) + 24);
    }

    private String onOff(boolean b) {
        return b ? Tr.t("вкл") : Tr.t("выкл");
    }

    private String[] settingsLabels() {
        return new String[]{Tr.t("Звук: ") + onOff(P.sound), Tr.t("Подсказки: ") + onOff(P.hints),
                Tr.t("Мышь: ") + Math.round(P.sens * 100.0F) + "%", Tr.t("Инверсия мыши: ") + onOff(P.invertY)};
    }

    private int settingsButtons(int cx, int y, int w) {
        String[] s = settingsLabels();
        y = button(B_SOUND, s[0], cx, y, w);
        y = button(B_HINTS, s[1], cx, y, w);
        y = button(B_SENS, s[2], cx, y, w);
        return button(B_INVERT, s[3], cx, y, w);
    }

    // ------------------------------------------------------------------ экраны
    private void renderTitle() {
        int cx = rx + rw / 2;
        String cont = P.started ? (P.finished && P.night >= BunnyProgress.NIGHTS ? Tr.t("Ночь 5 (ещё раз)") : Tr.t("Продолжить · ночь ") + P.night) : null;
        String sub = Tr.t("Ночная смена в забегаловке. Что-то здесь не так.");
        int subY = ry + logoBottom + 4;
        outCenter(sub, cx, subY, rw - 12, TXT_D);
        String together = Tr.t("Смена вместе (до 3)");
        String endlessL = Lore.endlessTitle() + (P.endlessBest > 0 ? Lore.t(" · рекорд ", " · best ") + P.endlessBest : "");
        String shopL = Lore.t("Улучшения · $", "Upgrades · $") + P.money;
        int w = menuW(cont == null ? "" : cont, Tr.t("Новая игра"), together, Tr.t("Настройки"), Tr.t("Выйти"), endlessL, shopL);
        int count = (cont != null ? 5 : 4) + (P.finished ? 1 : 0) + (P.started ? 1 : 0);
        int y = Math.max(subY + 16, ry + rh - count * 19 - 14);
        g.fill(rx, y - 6, rx + rw, ry + rh, 0x66000000);
        if (cont != null) {
            y = button(B_CONTINUE, cont, cx, y, w);
        }
        if (P.finished) {
            y = button(B_ENDLESS, endlessL, cx, y, w);
        }
        y = button(B_NEW, Tr.t("Новая игра"), cx, y, w);
        if (P.started) {
            y = button(B_SHOP, shopL, cx, y, w);
        }
        y = button(B_COOP, together, cx, y, w);
        y = button(B_SETTINGS, Tr.t("Настройки"), cx, y, w);
        button(B_EXIT, Tr.t("Выйти"), cx, y, w);
        if (!P.notes.isEmpty()) {
            outF(Tr.t("Записки: ") + P.notes.size() + "/" + BunnyEngine.notes(), rx + 6, ry + rh - 12, Math.max(40, (rw - w) / 2 - 12), TXT_D);
        }
    }

    private void renderShop() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xCC06040A);
        int cx = rx + rw / 2;
        int y = ry + 8;
        outCenter(Lore.t("Улучшения забегаловки", "Diner upgrades"), cx, y, rw - 12, ACC);
        y += 12;
        outCenter(Lore.t("Деньги прохождения: $", "Run money: $") + P.money + Lore.t(" · действуют до новой игры", " · last until a new game"), cx, y, rw - 12, TXT_D);
        y += 14;
        int w = Math.min(rw - 16, 320);
        for (int i = 0; i < Lore.UPGRADES.length; i++) {
            boolean own = P.upgrades.contains(Lore.UPGRADES[i]);
            String label = Lore.upgradeName(i) + (own ? Lore.t(" · куплено", " · owned") : " · $" + Lore.UPGRADE_PRICE[i]);
            y = button(own ? -1 : B_UP0 + i, label, cx, y, w);
            if (rh >= 250) {
                outCenter(Lore.upgradeDesc(i), cx, y - 1, rw - 12, own ? GOOD : TXT_D);
                y += 10;
            }
        }
        button(B_SHOPBACK, Tr.t("Назад"), cx, y + 2, menuW(Tr.t("Назад")));
    }

    private void renderSettings() {
        if (settingsBack != U_TITLE) {
            g.fill(rx, ry, rx + rw, ry + rh, 0x99000000);
        } else {
            g.fill(rx, ry, rx + rw, ry + rh, 0x88000000);
        }
        int cx = rx + rw / 2;
        String[] all = settingsLabels();
        int w = menuW(all[0], all[1], Tr.t("Мышь: 200%"), Tr.t("Инверсия мыши: выкл"), Tr.t("Назад"));
        int y = ry + Math.max(6, (rh - 5 * 19 - 18) / 2);
        outCenter(Tr.t("Настройки"), cx, y, rw - 12, ACC);
        y += 14;
        y = settingsButtons(cx, y, w);
        button(B_BACK, Tr.t("Назад"), cx, y + 2, w);
    }

    private void renderConfirm() {
        int cx = rx + rw / 2;
        int pw = Math.min(rw - 20, 260);
        int ph = 84;
        int px = cx - pw / 2;
        int py = ry + (rh - ph) / 2;
        g.fill(px, py, px + pw, py + ph, PANEL);
        g.fill(px, py, px + pw, py + 1, ACC);
        outCenter(Tr.t("Начать заново?"), cx, py + 8, pw - 12, TXT);
        List<String> l = os.wrapLines(Tr.t("Ночи и деньги сбросятся. Записки и достижения останутся."), pw - 16);
        int ly = py + 22;
        for (int i = 0; i < Math.min(2, l.size()); i++) {
            os.txfCenter(g, l.get(i), cx, ly, pw - 16, TXT_D);
            ly += 10;
        }
        int bw = (pw - 30) / 2;
        button(B_YES, Tr.t("Да"), px + 10 + bw / 2, py + ph - 22, bw);
        button(B_NO, Tr.t("Нет"), px + pw - 10 - bw / 2, py + ph - 22, bw);
    }

    private void renderCard() {
        long t = Util.getMillis() - uiAt;
        float a = Math.min(1.0F, t / 600.0F) * Math.min(1.0F, Math.max(0.0F, (3800L - t) / 600.0F));
        int cx = rx + rw / 2;
        int cy = ry + rh / 2;
        big(eng.endless() ? Lore.endlessTitle() : Tr.t("Ночь ") + eng.night(), cx, cy - 30, alpha(TXT, a));
        outCenter("12:00 AM", cx, cy - 6, rw - 16, alpha(ACC, a));
        List<String> l = os.wrapLines(eng.endless()
                ? Lore.t("Эта ночь не закончится. Каждый час гостей больше, а Тень злее. Продержись как можно дольше. Рекорд: ",
                "This night won't end. Every hour brings more guests and an angrier Shadow. Hold out as long as you can. Best: ") + P.endlessBest
                : BunnyEngine.nightLine(eng.night()), Math.min(rw - 24, 300));
        int y = cy + 12;
        for (String s : l) {
            outCenter(s, cx, y, rw - 16, alpha(TXT_D, a));
            y += 11;
        }
        List<String> rule = os.wrapLines(BunnyEngine.nightRule(eng.night()), Math.min(rw - 24, 300));
        y += 3;
        for (int i = 0; i < Math.min(3, rule.size()); i++) {
            outCenter(rule.get(i), cx, y, rw - 16, alpha(0xFFFF8A80, a));
            y += 11;
        }
        if (eng.coop()) {
            outCenter(Tr.t("Вместе: зайчат ") + (eng.mateLines().size() + 1), cx, y + 4, rw - 16, alpha(GOOD, a));
        }
        if (eng.night() == 1) {
            List<String> c = os.wrapLines(Lore.t("WASD — ходить, мышь — камера, Shift — бег, E — действие, R — отказать гостю, Esc — пауза", "WASD — walk, mouse — camera, Shift — run, E — use, R — refuse a guest, Esc — pause"), rw - 16);
            int cy2 = ry + rh - 6 - Math.min(2, c.size()) * 10;
            for (int i = 0; i < Math.min(2, c.size()); i++) {
                outCenter(c.get(i), cx, cy2 + i * 10, rw - 12, alpha(TXT_D, a * 0.8F));
            }
        }
    }

    private void renderHud() {
        if (eng.phase() == BunnyEngine.SCARE) {
            return;
        }
        int x = rx + 6;
        int y = ry + 5;
        int colW = Math.max(60, rw / 2 - 30);
        // слева: заказы, деньги, что ждут, что в лапках
        String q = eng.quota() > 0 ? Tr.t("Заказы: ") + eng.served() + "/" + eng.quota() : Tr.t("Заказы: ") + eng.served();
        out(q, x, y, eng.quota() > 0 && eng.served() >= eng.quota() ? GOOD : TXT);
        y += 10;
        String money = Tr.t("Деньги: $") + eng.money();
        out(money, x, y, TXT);
        if (eng.moneyPopT() > 0.0F) {
            out("+$" + eng.moneyPop(), x + os.fnt().width(money) + 4, y, alpha(GOOD, Math.min(1.0F, eng.moneyPopT())));
        }
        y += 12;
        List<Object[]> orders = eng.orders();
        int shown = 0;
        int maxLines = Math.max(1, (rh - 90) / 10);
        for (Object[] o : orders) {
            if (shown >= Math.min(5, maxLines)) {
                break;
            }
            outF((String) o[0], x, y, colW, (Integer) o[1]);
            y += 10;
            shown++;
        }
        String hands = eng.hands();
        if (hands != null) {
            y += 2;
            outF(Tr.t("В лапках: ") + hands, x, y, colW, 0xFFD8D0E8);
            y += 10;
        }
        if (eng.coop()) {
            y += 2;
            for (Object[] m : eng.mateLines()) {
                if (y > ry + rh - 62) {
                    break;
                }
                outF((String) m[0], x, y, colW, (Integer) m[1]);
                y += 10;
            }
            for (Object[] m : eng.mateLabels()) {
                String name = os.ell((String) m[0], 80);
                int nw = os.fnt().width(name);
                int nx = Math.max(rx + 2, Math.min(rx + rw - nw - 2, rx + Math.round((Float) m[1] * rw) - nw / 2));
                int ny = ry + Math.round((Float) m[2] * rh) - 9;
                // подпись не лезет на часы и список заказов
                boolean busy = ny < ry + 48 && (nx + nw > rx + rw - 70 || nx < rx + colW) || nx < rx + colW && ny < y || ny > ry + rh - 50;
                if (!busy) {
                    out(name, nx, ny, (Integer) m[3]);
                }
            }
        }
        // справа: время и ночь
        int right = rx + rw - 6;
        String hour = eng.hour();
        g.pose().pushPose();
        g.pose().translate(right - os.fnt().width(hour) * 2, ry + 5, 0.0F);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        out(hour, 0, 0, TXT);
        g.pose().popPose();
        String nt = Tr.t("Ночь ") + eng.night();
        out(nt, right - os.fnt().width(nt), ry + 25, TXT_D);
        int ry2 = ry + 36;
        // выносливость: только когда тратится (под номером ночи)
        float st = eng.stamina();
        if (st < 0.99F) {
            int bw = 44;
            g.fill(right - bw - 1, ry2 - 1, right + 1, ry2 + 4, 0xC0000000);
            g.fill(right - bw, ry2, right - bw + Math.round(bw * st), ry2 + 3, st < 0.3F ? BAD : 0xFFC8C0D8);
            ry2 += 8;
        }
        if (!eng.powerOn()) {
            String pw = Tr.t("Нет света");
            out(pw, right - os.fnt().width(pw), ry2, BAD);
            ry2 += 10;
        }
        if (eng.mimicsServed() > 0) {
            String ms = os.ell(Lore.t("Чужих за столами: ", "Wrong guests seated: ") + eng.mimicsServed() + "/3", rw / 2 - 10);
            out(ms, right - os.fnt().width(ms), ry2, BAD);
            ry2 += 10;
        }
        if (eng.phoneRinging() && (Util.getMillis() / 400) % 2 == 0) {
            String ph = os.ell(Lore.t("Звонит телефон", "Phone is ringing"), rw / 2 - 10);
            out(ph, right - os.fnt().width(ph), ry2, 0xFFFFE0A0);
        }
        // охота и укрытие — по центру сверху
        int topY = ry + 5;
        if (eng.hunting() && (Util.getMillis() / 300) % 2 == 0) {
            outCenter(Lore.t("ОНА ИЩЕТ", "SHE IS SEARCHING"), rx + rw / 2, topY, Math.max(60, rw / 3), 0xFFFF5040);
        }
        if (eng.hidden()) {
            int bw = Math.min(90, rw / 3);
            int bx = rx + (rw - bw) / 2;
            int by2 = topY + 12;
            outCenter(Lore.t("В укрытии · Shift — не дышать", "Hiding · Shift — hold breath"), rx + rw / 2, by2, rw - 140, 0xFFD8D0E8);
            g.fill(bx - 1, by2 + 11, bx + bw + 1, by2 + 16, 0xC0000000);
            float br = eng.breath();
            g.fill(bx, by2 + 12, bx + Math.round(bw * br), by2 + 15, br < 0.3F ? BAD : 0xFF9AD0FF);
        }
        // снизу по центру: действие, удержание, совет, реплика, сообщение
        int cx = rx + rw / 2;
        int wrapW = Math.min(rw - 24, 320);
        int by = ry + rh - 14;
        String hint = eng.hint();
        if (hint != null) {
            String h = "[E] " + hint;
            int hw = Math.min(os.fnt().width(h), rw - 16) + 8;
            g.fill(cx - hw / 2, by - 3, cx + hw / 2, by + 10, 0xA0000000);
            os.txfCenter(g, h, cx, by, rw - 16, 0xFFFFF4D8);
            by -= 16;
        }
        float hold = eng.hold();
        if (hold >= 0.0F) {
            int bw = 70;
            g.fill(cx - bw / 2 - 1, by + 6, cx + bw / 2 + 1, by + 11, 0xC0000000);
            g.fill(cx - bw / 2, by + 7, cx - bw / 2 + Math.round(bw * hold), by + 10, GOOD);
            by -= 8;
        }
        // снизу вверх: реплика гостя, затем сообщение (а если его нет — совет «что дальше»); не больше двух строк каждое
        String sub = eng.subtitle();
        if (sub != null) {
            by = linesUp(eng.subtitleWho() + ": " + sub, cx, by, wrapW, 0xFFF0E8FF, eng.subtitleAlpha());
        }
        String msg = eng.message();
        if (msg != null) {
            linesUp(msg, cx, by, wrapW, eng.messageColor(), eng.messageAlpha());
        } else {
            String next = eng.nextStep();
            if (next != null) {
                linesUp(next, cx, by, wrapW, 0xFFE8D8A8, 1.0F);
            }
        }
        if (!BunnyMouse.captured() && eng.phase() == BunnyEngine.PLAY) {
            String c = Tr.t("Клик — управлять камерой");
            int cw = Math.min(os.fnt().width(c), rw - 16) + 8;
            g.fill(cx - cw / 2, ry + rh / 2 + 14, cx + cw / 2, ry + rh / 2 + 27, 0xA0000000);
            os.txfCenter(g, c, cx, ry + rh / 2 + 17, rw - 16, TXT);
        }
    }

    /** Текст в 1–2 строки над y (снизу вверх), с тёмной подложкой; возвращает новый низ. */
    private int linesUp(String s, int cx, int y, int w, int color, float a) {
        List<String> l = os.wrapLines(s, w);
        int n = Math.min(2, l.size());
        int top = y - n * 10 + 2;
        int lw = 0;
        for (int i = 0; i < n; i++) {
            lw = Math.max(lw, os.fnt().width(l.get(i)));
        }
        lw = Math.min(lw, w) + 8;
        g.fill(cx - lw / 2, top - 2, cx + lw / 2, top + n * 10, alpha(0x90000000, a));
        for (int i = 0; i < n; i++) {
            String line = i == 1 && l.size() > 2 ? os.ell(l.get(i) + " " + l.get(2), w) : l.get(i);
            os.txfCenter(g, line, cx, top + i * 10, w, alpha(color, a));
        }
        return top - 5;
    }

    private void renderPause() {
        g.fill(rx, ry, rx + rw, ry + rh, 0x99000000);
        int cx = rx + rw / 2;
        String notes = Tr.t("Записки: ") + P.notes.size() + "/" + BunnyEngine.notes();
        String leave = party.online() ? Tr.t("Выйти из смены") : Tr.t("Выйти в меню");
        int w = menuW(Tr.t("Продолжить"), notes, Tr.t("Настройки"), leave);
        int y = ry + Math.max(6, (rh - 4 * 19 - 14) / 2);
        outCenter(party.online() ? Tr.t("Смена идёт дальше!") : Tr.t("Пауза"), cx, y, rw - 12, ACC);
        y += 14;
        y = button(B_RESUME, Tr.t("Продолжить"), cx, y, w);
        y = button(B_NOTES, notes, cx, y, w);
        y = button(B_SETTINGS, Tr.t("Настройки"), cx, y, w);
        button(B_MENU, leave, cx, y, w);
    }

    private void renderNote() {
        int pw = Math.min(rw - 16, 300);
        int px = rx + (rw - pw) / 2;
        int ph = rh - 16;
        int py = ry + 8;
        g.fill(rx, ry, rx + rw, ry + rh, 0xAA000000);
        g.fill(px, py, px + pw, py + ph, PAPER);
        g.fill(px, py, px + pw, py + 2, 0xFFB8AE98);
        os.txBoldF(g, BunnyEngine.noteTitle(noteOpen), px + 10, py + 8, pw - 20, INK);
        List<String> l = os.wrapLines(BunnyEngine.noteText(noteOpen), pw - 20);
        int lh = 10;
        int top = py + 24;
        int vis = Math.max(1, (ph - 24 - 16) / lh);
        scrollMax = Math.max(0, l.size() - vis);
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        for (int i = 0; i < vis && i + scroll < l.size(); i++) {
            os.txf(g, l.get(i + scroll), px + 10, top + i * lh, pw - 20, INK);
        }
        String foot = scrollMax > 0 ? Tr.t("Колесо — листать · E или клик — закрыть") : Tr.t("E или клик — закрыть");
        os.txfCenter(g, foot, px + pw / 2, py + ph - 12, pw - 12, 0xFF7A6E60);
    }

    private void renderNotes() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xAA000000);
        int cx = rx + rw / 2;
        int y = ry + 10;
        outCenter(Tr.t("Записки"), cx, y, rw - 12, ACC);
        y += 16;
        String[] titles = new String[BunnyEngine.notes()];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = BunnyEngine.noteTitle(i);
        }
        int w = menuW(titles);
        for (int i = 0; i < BunnyEngine.notes(); i++) {
            boolean have = P.notes.contains("n" + (i + 1));
            if (have) {
                y = button(B_NOTE0 + i, (i + 1) + ". " + BunnyEngine.noteTitle(i), cx, y, w);
            } else {
                y = button(-1, (i + 1) + ". ???", cx, y, w);
            }
        }
        button(B_BACK, Tr.t("Назад"), cx, y + 4, w);
    }

    private void renderResult() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xCC000000);
        int cx = rx + rw / 2;
        int y = ry + Math.max(8, rh / 2 - 74);
        big("6:00 AM", cx, y, ACC);
        y += 22;
        outCenter(Tr.t("Ночь ") + eng.night() + Tr.t(" пережита. Смена окончена!"), cx, y, rw - 12, TXT);
        y += 16;
        String[] rows = {Tr.t("Заказов: ") + eng.served() + "/" + eng.quota(), Tr.t("Заработано: $") + eng.earned() + Tr.t(" (чаевые $") + eng.tips() + ")",
                Tr.t("Бургеров: ") + eng.burgers() + Tr.t(" · Столиков убрано: ") + eng.cleaned(), Tr.t("Ушли без заказа: ") + eng.lost(),
                Tr.t("Всего денег: $") + P.money, Lore.t("Чужих замечено: ", "Wrong guests spotted: ") + eng.mimicsCaught()};
        for (String s : rows) {
            outCenter(s, cx, y, rw - 12, TXT_D);
            y += 11;
        }
        y += 6;
        if (party.online()) {
            coopButtons(cx, y);
            return;
        }
        int w = menuW(Tr.t("Следующая ночь"), Tr.t("В меню"));
        y = button(B_NEXT, Tr.t("Следующая ночь"), cx, y, w);
        y = button(B_SHOP, Lore.t("Улучшения", "Upgrades"), cx, y, w);
        button(B_MENU, Tr.t("В меню"), cx, y, w);
    }

    private void renderFail() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xCC000000);
        int cx = rx + rw / 2;
        int y = ry + Math.max(8, rh / 2 - 50);
        big(Tr.t("Смена провалена"), cx, y, BAD);
        y += 24;
        List<String> l = os.wrapLines(eng.failReason(), Math.min(rw - 24, 320));
        for (String s : l) {
            outCenter(s, cx, y, rw - 12, TXT);
            y += 11;
        }
        y += 8;
        if (party.online()) {
            coopButtons(cx, y);
            return;
        }
        int w = menuW(Tr.t("Повторить ночь"), Tr.t("В меню"));
        y = button(B_RETRY, Tr.t("Повторить ночь"), cx, y, w);
        button(B_MENU, Tr.t("В меню"), cx, y, w);
    }

    private void renderEnding() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xEE06040A);
        int cx = rx + rw / 2;
        int tw = Math.min(rw - 24, 320);
        int y = ry + 8;
        big(eng.secret() ? Lore.t("Смена сдана", "Shift handed over") : Tr.t("Рассвет"), cx, y, 0xFFE8B070);
        y += 22;
        List<String> l = new ArrayList<>(os.wrapLines(eng.secret() ? Lore.secretEnding() : BunnyEngine.ending(P.notes.size() >= BunnyEngine.notes()), tw));
        l.add("");
        l.add(Tr.t("BUNNY'S DINER · спасибо за смену!"));
        l.add(Tr.t("Записки: ") + P.notes.size() + "/" + BunnyEngine.notes() + Tr.t(" · Денег за все ночи: $") + P.money);
        int vis = Math.max(1, (ry + rh - (party.online() ? 45 : 26) - y) / 10);
        scrollMax = Math.max(0, l.size() - vis);
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        for (int i = 0; i < vis && i + scroll < l.size(); i++) {
            os.txfCenter(g, l.get(i + scroll), cx, y + i * 10, tw, i + scroll >= l.size() - 2 ? ACC : TXT);
        }
        if (party.online()) {
            coopButtons(cx, ry + rh - 39);
            return;
        }
        button(B_MENU, Tr.t("В меню"), cx, ry + rh - 20, menuW(Tr.t("В меню")));
    }

    private void coopButtons(int cx, int y) {
        boolean host = party.net.host();
        String again = host ? Tr.t("В комнату") : Tr.t("Ждём хозяина");
        int w = menuW(again, Tr.t("В меню"));
        y = button(host ? B_REOPEN : -1, again, cx, y, w);
        button(B_MENU, Tr.t("В меню"), cx, y, w);
    }

    // ------------------------------------------------------------------ комнаты
    private void renderLobby() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xAA000000);
        int cx = rx + rw / 2;
        int y = ry + 8;
        outCenter(Tr.t("Смена вместе"), cx, y, rw - 12, ACC);
        y += 14;
        PartyClient net = party.net;
        int w = Math.min(rw - 16, 240);
        int max = Math.max(1, (rh - 86) / 19);
        int shown = 0;
        for (int i = 0; i < net.rooms.size() && shown < max; i++) {
            PartyClient.Listing l = net.rooms.get(i);
            boolean open = !l.started() && l.count() < l.max();
            int night = 1 + Math.max(0, Math.min(4, l.settings().length > 0 ? l.settings()[0] : 0));
            String label = l.host() + " · " + Tr.t("ночь ") + night + " · " + (l.started() ? Tr.t("идёт") : l.count() + "/" + l.max());
            y = button(open ? B_ROOM0 + i : -1, label, cx, y, w);
            shown++;
        }
        if (net.rooms.isEmpty()) {
            for (String s : os.wrapLines(Tr.t("Пока никого. Создай комнату и позови друзей: им нужно открыть эту же игру в Мяу Steam."),
                    Math.min(rw - 24, 280))) {
                outCenter(s, cx, y + 4, rw - 12, TXT_D);
                y += 10;
            }
        }
        String note = BunnyParty.reason(net.notice);
        int by = ry + rh - 44;
        if (!note.isEmpty()) {
            outCenter(note, cx, by - 12, rw - 12, BAD);
        }
        by = button(B_CREATE, Tr.t("Создать комнату"), cx, by, w);
        button(B_LOBBYBACK, Tr.t("Назад"), cx, by, w);
    }

    private void renderRoom() {
        g.fill(rx, ry, rx + rw, ry + rh, 0xAA000000);
        int cx = rx + rw / 2;
        PartyClient net = party.net;
        boolean host = net.host();
        int y = ry + Math.max(6, (rh - 130) / 2);
        outCenter(host ? Tr.t("Твоя комната") : Tr.t("Комната игрока ") + net.name(0), cx, y, rw - 12, ACC);
        y += 16;
        for (int i = 0; i < PartyMsg.maxPlayers(PartyMsg.G_DINER); i++) {
            boolean in = net.present(i);
            outCenter((i + 1) + ". " + (in ? net.name(i) : Tr.t("свободно")), cx, y, rw - 16, in ? (i == net.slot ? GOOD : TXT) : TXT_D);
            y += 11;
        }
        y += 6;
        int w = Math.min(rw - 16, 200);
        int night = host ? roomNight : 1 + Math.max(0, Math.min(4, net.settings.length > 0 ? net.settings[0] : 0));
        y = button(host ? B_ROOMNIGHT : -1, Tr.t("Ночь: ") + night, cx, y, w);
        if (host) {
            boolean ready = net.count() >= 2;
            y = button(ready ? B_START : -1, ready ? Tr.t("Начать смену") : Tr.t("Ждём друзей..."), cx, y, w);
        } else {
            y = button(-1, Tr.t("Хозяин скоро начнёт"), cx, y, w);
        }
        button(B_LEAVE, Tr.t("Выйти из комнаты"), cx, y, w);
    }

    // ------------------------------------------------------------------ ввод
    boolean click(double mxx, double myy) {
        if (ui == U_PLAY) {
            if (!BunnyMouse.captured()) {
                BunnyMouse.capture(rx + rw / 2.0, ry + rh / 2.0);
            }
            return true;
        }
        if (ui == U_NOTE) {
            closeNote();
            return true;
        }
        if (ui == U_CARD) {
            beginPlay();
            return true;
        }
        for (Btn b : btns) {
            if (DinerOs.in(mxx, myy, b.x, b.y, b.w, b.h)) {
                press(b.id);
                return true;
            }
        }
        return true;
    }

    boolean scrolled(double mouseX, double mouseY, double dy) {
        if (ui == U_NOTE || ui == U_ENDING) {
            scroll = Math.max(0, Math.min(scrollMax, scroll - (int) Math.signum(dy)));
        } else if (ui == U_SETTINGS && sel >= 0 && sel < btns.size() && btns.get(sel).id == B_SENS) {
            P.sens = Math.max(0.3F, Math.min(2.5F, P.sens + (dy > 0 ? 0.1F : -0.1F)));
        }
        return true;
    }

    boolean typed(char ch) {
        return true;
    }

    boolean key(int keyCode) {
        switch (ui) {
            case U_PLAY -> {
                if (keyCode == 256 || keyCode == 80) {
                    setUi(U_PAUSE);
                    sfx("ui_click", 1.0F, 0.6F);
                } else if (keyCode == 69) {
                    useQueued = true;
                } else if (keyCode == 82) {
                    refuseQueued = true;
                }
                return true;
            }
            case U_NOTE -> {
                if (keyCode == 264 || keyCode == 83) {
                    scroll = Math.min(scrollMax, scroll + 1);
                } else if (keyCode == 265 || keyCode == 87) {
                    scroll = Math.max(0, scroll - 1);
                } else if (keyCode == 256 || keyCode == 69 || keyCode == 257 || keyCode == 32) {
                    closeNote();
                }
                return true;
            }
            case U_CARD -> {
                if (keyCode == 256 || keyCode == 257 || keyCode == 32 || keyCode == 69) {
                    beginPlay();
                }
                return true;
            }
            default -> {
            }
        }
        if (keyCode == 256) {
            switch (ui) {
                case U_TITLE -> {
                    P.save();
                    exit = true;
                }
                case U_PAUSE -> resume();
                case U_NOTES -> setUi(U_PAUSE);
                case U_SETTINGS -> setUi(settingsBack);
                case U_SHOP -> setUi(shopBack);
                case U_CONFIRM -> setUi(U_TITLE);
                case U_RESULT, U_FAIL, U_ENDING, U_LOBBY -> toTitle();
                case U_ROOM -> {
                    party.net.leave();
                    setUi(U_LOBBY);
                }
                default -> {
                }
            }
            return true;
        }
        int n = btns.size();
        if (n == 0) {
            return true;
        }
        if (keyCode == 265 || keyCode == 87) {
            sel = Math.floorMod(sel - 1, n);
        } else if (keyCode == 264 || keyCode == 83) {
            sel = Math.floorMod(sel + 1, n);
        } else if ((keyCode == 263 || keyCode == 262 || keyCode == 65 || keyCode == 68) && btns.get(Math.min(sel, n - 1)).id == B_SENS) {
            boolean up = keyCode == 262 || keyCode == 68;
            P.sens = Math.max(0.3F, Math.min(2.5F, P.sens + (up ? 0.1F : -0.1F)));
        } else if (keyCode == 257 || keyCode == 335 || keyCode == 32 || keyCode == 69) {
            press(btns.get(Math.min(sel, n - 1)).id);
        } else if (ui == U_ENDING && (keyCode == 264 || keyCode == 265)) {
            scroll = Math.max(0, Math.min(scrollMax, scroll + (keyCode == 264 ? 1 : -1)));
        }
        return true;
    }

    private void press(int id) {
        if (id < 0) {
            return;
        }
        sfx("ui_click", 1.0F, 0.6F);
        switch (id) {
            case B_CONTINUE -> startCard(P.night);
            case B_NEW -> {
                if (P.started) {
                    setUi(U_CONFIRM);
                } else {
                    P.newRun();
                    startCard(1);
                }
            }
            case B_YES -> {
                P.newRun();
                startCard(1);
            }
            case B_NO -> setUi(U_TITLE);
            case B_SOUND -> {
                P.sound = !P.sound;
                if (!P.sound) {
                    stopAll();
                }
                P.save();
            }
            case B_HINTS -> {
                P.hints = !P.hints;
                P.save();
            }
            case B_SENS -> {
                float s = P.sens + 0.25F;
                P.sens = s > 2.01F ? 0.5F : Math.round(s * 4.0F) / 4.0F;
                P.save();
            }
            case B_INVERT -> {
                P.invertY = !P.invertY;
                P.save();
            }
            case B_EXIT -> {
                P.save();
                exit = true;
            }
            case B_RESUME -> resume();
            case B_NOTES -> setUi(U_NOTES);
            case B_BACK -> setUi(ui == U_SETTINGS ? settingsBack : U_PAUSE);
            case B_SETTINGS -> {
                settingsBack = ui;
                setUi(U_SETTINGS);
            }
            case B_MENU, B_LOBBYBACK -> toTitle();
            case B_COOP -> setUi(U_LOBBY);
            case B_CREATE -> {
                roomNight = Math.max(1, Math.min(BunnyProgress.NIGHTS, P.night));
                party.net.create(new byte[]{(byte) (roomNight - 1)});
            }
            case B_LEAVE -> {
                party.net.leave();
                setUi(U_LOBBY);
            }
            case B_START -> party.net.start();
            case B_REOPEN -> party.net.reopen();
            case B_ROOMNIGHT -> {
                roomNight = roomNight % BunnyProgress.NIGHTS + 1;
                party.net.setSettings(new byte[]{(byte) (roomNight - 1)});
            }
            case B_NEXT -> startCard(Math.min(BunnyProgress.NIGHTS, eng.night() + 1));
            case B_RETRY -> {
                if (eng.endless()) {
                    startEndlessCard();
                } else {
                    startCard(eng.night());
                }
            }
            case B_ENDLESS -> startEndlessCard();
            case B_SHOP -> {
                shopBack = ui;
                setUi(U_SHOP);
            }
            case B_SHOPBACK -> setUi(shopBack);
            default -> {
                if (id >= B_UP0 && id < B_UP0 + Lore.UPGRADES.length) {
                    if (eng.buyUpgrade(id - B_UP0)) {
                        sfx("cash", 1.0F, 0.8F);
                    } else {
                        sfx("deny", 1.0F, 0.7F);
                    }
                } else if (id >= B_ROOM0 && id - B_ROOM0 < party.net.rooms.size()) {
                    party.net.join(party.net.rooms.get(id - B_ROOM0).id());
                } else if (id >= B_NOTE0 && id < B_NOTE0 + BunnyEngine.notes()) {
                    noteOpen = id - B_NOTE0;
                    uiBack = U_NOTES;
                    setUi(U_NOTE);
                }
            }
        }
    }

    private void resume() {
        setUi(U_PLAY);
        BunnyMouse.capture(rx + rw / 2.0, ry + rh / 2.0);
    }

    private void closeNote() {
        if (uiBack == U_PLAY) {
            setUi(U_PLAY);
            if (!BunnyMouse.captured()) {
                BunnyMouse.capture(rx + rw / 2.0, ry + rh / 2.0);
            }
        } else {
            setUi(uiBack);
        }
    }

    private void toTitle() {
        party.leave();
        stopAll();
        P.save();
        eng.title();
        setUi(U_TITLE);
    }

    // ------------------------------------------------------------------ звук
    private void sfx(String id, float pitch, float vol) {
        playSfx(id, pitch, vol);
    }

    private void playSfx(String id, float pitch, float vol) {
        if (P == null || !P.sound || vol <= 0.01F) {
            return;
        }
        var h = DinerSounds.BUNNY.get(id);
        if (h != null) {
            os.sfx(h, pitch, Math.min(1.0F, vol));
        }
    }

    /** Звук с направлением: ставим его вокруг камеры Minecraft (слушателя) под тем же углом, что в игре. */
    private void playSfx3(String id, float pitch, float vol, float angle) {
        if (P == null || !P.sound || vol <= 0.01F) {
            return;
        }
        var h = DinerSounds.BUNNY.get(id);
        if (h == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        if (!cam.isInitialized()) {
            playSfx(id, pitch, vol);
            return;
        }
        var pos = cam.getPosition();
        org.joml.Vector3f look = cam.getLookVector();
        org.joml.Vector3f left = cam.getLeftVector();
        float f = (float) Math.cos(angle) * 2.0F;
        float r = (float) Math.sin(angle) * 2.0F;
        double x = pos.x + look.x() * f - left.x() * r;
        double y = pos.y + look.y() * f - left.y() * r;
        double z = pos.z + look.z() * f - left.z() * r;
        mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(h.get(), SoundSource.MASTER,
                Math.min(1.0F, vol), pitch, RandomSource.create(), x, y, z));
    }

    private void playLoop(int ch, String id, float vol) {
        if (ch < 0 || ch >= loops.length) {
            return;
        }
        float v = (P == null || !P.sound) ? 0.0F : vol;
        if (id == null || id.isEmpty() || v <= 0.0F) {
            if (loops[ch] != null) {
                loops[ch].target = 0.0F;
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (loops[ch] != null && id.equals(loopIds[ch]) && !loops[ch].isStopped()) {
            loops[ch].target = v;
            return;
        }
        if (loops[ch] != null) {
            loops[ch].halt();
            mc.getSoundManager().stop(loops[ch]);
        }
        var h = DinerSounds.BUNNY.get(id);
        if (h == null) {
            loops[ch] = null;
            loopIds[ch] = "";
            return;
        }
        Loop l = new Loop(h.get());
        l.target = v;
        loops[ch] = l;
        loopIds[ch] = id;
        mc.getSoundManager().play(l);
    }

    private void stopAll() {
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < loops.length; i++) {
            if (loops[i] != null) {
                loops[i].halt();
                if (mc != null) {
                    mc.getSoundManager().stop(loops[i]);
                }
                loops[i] = null;
                loopIds[i] = "";
            }
        }
    }

    /** Бесшовная петля с плавной громкостью; гаснет сама, если игра перестала рисоваться. */
    private final class Loop extends AbstractTickableSoundInstance {
        float target;

        Loop(SoundEvent ev) {
            super(ev, SoundSource.MASTER, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean paused = ui != U_PLAY && ui != U_TITLE && ui != U_LOBBY && ui != U_ROOM && !(party != null && party.online());
            float t = Util.getMillis() - lastFrameWall > 500L || paused ? 0.0F : target;
            volume += (t - volume) * 0.15F;
            if (t == 0.0F && volume < 0.01F) {
                stop();
            }
        }

        void halt() {
            stop();
        }
    }
}
