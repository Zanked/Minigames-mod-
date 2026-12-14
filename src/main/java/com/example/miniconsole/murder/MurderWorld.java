package com.example.miniconsole.murder;

import com.example.miniconsole.MiniConsole;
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

import java.util.Optional;

/** Отдельное пустое измерение miniconsole:murder_arena — не пересекается с BedWars. Карта всегда в центре. */
public final class MurderWorld {
    private MurderWorld() {}

    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(MiniConsole.MODID, "murder_arena"));
    public static final int BASE_Y = 64;
    private static final int RADIUS = 64; // карты до 128x128

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(KEY);
    }

    public static boolean isArena(Level level) {
        return level.dimension() == KEY;
    }

    public static BlockPos origin(MurderMap m) {
        return new BlockPos(-m.sizeX / 2, BASE_Y, -m.sizeZ / 2);
    }

    public static Vec3 world(MurderMap m, Vec3 local) {
        BlockPos o = origin(m);
        return local.add(o.getX(), o.getY(), o.getZ());
    }

    public static BlockPos world(MurderMap m, BlockPos local) {
        return local.offset(origin(m));
    }

    public static BlockPos local(MurderMap m, BlockPos world) {
        return world.subtract(origin(m));
    }

    public static void forceChunks(ServerLevel level, boolean forced) {
        int r = (RADIUS >> 4) + 1;
        for (int cx = -r; cx <= r; cx++) {
            for (int cz = -r; cz <= r; cz++) {
                level.setChunkForced(cx, cz, forced);
                if (forced) level.getChunk(cx, cz);
            }
        }
    }

    public static boolean build(ServerLevel level, MurderMap map) {
        clear(level);
        Optional<StructureTemplate> t = level.getStructureManager().get(map.id);
        if (t.isEmpty()) return false;
        BlockPos o = origin(map);
        t.get().placeInWorld(level, o, o, new StructurePlaceSettings(), level.random, Block.UPDATE_CLIENTS);
        return true;
    }

    /** Убирает всё в зоне арены (быстро: пустые секции чанков пропускаются) и все сущности, кроме игроков. */
    public static void clear(ServerLevel level) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int r = (RADIUS >> 4) + 1;
        int minY = BASE_Y - 8, maxY = BASE_Y + 40;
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
        for (Entity e : level.getEntities((Entity) null, new AABB(-RADIUS - 16, minY - 64, -RADIUS - 16, RADIUS + 16, maxY + 64, RADIUS + 16),
                e -> !(e instanceof Player))) {
            e.discard();
        }
    }
}
