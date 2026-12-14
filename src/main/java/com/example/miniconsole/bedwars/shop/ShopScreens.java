package com.example.miniconsole.bedwars.shop;

import com.example.miniconsole.bedwars.core.Currency;
import com.example.miniconsole.bedwars.core.Offer;
import com.example.miniconsole.bedwars.core.Upgrade;
import com.example.miniconsole.bedwars.match.Kit;
import com.example.miniconsole.bedwars.match.Match;
import com.example.miniconsole.bedwars.match.MatchTeam;
import com.example.miniconsole.bedwars.match.Participant;
import com.example.miniconsole.bedwars.ui.Msg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Окна магазина и командных улучшений. */
public final class ShopScreens {
    private ShopScreens() {}

    /** Какая вкладка магазина открыта у игрока (null — «Быстрая покупка»). */
    private static final Map<UUID, Offer.Category> TAB = new HashMap<>();

    private static final Offer[] QUICK = {
            Offer.WOOL, Offer.STONE_SWORD, Offer.CHAIN_ARMOR, Offer.PICKAXE, Offer.BOW, Offer.POTION_SPEED, Offer.TNT,
            Offer.PLANKS, Offer.IRON_SWORD, Offer.IRON_ARMOR, Offer.SHEARS, Offer.ARROWS, Offer.POTION_JUMP, Offer.WATER_BUCKET,
            Offer.END_STONE, Offer.GOLDEN_APPLE, Offer.FIRE_CHARGE, Offer.ENDER_PEARL, Offer.GLASS, Offer.AXE, Offer.LADDER};

    private static final int[] GRID = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    public static void openShop(Match m, Participant p, ServerPlayer sp) {
        ButtonMenu.open(sp, "Магазин", 6, menu -> buildShop(m, p, menu));
    }

    private static void buildShop(Match m, Participant p, ButtonMenu menu) {
        ServerPlayer sp = menu.viewer();
        if (sp == null) return;
        Offer.Category tab = TAB.get(sp.getUUID());
        // вкладки
        menu.button(0, ButtonMenu.icon(Items.NETHER_STAR, 1, (tab == null ? "§a" : "§f") + "Быстрая покупка", "§7Самое нужное"),
                who -> TAB.remove(who.getUUID()));
        Offer.Category[] cats = Offer.Category.values();
        for (int i = 0; i < cats.length; i++) {
            Offer.Category c = cats[i];
            menu.button(1 + i, ButtonMenu.icon(categoryIcon(c), 1, (c == tab ? "§a" : "§f") + c.title, "§7Открыть"),
                    who -> TAB.put(who.getUUID(), c));
        }
        menu.set(8, ButtonMenu.icon(Items.IRON_INGOT, 1, "§fВаши ресурсы",
                Currency.IRON.price(Kit.count(sp, Items.IRON_INGOT)), Currency.GOLD.price(Kit.count(sp, Items.GOLD_INGOT)),
                Currency.DIAMOND.price(Kit.count(sp, Items.DIAMOND)), Currency.EMERALD.price(Kit.count(sp, Items.EMERALD))));
        // полоса под вкладками: зелёная под выбранной
        int selected = tab == null ? 0 : tab.ordinal() + 1;
        for (int i = 9; i < 18; i++) {
            menu.set(i, ButtonMenu.icon(i - 9 == selected ? Items.LIME_STAINED_GLASS_PANE : Items.GRAY_STAINED_GLASS_PANE, 1, " "));
        }
        // товары
        List<Offer> offers = new ArrayList<>();
        if (tab == null) offers.addAll(List.of(QUICK));
        else for (Offer o : Offer.values()) if (o.category == tab) offers.add(o);
        for (int i = 0; i < offers.size() && i < GRID.length; i++) {
            Offer o = offers.get(i);
            menu.button(GRID[i], offerIcon(m, p, sp, o), who -> {
                String err = ShopLogic.buy(m, p, who, o);
                if (err != null) {
                    Msg.bar(who, "§c" + err);
                    Msg.sound(who, SoundEvents.VILLAGER_NO, 0.7f, 1f);
                } else {
                    Msg.bar(who, "§aКуплено: §f" + o.title);
                }
            });
        }
    }

    private static Item categoryIcon(Offer.Category c) {
        return switch (c) {
            case BLOCKS -> Items.WHITE_WOOL;
            case MELEE -> Items.GOLDEN_SWORD;
            case RANGED -> Items.BOW;
            case ARMOR -> Items.CHAINMAIL_BOOTS;
            case TOOLS -> Items.STONE_PICKAXE;
            case UTILITY -> Items.TNT;
            case POTIONS -> Items.BREWING_STAND;
        };
    }

    private static ItemStack offerIcon(Match m, Participant p, ServerPlayer sp, Offer o) {
        MatchTeam team = m.team(p);
        int tier = ShopLogic.toolTier(p, o);
        ItemStack base = switch (o) {
            case CHAIN_ARMOR -> new ItemStack(Items.CHAINMAIL_BOOTS);
            case IRON_ARMOR -> new ItemStack(Items.IRON_BOOTS);
            case DIAMOND_ARMOR -> new ItemStack(Items.DIAMOND_BOOTS);
            case PICKAXE -> Kit.pickaxe(m.level, Math.min(Offer.MAX_TOOL_TIER, tier + 1));
            case AXE -> Kit.axe(m.level, Math.min(Offer.MAX_TOOL_TIER, tier + 1));
            default -> Kit.forOffer(m.level, o, p.team, team);
        };
        if (base.isEmpty()) base = new ItemStack(Items.BARRIER);
        String why = ShopLogic.blocked(p, sp, o);
        Currency cur = o.currencyFor(tier);
        int price = o.priceFor(tier);
        int have = Kit.count(sp, Kit.currencyItem(cur));
        String title = o.title + (o.isTiered() && tier < Offer.MAX_TOOL_TIER ? " " + com.example.miniconsole.bedwars.core.Upgrade.roman(tier + 1) : "");
        String status;
        if (why != null) status = "§7" + why;
        else if (have >= price) status = "§aНажми, чтобы купить";
        else status = "§cНе хватает " + cur.price(price - have);
        String amount = o.amount > 1 ? "§7Количество: §f" + o.amount : "§8 ";
        String note = switch (o) {
            case CHAIN_ARMOR, IRON_ARMOR, DIAMOND_ARMOR -> "§7Остаётся после смерти";
            case PICKAXE, AXE -> "§7После смерти: −1 уровень";
            case GLASS -> "§7Не ломается взрывами";
            case FIRE_CHARGE -> "§7ПКМ — запустить";
            case TRACKER -> "§7Указывает на ближайшего врага";
            case TNT -> "§7Поджигается сам";
            default -> "§8 ";
        };
        ItemStack icon = ButtonMenu.named(base.copyWithCount(Math.max(1, Math.min(64, o.amount))),
                (why == null && have >= price ? "§a" : "§c") + title,
                "§7Цена: " + cur.price(price), amount, note, "", status);
        return icon;
    }

    // ------------------------------------------------------------ улучшения

    public static void openUpgrades(Match m, Participant p, ServerPlayer sp) {
        ButtonMenu.open(sp, "Улучшения команды", 4, menu -> buildUpgrades(m, p, menu));
    }

    private static void buildUpgrades(Match m, Participant p, ButtonMenu menu) {
        ServerPlayer sp = menu.viewer();
        if (sp == null) return;
        MatchTeam t = m.team(p);
        int diamonds = Kit.count(sp, Items.DIAMOND);
        Upgrade[] all = Upgrade.values();
        int[] slots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < all.length; i++) {
            Upgrade u = all[i];
            int lvl = t.level(u);
            int price = u.priceFor(lvl);
            String state;
            if (price < 0) state = u == Upgrade.TRAP ? "§7Очередь полна" : "§aМаксимум";
            else if (diamonds >= price) state = "§aНажми, чтобы купить";
            else state = "§cНе хватает " + Currency.DIAMOND.price(price - diamonds);
            String levelLine = u == Upgrade.TRAP ? "§7В очереди: §f" + lvl + "/3"
                    : "§7Уровень: §f" + lvl + "/" + u.maxLevel();
            ItemStack icon = ButtonMenu.icon(upgradeIcon(u), Math.max(1, lvl), (price < 0 ? "§a" : diamonds >= price ? "§b" : "§c") + u.title,
                    "§7" + u.description, levelLine, price > 0 ? "§7Цена: " + Currency.DIAMOND.price(price) : "§8 ", "", state);
            menu.button(slots[i], icon, who -> {
                String err = ShopLogic.upgrade(m, p, who, u);
                if (err != null) {
                    Msg.bar(who, "§c" + err);
                    Msg.sound(who, SoundEvents.VILLAGER_NO, 0.7f, 1f);
                }
            });
        }
        menu.set(31, ButtonMenu.icon(Items.DIAMOND, Math.max(1, diamonds), "§bВаши алмазы: §f" + diamonds,
                "§7Алмазы — на островах", "§7между базами"));
        for (int i = 27; i < 36; i++) if (i != 31) menu.set(i, ButtonMenu.icon(Items.GRAY_STAINED_GLASS_PANE, 1, " "));
    }

    private static Item upgradeIcon(Upgrade u) {
        return switch (u) {
            case SHARPNESS -> Items.IRON_SWORD;
            case PROTECTION -> Items.IRON_CHESTPLATE;
            case HASTE -> Items.GOLDEN_PICKAXE;
            case FORGE -> Items.FURNACE;
            case HEAL_POOL -> Items.BEACON;
            case TRAP -> Items.TRIPWIRE_HOOK;
        };
    }

    public static void forget(UUID player) {
        TAB.remove(player);
    }
}
