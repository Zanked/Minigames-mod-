package com.example.miniconsole.bedwars.core;

/**
 * Всё, что продаётся в магазине. Только ванильные предметы.
 * Цены — классика серверного BedWars 4x4.
 */
public enum Offer {
    // ---- блоки
    WOOL(Category.BLOCKS, Currency.IRON, 4, 16, "Шерсть"),
    PLANKS(Category.BLOCKS, Currency.GOLD, 4, 16, "Дубовые доски"),
    END_STONE(Category.BLOCKS, Currency.IRON, 24, 12, "Эндерняк"),
    GLASS(Category.BLOCKS, Currency.IRON, 12, 4, "Стекло (взрывоустойчивое)"),
    OBSIDIAN(Category.BLOCKS, Currency.EMERALD, 4, 4, "Обсидиан"),
    LADDER(Category.BLOCKS, Currency.IRON, 4, 8, "Лестница"),
    // ---- ближний бой
    STONE_SWORD(Category.MELEE, Currency.IRON, 10, 1, "Каменный меч"),
    IRON_SWORD(Category.MELEE, Currency.GOLD, 7, 1, "Железный меч"),
    DIAMOND_SWORD(Category.MELEE, Currency.EMERALD, 4, 1, "Алмазный меч"),
    // ---- дальний бой
    BOW(Category.RANGED, Currency.GOLD, 12, 1, "Лук"),
    BOW_POWER(Category.RANGED, Currency.GOLD, 20, 1, "Лук (Сила I)"),
    BOW_FLAME(Category.RANGED, Currency.GOLD, 24, 1, "Лук (Горящая стрела)"),
    ARROWS(Category.RANGED, Currency.GOLD, 2, 8, "Стрелы"),
    // ---- броня (навсегда)
    CHAIN_ARMOR(Category.ARMOR, Currency.IRON, 24, 1, "Кольчужная броня"),
    IRON_ARMOR(Category.ARMOR, Currency.GOLD, 12, 1, "Железная броня"),
    DIAMOND_ARMOR(Category.ARMOR, Currency.EMERALD, 6, 1, "Алмазная броня"),
    // ---- инструменты (кирка и топор улучшаются по уровням)
    PICKAXE(Category.TOOLS, Currency.IRON, 10, 1, "Кирка"),
    AXE(Category.TOOLS, Currency.IRON, 10, 1, "Топор"),
    SHEARS(Category.TOOLS, Currency.IRON, 20, 1, "Ножницы"),
    // ---- полезное
    TNT(Category.UTILITY, Currency.GOLD, 4, 1, "Динамит"),
    FIRE_CHARGE(Category.UTILITY, Currency.IRON, 40, 1, "Огненный шар"),
    GOLDEN_APPLE(Category.UTILITY, Currency.GOLD, 3, 1, "Золотое яблоко"),
    ENDER_PEARL(Category.UTILITY, Currency.EMERALD, 4, 1, "Эндер-жемчуг"),
    WATER_BUCKET(Category.UTILITY, Currency.GOLD, 3, 1, "Ведро воды"),
    TRACKER(Category.UTILITY, Currency.EMERALD, 2, 1, "Компас-трекер"),
    // ---- зелья
    POTION_SPEED(Category.POTIONS, Currency.EMERALD, 1, 1, "Скорость II (45 с)"),
    POTION_JUMP(Category.POTIONS, Currency.EMERALD, 1, 1, "Прыгучесть V (45 с)"),
    POTION_INVIS(Category.POTIONS, Currency.EMERALD, 2, 1, "Невидимость (30 с)"),
    POTION_SLOW_FALL(Category.POTIONS, Currency.EMERALD, 1, 1, "Плавное падение (30 с)");

    public enum Category {
        BLOCKS("Блоки"), MELEE("Мечи"), RANGED("Луки"), ARMOR("Броня"),
        TOOLS("Инструменты"), UTILITY("Полезное"), POTIONS("Зелья");

        public final String title;

        Category(String title) { this.title = title; }
    }

    public final Category category;
    public final Currency currency;
    public final int basePrice;
    public final int amount;
    public final String title;

    Offer(Category category, Currency currency, int basePrice, int amount, String title) {
        this.category = category;
        this.currency = currency;
        this.basePrice = basePrice;
        this.amount = amount;
        this.title = title;
    }

    public boolean isTiered() {
        return this == PICKAXE || this == AXE;
    }

    /** Цена инструмента следующего уровня: 1 дерево, 2 камень, 3 железо, 4 алмаз. */
    public static Currency toolCurrency(int nextTier) {
        return nextTier >= 3 ? Currency.GOLD : Currency.IRON;
    }

    public static int toolPrice(int nextTier) {
        return switch (nextTier) {
            case 1, 2 -> 10;
            case 3 -> 3;
            default -> 6;
        };
    }

    public static final int MAX_TOOL_TIER = 4;

    /** Валюта для покупки с учётом текущего уровня инструмента. */
    public Currency currencyFor(int currentToolTier) {
        return isTiered() ? toolCurrency(currentToolTier + 1) : currency;
    }

    public int priceFor(int currentToolTier) {
        return isTiered() ? toolPrice(currentToolTier + 1) : basePrice;
    }
}
