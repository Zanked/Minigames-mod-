package com.example.miniconsole.fps.core.anim;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.game.Player;
import com.example.miniconsole.fps.core.game.Team;
import com.example.miniconsole.fps.core.game.Weapon;
import com.example.miniconsole.fps.core.map.MapBuilder;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

import java.util.HashMap;
import java.util.Map;

/**
 * Зверьки: кот, лиса, заяц, пёс, енот. Модель из частей (голова, туловище с жилетом команды, руки, ноги, хвост),
 * процедурная анимация: стойка, ходьба, бег, прыжок, присед, стрельба, перезарядка, бросок, нож, закладка,
 * разминирование, смерть; дыхание, покачивание хвоста, подёргивание ушей.
 */
public final class AnimalModel {
    private AnimalModel() {}

    public static final String[] ACCESSORIES_RU = {"Нет", "Бандана", "Кепка", "Очки", "Наушники", "Цветок"};
    public static final String[] ACCESSORIES_EN = {"None", "Bandana", "Cap", "Sunglasses", "Headphones", "Flower"};

    private static final class Parts {
        Mesh torso, vest, head, helmet, upperArm, lowerArmR, lowerArmL, thigh, shin, tail;
    }

    private static final Map<Long, Parts> CACHE = new HashMap<>();

    private static Parts parts(Species sp, int fur, Team.Squad squad, int acc) {
        long key = ((long) sp.ordinal() << 24) | ((long) fur << 16) | ((long) squad.ordinal() << 8) | acc;
        Parts p = CACHE.get(key);
        if (p == null) {
            p = build(sp, sp.furs[Math.floorMod(fur, sp.furs.length)], squad, acc);
            CACHE.put(key, p);
        }
        return p;
    }

    private static Mesh mesh() {
        Mesh m = new Mesh();
        m.jitter = 0.02f;
        return m;
    }

    private static Parts build(Species sp, int[] fur, Team.Squad squad, int acc) {
        Parts p = new Parts();
        int main = fur[0], light = fur[1], accent = fur[2];
        int team = squad.color, teamDark = squad.dark;
        Material F = Material.FABRIC;
        // туловище (начало — центр таза)
        p.torso = mesh();
        Shapes.bevelBox(p.torso, -0.22f, 0f, -0.15f, 0.22f, 0.5f, 0.15f, 0.09f, main, F);
        Shapes.bevelBox(p.torso, -0.13f, 0.06f, -0.162f, 0.13f, 0.38f, -0.1f, 0.05f, light, F); // животик
        // одежда команды: футболка + шарф
        Shapes.bevelBox(p.torso, -0.235f, 0.18f, -0.165f, 0.235f, 0.5f, 0.165f, 0.08f, team, F);
        Shapes.box(p.torso, -0.236f, 0.17f, -0.166f, 0.236f, 0.22f, 0.166f, teamDark, F);
        if (acc == 1) Shapes.bevelBox(p.torso, -0.2f, 0.46f, -0.16f, 0.2f, 0.56f, 0.16f, 0.05f, 0xE85D50, F);
        // бронежилет (рисуется при броне)
        p.vest = mesh();
        Shapes.bevelBox(p.vest, -0.25f, 0.16f, -0.18f, 0.25f, 0.48f, 0.18f, 0.06f, 0x4B5A45, F);
        Shapes.box(p.vest, -0.16f, 0.22f, -0.19f, -0.04f, 0.34f, -0.175f, 0x3A4636, F);
        Shapes.box(p.vest, 0.04f, 0.22f, -0.19f, 0.16f, 0.34f, -0.175f, 0x3A4636, F);
        // голова (начало — основание шеи)
        p.head = mesh();
        float hy = 0.24f;
        Shapes.sphere(p.head, 0, hy, 0, 0.27f, 0.25f, 0.25f, 1, main, F);
        // мордочка
        switch (sp) {
            case FOX -> {
                p.head.push().translate(0, hy - 0.06f, -0.2f).rotX(-MathUtil.PI / 2);
                Shapes.cylinder(p.head, 0, 0, 0, 0.11f, 0.03f, 0.16f, 6, light, F, false);
                p.head.pop();
                Shapes.sphere(p.head, 0, hy - 0.06f, -0.37f, 0.035f, 0.03f, 0.03f, 0, 0x2A2224, F);
                Shapes.sphere(p.head, -0.15f, hy - 0.08f, -0.12f, 0.1f, 0.08f, 0.09f, 0, light, F);
                Shapes.sphere(p.head, 0.15f, hy - 0.08f, -0.12f, 0.1f, 0.08f, 0.09f, 0, light, F);
            }
            case DOG -> {
                Shapes.bevelBox(p.head, -0.1f, hy - 0.16f, -0.36f, 0.1f, hy - 0.01f, -0.16f, 0.05f, light, F);
                Shapes.sphere(p.head, 0, hy - 0.03f, -0.37f, 0.045f, 0.035f, 0.035f, 0, 0x2A2224, F);
                Shapes.box(p.head, -0.04f, hy - 0.15f, -0.365f, 0.04f, hy - 0.13f, -0.355f, 0xE07A86, F);
            }
            case RACCOON -> {
                Shapes.sphere(p.head, 0, hy - 0.08f, -0.2f, 0.12f, 0.08f, 0.1f, 0, light, F);
                Shapes.sphere(p.head, 0, hy - 0.06f, -0.3f, 0.03f, 0.025f, 0.025f, 0, 0x2A2224, F);
                // маска
                Shapes.bevelBox(p.head, -0.22f, hy + 0.0f, -0.25f, 0.22f, hy + 0.09f, -0.12f, 0.04f, accent, F);
            }
            default -> {
                Shapes.sphere(p.head, 0, hy - 0.08f, -0.19f, 0.12f, 0.08f, 0.1f, 0, light, F);
                Shapes.sphere(p.head, 0, hy - 0.05f, -0.285f, 0.028f, 0.022f, 0.02f, 0, sp == Species.RABBIT ? 0xE89AAA : 0xE07A86, F);
                if (sp == Species.RABBIT) Shapes.box(p.head, -0.025f, hy - 0.15f, -0.275f, 0.025f, hy - 0.11f, -0.265f, 0xFFFFFF, F);
            }
        }
        // глаза с бликами
        for (int s = -1; s <= 1; s += 2) {
            Shapes.sphere(p.head, s * 0.1f, hy + 0.04f, -0.215f, 0.045f, 0.052f, 0.03f, 0, 0x1E1A1C, F);
            Shapes.sphere(p.head, s * 0.1f - 0.012f, hy + 0.06f, -0.24f, 0.013f, 0.013f, 0.008f, 0, 0xFFFFFF, Material.LAMP);
            Shapes.sphere(p.head, s * 0.17f, hy - 0.06f, -0.17f, 0.04f, 0.025f, 0.02f, 0, 0xF4A3B2, F); // румянец
        }
        // уши
        switch (sp) {
            case CAT, FOX -> {
                float h = sp == Species.FOX ? 0.24f : 0.17f;
                for (int s = -1; s <= 1; s += 2) {
                    p.head.push().translate(s * 0.14f, hy + 0.17f, 0.0f).rotZ(-s * 0.28f);
                    Shapes.cylinder(p.head, 0, 0, 0, 0.09f, 0.0f, h, 4, main, F, true);
                    Shapes.cylinder(p.head, 0, 0.01f, -0.025f, 0.05f, 0.0f, h * 0.75f, 4, sp == Species.FOX ? accent : 0xF2B6C0, F, false);
                    p.head.pop();
                }
                if (sp == Species.CAT) for (int s = -1; s <= 1; s += 2) for (int k = 0; k < 2; k++) {
                    p.head.push().translate(s * 0.2f, hy - 0.08f + k * 0.03f, -0.22f).rotZ(s * (0.1f - k * 0.2f));
                    Shapes.box(p.head, s > 0 ? 0 : -0.12f, -0.004f, -0.004f, s > 0 ? 0.12f : 0, 0.004f, 0.004f, 0x2A2224, F);
                    p.head.pop();
                }
            }
            case RABBIT -> {
                for (int s = -1; s <= 1; s += 2) {
                    p.head.push().translate(s * 0.09f, hy + 0.2f, 0.02f).rotZ(-s * 0.12f).rotX(0.12f);
                    Shapes.bevelBox(p.head, -0.055f, 0, -0.03f, 0.055f, 0.36f, 0.03f, 0.03f, main, F);
                    Shapes.box(p.head, -0.03f, 0.04f, -0.035f, 0.03f, 0.3f, -0.02f, accent, F);
                    p.head.pop();
                }
            }
            case DOG -> {
                for (int s = -1; s <= 1; s += 2) {
                    p.head.push().translate(s * 0.25f, hy + 0.08f, 0.02f).rotZ(s * 0.35f);
                    Shapes.sphere(p.head, 0, -0.1f, 0, 0.07f, 0.15f, 0.09f, 0, accent, F);
                    p.head.pop();
                }
            }
            case RACCOON -> {
                for (int s = -1; s <= 1; s += 2) {
                    Shapes.sphere(p.head, s * 0.17f, hy + 0.2f, 0.02f, 0.08f, 0.08f, 0.04f, 0, main, F);
                    Shapes.sphere(p.head, s * 0.17f, hy + 0.2f, -0.015f, 0.05f, 0.05f, 0.02f, 0, light, F);
                }
            }
        }
        // аксессуары на голове
        if (acc == 2) {
            Shapes.dome(p.head, 0, hy + 0.12f, 0.0f, 0.24f, 10, 3, team, F);
            Shapes.box(p.head, -0.15f, hy + 0.12f, -0.38f, 0.15f, hy + 0.15f, -0.15f, teamDark, F);
        } else if (acc == 3) {
            Shapes.box(p.head, -0.19f, hy + 0.02f, -0.26f, 0.19f, hy + 0.08f, -0.24f, 0x1A1A1E, Material.GLASS);
            Shapes.box(p.head, -0.21f, hy + 0.06f, -0.25f, 0.21f, hy + 0.075f, -0.1f, 0x1A1A1E, Material.METAL_DARK);
        } else if (acc == 4) {
            Shapes.box(p.head, -0.26f, hy + 0.18f, -0.03f, 0.26f, hy + 0.21f, 0.03f, 0x2A2C30, Material.METAL_DARK);
            for (int s = -1; s <= 1; s += 2) Shapes.cylinder(p.head, s * 0.27f, hy - 0.06f, 0, 0.07f, 0.07f, 0.14f, 8, team, Material.METAL, true);
        } else if (acc == 5) {
            for (int i = 0; i < 5; i++) {
                double a = i * Math.PI * 2 / 5;
                Shapes.sphere(p.head, 0.15f + (float) Math.cos(a) * 0.04f, hy + 0.2f + (float) Math.sin(a) * 0.04f, -0.08f, 0.03f, 0.03f, 0.015f, 0, 0xF7A8C4, F);
            }
            Shapes.sphere(p.head, 0.15f, hy + 0.2f, -0.09f, 0.02f, 0.02f, 0.015f, 0, 0xF7D350, F);
        }
        // шлем
        p.helmet = mesh();
        Shapes.dome(p.helmet, 0, hy + 0.08f, 0.02f, 0.29f, 10, 3, 0x56634F, Material.METAL);
        Shapes.cylinder(p.helmet, 0, hy + 0.06f, 0.02f, 0.3f, 0.3f, 0.04f, 10, 0x48543F, Material.METAL, false);
        // руки (начало — плечо, вниз по -Y)
        p.upperArm = mesh();
        Shapes.bevelBox(p.upperArm, -0.065f, -0.27f, -0.065f, 0.065f, 0.03f, 0.065f, 0.035f, team, F);
        p.lowerArmR = mesh();
        Shapes.bevelBox(p.lowerArmR, -0.055f, -0.22f, -0.055f, 0.055f, 0.0f, 0.055f, 0.03f, main, F);
        Shapes.sphere(p.lowerArmR, 0, -0.25f, 0, 0.07f, 0.065f, 0.07f, 0, light, F);
        p.lowerArmL = p.lowerArmR;
        // ноги (начало — тазобедренный сустав)
        p.thigh = mesh();
        Shapes.bevelBox(p.thigh, -0.075f, -0.36f, -0.08f, 0.075f, 0.02f, 0.08f, 0.04f, 0x4A5260, F); // шорты/штаны
        p.shin = mesh();
        Shapes.bevelBox(p.shin, -0.065f, -0.32f, -0.065f, 0.065f, 0.0f, 0.065f, 0.035f, main, F);
        Shapes.bevelBox(p.shin, -0.075f, -0.38f, -0.15f, 0.075f, -0.3f, 0.07f, 0.03f, light, F); // лапа
        // хвост (начало — у основания)
        p.tail = mesh();
        switch (sp) {
            case FOX -> {
                Shapes.sphere(p.tail, 0, 0.05f, 0.25f, 0.12f, 0.13f, 0.26f, 1, main, F);
                Shapes.sphere(p.tail, 0, 0.09f, 0.46f, 0.08f, 0.08f, 0.09f, 0, light, F);
            }
            case RABBIT -> Shapes.sphere(p.tail, 0, 0.0f, 0.05f, 0.09f, 0.09f, 0.08f, 1, light, F);
            case RACCOON -> {
                for (int i = 0; i < 5; i++) Shapes.sphere(p.tail, 0, 0.03f + i * 0.035f, 0.06f + i * 0.09f, 0.085f, 0.085f, 0.06f, 0, i % 2 == 0 ? main : accent, F);
            }
            case DOG -> {
                p.tail.push().rotX(-0.7f);
                Shapes.cylinder(p.tail, 0, 0, 0, 0.045f, 0.03f, 0.26f, 6, main, F, true);
                p.tail.pop();
            }
            default -> {
                for (int i = 0; i < 5; i++) {
                    float a = 0.5f + i * 0.25f;
                    Shapes.sphere(p.tail, 0, (float) Math.sin(a) * i * 0.08f, 0.05f + (float) Math.cos(a) * i * 0.08f, 0.04f, 0.04f, 0.05f, 0, i == 4 ? accent : main, F);
                }
            }
        }
        return p;
    }

    /** Нарисовать зверька игрока p в out (мировые координаты). */
    public static void draw(Mesh out, Player p, float time, int skin) {
        Parts parts = parts(p.species, p.furVariant, p.squad, p.accessory);
        float speed = MathUtil.clamp(p.speedNow / 6f, 0f, 1.2f);
        float ph = p.walkPhase;
        float crouch = p.crouch;
        boolean plant = p.plantProgress > 0 || p.defuseProgress > 0;
        if (plant) crouch = 1f;
        float air = p.onGround ? 0 : 1;
        float death = p.alive ? 0 : MathUtil.smooth(p.deathTime / 0.55f);
        float yaw = p.alive ? p.yaw : p.deathYaw;
        float breathe = (float) Math.sin(time * 2.2f + p.id) * 0.012f;

        out.push();
        out.identity();
        out.translate(p.x, p.y, p.z).rotY(-yaw);
        if (death > 0) {
            // падает назад с лёгким поворотом
            out.translate(0, 0, -0.1f * death).rotX(1.45f * death).rotZ(0.25f * death * ((p.id & 1) == 0 ? 1 : -1));
        }
        float hipY = 0.74f - 0.3f * crouch - 0.04f * air + (float) Math.abs(Math.sin(ph)) * 0.035f * speed;
        // ноги
        for (int s = -1; s <= 1; s += 2) {
            float swing = (float) Math.sin(ph + (s > 0 ? 0 : MathUtil.PI)) * 0.75f * Math.min(1, speed);
            float knee = Math.max(0, (float) -Math.cos(ph + (s > 0 ? 0 : MathUtil.PI))) * 0.9f * Math.min(1, speed);
            float thighA = swing + 1.05f * crouch + 0.7f * air;
            float shinA = -knee - 1.7f * crouch - 1.1f * air;
            out.push().translate(s * 0.11f, hipY, 0).rotX(thighA);
            out.appendXf(parts.thigh);
            out.translate(0, -0.36f, 0).rotX(shinA);
            out.appendXf(parts.shin);
            out.pop();
        }
        // туловище
        float lean = 0.12f * speed + 0.22f * crouch + p.animShoot * 0.04f + p.pitch * 0.15f;
        out.push().translate(0, hipY, 0).rotX(-lean);
        out.push().scale(1, 1 + breathe, 1);
        out.appendXf(parts.torso);
        if (p.armor > 0) out.appendXf(parts.vest);
        out.pop();
        // хвост
        out.push().translate(0, 0.1f, 0.14f).rotY((float) Math.sin(time * (p.species == Species.DOG ? 9 : 2.3f) + p.id) * 0.35f).rotX(0.2f);
        out.appendXf(parts.tail);
        out.pop();
        // голова
        out.push().translate(0, 0.5f, 0).rotX(-p.pitch * 0.55f + lean * 0.5f).rotZ((float) Math.sin(time * 0.7f + p.id * 3) * 0.04f);
        out.appendXf(parts.head);
        if (p.helmet) out.appendXf(parts.helmet);
        out.pop();
        // руки и оружие
        Weapon w = p.alive ? p.weapon() : null;
        float aimPitch = p.pitch;
        boolean twoHands = w != null && (w.gun() && w.cat != Weapon.Category.PISTOL || w == Weapon.BOMB);
        float recoil = p.animShoot * 0.06f;
        float reload = p.reloadLeft > 0 && w != null ? (float) Math.sin(MathUtil.clamp(1 - p.reloadLeft / Math.max(0.1f, w.reload), 0, 1) * MathUtil.PI) : 0;
        // правая рука держит оружие (положительный угол — рука вперёд)
        float rUp = 1.25f - aimPitch + lean, rLow = 0.35f;
        if (w == Weapon.KNIFE) {
            rUp = 0.9f + p.animKnife * 1.2f - aimPitch + lean;
            rLow = 0.6f - p.animKnife * 0.9f;
        }
        if (p.animThrow > 0) {
            rUp = 2.6f - p.animThrow * 1.6f;
            rLow = 0.2f;
        }
        if (plant) {
            rUp = 0.7f;
            rLow = 0.8f;
        }
        if (death > 0) {
            rUp = 0.3f;
            rLow = 0.2f;
        }
        out.push().translate(0.27f, 0.44f, -0.02f + recoil).rotX(rUp).rotZ(0.1f);
        out.appendXf(parts.upperArm);
        out.translate(0, -0.27f, 0).rotX(rLow);
        out.appendXf(parts.lowerArmR);
        if (w != null && !plant && death == 0) {
            // оружие в лапе: ствол по направлению взгляда
            out.push().translate(0, -0.25f, 0).rotX(-aimPitch + lean - rUp - rLow);
            out.appendXf(GunModels.get(w, skin));
            out.pop();
        }
        out.pop();
        // левая рука: поддерживает цевьё или висит
        float lUp, lLow;
        if (twoHands) {
            lUp = 1.35f - aimPitch + lean - reload * 0.8f;
            lLow = 0.55f - reload * 0.4f;
        } else if (w != null && w.cat == Weapon.Category.PISTOL) {
            lUp = 1.2f - aimPitch + lean;
            lLow = 0.45f;
        } else {
            lUp = -0.25f * (float) Math.sin(ph) * speed;
            lLow = 0.3f;
        }
        if (plant) {
            lUp = 0.7f;
            lLow = 0.8f;
        }
        if (death > 0) {
            lUp = 0.4f;
            lLow = 0.2f;
        }
        out.push().translate(-0.27f, 0.44f, -0.02f + recoil * 0.5f).rotX(lUp).rotZ(twoHands ? 0.45f : -0.1f);
        out.appendXf(parts.upperArm);
        out.translate(0, -0.27f, 0).rotX(lLow);
        out.appendXf(parts.lowerArmL);
        out.pop();
        out.pop(); // туловище
        // бомба на спине у носителя
        if (p.hasBomb && w != Weapon.BOMB) {
            out.push().translate(0, hipY + 0.32f, 0.2f).rotX(0.2f);
            out.appendXf(GunModels.get(Weapon.BOMB, 0));
            out.pop();
        }
        out.pop();
    }

    /** Цвет меха (для рук в виде от первого лица). */
    public static int furColor(Player p, int idx) {
        return p.species.furs[Math.floorMod(p.furVariant, p.species.furs.length)][idx];
    }

    public static int teamColor(Team.Squad s) {
        return s.color;
    }

    static int shade(int c, float k) {
        return MapBuilder.shade(c, k);
    }
}
