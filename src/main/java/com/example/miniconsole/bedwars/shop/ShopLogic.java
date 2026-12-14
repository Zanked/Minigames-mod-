package com.example.miniconsole.bedwars.shop;

import com.example.miniconsole.bedwars.bot.BotEntity;
import com.example.miniconsole.bedwars.core.BotState;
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
import net.minecraft.world.item.Items;

/** Покупки и улучшения — одна логика для игроков и ботов. */
public final class ShopLogic {
    private ShopLogic() {}

    /** Текущий уровень, нужный для цены (кирка/топор). */
    public static int toolTier(Participant p, Offer o) {
        return o == Offer.PICKAXE ? p.pickTier : o == Offer.AXE ? p.axeTier : 0;
    }

    /** Причина, почему нельзя купить (уже есть / максимум), или null. Деньги тут не проверяются. */
    public static String blocked(Participant p, ServerPlayer sp, Offer o) {
        return switch (o) {
            case CHAIN_ARMOR -> p.armorTier >= 1 ? "Уже куплено" : null;
            case IRON_ARMOR -> p.armorTier >= 2 ? "Уже куплено" : null;
            case DIAMOND_ARMOR -> p.armorTier >= 3 ? "Уже куплено" : null;
            case PICKAXE -> p.pickTier >= Offer.MAX_TOOL_TIER ? "Максимальный уровень" : null;
            case AXE -> p.axeTier >= Offer.MAX_TOOL_TIER ? "Максимальный уровень" : null;
            case SHEARS -> p.shears ? "Уже есть" : null;
            case STONE_SWORD -> sp != null && Kit.bestSwordTier(sp) >= 1 ? "Уже есть меч лучше" : null;
            case IRON_SWORD -> sp != null && Kit.bestSwordTier(sp) >= 2 ? "Уже есть меч лучше" : null;
            case DIAMOND_SWORD -> sp != null && Kit.bestSwordTier(sp) >= 3 ? "Уже есть" : null;
            default -> null;
        };
    }

    /** Покупка игроком. Возвращает текст ошибки или null при успехе. */
    public static String buy(Match m, Participant p, ServerPlayer sp, Offer o) {
        String why = blocked(p, sp, o);
        if (why != null) return why;
        int tier = toolTier(p, o);
        Currency cur = o.currencyFor(tier);
        int price = o.priceFor(tier);
        int have = Kit.count(sp, Kit.currencyItem(cur));
        if (have < price) return "Не хватает " + cur.price(price - have);
        Kit.take(sp, Kit.currencyItem(cur), price);
        MatchTeam team = m.team(p);
        switch (o) {
            case CHAIN_ARMOR -> { p.armorTier = 1; Kit.equipArmor(sp, p, team); }
            case IRON_ARMOR -> { p.armorTier = 2; Kit.equipArmor(sp, p, team); }
            case DIAMOND_ARMOR -> { p.armorTier = 3; Kit.equipArmor(sp, p, team); }
            case PICKAXE -> {
                p.pickTier++;
                Kit.removeWhere(sp, Kit::isPick);
                Kit.give(sp, Kit.pickaxe(m.level, p.pickTier));
            }
            case AXE -> {
                p.axeTier++;
                Kit.removeWhere(sp, Kit::isAxe);
                Kit.give(sp, Kit.axe(m.level, p.axeTier));
            }
            case SHEARS -> { p.shears = true; Kit.give(sp, Kit.forOffer(m.level, o, p.team, team)); }
            case STONE_SWORD, IRON_SWORD, DIAMOND_SWORD -> {
                Kit.removeWhere(sp, s -> s.is(Items.WOODEN_SWORD));
                Kit.give(sp, Kit.forOffer(m.level, o, p.team, team));
            }
            default -> Kit.give(sp, Kit.forOffer(m.level, o, p.team, team));
        }
        sp.inventoryMenu.broadcastChanges();
        Msg.sound(sp, SoundEvents.NOTE_BLOCK_PLING, 0.8f, 1.6f);
        return null;
    }

    /** Покупка ботом: деньги из кошелька, предметы — в его «рюкзак». */
    public static boolean botBuy(Match m, Participant p, Offer o) {
        BotState s = p.botState;
        int tier = toolTier(p, o);
        Currency cur = o.currencyFor(tier);
        int price = o.priceFor(tier);
        if (blocked(p, null, o) != null || !s.canAfford(cur, price)) return false;
        s.wallet.merge(cur, -price, Integer::sum);
        switch (o) {
            case WOOL -> s.wool += o.amount;
            case PLANKS -> s.planks += o.amount;
            case END_STONE -> s.endStone += o.amount;
            case GLASS -> s.glass += o.amount;
            case OBSIDIAN -> s.obsidian += o.amount;
            case LADDER -> s.ladders += o.amount;
            case STONE_SWORD -> s.swordTier = Math.max(s.swordTier, 1);
            case IRON_SWORD -> s.swordTier = Math.max(s.swordTier, 2);
            case DIAMOND_SWORD -> s.swordTier = 3;
            case BOW -> s.bowTier = Math.max(s.bowTier, 1);
            case BOW_POWER -> s.bowTier = Math.max(s.bowTier, 2);
            case BOW_FLAME -> s.bowTier = 3;
            case ARROWS -> s.arrows += o.amount;
            case CHAIN_ARMOR -> p.armorTier = Math.max(p.armorTier, 1);
            case IRON_ARMOR -> p.armorTier = Math.max(p.armorTier, 2);
            case DIAMOND_ARMOR -> p.armorTier = 3;
            case PICKAXE -> p.pickTier++;
            case AXE -> p.axeTier++;
            case SHEARS -> p.shears = true;
            case TNT -> s.tnt++;
            case FIRE_CHARGE -> s.fireballs++;
            case GOLDEN_APPLE -> s.gapples++;
            case ENDER_PEARL -> s.pearls++;
            case WATER_BUCKET -> s.waterBuckets++;
            case POTION_SPEED -> s.potionsSpeed++;
            default -> { }
        }
        s.armorTier = p.armorTier;
        s.pickTier = p.pickTier;
        s.axeTier = p.axeTier;
        s.shears = p.shears;
        BotEntity b = m.botEntity(p);
        if (b != null) b.refreshEquipment();
        return true;
    }

    // ------------------------------------------------------------ командные улучшения

    public static String upgrade(Match m, Participant p, ServerPlayer sp, Upgrade u) {
        MatchTeam t = m.team(p);
        int lvl = t.level(u);
        int price = u.priceFor(lvl);
        if (price < 0) return u == Upgrade.TRAP ? "Очередь ловушек полна" : "Максимальный уровень";
        if (!t.bedAlive && (u == Upgrade.TRAP || u == Upgrade.HEAL_POOL)) return "Без кровати бесполезно";
        if (sp != null) {
            int have = Kit.count(sp, Items.DIAMOND);
            if (have < price) return "Не хватает " + Currency.DIAMOND.price(price - have);
            Kit.take(sp, Items.DIAMOND, price);
        } else {
            if (!p.botState.canAfford(Currency.DIAMOND, price)) return "Не хватает";
            p.botState.wallet.merge(Currency.DIAMOND, -price, Integer::sum);
        }
        t.upgrades.put(u, lvl + 1);
        applyUpgrade(m, t);
        String name = u.title + (u.maxLevel() > 1 && u != Upgrade.TRAP ? " " + Upgrade.roman(lvl + 1) : "");
        for (Participant mate : t.members) {
            ServerPlayer msp = m.player(mate);
            if (msp != null) {
                Msg.chat(msp, p.display() + " §7купил §b" + name);
                Msg.sound(msp, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.8f);
            }
        }
        return null;
    }

    /** Применяет улучшения команды ко всем её участникам (перезачарование, снаряжение ботов). */
    public static void applyUpgrade(Match m, MatchTeam t) {
        for (Participant mate : t.members) {
            ServerPlayer msp = m.player(mate);
            if (msp != null && mate.alive()) Kit.refreshEnchants(msp, mate, t);
            BotEntity b = m.botEntity(mate);
            if (b != null) b.refreshEquipment();
            if (mate.botState != null) {
                for (Upgrade up : Upgrade.values()) mate.botState.teamUpgrades.put(up, t.level(up));
            }
        }
    }
}
