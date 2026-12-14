package com.example.miniconsole.bedwars.world;

import com.example.miniconsole.MiniConsole;
import com.example.miniconsole.bedwars.core.Balance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Отдельное пустое измерение miniconsole:arena (задаётся json в data/miniconsole/dimension).
 * Одновременно идёт один матч, центр карты всегда в (0, *, 0) — так проще и надёжнее (и драконы летают вокруг центра).
 */
public final class ArenaWorld {
    private ArenaWorld() {}

    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, "arena"));
    /** На этой высоте лежит нижний блок структуры. */
    public static final int BASE_Y = 48;
    private static final int CLEAR_RADIUS = Balance.BUILD_RADIUS + 3;

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(KEY);
    }

    public static boolean isArena(Level level) {
        return level.dimension() == KEY;
    }

    public static BlockPos origin(ArenaMap map) {
        return new BlockPos(-map.sizeX / 2, BASE_Y, -map.sizeZ / 2);
    }

    /** Мировая координата точки из разметки карты. */
    public static Vec3 world(ArenaMap map, Vec3 local) {
        BlockPos o = origin(map);
        return local.add(o.getX(), o.getY(), o.getZ());
    }

    public static BlockPos world(ArenaMap map, BlockPos local) {
        return local.offset(origin(map));
    }

    /** y блока поверхности островов в мире. */
    public static int surface(ArenaMap map) {
        return BASE_Y + map.surfaceY;
    }

    public static void forceChunks(ServerLevel level, boolean forced) {
        int r = (CLEAR_RADIUS >> 4) + 1;
        for (int cx = -r; cx <= r; cx++) {
            for (int cz = -r; cz <= r; cz++) {
                level.setChunkForced(cx, cz, forced);
                if (forced) level.getChunk(cx, cz); // догружаем синхронно, чтобы структура легла целиком
            }
        }
    }

    /** Полностью очищает зону арены и ставит карту заново. Возвращает false, если структуры нет. */
    public static boolean build(ServerLevel level, ArenaMap map) {
        clear(level, map);
        Optional<StructureTemplate> template = level.getStructureManager().get(map.structure());
        if (template.isEmpty()) return false;
        BlockPos o = origin(map);
        template.get().placeInWorld(level, o, o, new StructurePlaceSettings(), level.random, Block.UPDATE_CLIENTS);
        return true;
    }

    /** Убирает всё, что поставили игроки, воду, лут и сущности. Пропускает пустые секции чанков — это быстро. */
    public static void clear(ServerLevel level, ArenaMap map) {
        int surface = surface(map);
        int minY = Math.max(level.getMinBuildHeight(), surface - Balance.BUILD_DEPTH_BELOW - 15);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, surface + Balance.BUILD_HEIGHT_ABOVE + 40);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int r = (CLEAR_RADIUS >> 4) + 1;
        for (int cx = -r; cx <= r; cx++) {
            for (int cz = -r; cz <= r; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int si = 0; si < sections.length; si++) {
                    LevelChunkSection section = sections[si];
                    if (section == null || section.hasOnlyAir()) continue;
                    int sy = level.getSectionYFromSectionIndex(si) << 4;
                    if (sy + 15 < minY || sy > maxY) continue;
                    for (int y = Math.max(sy, minY); y <= Math.min(sy + 15, maxY); y++) {
                        for (int x = 0; x < 16; x++) {
                            for (int z = 0; z < 16; z++) {
                                if (section.getBlockState(x, y & 15, z).isAir()) continue;
                                p.set((cx << 4) + x, y, (cz << 4) + z);
                                level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                            }
                        }
                    }
                }
            }
        }
        AABB box = new AABB(-CLEAR_RADIUS, minY - 64, -CLEAR_RADIUS, CLEAR_RADIUS, maxY + 64, CLEAR_RADIUS);
        List<Entity> entities = level.getEntities((Entity) null, box, e -> !(e instanceof Player));
        for (Entity e : entities) e.discard();
    }
}
