package com.example.miniconsole.movers;

import com.example.miniconsole.diner.Tr;

/** Модели low poly: медвежата по частям (для анимации), вещи, деревья и мелочи двора. Всё — коробки и пирамиды. */
final class MArt {
    private MArt() {
    }

    // ------------------------------------------------------------------ медвежата
    static final String[] FUR_NAME = {"Бурый", "Белый", "Медовый", "Шоколадный", "Панда", "Розовый", "Серый", "Мятный"};
    // основной, светлый (мордочка, живот), лапы, уши внутри
    static final int[][] FUR = {
            {0x8E5B3E, 0xDDB38E, 0x8E5B3E, 0xC48A6A},
            {0xF1EDE6, 0xFFFDF8, 0xE6DED4, 0xE9C3C3},
            {0xC98B4E, 0xF2D3A6, 0xC98B4E, 0xE6AE84},
            {0x5E3D2C, 0xB28768, 0x5E3D2C, 0x8E5F48},
            {0xF3F0EA, 0xFFFFFF, 0x2E2A2E, 0x2E2A2E},
            {0xE7A9BC, 0xF8DCE4, 0xE7A9BC, 0xF2C4D0},
            {0x8F8A93, 0xD1CAD1, 0x8F8A93, 0xB9AEB6},
            {0x98CFB4, 0xDDF2E6, 0x98CFB4, 0xC0E6D2}};
    static final String[] HAT_NAME = {"Без шапки", "Каска", "Кепка", "Шапочка", "Бантик", "Корона", "Наушники", "Цветочек",
            "Цилиндр"};
    /** Сколько звёзд нужно, чтобы открыть окраску / шапку. */
    static final int[] FUR_COST = {0, 0, 2, 4, 9, 6, 3, 11};
    static final int[] HAT_COST = {0, 0, 1, 3, 5, 12, 7, 2, 10};

    static String furName(int i) {
        return Tr.t(FUR_NAME[i]);
    }

    static String hatName(int i) {
        return Tr.t(HAT_NAME[i]);
    }

    static final int DARK = 0x2A1E1C;

    /** Части: 0 тело, 1 голова (со шляпой), 2 левая лапа, 3 правая лапа, 4 левая нога, 5 правая нога. */
    static MMesh[] bear(int fur, int hat) {
        int[] p = FUR[Math.floorMod(fur, FUR.length)];
        int main = p[0];
        int light = p[1];
        int limb = p[2];
        int ear = p[3];
        boolean panda = fur == 4;
        MMesh body = new MMesh();
        body.box(-0.23F, 0.18F, -0.18F, 0.23F, 0.62F, 0.18F, main, MTex.FUR);
        body.box(-0.15F, 0.25F, 0.17F, 0.15F, 0.52F, 0.2F, light, MTex.FUR);
        body.box(-0.06F, 0.3F, -0.25F, 0.06F, 0.4F, -0.17F, light, MTex.FUR);
        if (panda) {
            body.box(-0.235F, 0.5F, -0.185F, 0.235F, 0.62F, 0.185F, limb, MTex.FUR);
        }
        body.finish();

        MMesh head = new MMesh();
        head.box(-0.24F, 0.0F, -0.2F, 0.24F, 0.4F, 0.22F, main, MTex.FUR);
        head.box(-0.11F, 0.05F, 0.21F, 0.11F, 0.19F, 0.3F, light, MTex.FUR);
        head.box(-0.045F, 0.14F, 0.29F, 0.045F, 0.2F, 0.315F, DARK, 0);
        if (panda) {
            head.box(-0.18F, 0.17F, 0.215F, -0.07F, 0.29F, 0.228F, limb, 0);
            head.box(0.07F, 0.17F, 0.215F, 0.18F, 0.29F, 0.228F, limb, 0);
            head.box(-0.15F, 0.2F, 0.226F, -0.1F, 0.26F, 0.236F, 0xFFFFFF, 0);
            head.box(0.1F, 0.2F, 0.226F, 0.15F, 0.26F, 0.236F, 0xFFFFFF, 0);
        } else {
            head.box(-0.155F, 0.2F, 0.215F, -0.095F, 0.27F, 0.232F, DARK, 0);
            head.box(0.095F, 0.2F, 0.215F, 0.155F, 0.27F, 0.232F, DARK, 0);
            head.box(-0.135F, 0.245F, 0.231F, -0.115F, 0.265F, 0.236F, 0xFFFFFF, 0);
            head.box(0.115F, 0.245F, 0.231F, 0.135F, 0.265F, 0.236F, 0xFFFFFF, 0);
        }
        head.box(-0.215F, 0.09F, 0.215F, -0.15F, 0.13F, 0.225F, 0xEC9AA8, 0);
        head.box(0.15F, 0.09F, 0.215F, 0.215F, 0.13F, 0.225F, 0xEC9AA8, 0);
        // уши
        head.box(-0.27F, 0.32F, -0.05F, -0.13F, 0.48F, 0.06F, panda ? limb : main, MTex.FUR);
        head.box(0.13F, 0.32F, -0.05F, 0.27F, 0.48F, 0.06F, panda ? limb : main, MTex.FUR);
        head.box(-0.24F, 0.35F, 0.055F, -0.16F, 0.45F, 0.07F, ear, 0);
        head.box(0.16F, 0.35F, 0.055F, 0.24F, 0.45F, 0.07F, ear, 0);
        hat(head, hat);
        head.finish();

        MMesh[] arms = new MMesh[2];
        MMesh[] legs = new MMesh[2];
        for (int i = 0; i < 2; i++) {
            MMesh a = new MMesh();
            a.box(-0.065F, -0.3F, -0.07F, 0.065F, 0.03F, 0.07F, limb, MTex.FUR);
            a.box(-0.06F, -0.31F, -0.065F, 0.06F, -0.24F, 0.065F, panda ? limb : light, MTex.FUR);
            a.finish();
            arms[i] = a;
            MMesh l = new MMesh();
            l.box(-0.085F, -0.24F, -0.09F, 0.085F, 0.0F, 0.1F, limb, MTex.FUR);
            l.box(-0.07F, -0.22F, 0.1F, 0.07F, -0.12F, 0.11F, panda ? 0x5A5050 : light, 0);
            l.finish();
            legs[i] = l;
        }
        return new MMesh[]{body, head, arms[0], arms[1], legs[0], legs[1]};
    }

    static void hat(MMesh m, int hat) {
        switch (hat) {
            case 1 -> {   // каска грузчика
                m.box(-0.22F, 0.38F, -0.19F, 0.22F, 0.5F, 0.2F, 0xF2C94C, MTex.NOISE);
                m.box(-0.17F, 0.5F, -0.15F, 0.17F, 0.56F, 0.16F, 0xF2C94C, MTex.NOISE);
                m.box(-0.25F, 0.38F, 0.18F, 0.25F, 0.41F, 0.3F, 0xE8B83A, 0);
                m.box(-0.03F, 0.5F, -0.16F, 0.03F, 0.58F, 0.17F, 0xE0AE30, 0);
            }
            case 2 -> {   // кепка
                m.box(-0.21F, 0.38F, -0.19F, 0.21F, 0.5F, 0.19F, 0xD9534F, MTex.FABRIC);
                m.box(-0.18F, 0.38F, 0.18F, 0.18F, 0.41F, 0.36F, 0xC0403C, 0);
                m.box(-0.03F, 0.5F, -0.03F, 0.03F, 0.53F, 0.03F, 0xF2EEE8, 0);
            }
            case 3 -> {   // шапочка с помпоном
                m.box(-0.22F, 0.36F, -0.2F, 0.22F, 0.5F, 0.2F, 0x6C8FD9, MTex.FABRIC);
                m.box(-0.23F, 0.34F, -0.21F, 0.23F, 0.4F, 0.21F, 0xF2EEE8, MTex.FABRIC);
                m.box(-0.07F, 0.5F, -0.07F, 0.07F, 0.62F, 0.07F, 0xF2EEE8, MTex.FUR);
            }
            case 4 -> {   // бантик на ушке
                m.box(0.12F, 0.42F, 0.02F, 0.18F, 0.5F, 0.1F, 0xF08AB4, 0);
                m.box(0.18F, 0.38F, 0.03F, 0.32F, 0.54F, 0.09F, 0xF5A3C4, 0);
                m.box(0.02F, 0.38F, 0.03F, 0.12F, 0.54F, 0.09F, 0xF5A3C4, 0);
            }
            case 5 -> {   // корона
                m.box(-0.15F, 0.4F, -0.13F, 0.15F, 0.48F, 0.13F, 0xF2C94C, 0);
                for (int i = -1; i <= 1; i++) {
                    m.box(i * 0.1F - 0.03F, 0.48F, 0.1F, i * 0.1F + 0.03F, 0.56F, 0.135F, 0xF2C94C, 0);
                    m.box(i * 0.1F - 0.03F, 0.48F, -0.135F, i * 0.1F + 0.03F, 0.56F, -0.1F, 0xF2C94C, 0);
                }
                m.box(-0.025F, 0.42F, 0.13F, 0.025F, 0.46F, 0.14F, 0xE0567A, 0);
            }
            case 6 -> {   // наушники
                m.box(-0.2F, 0.4F, -0.03F, 0.2F, 0.45F, 0.03F, 0x3B3848, 0);
                m.box(-0.29F, 0.12F, -0.07F, -0.23F, 0.28F, 0.07F, 0xF08AB4, 0);
                m.box(0.23F, 0.12F, -0.07F, 0.29F, 0.28F, 0.07F, 0xF08AB4, 0);
                m.box(-0.25F, 0.26F, -0.03F, -0.2F, 0.42F, 0.03F, 0x3B3848, 0);
                m.box(0.2F, 0.26F, -0.03F, 0.25F, 0.42F, 0.03F, 0x3B3848, 0);
            }
            case 7 -> {   // цветочек
                m.box(-0.18F, 0.4F, 0.0F, -0.08F, 0.5F, 0.08F, 0xFFFFFF, 0);
                m.box(-0.15F, 0.43F, 0.075F, -0.11F, 0.47F, 0.09F, 0xF2C94C, 0);
                m.box(-0.2F, 0.43F, 0.01F, -0.06F, 0.47F, 0.07F, 0xFFFFFF, 0);
            }
            case 8 -> {   // цилиндр
                m.box(-0.24F, 0.39F, -0.22F, 0.24F, 0.42F, 0.24F, 0x2E2A35, 0);
                m.box(-0.16F, 0.42F, -0.15F, 0.16F, 0.7F, 0.16F, 0x2E2A35, MTex.FABRIC);
                m.box(-0.165F, 0.44F, -0.155F, 0.165F, 0.49F, 0.165F, 0xD9534F, 0);
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ вещи
    static void pine(MMesh m, float x, float y, float z, float k, int col) {
        m.box(x - 0.15F * k, y, z - 0.15F * k, x + 0.15F * k, y + 1.2F * k, z + 0.15F * k, 0x9A6A4E, MTex.PLANKS);
        m.pyramid(x, y + 0.9F * k, z, 1.15F * k, 1.6F * k, col, MTex.LEAVES);
        m.pyramid(x, y + 1.8F * k, z, 0.92F * k, 1.4F * k, mixc(col, 0xFFFFFF, 0.06F), MTex.LEAVES);
        m.pyramid(x, y + 2.6F * k, z, 0.66F * k, 1.25F * k, mixc(col, 0xFFFFFF, 0.12F), MTex.LEAVES);
    }

    /** Снег на макушке ёлки: повторяет верхний ярус (основание 2.6k, полуширина 0.66k, высота 1.25k). */
    static void snowCap(MMesh m, float x, float y, float z, float k) {
        float b = y + 2.6F * k + 0.5F * k;
        m.pyramid(x, b, z, 0.66F * k * (1.0F - 0.5F / 1.25F) + 0.02F, 1.25F * k - 0.5F * k + 0.02F, 0xF8FAFE, 0);
    }

    static void roundTree(MMesh m, float x, float y, float z, float k, int col) {
        m.box(x - 0.14F * k, y, z - 0.14F * k, x + 0.14F * k, y + 1.4F * k, z + 0.14F * k, 0x9A6A4E, MTex.PLANKS);
        m.box(x - 0.9F * k, y + 1.2F * k, z - 0.8F * k, x + 0.8F * k, y + 2.4F * k, z + 0.9F * k, col, MTex.LEAVES);
        m.box(x - 0.6F * k, y + 2.3F * k, z - 0.6F * k, x + 0.6F * k, y + 3.0F * k, z + 0.6F * k, mixc(col, 0xFFFFFF, 0.1F), MTex.LEAVES);
        m.box(x + 0.4F * k, y + 1.6F * k, z - 0.3F * k, x + 1.1F * k, y + 2.2F * k, z + 0.5F * k, mixc(col, 0x000000, 0.06F), MTex.LEAVES);
    }

    static void bush(MMesh m, float x, float y, float z, float k, int col) {
        m.box(x - 0.45F * k, y, z - 0.4F * k, x + 0.45F * k, y + 0.55F * k, z + 0.4F * k, col, MTex.LEAVES, MMesh.NO_BOTTOM);
        m.box(x - 0.25F * k, y + 0.45F * k, z - 0.25F * k, x + 0.3F * k, y + 0.8F * k, z + 0.25F * k, mixc(col, 0xFFFFFF, 0.08F), MTex.LEAVES);
    }

    static void cone(MMesh m, float x, float y, float z) {
        m.box(x - 0.2F, y, z - 0.2F, x + 0.2F, y + 0.05F, z + 0.2F, 0xE8743A, 0, MMesh.NO_BOTTOM);
        m.pyramid(x, y + 0.05F, z, 0.14F, 0.55F, 0xF08A4B, 0);
        m.box(x - 0.09F, y + 0.25F, z - 0.09F, x + 0.09F, y + 0.32F, z + 0.09F, 0xF6F2EC, 0);
    }

    static void cart(MMesh m, float x, float y, float z) {
        int c = 0xD24B4B;
        m.box(x - 0.25F, y + 0.02F, z - 0.06F, x - 0.21F, y + 1.1F, z - 0.02F, c, 0);
        m.box(x + 0.21F, y + 0.02F, z - 0.06F, x + 0.25F, y + 1.1F, z - 0.02F, c, 0);
        for (int i = 0; i < 4; i++) {
            m.box(x - 0.21F, y + 0.25F + i * 0.22F, z - 0.05F, x + 0.21F, y + 0.28F + i * 0.22F, z - 0.03F, c, 0);
        }
        m.box(x - 0.25F, y, z - 0.02F, x + 0.25F, y + 0.04F, z + 0.24F, 0x9A4040, 0);
        m.box(x - 0.32F, y, z - 0.12F, x - 0.25F, y + 0.16F, z + 0.04F, 0x2E2A2E, 0);
        m.box(x + 0.25F, y, z - 0.12F, x + 0.32F, y + 0.16F, z + 0.04F, 0x2E2A2E, 0);
    }

    static void mailbox(MMesh m, float x, float y, float z) {
        m.box(x - 0.04F, y, z - 0.04F, x + 0.04F, y + 0.9F, z + 0.04F, 0x6E4A36, 0);
        m.box(x - 0.14F, y + 0.9F, z - 0.22F, x + 0.14F, y + 1.15F, z + 0.22F, 0x6C8FD9, 0);
        m.box(x + 0.14F, y + 1.05F, z - 0.02F, x + 0.17F, y + 1.25F, z + 0.02F, 0xD9534F, 0);
    }

    static void flowers(MMesh m, float x, float y, float z, int col) {
        m.box(x - 0.3F, y, z - 0.2F, x + 0.3F, y + 0.12F, z + 0.2F, 0x6FA060, MTex.LEAVES, MMesh.NO_BOTTOM);
        for (int i = 0; i < 4; i++) {
            float fx = x - 0.22F + i * 0.15F;
            float fz = z + ((i % 2) == 0 ? -0.08F : 0.08F);
            m.box(fx - 0.04F, y + 0.12F, fz - 0.04F, fx + 0.04F, y + 0.2F, fz + 0.04F, col, 0);
        }
    }

    static void lampPost(MMesh m, float x, float y, float z) {
        m.box(x - 0.06F, y, z - 0.06F, x + 0.06F, y + 2.6F, z + 0.06F, 0x6A6888, 0);
        m.box(x - 0.18F, y + 2.6F, z - 0.18F, x + 0.18F, y + 2.9F, z + 0.18F, 0xFFF1B8, 0);
        m.box(x - 0.22F, y + 2.9F, z - 0.22F, x + 0.22F, y + 2.96F, z + 0.22F, 0x6A6888, 0);
    }

    /** Домик вдалеке (за забором): простая коробка с двускатной крышей. */
    static void farHouse(MMesh m, float x, float y, float z, float w, float d, float h, int wall, int roof) {
        m.box(x - w / 2, y, z - d / 2, x + w / 2, y + h, z + d / 2, wall, MTex.SIDING, MMesh.NO_BOTTOM);
        float ry = y + h;
        float rh = Math.min(w, d) * 0.45F;
        // скаты вдоль x
        gableRoof(m, x - w / 2 - 0.2F, x + w / 2 + 0.2F, z - d / 2 - 0.2F, z + d / 2 + 0.2F, ry - 0.1F, ry + rh,
                roof, MTex.SHINGLE);
        m.tri(x - w / 2, ry, z - d / 2, x - w / 2, ry, z + d / 2, x - w / 2, ry + rh - 0.08F, z, wall, MTex.SIDING);
        m.tri(x + w / 2, ry, z + d / 2, x + w / 2, ry, z - d / 2, x + w / 2, ry + rh - 0.08F, z, wall, MTex.SIDING);
        // окна
        m.box(x - w / 4 - 0.4F, y + h * 0.4F, z + d / 2, x - w / 4 + 0.4F, y + h * 0.75F, z + d / 2 + 0.03F, 0xFFE9A8, 0);
        m.box(x + w / 4 - 0.4F, y + h * 0.4F, z + d / 2, x + w / 4 + 0.4F, y + h * 0.75F, z + d / 2 + 0.03F, 0xBFD3E6, 0);
    }

    static int mixc(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) (((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) ((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    static void gableRoof(MMesh m, float x0, float x1, float z0, float z1, float eave, float ridge, int col, int tex) {
        float zc = (z0 + z1) / 2;
        float t = 0.16F;
        int trim = MArt.mixc(col, 0x3A3248, 0.22F);
        int under = MArt.mixc(col, 0x3A3248, 0.4F);
        float eb = eave - t;
        float rb = ridge - t;
        // скаты
        m.quad(x0, eave, z0, x0, ridge, zc, x1, ridge, zc, x1, eave, z0, col, tex);
        m.quad(x1, eave, z1, x1, ridge, zc, x0, ridge, zc, x0, eave, z1, col, tex);
        // изнанка
        m.quad(x1, eb, z0, x1, rb, zc, x0, rb, zc, x0, eb, z0, under, 0);
        m.quad(x0, eb, z1, x0, rb, zc, x1, rb, zc, x1, eb, z1, under, 0);
        // карнизы
        m.quad(x0, eave, z0, x1, eave, z0, x1, eb, z0, x0, eb, z0, trim, 0);
        m.quad(x1, eave, z1, x0, eave, z1, x0, eb, z1, x1, eb, z1, trim, 0);
        // торцы
        m.quad(x0, eave, z0, x0, eb, z0, x0, rb, zc, x0, ridge, zc, trim, 0);
        m.quad(x0, ridge, zc, x0, rb, zc, x0, eb, z1, x0, eave, z1, trim, 0);
        m.quad(x1, ridge, zc, x1, rb, zc, x1, eb, z0, x1, eave, z0, trim, 0);
        m.quad(x1, eave, z1, x1, eb, z1, x1, rb, zc, x1, ridge, zc, trim, 0);
    }
}
