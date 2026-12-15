package com.example.miniconsole.diner.net;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Серверная сторона мультиплеера: комнаты, участники и пересылка сообщений между участниками одной комнаты.
 * Сервер не разбирает игровые данные — игру считает хозяин комнаты. Не знает про Minecraft; вызывать с одного потока.
 */
public final class PartyHub {
    /** Доставка сообщения игроку (по UUID в виде строки). */
    public interface Sender {
        void send(String player, PartyMsg msg);
    }

    static final int MAX_ROOMS = 40;
    static final long TIMEOUT_MS = 15000L;
    static final int RATE_PER_SEC = 90;

    private static final class Member {
        String id;
        String name;
        long seen;
    }

    private static final class Room {
        int id;
        int game;
        boolean started;
        int seed;
        byte[] settings = PartyMsg.EMPTY;
        Member[] slots;

        int count() {
            int n = 0;
            for (Member m : slots) {
                if (m != null) {
                    n++;
                }
            }
            return n;
        }

        int slotOf(String player) {
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] != null && slots[i].id.equals(player)) {
                    return i;
                }
            }
            return -1;
        }
    }

    private final Map<Integer, Room> rooms = new LinkedHashMap<>();
    private final Map<String, Room> byPlayer = new HashMap<>();
    private final Map<String, long[]> rate = new HashMap<>();
    private final Random rnd = new Random();
    private int nextId = 1;

    public void handle(String player, String name, PartyMsg m, long now, Sender out) {
        if (m.game() < 0 || m.game() >= PartyMsg.GAMES || m.data().length > PartyMsg.MAX_DATA) {
            return;
        }
        long[] r = rate.computeIfAbsent(player, k -> new long[2]);
        if (now - r[0] >= 1000L) {
            r[0] = now;
            r[1] = 0;
        }
        if (++r[1] > RATE_PER_SEC) {
            return;
        }
        prune(now, out);
        Room mine = byPlayer.get(player);
        if (mine != null) {
            int s = mine.slotOf(player);
            if (s >= 0) {
                mine.slots[s].seen = now;
            }
        }
        switch (m.op()) {
            case PartyMsg.C_LIST -> out.send(player, new PartyMsg(PartyMsg.S_ROOMS, m.game(), 0, list(m.game())));
            case PartyMsg.C_CREATE -> {
                remove(player, PartyMsg.R_LEFT, out);
                if (rooms.size() >= MAX_ROOMS || m.data().length > 64) {
                    out.send(player, new PartyMsg(PartyMsg.S_DENIED, m.game(), PartyMsg.R_BUSY, PartyMsg.EMPTY));
                    return;
                }
                Room room = new Room();
                room.id = nextId++;
                room.game = m.game();
                room.settings = m.data();
                room.slots = new Member[PartyMsg.maxPlayers(m.game())];
                rooms.put(room.id, room);
                join(room, 0, player, name, now);
                announce(room, out);
            }
            case PartyMsg.C_JOIN -> {
                Room room = rooms.get(m.arg());
                if (room == null || room.game != m.game()) {
                    out.send(player, new PartyMsg(PartyMsg.S_DENIED, m.game(), PartyMsg.R_GONE, PartyMsg.EMPTY));
                    return;
                }
                if (room == mine) {
                    announce(room, out);
                    return;
                }
                int free = -1;
                for (int i = 0; i < room.slots.length && free < 0; i++) {
                    if (room.slots[i] == null) {
                        free = i;
                    }
                }
                if (room.started || free < 0) {
                    out.send(player, new PartyMsg(PartyMsg.S_DENIED, m.game(), room.started ? PartyMsg.R_STARTED : PartyMsg.R_FULL, PartyMsg.EMPTY));
                    return;
                }
                remove(player, PartyMsg.R_LEFT, out);
                join(room, free, player, name, now);
                announce(room, out);
            }
            case PartyMsg.C_LEAVE -> remove(player, PartyMsg.R_LEFT, out);
            case PartyMsg.C_START -> {
                if (mine != null && mine.game == m.game() && mine.slotOf(player) == 0 && !mine.started) {
                    mine.started = true;
                    mine.seed = rnd.nextInt();
                    announce(mine, out);
                }
            }
            case PartyMsg.C_SETTINGS -> {
                if (mine != null && mine.game == m.game() && mine.slotOf(player) == 0 && !mine.started && m.data().length <= 64) {
                    mine.settings = m.data();
                    announce(mine, out);
                }
            }
            case PartyMsg.C_REOPEN -> {
                if (mine != null && mine.game == m.game() && mine.slotOf(player) == 0 && mine.started) {
                    mine.started = false;
                    announce(mine, out);
                }
            }
            case PartyMsg.C_DATA -> {
                if (mine == null || mine.game != m.game() || !mine.started) {
                    return;
                }
                int from = mine.slotOf(player);
                PartyMsg fwd = new PartyMsg(PartyMsg.S_DATA, mine.game, from, m.data());
                for (int i = 0; i < mine.slots.length; i++) {
                    if (i != from && mine.slots[i] != null && (m.arg() == PartyMsg.ALL || m.arg() == i)) {
                        out.send(mine.slots[i].id, fwd);
                    }
                }
            }
            default -> {
            }
        }
    }

    /** Игрок вышел с сервера. */
    public void forget(String player, Sender out) {
        remove(player, PartyMsg.R_LEFT, out);
        rate.remove(player);
    }

    public void clear() {
        rooms.clear();
        byPlayer.clear();
        rate.clear();
    }

    public int roomCount() {
        return rooms.size();
    }

    private void join(Room room, int slot, String player, String name, long now) {
        Member mb = new Member();
        mb.id = player;
        mb.name = name.length() > 32 ? name.substring(0, 32) : name;
        mb.seen = now;
        room.slots[slot] = mb;
        byPlayer.put(player, room);
    }

    private void prune(long now, Sender out) {
        List<String> dead = null;
        for (Room room : rooms.values()) {
            for (Member mb : room.slots) {
                if (mb != null && now - mb.seen > TIMEOUT_MS) {
                    if (dead == null) {
                        dead = new ArrayList<>();
                    }
                    dead.add(mb.id);
                }
            }
        }
        if (dead != null) {
            for (String d : dead) {
                remove(d, PartyMsg.R_TIMEOUT, out);
            }
        }
    }

    private void remove(String player, int reason, Sender out) {
        Room room = byPlayer.remove(player);
        if (room == null) {
            return;
        }
        int s = room.slotOf(player);
        if (s < 0) {
            return;
        }
        room.slots[s] = null;
        out.send(player, new PartyMsg(PartyMsg.S_CLOSED, room.game, reason, PartyMsg.EMPTY));
        if (s == 0) {
            // без хозяина матч считать некому — комната закрывается
            for (Iterator<Map.Entry<String, Room>> it = byPlayer.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<String, Room> e = it.next();
                if (e.getValue() == room) {
                    out.send(e.getKey(), new PartyMsg(PartyMsg.S_CLOSED, room.game, PartyMsg.R_HOST_LEFT, PartyMsg.EMPTY));
                    it.remove();
                }
            }
            rooms.remove(room.id);
        } else {
            announce(room, out);
        }
    }

    private void announce(Room room, Sender out) {
        for (int me = 0; me < room.slots.length; me++) {
            if (room.slots[me] == null) {
                continue;
            }
            final int mySlot = me;
            byte[] data = Wire.pack(o -> {
                o.writeInt(room.id);
                o.writeByte(mySlot);
                o.writeBoolean(room.started);
                o.writeInt(room.seed);
                o.writeByte(room.settings.length);
                o.write(room.settings);
                o.writeByte(room.slots.length);
                for (Member mb : room.slots) {
                    o.writeUTF(mb == null ? "" : mb.name);
                }
            });
            out.send(room.slots[me].id, new PartyMsg(PartyMsg.S_ROOM, room.game, me, data));
        }
    }

    private byte[] list(int game) {
        return Wire.pack(o -> {
            List<Room> l = new ArrayList<>();
            for (Room room : rooms.values()) {
                if (room.game == game && l.size() < 20) {
                    l.add(room);
                }
            }
            o.writeByte(l.size());
            for (Room room : l) {
                write(o, room);
            }
        });
    }

    private static void write(java.io.DataOutputStream o, Room room) throws IOException {
        o.writeInt(room.id);
        o.writeUTF(room.slots[0] == null ? "" : room.slots[0].name);
        o.writeByte(room.count());
        o.writeByte(room.slots.length);
        o.writeBoolean(room.started);
        o.writeByte(room.settings.length);
        o.write(room.settings);
    }
}
