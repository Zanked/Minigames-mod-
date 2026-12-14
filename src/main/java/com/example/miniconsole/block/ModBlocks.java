package com.example.miniconsole.block;

import com.example.miniconsole.MiniConsole;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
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

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.miniconsole"))
                    .icon(() -> TV_ITEMS.get(DeviceColor.YELLOW).get().getDefaultInstance())
                    .displayItems((params, out) -> {
                        for (DeviceColor c : DeviceColor.values()) out.accept(TV_ITEMS.get(c).get());
                    })
                    .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    private ModBlocks() {}
}
