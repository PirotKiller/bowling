package me.pirot.bowling.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/**
 * Outer gutter of a lane: channel + capping. Facing = the bowling direction; the channel
 * sits on the side next to the lane. Placement looks for the lane next to it automatically.
 */
public class GutterEdgeBlock extends HorizontalDirectionalBlock {
    private static final Map<Direction, VoxelShape> SHAPES = Shapes2.horizontal(
            new double[]{0, 0, 0, 16, 14, 16}, new double[]{4, 14, 0, 16, 16, 16});

    public GutterEdgeBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection();
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        // with facing north the lane is expected on the west (counter-clockwise) side
        boolean laneLeft = isLane(level, pos.relative(facing.getCounterClockWise()));
        boolean laneRight = isLane(level, pos.relative(facing.getClockWise()));
        if (laneRight && !laneLeft) {
            facing = facing.getOpposite();
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    private static boolean isLane(Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        return !st.isAir() && !(st.getBlock() instanceof GutterEdgeBlock) && !(st.getBlock() instanceof GutterBlock)
                && st.isFaceSturdy(level, pos, Direction.UP);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
