package com.example.miniconsole.fps.core.world;

import java.util.ArrayList;
import java.util.List;

/**
 * Геометрия столкновений карты: набор тел + равномерная сетка для быстрых лучей и запросов.
 * Используется физикой игроков, пулями, гранатами, зрением ботов и запеканием освещения.
 */
public final class World {
    public static final float CELL = 4f;
    public final List<Solid> solids = new ArrayList<>();
    public float minX, minZ, maxX, maxZ;
    private int gw, gh;
    private int[][] cells;
    private int stampCounter;
    private final float[] nTmp = new float[3];

    public void add(Solid s) {
        solids.add(s);
    }

    /** Построить сетку после добавления всех тел. */
    public void build() {
        minX = minZ = Float.MAX_VALUE;
        maxX = maxZ = -Float.MAX_VALUE;
        for (Solid s : solids) {
            minX = Math.min(minX, s.x0);
            minZ = Math.min(minZ, s.z0);
            maxX = Math.max(maxX, s.x1);
            maxZ = Math.max(maxZ, s.z1);
        }
        gw = (int) Math.ceil((maxX - minX) / CELL) + 1;
        gh = (int) Math.ceil((maxZ - minZ) / CELL) + 1;
        List<List<Integer>> tmp = new ArrayList<>(gw * gh);
        for (int i = 0; i < gw * gh; i++) tmp.add(new ArrayList<>());
        for (int i = 0; i < solids.size(); i++) {
            Solid s = solids.get(i);
            int cx0 = cx(s.x0), cx1 = cx(s.x1), cz0 = cz(s.z0), cz1 = cz(s.z1);
            for (int x = cx0; x <= cx1; x++) for (int z = cz0; z <= cz1; z++) tmp.get(z * gw + x).add(i);
        }
        cells = new int[gw * gh][];
        for (int i = 0; i < cells.length; i++) {
            List<Integer> l = tmp.get(i);
            int[] a = new int[l.size()];
            for (int j = 0; j < a.length; j++) a[j] = l.get(j);
            cells[i] = a;
        }
    }

    private int cx(float x) {
        int v = (int) Math.floor((x - minX) / CELL);
        return v < 0 ? 0 : (v >= gw ? gw - 1 : v);
    }

    private int cz(float z) {
        int v = (int) Math.floor((z - minZ) / CELL);
        return v < 0 ? 0 : (v >= gh ? gh - 1 : v);
    }

    /** Результат луча. */
    public static final class Hit {
        public float t = -1, nx, ny, nz;
        public Solid solid;

        public boolean hit() {
            return solid != null;
        }
    }

    /**
     * Луч из (ox,oy,oz) по единичному направлению (dx,dy,dz) до maxDist.
     * {@code moveOnly} — учитывать только тела, мешающие движению; иначе — только те, что держат пули/взгляд.
     */
    public boolean raycast(float ox, float oy, float oz, float dx, float dy, float dz, float maxDist, Hit out, boolean moveOnly) {
        out.t = -1;
        out.solid = null;
        int stamp = ++stampCounter;
        float best = maxDist;
        // DDA по сетке
        float fx = (ox - minX) / CELL, fz = (oz - minZ) / CELL;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        int stepX = dx > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        float tDeltaX = Math.abs(dx) < 1e-9f ? Float.MAX_VALUE : CELL / Math.abs(dx);
        float tDeltaZ = Math.abs(dz) < 1e-9f ? Float.MAX_VALUE : CELL / Math.abs(dz);
        float tMaxX = Math.abs(dx) < 1e-9f ? Float.MAX_VALUE : ((dx > 0 ? (ix + 1 - fx) : (fx - ix)) * CELL / Math.abs(dx));
        float tMaxZ = Math.abs(dz) < 1e-9f ? Float.MAX_VALUE : ((dz > 0 ? (iz + 1 - fz) : (fz - iz)) * CELL / Math.abs(dz));
        float tCell = 0;
        int guard = 0;
        while (tCell <= best && guard++ < 4096) {
            if (ix >= 0 && iz >= 0 && ix < gw && iz < gh) {
                for (int si : cells[iz * gw + ix]) {
                    Solid s = solids.get(si);
                    if (s.stamp == stamp) continue;
                    s.stamp = stamp;
                    if (moveOnly ? !s.blocksMove : !s.blocksBullets) continue;
                    float t = s.raycast(ox, oy, oz, dx, dy, dz, best, nTmp);
                    if (t >= 0 && t < best) {
                        best = t;
                        out.t = t;
                        out.solid = s;
                        out.nx = nTmp[0];
                        out.ny = nTmp[1];
                        out.nz = nTmp[2];
                    }
                }
            } else if ((stepX > 0 && ix >= gw) || (stepX < 0 && ix < 0) || (stepZ > 0 && iz >= gh) || (stepZ < 0 && iz < 0)) {
                break;
            }
            if (tMaxX < tMaxZ) {
                tCell = tMaxX;
                tMaxX += tDeltaX;
                ix += stepX;
            } else {
                tCell = tMaxZ;
                tMaxZ += tDeltaZ;
                iz += stepZ;
            }
        }
        return out.solid != null;
    }

    /** Есть ли прямая видимость между точками (тела, держащие взгляд). */
    public boolean clear(float ax, float ay, float az, float bx, float by, float bz, Hit tmp) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1e-4f) return true;
        return !raycast(ax, ay, az, dx / d, dy / d, dz / d, d, tmp, false);
    }

    /** Все тела движения, пересекающие коробку. */
    public void query(float x0, float y0, float z0, float x1, float y1, float z1, List<Solid> out) {
        out.clear();
        int stamp = ++stampCounter;
        int cx0 = cx(x0), cx1 = cx(x1), cz0 = cz(z0), cz1 = cz(z1);
        for (int x = cx0; x <= cx1; x++) {
            for (int z = cz0; z <= cz1; z++) {
                for (int si : cells[z * gw + x]) {
                    Solid s = solids.get(si);
                    if (s.stamp == stamp) continue;
                    s.stamp = stamp;
                    if (s.blocksMove && s.intersects(x0, y0, z0, x1, y1, z1)) out.add(s);
                }
            }
        }
    }

    private final List<Solid> qTmp = new ArrayList<>();

    public boolean boxFree(float x0, float y0, float z0, float x1, float y1, float z1) {
        query(x0, y0, z0, x1, y1, z1, qTmp);
        return qTmp.isEmpty();
    }

    /** Высота пола под точкой (самая высокая поверхность ниже fromY), либо -1000. */
    public float floorBelow(float x, float z, float fromY) {
        Hit h = new Hit();
        if (raycast(x, fromY, z, 0, -1, 0, 200, h, true)) return fromY - h.t;
        return -1000;
    }
}
