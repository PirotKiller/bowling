package me.pirot.bowling.menu;

import me.pirot.bowling.block.entity.BallStationBlockEntity;
import me.pirot.bowling.registry.ModBlocks;
import me.pirot.bowling.registry.ModItems;
import me.pirot.bowling.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

public class BallStationMenu extends AbstractContainerMenu {
    public static final int BALL_SLOT_X = 35, BALL_SLOT_Y = 55;
    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final ItemStackHandler handler;

    public BallStationMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof BallStationBlockEntity be
                ? be : null);
    }

    public BallStationMenu(int id, Inventory inv, BallStationBlockEntity be) {
        super(ModMenus.BALL_STATION.get(), id);
        this.pos = be == null ? BlockPos.ZERO : be.getBlockPos();
        this.access = be == null ? ContainerLevelAccess.NULL : ContainerLevelAccess.create(inv.player.level(), pos);
        this.handler = be == null ? new ItemStackHandler(1) : be.inventory();
        addSlot(new SlotItemHandler(handler, 0, BALL_SLOT_X, BALL_SLOT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ModItems.BOWLING_BALL.get());
            }
        });
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 84 + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(inv, c, 8 + c * 18, 142));
        }
    }

    public BlockPos pos() {
        return pos;
    }

    public ItemStack ball() {
        return handler.getStackInSlot(0);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, 37, true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.is(ModItems.BOWLING_BALL.get())) {
            if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.BALL_STATION.get());
    }
}
