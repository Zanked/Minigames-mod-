package com.example.miniconsole.diner.net;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.diner.net.PartyMsg;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Мультиплеер игр «Мяу Steam»: обёртка {@link PartyMsg} для обеих сторон. */
public record PartyPayload(PartyMsg msg) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<PartyPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, "party"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PartyPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.msg.op());
                buf.writeVarInt(p.msg.game());
                buf.writeVarInt(p.msg.arg());
                buf.writeByteArray(p.msg.data());
            },
            buf -> new PartyPayload(new PartyMsg(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(PartyMsg.MAX_DATA))));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
