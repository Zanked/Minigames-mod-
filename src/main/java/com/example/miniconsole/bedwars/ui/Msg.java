package com.example.miniconsole.bedwars.ui;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Короткие помощники для текста. Весь текст — одной строкой и коротко, чтобы влезал на любом экране. */
public final class Msg {
    private Msg() {}

    public static final String PREFIX = "§d§lBW §8» §r";

    public static Component text(String s) {
        return Component.literal(s);
    }

    public static void chat(ServerPlayer p, String s) {
        p.sendSystemMessage(Component.literal(PREFIX + s));
    }

    public static void bar(ServerPlayer p, String s) {
        p.displayClientMessage(Component.literal(s), true);
    }

    public static void title(ServerPlayer p, String title, String subtitle, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle == null ? "" : subtitle)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title == null ? "" : title)));
    }

    public static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.playNotifySound(s, SoundSource.MASTER, volume, pitch);
    }

    public static void sound(ServerPlayer p, Holder<SoundEvent> s, float volume, float pitch) {
        p.playNotifySound(s.value(), SoundSource.MASTER, volume, pitch);
    }
}
