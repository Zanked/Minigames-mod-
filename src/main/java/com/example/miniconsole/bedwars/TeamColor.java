package com.example.miniconsole.bedwars;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Четыре команды — в цветах пастельных телевизоров. */
public enum TeamColor {
    YELLOW("yellow", "Жёлтые", "Ж", ChatFormatting.YELLOW, 0xFFD84A, Blocks.YELLOW_WOOL, Items.YELLOW_WOOL, Blocks.YELLOW_BED, Items.YELLOW_STAINED_GLASS),
    MINT("mint", "Мятные", "М", ChatFormatting.GREEN, 0x7FE0A8, Blocks.LIME_WOOL, Items.LIME_WOOL, Blocks.LIME_BED, Items.LIME_STAINED_GLASS),
    PINK("pink", "Розовые", "Р", ChatFormatting.LIGHT_PURPLE, 0xFF9ECF, Blocks.PINK_WOOL, Items.PINK_WOOL, Blocks.PINK_BED, Items.PINK_STAINED_GLASS),
    BLUE("blue", "Голубые", "Г", ChatFormatting.AQUA, 0x7CC8FF, Blocks.LIGHT_BLUE_WOOL, Items.LIGHT_BLUE_WOOL, Blocks.LIGHT_BLUE_BED, Items.LIGHT_BLUE_STAINED_GLASS);

    public final String id;
    public final String title;
    public final String letter;
    public final ChatFormatting chat;
    public final int leatherColor;
    public final Block woolBlock;
    public final Item woolItem;
    public final Block bedBlock;
    public final Item glassItem;

    TeamColor(String id, String title, String letter, ChatFormatting chat, int leatherColor,
              Block woolBlock, Item woolItem, Block bedBlock, Item glassItem) {
        this.id = id;
        this.title = title;
        this.letter = letter;
        this.chat = chat;
        this.leatherColor = leatherColor;
        this.woolBlock = woolBlock;
        this.woolItem = woolItem;
        this.bedBlock = bedBlock;
        this.glassItem = glassItem;
    }

    /** «§eЖёлтые» — для чата и табло. */
    public String colored() {
        return chat + title + ChatFormatting.RESET;
    }

    public static TeamColor byId(String id) {
        for (TeamColor t : values()) if (t.id.equals(id)) return t;
        return null;
    }
}
