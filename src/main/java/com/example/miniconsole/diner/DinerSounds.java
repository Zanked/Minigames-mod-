package com.example.miniconsole.diner;

import com.example.miniconsole.MiniConsole;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Звуки BUNNY'S DINER (файлы в assets/miniconsole/sounds/bunny). */
public final class DinerSounds {
    private DinerSounds() {
    }

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MiniConsole.MODID);

    public static final String[] IDS = {"amb_diner", "amb_dark", "sizzle", "heartbeat", "step1", "step2", "heavy_step", "fridge", "pickup",
            "sizzle_start", "ding", "burnt", "assemble", "pour", "coffee", "register", "serve", "cash", "deny", "trash", "scrub", "clean_done",
            "bell", "angry", "page", "flicker", "power_off", "power_on", "knock", "scratch", "glass_knock", "slide", "whisper", "breath",
            "vanish", "sting", "scream", "music_box", "dawn", "fail", "ui_click", "night_start", "phone_ring", "phone_pick"};

    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BUNNY = make();

    private static Map<String, DeferredHolder<SoundEvent, SoundEvent>> make() {
        Map<String, DeferredHolder<SoundEvent, SoundEvent>> m = new LinkedHashMap<>();
        for (String id : IDS) {
            String name = "bunny." + id;
            m.put(id, SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, name))));
        }
        return Collections.unmodifiableMap(m);
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
