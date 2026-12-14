package com.example.miniconsole.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Хитбоксы рисуются для модели "лицом на юг" и поворачиваются под facing. */
public final class ShapeUtil {
    private ShapeUtil() {}

    public static Map<Direction, VoxelShape> allDirections(VoxelShape south) {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) map.put(d, rotateFromSouth(south, d));
        return map;
    }

    public static VoxelShape rotateFromSouth(VoxelShape shape, Direction to) {
        int times = (to.get2DDataValue() - Direction.SOUTH.get2DDataValue() + 4) % 4;
        VoxelShape[] buf = { shape, Shapes.empty() };
        for (int i = 0; i < times; i++) {
            buf[0].forAllBoxes((x1, y1, z1, x2, y2, z2) ->
                    buf[1] = Shapes.or(buf[1], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
            buf[0] = buf[1];
            buf[1] = Shapes.empty();
        }
        return buf[0];
    }
}
