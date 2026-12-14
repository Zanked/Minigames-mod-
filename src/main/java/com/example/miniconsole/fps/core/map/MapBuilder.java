package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.mesh.Shapes;
import com.example.miniconsole.fps.core.world.Material;
import com.example.miniconsole.fps.core.world.Solid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Конструктор карты. Карта задаётся проходимыми областями (полы, пандусы, лестницы) на сетке 1 м;
 * всё, что не проходимо, автоматически застраивается домами разной высоты с окнами, дверями, навесами,
 * балконами и крышами — поэтому на карте нет «пустот» и каждый проход ограничен настоящей архитектурой.
 * Укрытия, реквизит и декор добавляются вручную (см. {@link DustMap}).
 */
public final class MapBuilder {
    public final MapData d;
    public final int W, D;
    public final Mesh mesh = new Mesh();
    public final Random rng;
    final float[] floor;      // высота пола открытой клетки (NaN — застроено)
    final float[] floorMin;   // для пандусов — нижняя высота
    final Material[] floorMat;
    final int[] floorTint;
    final boolean[] rampCell;
    final float[] top;        // высота дома над закрытой клеткой
    final int[] style;        // стиль дома
    final float[] preset;     // заданная заранее высота (башни)
    private final List<int[]> buildingRects = new ArrayList<>();

    static final Material[] WALLS = {Material.PLASTER, Material.PLASTER_WARM, Material.PLASTER, Material.BLOCK,
            Material.PLASTER_PINK, Material.PLASTER_WHITE, Material.BLOCK, Material.PLASTER_WARM};
    static final int[][] AWNINGS = {{0xD9584A, 0xF3E6CF}, {0x3F7CAC, 0xF3E6CF}, {0xE8A93B, 0xF7EBD3}, {0x4E9A6B, 0xF0E4C8},
            {0x9C5BA6, 0xF3E6CF}, {0xE07A3E, 0xF6DFB8}};

    public MapBuilder(MapData d, int w, int depth, long seed) {
        this.d = d;
        this.W = w;
        this.D = depth;
        this.rng = new Random(seed);
        floor = new float[w * depth];
        floorMin = new float[w * depth];
        Arrays.fill(floor, Float.NaN);
        Arrays.fill(floorMin, Float.NaN);
        floorMat = new Material[w * depth];
        floorTint = new int[w * depth];
        rampCell = new boolean[w * depth];
        top = new float[w * depth];
        style = new int[w * depth];
        preset = new float[w * depth];
        Arrays.fill(preset, Float.NaN);
    }

    boolean in(int x, int z) {
        return x >= 0 && z >= 0 && x < W && z < D;
    }

    public boolean open(int x, int z) {
        return in(x, z) && !Float.isNaN(floor[z * W + x]);
    }

    // =================================================================== проходимые области

    /** Плоский пол. Более поздние области перекрывают ранние. */
    public void region(int x0, int z0, int x1, int z1, float y, Material m) {
        for (int x = x0; x < x1; x++) {
            for (int z = z0; z < z1; z++) {
                if (!in(x, z)) continue;
                int i = z * W + x;
                floor[i] = y;
                floorMin[i] = y;
                floorMat[i] = m;
                rampCell[i] = false;
            }
        }
        d.world.add(new Solid(x0, y - 4, z0, x1, y, z1, m));
    }

    /**
     * Пандус/лестница: поднимается от yLow до yHigh вдоль оси (0 — X, 2 — Z) в сторону sign.
     * Столкновения — гладкий пандус (без застреваний), вид — ступени, если steps.
     */
    public void ramp(int x0, int z0, int x1, int z1, float yLow, float yHigh, int axis, int sign, Material m, boolean steps) {
        for (int x = x0; x < x1; x++) {
            for (int z = z0; z < z1; z++) {
                int i = z * W + x;
                float t = axis == 0 ? (x + 0.5f - x0) / (x1 - x0) : (z + 0.5f - z0) / (z1 - z0);
                if (sign < 0) t = 1 - t;
                floor[i] = yLow + (yHigh - yLow) * t;
                floorMin[i] = Math.min(yLow, yHigh);
                floorMat[i] = m;
                rampCell[i] = true;
            }
        }
        d.world.add(Solid.ramp(x0, z0, x1, z1, Math.min(yLow, yHigh) - 4, yLow, yHigh, axis, sign, m));
        int col = m.color;
        if (!steps) {
            int n = axis == 0 ? (x1 - x0) : (z1 - z0);
            for (int k = 0; k < n; k++) {
                float a = (float) k / n, b = (float) (k + 1) / n;
                float ya = yLow + (yHigh - yLow) * (sign > 0 ? a : 1 - a), yb = yLow + (yHigh - yLow) * (sign > 0 ? b : 1 - b);
                if (axis == 0) {
                    for (int z = z0; z < z1; z++) Shapes.wedgeX(mesh, x0 + k, z, x0 + k + 1, z + 1, Math.min(ya, yb) - 0.01f, ya, yb, col, m);
                } else {
                    for (int x = x0; x < x1; x++) Shapes.wedgeZ(mesh, x, z0 + k, x + 1, z0 + k + 1, Math.min(ya, yb) - 0.01f, ya, yb, col, m);
                }
            }
        } else {
            float rise = Math.abs(yHigh - yLow);
            int n = Math.max(2, Math.round(rise / 0.22f));
            float len = axis == 0 ? (x1 - x0) : (z1 - z0);
            for (int k = 0; k < n; k++) {
                // ступень k: от доли k/n до (k+1)/n, высота — верх ступени
                float a = len * k / n, b = len * (k + 1) / n;
                float h = Math.min(yLow, yHigh) + rise * (k + 1) / n;
                int c = (k % 2 == 0) ? col : shade(col, 0.94f);
                if (axis == 0) {
                    float sx0 = sign > 0 ? x0 + a : x1 - b, sx1 = sign > 0 ? x0 + b : x1 - a;
                    if (sign > 0) { sx0 = x0 + a; sx1 = x0 + b; } else { sx0 = x1 - b; sx1 = x1 - a; }
                    Shapes.box(mesh, sx0, Math.min(yLow, yHigh) - 0.01f, z0, sx1, h, z1, c, m, Shapes.ALL & ~Shapes.BOTTOM);
                } else {
                    float sz0, sz1;
                    if (sign > 0) { sz0 = z0 + a; sz1 = z0 + b; } else { sz0 = z1 - b; sz1 = z1 - a; }
                    Shapes.box(mesh, x0, Math.min(yLow, yHigh) - 0.01f, sz0, x1, h, sz1, c, m, Shapes.ALL & ~Shapes.BOTTOM);
                }
            }
        }
    }

    /** Заранее заданная высота застройки (башни-ориентиры). */
    public void tower(int x0, int z0, int x1, int z1, float h) {
        for (int x = x0; x < x1; x++) for (int z = z0; z < z1; z++) if (in(x, z)) preset[z * W + x] = h;
    }

    // =================================================================== тела и реквизит

    /** Твёрдое тело с видом. */
    public void solid(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, Material m) {
        d.world.add(new Solid(x0, y0, z0, x1, y1, z1, m));
        Shapes.box(mesh, x0, y0, z0, x1, y1, z1, rgb, m, Shapes.ALL & ~Shapes.BOTTOM);
    }

    /** Только столкновение (вид рисуется отдельно). */
    public void collide(float x0, float y0, float z0, float x1, float y1, float z1, Material m) {
        d.world.add(new Solid(x0, y0, z0, x1, y1, z1, m));
    }

    public void light(float x, float y, float z, float radius, float power) {
        d.lights.add(new MapData.Light(x, y, z, radius, power));
    }

    public static int shade(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * k));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * k));
        int b = Math.min(255, (int) ((rgb & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    public static int mix(int a, int b, float t) {
        int r = (int) MathUtil.lerp((a >> 16) & 255, (b >> 16) & 255, t);
        int g = (int) MathUtil.lerp((a >> 8) & 255, (b >> 8) & 255, t);
        int bl = (int) MathUtil.lerp(a & 255, b & 255, t);
        return (r << 16) | (g << 8) | bl;
    }

    // =================================================================== застройка

    /** Достроить всё: дома, полы, уступы. Вызывать после всех областей. */
    public void build() {
        planBuildings();
        emitFloors();
        emitBuildings();
    }

    private float neighborFloor(int x, int z) {
        float best = -Float.MAX_VALUE;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (open(x + dx, z + dz)) best = Math.max(best, floor[(z + dz) * W + x + dx]);
            }
        }
        return best;
    }

    private void planBuildings() {
        boolean[] used = new boolean[W * D];
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                int i = z * W + x;
                if (open(x, z) || used[i]) continue;
                boolean pre = !Float.isNaN(preset[i]);
                int maxW = pre ? 64 : 3 + rng.nextInt(7), maxD = pre ? 64 : 3 + rng.nextInt(7);
                int w = 0;
                while (w < maxW && x + w < W && !open(x + w, z) && !used[z * W + x + w] && sameKind(preset[z * W + x + w], preset[i])) w++;
                int dd = 1;
                outer:
                while (dd < maxD && z + dd < D) {
                    for (int k = 0; k < w; k++) {
                        int j = (z + dd) * W + x + k;
                        if (open(x + k, z + dd) || used[j] || !sameKind(preset[j], preset[i])) break outer;
                    }
                    dd++;
                }
                float base = -Float.MAX_VALUE;
                boolean border = x == 0 || z == 0 || x + w >= W || z + dd >= D;
                for (int a = x - 1; a <= x + w; a++) {
                    for (int b = z - 1; b <= z + dd; b++) if (open(a, b)) base = Math.max(base, floor[b * W + a]);
                }
                if (base == -Float.MAX_VALUE) base = 0;
                float h;
                if (pre) h = preset[i];
                else {
                    h = base + 4.6f + rng.nextInt(5) * 0.9f;
                    if (border) h += 2.5f + rng.nextInt(3) * 1.2f;
                    if (rng.nextFloat() < 0.12f) h += 3f;
                }
                int st = rng.nextInt(WALLS.length);
                for (int a = x; a < x + w; a++) {
                    for (int b = z; b < z + dd; b++) {
                        int j = b * W + a;
                        used[j] = true;
                        top[j] = h;
                        style[j] = st;
                    }
                }
                buildingRects.add(new int[]{x, z, x + w, z + dd, st, Float.floatToIntBits(h), pre ? 1 : 0});
                d.world.add(new Solid(x, -4, z, x + w, h, z + dd, WALLS[st]));
            }
        }
    }

    private static boolean sameKind(float a, float b) {
        return (Float.isNaN(a) && Float.isNaN(b)) || a == b;
    }

    private float cellTop(int x, int z) {
        if (!in(x, z)) return -100;
        int i = z * W + x;
        if (open(x, z)) return floorMin[i];
        return top[i];
    }

    private void emitFloors() {
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                if (!open(x, z)) continue;
                int i = z * W + x;
                if (rampCell[i]) continue;
                float y = floor[i];
                Material m = floorMat[i];
                int c = floorColor(m, x, z);
                mesh.quad(x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z, c, m);
                // уступы к более низким соседним клеткам
                int[][] nb = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
                for (int[] n : nb) {
                    int nx = x + n[0], nz = z + n[1];
                    if (!open(nx, nz)) continue;
                    float ny = floorMin[nz * W + nx];
                    if (rampCell[nz * W + nx]) ny = floor[nz * W + nx] - 0.5f;
                    if (ny >= y - 0.02f) continue;
                    int lc = shade(Material.BLOCK.color, 0.92f);
                    float lo = ny;
                    if (n[1] == -1) mesh.quad(x, lo, z, x, y, z, x + 1, y, z, x + 1, lo, z, lc, Material.BLOCK);
                    if (n[0] == 1) mesh.quad(x + 1, lo, z, x + 1, y, z, x + 1, y, z + 1, x + 1, lo, z + 1, lc, Material.BLOCK);
                    if (n[1] == 1) mesh.quad(x + 1, lo, z + 1, x + 1, y, z + 1, x, y, z + 1, x, lo, z + 1, lc, Material.BLOCK);
                    if (n[0] == -1) mesh.quad(x, lo, z + 1, x, y, z + 1, x, y, z, x, lo, z, lc, Material.BLOCK);
                }
            }
        }
    }

    private int floorColor(Material m, int x, int z) {
        float n = MathUtil.hash(x / 3, 0, z / 3);
        int c = m.color;
        if (m == Material.SAND) c = mix(c, Material.SAND_DARK.color, n * 0.35f);
        if (m == Material.PAVING || m == Material.TILE) c = shade(c, 0.95f + n * 0.08f);
        return c;
    }

    private void emitBuildings() {
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int z = 0; z < D; z++) {
            for (int x = 0; x < W; x++) {
                if (open(x, z)) continue;
                int i = z * W + x;
                float t = top[i];
                Material wm = WALLS[style[i]];
                int wc = wallColor(style[i], x, z);
                // крыша
                int rc = shade(wc, 0.9f);
                mesh.quad(x, t, z, x, t, z + 1, x + 1, t, z + 1, x + 1, t, z, rc, wm);
                for (int k = 0; k < 4; k++) {
                    int nx = x + dirs[k][0], nz = z + dirs[k][1];
                    if (!in(nx, nz)) continue;
                    float lo = cellTop(nx, nz);
                    if (lo >= t - 0.01f) continue;
                    wallFace(x, z, k, lo, t, wc, wm);
                    // парапет на крыше
                    parapet(x, z, k, t, shade(wc, 0.97f), wm);
                }
            }
        }
        // фасады: окна, двери, навесы, лампы
        for (int[] r : buildingRects) facades(r);
        for (int[] r : buildingRects) roofProps(r);
    }

    private int wallColor(int st, int x, int z) {
        int base = WALLS[st].color;
        float n = MathUtil.hash(x / 4, st, z / 4);
        return shade(base, 0.96f + n * 0.06f);
    }

    /** Грань стены клетки (x,z) в сторону k от высоты lo до hi (разбита на ряды для запекания AO/света). */
    private void wallFace(int x, int z, int k, float lo, float hi, int c, Material m) {
        float[] rows = new float[16];
        int n = 0;
        rows[n++] = lo;
        float y = (float) Math.floor(lo) + 1;
        while (y < hi - 0.05f && n < 14) {
            if (y > lo + 0.05f) rows[n++] = y;
            y += y - lo < 4 ? 1f : 2.5f;
        }
        rows[n++] = hi;
        for (int r = 0; r < n - 1; r++) {
            float a = rows[r], b = rows[r + 1];
            int cc = a - lo < 0.35f ? shade(c, 0.86f) : c; // низ стены темнее («грязь»)
            switch (k) {
                case 0 -> mesh.quad(x, a, z, x, b, z, x + 1, b, z, x + 1, a, z, cc, m);
                case 1 -> mesh.quad(x + 1, a, z, x + 1, b, z, x + 1, b, z + 1, x + 1, a, z + 1, cc, m);
                case 2 -> mesh.quad(x + 1, a, z + 1, x + 1, b, z + 1, x, b, z + 1, x, a, z + 1, cc, m);
                default -> mesh.quad(x, a, z + 1, x, b, z + 1, x, b, z, x, a, z, cc, m);
            }
        }
    }

    private void parapet(int x, int z, int k, float t, int c, Material m) {
        float h = 0.38f, th = 0.22f;
        switch (k) {
            case 0 -> Shapes.box(mesh, x, t, z, x + 1, t + h, z + th, c, m, Shapes.ALL & ~Shapes.BOTTOM);
            case 1 -> Shapes.box(mesh, x + 1 - th, t, z, x + 1, t + h, z + 1, c, m, Shapes.ALL & ~Shapes.BOTTOM);
            case 2 -> Shapes.box(mesh, x, t, z + 1 - th, x + 1, t + h, z + 1, c, m, Shapes.ALL & ~Shapes.BOTTOM);
            default -> Shapes.box(mesh, x, t, z, x + th, t + h, z + 1, c, m, Shapes.ALL & ~Shapes.BOTTOM);
        }
    }

    /** Поставить «локальную систему стены»: начало в центре нижнего края грани на высоте y, +Z — наружу. */
    private void wallFrame(int x, int z, int k, float y) {
        mesh.identity();
        switch (k) {
            case 0 -> mesh.translate(x + 0.5f, y, z).rotY(MathUtil.PI);
            case 1 -> mesh.translate(x + 1, y, z + 0.5f).rotY(MathUtil.PI / 2);
            case 2 -> mesh.translate(x + 0.5f, y, z + 1);
            default -> mesh.translate(x, y, z + 0.5f).rotY(-MathUtil.PI / 2);
        }
    }

    private float[] outward(int x, int z, int k, float y, float off) {
        return switch (k) {
            case 0 -> new float[]{x + 0.5f, y, z - off};
            case 1 -> new float[]{x + 1 + off, y, z + 0.5f};
            case 2 -> new float[]{x + 0.5f, y, z + 1 + off};
            default -> new float[]{x - off, y, z + 0.5f};
        };
    }

    private void facades(int[] r) {
        int x0 = r[0], z0 = r[1], x1 = r[2], z1 = r[3], st = r[4];
        float h = Float.intBitsToFloat(r[5]);
        boolean landmark = r[6] == 1;
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        int wc = WALLS[st].color;
        int[] awn = AWNINGS[rng.nextInt(AWNINGS.length)];
        for (int k = 0; k < 4; k++) {
            // клетки вдоль стороны
            List<int[]> cells = new ArrayList<>();
            if (k == 0) for (int x = x0; x < x1; x++) cells.add(new int[]{x, z0});
            if (k == 2) for (int x = x0; x < x1; x++) cells.add(new int[]{x, z1 - 1});
            if (k == 1) for (int z = z0; z < z1; z++) cells.add(new int[]{x1 - 1, z});
            if (k == 3) for (int z = z0; z < z1; z++) cells.add(new int[]{x0, z});
            int phase = rng.nextInt(3);
            int idx = 0;
            boolean doorDone = false;
            for (int[] c : cells) {
                idx++;
                int nx = c[0] + dirs[k][0], nz = c[1] + dirs[k][1];
                if (!open(nx, nz)) continue;
                float fy = floorMin[nz * W + nx];
                if (h - fy < 3.6f) continue;
                // цоколь
                wallFrame(c[0], c[1], k, fy);
                Shapes.box(mesh, -0.5f, 0, 0, 0.5f, 0.32f, 0.07f, shade(wc, 0.78f), Material.BLOCK, Shapes.ALL & ~Shapes.BOTTOM & ~Shapes.NORTH);
                // окна/двери через каждые 3 клетки
                if ((idx + phase) % 3 != 0) {
                    if (rng.nextFloat() < 0.06f) crack(c[0], c[1], k, fy, h);
                    continue;
                }
                boolean narrowStreet = false;
                float roll = rng.nextFloat();
                if (!doorDone && roll < 0.22f && !rampCell[nz * W + nx]) {
                    door(c[0], c[1], k, fy, awn);
                    doorDone = true;
                } else {
                    window(c[0], c[1], k, fy + 2.0f, wc, roll < 0.5f, awn, roll > 0.82f);
                }
                if (h - fy > 7.8f) {
                    window(c[0], c[1], k, fy + 5.2f, wc, rng.nextBoolean(), awn, false);
                    if (rng.nextFloat() < 0.18f) balcony(c[0], c[1], k, fy + 4.9f, wc);
                }
                if (landmark && h - fy > 11) window(c[0], c[1], k, fy + 8.6f, wc, false, awn, false);
                if (rng.nextFloat() < 0.07f && h - fy > 6) banner(c[0], c[1], k, h - 0.6f, awn[0]);
            }
        }
        mesh.identity();
    }

    private void crack(int x, int z, int k, float fy, float h) {
        wallFrame(x, z, k, fy);
        float y = 0.6f + rng.nextFloat() * Math.min(3f, h - fy - 1.5f);
        int c = 0x8F7A62;
        float a = (rng.nextFloat() - 0.5f) * 0.6f;
        mesh.push().translate((rng.nextFloat() - 0.5f) * 0.5f, y, 0.012f).rotZ(a);
        mesh.faceZ(-0.25f, -0.015f, 0.25f, 0.015f, 0, c, Material.PAINT);
        mesh.quad(0.32f, 0.09f, 0, 0.32f, 0.11f, 0, 0.1f, 0.01f, 0, 0.1f, -0.01f, 0, c, Material.PAINT);
        mesh.pop();
    }

    private void window(int x, int z, int k, float y, int wc, boolean shutters, int[] awn, boolean awning) {
        wallFrame(x, z, k, y);
        boolean arch = rng.nextFloat() < 0.35f;
        float w = 0.9f, hh = 1.3f;
        int frame = shade(wc, 0.8f);
        // стекло чуть утоплено
        mesh.faceZ(-w / 2, 0, w / 2, hh, 0.01f, Material.GLASS.color, Material.GLASS);
        if (arch) mesh.tri(w / 2, hh, 0.01f, 0, hh + 0.35f, 0.01f, -w / 2, hh, 0.01f, Material.GLASS.color, Material.GLASS);
        // рамка
        Shapes.box(mesh, -w / 2 - 0.1f, -0.1f, 0, w / 2 + 0.1f, 0, 0.16f, shade(wc, 0.88f), Material.BLOCK); // подоконник
        Shapes.box(mesh, -w / 2 - 0.08f, 0, 0, -w / 2, hh, 0.06f, frame, Material.BLOCK);
        Shapes.box(mesh, w / 2, 0, 0, w / 2 + 0.08f, hh, 0.06f, frame, Material.BLOCK);
        if (!arch) Shapes.box(mesh, -w / 2 - 0.08f, hh, 0, w / 2 + 0.08f, hh + 0.1f, 0.06f, frame, Material.BLOCK);
        else {
            mesh.push().translate(-w / 4 - 0.02f, hh + 0.17f, 0.03f).rotZ(0.66f);
            Shapes.cbox(mesh, 0, 0, 0, 0.62f, 0.08f, 0.06f, frame, Material.BLOCK);
            mesh.pop().push().translate(w / 4 + 0.02f, hh + 0.17f, 0.03f).rotZ(-0.66f);
            Shapes.cbox(mesh, 0, 0, 0, 0.62f, 0.08f, 0.06f, frame, Material.BLOCK);
            mesh.pop();
        }
        // переплёт
        Shapes.box(mesh, -0.025f, 0, 0.01f, 0.025f, hh, 0.04f, frame, Material.WOOD_DARK);
        if (shutters) {
            int sc = rng.nextBoolean() ? 0x4F87A8 : (rng.nextBoolean() ? 0x6E9C5A : 0x9C6B45);
            mesh.push().translate(-w / 2 - 0.08f, 0, 0.05f).rotY(-0.5f);
            Shapes.box(mesh, -0.48f, 0.02f, 0, 0, hh - 0.02f, 0.04f, sc, Material.WOOD);
            mesh.pop().push().translate(w / 2 + 0.08f, 0, 0.05f).rotY(0.5f);
            Shapes.box(mesh, 0, 0.02f, 0, 0.48f, hh - 0.02f, 0.04f, sc, Material.WOOD);
            mesh.pop();
        }
        if (rng.nextFloat() < 0.3f) { // цветы на подоконнике
            Shapes.box(mesh, -0.35f, 0, 0.04f, 0.35f, 0.16f, 0.2f, 0xB5653F, Material.ROOF);
            mesh.wind = 0.25f;
            for (int i = 0; i < 3; i++) {
                int fc = i == 1 ? 0xE85D75 : 0x5E9A45;
                Shapes.sphere(mesh, -0.22f + i * 0.22f, 0.24f, 0.12f, 0.13f, 0.12f, 0.1f, 0, fc, Material.FOLIAGE);
            }
            mesh.wind = 0;
        }
        if (awning) awning(-w / 2 - 0.25f, w / 2 + 0.25f, hh + 0.5f, 0.8f, awn);
    }

    private void awning(float xa, float xb, float y, float depth, int[] colors) {
        mesh.wind = 0.35f;
        int strips = 6;
        for (int i = 0; i < strips; i++) {
            float a = xa + (xb - xa) * i / strips, b = xa + (xb - xa) * (i + 1) / strips;
            int c = colors[i % 2];
            mesh.quad(a, y, 0.02f, a, y - 0.45f, depth, b, y - 0.45f, depth, b, y, 0.02f, c, Material.FABRIC);
            mesh.quad(b, y, 0.02f, b, y - 0.45f, depth, a, y - 0.45f, depth, a, y, 0.02f, shade(c, 0.85f), Material.FABRIC);
            // фестоны
            mesh.tri(a, y - 0.45f, depth, (a + b) / 2, y - 0.62f, depth, b, y - 0.45f, depth, c, Material.FABRIC);
            mesh.tri(b, y - 0.45f, depth, (a + b) / 2, y - 0.62f, depth, a, y - 0.45f, depth, c, Material.FABRIC);
        }
        mesh.wind = 0;
        Shapes.box(mesh, xa, y - 0.04f, 0, xa + 0.04f, y, depth, 0x5A4632, Material.METAL_DARK);
        Shapes.box(mesh, xb - 0.04f, y - 0.04f, 0, xb, y, depth, 0x5A4632, Material.METAL_DARK);
    }

    private void door(int x, int z, int k, float fy, int[] awn) {
        wallFrame(x, z, k, fy);
        int wood = rng.nextBoolean() ? 0x8A5A36 : 0x5D7D8C;
        float w = 1.1f, h = 2.25f;
        Shapes.box(mesh, -w / 2 - 0.14f, 0, 0, w / 2 + 0.14f, 0.14f, 0.45f, 0xCDB79A, Material.BLOCK); // ступенька
        Shapes.box(mesh, -w / 2, 0.14f, 0.0f, w / 2, h, 0.03f, wood, Material.WOOD);
        for (int i = 0; i < 3; i++) {
            float yy = 0.45f + i * 0.62f;
            Shapes.box(mesh, -w / 2 + 0.08f, yy, 0.03f, w / 2 - 0.08f, yy + 0.05f, 0.06f, shade(wood, 0.8f), Material.WOOD);
        }
        Shapes.box(mesh, w / 2 - 0.22f, 1.05f, 0.03f, w / 2 - 0.14f, 1.13f, 0.1f, 0xD8B04A, Material.METAL);
        int frame = 0xC9B08E;
        Shapes.box(mesh, -w / 2 - 0.14f, 0.14f, 0, -w / 2, h + 0.12f, 0.1f, frame, Material.BLOCK);
        Shapes.box(mesh, w / 2, 0.14f, 0, w / 2 + 0.14f, h + 0.12f, 0.1f, frame, Material.BLOCK);
        Shapes.box(mesh, -w / 2 - 0.2f, h + 0.12f, 0, w / 2 + 0.2f, h + 0.34f, 0.14f, frame, Material.BLOCK);
        if (rng.nextFloat() < 0.6f) {
            // фонарь над дверью
            Shapes.box(mesh, -0.04f, h + 0.45f, 0, 0.04f, h + 0.5f, 0.3f, 0x3E3A36, Material.METAL_DARK);
            Shapes.cbox(mesh, 0, h + 0.36f, 0.3f, 0.16f, 0.22f, 0.16f, Material.LAMP.color, Material.LAMP);
            Shapes.cylinder(mesh, 0, h + 0.47f, 0.3f, 0.13f, 0.0f, 0.12f, 4, 0x3E3A36, Material.METAL_DARK, false);
            float[] p = outward(x, z, k, fy + h + 0.36f, 0.4f);
            light(p[0], p[1], p[2], 6.5f, 0.9f);
        } else if (rng.nextFloat() < 0.6f) {
            awning(-w / 2 - 0.4f, w / 2 + 0.4f, h + 0.6f, 1.0f, awn);
        }
    }

    private void balcony(int x, int z, int k, float y, int wc) {
        wallFrame(x, z, k, y);
        Shapes.box(mesh, -0.9f, -0.12f, 0, 0.9f, 0.0f, 0.75f, shade(wc, 0.85f), Material.BLOCK);
        int rail = 0x4A403A;
        for (int i = 0; i <= 6; i++) {
            float xx = -0.85f + i * 0.283f;
            Shapes.box(mesh, xx - 0.02f, 0, 0.68f, xx + 0.02f, 0.85f, 0.72f, rail, Material.METAL_DARK);
        }
        Shapes.box(mesh, -0.9f, 0.85f, 0.66f, 0.9f, 0.9f, 0.74f, rail, Material.METAL_DARK);
        Shapes.box(mesh, -0.9f, 0.85f, 0, -0.86f, 0.9f, 0.74f, rail, Material.METAL_DARK);
        Shapes.box(mesh, 0.86f, 0.85f, 0, 0.9f, 0.9f, 0.74f, rail, Material.METAL_DARK);
        if (rng.nextBoolean()) {
            mesh.wind = 0.3f;
            Shapes.sphere(mesh, -0.55f, 0.25f, 0.4f, 0.28f, 0.3f, 0.25f, 0, 0x5E9A45, Material.FOLIAGE);
            mesh.wind = 0;
        }
    }

    private void banner(int x, int z, int k, float y, int c) {
        wallFrame(x, z, k, y);
        mesh.wind = 0.6f;
        float w = 0.7f, len = 2.6f;
        mesh.quad(-w / 2, 0, 0.05f, -w / 2, -len, 0.06f, w / 2, -len, 0.06f, w / 2, 0, 0.05f, c, Material.FABRIC);
        mesh.tri(-w / 2, -len, 0.06f, 0, -len - 0.4f, 0.06f, w / 2, -len, 0.06f, c, Material.FABRIC);
        mesh.quad(-w * 0.2f, -0.7f, 0.07f, -w * 0.2f, -1.2f, 0.07f, w * 0.2f, -1.2f, 0.07f, w * 0.2f, -0.7f, 0.07f, 0xF2D88A, Material.FABRIC);
        mesh.wind = 0;
        Shapes.box(mesh, -w / 2 - 0.05f, -0.04f, 0, w / 2 + 0.05f, 0.04f, 0.1f, 0x5A4632, Material.WOOD_DARK);
    }

    private void roofProps(int[] r) {
        int x0 = r[0], z0 = r[1], x1 = r[2], z1 = r[3], st = r[4];
        float h = Float.intBitsToFloat(r[5]);
        int w = x1 - x0, dd = z1 - z0;
        int wc = WALLS[st].color;
        float cx = (x0 + x1) / 2f, cz = (z0 + z1) / 2f;
        mesh.identity();
        if (r[6] == 1) {
            // башня-ориентир: купол со шпилем
            float rad = Math.min(w, dd) * 0.42f;
            Shapes.cylinder(mesh, cx, h, cz, rad + 0.2f, rad + 0.2f, 0.5f, 16, shade(wc, 0.9f), Material.BLOCK, true);
            Shapes.dome(mesh, cx, h + 0.5f, cz, rad, 16, 5, 0x5FA3B8, Material.ROOF);
            Shapes.cylinder(mesh, cx, h + 0.5f + rad, cz, 0.12f, 0.02f, 1.6f, 6, 0xD8B04A, Material.METAL, false);
            Shapes.sphere(mesh, cx, h + 0.5f + rad + 0.7f, cz, 0.16f, 0.16f, 0.16f, 0, 0xD8B04A, Material.METAL);
            return;
        }
        float roll = rng.nextFloat();
        if (w >= 4 && dd >= 4 && roll < 0.14f) {
            float rad = Math.min(w, dd) * 0.38f;
            Shapes.cylinder(mesh, cx, h, cz, rad, rad, 0.4f, 12, shade(wc, 0.92f), Material.BLOCK, true);
            Shapes.dome(mesh, cx, h + 0.4f, cz, rad, 12, 4, rng.nextBoolean() ? 0xEDE3D0 : 0x6FAFC0, Material.ROOF);
        } else if (w >= 3 && dd >= 3 && roll < 0.36f) {
            // бак для воды на ножках
            float tx = x0 + 1.2f + rng.nextFloat() * (w - 2.4f), tz = z0 + 1.2f + rng.nextFloat() * (dd - 2.4f);
            for (int i = 0; i < 4; i++) {
                float lx = tx + (i % 2 == 0 ? -0.45f : 0.45f), lz = tz + (i < 2 ? -0.45f : 0.45f);
                Shapes.box(mesh, lx - 0.05f, h, lz - 0.05f, lx + 0.05f, h + 1.0f, lz + 0.05f, 0x5B6670, Material.METAL_DARK);
            }
            Shapes.cylinder(mesh, tx, h + 1.0f, tz, 0.7f, 0.7f, 1.1f, 10, 0x9FB0B8, Material.METAL, true);
            Shapes.cylinder(mesh, tx, h + 2.1f, tz, 0.72f, 0.2f, 0.3f, 10, 0x8C9AA3, Material.METAL, false);
        } else if (w >= 3 && dd >= 2 && roll < 0.55f) {
            // будка выхода на крышу
            float bx = x0 + 0.6f, bz = z0 + 0.6f;
            Shapes.box(mesh, bx, h, bz, bx + 1.8f, h + 2.0f, bz + 1.6f, shade(wc, 0.95f), WALLS[st], Shapes.ALL & ~Shapes.BOTTOM);
            Shapes.box(mesh, bx - 0.1f, h + 2.0f, bz - 0.1f, bx + 1.9f, h + 2.15f, bz + 1.7f, shade(wc, 0.85f), Material.BLOCK);
            Shapes.box(mesh, bx + 0.5f, h, bz + 1.6f, bx + 1.3f, h + 1.7f, bz + 1.63f, 0x8A5A36, Material.WOOD);
        } else if (roll < 0.7f) {
            // антенна и бельевая верёвка
            float ax = x0 + 0.5f + rng.nextFloat() * (w - 1), az = z0 + 0.5f + rng.nextFloat() * (dd - 1);
            Shapes.cylinder(mesh, ax, h, az, 0.04f, 0.03f, 2.4f, 4, 0x6B6B6B, Material.METAL_DARK, false);
            Shapes.box(mesh, ax - 0.5f, h + 2.0f, az - 0.02f, ax + 0.5f, h + 2.04f, az + 0.02f, 0x6B6B6B, Material.METAL_DARK);
            Shapes.box(mesh, ax - 0.35f, h + 1.6f, az - 0.02f, ax + 0.35f, h + 1.64f, az + 0.02f, 0x6B6B6B, Material.METAL_DARK);
        }
        if (rng.nextFloat() < 0.25f && w >= 2) {
            // ковры сушатся на перилах
            mesh.wind = 0.5f;
            float rx = x0 + 0.3f;
            int c = AWNINGS[rng.nextInt(AWNINGS.length)][0];
            mesh.quad(rx, h + 0.38f, z0 + 0.05f, rx, h - 1.1f, z0 - 0.05f, rx + 1.2f, h - 1.1f, z0 - 0.05f, rx + 1.2f, h + 0.38f, z0 + 0.05f, c, Material.CARPET);
            mesh.quad(rx + 1.2f, h + 0.38f, z0 + 0.05f, rx + 1.2f, h - 1.1f, z0 - 0.05f, rx, h - 1.1f, z0 - 0.05f, rx, h + 0.38f, z0 + 0.05f, c, Material.CARPET);
            mesh.wind = 0;
        }
    }
}
