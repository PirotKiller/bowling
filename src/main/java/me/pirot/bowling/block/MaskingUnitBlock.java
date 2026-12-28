package me.pirot.bowling.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;
import java.util.Map;

/**
 * Masking unit: the decorative panel above the pins. Place it one block toward the bowler
 * and one block up from the pinsetter. Use it to cycle the artwork.
 */
public class MaskingUnitBlock extends HorizontalDirectionalBlock {
    public enum Design implements StringRepresentable {
        CLASSIC, COSMIC, RETRO, STRIKE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Design> DESIGN = EnumProperty.create("design", Design.class);
    private static final Map<Direction, VoxelShape> SHAPES = Shapes2.horizontal(new double[]{0, 1, 1.5, 16, 15, 4.5});

    public MaskingUnitBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(DESIGN, Design.CLASSIC));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, DESIGN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            Design next = Design.values()[(state.getValue(DESIGN).ordinal() + 1) % Design.values().length];
            level.setBlock(pos, state.setValue(DESIGN, next), 3);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
