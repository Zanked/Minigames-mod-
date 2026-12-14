package com.example.miniconsole.fps.core.anim;

import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Модели оружия (low-poly, у каждого свой силуэт). Локальные оси: X — вправо, Y — вверх, -Z — вперёд по стволу;
 * начало — у рукояти (где держит правая лапа). Скины меняют основной цвет — без влияния на игру.
 */
public final class GunModels {
    private GunModels() {}

    public record Skin(String ru, String en, int body, int accent, int metal) {}

    public static final Skin[] SKINS = {
            new Skin("Заводской", "Factory", -1, -1, -1),
            new Skin("Песчаный", "Desert", 0xC9A76B, 0x8A6A3E, 0x6B6258),
            new Skin("Пастель", "Pastel", 0xF3B6C8, 0xA7D8E8, 0xF2EDE4),
            new Skin("Океан", "Ocean", 0x2F7FA8, 0x8ED3E0, 0x2D3B47),
            new Skin("Лесной", "Forest", 0x4E7A46, 0xA9C27A, 0x3A3F36),
            new Skin("Золото", "Gold", 0xE2B544, 0xFFF0B0, 0xB88A2E),
            new Skin("Неон", "Neon", 0x2B2B38, 0x6CFF9E, 0xE86BFF),
            new Skin("Карамель", "Caramel", 0xD08A4E, 0xFFE2B8, 0x7A4A2A)};

    private static final Map<Long, Mesh> CACHE = new HashMap<>();
    private static final Map<Weapon, float[]> MUZZLE = new EnumMap<>(Weapon.class);

    /** Где у оружия дуло (локально). */
    public static float[] muzzle(Weapon w) {
        get(w, 0);
        float[] m = MUZZLE.get(w);
        return m == null ? new float[]{0, 0.05f, -0.4f} : m;
    }

    public static Mesh get(Weapon w, int skin) {
        long key = ((long) w.ordinal() << 8) | skin;
        Mesh m = CACHE.get(key);
        if (m == null) {
            m = build(w, SKINS[Math.max(0, Math.min(SKINS.length - 1, skin))]);
            CACHE.put(key, m);
        }
        return m;
    }

    private static int pick(int def, int skin) {
        return skin < 0 ? def : skin;
    }

    private static Mesh build(Weapon w, Skin s) {
        Mesh m = new Mesh();
        m.jitter = 0.015f;
        int black = pick(0x2B2D31, s.body), dark = pick(0x3B3F45, s.metal), metal = 0x9AA3AB, wood = pick(0x9C6A40, s.accent);
        Material MT = Material.METAL, WD = Material.WOOD;
        switch (w) {
            case GLOCK -> {
                Shapes.box(m, -0.022f, 0.035f, -0.17f, 0.022f, 0.075f, 0.02f, black, MT);
                Shapes.box(m, -0.02f, -0.07f, -0.02f, 0.02f, 0.04f, 0.035f, pick(0x34373C, s.accent), MT);
                Shapes.box(m, -0.018f, 0.0f, -0.075f, 0.018f, 0.035f, -0.02f, black, MT);
                muzzle(w, 0, 0.055f, -0.18f);
            }
            case USP -> {
                Shapes.box(m, -0.022f, 0.035f, -0.2f, 0.022f, 0.078f, 0.025f, dark, MT);
                Shapes.box(m, -0.02f, -0.075f, -0.015f, 0.02f, 0.04f, 0.04f, black, MT);
                Shapes.tubeZ(m, 0, 0.056f, -0.36f, -0.2f, 0.022f, 8, pick(0x24262A, s.accent), MT); // глушитель
                muzzle(w, 0, 0.056f, -0.37f);
            }
            case DEAGLE -> {
                int chrome = pick(0xC7CDD2, s.body);
                Shapes.box(m, -0.028f, 0.04f, -0.25f, 0.028f, 0.095f, 0.03f, chrome, MT);
                Shapes.box(m, -0.024f, -0.08f, -0.01f, 0.024f, 0.045f, 0.045f, pick(0x2E2F33, s.accent), MT);
                Shapes.box(m, -0.026f, 0.0f, -0.1f, 0.026f, 0.04f, -0.01f, chrome, MT);
                Shapes.box(m, -0.012f, 0.095f, -0.245f, 0.012f, 0.11f, -0.22f, dark, MT);
                muzzle(w, 0, 0.068f, -0.26f);
            }
            case REVOLVER -> {
                Shapes.tubeZ(m, 0, 0.065f, -0.28f, -0.05f, 0.017f, 8, pick(0x8C939A, s.body), MT);
                Shapes.tubeZ(m, 0, 0.04f, -0.07f, 0.01f, 0.04f, 8, pick(0x6E757C, s.metal), MT);
                Shapes.box(m, -0.02f, 0.02f, -0.02f, 0.02f, 0.085f, 0.04f, pick(0x6E757C, s.metal), MT);
                Shapes.box(m, -0.022f, -0.09f, 0.0f, 0.022f, 0.03f, 0.05f, wood, WD);
                muzzle(w, 0, 0.065f, -0.29f);
            }
            case MP5 -> {
                Shapes.box(m, -0.03f, 0.02f, -0.36f, 0.03f, 0.09f, 0.08f, black, MT);
                Shapes.tubeZ(m, 0, 0.05f, -0.48f, -0.36f, 0.018f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.045f, -0.36f, -0.2f, 0.038f, 8, pick(0x30333A, s.accent), MT);
                curvedMag(m, -0.12f, 0.02f, 0.16f, black);
                Shapes.box(m, -0.022f, -0.09f, 0.03f, 0.022f, 0.02f, 0.08f, black, MT);
                Shapes.box(m, -0.02f, 0.04f, 0.08f, 0.02f, 0.08f, 0.28f, dark, MT);
                Shapes.box(m, -0.035f, -0.04f, 0.25f, 0.035f, 0.09f, 0.3f, black, MT);
                muzzle(w, 0, 0.05f, -0.49f);
            }
            case UMP -> {
                Shapes.box(m, -0.035f, 0.0f, -0.38f, 0.035f, 0.1f, 0.1f, pick(0x3A3C40, s.body), MT);
                Shapes.box(m, -0.03f, -0.17f, -0.14f, 0.03f, 0.0f, -0.07f, black, MT);
                Shapes.tubeZ(m, 0, 0.05f, -0.48f, -0.38f, 0.02f, 8, dark, MT);
                Shapes.box(m, -0.022f, -0.09f, 0.03f, 0.022f, 0.0f, 0.08f, black, MT);
                Shapes.box(m, -0.012f, 0.03f, 0.1f, 0.012f, 0.07f, 0.32f, black, MT);
                Shapes.box(m, -0.03f, -0.03f, 0.28f, 0.03f, 0.08f, 0.33f, black, MT);
                Shapes.box(m, -0.012f, 0.1f, -0.3f, 0.012f, 0.13f, 0.0f, dark, MT);
                muzzle(w, 0, 0.05f, -0.49f);
            }
            case P90 -> {
                Shapes.bevelBox(m, -0.045f, -0.05f, -0.34f, 0.045f, 0.11f, 0.2f, 0.03f, pick(0x2F3B30, s.body), MT);
                Shapes.box(m, -0.035f, 0.11f, -0.3f, 0.035f, 0.14f, 0.12f, pick(0xA7B3A0, s.accent), MT); // магазин сверху
                Shapes.tubeZ(m, 0, 0.04f, -0.42f, -0.34f, 0.018f, 8, dark, MT);
                Shapes.box(m, -0.01f, -0.06f, -0.2f, 0.01f, -0.0f, -0.08f, black, MT);
                muzzle(w, 0, 0.04f, -0.43f);
            }
            case AK -> {
                Shapes.box(m, -0.032f, 0.02f, -0.32f, 0.032f, 0.09f, 0.1f, pick(0x4A4D52, s.metal), MT);
                Shapes.tubeZ(m, 0, 0.055f, -0.72f, -0.32f, 0.016f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.09f, -0.5f, -0.22f, 0.014f, 6, dark, MT);
                Shapes.box(m, -0.034f, 0.02f, -0.5f, 0.034f, 0.085f, -0.32f, wood, WD); // цевьё
                curvedMag(m, -0.16f, 0.02f, 0.2f, pick(0x45484D, s.body));
                Shapes.box(m, -0.022f, -0.1f, 0.03f, 0.022f, 0.02f, 0.08f, wood, WD);
                m.push().translate(0, 0.04f, 0.1f).rotX(-0.12f);
                Shapes.box(m, -0.03f, -0.06f, 0, 0.03f, 0.05f, 0.34f, wood, WD); // приклад
                m.pop();
                Shapes.box(m, -0.008f, 0.09f, -0.68f, 0.008f, 0.12f, -0.66f, dark, MT);
                muzzle(w, 0, 0.055f, -0.74f);
            }
            case M4 -> {
                Shapes.box(m, -0.032f, 0.02f, -0.3f, 0.032f, 0.1f, 0.12f, black, MT);
                Shapes.box(m, -0.036f, 0.015f, -0.56f, 0.036f, 0.095f, -0.3f, pick(0x3A3D42, s.accent), MT);
                Shapes.tubeZ(m, 0, 0.055f, -0.76f, -0.56f, 0.014f, 8, dark, MT);
                Shapes.box(m, -0.026f, -0.17f, -0.17f, 0.026f, 0.02f, -0.08f, dark, MT);
                Shapes.box(m, -0.012f, 0.1f, -0.22f, 0.012f, 0.13f, 0.05f, black, MT); // рукоятка-рельса
                Shapes.box(m, -0.022f, -0.1f, 0.03f, 0.022f, 0.02f, 0.08f, black, MT);
                Shapes.box(m, -0.014f, 0.04f, 0.12f, 0.014f, 0.07f, 0.26f, dark, MT);
                Shapes.box(m, -0.03f, -0.04f, 0.24f, 0.03f, 0.1f, 0.33f, black, MT);
                muzzle(w, 0, 0.055f, -0.78f);
            }
            case FAMAS -> {
                Shapes.bevelBox(m, -0.035f, -0.04f, -0.42f, 0.035f, 0.1f, 0.26f, 0.025f, pick(0x5B6258, s.body), MT);
                Shapes.box(m, -0.012f, 0.1f, -0.36f, 0.012f, 0.18f, 0.12f, black, MT); // ручка для переноски
                Shapes.tubeZ(m, 0, 0.04f, -0.62f, -0.42f, 0.014f, 8, dark, MT);
                Shapes.box(m, -0.024f, -0.18f, 0.06f, 0.024f, -0.04f, 0.13f, black, MT);
                Shapes.box(m, -0.02f, -0.1f, -0.12f, 0.02f, -0.04f, -0.05f, black, MT);
                muzzle(w, 0, 0.04f, -0.63f);
            }
            case GALIL -> {
                Shapes.box(m, -0.032f, 0.02f, -0.3f, 0.032f, 0.095f, 0.1f, pick(0x4E5258, s.body), MT);
                Shapes.box(m, -0.034f, 0.02f, -0.52f, 0.034f, 0.09f, -0.3f, pick(0x5A4636, s.accent), WD);
                Shapes.tubeZ(m, 0, 0.055f, -0.72f, -0.52f, 0.015f, 8, dark, MT);
                Shapes.box(m, -0.026f, -0.15f, -0.16f, 0.026f, 0.02f, -0.07f, dark, MT);
                Shapes.box(m, -0.022f, -0.1f, 0.03f, 0.022f, 0.02f, 0.08f, black, MT);
                Shapes.box(m, -0.012f, 0.02f, 0.1f, 0.012f, 0.06f, 0.32f, dark, MT);
                Shapes.box(m, -0.03f, -0.05f, 0.3f, 0.03f, 0.08f, 0.34f, dark, MT);
                muzzle(w, 0, 0.055f, -0.74f);
            }
            case AWP -> {
                int green = pick(0x5E7A4A, s.body);
                Shapes.bevelBox(m, -0.04f, -0.02f, -0.4f, 0.04f, 0.1f, 0.12f, 0.02f, green, MT);
                Shapes.tubeZ(m, 0, 0.05f, -0.98f, -0.4f, 0.018f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.05f, -1.02f, -0.96f, 0.026f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.16f, -0.3f, 0.02f, 0.03f, 10, pick(0x2A2C30, s.accent), MT); // прицел
                Shapes.tubeZ(m, 0, 0.16f, -0.36f, -0.3f, 0.042f, 10, pick(0x2A2C30, s.accent), MT);
                Shapes.box(m, -0.012f, 0.1f, -0.2f, 0.012f, 0.14f, -0.12f, dark, MT);
                Shapes.box(m, -0.026f, -0.13f, -0.12f, 0.026f, -0.02f, -0.05f, dark, MT);
                Shapes.box(m, -0.022f, -0.1f, 0.02f, 0.022f, 0.02f, 0.08f, green, MT);
                Shapes.bevelBox(m, -0.035f, -0.09f, 0.12f, 0.035f, 0.1f, 0.44f, 0.02f, green, MT);
                muzzle(w, 0, 0.05f, -1.03f);
            }
            case SCOUT -> {
                Shapes.box(m, -0.03f, 0.0f, -0.35f, 0.03f, 0.08f, 0.1f, black, MT);
                Shapes.tubeZ(m, 0, 0.045f, -0.82f, -0.35f, 0.015f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.13f, -0.26f, 0.02f, 0.024f, 10, dark, MT);
                Shapes.box(m, -0.022f, -0.1f, 0.02f, 0.022f, 0.02f, 0.08f, black, MT);
                Shapes.box(m, -0.026f, -0.07f, 0.1f, 0.026f, 0.07f, 0.4f, pick(0x3A3C40, s.accent), MT);
                muzzle(w, 0, 0.045f, -0.83f);
            }
            case PUMP -> {
                Shapes.box(m, -0.032f, 0.02f, -0.25f, 0.032f, 0.09f, 0.08f, pick(0x3E4146, s.metal), MT);
                Shapes.tubeZ(m, 0, 0.07f, -0.7f, -0.25f, 0.02f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.035f, -0.62f, -0.25f, 0.018f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.035f, -0.5f, -0.32f, 0.032f, 8, wood, WD); // цевьё-помпа
                Shapes.box(m, -0.022f, -0.1f, 0.02f, 0.022f, 0.02f, 0.08f, wood, WD);
                Shapes.box(m, -0.032f, -0.05f, 0.08f, 0.032f, 0.08f, 0.38f, wood, WD);
                muzzle(w, 0, 0.07f, -0.71f);
            }
            case AUTOSHOT -> {
                Shapes.box(m, -0.034f, 0.02f, -0.28f, 0.034f, 0.1f, 0.1f, black, MT);
                Shapes.tubeZ(m, 0, 0.075f, -0.68f, -0.28f, 0.02f, 8, dark, MT);
                Shapes.tubeZ(m, 0, 0.035f, -0.6f, -0.28f, 0.022f, 8, black, MT);
                Shapes.box(m, -0.022f, -0.1f, 0.03f, 0.022f, 0.02f, 0.08f, black, MT);
                Shapes.box(m, -0.012f, 0.04f, 0.1f, 0.012f, 0.08f, 0.3f, dark, MT);
                Shapes.box(m, -0.03f, -0.05f, 0.27f, 0.03f, 0.1f, 0.32f, black, MT);
                muzzle(w, 0, 0.075f, -0.69f);
            }
            case KNIFE -> {
                int blade = pick(0xD6DCE0, s.metal);
                m.quad(-0.004f, 0.0f, -0.02f, -0.004f, 0.04f, -0.02f, -0.004f, 0.03f, -0.24f, -0.004f, 0.0f, -0.26f, blade, MT);
                m.quad(0.004f, 0.0f, -0.26f, 0.004f, 0.03f, -0.24f, 0.004f, 0.04f, -0.02f, 0.004f, 0.0f, -0.02f, blade, MT);
                m.quad(-0.004f, 0.04f, -0.02f, 0.004f, 0.04f, -0.02f, 0.004f, 0.03f, -0.24f, -0.004f, 0.03f, -0.24f, blade, MT);
                m.quad(-0.004f, 0.0f, -0.26f, 0.004f, 0.0f, -0.26f, 0.004f, 0.0f, -0.02f, -0.004f, 0.0f, -0.02f, blade, MT);
                Shapes.box(m, -0.03f, -0.01f, -0.03f, 0.03f, 0.05f, -0.015f, pick(0x3B3F45, s.accent), MT);
                Shapes.box(m, -0.016f, -0.005f, -0.015f, 0.016f, 0.045f, 0.1f, pick(0x6B4A2E, s.body), WD);
                muzzle(w, 0, 0.02f, -0.26f);
            }
            case HE -> {
                Shapes.sphere(m, 0, 0.0f, 0, 0.045f, 0.05f, 0.045f, 1, 0x5E7A4A, MT);
                Shapes.box(m, -0.012f, 0.04f, -0.01f, 0.012f, 0.07f, 0.01f, metal, MT);
                Shapes.box(m, 0.01f, 0.0f, -0.006f, 0.02f, 0.065f, 0.006f, metal, MT);
            }
            case FLASH, SMOKE -> {
                int c = w == Weapon.FLASH ? 0x8C949A : 0xD7DCDF;
                Shapes.cylinder(m, 0, -0.05f, 0, 0.032f, 0.032f, 0.1f, 8, c, MT, true);
                Shapes.cylinder(m, 0, 0.05f, 0, 0.018f, 0.018f, 0.02f, 8, metal, MT, true);
                Shapes.box(m, 0.012f, -0.03f, -0.005f, 0.04f, 0.06f, 0.005f, metal, MT);
                if (w == Weapon.SMOKE) Shapes.cylinder(m, 0, -0.01f, 0, 0.0335f, 0.0335f, 0.02f, 8, 0x5FA36B, MT, false);
            }
            case MOLOTOV, INCENDIARY -> {
                Shapes.cylinder(m, 0, -0.06f, 0, 0.035f, 0.035f, 0.09f, 8, w == Weapon.MOLOTOV ? 0x6E8F4A : 0x9AA3AB, Material.GLASS, true);
                Shapes.cylinder(m, 0, 0.03f, 0, 0.035f, 0.012f, 0.04f, 8, w == Weapon.MOLOTOV ? 0x6E8F4A : 0x9AA3AB, Material.GLASS, false);
                Shapes.cylinder(m, 0, 0.07f, 0, 0.014f, 0.014f, 0.04f, 6, 0xE8D8B8, Material.FABRIC, true);
            }
            case BOMB -> {
                Shapes.box(m, -0.12f, -0.05f, -0.08f, 0.12f, 0.05f, 0.08f, 0xB8873E, Material.CRATE);
                Shapes.box(m, -0.07f, 0.05f, -0.05f, 0.07f, 0.07f, 0.03f, 0x2B2D31, MT);
                Shapes.box(m, -0.05f, 0.07f, -0.04f, 0.05f, 0.075f, 0.0f, 0xE85050, Material.LAMP);
                Shapes.tubeZ(m, -0.09f, 0.0f, -0.08f, 0.08f, 0.012f, 6, 0xD0423A, Material.FABRIC);
                Shapes.tubeZ(m, 0.09f, 0.0f, -0.08f, 0.08f, 0.012f, 6, 0x3F7CAC, Material.FABRIC);
            }
            default -> Shapes.box(m, -0.02f, 0, -0.2f, 0.02f, 0.06f, 0.02f, black, MT);
        }
        return m;
    }

    private static void muzzle(Weapon w, float x, float y, float z) {
        MUZZLE.put(w, new float[]{x, y, z});
    }

    private static void curvedMag(Mesh m, float z, float y, float len, int c) {
        int seg = 3;
        for (int i = 0; i < seg; i++) {
            float t0 = (float) i / seg, t1 = (float) (i + 1) / seg;
            float y0 = y - len * t0, y1 = y - len * t1;
            float z0 = z + len * 0.35f * t0 * t0, z1 = z + len * 0.35f * t1 * t1;
            Shapes.box(m, -0.022f, y1, Math.min(z0, z1) - 0.03f, 0.022f, y0, Math.max(z0, z1) + 0.03f, c, Material.METAL);
        }
    }
}
