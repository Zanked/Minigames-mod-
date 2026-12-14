package com.example.miniconsole.mixin;

import com.example.miniconsole.fps.client.FpsClientHooks;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока открыта 3D-игра, мир Minecraft за ней не рисуется — вся видеокарта достаётся игре. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true, require = 0)
    private void miniconsole$skipLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (FpsClientHooks.active()) ci.cancel();
    }
}
