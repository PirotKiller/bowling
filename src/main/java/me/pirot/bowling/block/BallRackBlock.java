package me.pirot.bowling.block;

import me.pirot.bowling.block.entity.BallHolderBlockEntity;
import me.pirot.bowling.block.entity.BallRackBlockEntity;
import me.pirot.bowling.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** House-ball rack: use with a ball to store it, empty-handed to take one. */
public class BallRackBlock extends MachineBlock {
    public BallRackBlock(Properties props) {
        super(props, Shapes2.horizontal(new double[]{0, 0, 2, 16, 15, 14}));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BallRackBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BallRackBlockEntity be) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.BOWLING_BALL.get())) {
                if (be.put(held)) {
                    held.shrink(1);
                }
            } else if (held.isEmpty()) {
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
