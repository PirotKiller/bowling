package me.pirot.bowling.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Shared storage + client sync for blocks that hold bowling balls (ball return, rack). */
public abstract class BallHolderBlockEntity extends BlockEntity {
    protected final NonNullList<ItemStack> balls;

    protected BallHolderBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int size) {
        super(type, pos, state);
        balls = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    public NonNullList<ItemStack> balls() {
        return balls;
    }

    /** Ball centre positions in model pixels (block facing north) for each slot. */
    public abstract float[] slotPosition(int slot);

    /** Whether the given slot is visible right now (e.g. balls still travelling under the floor). */
    public boolean visible(int slot) {
        return !balls.get(slot).isEmpty();
    }

    protected void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, balls, true);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        for (int i = 0; i < balls.size(); i++) {
            balls.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, balls);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        if (pkt.getTag() != null) {
            load(pkt.getTag());
        }
    }
}
