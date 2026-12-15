package com.example.miniconsole.block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** Телевизор с приставкой и джойстиком — один блок, ставится лицом к игроку. ПКМ — играть в BUNNY'S DINER. */
public class TvBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TvBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DeviceColor.CODEC.fieldOf("color").forGetter(TvBlock::color),
            propertiesCodec()
    ).apply(i, TvBlock::new));

    private static final Map<Direction, VoxelShape> SHAPES = ShapeUtil.allDirections(Shapes.or(
            Block.box(3, 0, 0, 13, 10, 8),               // телевизор
            Block.box(1.75, 0, 9, 9.5, 2, 15.5),         // приставка
            Block.box(10, 0, 10.5, 15.25, 0.8, 15.5)));  // джойстик

    private final DeviceColor color;

    public TvBlock(DeviceColor color, Properties props) {
        super(props);
        this.color = color;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    public DeviceColor color() { return color; }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            ClientOpen.open();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Отдельный класс: на сервере клиентские классы не загружаются. */
    private static final class ClientOpen {
        static void open() {
            net.minecraft.client.Minecraft.getInstance().setScreen(new com.example.miniconsole.movers.client.GameMenuScreen());
        }
    }
}
