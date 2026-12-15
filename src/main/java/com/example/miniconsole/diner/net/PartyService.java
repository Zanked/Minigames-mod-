package com.example.miniconsole.diner.net;

import com.example.miniconsole.diner.net.PartyPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** Связка {@link PartyHub} с сервером Minecraft. Вызывается только на серверном потоке. */
public final class PartyService {
    private static final PartyHub HUB = new PartyHub();

    private PartyService() {
    }

    private static PartyHub.Sender sender(MinecraftServer server) {
        return (id, msg) -> {
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(id));
            if (p != null) {
                PacketDistributor.sendToPlayer(p, new PartyPayload(msg));
            }
        };
    }

    public static void handle(ServerPlayer player, PartyMsg msg) {
        MinecraftServer server = player.getServer();
        if (server != null) {
            HUB.handle(player.getUUID().toString(), player.getGameProfile().getName(), msg, System.currentTimeMillis(), sender(server));
        }
    }

    public static void forget(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null) {
            HUB.forget(player.getUUID().toString(), sender(server));
        }
    }

    public static void clear() {
        HUB.clear();
    }
}
