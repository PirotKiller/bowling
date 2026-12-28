package me.pirot.bowling.block;

import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import me.pirot.bowling.client.ClientHooks;
import me.pirot.bowling.item.OilPatternCardItem;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.registry.ModBlockEntities;
import me.pirot.bowling.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

/** Lane conditioning machine; while running the block is drawn moving down the lane. */
public class OilMachineBlock extends MachineBlock {
    public static final BooleanProperty RUNNING = BooleanProperty.create("running");

    public OilMachineBlock(Properties props) {
        super(props, Shapes2.horizontal(new double[]{0, 0, 2, 16, 10, 14}));
        registerDefaultState(defaultBlockState().setValue(RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RUNNING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(RUNNING) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(RUNNING) ? Shapes.empty() : super.getCollisionShape(state, level, pos, ctx);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OilMachineBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, ModBlockEntities.OIL_MACHINE.get(), OilMachineBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(ModItems.OIL_PATTERN_CARD.get())) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof OilMachineBlockEntity be && !be.running()) {
                be.setPattern(OilPatternCardItem.pattern(held));
                player.displayClientMessage(Component.literal("Loaded pattern: " + OilPattern.get(be.pattern()).name())
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.openOilMachine(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
