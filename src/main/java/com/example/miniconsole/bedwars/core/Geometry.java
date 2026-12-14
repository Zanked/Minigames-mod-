package com.example.miniconsole.bedwars.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Чистая геометрия по блочной сетке: линии мостов и слои защиты кровати. Без Minecraft — тестируется отдельно. */
public final class Geometry {
    private Geometry() {}

    /** Нужна, чтобы спросить «есть ли блок под ногами». */
    public interface SolidTest {
        boolean solid(int x, int y, int z);
    }

    /**
     * 4-связная линия клеток от (x0,z0) до (x1,z1) включительно.
     * По такой линии можно идти без прыжков по диагонали над пустотой.
     */
    public static List<int[]> line4(int x0, int z0, int x1, int z1) {
        List<int[]> out = new ArrayList<>();
        int dx = Math.abs(x1 - x0), dz = Math.abs(z1 - z0);
        int sx = Integer.signum(x1 - x0), sz = Integer.signum(z1 - z0);
        int x = x0, z = z0;
        out.add(new int[]{x, z});
        // шаги по x и z чередуются пропорционально, как в DDA
        int ix = 0, iz = 0;
        while (ix < dx || iz < dz) {
            // какой шаг ближе к идеальной прямой
            double tx = dx == 0 ? Double.MAX_VALUE : (ix + 0.5) / dx;
            double tz = dz == 0 ? Double.MAX_VALUE : (iz + 0.5) / dz;
            if (tx < tz) { x += sx; ix++; } else { z += sz; iz++; }
            out.add(new int[]{x, z});
        }
        return out;
    }

    /**
     * План моста: из точки старта по прямой к цели на высоте пола {@code floorY}.
     * Возвращает клетки, которые нужно застроить (только пустые), от ближней к дальней,
     * плюс индекс клетки, где мост «приземляется» на твёрдое (или -1, если до цели всё пусто).
     */
    public static BridgePlan planBridge(int fromX, int fromZ, int toX, int toZ, int floorY, SolidTest world) {
        List<int[]> line = line4(fromX, fromZ, toX, toZ);
        List<int[]> place = new ArrayList<>();
        int launch = 0;
        // идём по суше, пока она есть
        int i = 0;
        while (i < line.size() && world.solid(line.get(i)[0], floorY, line.get(i)[1])) {
            launch = i;
            i++;
        }
        // строим, пока снова не будет суши
        int land = -1;
        for (; i < line.size(); i++) {
            int[] c = line.get(i);
            if (world.solid(c[0], floorY, c[1])) {
                land = i;
                break;
            }
            place.add(c);
        }
        int[] launchCell = line.get(Math.min(launch, line.size() - 1));
        return new BridgePlan(launchCell, place, land >= 0 ? line.get(land) : null);
    }

    public record BridgePlan(int[] launch, List<int[]> cells, int[] landing) {
        public boolean needed() {
            return !cells.isEmpty();
        }
    }

    /**
     * Слой защиты кровати на расстоянии {@code dist} (манхэттен) от клеток кровати.
     * Только клетки не ниже кровати и не занятые твёрдыми блоками карты.
     * Порядок: снизу вверх, чтобы каждый блок было к чему приставить.
     */
    public static List<int[]> defenseLayer(List<int[]> bedCells, int dist, SolidTest world) {
        Set<Long> seen = new LinkedHashSet<>();
        List<int[]> out = new ArrayList<>();
        int bedY = bedCells.get(0)[1];
        for (int dy = 0; dy <= dist; dy++) {
            for (int[] b : bedCells) {
                for (int dx = -dist; dx <= dist; dx++) {
                    for (int dz = -dist; dz <= dist; dz++) {
                        int x = b[0] + dx, y = bedY + dy, z = b[2] + dz;
                        if (minManhattan(bedCells, x, y, z) != dist) continue;
                        long key = (((long) x) & 0x3FFFFFF) << 38 | (((long) y) & 0xFFF) << 26 | (((long) z) & 0x3FFFFFF);
                        if (!seen.add(key)) continue;
                        if (world.solid(x, y, z)) continue;
                        out.add(new int[]{x, y, z});
                    }
                }
            }
        }
        return out;
    }

    private static int minManhattan(List<int[]> cells, int x, int y, int z) {
        int best = Integer.MAX_VALUE;
        for (int[] c : cells) {
            int d = Math.abs(c[0] - x) + Math.abs(c[1] - y) + Math.abs(c[2] - z);
            if (d < best) best = d;
        }
        return best;
    }

    /** Угол поворота (градусы Minecraft: 0 = +Z, 90 = -X) от точки к точке. */
    public static float yawTo(double fx, double fz, double tx, double tz) {
        return (float) (Math.toDegrees(Math.atan2(tz - fz, tx - fx)) - 90.0);
    }

    /** Точка упреждения для стрельбы по движущейся цели. */
    public static double[] lead(double sx, double sy, double sz, double tx, double ty, double tz,
                                double vx, double vy, double vz, double projectileSpeed) {
        double dist = Math.sqrt((tx - sx) * (tx - sx) + (ty - sy) * (ty - sy) + (tz - sz) * (tz - sz));
        double t = dist / Math.max(0.1, projectileSpeed);
        return new double[]{tx + vx * t, ty + vy * t, tz + vz * t};
    }
}
