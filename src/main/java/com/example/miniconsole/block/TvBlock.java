package com.example.miniconsole.block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.example.miniconsole.item.GameDiscItem;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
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

/**
 * Телевизор с приставкой и джойстиком — один блок, ставится лицом к игроку. Игра запускается только с диском:
 * ПКМ коробкой с игрой — вставить диск (на экране появляется заставка), ПКМ пустой рукой — играть,
 * Shift + ПКМ пустой рукой — достать диск. Если сломать телевизор, диск выпадет.
 */
public class TvBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TvBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            DeviceColor.CODEC.fieldOf("color").forGetter(TvBlock::color),
            propertiesCodec()
    ).apply(i, TvBlock::new));

    private static final Map<Direction, VoxelShape> SHAPES = ShapeUtil.allDirections(Shapes.or(
            Block.box(3, 0, 0, 13, 10, 8),               // телевизор
            Block.box(1.75, 0, 9, 9.5, 2, 15.5),         // приставка
            Block.box(10, 0, 10.5, 15.25, 0.8, 15.5)));  // джойстик

    /** Вставленный диск: 0 — пусто, 1 — BUNNY'S DINER, 2 — «Лапки прочь!», 3 — «Хлопушки», 4 — «Тайна особняка». */
    public static final IntegerProperty GAME = IntegerProperty.create("game", 0, 4);

    private final DeviceColor color;

    public TvBlock(DeviceColor color, Properties props) {
        super(props);
        this.color = color;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(GAME, 0));
    }

    public DeviceColor color() { return color; }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, GAME);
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof GameDiscItem disc)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        int old = state.getValue(GAME);
        if (old == disc.game()) {
            // тот же диск уже внутри — просто играть
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (old != 0) {
                giveBack(level, pos, player, old);
            }
            level.setBlock(pos, state.setValue(GAME, disc.game()), Block.UPDATE_ALL);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 0.8F);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6F, 1.6F);
            player.displayClientMessage(Component.translatable("message.miniconsole.inserted",
                    Component.translatable("item.miniconsole." + com.example.miniconsole.block.ModBlocks.GAME_KEYS[disc.game() - 1])), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int game = state.getValue(GAME);
        if (player.isShiftKeyDown()) {
            if (game == 0) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(GAME, 0), Block.UPDATE_ALL);
                giveBack(level, pos, player, game);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 0.9F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (game == 0) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.miniconsole.no_disc"), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.6F, 0.6F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) {
            ClientOpen.open(game);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Отдать коробку игроку в руки, а если некуда — выронить у телевизора. */
    private static void giveBack(Level level, BlockPos pos, Player player, int game) {
        ItemStack box = new ItemStack(com.example.miniconsole.block.ModBlocks.disc(game));
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, box);
        } else if (!player.getInventory().add(box)) {
            Block.popResource(level, pos.above(), box);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            int game = state.getValue(GAME);
            if (game != 0 && !level.isClientSide) {
                Block.popResource(level, pos, new ItemStack(com.example.miniconsole.block.ModBlocks.disc(game)));
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /** Отдельный класс: на сервере клиентские классы не загружаются. */
    private static final class ClientOpen {
        static void open(int game) {
            net.minecraft.client.Minecraft.getInstance().setScreen(switch (game) {
                case 2 -> com.example.miniconsole.movers.client.SoftScreen.runner();
                case 3 -> com.example.miniconsole.movers.client.SoftScreen.boom();
                case 4 -> com.example.miniconsole.movers.client.SoftScreen.mystery();
                default -> new com.example.miniconsole.diner.DinerScreen();
            });
        }
    }
}
