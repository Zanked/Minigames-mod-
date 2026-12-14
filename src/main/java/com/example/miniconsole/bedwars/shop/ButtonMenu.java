package com.example.miniconsole.bedwars.shop;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Серверное меню-сундук с кнопками. Клиенту не нужен свой код: это обычное окно сундука,
 * а все клики обрабатывает сервер (предметы из меню взять нельзя).
 */
public class ButtonMenu extends ChestMenu {
    private final SimpleContainer box;
    private final int rows;
    private final Consumer<ButtonMenu> builder;
    private final Int2ObjectMap<Consumer<ServerPlayer>> actions = new Int2ObjectOpenHashMap<>();
    private final ServerPlayer viewer;

    private ButtonMenu(int id, Inventory inv, int rows, SimpleContainer box, Consumer<ButtonMenu> builder) {
        super(type(rows), id, inv, box, rows);
        this.box = box;
        this.rows = rows;
        this.builder = builder;
        this.viewer = inv.player instanceof ServerPlayer sp ? sp : null;
        rebuild();
    }

    private static MenuType<?> type(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    /** Открывает меню игроку. {@code builder} вызывается при открытии и при каждом обновлении. */
    public static void open(ServerPlayer p, String title, int rows, Consumer<ButtonMenu> builder) {
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ButtonMenu(id, inv, rows, new SimpleContainer(rows * 9), builder),
                Component.literal(title)));
    }

    public ServerPlayer viewer() {
        return viewer;
    }

    public void set(int slot, ItemStack icon) {
        if (slot >= 0 && slot < rows * 9) box.setItem(slot, icon);
    }

    public void button(int slot, ItemStack icon, Consumer<ServerPlayer> action) {
        set(slot, icon);
        actions.put(slot, action);
    }

    public void rebuild() {
        box.clearContent();
        actions.clear();
        builder.accept(this);
        broadcastChanges();
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        int boxSize = rows * 9;
        if (slotId >= boxSize && type == ClickType.PICKUP) {
            super.clicked(slotId, button, type, player); // свой инвентарь — можно перекладывать
            return;
        }
        if (slotId >= 0 && slotId < boxSize && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)
                && player instanceof ServerPlayer sp) {
            Consumer<ServerPlayer> a = actions.get(slotId);
            if (a != null) {
                a.accept(sp);
                if (sp.containerMenu == this) rebuild();
            }
        }
        // всё остальное (перетаскивание, цифры, выброс) — запрещено; синхронизируем клиент обратно
        setCarried(getCarried());
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    // ------------------------------------------------------------ иконки

    public static ItemStack icon(Item item, int count, String name, String... lore) {
        ItemStack s = new ItemStack(item, Math.max(1, Math.min(64, count)));
        return named(s, name, lore);
    }

    public static ItemStack named(ItemStack s, String name, String... lore) {
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false)));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) lines.add(Component.literal(l).withStyle(st -> st.withItalic(false)));
        s.set(DataComponents.LORE, new ItemLore(lines));
        s.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        s.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY.withTooltip(false));
        return s;
    }
}
