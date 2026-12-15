package com.example.miniconsole.movers;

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

/** Звуки «Лапки прочь!» (sounds/runner), «Хлопушек» (sounds/boom) и «Тайны особняка» (sounds/mystery). */
public final class MoverSounds {
    private MoverSounds() {
    }

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MiniConsole.MODID);

    public static final String[] RUNNER_IDS = {"click", "fanfare", "fail", "fall", "coin", "item", "boom", "out", "kick", "round",
            "music_menu", "music_play", "jump", "slide", "lane"};
    public static final String[] BOOM_IDS = {"click", "fanfare", "fail", "fall", "coin", "item", "boom", "out", "kick", "round",
            "music_menu", "music_play", "place", "shield", "star", "portal", "hurry"};

    public static final String[] MYSTERY_IDS = {"click", "fanfare", "fail", "coin", "item", "round", "music_menu", "music_play", "swing", "knock",
            "squirt", "splash", "throw", "secret", "thunder", "slip", "gun", "hunt", "pop", "poof", "meow1", "meow2", "meow3", "meow4", "meow_angry",
            "hiss", "squeak", "peel", "box", "chat", "disguise", "sneeze", "purr", "eat", "tick", "pboom", "pass", "found", "beep", "go"};

    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> RUNNER = make("runner", RUNNER_IDS);
    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> MYSTERY = make("mystery", MYSTERY_IDS);
    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BOOM = make("boom", BOOM_IDS);

    private static Map<String, DeferredHolder<SoundEvent, SoundEvent>> make(String prefix, String[] ids) {
        Map<String, DeferredHolder<SoundEvent, SoundEvent>> m = new LinkedHashMap<>();
        for (String id : ids) {
            String name = prefix + "." + id;
            m.put(id, SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, name))));
        }
        return Collections.unmodifiableMap(m);
    }

    public static void register(IEventBus bus) {
        SOUNDS.register(bus);
    }
}
