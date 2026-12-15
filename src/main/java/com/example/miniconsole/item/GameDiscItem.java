package com.example.miniconsole.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Коробка с диском игры: вставь в приставку телевизора (ПКМ по телевизору с коробкой в руке), чтобы играть. */
public class GameDiscItem extends Item {
    /** Номер игры в телевизоре: 1 — BUNNY'S DINER, 2 — «Лапки прочь!», 3 — «Хлопушки». */
    private final int game;
    private final String key;

    public GameDiscItem(int game, String key, Properties props) {
        super(props);
        this.game = game;
        this.key = key;
    }

    public int game() {
        return game;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.miniconsole." + key + ".genre").withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("item.miniconsole." + key + ".players").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.miniconsole.game.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
