package com.example.miniconsole;

import com.example.miniconsole.bedwars.bot.BotRegistry;
import com.example.miniconsole.block.ModBlocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(MiniConsole.MODID)
public class MiniConsole {
    public static final String MODID = "miniconsole";

    public MiniConsole(IEventBus modBus) {
        ModBlocks.register(modBus);
        BotRegistry.register(modBus);
        com.example.miniconsole.murder.bot.MurderRegistry.register(modBus);
    }
}
