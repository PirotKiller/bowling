package me.pirot.bowling.block.entity;

import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ball return. Balls that reach the pit come back here after a short trip under the
 * floor, pop out of the hood and queue up on the rail. Use it to grab the front ball.
 */
public class BallReturnBlockEntity extends BallHolderBlockEntity {
    public static final int SLOTS = 7;
    private final long[] arrival = new long[SLOTS];

    public BallReturnBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BALL_RETURN.get(), pos, state, SLOTS);
    }

    /** Nearest ball return within reach of a lane's approach. */
    public static BallReturnBlockEntity findFor(Level level, LaneGeometry g) {
        BlockPos centre = BlockPos.containing(g.foulX, g.laneY, g.foulZ);
        BallReturnBlockEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-7, -1, -7), centre.offset(7, 1, 7))) {
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof BallReturnBlockEntity r && r.hasSpace()) {
                double d = p.distSqr(centre);
                if (d < bestD) {
                    bestD = d;
                    best = r;
                }
            }
        }
        return best;
    }

    public boolean hasSpace() {
        for (ItemStack s : balls) {
            if (s.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Queue a ball; it appears after {@code delay} ticks. Balls fill from the end of the rail. */
    public boolean queueBall(ItemStack stack, int delay) {
        for (int i = 0; i < SLOTS; i++) {
            if (balls.get(i).isEmpty()) {
                balls.set(i, stack);
                arrival[i] = level.getGameTime() + delay;
                sync();
                return true;
            }
        }
        return false;
    }

    public boolean take(Player player) {
        long now = level.getGameTime();
        for (int i = 0; i < SLOTS; i++) {
            if (!balls.get(i).isEmpty() && arrival[i] <= now) {
                ItemStack s = balls.get(i);
                if (!player.getInventory().add(s.copy())) {
                    player.drop(s.copy(), false);
                }
                // slide the rest down the rail
                for (int j = i; j < SLOTS - 1; j++) {
                    balls.set(j, balls.get(j + 1));
                    arrival[j] = arrival[j + 1];
                }
                balls.set(SLOTS - 1, ItemStack.EMPTY);
                level.playSound(null, worldPosition, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.5f, 0.7f);
                sync();
                return true;
            }
        }
        return false;
    }

    public boolean put(ItemStack stack) {
        return queueBall(stack.copy(), 0);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BallReturnBlockEntity be) {
        long now = level.getGameTime();
        for (int i = 0; i < SLOTS; i++) {
            if (!be.balls.get(i).isEmpty() && be.arrival[i] == now) {
                level.playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.25f, 0.5f);
                level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.8f, 0.6f);
            }
        }
    }

    @Override
    public boolean visible(int slot) {
        return super.visible(slot) && level != null && arrival[slot] <= level.getGameTime();
    }

    @Override
    public float[] slotPosition(int slot) {
        // rail runs from the hood (z ~ 6) to the bumper (z = 29); first ball rests at the bumper
        return new float[]{8f, 10.5f, 27.2f - slot * 3.55f};
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putLongArray("Arrival", arrival);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        long[] a = tag.getLongArray("Arrival");
        System.arraycopy(a, 0, arrival, 0, Math.min(a.length, SLOTS));
    }
}
