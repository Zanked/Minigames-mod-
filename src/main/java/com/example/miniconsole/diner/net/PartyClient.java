package com.example.miniconsole.diner.net;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Клиентская сторона мультиплеера одной игры: список комнат, моя комната и входящие игровые сообщения.
 * Каждый кадр игра зовёт {@link #tick}; всё происходит на потоке клиента.
 */
public final class PartyClient {
    public interface Transport {
        void send(PartyMsg msg);
    }

    /** Комната в списке. */
    public record Listing(int id, String host, int count, int max, boolean started, byte[] settings) {
    }

    /** Игровое сообщение от участника с местом from. */
    public record Data(int from, byte[] data) {
    }

    public final int game;
    private final Transport transport;
    public final List<Listing> rooms = new ArrayList<>();
    /** Номер комнаты или 0 — я не в комнате. */
    public int room;
    public int slot;
    public boolean started;
    public int seed;
    /** Растёт при каждом новом старте матча — по нему игра понимает, что пора начинать. */
    public int matchNo;
    public byte[] settings = PartyMsg.EMPTY;
    public String[] names = new String[0];
    /** Причина последнего отказа или закрытия (R_*), -1 — нет. */
    public int notice = -1;
    /** Строка таблицы рекордов сервера. */
    public record Rec(String name, int value) {
    }

    /** Присланные таблицы рекордов: таблица → лучшие (null — ещё не пришла). */
    public final java.util.Map<Integer, List<Rec>> records = new java.util.HashMap<>();
    /** Моё место в таблице (0 — нет) и мой лучший результат там. */
    public final java.util.Map<Integer, int[]> myPlace = new java.util.HashMap<>();
    private final ArrayDeque<Data> inbox = new ArrayDeque<>();
    private float pingT;
    private float silentT;

    public PartyClient(int game, Transport transport) {
        this.game = game;
        this.transport = transport;
    }

    public boolean inRoom() {
        return room != 0;
    }

    public boolean host() {
        return room != 0 && slot == 0;
    }

    public boolean present(int s) {
        return s >= 0 && s < names.length && !names[s].isEmpty();
    }

    public String name(int s) {
        return present(s) ? names[s] : "?";
    }

    public int count() {
        int n = 0;
        for (int i = 0; i < names.length; i++) {
            if (present(i)) {
                n++;
            }
        }
        return n;
    }

    /** Поддерживает связь: пинг раз в 2 секунды в комнате (или обновление списка в лобби). */
    public void tick(float dt, boolean browsing) {
        pingT -= dt;
        if ((inRoom() || browsing) && pingT <= 0.0F) {
            pingT = inRoom() ? 3.0F : 1.5F;
            send(PartyMsg.C_LIST, 0, PartyMsg.EMPTY);
        }
        if (inRoom()) {
            silentT += dt;
            if (silentT > 20.0F) {
                reset();
                notice = PartyMsg.R_TIMEOUT;
            }
        }
    }

    public void create(byte[] s) {
        notice = -1;
        send(PartyMsg.C_CREATE, 0, s);
    }

    public void join(int id) {
        notice = -1;
        send(PartyMsg.C_JOIN, id, PartyMsg.EMPTY);
    }

    public void leave() {
        if (inRoom()) {
            send(PartyMsg.C_LEAVE, 0, PartyMsg.EMPTY);
            reset();
        }
    }

    public void start() {
        send(PartyMsg.C_START, 0, PartyMsg.EMPTY);
    }

    public void setSettings(byte[] s) {
        send(PartyMsg.C_SETTINGS, 0, s);
    }

    public void reopen() {
        send(PartyMsg.C_REOPEN, 0, PartyMsg.EMPTY);
    }

    public void data(int to, byte[] d) {
        if (inRoom() && d.length <= PartyMsg.MAX_DATA) {
            send(PartyMsg.C_DATA, to, d);
        }
    }

    /** Отправить результат в таблицу рекордов сервера (сервер оставит лучший). */
    public void submitRecord(int board, int value) {
        if (value > 0) {
            send(PartyMsg.C_RECORD, board, new byte[]{(byte) (value >>> 24), (byte) (value >>> 16), (byte) (value >>> 8), (byte) value});
        }
    }

    /** Запросить таблицу рекордов. */
    public void askRecords(int board) {
        send(PartyMsg.C_RECORDS, board, PartyMsg.EMPTY);
    }

    public Data poll() {
        return inbox.poll();
    }

    private void send(int op, int arg, byte[] d) {
        transport.send(new PartyMsg(op, game, arg, d));
    }

    private void reset() {
        room = 0;
        slot = 0;
        started = false;
        names = new String[0];
        inbox.clear();
    }

    public void receive(PartyMsg m) {
        if (m.game() != game) {
            return;
        }
        silentT = 0.0F;
        try {
            switch (m.op()) {
                case PartyMsg.S_ROOMS -> {
                    DataInputStream in = Wire.read(m.data());
                    rooms.clear();
                    int n = in.readUnsignedByte();
                    for (int i = 0; i < n; i++) {
                        int id = in.readInt();
                        String host = in.readUTF();
                        int cnt = in.readUnsignedByte();
                        int max = in.readUnsignedByte();
                        boolean st = in.readBoolean();
                        byte[] s = new byte[in.readUnsignedByte()];
                        in.readFully(s);
                        rooms.add(new Listing(id, host, cnt, max, st, s));
                    }
                }
                case PartyMsg.S_ROOM -> {
                    DataInputStream in = Wire.read(m.data());
                    int id = in.readInt();
                    int s = in.readUnsignedByte();
                    boolean st = in.readBoolean();
                    int sd = in.readInt();
                    byte[] set = new byte[in.readUnsignedByte()];
                    in.readFully(set);
                    String[] nm = new String[in.readUnsignedByte()];
                    for (int i = 0; i < nm.length; i++) {
                        nm[i] = in.readUTF();
                    }
                    if (st && (!started || room != id)) {
                        matchNo++;
                        inbox.clear();
                    }
                    room = id;
                    slot = s;
                    started = st;
                    seed = sd;
                    settings = set;
                    names = nm;
                    notice = -1;
                }
                case PartyMsg.S_CLOSED -> {
                    // ответ на собственный выход мог прийти уже после входа в другую комнату
                    if (m.arg() != PartyMsg.R_LEFT) {
                        reset();
                        notice = m.arg();
                    }
                }
                case PartyMsg.S_DENIED -> notice = m.arg();
                case PartyMsg.S_RECORDS -> {
                    DataInputStream in = Wire.read(m.data());
                    int n = in.readUnsignedByte();
                    List<Rec> l = new ArrayList<>();
                    for (int i = 0; i < n; i++) {
                        l.add(new Rec(in.readUTF(), in.readInt()));
                    }
                    int place = in.readUnsignedShort();
                    int value = in.readInt();
                    records.put(m.arg(), l);
                    myPlace.put(m.arg(), new int[]{place, value});
                }
                case PartyMsg.S_DATA -> {
                    if (inRoom()) {
                        inbox.add(new Data(m.arg(), m.data()));
                        while (inbox.size() > 240) {
                            inbox.poll();
                        }
                    }
                }
                default -> {
                }
            }
        } catch (IOException ignored) {
            // битое сообщение пропускаем
        }
    }
}
