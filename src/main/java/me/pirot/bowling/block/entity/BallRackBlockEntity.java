package me.pirot.bowling.block.entity;

import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** House-ball rack: 3 tiers x 4 balls. */
public class BallRackBlockEntity extends BallHolderBlockEntity {
    public static final int SLOTS = 12;
    private static final float[] TIER_Y = {4.4f, 9.8f, 15.2f};

    public BallRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BALL_RACK.get(), pos, state, SLOTS);
    }

    public boolean put(ItemStack stack) {
        for (int i = 0; i < SLOTS; i++) {
            if (balls.get(i).isEmpty()) {
                balls.set(i, stack.copy());
                sync();
                return true;
            }
        }
        return false;
    }

    public boolean take(Player player) {
        for (int i = SLOTS - 1; i >= 0; i--) {
            if (!balls.get(i).isEmpty()) {
                ItemStack s = balls.get(i);
                if (!player.getInventory().add(s.copy())) {
                    player.drop(s.copy(), false);
                }
                balls.set(i, ItemStack.EMPTY);
                sync();
                return true;
            }
        }
        return false;
    }

    @Override
    public float[] slotPosition(int slot) {
        int tier = slot / 4, col = slot % 4;
        return new float[]{2.3f + col * 3.8f, TIER_Y[tier], 8f};
    }
}
