package com.example.miniconsole.movers;

/**
 * Модели для «Котик-Кафе» и «Котика Курьера»: зверята (котик, собачка, зайка, мишка, енот) по частям — как медвежата,
 * плюс одёжка (фартук, шлем, рюкзак, берет), еда и посуда, мебель кафе, самокат и машинки. Всё — коробки.
 */
final class KArt {
    private KArt() {
    }

    static final int BEAR = 0;
    static final int CAT = 1;
    static final int DOG = 2;
    static final int BUNNY = 3;
    static final int RACCOON = 4;

    // окрасы: основной, светлый, лапы, уши внутри
    static final int[][] CAT_FUR = {
            {0xF4A04A, 0xFFE4C4, 0xF4A04A, 0xF7B8A8},   // рыжий
            {0x9A96A6, 0xE6E2EC, 0x9A96A6, 0xF0B8C4},   // серый
            {0x3A3440, 0x8C8494, 0x3A3440, 0xD89AAE},   // чёрный
            {0xF6F2EC, 0xFFFFFF, 0xF6F2EC, 0xF5B8C4},   // белый
            {0xF2D9B0, 0xFFF4E2, 0xC98B4E, 0xF5B8C4}};  // кремовый
    static final int[][] DOG_FUR = {
            {0xD9A46A, 0xFFF0DC, 0xB07A48, 0x8A5A3B},
            {0xF4F0EA, 0xFFFFFF, 0xC9B8A6, 0xB08A70},
            {0x6E5240, 0xD9B79A, 0x5A4232, 0x4A3428}};
    static final int[][] BUNNY_FUR = {
            {0xF6F2EC, 0xFFFFFF, 0xF6F2EC, 0xF5B0C0},
            {0xC9A688, 0xF2E2D0, 0xC9A688, 0xF0B8B0},
            {0xB8B0C4, 0xEEE8F4, 0xB8B0C4, 0xF2B8C8}};
    static final int[] RACCOON_FUR = {0x8C8A94, 0xE0DCE4, 0x4A4650, 0x4A4650};

    /** Одёжка поверх: биты. */
    static final int APRON = 1;
    static final int HELMET = 2;
    static final int BACKPACK = 4;
    static final int BERET = 8;
    static final int BOWTIE = 16;
    /** Шарфик цвета игрока (в «Тайне особняка» — чтобы издалека и со спины было видно, кто это). */
    static final int SCARF = 32;

    /**
     * Зверёк по частям (как {@link MArt#bear}): 0 тело (с хвостом и одёжкой), 1 голова (уши, мордочка, шапка),
     * 2–3 руки, 4–5 ноги. hat — шапка из {@link MArt#HAT_NAME} (0 — нет).
     */
    static MMesh[] animal(int species, int[] fur, int hat, int wear, int wearCol) {
        int main = fur[0];
        int light = fur[1];
        int limb = fur[2];
        int ear = fur[3];
        MMesh body = new MMesh();
        body.box(-0.22F, 0.18F, -0.17F, 0.22F, 0.6F, 0.17F, main, 0);
        body.box(-0.14F, 0.24F, 0.16F, 0.14F, 0.5F, 0.19F, light, 0);
        switch (species) {
            case CAT -> {
                // длинный хвост трубой
                body.box(-0.04F, 0.24F, -0.34F, 0.04F, 0.32F, -0.16F, main, 0);
                body.box(-0.04F, 0.3F, -0.42F, 0.04F, 0.6F, -0.34F, main, 0);
                body.box(-0.045F, 0.56F, -0.43F, 0.045F, 0.66F, -0.33F, light, 0);
            }
            case DOG -> body.box(-0.04F, 0.42F, -0.3F, 0.04F, 0.5F, -0.16F, main, 0);
            case BUNNY -> body.box(-0.08F, 0.26F, -0.26F, 0.08F, 0.4F, -0.16F, 0xFFFFFF, 0);
            case RACCOON -> {
                for (int i = 0; i < 4; i++) {
                    int c = i % 2 == 0 ? main : limb;
                    body.box(-0.08F, 0.22F + i * 0.06F, -0.24F - i * 0.07F, 0.08F, 0.3F + i * 0.06F, -0.16F - i * 0.07F, c, 0);
                }
            }
            default -> body.box(-0.06F, 0.3F, -0.25F, 0.06F, 0.4F, -0.17F, light, 0);
        }
        if ((wear & APRON) != 0) {
            body.box(-0.16F, 0.2F, 0.17F, 0.16F, 0.52F, 0.205F, wearCol, 0);
            body.box(-0.08F, 0.3F, 0.2F, 0.08F, 0.38F, 0.21F, MArt.mixc(wearCol, 0xFFFFFF, 0.45F), 0);
            body.box(-0.225F, 0.5F, -0.18F, 0.225F, 0.53F, 0.18F, wearCol, 0);
        }
        if ((wear & BACKPACK) != 0) {
            body.box(-0.17F, 0.24F, -0.36F, 0.17F, 0.6F, -0.17F, wearCol, 0);
            body.box(-0.12F, 0.32F, -0.375F, 0.12F, 0.44F, -0.36F, 0xFFFFFF, 0);
            body.box(-0.18F, 0.55F, -0.37F, 0.18F, 0.6F, -0.17F, MArt.mixc(wearCol, 0, 0.2F), 0);
        }
        if ((wear & SCARF) != 0) {
            int dark = MArt.mixc(wearCol, 0, 0.25F);
            body.box(-0.235F, 0.52F, -0.185F, 0.235F, 0.61F, 0.185F, wearCol, 0);
            body.box(-0.24F, 0.555F, -0.19F, 0.24F, 0.57F, 0.19F, dark, 0);
            // хвостики шарфа на спине
            body.box(0.03F, 0.34F, -0.215F, 0.11F, 0.56F, -0.185F, wearCol, 0);
            body.box(0.035F, 0.34F, -0.22F, 0.105F, 0.37F, -0.21F, dark, 0);
        }
        if ((wear & BOWTIE) != 0) {
            body.box(-0.09F, 0.53F, 0.17F, 0.09F, 0.59F, 0.2F, 0xD9534F, 0);
        }
        body.finish();

        MMesh head = new MMesh();
        head.box(-0.23F, 0.0F, -0.2F, 0.23F, 0.38F, 0.21F, main, 0);
        float snoutZ = species == DOG ? 0.33F : 0.28F;
        head.box(-0.1F, 0.05F, 0.2F, 0.1F, 0.17F, snoutZ, light, 0);
        head.box(-0.04F, 0.13F, snoutZ - 0.01F, 0.04F, 0.19F, snoutZ + 0.015F, species == CAT || species == BUNNY ? 0xF08AA0 : MArt.DARK, 0);
        // глазки
        head.box(-0.15F, 0.19F, 0.205F, -0.09F, 0.27F, 0.222F, MArt.DARK, 0);
        head.box(0.09F, 0.19F, 0.205F, 0.15F, 0.27F, 0.222F, MArt.DARK, 0);
        head.box(-0.13F, 0.245F, 0.221F, -0.11F, 0.265F, 0.226F, 0xFFFFFF, 0);
        head.box(0.11F, 0.245F, 0.221F, 0.13F, 0.265F, 0.226F, 0xFFFFFF, 0);
        head.box(-0.21F, 0.08F, 0.205F, -0.15F, 0.12F, 0.215F, 0xEC9AA8, 0);
        head.box(0.15F, 0.08F, 0.205F, 0.21F, 0.12F, 0.215F, 0xEC9AA8, 0);
        switch (species) {
            case CAT -> {
                // треугольные ушки ступеньками и усики
                for (int s = -1; s <= 1; s += 2) {
                    float cx = s * 0.15F;
                    head.box(cx - 0.08F, 0.36F, -0.04F, cx + 0.08F, 0.44F, 0.05F, main, 0);
                    head.box(cx - 0.05F, 0.44F, -0.03F, cx + 0.05F, 0.5F, 0.04F, main, 0);
                    head.box(cx - 0.025F, 0.5F, -0.02F, cx + 0.025F, 0.54F, 0.03F, main, 0);
                    head.box(cx - 0.045F, 0.38F, 0.05F, cx + 0.045F, 0.46F, 0.06F, ear, 0);
                    head.box(s * 0.11F - 0.07F, 0.11F, 0.27F, s * 0.11F + 0.07F, 0.12F, 0.285F, 0x5A5060, 0);
                }
            }
            case DOG -> {
                for (int s = -1; s <= 1; s += 2) {
                    head.box(s * 0.23F - 0.05F, 0.08F, -0.08F, s * 0.23F + 0.05F, 0.36F, 0.06F, limb, 0);
                }
            }
            case BUNNY -> {
                for (int s = -1; s <= 1; s += 2) {
                    head.box(s * 0.1F - 0.05F, 0.36F, -0.04F, s * 0.1F + 0.05F, 0.74F, 0.04F, main, 0);
                    head.box(s * 0.1F - 0.03F, 0.4F, 0.04F, s * 0.1F + 0.03F, 0.7F, 0.05F, ear, 0);
                }
            }
            case RACCOON -> {
                head.box(-0.235F, 0.17F, 0.19F, 0.235F, 0.29F, 0.212F, limb, 0);
                head.box(-0.135F, 0.22F, 0.212F, -0.105F, 0.25F, 0.224F, 0xFFFFFF, 0);
                head.box(0.105F, 0.22F, 0.212F, 0.135F, 0.25F, 0.224F, 0xFFFFFF, 0);
                for (int s = -1; s <= 1; s += 2) {
                    head.box(s * 0.16F - 0.06F, 0.34F, -0.04F, s * 0.16F + 0.06F, 0.46F, 0.05F, main, 0);
                    head.box(s * 0.16F - 0.035F, 0.36F, 0.05F, s * 0.16F + 0.035F, 0.43F, 0.06F, limb, 0);
                }
            }
            default -> {
                for (int s = -1; s <= 1; s += 2) {
                    head.box(s * 0.19F - 0.07F, 0.32F, -0.05F, s * 0.19F + 0.07F, 0.46F, 0.06F, main, 0);
                    head.box(s * 0.19F - 0.04F, 0.35F, 0.06F, s * 0.19F + 0.04F, 0.43F, 0.07F, ear, 0);
                }
            }
        }
        if ((wear & HELMET) != 0) {
            head.box(-0.25F, 0.3F, -0.22F, 0.25F, 0.46F, 0.23F, wearCol, 0);
            head.box(-0.19F, 0.46F, -0.17F, 0.19F, 0.52F, 0.18F, wearCol, 0);
            head.box(-0.25F, 0.3F, 0.22F, 0.25F, 0.34F, 0.32F, MArt.mixc(wearCol, 0, 0.15F), 0);
            head.box(-0.03F, 0.46F, -0.18F, 0.03F, 0.53F, 0.19F, 0xFFFFFF, 0);
        } else if ((wear & BERET) != 0) {
            head.box(-0.24F, 0.36F, -0.2F, 0.22F, 0.44F, 0.2F, wearCol, 0);
            head.box(-0.02F, 0.44F, -0.02F, 0.02F, 0.49F, 0.02F, wearCol, 0);
            head.box(0.07F, 0.18F, 0.222F, 0.17F, 0.28F, 0.232F, 0xE8C26A, 0);
            head.box(0.09F, 0.2F, 0.232F, 0.15F, 0.26F, 0.236F, 0xCFE6F6, 0);
        } else {
            MArt.hat(head, hat);
        }
        head.finish();

        MMesh[] arms = new MMesh[2];
        MMesh[] legs = new MMesh[2];
        for (int i = 0; i < 2; i++) {
            MMesh a = new MMesh();
            a.box(-0.06F, -0.28F, -0.065F, 0.06F, 0.03F, 0.065F, limb, 0);
            a.box(-0.055F, -0.29F, -0.06F, 0.055F, -0.23F, 0.06F, light, 0);
            a.finish();
            arms[i] = a;
            MMesh l = new MMesh();
            l.box(-0.08F, -0.24F, -0.085F, 0.08F, 0.0F, 0.1F, limb, 0);
            l.box(-0.065F, -0.22F, 0.1F, 0.065F, -0.13F, 0.11F, light, 0);
            l.finish();
            legs[i] = l;
        }
        return new MMesh[]{body, head, arms[0], arms[1], legs[0], legs[1]};
    }

    static int[] furOf(int species, int v) {
        return switch (species) {
            case CAT -> CAT_FUR[Math.floorMod(v, CAT_FUR.length)];
            case DOG -> DOG_FUR[Math.floorMod(v, DOG_FUR.length)];
            case BUNNY -> BUNNY_FUR[Math.floorMod(v, BUNNY_FUR.length)];
            case RACCOON -> RACCOON_FUR;
            default -> MArt.FUR[Math.floorMod(v, MArt.FUR.length)];
        };
    }

    // ------------------------------------------------------------------ еда и посуда (кафе)
    static final int F_MILK = 0;
    static final int F_COFFEE = 1;
    static final int F_LATTE = 2;
    static final int F_BUN = 3;
    static final int F_PIE = 4;
    static final int F_ICE = 5;
    static final int F_CAKE = 6;
    static final int F_DISHES = 7;
    static final int F_BURNT = 8;
    static final int FOODS = 9;

    static MMesh food(int f, boolean gold) {
        MMesh m = new MMesh();
        int cup = 0xFFFFFF;
        switch (f) {
            case F_MILK -> {
                m.box(-0.07F, 0, -0.07F, 0.07F, 0.2F, 0.07F, 0xE6F2FA, 0);
                m.box(-0.06F, 0.02F, -0.06F, 0.06F, 0.17F, 0.06F, 0xFFFFFF, 0);
            }
            case F_COFFEE, F_LATTE -> {
                m.box(-0.08F, 0, -0.08F, 0.08F, 0.13F, 0.08F, cup, 0);
                m.box(-0.065F, 0.13F, -0.065F, 0.065F, 0.135F, 0.065F, f == F_LATTE ? 0xF2E2C8 : 0x6A4230, 0);
                if (f == F_LATTE) {
                    m.box(-0.03F, 0.135F, -0.02F, 0.03F, 0.14F, 0.03F, 0xFFFFFF, 0);
                }
                m.box(0.08F, 0.03F, -0.015F, 0.12F, 0.1F, 0.015F, cup, 0);
                m.box(-0.12F, -0.01F, -0.12F, 0.12F, 0.0F, 0.12F, cup, 0);
            }
            case F_BUN -> {
                m.box(-0.11F, 0, -0.09F, 0.11F, 0.09F, 0.09F, 0xE3A65F, 0);
                m.box(-0.08F, 0.09F, -0.06F, 0.08F, 0.12F, 0.06F, 0xF0C07A, 0);
                m.box(-0.13F, -0.01F, -0.13F, 0.13F, 0.0F, 0.13F, 0xFFFFFF, 0);
            }
            case F_PIE -> {
                m.box(-0.13F, 0, -0.11F, 0.13F, 0.07F, 0.11F, 0xD99556, 0);
                m.box(-0.1F, 0.07F, -0.08F, 0.1F, 0.085F, 0.08F, 0xC07840, 0);
                m.box(-0.05F, 0.085F, -0.02F, 0.06F, 0.1F, 0.02F, 0x9FB8D0, 0);
                m.box(-0.15F, -0.01F, -0.14F, 0.15F, 0.0F, 0.14F, 0xFFFFFF, 0);
            }
            case F_ICE -> {
                m.box(-0.04F, 0, -0.04F, 0.04F, 0.14F, 0.04F, 0xE0B074, 0);
                m.box(-0.07F, 0.14F, -0.07F, 0.07F, 0.24F, 0.07F, 0xF6B8D0, 0);
                m.box(-0.02F, 0.24F, -0.02F, 0.02F, 0.27F, 0.02F, 0xE2554F, 0);
            }
            case F_CAKE -> {
                m.box(-0.12F, 0, -0.1F, 0.12F, 0.08F, 0.1F, 0xF8E4C8, 0);
                m.box(-0.12F, 0.08F, -0.1F, 0.12F, 0.12F, 0.1F, 0xF5A3C4, 0);
                m.box(-0.12F, 0.12F, -0.1F, 0.12F, 0.18F, 0.1F, 0xF8E4C8, 0);
                m.box(-0.025F, 0.18F, -0.025F, 0.025F, 0.23F, 0.025F, 0xE2554F, 0);
                m.box(-0.15F, -0.01F, -0.13F, 0.15F, 0.0F, 0.13F, 0xFFFFFF, 0);
            }
            case F_DISHES -> {
                for (int i = 0; i < 3; i++) {
                    m.box(-0.13F + i * 0.01F, i * 0.035F, -0.13F, 0.13F + i * 0.01F, i * 0.035F + 0.025F, 0.13F, 0xF2F0F6, 0);
                }
                m.box(-0.06F, 0.1F, -0.02F, 0.03F, 0.12F, 0.04F, 0xD9C2A0, 0);
            }
            default -> {
                m.box(-0.1F, 0, -0.08F, 0.1F, 0.09F, 0.08F, 0x3A3034, 0);
                m.box(-0.06F, 0.09F, -0.05F, 0.05F, 0.12F, 0.05F, 0x2A2224, 0);
                m.box(-0.13F, -0.01F, -0.13F, 0.13F, 0.0F, 0.13F, 0xFFFFFF, 0);
            }
        }
        if (gold) {
            m.box(-0.02F, 0.3F, -0.02F, 0.02F, 0.34F, 0.02F, 0xFFE27A, 0);
        }
        m.finish();
        return m;
    }

    // ------------------------------------------------------------------ транспорт (курьер)
    /** Самокат: дека, колёса, руль, фара. Длина по +z (вперёд). */
    static MMesh scooter(int col) {
        MMesh m = new MMesh();
        m.box(-0.18F, 0.16F, -0.55F, 0.18F, 0.26F, 0.5F, col, 0);
        m.box(-0.2F, 0.26F, -0.5F, 0.2F, 0.32F, 0.05F, MArt.mixc(col, 0xFFFFFF, 0.25F), 0);
        m.box(-0.06F, 0.26F, 0.38F, 0.06F, 1.0F, 0.48F, 0x5A5870, 0);
        m.box(-0.3F, 0.95F, 0.36F, 0.3F, 1.02F, 0.46F, 0x3A3848, 0);
        m.box(-0.08F, 0.7F, 0.47F, 0.08F, 0.82F, 0.53F, 0xFFF1B8, 0);
        for (float z : new float[]{-0.45F, 0.42F}) {
            m.box(-0.1F, 0.0F, z - 0.17F, 0.1F, 0.32F, z + 0.17F, 0x2E2A32, 0);
            m.box(-0.11F, 0.1F, z - 0.07F, 0.11F, 0.22F, z + 0.07F, 0xB9B4C2, 0);
        }
        m.box(-0.22F, 0.32F, -0.62F, 0.22F, 0.36F, -0.45F, 0xE2554F, 0);
        m.finish();
        return m;
    }

    /** Машинка-«коробочка»: длина 3 м по +z. */
    static MMesh car(int col) {
        MMesh m = new MMesh();
        m.box(-0.85F, 0.3F, -1.5F, 0.85F, 0.95F, 1.5F, col, 0);
        m.box(-0.78F, 0.95F, -0.9F, 0.78F, 1.55F, 0.7F, MArt.mixc(col, 0xFFFFFF, 0.18F), 0);
        m.box(-0.79F, 1.05F, -0.8F, 0.79F, 1.45F, 0.6F, 0xA8D4F0, 0);
        m.box(-0.6F, 1.05F, 0.69F, 0.6F, 1.45F, 0.71F, 0xA8D4F0, 0);
        m.box(-0.6F, 1.05F, -0.91F, 0.6F, 1.45F, -0.89F, 0xA8D4F0, 0);
        for (float x : new float[]{-0.86F, 0.62F}) {
            for (float z : new float[]{-1.0F, 0.95F}) {
                m.box(x, 0.0F, z - 0.3F, x + 0.24F, 0.55F, z + 0.3F, 0x2E2A32, 0);
            }
        }
        m.box(-0.7F, 0.6F, 1.5F, -0.4F, 0.8F, 1.52F, 0xFFF3C0, 0);
        m.box(0.4F, 0.6F, 1.5F, 0.7F, 0.8F, 1.52F, 0xFFF3C0, 0);
        m.box(-0.7F, 0.6F, -1.52F, -0.4F, 0.8F, -1.5F, 0xE2554F, 0);
        m.box(0.4F, 0.6F, -1.52F, 0.7F, 0.8F, -1.5F, 0xE2554F, 0);
        m.finish();
        return m;
    }

    /** Посылка на багажнике: тип задаёт вид (обычная, пицца, торт, огромная, срочная). */
    static MMesh parcel(int type) {
        MMesh m = new MMesh();
        switch (type) {
            case 1 -> {
                m.box(-0.22F, 0, -0.22F, 0.22F, 0.07F, 0.22F, 0xE8C9A0, 0);
                m.box(-0.12F, 0.07F, -0.12F, 0.12F, 0.075F, 0.12F, 0xE2554F, 0);
            }
            case 2 -> {
                m.box(-0.17F, 0, -0.17F, 0.17F, 0.28F, 0.17F, 0xF6E6F0, 0);
                m.box(-0.18F, 0.12F, -0.18F, 0.18F, 0.16F, 0.18F, 0xF08AB4, 0);
            }
            case 3 -> {
                m.box(-0.3F, 0, -0.28F, 0.3F, 0.5F, 0.28F, 0xC9A16B, 0);
                m.box(-0.31F, 0.47F, -0.06F, 0.31F, 0.51F, 0.06F, 0xE6CF9B, 0);
            }
            case 4 -> {
                m.box(-0.18F, 0, -0.16F, 0.18F, 0.24F, 0.16F, 0xF7D774, 0);
                m.box(-0.05F, 0.05F, 0.159F, 0.05F, 0.19F, 0.17F, 0xE2554F, 0);
            }
            default -> {
                m.box(-0.2F, 0, -0.18F, 0.2F, 0.28F, 0.18F, 0xC9A16B, 0);
                m.box(-0.21F, 0.25F, -0.05F, 0.21F, 0.29F, 0.05F, 0xE6CF9B, 0);
            }
        }
        m.finish();
        return m;
    }
}
