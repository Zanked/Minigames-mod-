package com.example.miniconsole.movers;

import java.util.BitSet;

/**
 * Что видно из каждой клетки особняка. Из нескольких точек клетки во все стороны идут лучи по сетке (точный обход клеток):
 * всё, что они задели до первой стены, шкафа или окна, — видно. Над проёмом лестницы луч продолжается этажом ниже,
 * со ступеней — этажом выше. Из видимых клеток — список кусков геометрии для рисования (по «якорям» из MysteryArt).
 */
final class MysteryVis {
    /** Для клетки зрителя: номера кусков (уровень * TW * TD + кусок); null — клетка внутри стены (рисовать всё). */
    final int[][] tiles;
    /** Из клетки видно улицу (через дверь, окно, проём): тогда нужен и весь внешний вид — море, крыши, маяк. */
    final java.util.BitSet seesOut = new java.util.BitSet();

    MysteryVis(MysteryMap map, MysteryArt art) {
        int n = MysteryMap.LV * MysteryMap.W * MysteryMap.D;
        tiles = new int[n][];
        // клетки → куски, где лежит их геометрия
        int nt = MysteryMap.LV * MysteryMap.TW * MysteryMap.TD;
        int[][] cellTiles = new int[n][];
        int[] cnt = new int[n];
        for (int t = 0; t < nt; t++) {
            if (art.anchors[t] != null) {
                for (int c = art.anchors[t].nextSetBit(0); c >= 0; c = art.anchors[t].nextSetBit(c + 1)) {
                    cnt[c]++;
                }
            }
        }
        for (int c = 0; c < n; c++) {
            cellTiles[c] = new int[cnt[c]];
            cnt[c] = 0;
        }
        for (int t = 0; t < nt; t++) {
            if (art.anchors[t] != null) {
                for (int c = art.anchors[t].nextSetBit(0); c >= 0; c = art.anchors[t].nextSetBit(c + 1)) {
                    cellTiles[c][cnt[c]++] = t;
                }
            }
        }
        int rays = 240;
        float[] cs = new float[rays];
        float[] sn = new float[rays];
        for (int i = 0; i < rays; i++) {
            cs[i] = (float) Math.cos((i + 0.5) * Math.PI * 2 / rays);
            sn[i] = (float) Math.sin((i + 0.5) * Math.PI * 2 / rays);
        }
        float[][] pts = {{0.5F, 0.5F}, {0.12F, 0.12F}, {0.88F, 0.12F}, {0.12F, 0.88F}, {0.88F, 0.88F}};
        BitSet seen = new BitSet(n);
        BitSet extra = new BitSet();
        // куски, где есть геометрия улицы (якорь — клетка под открытым небом)
        boolean[] outTile = new boolean[nt];
        for (int t = 0; t < nt; t++) {
            if (art.anchors[t] != null) {
                for (int c = art.anchors[t].nextSetBit(0); c >= 0 && !outTile[t]; c = art.anchors[t].nextSetBit(c + 1)) {
                    outTile[t] = map.outdoor[c] && pass(map, c);
                }
            }
        }
        BitSet tileSet = new BitSet(nt);
        for (int c = 0; c < n; c++) {
            int l = MysteryMap.lvlOf(c);
            int x = MysteryMap.xOf(c);
            int z = MysteryMap.zOf(c);
            if (!viewable(map, c)) {
                continue;
            }
            seen.clear();
            // своя клетка и соседи — всегда
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (MysteryMap.inside(x + dx, z + dz)) {
                        seen.set(MysteryMap.idx(l, x + dx, z + dz));
                        if (l + 1 < MysteryMap.LV) {
                            seen.set(MysteryMap.idx(l + 1, x + dx, z + dz));
                        }
                        if (l > 0) {
                            seen.set(MysteryMap.idx(l - 1, x + dx, z + dz));
                        }
                    }
                }
            }
            for (float[] pt : pts) {
                for (int r = 0; r < rays; r++) {
                    cast(map, l, x + pt[0], z + pt[1], cs[r], sn[r], 36, seen, 1);
                }
            }
            // в проём лестницы видно нижний этаж под ним целиком (марш, стены рядом, торцы перекрытия)
            for (int v = seen.nextSetBit(0); v >= 0; v = seen.nextSetBit(v + 1)) {
                int vl = MysteryMap.lvlOf(v);
                if (vl > 0 && map.kind[v] == MysteryMap.VOID && map.stairId[v] >= 0) {
                    int vx = MysteryMap.xOf(v);
                    int vz = MysteryMap.zOf(v);
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (MysteryMap.inside(vx + dx, vz + dz)) {
                                extra.set(MysteryMap.idx(vl - 1, vx + dx, vz + dz));
                            }
                        }
                    }
                }
            }
            seen.or(extra);
            extra.clear();
            // видно улицу (остров): там открыто всё вокруг — рисуем всё в пределах дальности
            boolean outside = false;
            for (int v = seen.nextSetBit(0); v >= 0 && !outside; v = seen.nextSetBit(v + 1)) {
                outside = map.outdoor[v] && pass(map, v) && map.id != 0;
            }
            if (outside) {
                seesOut.set(c);
                // с улицы видно всё, что снаружи (фасады, земля, море, утёс), плюс то, что лучи нашли через двери и проёмы;
                // пещера и дальние комнаты без окон наружу — нет
                tileSet.clear();
                for (int t = 0; t < nt; t++) {
                    if (outTile[t]) {
                        tileSet.set(t);
                    }
                }
                for (int v = seen.nextSetBit(0); v >= 0; v = seen.nextSetBit(v + 1)) {
                    for (int t : cellTiles[v]) {
                        tileSet.set(t);
                    }
                }
                int[] list = new int[tileSet.cardinality()];
                int k = 0;
                for (int t = tileSet.nextSetBit(0); t >= 0; t = tileSet.nextSetBit(t + 1)) {
                    list[k++] = t;
                }
                tiles[c] = list;
                continue;
            }
            tileSet.clear();
            for (int v = seen.nextSetBit(0); v >= 0; v = seen.nextSetBit(v + 1)) {
                for (int t : cellTiles[v]) {
                    tileSet.set(t);
                }
            }
            int[] list = new int[tileSet.cardinality()];
            int k = 0;
            for (int t = tileSet.nextSetBit(0); t >= 0; t = tileSet.nextSetBit(t + 1)) {
                list[k++] = t;
            }
            tiles[c] = list;
        }
    }

    /** В клетке может оказаться глаз (пол, лестница, проём, мебель — дух или край тела). */
    private static boolean viewable(MysteryMap map, int c) {
        byte k = map.kind[c];
        return k == MysteryMap.FLOOR || k == MysteryMap.GRASS || k == MysteryMap.STAIR || k == MysteryMap.SOLID || k == MysteryMap.FENCE
                || k == MysteryMap.TALL || k == MysteryMap.VOID && map.stairId[c] >= 0;
    }

    /** Луч не останавливается в клетке. */
    private static boolean pass(MysteryMap map, int c) {
        byte k = map.kind[c];
        if (k == MysteryMap.FLOOR || k == MysteryMap.GRASS || k == MysteryMap.STAIR || k == MysteryMap.SOLID || k == MysteryMap.FENCE
                || k == MysteryMap.WATER) {
            return true;
        }
        if (k == MysteryMap.TALL) {
            return true;    // мебель ниже потолка: поверх неё видно дальше
        }
        return k == MysteryMap.VOID && (map.stairId[c] >= 0 || map.outdoor[c]);
    }

    /** Обход клеток вдоль луча (DDA). depth — сколько раз ещё можно перейти на соседний этаж. */
    private static void cast(MysteryMap map, int l, float ox, float oz, float dx, float dz, float max, BitSet seen, int depth) {
        int x = (int) Math.floor(ox);
        int z = (int) Math.floor(oz);
        int stepX = dx > 0 ? 1 : -1;
        int stepZ = dz > 0 ? 1 : -1;
        float tdx = Math.abs(1 / (Math.abs(dx) < 1e-6F ? 1e-6F : dx));
        float tdz = Math.abs(1 / (Math.abs(dz) < 1e-6F ? 1e-6F : dz));
        float tx = (dx > 0 ? x + 1 - ox : ox - x) * tdx;
        float tz = (dz > 0 ? z + 1 - oz : oz - z) * tdz;
        float t = 0;
        while (t < max) {
            if (!MysteryMap.inside(x, z)) {
                return;
            }
            int c = MysteryMap.idx(l, x, z);
            seen.set(c);
            byte k = map.kind[c];
            if (depth > 0) {
                float px = ox + dx * t;
                float pz = oz + dz * t;
                if (k == MysteryMap.VOID && map.stairId[c] >= 0 && l > 0) {
                    // над проёмом: вниз виден нижний этаж в ту же сторону
                    cast(map, l - 1, px, pz, dx, dz, Math.min(14, max - t), seen, depth - 1);
                } else if (k == MysteryMap.STAIR && l + 1 < MysteryMap.LV) {
                    cast(map, l + 1, px, pz, dx, dz, Math.min(14, max - t), seen, depth - 1);
                }
            }
            if (!pass(map, c)) {
                return;
            }
            if (tx < tz) {
                t = tx;
                tx += tdx;
                x += stepX;
            } else {
                t = tz;
                tz += tdz;
                z += stepZ;
            }
        }
    }
}
