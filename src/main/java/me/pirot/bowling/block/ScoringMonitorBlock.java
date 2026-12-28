package me.pirot.bowling.block;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.block.entity.ScoringMonitorBlockEntity;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Score monitor (2 blocks wide). Placed under a ceiling it hangs with the screen tilted down;
 * placed on the floor it stands on a pole like a console. Either way it turns its screen toward
 * the bowlers of the nearest lane. Right-click to rotate it.
 */
public class ScoringMonitorBlock extends MachineBlock {
    public static final BooleanProperty HANGING = BooleanProperty.create("hanging");

    public ScoringMonitorBlock(Properties props) {
        super(props, Shapes2.horizontal(new double[]{0, 0, 5, 16, 16, 11}));
        registerDefaultState(defaultBlockState().setValue(HANGING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HANGING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        double x = pos.getX() + 0.5, z = pos.getZ() + 0.5;
        PinsetterBlockEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (PinsetterBlockEntity lane : LaneRegistry.near(ctx.getLevel(), x, pos.getY(), z, 30)) {
            LaneGeometry g = lane.geometry();
            double d = Math.abs(g.lat(x, z)) + Math.abs(g.s(x, z)) * 0.05;
            if (d < bestD) {
                bestD = d;
                best = lane;
            }
        }
        Level level = ctx.getLevel();
        boolean ceiling = level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN);
        boolean floor = level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        boolean hanging = ctx.getClickedFace() == Direction.DOWN || (ceiling && !floor);
        // the screen is on the model's south side, so facing = bowling direction faces the bowler
        return defaultBlockState()
                .setValue(FACING, best != null ? best.geometry().facing : ctx.getHorizontalDirection())
                .setValue(HANGING, hanging);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(FACING, state.getValue(FACING).getClockWise()), 3);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 0.8f, 1f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ScoringMonitorBlockEntity(pos, state);
    }
}
