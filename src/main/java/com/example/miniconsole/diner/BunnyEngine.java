package com.example.miniconsole.diner;


import java.util.List;

/**
 * Публичный фасад движка BUNNY'S DINER для окна игры в Мяу Steam (OsBunnyGame): ввод, шаг, кадр и всё,
 * что нужно интерфейсу. Сам движок (растеризатор, мир, логика) скрыт в пакете и не зависит от Minecraft.
 */
public final class BunnyEngine {
    /** Звук: одиночные звуки и петли по каналам (0 — фон, 1 — гриль, 2 — напряжение). Пустой id — тишина на канале. */
    public interface Sound {
        void sfx(String id, float pitch, float vol);

        void loop(int channel, String id, float vol);
    
        /** Звук с направлением (angle: 0 — впереди, + — справа). */
        default void sfx3(String id, float pitch, float vol, float angle) {
            sfx(id, pitch, vol);
        }
    }

    public static final int PLAY = BunnyGame.P_PLAY;
    public static final int SCARE = BunnyGame.P_SCARE;
    public static final int DONE = BunnyGame.P_DONE;
    public static final int FAILED = BunnyGame.P_FAILED;
    public static final int ENDING = BunnyGame.P_ENDING;
    public static final int TITLE = BunnyGame.P_TITLE;
    public static final int MAX_W = Raster.MAXW;
    public static final int MAX_H = Raster.MAXH;

    private final BunnyGame g;
    private final Raster r = new Raster();
    private final BunnyGame.Input in = new BunnyGame.Input();

    public BunnyEngine(BunnyProgress p, Sound s) {
        this.g = new BunnyGame(p, new BunnyGame.Audio() {
            @Override
            public void sfx(String id, float pitch, float vol) {
                s.sfx(id, pitch, vol);
            }

            @Override
            public void loop(int channel, String id, float vol) {
                s.loop(channel, id, vol);
            }

            @Override
            public void sfx3(String id, float pitch, float vol, float angle) {
                s.sfx3(id, pitch, vol, angle);
            }
        });
    }

    BunnyGame game() {
        return g;
    }

    // ------------------------------------------------------------------ управление
    public void title() {
        g.title();
    }

    public void startNight(int n) {
        g.startNight(n);
    }

    public void startEndless() {
        g.startEndless();
    }

    public boolean endless() {
        return g.endless;
    }

    public boolean hidden() {
        return g.hidden;
    }

    /** Запас воздуха в укрытии 0..1. */
    public float breath() {
        return g.breath;
    }

    public boolean hunting() {
        return g.huntT > 0.0F;
    }

    /** Получена тайная концовка. */
    public boolean secret() {
        return g.secret;
    }

    /** Купить улучшение i (Lore.UPGRADES) за деньги прохождения. */
    public boolean buyUpgrade(int i) {
        BunnyProgress p = g.P;
        String id = Lore.UPGRADES[i];
        if (p.upgrades.contains(id) || p.money < Lore.UPGRADE_PRICE[i]) {
            return false;
        }
        p.money -= Lore.UPGRADE_PRICE[i];
        p.upgrades.add(id);
        p.save();
        return true;
    }

    /**
     * Шаг игры. mx, mz — движение (вправо, вперёд) -1..1; lookX, lookY — поворот камеры в радианах; use — E нажата в этом кадре,
     * useHeld — E держится.
     */
    public void update(float dt, float mx, float mz, boolean run, float lookX, float lookY, boolean use, boolean useHeld) {
        update(dt, mx, mz, run, lookX, lookY, use, useHeld, false);
    }

    /** То же, плюс refuse — R в этом кадре (отказать гостю у кассы). */
    public void update(float dt, float mx, float mz, boolean run, float lookX, float lookY, boolean use, boolean useHeld, boolean refuse) {
        in.mx = mx;
        in.mz = mz;
        in.run = run;
        in.lookX = lookX;
        in.lookY = lookY;
        in.use = use;
        in.useHeld = useHeld;
        in.refuse = refuse;
        lastNight = g.night;
        g.update(dt, in);
    }

    /** Нарисовать кадр w x h (не больше MAX_W x MAX_H). */
    public void render(int w, int h) {
        g.render(r, w, h);
    }

    /** Пиксели последнего кадра (ARGB, строки по {@link #frameW()}). */
    public int[] pixels() {
        return r.px;
    }

    public int frameW() {
        return r.w;
    }

    public int frameH() {
        return r.h;
    }

    /** Надпись пиксельным шрифтом прямо в кадр (латиница): заголовок на заставке. */
    public void pixelText(String s, int x, int y, int scale, int argb) {
        r.text(s, x, y, scale, argb);
    }

    public static int pixelTextWidth(String s, int scale) {
        return Textures.textWidth(s, scale);
    }

    // ------------------------------------------------------------------ состояние для интерфейса
    public int phase() {
        return g.phase;
    }

    public int night() {
        return g.night;
    }

    public String hour() {
        return g.hourText();
    }

    public int served() {
        return g.served;
    }

    public int quota() {
        return g.quota;
    }

    public int money() {
        return g.moneyShown();
    }

    public int earned() {
        return g.earned;
    }

    public int tips() {
        return g.tips;
    }

    public int cleaned() {
        return g.cleanedN;
    }

    public int burgers() {
        return g.burgersN;
    }

    public int lost() {
        return g.lostN;
    }

    /** Всплывающая сумма «+$8» и сколько ей ещё висеть (секунды). */
    public int moneyPop() {
        return g.moneyPop();
    }

    public float moneyPopT() {
        return g.moneyPopT;
    }

    /** Строки заказов: {текст, цвет ARGB}. */
    public List<Object[]> orders() {
        return g.orderLines();
    }

    public String hands() {
        return g.handsText();
    }

    /** Подсказка действия «Налить газировку» (без «[E]») или null. */
    public String hint() {
        return g.hint;
    }

    /** Прогресс удержания E (уборка) 0..1, или меньше нуля. */
    public float hold() {
        return g.holdProgress;
    }

    public float stamina() {
        return g.stamina;
    }

    public String message() {
        return g.msgT > 0.0F ? g.msg : null;
    }

    public int messageColor() {
        return g.msgColor;
    }

    public float messageAlpha() {
        return Math.min(1.0F, g.msgT * 2.0F);
    }

    public String subtitle() {
        return g.subT > 0.0F ? g.sub : null;
    }

    public String subtitleWho() {
        return g.subWho;
    }

    public float subtitleAlpha() {
        return Math.min(1.0F, g.subT * 2.0F);
    }

    /** Совет «что дальше» (первая ночь, темнота) или null. */
    public String nextStep() {
        return g.nextStep();
    }

    public boolean powerOn() {
        return g.power;
    }

    public String failReason() {
        return g.failReason;
    }

    /** Номер записки, которую игрок только что поднял (и сброс), или -1. */
    public int takeOpenNote() {
        int n = g.openNote;
        g.openNote = -1;
        return n;
    }

    // ------------------------------------------------------------------ совместная смена
    public boolean coop() {
        return g.coop;
    }

    /** Строки про напарников: {«Имя: что в лапках», цвет ARGB}. */
    public List<Object[]> mateLines() {
        List<Object[]> out = new java.util.ArrayList<>();
        for (BunnyGame.Mate m : g.mates) {
            String hands = m.h0 == 0 ? "" : m.h1 == 0 ? Story.item(m.h0) : Story.item(m.h0) + ", " + Story.item(m.h1);
            out.add(new Object[]{hands.isEmpty() ? m.name : m.name + ": " + hands, MATE_COL[m.slot % 3]});
        }
        return out;
    }

    private static final int[] MATE_COL = {0xFFE8E0F0, 0xFFFFC890, 0xFFA8C8FF};

    /** Подписи над напарниками: {имя, x 0..1, y 0..1 в долях кадра, цвет}. Только те, кого видно в последнем кадре. */
    public List<Object[]> mateLabels() {
        List<Object[]> out = new java.util.ArrayList<>();
        float[] q = new float[3];
        for (BunnyGame.Mate m : g.mates) {
            if (g.phase == BunnyGame.P_PLAY && BunnyGame.dist(g.px, g.pz, m.x, m.z) < 9.0F && r.project(m.x, 1.55F, m.z, q)) {
                float x = q[0] / r.w;
                float y = q[1] / r.h;
                if (x > 0.02F && x < 0.98F && y > 0.02F && y < 0.9F) {
                    out.add(new Object[]{m.name, x, y, MATE_COL[m.slot % 3]});
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ тексты
    public static int notes() {
        return Story.NOTES;
    }

    /** «Записка» с правилами смены (лист у телефона). */
    public static final int RULES_NOTE = 99;
    private static int lastNight = 1;

    public static String noteTitle(int i) {
        if (i == RULES_NOTE) {
            return Lore.rulesTitle();
        }
        return Story.noteTitle(i);
    }

    public static String noteText(int i) {
        if (i == RULES_NOTE) {
            return Lore.rulesText(lastNight);
        }
        return Story.noteText(i);
    }

    public static String nightLine(int n) {
        return Story.nightLine(n);
    }

    public static String nightRule(int n) {
        return Lore.nightRule(n);
    }

    public int mimicsServed() {
        return g.mimicsServed;
    }

    public int mimicsCaught() {
        return g.mimicsCaught;
    }

    public boolean phoneRinging() {
        return g.phoneRing > 0.0F;
    }

    public static String ending(boolean allNotes) {
        return Story.ending(allNotes);
    }
}
