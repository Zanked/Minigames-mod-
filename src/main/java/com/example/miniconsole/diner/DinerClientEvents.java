package com.example.miniconsole.diner;

import com.example.miniconsole.MiniConsole;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Страховка: если экран игры перестал рисоваться, курсор возвращается. */
@EventBusSubscriber(modid = MiniConsole.MODID, value = Dist.CLIENT)
public final class DinerClientEvents {
    private DinerClientEvents() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        BunnyMouse.watchdog();
    }
}
