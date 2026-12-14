package com.example.miniconsole.bedwars.core;

/** Ресурсы BedWars (это обычные ванильные предметы: железо, золото, алмаз, изумруд). */
public enum Currency {
    IRON("железа", "§f"),
    GOLD("золота", "§6"),
    DIAMOND("алмазов", "§b"),
    EMERALD("изумрудов", "§2");

    public final String genitive;
    public final String color;

    Currency(String genitive, String color) {
        this.genitive = genitive;
        this.color = color;
    }

    /** «24 железа», «1 изумруд» — короткая подпись цены. */
    public String price(int amount) {
        return color + amount + " " + switch (this) {
            case IRON -> "жел.";
            case GOLD -> "зол.";
            case DIAMOND -> "алм.";
            case EMERALD -> "изум.";
        };
    }
}
