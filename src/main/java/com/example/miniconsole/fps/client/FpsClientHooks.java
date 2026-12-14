package com.example.miniconsole.fps.client;

import com.example.miniconsole.MiniConsole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Точки входа на клиенте: открыть игру с телевизора; автотест в CI сразу с титульного экрана. */
@EventBusSubscriber(modid = MiniConsole.MODID, value = Dist.CLIENT)
public final class FpsClientHooks {
    private FpsClientHooks() {}

    private static boolean autoOpened;

    public static void openGame() {
        Minecraft.getInstance().setScreen(new FpsScreen(false));
    }

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening e) {
        if (!autoOpened && FpsShots.enabled() && (e.getNewScreen() instanceof TitleScreen || e.getNewScreen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)) {
            autoOpened = true;
            e.setNewScreen(new FpsScreen(true));
        }
    }
}
