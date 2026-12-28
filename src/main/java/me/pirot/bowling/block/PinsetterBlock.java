package me.pirot.bowling.block;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.client.ClientHooks;
import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/**
 * The pinsetter. Place it in the air block directly above the pin deck, facing the pins
 * (stand on the approach and look down the lane). It defines the lane: 60 ft from the foul
 * line to the head pin, gutters either side, the pit and curtain behind it.
 */
public class PinsetterBlock extends MachineBlock {
    public PinsetterBlock(Properties props) {
        super(props, Shapes2.horizontal(new double[]{0, 12, 0, 16, 16, 16}));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PinsetterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? createTickerHelper(type, ModBlockEntities.PINSETTER.get(), PinsetterBlockEntity::clientTick)
                : createTickerHelper(type, ModBlockEntities.PINSETTER.get(), PinsetterBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.openPinsetter(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
