package com.example.miniconsole.diner.net;

import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Сеть совместной смены BUNNY'S DINER: один тип пакета в обе стороны, комнаты живут на сервере (PartyHub). */
public final class DinerNetwork {
    private DinerNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(DinerNetwork::onRegister);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                PartyService.forget(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> PartyService.clear());
    }

    private static void onRegister(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1").optional();
        r.playBidirectional(PartyPayload.TYPE, PartyPayload.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.flow() == PacketFlow.CLIENTBOUND) {
                ClientSide.receive(payload.msg());
            } else if (ctx.player() instanceof ServerPlayer sp) {
                PartyService.handle(sp, payload.msg());
            }
        }));
    }

    /** Клиентская часть отдельно: на выделенном сервере не загружается. */
    private static final class ClientSide {
        static void receive(PartyMsg m) {
            PartyLink.receive(m);
        }
    }
}
