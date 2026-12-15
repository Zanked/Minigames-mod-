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

    private static MinecraftServer storeFor;

    /** Рекорды хранятся в папке мира: miniconsole_records.txt. */
    private static void bindStore(MinecraftServer server) {
        if (storeFor == server) {
            return;
        }
        storeFor = server;
        java.nio.file.Path file = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("miniconsole_records.txt");
        HUB.setStore(new PartyHub.Store() {
            @Override
            public java.util.List<String> load() {
                try {
                    return java.nio.file.Files.exists(file) ? java.nio.file.Files.readAllLines(file, java.nio.charset.StandardCharsets.UTF_8)
                            : java.util.List.of();
                } catch (Exception e) {
                    return java.util.List.of();
                }
            }

            @Override
            public void save(java.util.List<String> lines) {
                try {
                    java.nio.file.Files.write(file, lines, java.nio.charset.StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    // диск занят или нет прав — рекорд останется в памяти до перезапуска
                }
            }
        });
    }

    public static void handle(ServerPlayer player, PartyMsg msg) {
        MinecraftServer server = player.getServer();
        if (server != null) {
            bindStore(server);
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
        storeFor = null;
    }
}
