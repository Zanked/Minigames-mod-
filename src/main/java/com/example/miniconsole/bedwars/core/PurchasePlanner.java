package com.example.miniconsole.bedwars.core;

/**
 * Что бот купит следующим. Правила как у сильного игрока:
 * сначала блоки и броня, потом меч, потом «под роль» (защита / TNT / лук / улучшения).
 * Покупка возвращается только если на неё хватает денег прямо сейчас.
 */
public final class PurchasePlanner {
    private PurchasePlanner() {}

    /** Покупка: либо предмет, либо командное улучшение. */
    public record Purchase(Offer offer, Upgrade upgrade) {
        public static Purchase of(Offer o) { return new Purchase(o, null); }
        public static Purchase of(Upgrade u) { return new Purchase(null, u); }

        @Override
        public String toString() {
            return offer != null ? offer.name() : "UPGRADE_" + upgrade.name();
        }
    }

    public static Purchase nextItem(BotState s) {
        int woolGoal = switch (s.role) {
            case RUSHER -> 48;
            case DEFENDER -> 32;
            default -> 32;
        };
        // 1. первые 16 шерсти — всегда
        if (s.wool < 16 && afford(s, Offer.WOOL)) return Purchase.of(Offer.WOOL);
        // 2. кольчуга рано (кроме рашера в первые 2 минуты — ему важнее мост)
        if (s.armorTier < 1 && !(s.role == BotRole.RUSHER && s.second < 120) && afford(s, Offer.CHAIN_ARMOR))
            return Purchase.of(Offer.CHAIN_ARMOR);
        // 3. каменный меч
        if (s.swordTier < 1 && afford(s, Offer.STONE_SWORD)) return Purchase.of(Offer.STONE_SWORD);
        // 4. защитнику — эндерняк для второго слоя
        if (s.role == BotRole.DEFENDER && s.ownBedAlive && s.defenseMissing > 0 && s.endStone < 12 && afford(s, Offer.END_STONE))
            return Purchase.of(Offer.END_STONE);
        // 5. рашеру — ножницы и TNT
        if (s.role == BotRole.RUSHER) {
            if (!s.shears && afford(s, Offer.SHEARS)) return Purchase.of(Offer.SHEARS);
            if (s.tnt < 2 && afford(s, Offer.TNT)) return Purchase.of(Offer.TNT);
            if (s.fireballs < 2 && afford(s, Offer.FIRE_CHARGE)) return Purchase.of(Offer.FIRE_CHARGE);
        }
        // 6. кирка (для эндерняка) — всем, кто ломает защиту
        if (s.pickTier < 2 && s.role != BotRole.DEFENDER && afford(s, Offer.PICKAXE, s.pickTier))
            return Purchase.of(Offer.PICKAXE);
        // 7. железная броня и меч на золото
        if (s.armorTier < 2 && afford(s, Offer.IRON_ARMOR)) return Purchase.of(Offer.IRON_ARMOR);
        if (s.swordTier < 2 && afford(s, Offer.IRON_SWORD)) return Purchase.of(Offer.IRON_SWORD);
        // 7б. каждому — один огненный шар (сбить с моста) и один динамит под атаку
        if (s.fireballs < 1 && s.second > 150 && s.money(Currency.IRON) >= 60 && afford(s, Offer.FIRE_CHARGE))
            return Purchase.of(Offer.FIRE_CHARGE);
        if (s.tnt < 1 && s.role != BotRole.DEFENDER && s.enemyBedsAlive && s.money(Currency.GOLD) >= 8 && afford(s, Offer.TNT))
            return Purchase.of(Offer.TNT);
        // лук — не только охотнику: защитник отстреливает строящих мост, остальные — после брони
        if (s.bowTier < 1 && s.role != BotRole.RUSHER && s.armorTier >= 2 && s.money(Currency.GOLD) >= 16 && afford(s, Offer.BOW))
            return Purchase.of(Offer.BOW);
        if (s.bowTier >= 1 && s.arrows < 8 && afford(s, Offer.ARROWS)) return Purchase.of(Offer.ARROWS);
        // 8. охотнику — лук, стрелы, яблоки
        if (s.role == BotRole.HUNTER) {
            if (s.bowTier < 1 && afford(s, Offer.BOW)) return Purchase.of(Offer.BOW);
            if (s.bowTier >= 1 && s.arrows < 16 && afford(s, Offer.ARROWS)) return Purchase.of(Offer.ARROWS);
        }
        // 9. золотые яблоки всем (по 2)
        if (s.gapples < 2 && afford(s, Offer.GOLDEN_APPLE)) return Purchase.of(Offer.GOLDEN_APPLE);
        // 10. изумрудные покупки
        if (s.armorTier < 3 && afford(s, Offer.DIAMOND_ARMOR)) return Purchase.of(Offer.DIAMOND_ARMOR);
        if (s.swordTier < 3 && afford(s, Offer.DIAMOND_SWORD)) return Purchase.of(Offer.DIAMOND_SWORD);
        if (s.pearls < 1 && afford(s, Offer.ENDER_PEARL)) return Purchase.of(Offer.ENDER_PEARL);
        if (s.role == BotRole.DEFENDER && s.ownBedAlive && s.obsidian < 4 && afford(s, Offer.OBSIDIAN))
            return Purchase.of(Offer.OBSIDIAN);
        if (s.role == BotRole.HUNTER && s.potionsSpeed < 1 && afford(s, Offer.POTION_SPEED))
            return Purchase.of(Offer.POTION_SPEED);
        // 11. добрать шерсть до цели
        if (s.wool < woolGoal && afford(s, Offer.WOOL)) return Purchase.of(Offer.WOOL);
        // 12. «богатый» — тратит лишнее, как живой игрок, а не копит тысячи железа
        if (s.money(Currency.IRON) >= 100) {
            if (s.fireballs < 4 && afford(s, Offer.FIRE_CHARGE)) return Purchase.of(Offer.FIRE_CHARGE);
            if (s.endStone < 24 && afford(s, Offer.END_STONE)) return Purchase.of(Offer.END_STONE);
            if (s.wool < 64 && afford(s, Offer.WOOL)) return Purchase.of(Offer.WOOL);
            if (!s.shears && afford(s, Offer.SHEARS)) return Purchase.of(Offer.SHEARS);
            if (s.pickTier < 3 && afford(s, Offer.PICKAXE, s.pickTier)) return Purchase.of(Offer.PICKAXE);
        }
        if (s.money(Currency.GOLD) >= 20) {
            if (s.gapples < 4 && afford(s, Offer.GOLDEN_APPLE)) return Purchase.of(Offer.GOLDEN_APPLE);
            if (s.tnt < 3 && afford(s, Offer.TNT)) return Purchase.of(Offer.TNT);
            if (s.bowTier < 2 && afford(s, Offer.BOW_POWER)) return Purchase.of(Offer.BOW_POWER);
            if (s.bowTier >= 1 && s.arrows < 24 && afford(s, Offer.ARROWS)) return Purchase.of(Offer.ARROWS);
            if (s.pickTier < 4 && afford(s, Offer.PICKAXE, s.pickTier)) return Purchase.of(Offer.PICKAXE);
        }
        return null;
    }

    /** Командное улучшение, которое стоит купить на алмазы (или null). */
    public static Purchase nextUpgrade(BotState s) {
        Upgrade[] order = switch (s.role) {
            case DEFENDER -> new Upgrade[]{Upgrade.TRAP, Upgrade.PROTECTION, Upgrade.HEAL_POOL, Upgrade.SHARPNESS, Upgrade.FORGE, Upgrade.HASTE};
            case ECONOMIST -> new Upgrade[]{Upgrade.FORGE, Upgrade.SHARPNESS, Upgrade.PROTECTION, Upgrade.TRAP, Upgrade.HEAL_POOL, Upgrade.HASTE};
            default -> new Upgrade[]{Upgrade.SHARPNESS, Upgrade.PROTECTION, Upgrade.FORGE, Upgrade.HASTE, Upgrade.TRAP, Upgrade.HEAL_POOL};
        };
        for (Upgrade u : order) {
            // ловушку держим одну в очереди, пока кровать жива; после потери кровати она бесполезна
            if (u == Upgrade.TRAP && (!s.ownBedAlive || s.level(u) >= 1)) continue;
            if (u == Upgrade.HEAL_POOL && !s.ownBedAlive) continue;
            int price = u.priceFor(s.level(u));
            if (price > 0 && s.canAfford(Currency.DIAMOND, price)) return Purchase.of(u);
        }
        return null;
    }

    private static boolean afford(BotState s, Offer o) {
        return s.canAfford(o.currency, o.basePrice);
    }

    private static boolean afford(BotState s, Offer o, int toolTier) {
        return toolTier < Offer.MAX_TOOL_TIER && s.canAfford(o.currencyFor(toolTier), o.priceFor(toolTier));
    }
}
