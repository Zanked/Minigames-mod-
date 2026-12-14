package com.example.miniconsole.fps.core.anim;

/** Виды зверьков и их расцветки (косметика, без игровых преимуществ). */
public enum Species {
    CAT("Кот", "Cat", new int[][]{{0xF0A04B, 0xFFF3E0, 0xE07B2E}, {0x8E8E96, 0xF2F2F2, 0x5E5E66}, {0x3A3A40, 0xF2F2F2, 0x26262B}, {0xF4E3C9, 0xFFFFFF, 0xD9B994}}),
    FOX("Лиса", "Fox", new int[][]{{0xE2672E, 0xFFF4E6, 0x2E2522}, {0xC9C9CF, 0xFFFFFF, 0x55555E}, {0x8A4B2E, 0xF6E6D0, 0x2E2522}, {0xF1B356, 0xFFF4E6, 0x704020}}),
    RABBIT("Заяц", "Rabbit", new int[][]{{0xE9E1D6, 0xFFFFFF, 0xF2A7B8}, {0xA98361, 0xF0E2CF, 0xE89AAA}, {0x6E6A70, 0xE6E3E8, 0xE89AAA}, {0xF7D9C4, 0xFFFFFF, 0xF2A7B8}}),
    DOG("Пёс", "Dog", new int[][]{{0xC48A55, 0xF6E7D0, 0x6B4428}, {0xF1E6D2, 0xFFFFFF, 0x8C6A4A}, {0x3D3430, 0xC9A27A, 0x241D1A}, {0xE0B070, 0xFFF1D8, 0x7A5030}}),
    RACCOON("Енот", "Raccoon", new int[][]{{0x8C8A90, 0xEDEDED, 0x3A3A40}, {0xA08C78, 0xF0E6DA, 0x463A30}, {0x6E7480, 0xE6E8EC, 0x2C2F36}, {0xB4A89C, 0xF4EFE8, 0x4A4038}});

    public final String ru, en;
    /** Расцветки: основной мех, светлый (мордочка/живот), акцент (уши/полосы/кончик хвоста). */
    public final int[][] furs;

    Species(String ru, String en, int[][] furs) {
        this.ru = ru;
        this.en = en;
        this.furs = furs;
    }

    public String name(boolean ru) {
        return ru ? this.ru : en;
    }
}
