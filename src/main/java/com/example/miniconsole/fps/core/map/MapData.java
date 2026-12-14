package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.List;

/** Всё о карте: геометрия столкновений, видимая сетка, зоны, точки и сетка проходимости. */
public final class MapData {
    public final String id, nameRu, nameEn;
    public final World world = new World();
    /** Статическая геометрия, разбитая на квадраты для отсечения по пирамиде видимости. */
    public final List<Chunk> chunks = new ArrayList<>();
    public final Mesh backdrop = new Mesh();
    public final Mesh clouds = new Mesh();
    public final List<Zone> zones = new ArrayList<>();
    public final List<Light> lights = new ArrayList<>();
    public final List<float[]> spawnsT = new ArrayList<>(), spawnsCT = new ArrayList<>(), spawnsAny = new ArrayList<>();
    public Site siteA, siteB;
    /** Сетка 1 м: высота пола (NaN — непроходимо). */
    public int gw, gd;
    public float[] floor;
    public float sunX = -0.45f, sunY = 0.78f, sunZ = 0.43f; // направление НА солнце

    public MapData(String id, String nameRu, String nameEn) {
        this.id = id;
        this.nameRu = nameRu;
        this.nameEn = nameEn;
    }

    public float floorAt(int x, int z) {
        if (x < 0 || z < 0 || x >= gw || z >= gd) return Float.NaN;
        return floor[z * gw + x];
    }

    public Zone zoneAt(float x, float z) {
        Zone best = null;
        for (Zone zn : zones) {
            if (x >= zn.x0 && x < zn.x1 && z >= zn.z0 && z < zn.z1) {
                if (best == null || zn.area() < best.area()) best = zn;
            }
        }
        return best;
    }

    public static final class Chunk {
        public final float x0, z0, x1, z1, y0, y1;
        public final Mesh mesh;

        public Chunk(float x0, float z0, float x1, float z1, float y0, float y1, Mesh mesh) {
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
            this.y0 = y0;
            this.y1 = y1;
            this.mesh = mesh;
        }
    }

    /** Именованная зона (для радио, ботов и подсказок). */
    public static final class Zone {
        public final String key, ru, en;
        public final float x0, z0, x1, z1;
        public int index;

        public Zone(String key, String ru, String en, float x0, float z0, float x1, float z1) {
            this.key = key;
            this.ru = ru;
            this.en = en;
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
        }

        public float area() {
            return (x1 - x0) * (z1 - z0);
        }

        public float cx() {
            return (x0 + x1) / 2;
        }

        public float cz() {
            return (z0 + z1) / 2;
        }

        public String name(boolean ru) {
            return ru ? this.ru : en;
        }
    }

    /** Точка закладки бомбы. */
    public static final class Site {
        public final char letter;
        public final float x0, z0, x1, z1, y;
        /** Позиции обороны: x, z, взгляд (рыскание). */
        public final List<float[]> holds = new ArrayList<>();
        /** Куда закладывать (безопаснее всего). */
        public final List<float[]> plants = new ArrayList<>();
        /** Входы на точку со стороны атаки: зоны-ключи. */
        public final List<String> entries = new ArrayList<>();

        public Site(char letter, float x0, float z0, float x1, float z1, float y) {
            this.letter = letter;
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
            this.y = y;
        }

        public boolean contains(float x, float z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        public float cx() {
            return (x0 + x1) / 2;
        }

        public float cz() {
            return (z0 + z1) / 2;
        }
    }

    /** Запечённый источник тёплого света (фонарь, лампа). */
    public record Light(float x, float y, float z, float radius, float power) {}
}
