package com.example.miniconsole.diner.net;

import com.example.miniconsole.diner.net.PartyPayload;
import com.example.miniconsole.diner.net.PartyClient;
import com.example.miniconsole.diner.net.PartyMsg;
import net.neoforged.neoforge.network.PacketDistributor;

/** Клиенты мультиплеера по играм и приём пакетов сервера. */
public final class PartyLink {
    private static final PartyClient[] CLIENTS = new PartyClient[PartyMsg.GAMES];

    private PartyLink() {
    }

    public static PartyClient client(int game) {
        if (CLIENTS[game] == null) {
            CLIENTS[game] = new PartyClient(game, m -> {
                if (net.minecraft.client.Minecraft.getInstance().getConnection() != null) {
                    PacketDistributor.sendToServer(new PartyPayload(m));
                }
            });
        }
        return CLIENTS[game];
    }

    public static void receive(PartyMsg m) {
        if (m.game() >= 0 && m.game() < CLIENTS.length && CLIENTS[m.game()] != null) {
            CLIENTS[m.game()].receive(m);
        }
    }
}
