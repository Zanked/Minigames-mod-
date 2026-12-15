package com.example.miniconsole.diner;

import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;
import com.example.miniconsole.diner.net.Wire;

import java.io.DataInputStream;
import java.io.IOException;

/**
 * Совместная смена BUNNY'S DINER до трёх человек. Мир (гости, гриль, свет, Тень) считает компьютер хозяина комнаты и
 * рассылает снимки; напарники сами ходят и смотрят по сторонам, а их нажатия E выполняет хозяин. Не знает про Minecraft.
 */
public final class BunnyParty {
    /** Ничего не случилось. */
    public static final int NONE = 0;
    /** Хозяин начал смену: показать карточку ночи и играть. */
    public static final int STARTED = 1;
    /** Хозяин вернул всех в комнату. */
    public static final int ROOM = 2;
    /** Комната пропала (хозяин ушёл или связь потеряна). */
    public static final int LOST = 3;

    private static final int M_STATE = 1;
    private static final int M_USE = 2;
    private static final int M_WORLD = 3;

    public final PartyClient net;
    private final BunnyEngine eng;
    private boolean online;
    private int seenMatch;
    private float sendT;

    public BunnyParty(BunnyEngine eng, PartyClient net) {
        this.eng = eng;
        this.net = net;
    }

    /** Идёт совместная смена. */
    public boolean online() {
        return online;
    }

    /** Почему комната пропала или не впустила (пусто — нечего сказать). */
    public static String reason(int r) {
        return switch (r) {
            case PartyMsg.R_HOST_LEFT -> Tr.t("Хозяин закрыл комнату");
            case PartyMsg.R_FULL -> Tr.t("В комнате нет мест");
            case PartyMsg.R_STARTED -> Tr.t("Матч уже идёт");
            case PartyMsg.R_GONE -> Tr.t("Комната уже закрыта");
            case PartyMsg.R_TIMEOUT -> Tr.t("Связь с комнатой потеряна");
            case PartyMsg.R_BUSY -> Tr.t("Слишком много комнат, попробуй позже");
            default -> "";
        };
    }

    /** Выйти из комнаты и смены. */
    public void leave() {
        net.leave();
        if (online) {
            online = false;
            eng.title();
        }
    }

    /** Каждый кадр, до шага игры. browsing — открыт список комнат. */
    public int tick(float dt, boolean browsing) {
        net.tick(dt, browsing);
        if (net.inRoom() && net.started && net.matchNo != seenMatch) {
            seenMatch = net.matchNo;
            start();
            return STARTED;
        }
        if (!online) {
            return NONE;
        }
        if (!net.inRoom()) {
            online = false;
            eng.title();
            return LOST;
        }
        if (!net.started) {
            online = false;
            eng.title();
            return ROOM;
        }
        BunnyGame g = eng.game();
        for (PartyClient.Data d = net.poll(); d != null; d = net.poll()) {
            read(g, d);
        }
        if (!g.guest) {
            g.mates.removeIf(m -> !net.present(m.slot));
        }
        return NONE;
    }

    private void start() {
        online = true;
        sendT = 0.0F;
        BunnyGame g = eng.game();
        int night = 1 + Math.max(0, Math.min(4, net.settings.length > 0 ? net.settings[0] : 0));
        g.title();
        g.coop = true;
        g.guest = !net.host();
        g.mySlot = net.slot;
        for (int i = 0; i < 3; i++) {
            if (i != net.slot && net.present(i)) {
                BunnyGame.Mate m = new BunnyGame.Mate();
                m.slot = i;
                m.name = net.name(i);
                m.x = m.tx = 5.0F + (i - 1) * 0.6F;
                g.mates.add(m);
            }
        }
        if (g.guest) {
            g.joinNight(night);
        } else {
            g.startNight(night);
        }
        g.px = 5.0F + (net.slot - 1) * 0.6F;
    }

    /** Каждый кадр, после шага игры. use — E нажата в этом кадре, useHeld — держится. */
    public void send(float dt, boolean use, boolean useHeld) {
        send(dt, use, useHeld, false);
    }

    public void send(float dt, boolean use, boolean useHeld, boolean refuse) {
        if (!online) {
            return;
        }
        BunnyGame g = eng.game();
        if (g.guest && refuse && g.target == BunnyGame.A_REGISTER) {
            net.data(0, Wire.pack(o -> {
                o.writeByte(M_USE);
                o.writeByte(BunnyGame.A_REFUSE);
                o.writeFloat(g.px);
                o.writeFloat(g.pz);
                o.writeFloat(g.pyaw);
            }));
        }
        if (g.guest && use && g.target != BunnyGame.A_NONE) {
            net.data(0, Wire.pack(o -> {
                o.writeByte(M_USE);
                o.writeByte(g.target);
                o.writeFloat(g.px);
                o.writeFloat(g.pz);
                o.writeFloat(g.pyaw);
            }));
        }
        sendT -= dt;
        if (sendT > 0.0F) {
            return;
        }
        sendT = g.guest ? 0.07F : 0.08F;
        if (g.guest) {
            net.data(0, Wire.pack(o -> {
                o.writeByte(M_STATE);
                o.writeFloat(g.px);
                o.writeFloat(g.pz);
                o.writeFloat(g.pyaw);
                o.writeFloat(g.camYaw);
                o.writeBoolean(useHeld);
                o.writeByte(g.target);
            }));
        } else {
            net.data(PartyMsg.ALL, Wire.pack(o -> {
                o.writeByte(M_WORLD);
                g.writeSnapshot(o);
            }));
        }
    }

    private void read(BunnyGame g, PartyClient.Data d) {
        try {
            DataInputStream in = Wire.read(d.data());
            int type = in.readUnsignedByte();
            if (g.guest) {
                if (type == M_WORLD && d.from() == 0) {
                    g.readSnapshot(in);
                }
                return;
            }
            for (BunnyGame.Mate m : g.mates) {
                if (m.slot != d.from()) {
                    continue;
                }
                if (type == M_STATE) {
                    float x = in.readFloat();
                    float z = in.readFloat();
                    float yaw = in.readFloat();
                    float cam = in.readFloat();
                    boolean held = in.readBoolean();
                    int target = in.readByte();
                    if (Float.isFinite(yaw + cam) && Diner.free(x, z, BunnyGame.RADIUS * 0.5F)) {
                        m.tx = x;
                        m.tz = z;
                        m.tyaw = yaw;
                        m.camYaw = cam;
                        m.useHeld = held;
                        m.target = target >= -1 && target < 14 ? target : BunnyGame.A_NONE;
                    }
                } else if (type == M_USE) {
                    int a = in.readByte();
                    float x = in.readFloat();
                    float z = in.readFloat();
                    float yaw = in.readFloat();
                    if (Float.isFinite(x + z + yaw)) {
                        g.mateUse(m, a, x, z, yaw);
                    }
                }
            }
        } catch (IOException ignored) {
            // битый пакет пропускаем
        }
    }
}
