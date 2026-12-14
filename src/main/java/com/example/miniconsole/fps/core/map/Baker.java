package com.example.miniconsole.fps.core.map;

import com.example.miniconsole.fps.core.mesh.Mesh;
import com.example.miniconsole.fps.core.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Запекание освещения в вершины: мягкое затенение углов (ambient occlusion) лучами по геометрии карты
 * и тёплый свет фонарей с проверкой видимости. Потом сетка режется на квадраты 16 м для отсечения.
 */
public final class Baker {
    private Baker() {}

    public static final float CHUNK = 16f;
    private static final int RAYS = 10;
    private static final float AO_DIST = 2.4f;

    public static void bake(MapData d, Mesh mesh) {
        World w = d.world;
        if (w.solids.isEmpty()) return;
        w.build();
        World.Hit hit = new World.Hit();
        Map<Long, float[]> cache = new HashMap<>();
        float[] dirs = hemisphere();
        float[] v = mesh.v;
        for (int i = 0; i < mesh.count; i++) {
            int o = i * Mesh.STRIDE;
            float px = v[o], py = v[o + 1], pz = v[o + 2], nx = v[o + 7], ny = v[o + 8], nz = v[o + 9];
            long key = key(px, py, pz, nx, ny, nz);
            float[] res = cache.get(key);
            if (res == null) {
                res = new float[]{ao(w, hit, dirs, px, py, pz, nx, ny, nz), lamp(d, w, hit, px, py, pz, nx, ny, nz)};
                cache.put(key, res);
            }
            v[o + 11] = res[0];
            mesh.lamp[i] = res[1];
        }
        split(d, mesh);
    }

    private static long key(float x, float y, float z, float nx, float ny, float nz) {
        long a = Math.round(x * 50) & 0xFFFFF, b = Math.round(y * 50) & 0xFFFF, c = Math.round(z * 50) & 0xFFFFF;
        long n = ((Math.round(nx * 3) + 3) * 49 + (Math.round(ny * 3) + 3) * 7 + (Math.round(nz * 3) + 3)) & 0x1FF;
        return a | (b << 20) | (c << 36) | (n << 55);
    }

    /** Направления в полусфере вокруг +Z (косинусное распределение). */
    private static float[] hemisphere() {
        float[] out = new float[RAYS * 3];
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < RAYS; i++) {
            double r = Math.sqrt((i + 0.5) / RAYS);
            double a = i * golden;
            float x = (float) (Math.cos(a) * r), y = (float) (Math.sin(a) * r);
            float z = (float) Math.sqrt(Math.max(0, 1 - x * x - y * y));
            out[i * 3] = x;
            out[i * 3 + 1] = y;
            out[i * 3 + 2] = z;
        }
        return out;
    }

    private static float ao(World w, World.Hit hit, float[] dirs, float px, float py, float pz, float nx, float ny, float nz) {
        // базис вокруг нормали
        float tx, ty, tz;
        if (Math.abs(ny) < 0.9f) { tx = -nz; ty = 0; tz = nx; } else { tx = 1; ty = 0; tz = 0; }
        float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        tx /= tl; ty /= tl; tz /= tl;
        float bx = ny * tz - nz * ty, by = nz * tx - nx * tz, bz = nx * ty - ny * tx;
        float ox = px + nx * 0.03f, oy = py + ny * 0.03f, oz = pz + nz * 0.03f;
        float occ = 0;
        for (int i = 0; i < RAYS; i++) {
            float a = dirs[i * 3], b = dirs[i * 3 + 1], c = dirs[i * 3 + 2];
            float dx = tx * a + bx * b + nx * c, dy = ty * a + by * b + ny * c, dz = tz * a + bz * b + nz * c;
            if (w.raycast(ox, oy, oz, dx, dy, dz, AO_DIST, hit, false)) occ += 1f - hit.t / AO_DIST * 0.7f;
        }
        float ao = 1f - 0.8f * occ / RAYS;
        return Math.max(0.25f, ao);
    }

    private static float lamp(MapData d, World w, World.Hit hit, float px, float py, float pz, float nx, float ny, float nz) {
        float sum = 0;
        for (MapData.Light l : d.lights) {
            float dx = l.x() - px, dy = l.y() - py, dz = l.z() - pz;
            float dist2 = dx * dx + dy * dy + dz * dz;
            if (dist2 > l.radius() * l.radius()) continue;
            float dist = (float) Math.sqrt(dist2);
            if (dist < 1e-3f) { sum += l.power(); continue; }
            float ndl = (dx * nx + dy * ny + dz * nz) / dist;
            if (ndl <= 0) continue;
            float ox = px + nx * 0.05f, oy = py + ny * 0.05f, oz = pz + nz * 0.05f;
            if (w.raycast(ox, oy, oz, dx / dist, dy / dist, dz / dist, dist - 0.35f, hit, false)) continue;
            float f = 1f - dist / l.radius();
            sum += l.power() * ndl * f * f;
        }
        return Math.min(1.5f, sum);
    }

    /** Разрезать на квадраты по центру треугольника. */
    private static void split(MapData d, Mesh mesh) {
        int cw = (int) Math.ceil(DustMap.W / CHUNK) + 2, cd = (int) Math.ceil(DustMap.D / CHUNK) + 2;
        Mesh[] parts = new Mesh[cw * cd];
        float[][] bounds = new float[cw * cd][];
        float[] v = mesh.v;
        for (int t = 0; t < mesh.count / 3; t++) {
            int o = t * 3 * Mesh.STRIDE;
            float cx = (v[o] + v[o + Mesh.STRIDE] + v[o + 2 * Mesh.STRIDE]) / 3f;
            float cz = (v[o + 2] + v[o + 2 + Mesh.STRIDE] + v[o + 2 + 2 * Mesh.STRIDE]) / 3f;
            int ix = Math.max(0, Math.min(cw - 1, (int) Math.floor(cx / CHUNK) + 1));
            int iz = Math.max(0, Math.min(cd - 1, (int) Math.floor(cz / CHUNK) + 1));
            int k = iz * cw + ix;
            if (parts[k] == null) {
                parts[k] = new Mesh();
                bounds[k] = new float[]{1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
            }
            Mesh pm = parts[k];
            for (int j = 0; j < 3; j++) {
                int src = o + j * Mesh.STRIDE;
                pm.appendVertex(v, src, mesh.lamp[t * 3 + j]);
                float[] bb = bounds[k];
                bb[0] = Math.min(bb[0], v[src]);
                bb[1] = Math.min(bb[1], v[src + 1]);
                bb[2] = Math.min(bb[2], v[src + 2]);
                bb[3] = Math.max(bb[3], v[src]);
                bb[4] = Math.max(bb[4], v[src + 1]);
                bb[5] = Math.max(bb[5], v[src + 2]);
            }
        }
        for (int k = 0; k < parts.length; k++) {
            if (parts[k] == null) continue;
            float[] bb = bounds[k];
            d.chunks.add(new MapData.Chunk(bb[0], bb[2], bb[3], bb[5], bb[1], bb[4], parts[k]));
        }
    }
}
