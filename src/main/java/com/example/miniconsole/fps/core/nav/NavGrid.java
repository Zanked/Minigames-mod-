package com.example.miniconsole.fps.core.nav;

import com.example.miniconsole.fps.core.MathUtil;
import com.example.miniconsole.fps.core.map.MapData;
import com.example.miniconsole.fps.core.world.World;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Навигационная сетка 1 м: проходимые клетки с высотой пола, переходы (шаг/прыжок/спрыгивание),
 * укрытия по 8 направлениям, зона карты для каждой клетки. A* с бинарной кучей без аллокаций,
 * сглаживание пути «натягиванием нити», дополнительная стоимость клеток (огонь, опасные места, обход).
 */
public final class NavGrid {
    public final MapData map;
    public final int w, d;
    public final float[] h;          // высота пола или NaN
    public final boolean[] walk;
    public final byte[] cover;       // бит k: укрытие в направлении k (0 = -Z, по часовой)
    public final byte[] lowCover;
    public final int[] zone;
    public final float[] extra;      // доп. стоимость (обновляется ИИ)
    private final float[] g;
    private final int[] from, stamp, heapIdx;
    private final int[] heap;
    private final float[] f;
    private int heapSize, gen;

    static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    static final int[] DZ = {-1, -1, 0, 1, 1, 1, 0, -1};

    public NavGrid(MapData map) {
        this.map = map;
        w = map.gw;
        d = map.gd;
        int n = w * d;
        h = new float[n];
        walk = new boolean[n];
        cover = new byte[n];
        lowCover = new byte[n];
        zone = new int[n];
        extra = new float[n];
        g = new float[n];
        f = new float[n];
        from = new int[n];
        stamp = new int[n];
        heapIdx = new int[n];
        heap = new int[n];
        World world = map.world;
        float hw = 0.3f;
        for (int z = 0; z < d; z++) {
            for (int x = 0; x < w; x++) {
                int i = z * w + x;
                float y = map.floor[i];
                h[i] = y;
                if (Float.isNaN(y)) continue;
                float cx = x + 0.5f, cz = z + 0.5f;
                // точная высота пола (пандусы) лучом вниз
                float fy = world.floorBelow(cx, cz, y + 1.2f);
                if (fy > y - 1.5f) h[i] = fy;
                walk[i] = world.boxFree(cx - hw, h[i] + 0.06f, cz - hw, cx + hw, h[i] + 1.7f, cz + hw);
                MapData.Zone zn = map.zoneAt(cx, cz);
                zone[i] = zn == null ? -1 : zn.index;
            }
        }
        // укрытия
        World.Hit hit = new World.Hit();
        for (int i = 0; i < n; i++) {
            if (!walk[i]) continue;
            float cx = i % w + 0.5f, cz = i / w + 0.5f, y = h[i];
            int hi = 0, lo = 0;
            for (int k = 0; k < 8; k++) {
                float dx = DX[k], dz = DZ[k];
                float l = (float) Math.sqrt(dx * dx + dz * dz);
                dx /= l;
                dz /= l;
                boolean high = world.raycast(cx, y + 1.45f, cz, dx, 0, dz, 1.6f, hit, false);
                boolean low = world.raycast(cx, y + 0.75f, cz, dx, 0, dz, 1.6f, hit, false);
                if (high) hi |= 1 << k;
                else if (low) lo |= 1 << k;
            }
            cover[i] = (byte) hi;
            lowCover[i] = (byte) lo;
        }
    }

    public int index(float x, float z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        if (ix < 0 || iz < 0 || ix >= w || iz >= d) return -1;
        return iz * w + ix;
    }

    /** Ближайшая проходимая клетка к точке (поиск по спирали). */
    public int nearestWalkable(float x, float z) {
        int c = index(x, z);
        if (c >= 0 && walk[c]) return c;
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        for (int r = 1; r < 8; r++) {
            int best = -1;
            float bd = 1e9f;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int ix = cx + dx, iz = cz + dz;
                    if (ix < 0 || iz < 0 || ix >= w || iz >= d) continue;
                    int i = iz * w + ix;
                    if (!walk[i]) continue;
                    float dd = dx * dx + dz * dz;
                    if (dd < bd) {
                        bd = dd;
                        best = i;
                    }
                }
            }
            if (best >= 0) return best;
        }
        return -1;
    }

    public float cx(int i) {
        return i % w + 0.5f;
    }

    public float cz(int i) {
        return i / w + 0.5f;
    }

    /** Можно ли перейти из клетки a в соседнюю b: 0 — нет, 1 — шаг, 2 — прыжок, 3 — спрыгнуть. */
    public int link(int a, int b) {
        if (!walk[b]) return 0;
        float dh = h[b] - h[a];
        if (Math.abs(dh) <= 0.56f) return 1;
        if (dh > 0 && dh <= 1.12f) return 2;
        if (dh < 0 && dh >= -3.2f) return 3;
        return 0;
    }

    /** Путь A*. Возвращает список клеток от старта до цели (включительно) или пустой. */
    public List<Integer> path(int start, int goal, float extraWeight, int maxIter) {
        List<Integer> out = new ArrayList<>();
        if (start < 0 || goal < 0 || !walk[start] || !walk[goal]) return out;
        gen++;
        heapSize = 0;
        g[start] = 0;
        from[start] = -1;
        stamp[start] = gen;
        push(start, heur(start, goal));
        int iter = 0, best = start;
        float bestH = heur(start, goal);
        while (heapSize > 0 && iter++ < maxIter) {
            int c = pop();
            if (c == goal) {
                best = goal;
                break;
            }
            float hc = heur(c, goal);
            if (hc < bestH) {
                bestH = hc;
                best = c;
            }
            int x = c % w, z = c / w;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], nz = z + DZ[k];
                if (nx < 0 || nz < 0 || nx >= w || nz >= d) continue;
                int nb = nz * w + nx;
                int lk = link(c, nb);
                if (lk == 0) continue;
                boolean diag = DX[k] != 0 && DZ[k] != 0;
                if (diag && (link(c, z * w + nx) != 1 || link(c, nz * w + x) != 1)) continue;
                float cost = diag ? 1.4142f : 1f;
                if (lk == 2) cost += 2.5f;
                if (lk == 3) cost += 0.6f;
                cost += extra[nb] * extraWeight;
                // у стен идти чуть дороже — путь получается по центру прохода
                if (cover[nb] != 0) cost += 0.15f;
                float ng = g[c] + cost;
                if (stamp[nb] != gen || ng < g[nb]) {
                    boolean fresh = stamp[nb] != gen;
                    stamp[nb] = gen;
                    g[nb] = ng;
                    from[nb] = c;
                    float fv = ng + heur(nb, goal);
                    if (fresh) push(nb, fv);
                    else decrease(nb, fv);
                }
            }
        }
        int c = best;
        while (c >= 0) {
            out.add(c);
            c = from[c];
            if (out.size() > 4000) break;
        }
        java.util.Collections.reverse(out);
        return out;
    }

    private float heur(int a, int b) {
        int ax = a % w, az = a / w, bx = b % w, bz = b / w;
        int dx = Math.abs(ax - bx), dz = Math.abs(az - bz);
        return (dx + dz) + (1.4142f - 2f) * Math.min(dx, dz);
    }

    private void push(int c, float fv) {
        f[c] = fv;
        heap[heapSize] = c;
        heapIdx[c] = heapSize;
        up(heapSize++);
    }

    private void decrease(int c, float fv) {
        f[c] = fv;
        up(heapIdx[c]);
    }

    private int pop() {
        int top = heap[0];
        heap[0] = heap[--heapSize];
        heapIdx[heap[0]] = 0;
        down(0);
        heapIdx[top] = -1;
        return top;
    }

    private void up(int i) {
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (f[heap[p]] <= f[heap[i]]) break;
            swap(i, p);
            i = p;
        }
    }

    private void down(int i) {
        while (true) {
            int l = i * 2 + 1, r = l + 1, s = i;
            if (l < heapSize && f[heap[l]] < f[heap[s]]) s = l;
            if (r < heapSize && f[heap[r]] < f[heap[s]]) s = r;
            if (s == i) return;
            swap(i, s);
            i = s;
        }
    }

    private void swap(int a, int b) {
        int t = heap[a];
        heap[a] = heap[b];
        heap[b] = t;
        heapIdx[heap[a]] = a;
        heapIdx[heap[b]] = b;
    }

    /** Прямой проход по сетке без препятствий и крутых перепадов (для сглаживания пути). */
    public boolean straight(int a, int b) {
        float ax = cx(a), az = cz(a), bx = cx(b), bz = cz(b);
        float dist = MathUtil.dist2(ax, az, bx, bz);
        int steps = (int) (dist / 0.35f) + 1;
        int prev = a;
        for (int s = 1; s <= steps; s++) {
            float t = (float) s / steps;
            float x = MathUtil.lerp(ax, bx, t), z = MathUtil.lerp(az, bz, t);
            // проверяем с запасом в стороны (ширина игрока)
            for (int o = -1; o <= 1; o++) {
                float ox = x + (bz - az) / Math.max(dist, 0.01f) * 0.3f * o, oz = z - (bx - ax) / Math.max(dist, 0.01f) * 0.3f * o;
                int c = index(ox, oz);
                if (c < 0 || !walk[c]) return false;
                if (o == 0) {
                    if (c != prev && Math.abs(h[c] - h[prev]) > 0.56f) return false;
                    if (extra[c] > 4) return false;
                    prev = c;
                }
            }
        }
        return true;
    }

    /** Сгладить путь до списка точек-ориентиров (x, y, z). */
    public List<float[]> smooth(List<Integer> cells) {
        List<float[]> pts = new ArrayList<>();
        if (cells.isEmpty()) return pts;
        int i = 0;
        while (i < cells.size() - 1) {
            int j = Math.min(cells.size() - 1, i + 24);
            while (j > i + 1 && !straight(cells.get(i), cells.get(j))) j--;
            int c = cells.get(j);
            pts.add(new float[]{cx(c), h[c], cz(c), link(cells.get(j - 1), c) == 2 ? 1 : 0});
            i = j;
        }
        return pts;
    }

    /** Случайная проходимая клетка в зоне. */
    public int randomInZone(String key, java.util.Random rng) {
        MapData.Zone z = null;
        for (MapData.Zone zn : map.zones) if (zn.key.equals(key)) z = zn;
        if (z == null) return -1;
        for (int t = 0; t < 40; t++) {
            float x = z.x0 + rng.nextFloat() * (z.x1 - z.x0), zz = z.z0 + rng.nextFloat() * (z.z1 - z.z0);
            int c = index(x, zz);
            if (c >= 0 && walk[c]) return c;
        }
        return nearestWalkable(z.cx(), z.cz());
    }

    public void clearExtra() {
        Arrays.fill(extra, 0);
    }

    public int coverCount(int c) {
        return Integer.bitCount(cover[c] & 255);
    }
}
