package me.pirot.bowling.block;

import me.pirot.bowling.block.entity.BallHolderBlockEntity;
import me.pirot.bowling.block.entity.BallReturnBlockEntity;
import me.pirot.bowling.registry.ModBlockEntities;
import me.pirot.bowling.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Ball return (2 blocks long, hood toward the pins). Put it beside the approach of your lanes. */
public class BallReturnBlock extends MachineBlock {
    public BallReturnBlock(Properties props) {
        super(props, Shapes2.horizontal(new double[]{3, 0, 0, 13, 16, 16}));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BallReturnBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, ModBlockEntities.BALL_RETURN.get(), BallReturnBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BallReturnBlockEntity be) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.BOWLING_BALL.get())) {
                if (be.put(held)) {
                    held.shrink(1);
                }
            } else {
                be.take(player);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof BallHolderBlockEntity be) {
            for (ItemStack s : be.balls()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
