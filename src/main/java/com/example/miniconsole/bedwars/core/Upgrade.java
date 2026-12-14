package com.example.miniconsole.bedwars.core;

/** Командные улучшения. Платятся алмазами. */
public enum Upgrade {
    SHARPNESS("Острота", "Острота I на мечах всей команды", new int[]{8}),
    PROTECTION("Защита", "Защита на броне всей команды", new int[]{5, 10, 20, 30}),
    HASTE("Спешка", "Постоянная Спешка для всей команды", new int[]{4, 6}),
    FORGE("Кузница", "I: +50%  II: +100%  III: изумруды на базе  IV: +200%", new int[]{4, 8, 12, 16}),
    HEAL_POOL("Лечебный источник", "Регенерация I на своей базе", new int[]{3}),
    TRAP("Ловушка", "Слепота и замедление для врага у кровати (очередь до 3)", new int[]{1, 2, 4});

    public final String title;
    public final String description;
    private final int[] prices;

    Upgrade(String title, String description, int[] prices) {
        this.title = title;
        this.description = description;
        this.prices = prices;
    }

    public int maxLevel() {
        return prices.length;
    }

    /**
     * Цена следующей покупки. Для ловушки "level" — сколько ловушек уже в очереди.
     * Возвращает -1, если улучшение уже максимальное.
     */
    public int priceFor(int currentLevel) {
        return currentLevel >= prices.length ? -1 : prices[currentLevel];
    }

    public static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> String.valueOf(n);
        };
    }
}
