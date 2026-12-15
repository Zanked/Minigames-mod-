package com.example.miniconsole.block;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.item.GameDiscItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;

/** Регистрация (NeoForge 1.21.1): tv_yellow, tv_mint, tv_pink, tv_blue + вкладка творческого режима. */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MiniConsole.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MiniConsole.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MiniConsole.MODID);

    public static final Map<DeviceColor, DeferredBlock<TvBlock>> TVS = new EnumMap<>(DeviceColor.class);
    public static final Map<DeviceColor, DeferredItem<BlockItem>> TV_ITEMS = new EnumMap<>(DeviceColor.class);

    static {
        for (DeviceColor c : DeviceColor.values()) {
            DeferredBlock<TvBlock> tv = BLOCKS.registerBlock("tv_" + c.getSerializedName(),
                    p -> new TvBlock(c, p),
                    BlockBehaviour.Properties.of().strength(0.6f).sound(SoundType.WOOD).noOcclusion());
            TVS.put(c, tv);
            TV_ITEMS.put(c, ITEMS.registerSimpleBlockItem(tv));
        }
    }

    /** Коробки с дисками; индекс = номер игры - 1. */
    public static final String[] GAME_KEYS = {"game_diner", "game_runner", "game_boom", "game_mystery"};
    public static final java.util.List<DeferredItem<GameDiscItem>> GAMES = new java.util.ArrayList<>();

    static {
        for (int i = 0; i < GAME_KEYS.length; i++) {
            int game = i + 1;
            String key = GAME_KEYS[i];
            GAMES.add(ITEMS.registerItem(key, p -> new GameDiscItem(game, key, p),
                    new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));
        }
    }

    /** Коробка для игры с номером game (1..4). */
    public static GameDiscItem disc(int game) {
        return GAMES.get(game - 1).get();
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.miniconsole"))
                    .icon(() -> TV_ITEMS.get(DeviceColor.YELLOW).get().getDefaultInstance())
                    .displayItems((params, out) -> {
                        for (DeviceColor c : DeviceColor.values()) out.accept(TV_ITEMS.get(c).get());
                        for (DeferredItem<GameDiscItem> g : GAMES) out.accept(g.get());
                    })
                    .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    private ModBlocks() {}
}
