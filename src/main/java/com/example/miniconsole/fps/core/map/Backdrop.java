package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;

import java.util.Random;

/** Мир за пределами карты: город вдали, башни, пальмы, дюны, горы и облака. Без столкновений. */
public final class Backdrop {
    private Backdrop() {}

    public static void build(MapData d, Random rng) {
        Mesh m = d.backdrop;
        m.jitter = 0.05f;
        float cx = DustMap.W / 2f, cz = DustMap.D / 2f;
        // земля вокруг
        float R = 900;
        int seg = 24;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            m.tri(cx, -0.3f, cz, cx + (float) Math.cos(a1) * R, -0.3f, cz + (float) Math.sin(a1) * R,
                    cx + (float) Math.cos(a0) * R, -0.3f, cz + (float) Math.sin(a0) * R, 0xD9B784, Material.SAND);
        }
        // кольцо городских кварталов сразу за стенами
        for (int k = 0; k < 260; k++) {
            float ang = rng.nextFloat() * 6.283f;
            float dist = 72 + rng.nextFloat() * 95;
            float x = cx + (float) Math.cos(ang) * dist, z = cz + (float) Math.sin(ang) * dist * 1.05f;
            if (x > -6 && x < DustMap.W + 6 && z > -6 && z < DustMap.D + 6) continue;
            float w = 4 + rng.nextFloat() * 9, dd = 4 + rng.nextFloat() * 9;
            float h = 5 + rng.nextFloat() * 10 + (dist < 100 ? 2 : 0);
            int c = MapBuilder.shade(MapBuilder.WALLS[rng.nextInt(MapBuilder.WALLS.length)].color, 0.9f + rng.nextFloat() * 0.12f);
            Shapes.box(m, x - w / 2, -0.3f, z - dd / 2, x + w / 2, h, z + dd / 2, c, Material.PLASTER, Shapes.ALL & ~Shapes.BOTTOM);
            // окна-полоски
            for (float y = 2.2f; y < h - 1; y += 3f) {
                m.quad(x - w / 2 - 0.02f, y, z + dd * 0.3f, x - w / 2 - 0.02f, y + 1.1f, z + dd * 0.3f,
                        x - w / 2 - 0.02f, y + 1.1f, z - dd * 0.3f, x - w / 2 - 0.02f, y, z - dd * 0.3f, 0x4A5560, Material.GLASS);
                m.quad(x + w / 2 + 0.02f, y, z - dd * 0.3f, x + w / 2 + 0.02f, y + 1.1f, z - dd * 0.3f,
                        x + w / 2 + 0.02f, y + 1.1f, z + dd * 0.3f, x + w / 2 + 0.02f, y, z + dd * 0.3f, 0x4A5560, Material.GLASS);
            }
            float roll = rng.nextFloat();
            if (roll < 0.18f) Shapes.dome(m, x, h, z, Math.min(w, dd) * 0.4f, 10, 3, rng.nextBoolean() ? 0x5FA3B8 : 0xEDE3D0, Material.ROOF);
            else if (roll < 0.25f) {
                // минарет
                Shapes.cylinder(m, x, h, z, 0.9f, 0.8f, 8 + rng.nextFloat() * 6, 8, MapBuilder.shade(c, 1.05f), Material.PLASTER, false);
            } else if (roll < 0.4f) {
                Shapes.box(m, x - w / 2 - 0.1f, h, z - dd / 2 - 0.1f, x + w / 2 + 0.1f, h + 0.35f, z + dd / 2 + 0.1f, MapBuilder.shade(c, 0.9f), Material.PLASTER);
            }
        }
        // высокие башни-доминанты
        float[][] towers = {{-40, -30}, {150, -25}, {160, 140}, {-45, 150}, {56, -70}, {56, 200}, {-80, 60}, {200, 60}};
        for (float[] t : towers) {
            float h = 26 + rng.nextFloat() * 14;
            int c = 0xE8D2AE;
            Shapes.cylinder(m, t[0], -0.3f, t[1], 3.2f, 2.6f, h, 10, c, Material.BLOCK, false);
            Shapes.cylinder(m, t[0], h - 0.3f, t[1], 3.6f, 3.6f, 1.2f, 10, MapBuilder.shade(c, 0.9f), Material.BLOCK, true);
            Shapes.cylinder(m, t[0], h + 0.9f, t[1], 2.0f, 1.8f, 4f, 10, c, Material.BLOCK, false);
            Shapes.dome(m, t[0], h + 4.9f, t[1], 2.1f, 10, 3, 0x5FA3B8, Material.ROOF);
            Shapes.cylinder(m, t[0], h + 7f, t[1], 0.15f, 0.02f, 2.5f, 6, 0xD8B04A, Material.METAL, false);
        }
        // пальмы вдали
        for (int k = 0; k < 60; k++) {
            float ang = rng.nextFloat() * 6.283f, dist = 90 + rng.nextFloat() * 120;
            float x = cx + (float) Math.cos(ang) * dist, z = cz + (float) Math.sin(ang) * dist;
            float h = 6 + rng.nextFloat() * 4;
            Shapes.cylinder(m, x, -0.3f, z, 0.3f, 0.22f, h, 5, 0x8B6A48, Material.TRUNK, false);
            m.wind = 0.6f;
            Shapes.sphere(m, x, h, z, 2.4f, 0.7f, 2.4f, 0, 0x5E9A45, Material.FOLIAGE);
            m.wind = 0;
        }
        // дюны
        for (int k = 0; k < 40; k++) {
            float ang = rng.nextFloat() * 6.283f, dist = 230 + rng.nextFloat() * 160;
            float x = cx + (float) Math.cos(ang) * dist, z = cz + (float) Math.sin(ang) * dist;
            float r = 40 + rng.nextFloat() * 50;
            Shapes.sphere(m, x, -r * 0.82f, z, r, r, r * 0.7f, 1, MapBuilder.shade(0xDDB57E, 0.95f + rng.nextFloat() * 0.1f), Material.SAND);
        }
        // горы
        for (int k = 0; k < 26; k++) {
            float ang = k * 6.283f / 26 + rng.nextFloat() * 0.2f, dist = 520 + rng.nextFloat() * 180;
            float x = cx + (float) Math.cos(ang) * dist, z = cz + (float) Math.sin(ang) * dist;
            float r = 90 + rng.nextFloat() * 90, h = 60 + rng.nextFloat() * 110;
            int col = MapBuilder.shade(0xC79B6E, 0.85f + rng.nextFloat() * 0.15f);
            Shapes.sphere(m, x, -h * 0.15f, z, r, h, r * 0.8f, 1, col, Material.ROCK);
            Shapes.sphere(m, x + r * 0.55f, -h * 0.2f, z - r * 0.3f, r * 0.6f, h * 0.7f, r * 0.55f, 1, MapBuilder.shade(0xB98C62, 0.92f), Material.ROCK);
            Shapes.sphere(m, x - r * 0.5f, -h * 0.25f, z + r * 0.2f, r * 0.55f, h * 0.55f, r * 0.5f, 1, MapBuilder.shade(col, 1.05f), Material.ROCK);
        }
        // облака (двигаются в шейдере смещением)
        Mesh c = d.clouds;
        c.jitter = 0.02f;
        for (int k = 0; k < 34; k++) {
            float x = cx + (rng.nextFloat() - 0.5f) * 900, z = cz + (rng.nextFloat() - 0.5f) * 900;
            float y = 95 + rng.nextFloat() * 40;
            int puffs = 3 + rng.nextInt(4);
            for (int i = 0; i < puffs; i++) {
                float r = 10 + rng.nextFloat() * 14;
                Shapes.sphere(c, x + (i - puffs / 2f) * r * 0.9f, y + rng.nextFloat() * 4, z + (rng.nextFloat() - 0.5f) * r,
                        r, r * 0.45f, r * 0.8f, 1, 0xFFFFFF, Material.SKY);
            }
        }
    }
}
