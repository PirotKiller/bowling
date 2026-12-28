package me.pirot.bowling.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/** Gutter shared by two lanes: channel | capping | channel. */
public class GutterBlock extends LaneSurfaceBlock {
    private static final Map<Direction, VoxelShape> SHAPES = Shapes2.horizontal(
            new double[]{0, 0, 0, 16, 14, 16}, new double[]{4, 14, 0, 12, 16, 16});

    public GutterBlock(Properties props) {
        super(props);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(AXIS) == Direction.Axis.Z ? Direction.NORTH : Direction.EAST);
    }
}
