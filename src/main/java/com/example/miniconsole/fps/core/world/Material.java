package com.example.miniconsole.fps.core.world;

/**
 * Материал поверхности. {@code shader} — номер процедурного узора во фрагментном шейдере
 * (песок, плитка, кладка, штукатурка, доски...), {@code step} — звук шагов, {@code pen} — насколько
 * легко прострелить (0 — никак, 1 — как воздух).
 */
public enum Material {
    SAND(0xE3C28F, 1, Step.SAND, 0f),
    SAND_DARK(0xC9A271, 1, Step.SAND, 0f),
    TILE(0xD8BFA0, 2, Step.STONE, 0f),
    PAVING(0xCDB18A, 2, Step.STONE, 0f),
    BLOCK(0xE0C49A, 3, Step.STONE, 0f),
    PLASTER(0xEBD3AE, 4, Step.STONE, 0f),
    PLASTER_WARM(0xE8BE92, 4, Step.STONE, 0f),
    PLASTER_PINK(0xE7B7A0, 4, Step.STONE, 0f),
    PLASTER_WHITE(0xF2E6D2, 4, Step.STONE, 0f),
    WOOD(0xA9774A, 5, Step.WOOD, 0.55f),
    WOOD_DARK(0x7A5233, 5, Step.WOOD, 0.45f),
    CRATE(0xB88752, 5, Step.WOOD, 0.6f),
    METAL(0x8C9AA3, 6, Step.METAL, 0.25f),
    METAL_DARK(0x5B6670, 6, Step.METAL, 0.2f),
    FABRIC(0xD9584A, 7, Step.CARPET, 1f),
    CARPET(0xB0463E, 7, Step.CARPET, 0f),
    FOLIAGE(0x6FA24B, 8, Step.SAND, 1f),
    TRUNK(0x8B6A48, 5, Step.WOOD, 0.3f),
    ROOF(0xC56E4E, 9, Step.STONE, 0f),
    WATER(0x5FB6C9, 10, Step.SAND, 1f),
    GLASS(0x3D4A57, 11, Step.STONE, 0.8f),
    LAMP(0xFFE2A0, 12, Step.METAL, 0f),
    ROCK(0xC79B6E, 13, Step.STONE, 0f),
    SKY(0xA7D3F0, 0, Step.SAND, 1f),
    PAINT(0xFFFFFF, 0, Step.STONE, 0f);

    public enum Step { SAND, STONE, WOOD, METAL, CARPET }

    public final int color;
    public final int shader;
    public final Step step;
    public final float pen;

    Material(int color, int shader, Step step, float pen) {
        this.color = color;
        this.shader = shader;
        this.step = step;
        this.pen = pen;
    }
}
