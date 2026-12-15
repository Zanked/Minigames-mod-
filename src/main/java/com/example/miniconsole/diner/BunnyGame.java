package com.example.miniconsole.diner;


import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Логика BUNNY'S DINER: одна ночная смена с 12 AM до 6 AM. Зайчонок принимает заказы на кассе, жарит котлеты, собирает
 * бургеры, наливает газировку и кофе, разносит заказы и убирает столики, а «режиссёр» время от времени устраивает
 * паранормальное: мигание и отключение света, незнакомца без лица, силуэт в окне, Тень в проёме подсобки, исчезающих гостей,
 * двигающиеся вещи. С каждой ночью событий больше; с 4-й ночи в темноте Тень подкрадывается, пока на неё не смотришь.
 * <p>
 * Не зависит от Minecraft: ввод приходит в {@link Input}, звук уходит в {@link Audio}, кадр рисуется в {@link Raster}.
 */
final class BunnyGame {
    /** Звук: одиночные звуки и до трёх петель (0 — фон зала, 1 — шипение гриля, 2 — напряжение). */
    interface Audio {
        void sfx(String id, float pitch, float vol);

        void loop(int channel, String id, float vol);

        /** Звук с направлением: angle — угол источника относительно взгляда (0 — впереди, + — справа). */
        default void sfx3(String id, float pitch, float vol, float angle) {
            sfx(id, pitch, vol);
        }
    }

    /** Ввод за кадр. mx, mz — движение относительно камеры (-1..1), look — поворот камеры в радианах. */
    static final class Input {
        float mx;
        float mz;
        boolean run;
        float lookX;
        float lookY;
        boolean use;
        boolean useHeld;
        /** R в этом кадре: отказать гостю у кассы. */
        boolean refuse;
    }

    // ------------------------------------------------------------------ баланс
    static final float HOUR = 50.0F;
    static final float NIGHT_LEN = HOUR * 6.0F;
    private static final int[] QUOTA = {4, 5, 6, 6, 0};
    private static final float[] SPAWN_GAP = {22.0F, 19.0F, 17.0F, 15.0F, 14.0F};
    private static final int[] MAX_GUESTS = {3, 3, 4, 4, 4};
    private static final float[] QUEUE_PAT = {50.0F, 44.0F, 40.0F, 36.0F, 34.0F};
    private static final float[] FOOD_PAT = {90.0F, 80.0F, 72.0F, 64.0F, 60.0F};
    private static final float[] EVENT_GAP = {75.0F, 55.0F, 44.0F, 36.0F, 30.0F};
    static final float COOK = 7.0F;      // секунд до готовности котлеты
    static final float BURN = 11.0F;     // ещё столько — и сгорит
    static final float WALK = 2.3F;
    static final float RUN = 3.9F;
    static final float RADIUS = 0.22F;
    static final int PRICE_BURGER = 6;
    static final int PRICE_SODA = 2;
    static final int PRICE_COFFEE = 3;

    // ------------------------------------------------------------------ фазы
    static final int P_PLAY = 0;
    static final int P_SCARE = 1;
    static final int P_DONE = 2;
    static final int P_FAILED = 3;
    static final int P_ENDING = 4;
    static final int P_TITLE = 5;

    // ---- состояния гостей
    static final int G_ENTER = 0;
    static final int G_QUEUE = 1;
    static final int G_TO_SEAT = 2;
    static final int G_WAIT = 3;
    static final int G_EAT = 4;
    static final int G_LEAVE = 5;
    static final int G_GONE = 6;
    static final int G_STRANGER = 7;   // незнакомец без лица: сидит, ничего не заказывает
    static final int G_DOORWAY = 8;    // Тень стоит в проёме подсобки
    static final int G_WINDOW = 9;     // силуэт за окном
    static final int G_STALK = 10;     // Тень подкрадывается в темноте
    static final int G_FINALE_WALK = 11;
    static final int G_FINALE_WAIT = 12;
    static final int G_FINALE_DONE = 13;

    private static final int K_SHADOW = -1;

    static final class Guest {
        int kind;
        int look;
        int id;
        float x;
        float z;
        float yaw;
        float phase;
        float walk;
        int state;
        final List<float[]> path = new ArrayList<>();
        int pi;
        float speed = 1.3F;
        int table = -1;
        int side = -1;
        final int[] order = new int[2];
        final boolean[] got = new boolean[2];
        float wait;
        float waitMax = 1.0F;
        float t;
        float fade = 1.0F;          // 1 — виден целиком, 0 — исчез
        boolean vanishing;
        float headYaw;
        boolean seated;
        /** Признак «не того» гостя (Lore.TELL_*), 0 — обычный. */
        int tell;
        /** Особый гость (Lore.SP_*), 0 — обычный. */
        int special;
        boolean spoke;
        /** Чужой за столиком: через сколько секунд он перестанет притворяться (-1 — нет). */
        float mimicT = -1.0F;
        // по сети: постоянный номер и куда плавно идти
        int uid;
        float tx;
        float tz;
        float tyaw;
    }

    /** Напарник в совместной смене (до трёх зайчат). */
    static final class Mate {
        int slot;
        String name = "";
        float x = 5.0F;
        float z = 2.0F;
        float yaw;
        float camYaw;
        float tx = 5.0F;
        float tz = 2.0F;
        float tyaw;
        int h0;
        int h1;
        float busy;
        float cleanT;
        int cleanTable = -1;
        float hold = -1.0F;
        boolean useHeld;
        int target = A_NONE;
        boolean hidden;
        int hideSpot;
        /** Сколько раз его напугала Тень, и сколько записок/личных сообщений ему отправлено. */
        int scares;
        int notes;
        int noteIdx = -1;
        int msgs;
        String msg = "";
        int msgColor;
        boolean seen;
        final Models.Pose pose = new Models.Pose();
    }

    final List<Mate> mates = new ArrayList<>();
    /** Совместная смена; guest — мир ведёт компьютер хозяина, здесь он только повторяется. */
    boolean coop;
    boolean guest;
    int mySlot;
    /** Секунды красной пелены после испуга (в совместной смене мир не останавливается). */
    float dazeT;
    private int guestUid;

    // ---- столики
    static final int T_FREE = 0;
    static final int T_TAKEN = 1;
    static final int T_DIRTY = 2;

    // ---- цели взаимодействия
    static final int A_NONE = -1;
    static final int A_REGISTER = 0;
    static final int A_FRIDGE = 1;
    static final int A_GRILL = 2;
    static final int A_BUNS = 3;
    static final int A_SODA = 4;
    static final int A_COFFEE = 5;
    static final int A_TRASH = 6;
    static final int A_FUSE = 7;
    static final int A_NOTE = 8;
    static final int A_TABLE = 10;   // 10..13
    static final int A_PHONE = 9;
    static final int A_HIDE0 = 15;   // под стойкой
    static final int A_HIDE1 = 16;   // за полками в подсобке
    static final int A_FAKE = 17;    // двойник на кухне
    static final int A_LAST = 17;
    static final float[][] HIDE = {{3.08F, 5.2F}, {13.12F, 11.35F}};
    static final int K_FAKE = 6;
    static final int G_HUNT = 14;    // Тень ищет (красный свет)
    static final int G_FAKE = 15;    // двойник зайчонка
    /** Не цель на карте: «отказать гостю у кассы» (по сети приходит как действие). */
    static final int A_REFUSE = 14;

    // ------------------------------------------------------------------ состояние
    final BunnyProgress P;
    final Diner d;
    private final Mesh dyn = new Mesh();
    private final Audio own;
    private Audio audio;
    private interface Audio3 {
        void play(String id, float pitch, float vol, float x, float z);
    }
    private final Audio3 audio3;

    /** Угол точки (x, z) относительно камеры: 0 — прямо, + — справа. */
    float angleTo(float x, float z) {
        float dx = x - camX;
        float dz = z - camZ;
        float sy = (float) Math.sin(camYaw);
        float cy = (float) Math.cos(camYaw);
        float right = dx * cy - dz * sy;
        float fwd = dx * sy + dz * cy;
        return (float) Math.atan2(right, fwd);
    }
    /** Звуки мира для напарников (хозяин комнаты собирает их между посылками). */
    final List<Object[]> soundLog = new ArrayList<>();
    private final Random rnd = new Random();
    final float[] amb = new float[9];

    int phase = P_TITLE;
    int night = 1;
    float clock;
    int quota;
    int served;
    int earned;
    int tips;
    int cleanedN;
    int burgersN;
    int lostN;
    float realTime;

    // ---- зайчонок
    float px = 5.0F;
    float pz = 2.0F;
    float pyaw;
    float stamina = 1.0F;
    private boolean tired;
    final Models.Pose pose = new Models.Pose();
    private float moveAmt;
    int h0;
    int h1;
    private float busy;
    private float cleanT;
    private int cleanTable = -1;
    private float lastStepPhase;
    private float blinkT = 3.0F;
    private float earT;

    // ---- камера
    float camYaw;
    float camPitch = 0.3F;
    float camX;
    float camY;
    float camZ;
    private float camDistNow = 2.5F;
    private float shake;

    // ---- мир
    final List<Guest> guests = new ArrayList<>();
    final int[] tables = new int[4];
    private final int[] tableSeed = new int[4];
    private final float[] condZ = new float[4];      // сдвиг соусов (вещи «двигаются»)
    private final float[] condTarget = new float[4];
    final float[] grill = {-1.0F, -1.0F};             // -1 пусто, иначе секунд на гриле
    boolean power = true;
    private float flickerT;
    private float strobeT;
    private int strobeBits;
    private float backDipT;
    private float doorOpen;
    private boolean doorWasOpen;
    private int guestSeq;
    private float nextSpawn;
    private int spawned;
    private float nextEvent;
    private float noiseT;            // стук в подсобке
    private float noiseNext;
    private float noiseIgnored;
    private float menuEyesT;
    private float costumeYaw = 3.1F;
    boolean finaleStarted;
    private boolean finaleServed;
    private float finaleT;
    private float dawn;              // 0..1 рассвет в финале
    private boolean strangerDone;
    private int blackoutsThisNight;
    private final boolean[] scripted = new boolean[4];
    private float scareT;
    private Guest scarer;
    private float wakeT;
    float fadeBlack;

    // ---- прятки, охота, особые гости, бесконечная смена, улучшения
    boolean hidden;
    int hideSpot;
    float breath = 1.0F;
    private boolean gasped;
    float huntT;
    private float huntWander;
    private float huntWx = -1.0F;
    private float huntWz;
    private float nextHunt;
    private boolean specialDone;
    private float fakeNext;
    boolean endless;
    private int scaresNight;
    private boolean charmUsed;
    private float blackoutT;
    boolean secret;

    boolean up(String id) {
        return P.upgrades.contains(id);
    }

    // ---- телефон и чужие
    float phoneRing;
    private float phoneNext;
    private float phoneBeep;
    private int phoneCalls;
    private boolean phoneBadNow;
    private float lateScare = -1.0F;
    int mimicsServed;
    int mimicsCaught;
    int wrongRefusals;
    private boolean taught;

    // ---- записка этой ночи
    int noteIdx = -1;
    private boolean noteShown;
    float noteX;
    float noteY;
    float noteZ;
    /** Запрос открыть записку (номер) — читает и сбрасывает OsBunnyGame. */
    int openNote = -1;

    // ---- тексты для интерфейса
    String msg = "";
    float msgT;
    int msgColor = 0xFFE8E0D0;
    String sub = "";
    String subWho = "";
    float subT;
    int target = A_NONE;
    String hint;
    float holdProgress = -1.0F;
    private int moneyPop;
    float moneyPopT;

    BunnyGame(BunnyProgress p, Audio audio) {
        this.P = p;
        this.own = audio;
        this.audio = new Audio() {
            @Override
            public void sfx(String id, float pitch, float vol) {
                own.sfx(id, pitch, vol);
                if (coop && !guest && soundLog.size() < 24) {
                    soundLog.add(new Object[]{id, pitch, vol});
                }
            }

            @Override
            public void loop(int channel, String id, float vol) {
                own.loop(channel, id, vol);
            }
        };
        this.audio3 = (id, pitch, vol, x, z) -> {
            own.sfx3(id, pitch, vol, angleTo(x, z));
            if (coop && !guest && soundLog.size() < 24) {
                soundLog.add(new Object[]{id, pitch, vol, x, z});
            }
        };
        this.d = new Diner();
        title();
    }

    // ------------------------------------------------------------------ запуск ночи
    /** Заставка: забегаловка без смены, камера медленно облетает зал. */
    void title() {
        phase = P_TITLE;
        coop = false;
        guest = false;
        mates.clear();
        dazeT = 0.0F;
        guests.clear();
        power = true;
        dawn = 0.0F;
        d.swapTex(d.skyT0, d.skyT1, Textures.SKY);
        d.swapTex(d.photoT0, d.photoT1, Textures.PHOTO);
        px = 6.05F;
        pz = 2.9F;
        pyaw = 0.62F;
        h0 = 0;
        h1 = 0;
        Guest g = new Guest();
        g.kind = K_SHADOW;
        g.state = G_DOORWAY;
        g.x = 12.5F;
        g.z = 10.45F;
        g.yaw = (float) Math.PI;
        g.t = 1.0E9F;
        guests.add(g);
    }

    /** Бесконечная смена: ночь 5 без финала и без конца, каждый час тяжелее. */
    void startEndless() {
        startNight(BunnyProgress.NIGHTS);
        endless = true;
        quota = 0;
        noteIdx = -1;
        nextHunt = HOUR * 1.0F;
    }

    void startNight(int n) {
        endless = false;
        night = Math.max(1, Math.min(BunnyProgress.NIGHTS, n));
        phase = P_PLAY;
        clock = 0.0F;
        quota = QUOTA[night - 1];
        if (coop && quota > 0) {
            quota += mates.size();
        }
        dazeT = 0.0F;
        soundLog.clear();
        guestUid = 0;
        served = 0;
        earned = 0;
        tips = 0;
        cleanedN = 0;
        burgersN = 0;
        lostN = 0;
        guests.clear();
        java.util.Arrays.fill(tables, T_FREE);
        java.util.Arrays.fill(condZ, 0.0F);
        java.util.Arrays.fill(condTarget, 0.0F);
        grill[0] = -1.0F;
        grill[1] = -1.0F;
        power = true;
        flickerT = 0.0F;
        doorOpen = 0.0F;
        guestSeq = 0;
        spawned = 0;
        nextSpawn = 5.0F;
        nextEvent = EVENT_GAP[night - 1] * (0.6F + rnd.nextFloat() * 0.4F);
        noiseT = 0.0F;
        noiseIgnored = 0.0F;
        menuEyesT = 0.0F;
        finaleStarted = false;
        finaleServed = false;
        finaleT = 0.0F;
        dawn = 0.0F;
        strangerDone = false;
        blackoutsThisNight = 0;
        java.util.Arrays.fill(scripted, false);
        scareT = 0.0F;
        scarer = null;
        wakeT = 0.0F;
        fadeBlack = 1.0F;
        px = 5.0F;
        pz = 2.0F;
        pyaw = 0.0F;
        camYaw = 0.0F;
        camPitch = 0.3F;
        stamina = 1.0F;
        tired = false;
        h0 = 0;
        h1 = 0;
        busy = 0.0F;
        cleanT = 0.0F;
        cleanTable = -1;
        msg = "";
        sub = "";
        msgT = 0.0F;
        subT = 0.0F;
        noteIdx = night - 1;
        noteShown = false;
        phoneRing = 0.0F;
        phoneNext = HOUR * 0.45F + rnd.nextFloat() * 25.0F;
        phoneBeep = 0.0F;
        phoneCalls = 0;
        phoneBadNow = false;
        lateScare = -1.0F;
        mimicsServed = 0;
        mimicsCaught = 0;
        wrongRefusals = 0;
        taught = false;
        hidden = false;
        breath = 1.0F;
        gasped = false;
        huntT = 0.0F;
        nextHunt = HOUR * (night >= 4 ? 1.2F : 2.0F) + rnd.nextFloat() * HOUR;
        specialDone = false;
        fakeNext = HOUR * 1.5F + rnd.nextFloat() * HOUR * 1.5F;
        scaresNight = 0;
        charmUsed = false;
        blackoutT = 0.0F;
        openNote = -1;
        d.swapTex(d.skyT0, d.skyT1, Textures.SKY);
        d.swapTex(d.photoT0, d.photoT1, night >= 3 ? Textures.PHOTO_BAD : Textures.PHOTO);
        d.swapTex(d.menuT0, d.menuT0 + 2, Textures.MENU_BURGER);
        placeCam(true);
    }

    String hourText() {
        if (endless) {
            int h = (int) (clock / HOUR);
            return (h == 0 ? "12" : String.valueOf(h)) + " AM";
        }
        int h = Math.min(6, (int) (clock / HOUR));
        return (h == 0 ? "12" : String.valueOf(h)) + " AM";
    }

    /** Минуты для часов на стене (0..360). */
    private float clockMinutes() {
        return clock / HOUR * 60.0F;
    }

    // ------------------------------------------------------------------ кадр
    void update(float dt, Input in) {
        realTime += dt;
        msgT = Math.max(0.0F, msgT - dt);
        subT = Math.max(0.0F, subT - dt);
        moneyPopT = Math.max(0.0F, moneyPopT - dt);
        if (phase == P_TITLE) {
            updateTitle(dt);
            return;
        }
        if (phase == P_SCARE) {
            updateScare(dt);
            return;
        }
        if (phase != P_PLAY) {
            fadeBlack = Math.min(1.0F, fadeBlack + dt * 0.8F);
            return;
        }
        fadeBlack = Math.max(0.0F, fadeBlack - dt * 1.2F);
        dazeT = Math.max(0.0F, dazeT - dt);
        if (wakeT > 0.0F) {
            wakeT -= dt;
            fadeBlack = Math.max(fadeBlack, Math.min(1.0F, wakeT));
        }
        float speedK = 1.0F;
        clock += dt * speedK;
        updatePlayer(dt, in);
        if (guest) {
            mirror(dt, in);
            return;
        }
        updateMates(dt);
        updateWorld(dt);
        updateGuests(dt);
        director(dt);
        updatePhone(dt);
        updateMimics(dt);
        updateHunt(dt, in);
        updateExtras(dt);
        if (phase != P_PLAY) {
            return;
        }
        updateLights(dt);
        camDt = dt;
        placeCam(false);
        pickTarget();
        // личные сообщения («лапки заняты») напарникам не показываются
        personal = true;
        if (in.use) {
            use();
        }
        if (in.refuse && target == A_REGISTER && busy <= 0.0F) {
            target = A_REFUSE;
            use();
            target = A_NONE;
        }
        holdClean(dt, in.useHeld);
        personal = false;
        for (Mate m : mates) {
            asMate(m, () -> holdClean(dt, m.useHeld));
        }
        // конец смены
        if (endless && phase == P_PLAY) {
            if (lostN >= 6) {
                failNight(Lore.tooManyLost());
            } else if (scaresNight >= 3) {
                failNight(Lore.tooManyScares());
            }
        } else if (clock >= NIGHT_LEN && phase == P_PLAY) {
            if (night == BunnyProgress.NIGHTS) {
                failNight(Tr.t("Он так и не дождался своего заказа."));
            } else if (served >= quota) {
                finishNight();
            } else {
                failNight(Tr.t("Смена провалена: нужно было выполнить заказов: ") + quota + ".");
            }
        }
    }

    String failReason = "";

    /** Бесконечная смена: каждый час быстрее и злее. */
    private float endlessRamp() {
        return endless ? 1.0F + 0.12F * (clock / HOUR) : 1.0F;
    }

    private void failNight(String why) {
        phase = P_FAILED;
        if (endless) {
            P.endlessBest = Math.max(P.endlessBest, served);
            P.money += earned;
            P.save();
            why = Lore.endlessFail(why, served, P.endlessBest);
        }
        failReason = why;
        audio.sfx("fail", 1.0F, 0.9F);
        stopLoops();
    }

    private void finishNight() {
        phase = P_DONE;
        audio.sfx("dawn", 1.0F, 1.0F);
        stopLoops();
        if (coop) {
            shareProgress();
            return;
        }
        P.money += earned;
        P.nightsDone++;
        P.served += served;
        P.burgers += burgersN;
        P.cleaned += cleanedN;
        P.bestNightMoney = Math.max(P.bestNightMoney, earned);
        if (night < BunnyProgress.NIGHTS) {
            P.night = night + 1;
        }
        P.started = true;
        P.save();
    }

    /** Итог совместной смены: деньги и статистика каждому, своя сюжетная ночь не сдвигается. */
    private void shareProgress() {
        P.money += earned;
        P.served += served;
        P.burgers += burgersN;
        P.cleaned += cleanedN;
        P.save();
    }

    private void reachEnding() {
        phase = P_ENDING;
        stopLoops();
        if (coop) {
            shareProgress();
            return;
        }
        P.money += earned;
        P.nightsDone++;
        P.served += served;
        P.burgers += burgersN;
        P.cleaned += cleanedN;
        P.finished = true;
        if (!P.endings.contains("dawn")) {
            P.endings.add("dawn");
        }
        secret = P.runClean && P.notes.size() >= Story.NOTES;
        if (secret && !P.endings.contains("secret")) {
            P.endings.add("secret");
        }
        P.save();
    }

    private void stopLoops() {
        audio.loop(0, "", 0.0F);
        audio.loop(1, "", 0.0F);
        audio.loop(2, "", 0.0F);
    }

    // ------------------------------------------------------------------ зайчонок
    private void updatePlayer(float dt, Input in) {
        float sens = 1.0F;
        camYaw += in.lookX * sens;
        camPitch = clamp(camPitch + in.lookY * sens * (P.invertY ? -1.0F : 1.0F), -0.25F, 1.0F);
        boolean locked = busy > 0.0F || cleanT > 0.0F || wakeT > 0.0F || hidden;
        busy = Math.max(0.0F, busy - dt);
        float ix = in.mx;
        float iz = in.mz;
        float len = (float) Math.sqrt(ix * ix + iz * iz);
        boolean moving = !locked && len > 0.05F;
        boolean running = false;
        if (moving) {
            ix /= Math.max(1.0F, len);
            iz /= Math.max(1.0F, len);
            float fx = (float) Math.sin(camYaw);
            float fz = (float) Math.cos(camYaw);
            float dx = fx * iz + fz * ix;
            float dz = fz * iz - fx * ix;
            float dl = (float) Math.sqrt(dx * dx + dz * dz);
            dx /= dl;
            dz /= dl;
            running = in.run && !tired && stamina > 0.0F;
            float sp = (running ? RUN : WALK) * Math.min(1.0F, len) * (up("shoes") ? 1.12F : 1.0F);
            moveTo(px + dx * sp * dt, pz + dz * sp * dt);
            float want = (float) Math.atan2(dx, dz);
            pyaw = turn(pyaw, want, dt * 12.0F);
            moveAmt = Math.min(1.0F, moveAmt + dt * 6.0F);
            pose.phase += dt * (running ? 13.0F : 9.0F);
        } else {
            moveAmt = Math.max(0.0F, moveAmt - dt * 6.0F);
        }
        if (running) {
            stamina = Math.max(0.0F, stamina - dt * (up("shoes") ? 0.18F : 0.24F));
            if (stamina <= 0.0F) {
                tired = true;
            }
        } else {
            stamina = Math.min(1.0F, stamina + dt * 0.16F);
            if (stamina > 0.35F) {
                tired = false;
            }
        }
        pose.walk = moveAmt;
        pose.run += ((running ? 1.0F : 0.0F) - pose.run) * Math.min(1.0F, dt * 6.0F);
        pose.reach += (((busy > 0.0F || cleanT > 0.0F) ? 1.0F : 0.0F) - pose.reach) * Math.min(1.0F, dt * 10.0F);
        pose.carry += (((h0 != 0 || h1 != 0) ? 1.0F : 0.0F) - pose.carry) * Math.min(1.0F, dt * 8.0F);
        pose.breathe += dt * 2.2F;
        blinkT -= dt;
        pose.blink = blinkT < 0.0F ? 1.0F : 0.0F;
        if (blinkT < -0.12F) {
            blinkT = 2.0F + rnd.nextFloat() * 3.0F;
        }
        earT -= dt;
        pose.ear = earT > 0.0F ? (float) Math.sin(earT * 30.0F) * 0.4F : 0.0F;
        if (earT < -4.0F - rnd.nextFloat() * 4.0F) {
            earT = 0.3F;
        }
        // шаги
        if (moveAmt > 0.5F) {
            float s = (float) Math.floor(pose.phase / Math.PI);
            if (s != lastStepPhase) {
                lastStepPhase = s;
                own.sfx(((int) s & 1) == 0 ? "step1" : "step2", 0.95F + rnd.nextFloat() * 0.1F, running ? 0.5F : 0.32F);
            }
        }
    }

    private void moveTo(float nx, float nz) {
        if (Diner.free(nx, nz, RADIUS)) {
            px = nx;
            pz = nz;
        } else if (Diner.free(nx, pz, RADIUS)) {
            px = nx;
        } else if (Diner.free(px, nz, RADIUS)) {
            pz = nz;
        }
    }

    // ------------------------------------------------------------------ камера
    /** Наклон камеры для кадра: может быть выше выбранного игроком, если сзади мешает мебель. */
    private float viewPitch = 0.3F;

    /** Как далеко камера может отъехать назад при наклоне pitch (не дальше want). */
    private static float camReach(float tx, float ty, float tz, float yaw, float pitch, float want) {
        float cp = (float) Math.cos(pitch);
        float fx = (float) Math.sin(yaw) * cp;
        float fy = -(float) Math.sin(pitch);
        float fz = (float) Math.cos(yaw) * cp;
        float dist = 0.3F;
        for (float s = 0.3F; s <= want + 1.0E-3F; s += 0.06F) {
            if (!Diner.camFree(tx - fx * s, ty - fy * s, tz - fz * s)) {
                break;
            }
            dist = s;
        }
        return dist;
    }

    /** Шаг кадра для сглаживания камеры: одинаковая плавность при 30 и при 240 FPS. */
    private float camDt = 1.0F / 60.0F;

    private static float smooth(float k60, float dt) {
        return 1.0F - (float) Math.pow(1.0F - k60, Math.max(0.0F, Math.min(0.25F, dt)) * 60.0F);
    }

    private void placeCam(boolean snap) {
        if (hidden) {
            // из укрытия видно только щель: камера низко, на месте зайчонка
            float[] h = HIDE[Math.max(0, Math.min(1, hideSpot))];
            // из укрытия смотришь только «наружу» (от стойки/полок), в стену не повернуться
            float face = -(float) Math.PI * 0.5F;
            float rel = (float) Math.atan2(Math.sin(camYaw - face), Math.cos(camYaw - face));
            camYaw = face + clamp(rel, -1.25F, 1.25F);
            camX = h[0] + (float) Math.sin(camYaw) * 0.1F;
            camY = 0.62F;
            camZ = h[1] + (float) Math.cos(camYaw) * 0.1F;
            viewPitch += (clamp(camPitch - 0.3F, -0.25F, 0.4F) - viewPitch) * smooth(0.2F, camDt);
            camDistNow = 0.4F;
            return;
        }
        float tx = px;
        float ty = 1.05F;
        float tz = pz;
        float want = 2.5F;
        // сзади диван или стойка: камера поднимается выше и смотрит сверху, а не прилипает к затылку
        float pitch = camPitch;
        float dist = camReach(tx, ty, tz, camYaw, pitch, want);
        for (float p = camPitch + 0.15F; dist < 1.7F && p <= 1.15F; p += 0.15F) {
            float d2 = camReach(tx, ty, tz, camYaw, p, want);
            if (d2 > dist + 0.25F) {
                dist = d2;
                pitch = p;
            }
        }
        if (snap) {
            viewPitch = pitch;
        } else {
            viewPitch += (pitch - viewPitch) * smooth(0.12F, camDt);
        }
        // расстояние считаем для фактического (сглаженного) наклона, чтобы камера не влетала в мебель на переходе
        dist = camReach(tx, ty, tz, camYaw, viewPitch, want);
        if (snap || dist < camDistNow) {
            camDistNow = dist;
        } else {
            camDistNow += (dist - camDistNow) * smooth(0.15F, camDt);
        }
        float cp = (float) Math.cos(viewPitch);
        float fx = (float) Math.sin(camYaw) * cp;
        float fy = -(float) Math.sin(viewPitch);
        float fz = (float) Math.cos(camYaw) * cp;
        camX = tx - fx * camDistNow;
        camY = ty - fy * camDistNow;
        camZ = tz - fz * camDistNow;
        if (shake > 0.0F) {
            camX += (rnd.nextFloat() - 0.5F) * shake * 0.08F;
            camY += (rnd.nextFloat() - 0.5F) * shake * 0.08F;
        }
    }

    private void updateTitle(float dt) {
        float a = realTime * 0.08F;
        camYaw = 0.5F + (float) Math.sin(a) * 0.12F;
        camPitch = 0.16F;
        camX = 4.6F + (float) Math.sin(a * 0.6F) * 0.25F;
        camZ = 0.7F;
        camY = 1.75F;
        pose.breathe += dt * 2.0F;
        pose.walk = 0.0F;
        pose.carry = 0.0F;
        pose.reach = 0.0F;
        blinkT -= dt;
        pose.blink = blinkT < 0.0F ? 1.0F : 0.0F;
        if (blinkT < -0.12F) {
            blinkT = 2.5F + rnd.nextFloat() * 3.0F;
        }
        power = true;
        for (int i = 0; i < d.lights.length; i++) {
            d.lights[i].on = i == Diner.L_GRILL ? 0.0F : 1.0F;
        }
        float fl = (float) Math.sin(realTime * 17.0F) + (float) Math.sin(realTime * 7.3F);
        d.lights[Diner.L_NEON].on = fl > 1.7F ? 0.2F : 1.0F;
        d.lights[Diner.L_HALL2].on = (float) Math.sin(realTime * 0.7F) > 0.97F ? 0.15F : 1.0F;
        setAmbient();
        fadeBlack = Math.max(0.0F, fadeBlack - dt);
    }

    // ------------------------------------------------------------------ мир: гриль, дверь, вещи
    private void updateWorld(float dt) {
        // гриль
        boolean anyGrill = false;
        for (int i = 0; i < 2; i++) {
            if (grill[i] >= 0.0F) {
                anyGrill = true;
                if (power) {
                    float before = grill[i];
                    grill[i] += dt * (up("grill") ? 1.4F : 1.0F);
                    if (before < COOK && grill[i] >= COOK) {
                        audio.sfx("ding", 1.0F, distVol(Diner.GRILL[0], Diner.GRILL[1], 0.8F));
                    }
                    if (before < COOK + BURN && grill[i] >= COOK + BURN) {
                        audio.sfx("burnt", 1.0F, distVol(Diner.GRILL[0], Diner.GRILL[1], 0.8F));
                        say(Tr.t("Котлета сгорела! Выброси её в мусорку."), 0xFFE8A070);
                    }
                }
            }
        }
        float sizzle = anyGrill && power ? distVol(Diner.GRILL[0], Diner.GRILL[1], 0.55F) : 0.0F;
        audio.loop(1, sizzle > 0.01F ? "sizzle" : "", sizzle);
        // дверь открывается перед гостями
        boolean near = false;
        for (Guest g : guests) {
            if (g.kind != K_SHADOW && g.x > 12.4F && g.x < 15.6F && Math.abs(g.z - 2.3F) < 1.2F && g.fade > 0.5F) {
                near = true;
            }
        }
        doorOpen = clamp(doorOpen + (near ? dt * 2.5F : -dt * 1.8F), 0.0F, 1.0F);
        if (near && !doorWasOpen) {
            audio.sfx("bell", 1.0F, distVol(14.0F, 2.3F, 0.7F));
        }
        doorWasOpen = near;
        // соусы ползут к цели (событие «вещи двигаются»)
        for (int i = 0; i < 4; i++) {
            condZ[i] += clamp(condTarget[i] - condZ[i], -dt * 0.45F, dt * 0.45F);
        }
        menuEyesT = Math.max(0.0F, menuEyesT - dt);
        d.swapTex(d.menuT0, d.menuT0 + 2, menuEyesT > 0.0F ? Textures.MENU_EYES : Textures.MENU_BURGER);
        // голова костюма поворачивается к тебе, когда не смотришь (со 2-й ночи)
        if (night >= 2) {
            float want = (float) Math.atan2(px - 11.25F, pz - 11.7F);
            if (!lastFrameSees(11.25F, 1.3F, 11.7F)) {
                costumeYaw = turn(costumeYaw, want, dt * 0.8F);
            }
        }
        // записка ночи появляется в 1 AM (первая — сразу)
        if (!noteShown && noteIdx >= 0 && noteIdx < Story.NOTES && (night == 1 || clock > HOUR)) {
            placeNote(noteIdx);
        }
        shake = Math.max(0.0F, shake - dt * 2.0F);
    }

    private void placeNote(int i) {
        noteShown = true;
        float[][] at = {{3.8F, 0.965F, 7.2F}, {11.25F, 1.155F, 12.2F}, {6.0F, 0.012F, 3.3F}, {10.3F, 0.785F, 7.55F}, {12.4F, 0.012F, 12.55F}};
        noteX = at[i][0];
        noteY = at[i][1];
        noteZ = at[i][2];
        if (night > 1) {
            say(Tr.t("Где-то в забегаловке появилась записка."), 0xFFD8C8A0);
        }
    }

    boolean noteHere() {
        // в совместной смене записку читает каждый сам: у напарника своя коллекция
        return noteShown && noteIdx >= 0 && (asOther || !P.notes.contains("n" + (noteIdx + 1)));
    }

    // ------------------------------------------------------------------ гости
    private void updateGuests(float dt) {
        // новые гости
        int present = 0;
        for (Guest g : guests) {
            if (g.kind >= 0 && g.kind != Models.K_STRANGER && g.kind != K_FAKE && g.state != G_GONE) {
                present++;
            }
        }
        float stopAt = endless ? Float.MAX_VALUE : night == BunnyProgress.NIGHTS ? HOUR * 4.6F : HOUR * 5.3F;
        nextSpawn -= dt;
        if (nextSpawn <= 0.0F && clock < stopAt && !finaleStarted) {
            if (present < MAX_GUESTS[night - 1] + (endless && clock > HOUR * 3 ? 1 : 0)) {
                spawnGuest();
                nextSpawn = SPAWN_GAP[night - 1] * (0.75F + rnd.nextFloat() * 0.5F) * (1.0F - 0.15F * Math.min(2, mates.size())) / endlessRamp();
            } else {
                nextSpawn = 3.0F;
            }
        }
        // очередь к кассе: по порядку прихода
        List<Guest> queue = new ArrayList<>();
        for (Guest g : guests) {
            if (g.state == G_ENTER || g.state == G_QUEUE) {
                queue.add(g);
            }
        }
        queue.sort((a, b) -> Integer.compare(a.id, b.id));
        for (int i = 0; i < queue.size(); i++) {
            Guest g = queue.get(i);
            float[] slot = queueSlot(i);
            float[] last = g.path.isEmpty() ? null : g.path.get(g.path.size() - 1);
            if (last != null && (Math.abs(last[0] - slot[0]) > 0.01F || Math.abs(last[1] - slot[1]) > 0.01F)) {
                if (g.state == G_QUEUE) {
                    g.path.clear();
                    g.pi = 0;
                    g.path.add(slot);
                    g.state = G_ENTER;
                } else {
                    g.path.set(g.path.size() - 1, slot);
                }
            }
        }
        float patK = power ? 1.0F : 0.5F;
        for (Guest g : guests) {
            g.t += dt;
            if (g.vanishing) {
                g.fade -= dt * 2.2F;
                if (g.fade <= 0.0F) {
                    g.state = G_GONE;
                }
                continue;
            }
            switch (g.state) {
                case G_ENTER, G_TO_SEAT, G_LEAVE, G_FINALE_WALK -> {
                    if (walk(g, dt)) {
                        if (g.state == G_ENTER) {
                            g.state = G_QUEUE;
                            g.yaw = -(float) Math.PI * 0.5F;
                        } else if (g.state == G_TO_SEAT) {
                            g.state = G_WAIT;
                            g.seated = true;
                            g.yaw = g.side < 0 ? (float) Math.PI * 0.5F : -(float) Math.PI * 0.5F;
                            g.wait = 0.0F;
                            g.waitMax = FOOD_PAT[night - 1] * (up("bell") ? 1.25F : 1.0F);
                        } else if (g.state == G_FINALE_WALK) {
                            g.state = G_FINALE_WAIT;
                            g.seated = true;
                            g.yaw = (float) Math.PI * 0.5F;
                            g.order[0] = Models.I_BURGER;
                            g.order[1] = Models.I_COFFEE;
                            g.got[0] = false;
                            g.got[1] = false;
                            g.waitMax = 1.0E9F;
                            line(Tr.t("Тень"), Tr.t("Бургер и кофе. Как обычно."));
                            audio.sfx("whisper", 0.8F, 0.9F);
                        } else {
                            g.state = G_GONE;
                        }
                    }
                    if (g.state == G_ENTER && queue.indexOf(g) > 0) {
                        g.wait += dt * patK * 0.5F;
                    }
                }
                case G_QUEUE -> {
                    g.walk = Math.max(0.0F, g.walk - dt * 5.0F);
                    g.yaw = turn(g.yaw, queue.indexOf(g) == 0 ? -(float) Math.PI * 0.5F : 0.0F, dt * 6.0F);
                    g.wait += dt * patK;
                    if (g.wait > g.waitMax) {
                        leaveAngry(g);
                    }
                }
                case G_WAIT -> {
                    g.wait += dt * patK;
                    g.walk = 0.0F;
                    if (g.wait > g.waitMax) {
                        leaveAngry(g);
                    }
                }
                case G_EAT -> {
                    if (g.t > 11.0F) {
                        tables[g.table] = T_DIRTY;
                        tableSeed[g.table] = rnd.nextInt(100);
                        leave(g);
                    }
                }
                case G_STRANGER -> {
                    g.headYaw = turn(g.headYaw, (float) Math.atan2(px - g.x, pz - g.z) - g.yaw, dt * 3.0F);
                    float dd = nearest(g.x, g.z);
                    if (dd < 2.3F || g.t > 28.0F) {
                        vanish(g, dd < 3.5F);
                    }
                }
                case G_DOORWAY -> {
                    if (nearest(g.x, g.z) < 4.5F || g.t > 7.5F) {
                        vanish(g, nearest(g.x, g.z) < 6.0F);
                    }
                }
                case G_WINDOW -> {
                    if (nearest(g.x, 10.0F) < 3.0F || g.t > 6.0F) {
                        vanish(g, false);
                    }
                }
                case G_STALK -> stalk(g, dt);
                case G_FINALE_WAIT -> {
                    g.headYaw = turn(g.headYaw, (float) Math.atan2(px - g.x, pz - g.z) - g.yaw, dt * 1.5F);
                }
                case G_FINALE_DONE -> {
                    if (g.t > 4.0F && !g.vanishing) {
                        g.vanishing = true;
                        audio.sfx("vanish", 0.7F, 1.0F);
                    }
                }
                default -> {
                }
            }
            if (g.state == G_FINALE_DONE && g.fade <= 0.0F) {
                g.state = G_GONE;
            }
        }
        // финал: Тень получила заказ, растворилась — рассвет и концовка
        if (finaleServed && phase == P_PLAY) {
            finaleT += dt;
            if (finaleT > 6.0F) {
                dawn = Math.min(1.0F, dawn + dt * 0.22F);
                if (dawn > 0.25F) {
                    d.swapTex(d.skyT0, d.skyT1, Textures.SKY_DAWN);
                }
                if (dawn >= 1.0F) {
                    reachEnding();
                }
            }
        }
        guests.removeIf(g -> g.state == G_GONE);
    }

    private float[] queueSlot(int i) {
        float[] r = Diner.REG_CUSTOMER;
        return i == 0 ? new float[]{r[0], r[1]} : new float[]{4.9F, r[1] - 1.05F * i};
    }

    private void spawnGuest() {
        Guest g = new Guest();
        g.kind = rnd.nextInt(4);
        g.look = rnd.nextInt(12);
        g.id = guestSeq++;
        g.x = Diner.DOOR_OUT[0];
        g.z = Diner.DOOR_OUT[1];
        g.state = G_ENTER;
        g.speed = 1.15F + rnd.nextFloat() * 0.3F;
        g.path.add(new float[]{Diner.DOOR_IN[0], Diner.DOOR_IN[1]});
        g.path.add(new float[]{5.0F, 2.6F});
        g.path.add(queueSlot(9));
        g.wait = 0.0F;
        g.waitMax = QUEUE_PAT[night - 1] * (up("bell") ? 1.25F : 1.0F);
        makeOrder(g);
        if (!specialDone && night >= 2 && clock > HOUR * 1.2F && (endless || clock < HOUR * 4.6F) && rnd.nextFloat() < 0.2F && !guest) {
            specialDone = !endless;
            int[] pool = night == 2 ? new int[]{Lore.SP_OLD, Lore.SP_COURIER}
                    : night == 3 ? new int[]{Lore.SP_OLD, Lore.SP_DARK, Lore.SP_COURIER}
                    : clock > HOUR * 3.0F ? new int[]{Lore.SP_GIRL, Lore.SP_DARK, Lore.SP_COURIER, Lore.SP_GIRL}
                    : new int[]{Lore.SP_DARK, Lore.SP_COURIER, Lore.SP_OLD};
            g.special = pool[rnd.nextInt(pool.length)];
            g.kind = switch (g.special) {
                case Lore.SP_OLD -> Models.K_BEAR;
                case Lore.SP_DARK -> Models.K_FOX;
                case Lore.SP_GIRL -> Models.K_CAT;
                default -> Models.K_DOG;
            };
            g.look = g.special * 2;
            guests.add(g);
            spawned++;
            return;
        }
        int[] ts = Lore.tells(night);
        boolean mimicHere = false;
        for (Guest o : guests) {
            mimicHere |= o.tell != 0 && o.state != G_GONE;
        }
        if (ts.length > 0 && !mimicHere && !taught && clock > HOUR * 0.7F && !guest) {
            // первый чужой ночи — с новым признаком, и подсказка, где правила
            taught = true;
            g.tell = ts[ts.length - 1];
            say(Lore.t("С новым гостем что-то не так... Правила висят у телефона на кухне.",
                    "Something is off about the new guest... The rules hang by the phone in the kitchen."), 0xFFE8C060);
        } else if (ts.length > 0 && !mimicHere && rnd.nextFloat() < Lore.mimicChance(night)) {
            g.tell = ts[rnd.nextInt(ts.length)];
        }
        guests.add(g);
        spawned++;
    }

    private void makeOrder(Guest g) {
        int r = rnd.nextInt(100);
        g.order[1] = Models.I_NONE;
        if (night == 1) {
            if (r < 45) {
                g.order[0] = Models.I_BURGER;
            } else if (r < 70) {
                g.order[0] = Models.I_SODA;
            } else {
                g.order[0] = Models.I_BURGER;
                g.order[1] = Models.I_SODA;
            }
        } else {
            if (r < 22) {
                g.order[0] = Models.I_BURGER;
            } else if (r < 34) {
                g.order[0] = Models.I_SODA;
            } else if (r < 48) {
                g.order[0] = Models.I_COFFEE;
            } else if (r < 70) {
                g.order[0] = Models.I_BURGER;
                g.order[1] = Models.I_SODA;
            } else if (r < (night >= 3 ? 88 : 100)) {
                g.order[0] = Models.I_BURGER;
                g.order[1] = Models.I_COFFEE;
            } else {
                g.order[0] = Models.I_BURGER;
                g.order[1] = Models.I_BURGER;
            }
        }
        g.got[0] = false;
        g.got[1] = g.order[1] == Models.I_NONE;
    }

    /** Шаг по пути; true — пришёл. */
    private boolean walk(Guest g, float dt) {
        if (g.pi >= g.path.size()) {
            return true;
        }
        float[] p = g.path.get(g.pi);
        float dx = p[0] - g.x;
        float dz = p[1] - g.z;
        float dl = (float) Math.sqrt(dx * dx + dz * dz);
        float step = g.speed * dt;
        g.walk = Math.min(1.0F, g.walk + dt * 5.0F);
        g.phase += dt * 7.5F * g.speed;
        if (dl < 1.0E-3F || dl <= step) {
            g.x = p[0];
            g.z = p[1];
            g.pi++;
            return g.pi >= g.path.size();
        }
        g.x += dx / dl * step;
        g.z += dz / dl * step;
        g.yaw = turn(g.yaw, (float) Math.atan2(dx, dz), dt * 8.0F);
        return false;
    }

    private void leave(Guest g) {
        g.state = G_LEAVE;
        g.seated = false;
        g.path.clear();
        g.pi = 0;
        if (g.table >= 0) {
            float sx = g.x;
            g.path.add(new float[]{sx, Diner.AISLE_Z});
            g.path.add(new float[]{Diner.AISLE_X, Diner.AISLE_Z});
            g.path.add(new float[]{Diner.AISLE_X, 2.6F});
        } else {
            g.path.add(new float[]{5.0F, Math.min(g.z, 2.6F)});
            g.path.add(new float[]{5.0F, 2.6F});
        }
        g.path.add(new float[]{Diner.DOOR_IN[0], Diner.DOOR_IN[1]});
        g.path.add(new float[]{Diner.DOOR_OUT[0], Diner.DOOR_OUT[1]});
    }

    private void leaveAngry(Guest g) {
        if (g.table >= 0 && tables[g.table] == T_TAKEN) {
            tables[g.table] = T_FREE;
        }
        lostN++;
        line(guestName(g), Story.angry(rnd.nextInt(3)));
        say(Tr.t("Гость ушёл, не дождавшись заказа."), 0xFFE87060);
        audio.sfx("angry", 0.9F + rnd.nextFloat() * 0.2F, distVol(g.x, g.z, 0.7F));
        leave(g);
    }

    private void vanish(Guest g, boolean sting) {
        if (g.vanishing) {
            return;
        }
        g.vanishing = true;
        audio.sfx("vanish", 0.9F + rnd.nextFloat() * 0.2F, 0.8F);
        if (sting) {
            audio.sfx("sting", 1.0F, 0.75F);
            shake = 0.6F;
        }
    }

    private String guestName(Guest g) {
        return switch (g.kind) {
            case Models.K_BEAR -> Tr.t("Медведь");
            case Models.K_DOG -> Tr.t("Пёс");
            case Models.K_FOX -> Tr.t("Лис");
            case Models.K_CAT -> Tr.t("Кот");
            default -> Tr.t("Гость");
        };
    }

    // ------------------------------------------------------------------ Тень в темноте
    private void stalk(Guest g, float dt) {
        // Тень идёт к «глазам» игрока (к камере), а не к зайчонку: в третьем лице иначе она всегда была бы в кадре.
        // Вдвоём-втроём выбирает ближайшего, а замирает, пока на неё смотрит хоть кто-то.
        Mate prey = null;
        float tx = camX;
        float tz = camZ;
        float dd = dist(px, pz, g.x, g.z);
        float dc = dist(camX, camZ, g.x, g.z);
        for (Mate m : mates) {
            float md = dist(m.x, m.z, g.x, g.z);
            if (md < Math.min(dd, dc)) {
                prey = m;
                dd = md;
                dc = md;
                tx = m.x;
                tz = m.z;
            }
        }
        boolean seen = anyoneSees(g.x, 1.3F, g.z) || anyoneSees(g.x, 0.6F, g.z);
        float dist0 = dist(tx, tz, g.x, g.z);
        if (!power && !seen && dist0 > 0.5F) {
            float sp = (night >= 5 ? 1.6F : 1.3F) * dt;
            float k = Math.min(sp, dist0) / dist0;
            float before = g.phase;
            g.x += (tx - g.x) * k;
            g.z += (tz - g.z) * k;
            g.walk = 1.0F;
            g.phase += dt * 6.0F;
            if ((int) (g.phase / Math.PI) != (int) (before / Math.PI)) {
                audio3.play("heavy_step", 0.85F + rnd.nextFloat() * 0.1F, distVol(g.x, g.z, 0.9F) + 0.05F, g.x, g.z);
            }
        } else {
            g.walk = Math.max(0.0F, g.walk - dt * 6.0F);
        }
        if (hidden && prey == null) {
            heartbeat(g);
            return;   // в укрытии Тень тебя не достанет (но ищет рядом)
        }
        g.yaw = (float) Math.atan2((prey == null ? px : prey.x) - g.x, (prey == null ? pz : prey.z) - g.z);
        heartbeat(g);
        if ((dc < 0.75F || dd < 0.7F) && wakeT <= 0.0F) {
            if (coop) {
                coopScare(g, prey);
            } else {
                scare(g);
            }
            return;
        }
        if (power) {
            vanish(g, false);
            audio.loop(2, "", 0.0F);
        }
    }

    private void heartbeat(Guest g) {
        float near = Math.min(dist(px, pz, g.x, g.z), dist(camX, camZ, g.x, g.z));
        float tension = clamp(1.0F - near / 9.0F, 0.0F, 1.0F);
        audio.loop(2, "heartbeat", 0.25F + tension * 0.75F);
    }

    private void scare(Guest g) {
        if (up("charm") && !charmUsed) {
            charmUsed = true;
            g.vanishing = true;
            g.state = G_GONE;
            g.fade = 0.0F;
            audio.sfx("vanish", 1.2F, 0.9F);
            audio.loop(2, "", 0.0F);
            say(Lore.charmSaved(), 0xFFB8E0A0);
            return;
        }
        scaresNight++;
        phase = P_SCARE;
        scareT = 0.0F;
        scarer = g;
        P.scares++;
        audio.sfx("scream", 1.0F, 0.75F);
        audio.loop(2, "", 0.0F);
        audio.loop(1, "", 0.0F);
    }

    /** Испуг в совместной смене: достаётся одному, остальные продолжают работать. */
    private void coopScare(Guest g, Mate m) {
        g.vanishing = true;
        g.fade = 0.0F;
        g.state = G_GONE;
        earned -= Math.min(earned, 10);
        restorePower(false);
        if (m == null) {
            wakeUp();
        } else {
            m.scares++;
            m.h0 = 0;
            m.h1 = 0;
        }
    }

    /** Тень достала этого зайчонка: крик, всё из лапок выпало, очнулся на кухне. */
    private void wakeUp() {
        P.scares++;
        own.sfx("scream", 1.0F, 0.75F);
        own.loop(2, "", 0.0F);
        px = 2.2F;
        pz = 6.5F;
        pyaw = (float) Math.PI * 0.5F;
        camYaw = pyaw;
        h0 = 0;
        h1 = 0;
        wakeT = 1.5F;
        dazeT = 2.0F;
        fadeBlack = 1.0F;
        placeCam(true);
        boolean was = personal;
        personal = true;
        say(Tr.t("Тень достала тебя! Ты очнулся на кухне."), 0xFFE87060);
        personal = was;
    }

    private void updateScare(float dt) {
        scareT += dt;
        Guest g = scarer;
        if (g != null) {
            // Тень бросается вплотную к камере
            float ang = (float) Math.atan2(g.x - px, g.z - pz);
            camYaw = ang;
            camPitch = 0.1F;
            camX = px;
            camY = 1.3F;
            camZ = pz;
            float k = Math.min(1.0F, scareT * 5.0F);
            g.x = px + (float) Math.sin(ang) * (1.5F - 0.62F * k);
            g.z = pz + (float) Math.cos(ang) * (1.5F - 0.62F * k);
            g.yaw = ang + (float) Math.PI;
        }
        shake = 1.0F;
        fadeBlack = scareT > 1.2F ? Math.min(1.0F, (scareT - 1.2F) * 2.0F) : 0.0F;
        if (scareT > 2.0F) {
            // приходишь в себя на кухне, прошло полчаса, свет снова есть
            guests.remove(g);
            scarer = null;
            phase = P_PLAY;
            restorePower(false);
            clock = Math.min(NIGHT_LEN - 5.0F, clock + HOUR * 0.5F);
            int lose = Math.min(earned, 10);
            earned -= lose;
            px = 2.2F;
            pz = 6.5F;
            pyaw = (float) Math.PI * 0.5F;
            camYaw = pyaw;
            h0 = 0;
            h1 = 0;
            wakeT = 1.5F;
            fadeBlack = 1.0F;
            placeCam(true);
            say(Tr.t("Ты очнулся на кухне. Прошло полчаса...") + (lose > 0 ? " -$" + lose : ""), 0xFFE87060);
        }
    }

    // ------------------------------------------------------------------ напарники
    /** Расстояние от точки до ближайшего зайчонка. */
    float nearest(float x, float z) {
        float best = dist(px, pz, x, z);
        for (Mate m : mates) {
            best = Math.min(best, dist(m.x, m.z, x, z));
        }
        return best;
    }

    boolean anyoneSees(float x, float y, float z) {
        if (lastFrameSees(x, y, z)) {
            return true;
        }
        for (Mate m : mates) {
            float dx = x - m.x;
            float dz = z - m.z;
            float l = (float) Math.sqrt(dx * dx + dz * dz);
            if (l < 14.0F && l > 0.01F && (dx * (float) Math.sin(m.camYaw) + dz * (float) Math.cos(m.camYaw)) / l > 0.72F) {
                return true;
            }
        }
        return false;
    }

    private void updateMates(float dt) {
        for (Mate m : mates) {
            m.busy = Math.max(0.0F, m.busy - dt);
            animate(m, dt);
        }
    }

    private void animate(Mate m, float dt) {
        float k = Math.min(1.0F, dt * 12.0F);
        float ox = m.x;
        float oz = m.z;
        if (dist(m.x, m.z, m.tx, m.tz) > 2.0F) {
            m.x = m.tx;
            m.z = m.tz;
        } else {
            m.x += (m.tx - m.x) * k;
            m.z += (m.tz - m.z) * k;
        }
        m.yaw = turn(m.yaw, m.tyaw, dt * 12.0F);
        float sp = dist(ox, oz, m.x, m.z) / Math.max(1.0E-3F, dt);
        Models.Pose q = m.pose;
        q.walk += (clamp(sp / WALK, 0.0F, 1.0F) - q.walk) * Math.min(1.0F, dt * 8.0F);
        q.run += ((sp > WALK * 1.3F ? 1.0F : 0.0F) - q.run) * Math.min(1.0F, dt * 6.0F);
        q.phase += dt * (sp > WALK * 1.3F ? 13.0F : 9.0F) * Math.min(1.0F, sp);
        q.carry += (((m.h0 != 0 || m.h1 != 0) ? 1.0F : 0.0F) - q.carry) * Math.min(1.0F, dt * 8.0F);
        q.reach += (((m.busy > 0.0F || m.hold >= 0.0F) ? 1.0F : 0.0F) - q.reach) * Math.min(1.0F, dt * 10.0F);
        q.breathe += dt * 2.2F;
    }

    /** Выполнить действие так, будто управляет напарник: подставить его положение и лапки, потом вернуть свои. */
    private void asMate(Mate m, Runnable action) {
        float sx = px;
        float sz = pz;
        float sy = pyaw;
        int s0 = h0;
        int s1 = h1;
        float sb = busy;
        float sct = cleanT;
        int stb = cleanTable;
        int stg = target;
        String sh = hint;
        float shp = holdProgress;
        String smsg = msg;
        float smt = msgT;
        int smc = msgColor;
        int snote = openNote;
        px = m.x;
        pz = m.z;
        pyaw = m.yaw;
        h0 = m.h0;
        h1 = m.h1;
        busy = m.busy;
        cleanT = m.cleanT;
        cleanTable = m.cleanTable;
        target = m.target;
        boolean shid = hidden;
        int shs = hideSpot;
        hidden = m.hidden;
        hideSpot = m.hideSpot;
        msgT = -1.0F;
        openNote = -1;
        asOther = true;
        action.run();
        asOther = false;
        m.h0 = h0;
        m.h1 = h1;
        m.busy = busy;
        m.cleanT = cleanT;
        m.cleanTable = cleanTable;
        m.hold = holdProgress;
        m.hidden = hidden;
        m.hideSpot = hideSpot;
        hidden = shid;
        hideSpot = shs;
        // сообщение и записка — лично тому, кто действовал
        if (msgT > 0.0F) {
            m.msgs++;
            m.msg = msg;
            m.msgColor = msgColor;
        }
        if (openNote >= 0) {
            m.notes++;
            m.noteIdx = openNote;
        }
        px = sx;
        pz = sz;
        pyaw = sy;
        h0 = s0;
        h1 = s1;
        busy = sb;
        cleanT = sct;
        cleanTable = stb;
        target = stg;
        hint = sh;
        holdProgress = shp;
        msg = smsg;
        msgT = smt;
        msgColor = smc;
        openNote = snote;
    }

    /** Хозяин: напарник нажал E у цели a, стоя в (x, z). */
    void mateUse(Mate m, int a, float x, float z, float yaw) {
        if (phase != P_PLAY || m.busy > 0.0F || a < 0 || a > A_LAST || !Diner.free(x, z, RADIUS * 0.5F)) {
            return;
        }
        asOther = true;
        float[] at = spot(a);
        asOther = false;
        if (at == null || dist(x, z, at[0], at[1]) > at[2] + 0.5F) {
            return;
        }
        m.x = m.tx = x;
        m.z = m.tz = z;
        m.yaw = m.tyaw = yaw;
        m.target = a;
        asMate(m, this::use);
    }

    /** Гость комнаты: мир приходит от хозяина, здесь — своя камера, звуки-петли и плавность. */
    private void mirror(float dt, Input in) {
        float k = Math.min(1.0F, dt * 10.0F);
        for (Guest g : guests) {
            if (dist(g.x, g.z, g.tx, g.tz) > 1.5F) {
                g.x = g.tx;
                g.z = g.tz;
            } else {
                g.x += (g.tx - g.x) * k;
                g.z += (g.tz - g.z) * k;
            }
            g.yaw = turn(g.yaw, g.tyaw, dt * 8.0F);
            g.phase += dt * 7.5F * g.speed * g.walk;
            g.t += dt;
        }
        for (Mate m : mates) {
            animate(m, dt);
        }
        for (int i = 0; i < 2; i++) {
            if (grill[i] >= 0.0F && power) {
                grill[i] += dt;
            }
        }
        float sizzle = (grill[0] >= 0.0F || grill[1] >= 0.0F) && power ? distVol(Diner.GRILL[0], Diner.GRILL[1], 0.55F) : 0.0F;
        own.loop(1, sizzle > 0.01F ? "sizzle" : "", sizzle);
        own.loop(0, power ? "amb_diner" : "amb_dark", power ? 0.55F : 0.7F);
        Guest stalker = null;
        for (Guest g : guests) {
            if (g.state == G_STALK && !g.vanishing) {
                stalker = g;
            }
        }
        if (stalker != null) {
            heartbeat(stalker);
        } else {
            own.loop(2, "", 0.0F);
        }
        d.swapTex(d.menuT0, d.menuT0 + 2, menuEyesT > 0.0F ? Textures.MENU_EYES : Textures.MENU_BURGER);
        if (dawn > 0.25F) {
            d.swapTex(d.skyT0, d.skyT1, Textures.SKY_DAWN);
        }
        shake = Math.max(0.0F, shake - dt * 2.0F);
        setAmbient();
        camDt = dt;
        placeCam(false);
        pickTarget();
        if (in.use && target != A_NONE) {
            busy = 0.3F;
        }
    }

    // ------------------------------------------------------------------ сеть: снимок мира
    /** Хозяин: всё, что нужно напарникам, чтобы видеть ту же смену. */
    void writeSnapshot(java.io.DataOutputStream o) throws java.io.IOException {
        o.writeByte(phase);
        o.writeByte(night);
        o.writeFloat(clock);
        o.writeByte(quota);
        o.writeShort(served);
        o.writeShort(earned);
        o.writeShort(tips);
        o.writeShort(cleanedN);
        o.writeShort(burgersN);
        o.writeShort(lostN);
        o.writeBoolean(power);
        o.writeBoolean(finaleStarted);
        o.writeFloat(dawn);
        o.writeFloat(doorOpen);
        o.writeFloat(menuEyesT);
        o.writeFloat(costumeYaw);
        o.writeFloat(grill[0]);
        o.writeFloat(grill[1]);
        for (int i = 0; i < 4; i++) {
            o.writeByte(tables[i]);
            o.writeByte(tableSeed[i]);
            o.writeFloat(condZ[i]);
        }
        o.writeBoolean(noteShown);
        o.writeByte(noteIdx);
        o.writeFloat(noteX);
        o.writeFloat(noteY);
        o.writeFloat(noteZ);
        o.writeByte(d.lights.length);
        for (Mesh.Light l : d.lights) {
            o.writeByte(Math.round(clamp(l.on, 0.0F, 1.0F) * 100.0F));
        }
        o.writeUTF(msg);
        o.writeInt(msgColor);
        o.writeFloat(msgPrivate ? 0.0F : msgT);
        o.writeUTF(subWho);
        o.writeUTF(sub);
        o.writeFloat(subT);
        o.writeUTF(failReason);
        o.writeShort(moneyPop);
        o.writeFloat(moneyPopT);
        o.writeFloat(phoneRing);
        o.writeByte(mimicsServed);
        o.writeFloat(huntT);
        o.writeByte(Math.min(32, guests.size()));
        for (int i = 0; i < Math.min(32, guests.size()); i++) {
            Guest g = guests.get(i);
            if (g.uid == 0) {
                g.uid = ++guestUid;
            }
            o.writeShort(g.uid);
            o.writeByte(g.kind);
            o.writeByte(g.look);
            o.writeShort(g.id);
            o.writeByte(g.state);
            o.writeFloat(g.x);
            o.writeFloat(g.z);
            o.writeFloat(g.yaw);
            o.writeFloat(g.walk);
            o.writeFloat(g.speed);
            o.writeFloat(g.fade);
            o.writeFloat(g.headYaw);
            o.writeByte(g.table);
            o.writeByte(g.side);
            o.writeByte(g.order[0]);
            o.writeByte(g.order[1]);
            o.writeByte((g.got[0] ? 1 : 0) | (g.got[1] ? 2 : 0) | (g.seated ? 4 : 0) | (g.vanishing ? 8 : 0) | ((g.tell & 7) << 4));
            o.writeFloat(g.wait);
            o.writeFloat(g.waitMax);
            o.writeByte(g.special);
        }
        // зайчата: сначала хозяин (место 0), потом напарники
        o.writeByte(mates.size() + 1);
        o.writeByte(mySlot);
        o.writeFloat(px);
        o.writeFloat(pz);
        o.writeFloat(pyaw);
        o.writeByte(h0);
        o.writeByte(h1);
        o.writeFloat(holdProgress);
        o.writeByte(0);
        o.writeByte(0);
        o.writeByte(-1);
        o.writeByte(0);
        o.writeUTF("");
        o.writeInt(0);
        o.writeBoolean(hidden);
        for (Mate m : mates) {
            o.writeByte(m.slot);
            o.writeFloat(m.x);
            o.writeFloat(m.z);
            o.writeFloat(m.yaw);
            o.writeByte(m.h0);
            o.writeByte(m.h1);
            o.writeFloat(m.hold);
            o.writeByte(m.scares);
            o.writeByte(m.notes);
            o.writeByte(m.noteIdx);
            o.writeByte(m.msgs);
            o.writeUTF(m.msg);
            o.writeInt(m.msgColor);
            o.writeBoolean(m.hidden);
        }
        o.writeByte(soundLog.size());
        for (Object[] s : soundLog) {
            o.writeUTF((String) s[0]);
            o.writeFloat((Float) s[1]);
            o.writeFloat((Float) s[2]);
            o.writeFloat(s.length > 3 ? (Float) s[3] : Float.NaN);
            o.writeFloat(s.length > 4 ? (Float) s[4] : Float.NaN);
        }
        soundLog.clear();
    }

    private int seenScares = -1;
    private int seenNotes;
    private int seenMsgs;

    /** Гость: начать повторять смену хозяина. */
    void joinNight(int n) {
        startNight(n);
        seenScares = -1;
    }

    void readSnapshot(java.io.DataInputStream in) throws java.io.IOException {
        int ph = in.readUnsignedByte();
        night = Math.max(1, Math.min(BunnyProgress.NIGHTS, in.readUnsignedByte()));
        clock = in.readFloat();
        quota = in.readUnsignedByte();
        served = in.readShort();
        earned = in.readShort();
        tips = in.readShort();
        cleanedN = in.readShort();
        burgersN = in.readShort();
        lostN = in.readShort();
        power = in.readBoolean();
        finaleStarted = in.readBoolean();
        dawn = in.readFloat();
        doorOpen = in.readFloat();
        menuEyesT = in.readFloat();
        costumeYaw = in.readFloat();
        grill[0] = in.readFloat();
        grill[1] = in.readFloat();
        for (int i = 0; i < 4; i++) {
            tables[i] = in.readUnsignedByte();
            tableSeed[i] = in.readUnsignedByte();
            condZ[i] = in.readFloat();
        }
        noteShown = in.readBoolean();
        noteIdx = in.readByte();
        noteX = in.readFloat();
        noteY = in.readFloat();
        noteZ = in.readFloat();
        int nl = in.readUnsignedByte();
        for (int i = 0; i < nl; i++) {
            float on = in.readUnsignedByte() / 100.0F;
            if (i < d.lights.length) {
                d.lights[i].on = on;
            }
        }
        String hm = in.readUTF();
        int hc = in.readInt();
        float ht = in.readFloat();
        // общие объявления хозяина видны всем, если своё личное сообщение не свежее
        if (ht > 3.7F && (msgT <= 0.0F || !hm.equals(msg))) {
            msg = hm;
            msgColor = hc;
            msgT = ht;
        }
        subWho = in.readUTF();
        sub = in.readUTF();
        subT = in.readFloat();
        failReason = in.readUTF();
        moneyPop = in.readShort();
        moneyPopT = in.readFloat();
        phoneRing = in.readFloat();
        mimicsServed = in.readUnsignedByte();
        huntT = in.readFloat();
        int n = in.readUnsignedByte();
        List<Guest> next = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int uid = in.readUnsignedShort();
            Guest g = null;
            for (Guest q : guests) {
                if (q.uid == uid) {
                    g = q;
                }
            }
            boolean fresh = g == null;
            if (fresh) {
                g = new Guest();
                g.uid = uid;
            }
            g.kind = in.readByte();
            g.look = in.readUnsignedByte();
            g.id = in.readShort();
            g.state = in.readUnsignedByte();
            g.tx = in.readFloat();
            g.tz = in.readFloat();
            g.tyaw = in.readFloat();
            g.walk = in.readFloat();
            g.speed = in.readFloat();
            g.fade = in.readFloat();
            g.headYaw = in.readFloat();
            g.table = Math.max(-1, Math.min(3, in.readByte()));
            g.side = in.readByte();
            g.order[0] = in.readUnsignedByte();
            g.order[1] = in.readUnsignedByte();
            int f = in.readUnsignedByte();
            g.got[0] = (f & 1) != 0;
            g.got[1] = (f & 2) != 0;
            g.seated = (f & 4) != 0;
            g.vanishing = (f & 8) != 0;
            g.tell = (f >> 4) & 7;
            g.wait = in.readFloat();
            g.waitMax = in.readFloat();
            g.special = in.readUnsignedByte();
            if (fresh) {
                g.x = g.tx;
                g.z = g.tz;
                g.yaw = g.tyaw;
            }
            next.add(g);
        }
        guests.clear();
        guests.addAll(next);
        int players = in.readUnsignedByte();
        List<Integer> present = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            int slot = in.readByte();
            float x = in.readFloat();
            float z = in.readFloat();
            float yaw = in.readFloat();
            int a = in.readUnsignedByte();
            int b = in.readUnsignedByte();
            float hold = in.readFloat();
            int scares = in.readUnsignedByte();
            int notes = in.readUnsignedByte();
            int note = in.readByte();
            int msgs = in.readUnsignedByte();
            String text = in.readUTF();
            int color = in.readInt();
            boolean hid = in.readBoolean();
            if (slot == mySlot) {
                if (hid != hidden) {
                    hidden = hid;
                    placeCam(true);
                }
                h0 = a;
                h1 = b;
                holdProgress = hold;
                if (seenScares < 0) {
                    seenScares = scares;
                    seenNotes = notes;
                    seenMsgs = msgs;
                }
                if (scares != seenScares) {
                    seenScares = scares;
                    wakeUp();
                }
                if (msgs != seenMsgs) {
                    seenMsgs = msgs;
                    say(text, color);
                }
                if (notes != seenNotes) {
                    seenNotes = notes;
                    if (note >= 0 && note < Story.NOTES) {
                        if (!P.notes.contains("n" + (note + 1))) {
                            P.notes.add("n" + (note + 1));
                            P.save();
                        }
                        openNote = note;
                    } else if (note == BunnyEngine.RULES_NOTE) {
                        openNote = note;
                    }
                }
                continue;
            }
            present.add(slot);
            for (Mate m : mates) {
                if (m.slot == slot) {
                    m.tx = x;
                    m.tz = z;
                    m.tyaw = yaw;
                    m.h0 = a;
                    m.h1 = b;
                    m.hold = hold;
                    m.hidden = hid;
                    if (!m.seen) {
                        m.x = x;
                        m.z = z;
                        m.seen = true;
                    }
                }
            }
        }
        mates.removeIf(m -> !present.contains(m.slot));
        int sounds = in.readUnsignedByte();
        for (int i = 0; i < sounds; i++) {
            String id = in.readUTF();
            float pitch = in.readFloat();
            float vol = in.readFloat();
            float sx = in.readFloat();
            float sz = in.readFloat();
            if (Float.isNaN(sx) || Float.isNaN(sz)) {
                own.sfx(id, pitch, vol);
            } else {
                own.sfx3(id, pitch, distVol(sx, sz, vol), angleTo(sx, sz));
            }
        }
        if (ph != phase && ph != P_SCARE) {
            phase = ph;
            if (ph == P_DONE || ph == P_ENDING || ph == P_FAILED) {
                stopLoops();
                if (ph != P_FAILED) {
                    shareProgress();
                }
            }
        }
    }

    // ------------------------------------------------------------------ режиссёр паранормального
    private void director(float dt) {
        int hour = (int) (clock / HOUR);
        // сценарные события по ночам
        if (night == 1 && !scripted[0] && clock > HOUR * 3.2F) {
            scripted[0] = true;
            windowFigure();
        }
        if (night == 2 && !scripted[0] && clock > HOUR * 2.5F) {
            scripted[0] = true;
            blackout();
        }
        if (night == 3 && !scripted[0] && clock > HOUR * 3.55F) {
            scripted[0] = true;
            blackout();
        }
        if (night >= 4 && !scripted[0] && clock > HOUR * (night == 4 ? 2.0F : 1.5F)) {
            scripted[0] = true;
            blackout();
        }
        if (night >= 4 && !scripted[1] && clock > HOUR * (night == 4 ? 4.3F : 3.55F)) {
            scripted[1] = true;
            blackout();
        }
        if (night == BunnyProgress.NIGHTS && !endless && !finaleStarted && clock > HOUR * 5.0F) {
            startFinale();
        }
        // стук в подсобке
        if (noiseT > 0.0F) {
            noiseT -= dt;
            noiseNext -= dt;
            boolean inBack = pz > Diner.HALL_D - 0.2F && px > Diner.BX0;
            for (Mate m : mates) {
                inBack |= m.z > Diner.HALL_D - 0.2F && m.x > Diner.BX0;
            }
            if (inBack) {
                noiseT = 0.0F;
                noiseIgnored = 0.0F;
                say(Tr.t("В подсобке никого. Только голова костюма на полке."), 0xFFB8B0C8);
            } else if (noiseNext <= 0.0F) {
                noiseNext = 0.9F + rnd.nextFloat() * 1.4F;
                audio.sfx(rnd.nextInt(3) == 0 ? "scratch" : "knock", 0.85F + rnd.nextFloat() * 0.3F, distVol(12.5F, 11.5F, 1.0F) * 0.9F + 0.08F);
            }
            if (noiseT <= 0.0F && !inBack && night >= 3 && power) {
                noiseIgnored = 0.0F;
                say(Tr.t("Стук стих. Свет мигнул..."), 0xFFB8B0C8);
                blackout();
            }
        }
        if (finaleStarted || !power) {
            return;
        }
        nextEvent -= dt;
        if (nextEvent > 0.0F) {
            return;
        }
        nextEvent = EVENT_GAP[night - 1] * (0.7F + rnd.nextFloat() * 0.6F);
        // случайное событие по силе ночи
        int roll = rnd.nextInt(100);
        if (night == 1) {
            if (roll < 50) {
                flicker();
            } else if (roll < 80 || strangerDone || hour < 2) {
                backroomNoise();
            } else {
                stranger();
            }
            return;
        }
        if (roll < 18) {
            flicker();
        } else if (roll < 34) {
            backroomNoise();
        } else if (roll < 48) {
            stranger();
        } else if (roll < 62) {
            doorwayShadow();
        } else if (roll < 72) {
            if (night >= 3) {
                moveThings();
            } else {
                flicker();
            }
        } else if (roll < 80) {
            vanishGuest();
        } else if (roll < 88) {
            windowFigure();
        } else if (roll < 94) {
            if (night >= 3) {
                menuEyesT = 9.0F;
                audio.sfx("whisper", 1.0F, 0.5F);
            } else {
                doorwayShadow();
            }
        } else if (night >= 3 && blackoutsThisNight < 3) {
            blackout();
        } else {
            flicker();
        }
    }

    private void flicker() {
        flickerT = 1.6F;
        audio.sfx("flicker", 1.0F, 0.75F);
    }

    void blackout() {
        if (!power) {
            return;
        }
        power = false;
        blackoutsThisNight++;
        audio.sfx("power_off", 1.0F, 1.0F);
        say(Tr.t("Свет погас! Щиток — в подсобке."), 0xFFE8C060);
        if (night >= 4) {
            // Тень выходит из подсобки (если ты не стоишь прямо у проёма)
            Guest g = new Guest();
            g.kind = K_SHADOW;
            g.state = G_STALK;
            boolean nearDoor = nearest(Diner.DOORWAY[0], Diner.DOORWAY[1]) < 5.0F;
            g.x = nearDoor ? 13.2F : Diner.DOORWAY[0];
            g.z = nearDoor ? 2.0F : Diner.DOORWAY[1] - 0.3F;
            if (nearDoor) {
                g.x = 8.6F;
                g.z = 0.8F;
            }
            g.fade = 1.0F;
            guests.add(g);
            audio.sfx("breath", 0.9F, 0.7F);
            say(Tr.t("Свет погас! Не своди глаз с того, кто вышел из подсобки. Щиток — там же."), 0xFFE8C060);
        }
    }

    private void restorePower(boolean byPlayer) {
        if (power) {
            return;
        }
        power = true;
        audio.sfx("power_on", 1.0F, 1.0F);
        if (byPlayer) {
            P.blackoutsFixed++;
            say(Tr.t("Свет снова есть."), 0xFFB8E0A0);
        }
        for (Guest g : guests) {
            if (g.state == G_STALK) {
                g.vanishing = true;
            }
        }
        audio.loop(2, "", 0.0F);
    }

    private void backroomNoise() {
        if (noiseT > 0.0F) {
            return;
        }
        noiseT = night >= 3 ? 26.0F : 10.0F;
        noiseNext = 0.2F;
        if (night >= 3) {
            say(Tr.t("Из подсобки стучат. Может, проверить?"), 0xFFB8B0C8);
        }
    }

    private void stranger() {
        if (strangerDone && night == 1) {
            return;
        }
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            float[] t = Diner.TABLES[i];
            if (tables[i] == T_FREE && !anyoneSees(t[0], 1.0F, t[1]) && nearest(t[0], t[1]) > 4.0F) {
                free.add(i);
            }
        }
        if (free.isEmpty()) {
            return;
        }
        strangerDone = true;
        int ti = free.get(rnd.nextInt(free.size()));
        Guest g = new Guest();
        g.kind = Models.K_STRANGER;
        g.state = G_STRANGER;
        g.side = rnd.nextBoolean() ? -1 : 1;
        g.x = Diner.TABLES[ti][0] + g.side * 0.85F;
        g.z = Diner.TABLES[ti][1];
        g.yaw = g.side < 0 ? (float) Math.PI * 0.5F : -(float) Math.PI * 0.5F;
        g.seated = true;
        guests.add(g);
    }

    private void doorwayShadow() {
        if (nearest(Diner.DOORWAY[0], Diner.DOORWAY[1]) < 6.0F) {
            return;
        }
        for (Guest o : guests) {
            if (o.kind == K_SHADOW) {
                return;
            }
        }
        Guest g = new Guest();
        g.kind = K_SHADOW;
        g.state = G_DOORWAY;
        g.x = Diner.DOORWAY[0];
        g.z = Diner.DOORWAY[1] + 0.1F;
        g.yaw = (float) Math.PI;
        guests.add(g);
        audio.sfx("breath", 1.0F, distVol(g.x, g.z, 0.8F) + 0.15F);
    }

    private void windowFigure() {
        Guest g = new Guest();
        g.kind = K_SHADOW;
        g.state = G_WINDOW;
        g.x = Diner.WIN_X0 + 0.6F + rnd.nextFloat() * (Diner.WIN_X1 - Diner.WIN_X0 - 1.2F);
        g.z = 11.3F;
        g.yaw = (float) Math.PI;
        guests.add(g);
        if (night >= 2) {
            audio.sfx("glass_knock", 1.0F, 0.6F);
        }
    }

    private void moveThings() {
        for (int k = 0; k < 4; k++) {
            int i = rnd.nextInt(4);
            float[] t = Diner.TABLES[i];
            if (anyoneSees(t[0], 0.8F, t[1]) && nearest(t[0], t[1]) < 8.0F) {
                condTarget[i] = condTarget[i] == 0.0F ? (rnd.nextBoolean() ? 0.38F : -0.38F) : 0.0F;
                audio.sfx("slide", 1.0F, distVol(t[0], t[1], 0.9F));
                return;
            }
        }
        menuEyesT = 8.0F;
    }

    private void vanishGuest() {
        for (Guest g : guests) {
            if (g.state == G_WAIT && !anyoneSees(g.x, 1.0F, g.z)) {
                g.vanishing = true;
                g.fade = 0.0F;
                tables[g.table] = T_FREE;
                say(Tr.t("Гость за столиком ") + (g.table + 1) + Tr.t(" исчез. Его заказ больше не нужен."), 0xFFB8B0C8);
                audio.sfx("whisper", 1.1F, 0.5F);
                return;
            }
        }
        flicker();
    }

    private void startFinale() {
        finaleStarted = true;
        say(Tr.t("Пять утра. В зале вдруг стало пусто."), 0xFFD8B0E8);
        audio.sfx("sting", 0.8F, 0.9F);
        for (Guest g : guests) {
            if (g.kind != K_SHADOW) {
                if (g.table >= 0 && tables[g.table] == T_TAKEN) {
                    tables[g.table] = T_FREE;
                }
                g.vanishing = true;
            } else {
                g.vanishing = true;
            }
        }
        restorePower(false);
        tables[0] = T_FREE;
        Guest g = new Guest();
        g.kind = K_SHADOW;
        g.state = G_FINALE_WALK;
        g.x = Diner.DOORWAY[0];
        g.z = Diner.DOORWAY[1];
        g.speed = 0.8F;
        g.table = 0;
        g.side = -1;
        g.path.add(new float[]{12.5F, 9.0F});
        g.path.add(new float[]{Diner.AISLE_X, 9.0F});
        g.path.add(new float[]{Diner.AISLE_X, Diner.AISLE_Z});
        g.path.add(new float[]{Diner.TABLES[0][0] - 0.85F, Diner.AISLE_Z});
        g.path.add(new float[]{Diner.TABLES[0][0] - 0.85F, Diner.TABLES[0][1]});
        tables[0] = T_TAKEN;
        guests.add(g);
    }

    // ------------------------------------------------------------------ свет
    private void updateLights(float dt) {
        flickerT = Math.max(0.0F, flickerT - dt);
        Mesh.Light[] L = d.lights;
        float base = power ? (finaleStarted && dawn <= 0.0F ? 0.55F : 1.0F) : 0.0F;
        // мигание при сбое: новое состояние ламп раз в ~70 мс, а не каждый кадр — иначе на 144 Гц это жёсткий стробоскоп
        strobeT -= dt;
        if (strobeT <= 0.0F) {
            strobeT = 0.055F + rnd.nextFloat() * 0.05F;
            strobeBits = rnd.nextInt();
        }
        for (int i = Diner.L_KITCHEN; i <= Diner.L_HALL3; i++) {
            float v = base;
            if (flickerT > 0.0F && power && i != Diner.L_KITCHEN) {
                v = ((strobeBits >> ((i * 3) & 31)) & 7) < 4 ? 0.1F : 1.0F;
            }
            L[i].on = v;
        }
        float neon = power ? 1.0F : 0.0F;
        if (power && ((float) Math.sin(realTime * 13.0F) + (float) Math.sin(realTime * 5.1F)) > 1.82F) {
            neon = 0.25F;
        }
        L[Diner.L_NEON].on = neon;
        // лампа в подсобке: редкие короткие провалы с частотой в секунду, не зависящей от FPS
        backDipT -= dt;
        if (backDipT <= 0.0F && rnd.nextFloat() < dt * (power ? 0.9F : 3.6F)) {
            backDipT = 0.06F + rnd.nextFloat() * 0.06F;
        }
        L[Diner.L_BACK].on = backDipT > 0.0F ? 0.2F : (power ? 1.0F : 0.75F);
        L[Diner.L_EXIT].on = 1.0F;
        boolean grillOn = power && (grill[0] >= 0.0F || grill[1] >= 0.0F);
        L[Diner.L_GRILL].on = grillOn ? 0.8F + 0.2F * (float) Math.sin(realTime * 9.0F) : 0.0F;
        L[Diner.L_STREET].on = 1.0F - dawn * 0.8F;
        L[Diner.L_STREET2].on = 1.0F - dawn * 0.8F;
        setAmbient();
        String ambLoop = power ? "amb_diner" : "amb_dark";
        audio.loop(0, ambLoop, power ? 0.55F : 0.7F);
    }

    private void setAmbient() {
        float k = power ? 1.0F : 0.3F;
        float dk = dawn * 0.25F;
        amb[0] = 0.22F * k + dk;
        amb[1] = 0.2F * k + dk * 0.9F;
        amb[2] = 0.27F * k + dk * 0.8F;
        amb[3] = 0.11F;
        amb[4] = 0.1F;
        amb[5] = 0.1F;
        amb[6] = 0.34F + dawn * 0.4F;
        amb[7] = 0.34F + dawn * 0.35F;
        amb[8] = 0.46F + dawn * 0.3F;
    }

    // ------------------------------------------------------------------ взаимодействие
    private void pickTarget() {
        target = A_NONE;
        hint = null;
        if (busy > 0.0F || wakeT > 0.0F) {
            return;
        }
        float best = Float.MAX_VALUE;
        float fx = (float) Math.sin(pyaw);
        float fz = (float) Math.cos(pyaw);
        if (hidden) {
            target = A_HIDE0 + hideSpot;
            hint = Lore.t("Вылезти", "Get out");
            return;
        }
        for (int a = 0; a <= A_LAST; a++) {
            if (a == A_REFUSE) {
                continue;
            }
            float[] p = spot(a);
            if (p == null) {
                continue;
            }
            float dx = p[0] - px;
            float dz = p[1] - pz;
            float dd = (float) Math.sqrt(dx * dx + dz * dz);
            if (dd > p[2]) {
                continue;
            }
            float dot = dd > 1.0E-3F ? (dx * fx + dz * fz) / dd : 1.0F;
            if (dot < -0.35F) {
                continue;
            }
            String label = label(a);
            if (label == null) {
                continue;
            }
            float score = dd - dot * 0.5F - (a == A_NOTE ? 0.6F : 0.0F);
            if (score < best) {
                best = score;
                target = a;
                hint = label;
            }
        }
    }

    /** Точка цели {x, z, дотягиваемость} или null, если цели нет. */
    private float[] spot(int a) {
        return switch (a) {
            case A_REGISTER -> new float[]{Diner.REGISTER[0], Diner.REGISTER[1], 1.1F};
            case A_FRIDGE -> new float[]{Diner.FRIDGE[0], Diner.FRIDGE[1], 0.95F};
            case A_GRILL -> new float[]{Diner.GRILL[0], Diner.GRILL[1], 1.05F};
            case A_BUNS -> new float[]{Diner.BUNS[0], Diner.BUNS[1], 0.9F};
            case A_SODA -> new float[]{Diner.SODA[0], Diner.SODA[1], 0.9F};
            case A_COFFEE -> new float[]{Diner.COFFEE[0], Diner.COFFEE[1], 0.95F};
            case A_TRASH -> new float[]{Diner.TRASH[0], Diner.TRASH[1], 0.95F};
            case A_FUSE -> new float[]{Diner.FUSE[0], Diner.FUSE[1], 1.0F};
            case A_NOTE -> noteHere() ? new float[]{noteX, noteZ, 1.0F} : null;
            case A_PHONE -> new float[]{Diner.PHONE[0], Diner.PHONE[1], 1.05F};
            case A_REFUSE -> new float[]{Diner.REGISTER[0], Diner.REGISTER[1], 1.1F};
            case A_HIDE0 -> new float[]{HIDE[0][0], HIDE[0][1], 0.9F};
            case A_HIDE1 -> new float[]{HIDE[1][0], HIDE[1][1], 0.9F};
            case A_FAKE -> {
                Guest f = fake();
                yield f == null ? null : new float[]{f.x, f.z, 1.4F};
            }
            default -> {
                int t = a - A_TABLE;
                yield t >= 0 && t < 4 ? new float[]{Diner.TABLES[t][0], Diner.TABLES[t][1], 1.65F} : null;
            }
        };
    }

    private boolean handFree() {
        return h0 == 0 || h1 == 0;
    }

    private boolean holding(int id) {
        return h0 == id || h1 == id;
    }

    private void give(int id) {
        if (h0 == 0) {
            h0 = id;
        } else {
            h1 = id;
        }
    }

    private void take(int id) {
        if (h0 == id) {
            h0 = h1;
            h1 = 0;
        } else if (h1 == id) {
            h1 = 0;
        }
    }

    private Guest atRegister() {
        Guest best = null;
        for (Guest g : guests) {
            if (g.state == G_QUEUE && dist(g.x, g.z, Diner.REG_CUSTOMER[0], Diner.REG_CUSTOMER[1]) < 0.15F) {
                best = g;
            }
        }
        return best;
    }

    private Guest atTable(int t) {
        for (Guest g : guests) {
            if (g.table == t && (g.state == G_WAIT || g.state == G_FINALE_WAIT) && !g.vanishing) {
                return g;
            }
        }
        return null;
    }

    private int cookedSlot() {
        for (int i = 0; i < 2; i++) {
            if (grill[i] >= COOK && grill[i] < COOK + BURN) {
                return i;
            }
        }
        return -1;
    }

    private int burntSlot() {
        for (int i = 0; i < 2; i++) {
            if (grill[i] >= COOK + BURN) {
                return i;
            }
        }
        return -1;
    }

    private int emptySlot() {
        for (int i = 0; i < 2; i++) {
            if (grill[i] < 0.0F) {
                return i;
            }
        }
        return -1;
    }

    /** Подпись действия для подсказки «[E] ...» или null, если сейчас тут делать нечего. */
    private String label(int a) {
        switch (a) {
            case A_REGISTER -> {
                Guest g = atRegister();
                if (g == null) {
                    return null;
                }
                if (g.special != 0) {
                    return Lore.specialLabel(g.special) + Lore.t("  ·  [R] Отказать", "  ·  [R] Refuse");
                }
                if (g.tell == Lore.TELL_ORDER) {
                    return Tr.t("Принять заказ") + " («" + Lore.trapOrder(g.id) + "»)" + Lore.t("  ·  [R] Отказать", "  ·  [R] Refuse");
                }
                return night >= 2 ? Tr.t("Принять заказ") + Lore.t("  ·  [R] Отказать", "  ·  [R] Refuse") : Tr.t("Принять заказ");
            }
            case A_HIDE0, A_HIDE1 -> {
                return huntT > 0.0F || night >= 3 ? Lore.hideLabel(a - A_HIDE0) : null;
            }
            case A_FAKE -> {
                return Lore.fakeLabel();
            }
            case A_PHONE -> {
                return phoneRing > 0.0F ? Lore.t("Снять трубку", "Answer the phone") : Lore.t("Правила смены", "Shift rules");
            }
            case A_FRIDGE -> {
                return handFree() ? Tr.t("Взять котлету") : Tr.t("Лапки заняты");
            }
            case A_GRILL -> {
                if (holding(Models.I_BUN) && cookedSlot() >= 0) {
                    return Tr.t("Собрать бургер");
                }
                if (holding(Models.I_RAW) && emptySlot() >= 0) {
                    return power ? Tr.t("Положить котлету на гриль") : Tr.t("Гриль без света не работает");
                }
                if (burntSlot() >= 0 && handFree()) {
                    return Tr.t("Снять сгоревшую котлету");
                }
                if (cookedSlot() >= 0) {
                    return Tr.t("Котлета готова: нужна булочка");
                }
                if (grill[0] >= 0.0F || grill[1] >= 0.0F) {
                    return Tr.t("Котлета жарится...");
                }
                return holding(Models.I_RAW) ? Tr.t("Гриль занят") : null;
            }
            case A_BUNS -> {
                return handFree() ? Tr.t("Взять булочку") : Tr.t("Лапки заняты");
            }
            case A_SODA -> {
                if (!power) {
                    return Tr.t("Автомат без света не работает");
                }
                return handFree() ? Tr.t("Налить газировку") : Tr.t("Лапки заняты");
            }
            case A_COFFEE -> {
                if (!power) {
                    return Tr.t("Кофеварка без света не работает");
                }
                return handFree() ? Tr.t("Налить кофе") : Tr.t("Лапки заняты");
            }
            case A_TRASH -> {
                return h0 != 0 || h1 != 0 ? Tr.t("Выбросить из лапок") : null;
            }
            case A_FUSE -> {
                return power ? null : Tr.t("Включить свет");
            }
            case A_NOTE -> {
                return Tr.t("Прочитать записку");
            }
            default -> {
                int t = a - A_TABLE;
                if (t < 0 || t >= 4) {
                    return null;
                }
                Guest g = atTable(t);
                if (g != null) {
                    return matchCount(g) > 0 ? Tr.t("Отдать заказ") : Tr.t("Ждёт: ") + needText(g);
                }
                if (tables[t] == T_DIRTY) {
                    return Tr.t("Убрать столик (держи)");
                }
                return null;
            }
        }
    }

    private int matchCount(Guest g) {
        int n = 0;
        int a = h0;
        int b = h1;
        for (int i = 0; i < 2; i++) {
            if (!g.got[i] && g.order[i] != 0) {
                if (a == g.order[i]) {
                    a = -1;
                    n++;
                } else if (b == g.order[i]) {
                    b = -1;
                    n++;
                }
            }
        }
        return n;
    }

    String needText(Guest g) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            if (!g.got[i] && g.order[i] != 0) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(Story.item(g.order[i]));
            }
        }
        return sb.toString();
    }

    private void use() {
        if (target == A_NONE) {
            return;
        }
        switch (target) {
            case A_REGISTER -> takeOrder();
            case A_REFUSE -> refuseGuest();
            case A_HIDE0, A_HIDE1 -> toggleHide(target - A_HIDE0);
            case A_FAKE -> shooFake();
            case A_PHONE -> usePhone();
            case A_FRIDGE -> {
                if (handFree()) {
                    give(Models.I_RAW);
                    busy = 0.45F;
                    audio.sfx("fridge", 1.0F, 0.7F);
                } else {
                    say(Tr.t("В лапках можно держать только две вещи."), 0xFFE8C060);
                }
            }
            case A_GRILL -> useGrill();
            case A_BUNS -> {
                if (handFree()) {
                    give(Models.I_BUN);
                    busy = 0.3F;
                    audio.sfx("pickup", 1.1F, 0.6F);
                } else {
                    say(Tr.t("В лапках можно держать только две вещи."), 0xFFE8C060);
                }
            }
            case A_SODA -> {
                if (power && handFree()) {
                    give(Models.I_SODA);
                    busy = up("coffee") ? 0.55F : 1.1F;
                    audio.sfx("pour", 1.0F, 0.8F);
                }
            }
            case A_COFFEE -> {
                if (power && handFree()) {
                    give(Models.I_COFFEE);
                    busy = up("coffee") ? 0.7F : 1.4F;
                    audio.sfx("coffee", 1.0F, 0.8F);
                }
            }
            case A_TRASH -> {
                if (h0 != 0 || h1 != 0) {
                    h0 = 0;
                    h1 = 0;
                    busy = 0.3F;
                    audio.sfx("trash", 1.0F, 0.7F);
                }
            }
            case A_FUSE -> {
                if (!power) {
                    busy = 0.6F;
                    restorePower(true);
                }
            }
            case A_NOTE -> {
                String id = "n" + (noteIdx + 1);
                if (!asOther && !P.notes.contains(id)) {
                    P.notes.add(id);
                    P.save();
                }
                openNote = noteIdx;
                audio.sfx("page", 1.0F, 0.8F);
            }
            default -> useTable(target - A_TABLE);
        }
    }

    private void useGrill() {
        int c = cookedSlot();
        if (holding(Models.I_BUN) && c >= 0) {
            take(Models.I_BUN);
            give(Models.I_BURGER);
            grill[c] = -1.0F;
            busy = 0.5F;
            burgersN++;
            audio.sfx("assemble", 1.0F, 0.8F);
            return;
        }
        int e = emptySlot();
        if (holding(Models.I_RAW) && e >= 0 && power) {
            take(Models.I_RAW);
            grill[e] = 0.0F;
            busy = 0.4F;
            audio.sfx("sizzle_start", 1.0F, 0.8F);
            return;
        }
        int b = burntSlot();
        if (b >= 0 && handFree()) {
            grill[b] = -1.0F;
            give(Models.I_BURNT);
            busy = 0.3F;
            audio.sfx("pickup", 0.8F, 0.6F);
            return;
        }
        if (c >= 0) {
            say(Tr.t("Возьми булочку на заднем столе и подойди с ней к грилю."), 0xFFE8C060);
        }
    }

    // ------------------------------------------------------------------ особые гости
    private void acceptSpecial(Guest g) {
        int sp = g.special;
        g.special = 0;
        busy = 0.5F;
        switch (sp) {
            case Lore.SP_DARK -> {
                P.runClean = false;
                line(Lore.specialWho(sp), Lore.specialBad(sp));
                leave(g);
                blackout();
            }
            case Lore.SP_GIRL -> {
                P.runClean = false;
                line(Lore.specialWho(sp), Lore.specialBad(sp));
                g.state = G_LEAVE;
                g.path.clear();
                g.pi = 0;
                g.path.add(new float[]{Diner.AISLE_X, Diner.AISLE_Z});
                g.path.add(new float[]{Diner.DOORWAY[0], Diner.DOORWAY[1] - 0.6F});
                g.path.add(new float[]{Diner.DOORWAY[0], Diner.DOORWAY[1] + 0.8F});
                g.mimicT = -1.0F;
                nextHunt = clock + 4.0F;
                audio.sfx("music_box", 1.0F, 0.6F);
            }
            default -> {
                line(Lore.specialWho(sp), Lore.specialGood(sp));
                earned += 15;
                moneyPop = 15;
                moneyPopT = 1.6F;
                audio.sfx("cash", 1.0F, 0.8F);
                leave(g);
            }
        }
    }

    private void refuseSpecial(Guest g) {
        int sp = g.special;
        g.special = 0;
        busy = 0.5F;
        if (sp == Lore.SP_GIRL) {
            line(Lore.specialWho(sp), Lore.specialGood(sp));
            earned += 3;
            moneyPop = 3;
            moneyPopT = 1.6F;
            vanish(g, true);
            leave(g);
        } else if (sp == Lore.SP_DARK) {
            line(Lore.specialWho(sp), Lore.specialGood(sp));
            leave(g);
        } else {
            line(Lore.specialWho(sp), Lore.specialBad(sp));
            leave(g);
        }
    }

    // ------------------------------------------------------------------ охота и прятки
    private void startHunt() {
        huntT = night >= 5 ? 28.0F : 24.0F;
        Guest h = new Guest();
        h.kind = K_SHADOW;
        h.state = G_HUNT;
        boolean nearDoor = nearest(Diner.DOORWAY[0], Diner.DOORWAY[1]) < 5.0F;
        h.x = nearDoor ? Diner.DOOR_IN[0] : Diner.DOORWAY[0];
        h.z = nearDoor ? Diner.DOOR_IN[1] : Diner.DOORWAY[1] - 0.3F;
        h.fade = 1.0F;
        h.t = 0.0F;
        guests.add(h);
        audio.sfx("sting", 0.8F, 0.8F);
        audio3.play("whisper", 0.9F, 0.9F, h.x, h.z);
        say(Lore.huntStart(), 0xFFFF7060);
    }

    private Guest hunter() {
        for (Guest g : guests) {
            if (g.state == G_HUNT && !g.vanishing) {
                return g;
            }
        }
        return null;
    }

    private void updateHunt(float dt, Input in) {
        if (huntT <= 0.0F) {
            breath = Math.min(1.0F, breath + dt / 3.0F);
            if ((night >= 3 || endless) && !finaleStarted && clock >= nextHunt && phase == P_PLAY && !guest) {
                nextHunt = clock + HOUR * (1.6F + rnd.nextFloat() * 0.8F) / endlessRamp();
                startHunt();
            }
            return;
        }
        huntT -= dt;
        Guest g = hunter();
        if (g == null) {
            huntT = 0.0F;
            return;
        }
        if (huntT <= 0.0F) {
            huntT = 0.0F;
            vanish(g, false);
            audio.loop(2, "", 0.0F);
            say(Lore.huntEnd(), 0xFFB8E0A0);
            return;
        }
        // цель: ближайший, кто не спрятался; если все в укрытиях — к укрытию хозяина («нюхает»)
        float tx;
        float tz;
        Mate prey = null;
        boolean preyHost;
        float best = Float.MAX_VALUE;
        tx = g.x;
        tz = g.z;
        preyHost = false;
        if (!hidden) {
            best = dist(px, pz, g.x, g.z);
            tx = px;
            tz = pz;
            preyHost = true;
        }
        for (Mate m : mates) {
            if (m.hidden) {
                continue;
            }
            float d0 = dist(m.x, m.z, g.x, g.z);
            if (d0 < best) {
                best = d0;
                tx = m.x;
                tz = m.z;
                prey = m;
                preyHost = false;
            }
        }
        if (best == Float.MAX_VALUE) {
            // все спрятались: бродит по залу и кухне, иногда проходит мимо укрытия
            huntWander -= dt;
            if (huntWander <= 0.0F || huntWx < 0.0F) {
                huntWander = 3.5F + rnd.nextFloat() * 2.5F;
                if (rnd.nextFloat() < 0.3F) {
                    huntWander = 2.0F + rnd.nextFloat();
                    float[] h = HIDE[hideSpot];
                    huntWx = h[0] + (rnd.nextFloat() - 0.5F) * 1.6F;
                    huntWz = h[1] + (rnd.nextFloat() - 0.5F) * 1.6F;
                } else {
                    float[][] pts = {{8.6F, 6.2F}, {5.2F, 2.6F}, {12.0F, 3.0F}, {2.0F, 6.5F}, {12.5F, 9.0F}, {6.0F, 9.2F}};
                    float[] q = pts[rnd.nextInt(pts.length)];
                    huntWx = q[0];
                    huntWz = q[1];
                }
            }
            tx = huntWx;
            tz = huntWz;
        } else {
            huntWx = -1.0F;
        }
        float dist0 = dist(tx, tz, g.x, g.z);
        float speed = (1.35F + 0.1F * Math.max(0, night - 3)) * Math.min(1.6F, endlessRamp()) * dt;
        if (dist0 > 0.3F) {
            float k = Math.min(speed, dist0) / dist0;
            float before = g.phase;
            g.x += (tx - g.x) * k;
            g.z += (tz - g.z) * k;
            g.walk = 1.0F;
            g.phase += dt * 6.5F;
            g.yaw = (float) Math.atan2(tx - g.x, tz - g.z);
            if ((int) (g.phase / Math.PI) != (int) (before / Math.PI)) {
                audio3.play("heavy_step", 0.8F + rnd.nextFloat() * 0.1F, distVol(g.x, g.z, 1.0F) + 0.08F, g.x, g.z);
            }
        } else {
            g.walk = Math.max(0.0F, g.walk - dt * 6.0F);
        }
        heartbeat(g);
        if (best != Float.MAX_VALUE && best < 0.75F && wakeT <= 0.0F && g.t > 3.0F) {
            huntT = 0.0F;
            if (coop) {
                coopScare(g, preyHost ? null : prey);
            } else {
                scare(g);
            }
            return;
        }
        // хозяин в укрытии: Тень рядом — надо не дышать (Shift)
        if (hidden && !guest) {
            float near = dist(HIDE[hideSpot][0], HIDE[hideSpot][1], g.x, g.z);
            boolean hold = in.run;
            if (hold) {
                breath = Math.max(0.0F, breath - dt / 8.0F);
            } else {
                breath = Math.min(1.0F, breath + dt / 3.0F);
            }
            if (near < 1.3F && (!hold || breath <= 0.0F) && !gasped && g.t > 3.0F) {
                gasped = true;
                say(Lore.gasp(), 0xFFE87060);
                audio.sfx("breath", 1.3F, 0.9F);
                hidden = false;
                placeCam(true);
                huntT = 0.0F;
                if (coop) {
                    coopScare(g, null);
                } else {
                    scare(g);
                }
            }
        }
    }

    private void toggleHide(int spot) {
        if (hidden) {
            hidden = false;
            audio.sfx("slide", 1.1F, 0.5F);
            placeCam(true);
            return;
        }
        hidden = true;
        hideSpot = Math.max(0, Math.min(1, spot));
        camYaw = -(float) Math.PI * 0.5F;
        breath = 1.0F;
        gasped = false;
        busy = 0.4F;
        audio.sfx("slide", 0.9F, 0.6F);
        personalSay(Lore.hidden(), 0xFFD8D0E8);
        placeCam(true);
    }

    private void personalSay(String text, int color) {
        boolean was = personal;
        personal = true;
        say(text, color);
        personal = was;
    }

    // ------------------------------------------------------------------ двойник зайчонка и прочее
    private Guest fake() {
        for (Guest g : guests) {
            if (g.kind == K_FAKE && !g.vanishing && g.state == G_FAKE) {
                return g;
            }
        }
        return null;
    }

    private void shooFake() {
        Guest f = fake();
        if (f == null) {
            return;
        }
        busy = 0.4F;
        vanish(f, true);
        earned += 3;
        moneyPop = 3;
        moneyPopT = 1.6F;
        say(Lore.fakeCaught(), 0xFFB8E0A0);
    }

    private void updateExtras(float dt) {
        // запасные пробки
        if (!power) {
            blackoutT += dt;
            if (up("fuse") && blackoutT > 20.0F) {
                restorePower(false);
                say(Lore.t("Запасные пробки сработали: свет вернулся.", "The spare fuses kicked in: the lights are back."), 0xFFB8E0A0);
            }
        } else {
            blackoutT = 0.0F;
        }
        // особый гость у кассы говорит свою просьбу
        Guest r = atRegister();
        if (r != null && r.special != 0 && !r.spoke) {
            r.spoke = true;
            line(Lore.specialWho(r.special), Lore.specialAsk(r.special));
        }
        if (r != null && r.tell == Lore.TELL_ORDER && !r.spoke) {
            r.spoke = true;
            line(guestName(r), Lore.trapOrder(r.id));
            audio.sfx("whisper", 1.1F, 0.4F);
        }
        // двойник
        Guest f = fake();
        if (f == null) {
            if ((night >= 3 || coop || endless) && !finaleStarted && clock >= fakeNext) {
                fakeNext = clock + HOUR * (1.3F + rnd.nextFloat()) / endlessRamp();
                Guest g = new Guest();
                g.kind = K_FAKE;
                g.state = G_FAKE;
                g.look = coop && !mates.isEmpty() ? mates.get(rnd.nextInt(mates.size())).slot : 0;
                g.x = Diner.DOORWAY[0];
                g.z = Diner.DOORWAY[1] - 0.2F;
                g.speed = 1.6F;
                g.fade = 1.0F;
                g.mimicT = 20.0F;
                g.path.add(new float[]{12.5F, 9.2F});
                g.path.add(new float[]{5.0F, 9.2F});
                g.path.add(new float[]{5.0F, 1.9F});
                g.path.add(new float[]{2.9F, 1.9F});
                g.path.add(new float[]{1.25F, 5.0F});
                guests.add(g);
                if (night >= 4 || rnd.nextBoolean()) {
                    say(Lore.fakeArrives(), 0xFFE8C060);
                }
            }
            return;
        }
        walk(f, dt);
        f.mimicT -= dt;
        if (f.mimicT <= 0.0F) {
            for (int i = 0; i < 2; i++) {
                if (grill[i] >= 0.0F) {
                    grill[i] = -1.0F;
                    break;
                }
            }
            for (int t = 0; t < 4; t++) {
                if (tables[t] == T_FREE) {
                    tables[t] = T_DIRTY;
                    break;
                }
            }
            audio3.play("scratch", 1.0F, 0.8F, f.x, f.z);
            say(Lore.fakeStole(), 0xFFE87060);
            vanish(f, false);
        }
    }

    /** R у кассы: отказать гостю. Чужого это прогоняет, обычного — обижает. */
    private void refuseGuest() {
        Guest g = atRegister();
        if (g == null || night < 2) {
            return;
        }
        busy = 0.5F;
        if (g.special != 0) {
            refuseSpecial(g);
            return;
        }
        if (g.tell != 0) {
            mimicsCaught++;
            P.mimicsCaught++;
            line("???", Lore.caught(rnd.nextInt(4)));
            earned += 2;
            moneyPop = 2;
            moneyPopT = 1.6F;
            say(Lore.t("Чужой ушёл. +$2 за внимательность.", "The wrong one left. +$2 for being careful."), 0xFFB8E0A0);
            g.headYaw = (float) Math.PI;
            vanish(g, true);
            leave(g);
        } else {
            wrongRefusals++;
            audio.sfx("deny", 1.0F, 0.7F);
            lostN++;
            line(guestName(g), Lore.t("Что?! Ну и пожалуйста.", "What?! Fine then."));
            say(Lore.wrongRefuse(), 0xFFE87060);
            leave(g);
        }
    }

    /** Чужие за столиками: через время встают и устраивают тьму. */
    private void updateMimics(float dt) {
        for (Guest g : guests) {
            if (g.tell == 0 || g.mimicT < 0.0F || g.vanishing || g.table < 0) {
                continue;
            }
            if (g.state != G_WAIT && g.state != G_EAT) {
                continue;
            }
            if (g.state == G_EAT) {
                g.mimicT = Math.min(g.mimicT, 2.5F);   // получил еду — сразу перестаёт притворяться
            }
            g.mimicT -= dt;
            g.headYaw = (float) Math.sin(realTime * 9.0F) * 0.35F * Math.max(0.0F, 1.0F - g.mimicT / 4.0F);
            if (g.mimicT > 0.0F) {
                continue;
            }
            g.mimicT = -1.0F;
            mimicsServed++;
            P.runClean = false;
            if (tables[g.table] == T_TAKEN) {
                tables[g.table] = T_DIRTY;
            }
            float mx = g.x;
            float mz = g.z;
            vanish(g, true);
            leave(g);
            audio.sfx("scream", 0.8F, 0.6F);
            say(Lore.mimicReveal(), 0xFFE87060);
            shake = 0.8F;
            if (mimicsServed >= 3) {
                failNight(Lore.mimicFail());
                return;
            }
            boolean wasOn = power;
            blackout();
            if (wasOn && night < 4) {
                Guest sh = new Guest();
                sh.kind = K_SHADOW;
                sh.state = G_STALK;
                sh.x = mx;
                sh.z = mz;
                sh.fade = 1.0F;
                guests.add(sh);
                audio.sfx("breath", 0.9F, 0.7F);
            }
            return;
        }
    }

    // ------------------------------------------------------------------ ночной телефон
    private void updatePhone(float dt) {
        if (lateScare > 0.0F) {
            lateScare -= dt;
            if (lateScare <= 0.0F) {
                lateScare = -1.0F;
                audio.sfx("sting", 1.0F, 0.8F);
                shake = 0.7F;
                if (power) {
                    blackout();
                }
                if (night < 4) {
                    Guest sh = new Guest();
                    sh.kind = K_SHADOW;
                    sh.state = G_STALK;
                    sh.x = Diner.DOORWAY[0];
                    sh.z = Diner.DOORWAY[1] - 0.3F;
                    sh.fade = 1.0F;
                    guests.add(sh);
                }
            }
        }
        if (finaleStarted) {
            phoneRing = 0.0F;
            return;
        }
        if (phoneRing > 0.0F) {
            phoneRing -= dt;
            phoneBeep -= dt;
            if (phoneBeep <= 0.0F) {
                phoneBeep = 2.4F;
                audio.sfx("phone_ring", 1.0F, distVol(Diner.PHONE[0], Diner.PHONE[1], 0.9F) * 0.85F + 0.12F);
            }
            if (phoneRing <= 0.0F) {
                phoneRing = 0.0F;
                say(phoneBadNow ? Lore.ignoredBad() : Lore.missedCall(), phoneBadNow ? 0xFFB8E0A0 : 0xFFB8B0C8);
            }
            return;
        }
        phoneNext -= dt;
        if (phoneNext <= 0.0F && clock < NIGHT_LEN - HOUR * 0.4F) {
            phoneNext = 55.0F + rnd.nextFloat() * 45.0F;
            phoneRing = 13.0F;
            phoneBeep = 0.0F;
            phoneBadNow = night >= 3 && clock >= HOUR * 3.0F;
        }
    }

    private void usePhone() {
        if (phoneRing <= 0.0F) {
            openNote = BunnyEngine.RULES_NOTE;
            audio.sfx("page", 1.0F, 0.7F);
            return;
        }
        phoneRing = 0.0F;
        busy = 0.6F;
        audio.sfx("phone_pick", 1.0F, 0.8F);
        if (phoneBadNow) {
            P.runClean = false;
            line("???", Lore.badCall(rnd.nextInt(4)));
            audio.sfx("breath", 0.8F, 0.8F);
            lateScare = 2.2F;
        } else {
            line(Lore.phoneWho(), Lore.call(night, phoneCalls));
        }
        phoneCalls++;
    }

    private void takeOrder() {
        Guest g = atRegister();
        if (g == null) {
            return;
        }
        if (g.special != 0 && g.special != Lore.SP_OLD) {
            acceptSpecial(g);
            return;
        }
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            if (tables[i] == T_FREE && !strangerAt(i)) {
                free.add(i);
            }
        }
        if (free.isEmpty()) {
            say(Tr.t("Нет свободных чистых столиков! Убери грязный."), 0xFFE8C060);
            audio.sfx("deny", 1.0F, 0.6F);
            return;
        }
        int t = free.get(rnd.nextInt(free.size()));
        tables[t] = T_TAKEN;
        g.table = t;
        g.side = rnd.nextBoolean() ? -1 : 1;
        g.state = G_TO_SEAT;
        g.path.clear();
        g.pi = 0;
        float sx = Diner.TABLES[t][0] + g.side * 0.85F;
        g.path.add(new float[]{5.3F, Diner.AISLE_Z});
        g.path.add(new float[]{sx, Diner.AISLE_Z});
        g.path.add(new float[]{sx, Diner.TABLES[t][1]});
        busy = 0.5F;
        audio.sfx("register", 1.0F, 0.7F);
        if (g.special == Lore.SP_OLD) {
            line(Lore.specialWho(g.special), Lore.specialGood(g.special));
            earned += 10;
            moneyPop = 10;
            moneyPopT = 1.6F;
            g.special = 0;
            return;
        }
        if (g.tell != 0) {
            g.mimicT = 10.0F + rnd.nextFloat() * 8.0F;
        }
        line(guestName(g), Story.orderLine(g.order[0], g.order[1], rnd.nextInt(3)) + " " + Tr.t("(столик ") + (t + 1) + ")");
    }

    private boolean strangerAt(int t) {
        for (Guest g : guests) {
            if (g.state == G_STRANGER && Math.abs(g.z - Diner.TABLES[t][1]) < 0.2F && Math.abs(g.x - Diner.TABLES[t][0]) < 1.0F) {
                return true;
            }
        }
        return false;
    }

    private void useTable(int t) {
        Guest g = atTable(t);
        if (g == null) {
            return;
        }
        boolean any = false;
        for (int i = 0; i < 2; i++) {
            if (!g.got[i] && g.order[i] != 0 && holding(g.order[i])) {
                take(g.order[i]);
                g.got[i] = true;
                any = true;
            }
        }
        if (!any) {
            say(Tr.t("Не то! Нужно: ") + needText(g), 0xFFE8C060);
            audio.sfx("deny", 1.0F, 0.6F);
            return;
        }
        busy = 0.35F;
        audio.sfx("serve", 1.0F, 0.8F);
        if (g.got[0] && g.got[1]) {
            int price = 0;
            for (int i = 0; i < 2; i++) {
                price += switch (g.order[i]) {
                    case Models.I_BURGER -> PRICE_BURGER;
                    case Models.I_SODA -> PRICE_SODA;
                    case Models.I_COFFEE -> PRICE_COFFEE;
                    default -> 0;
                };
            }
            float left = clamp(1.0F - g.wait / g.waitMax, 0.0F, 1.0F);
            int tip = Math.round(price * 0.5F * left);
            served++;
            if (g.kind == K_SHADOW) {
                g.state = G_FINALE_DONE;
                g.t = 0.0F;
                line(Tr.t("Тень"), Tr.t("Спасибо. Моя смена окончена."));
                finaleServed = true;
                finaleT = 0.0F;
                audio.sfx("music_box", 1.0F, 0.9F);
                tables[t] = T_FREE;
                return;
            }
            earned += price + tip;
            tips += tip;
            moneyPop = price + tip;
            moneyPopT = 1.6F;
            audio.sfx("cash", 1.0F, 0.75F);
            line(guestName(g), Story.thanks(rnd.nextInt(3)));
            g.state = G_EAT;
            g.t = 0.0F;
        }
    }

    private void holdClean(float dt, boolean held) {
        holdProgress = -1.0F;
        int t = target - A_TABLE;
        boolean can = held && target >= A_TABLE && t < 4 && tables[t] == T_DIRTY && atTable(t) == null;
        if (!can) {
            cleanT = 0.0F;
            cleanTable = -1;
            return;
        }
        if (cleanTable != t) {
            cleanTable = t;
            cleanT = 0.0F;
        }
        float before = cleanT;
        cleanT += dt;
        if ((int) (before / 0.45F) != (int) (cleanT / 0.45F)) {
            audio.sfx("scrub", 0.9F + rnd.nextFloat() * 0.2F, 0.6F);
        }
        holdProgress = clamp(cleanT / 1.6F, 0.0F, 1.0F);
        if (cleanT >= 1.6F) {
            tables[t] = T_FREE;
            cleanT = 0.0F;
            cleanTable = -1;
            cleanedN++;
            earned += 1;
            moneyPop = 1;
            moneyPopT = 1.2F;
            audio.sfx("clean_done", 1.0F, 0.7F);
        }
    }

    /** Подсказка «что делать дальше» для первой ночи (или пока включены подсказки). */
    String nextStep() {
        if (!P.hints || phase != P_PLAY) {
            return null;
        }
        if (!power) {
            return Tr.t("Иди в подсобку (дверь справа у окон) и включи щиток.");
        }
        if (night > 1) {
            return null;
        }
        if (holding(Models.I_BURNT)) {
            return Tr.t("Выброси сгоревшую котлету в мусорку у холодильника.");
        }
        Guest reg = atRegister();
        boolean needBurger = false;
        boolean needSoda = false;
        Guest waiting = null;
        for (Guest g : guests) {
            if (g.state == G_WAIT || g.state == G_TO_SEAT) {
                waiting = waiting == null ? g : waiting;
                for (int i = 0; i < 2; i++) {
                    if (!g.got[i] && g.order[i] == Models.I_BURGER) {
                        needBurger = true;
                    }
                    if (!g.got[i] && g.order[i] == Models.I_SODA) {
                        needSoda = true;
                    }
                }
            }
        }
        if (waiting != null && waiting.state == G_WAIT && matchCount(waiting) > 0) {
            return Tr.t("Отнеси заказ на столик ") + (waiting.table + 1) + ".";
        }
        if (needBurger && !holding(Models.I_BURGER)) {
            if (cookedSlot() >= 0) {
                return holding(Models.I_BUN) ? Tr.t("Подойди с булочкой к грилю — получится бургер.") : Tr.t("Котлета готова! Возьми булочку на заднем столе.");
            }
            if (grill[0] >= 0.0F || grill[1] >= 0.0F) {
                return holding(Models.I_BUN) ? Tr.t("Котлета жарится. Подожди у гриля.") : Tr.t("Пока жарится — возьми булочку на заднем столе.");
            }
            return holding(Models.I_RAW) ? Tr.t("Положи котлету на гриль.") : Tr.t("Возьми котлету в холодильнике (в углу кухни).");
        }
        if (needSoda && !holding(Models.I_SODA)) {
            return Tr.t("Налей газировку в красном автомате на кухне.");
        }
        if (reg != null) {
            return Tr.t("Гость ждёт у кассы — подойди и прими заказ.");
        }
        for (int i = 0; i < 4; i++) {
            if (tables[i] == T_DIRTY) {
                return Tr.t("Убери грязный столик ") + (i + 1) + Tr.t(": подойди и держи E.");
            }
        }
        if (noteHere()) {
            return Tr.t("На стойке у кассы лежит записка.");
        }
        return null;
    }

    // ------------------------------------------------------------------ строки интерфейса
    /** Сейчас выполняется действие напарника. */
    private boolean asOther;
    /** Сообщение адресовано только этому игроку. */
    private boolean personal;
    private boolean msgPrivate;

    void say(String s, int color) {
        msgPrivate = personal;
        msg = s;
        msgColor = color;
        msgT = 4.0F;
    }

    void line(String who, String s) {
        subWho = who;
        sub = s;
        subT = 4.5F;
    }

    int moneyShown() {
        return P.money + earned;
    }

    int moneyPop() {
        return moneyPop;
    }

    /** Строки заказов для экрана: «Стол 2: Бургер, Кофе» и цвет по терпению. */
    List<Object[]> orderLines() {
        List<Object[]> out = new ArrayList<>();
        Guest reg = atRegister();
        if (reg != null) {
            out.add(new Object[]{Tr.t("Касса: гость ждёт"), patColor(reg)});
        }
        for (int t = 0; t < 4; t++) {
            for (Guest g : guests) {
                if (g.table == t && (g.state == G_WAIT || g.state == G_TO_SEAT || g.state == G_FINALE_WAIT) && !g.vanishing) {
                    out.add(new Object[]{Tr.t("Стол ") + (t + 1) + ": " + needText(g), g.kind == K_SHADOW ? 0xFFD8A0E8 : patColor(g)});
                }
            }
        }
        return out;
    }

    private int patColor(Guest g) {
        float k = clamp(g.wait / Math.max(1.0F, g.waitMax), 0.0F, 1.0F);
        return k < 0.5F ? 0xFFB8E0A0 : (k < 0.8F ? 0xFFE8D070 : 0xFFE87060);
    }

    String handsText() {
        if (h0 == 0 && h1 == 0) {
            return null;
        }
        return h1 == 0 ? Story.item(h0) : Story.item(h0) + ", " + Story.item(h1);
    }

    // ------------------------------------------------------------------ отрисовка
    private final float[] pj = new float[3];
    private Raster lastRaster;

    /** Видна ли точка в прошлом кадре (для «двигается, только когда не смотришь»). */
    private boolean lastFrameSees(float x, float y, float z) {
        return lastRaster != null && lastRaster.inView(x, y, z, -4.0F) && dist(camX, camZ, x, z) < 16.0F;
    }

    void render(Raster r, int w, int h) {
        lastRaster = r;
        r.fogStart = power ? 6.0F : 2.5F;
        r.fogEnd = power ? 17.0F : 9.0F;
        r.fogC = power ? 0x0C0A12 : 0x040306;
        r.begin(w, h, camX, camY, camZ, camYaw, phase == P_PLAY ? viewPitch : camPitch, 62.0F);
        d.mesh.relight(d.lights, amb);
        d.mesh.draw(r);
        dyn.clear();
        buildDynamic();
        dyn.lightNow(d.lights, amb);
        dyn.draw(r);
        overlays(r);
        float red = phase == P_SCARE ? Math.max(0.0F, 0.5F - scareT * 0.2F) : Math.max(0.0F, dazeT * 0.22F);
        if (huntT > 0.0F && phase == P_PLAY) {
            red = Math.max(red, 0.2F + 0.07F * (float) Math.sin(realTime * 5.0F));
        }
        float noise = phase == P_SCARE ? 0.14F : (!power ? 0.05F : 0.02F);
        r.post(red, noise, fadeBlack, (int) (realTime * 60.0F));
    }

    private final Models.Pose fakePose = new Models.Pose();

    private void buildDynamic() {
        Mesh m = dyn;
        m.flags(Raster.CULL);
        // зайчонок
        if (phase != P_SCARE && !hidden) {
            m.curZone = Diner.zoneAt(px, pz);
            Models.blob(m, px, pz, 0.24F, 0.012F);
            // камера вплотную (тесный угол): зайчонок становится полупрозрачным «ситом», чтобы не закрывать обзор
            int ba = camDistNow < 1.1F ? Math.max(5, Math.round(5.0F + 11.0F * (camDistNow - 0.4F) / 0.7F)) : 16;
            Models.coat = coop ? mySlot : 0;
            Models.bunny(m, px, 0.0F, pz, pyaw, pose, h0, h1, false, Math.min(16, ba));
        }
        for (Mate o : mates) {
            if (o.hidden) {
                continue;
            }
            m.curZone = Diner.zoneAt(o.x, o.z);
            Models.blob(m, o.x, o.z, 0.24F, 0.012F);
            Models.coat = o.slot;
            Models.bunny(m, o.x, 0.0F, o.z, o.yaw, o.pose, o.h0, o.h1, false, 16);
        }
        Models.coat = 0;
        // гости и Тень
        for (Guest g : guests) {
            int a = Math.max(0, Math.min(16, Math.round(g.fade * 16.0F)));
            if (a <= 0) {
                continue;
            }
            m.curZone = Diner.zoneAt(g.x, g.z);
            if (!g.seated && g.state != G_WINDOW && g.kind != K_FAKE) {
                Models.blob(m, g.x, g.z, g.kind == K_SHADOW ? 0.3F : 0.26F, 0.011F);
            }
            if (g.kind == K_FAKE) {
                // двойник: точь-в-точь зайчонок, только без тени и с дёргающейся головой
                fakePose.phase = g.phase;
                fakePose.walk = g.walk;
                fakePose.breathe = realTime * 2.2F;
                fakePose.ear = (float) Math.sin(realTime * 23.0F) * 0.5F;
                Models.coat = g.look % 3;
                Models.bunny(m, g.x, 0.0F, g.z, g.yaw + (float) Math.sin(realTime * 17.0F) * 0.08F, fakePose, 0, 0, false, a);
                Models.coat = 0;
                continue;
            }
            if (g.kind == K_SHADOW) {
                Models.Pose sp = shadowPose;
                sp.phase = g.phase;
                sp.walk = g.walk;
                sp.headYaw = g.state == G_FINALE_WAIT ? g.headYaw : 0.0F;
                sp.tilt = g.state == G_DOORWAY || g.state == G_WINDOW ? 0.25F : 0.12F;
                sp.seated = g.seated;
                float y = g.seated ? 0.13F : 0.0F;
                Models.bunny(m, g.x, y, g.z, g.yaw, sp, 0, 0, true, a);
            } else {
                Models.guest(m, g.kind, g.look, g.x, 0.0F, g.z, g.yaw, g.phase, g.walk, g.seated, g.tell == Lore.TELL_BACK ? g.headYaw + (float) Math.PI : g.headYaw, a, g.tell);
            }
        }
        m.curZone = Diner.Z_HALL;
        // гриль: котлеты
        for (int i = 0; i < 2; i++) {
            if (grill[i] >= 0.0F) {
                float dn = grill[i] / COOK;
                if (grill[i] > COOK) {
                    dn = 1.0F + (grill[i] - COOK) / BURN;
                }
                m.push();
                Models.item(m, Models.I_RAW, 0.4F, 1.01F, 5.2F + i * 0.8F, Math.min(2.0F, dn), 16);
                m.pop();
            }
        }
        // столики: посуда, соусы
        for (int t = 0; t < 4; t++) {
            float[] tb = Diner.TABLES[t];
            Models.condiments(m, tb[0], 0.78F, tb[1] - 0.42F + condZ[t]);
            if (tables[t] == T_DIRTY) {
                Models.dishes(m, tb[0], 0.78F, tb[1] + 0.05F, tableSeed[t]);
            }
            for (Guest g : guests) {
                if (g.table == t && (g.state == G_EAT || g.state == G_FINALE_DONE)) {
                    float sx = g.side < 0 ? -0.22F : 0.22F;
                    Models.item(m, g.order[0], tb[0] + sx, 0.78F, tb[1] + 0.12F, 0.0F, 16);
                    if (g.order[1] != 0) {
                        Models.item(m, g.order[1], tb[0] + sx, 0.78F, tb[1] - 0.15F, 0.0F, 16);
                    }
                }
            }
        }
        // записка
        if (noteHere()) {
            float gl = 0.5F + 0.5F * (float) Math.sin(realTime * 4.0F);
            m.curZone = Diner.zoneAt(noteX, noteZ);
            Models.note(m, noteX, noteY, noteZ, 0.4F, gl);
            m.curZone = Diner.Z_HALL;
        }
        // голова костюма
        m.curZone = Diner.Z_BACK;
        Models.costumeHead(m, 11.25F, 1.155F, 11.7F, costumeYaw);
        // рубильник щитка
        m.tex(Textures.WHITE).tint(power ? 0xFF40A040 : 0xFFC02020);
        float ly = power ? 1.42F : 1.22F;
        m.box(13.2F, ly, Diner.BZ1 - 0.14F, 13.26F, ly + 0.12F, Diner.BZ1 - 0.085F);
        m.curZone = Diner.Z_HALL;
        // стеклянные створки входа
        int keepF = m.curFlags;
        m.tex(Textures.METAL).tint(0xFF3A3640);
        float slide = doorOpen * 0.68F;
        float za = Diner.ENT_Z0 - slide;
        float zb = Diner.ENT_Z0 + 0.7F + slide;
        m.box(Diner.HALL_W - 0.05F, 0.0F, za, Diner.HALL_W - 0.01F, Diner.ENT_H - 0.08F, za + 0.06F);
        m.box(Diner.HALL_W - 0.05F, 0.0F, za + 0.64F, Diner.HALL_W - 0.01F, Diner.ENT_H - 0.08F, za + 0.7F);
        m.box(Diner.HALL_W - 0.05F, 0.0F, zb, Diner.HALL_W - 0.01F, Diner.ENT_H - 0.08F, zb + 0.06F);
        m.box(Diner.HALL_W - 0.05F, 0.0F, zb + 0.64F, Diner.HALL_W - 0.01F, Diner.ENT_H - 0.08F, zb + 0.7F);
        m.tex(Textures.WHITE).tint(0xFF2A3A5A).flags(0);
        m.curAlpha = 4;
        m.box(Diner.HALL_W - 0.035F, 0.05F, za + 0.06F, Diner.HALL_W - 0.025F, Diner.ENT_H - 0.12F, za + 0.64F, Mesh.F_EAST | Mesh.F_WEST);
        m.box(Diner.HALL_W - 0.035F, 0.05F, zb + 0.06F, Diner.HALL_W - 0.025F, Diner.ENT_H - 0.12F, zb + 0.64F, Mesh.F_EAST | Mesh.F_WEST);
        m.curAlpha = 16;
        m.flags(keepF);
        // стрелки часов на стене
        float min = clockMinutes();
        if (!power) {
            min = -realTime * 240.0F;
        }
        hand(m, 1.8F, 2.4F, min / 60.0F / 12.0F * (float) Math.PI * 2.0F + (float) Math.PI * 2.0F * (0.0F), 0.16F, 0.022F);
        hand(m, 1.8F, 2.4F, min / 60.0F * (float) Math.PI * 2.0F, 0.23F, 0.014F);
    }

    private final Models.Pose shadowPose = new Models.Pose();

    private void hand(Mesh m, float cx, float cy, float ang, float len, float wdt) {
        m.push();
        m.translate(cx, cy, Diner.HALL_D - 0.03F);
        m.rotZ(ang);
        m.tex(Textures.WHITE).tint(0xFF141414);
        m.box(-wdt, -0.02F, -0.005F, wdt, len, 0.0F, Mesh.F_SOUTH);
        m.pop();
    }

    /** Пиксельные значки поверх кадра: «!» над гостем у кассы, заказ и терпение над столиками, отметка цели. */
    private void overlays(Raster r) {
        if (phase != P_PLAY) {
            return;
        }
        for (Guest g : guests) {
            if (g.vanishing) {
                continue;
            }
            boolean reg = g.state == G_QUEUE && dist(g.x, g.z, Diner.REG_CUSTOMER[0], Diner.REG_CUSTOMER[1]) < 0.15F;
            boolean wait = g.state == G_WAIT || g.state == G_FINALE_WAIT;
            if (!reg && !wait) {
                continue;
            }
            float top = g.kind == K_SHADOW ? 2.25F : (g.seated ? 1.55F : 2.05F);
            if (!r.project(g.x, top, g.z, pj)) {
                continue;
            }
            int sx = Math.round(pj[0]);
            int sy = Math.round(pj[1]);
            int col = g.kind == K_SHADOW ? 0xFFD8A0E8 : patColor(g);
            if (reg) {
                r.rect(sx - 3, sy - 10, 7, 11, 0xFF000000);
                r.text("!", sx - 2, sy - 9, 1, col);
            } else {
                int n = 0;
                for (int i = 0; i < 2; i++) {
                    if (!g.got[i] && g.order[i] != 0) {
                        n++;
                    }
                }
                int bw = n * 9 + 3;
                int bx = sx - bw / 2;
                r.rect(bx - 1, sy - 12, bw + 2, 14, 0xFF000000);
                r.rect(bx, sy - 11, bw, 12, 0xFF1E1A24);
                int ix = bx + 2;
                for (int i = 0; i < 2; i++) {
                    if (!g.got[i] && g.order[i] != 0) {
                        icon(r, g.order[i], ix, sy - 10);
                        ix += 9;
                    }
                }
                if (g.kind != K_SHADOW) {
                    float k = 1.0F - clamp(g.wait / g.waitMax, 0.0F, 1.0F);
                    r.rect(bx, sy + 2, bw, 2, 0xFF000000);
                    r.rect(bx, sy + 2, Math.max(1, Math.round(bw * k)), 2, col);
                }
            }
        }
        // отметка цели: маленький треугольник над тем, с чем можно взаимодействовать
        if (target != A_NONE) {
            float[] p = spot(target);
            float y = switch (target) {
                case A_FRIDGE -> 2.2F;
                case A_FUSE -> 1.9F;
                case A_SODA -> 2.0F;
                case A_NOTE -> noteY + 0.45F;
                default -> target >= A_TABLE ? 1.05F : 1.45F;
            };
            if (p != null && r.project(p[0], y, p[1], pj)) {
                int sx = Math.round(pj[0]);
                int sy = Math.round(pj[1]) + (int) (Math.sin(realTime * 6.0F) * 1.5F);
                for (int i = 0; i < 4; i++) {
                    r.rect(sx - 3 + i, sy + i, 7 - i * 2, 1, 0xFFF0E8C8);
                }
            }
        }
    }

    /** Значок блюда 7x9 пикселей. */
    private static void icon(Raster r, int id, int x, int y) {
        switch (id) {
            case Models.I_BURGER -> {
                r.rect(x + 1, y + 1, 5, 2, 0xFFD89A48);
                r.rect(x, y + 3, 7, 1, 0xFF58A038);
                r.rect(x, y + 4, 7, 2, 0xFF6A3420);
                r.rect(x + 1, y + 6, 5, 2, 0xFFC8883C);
            }
            case Models.I_SODA -> {
                r.rect(x + 4, y, 1, 2, 0xFFF0F0F0);
                r.rect(x + 1, y + 2, 5, 1, 0xFFF0F0F0);
                r.rect(x + 2, y + 3, 3, 5, 0xFFC02828);
            }
            default -> {
                r.rect(x + 1, y + 3, 4, 5, 0xFFE8E4DC);
                r.rect(x + 5, y + 4, 1, 2, 0xFFE8E4DC);
                r.rect(x + 2, y + 3, 2, 1, 0xFF5A3A26);
                r.rect(x + 2, y, 1, 2, 0xFF8A8A8A);
            }
        }
    }

    // ------------------------------------------------------------------ помощники
    private float distVol(float x, float z, float vol) {
        float dd = dist(px, pz, x, z);
        return vol * clamp(1.0F - dd / 14.0F, 0.0F, 1.0F);
    }

    static float dist(float ax, float az, float bx, float bz) {
        float dx = ax - bx;
        float dz = az - bz;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    static float clamp(float v, float a, float b) {
        return v < a ? a : (v > b ? b : v);
    }

    static float turn(float from, float to, float maxStep) {
        float d = to - from;
        while (d > Math.PI) {
            d -= (float) (Math.PI * 2.0);
        }
        while (d < -Math.PI) {
            d += (float) (Math.PI * 2.0);
        }
        if (Math.abs(d) <= maxStep) {
            return to;
        }
        return from + Math.signum(d) * maxStep;
    }
}
