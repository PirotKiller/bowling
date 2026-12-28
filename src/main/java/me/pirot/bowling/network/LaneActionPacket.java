package me.pirot.bowling.network;

import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Buttons on the pinsetter and oil machine screens. */
public class LaneActionPacket {
    public static final int NEW_GAME = 0, RESET_PINS = 1, OIL_SET_PATTERN = 2, OIL_START = 3;

    private final BlockPos pos;
    private final int action, value;

    public LaneActionPacket(BlockPos pos, int action, int value) {
        this.pos = pos;
        this.action = action;
        this.value = value;
    }

    public LaneActionPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(action);
        buf.writeVarInt(value);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player == null || player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64
                || !player.level().isLoaded(pos)) {
            return;
        }
        var be = player.level().getBlockEntity(pos);
        if (be instanceof PinsetterBlockEntity ps) {
            if (action == NEW_GAME) {
                ps.newGame();
            } else if (action == RESET_PINS) {
                ps.resetPins();
            }
        } else if (be instanceof OilMachineBlockEntity om) {
            if (action == OIL_SET_PATTERN && !om.running()) {
                om.setPattern(value);
            } else if (action == OIL_START) {
                om.start(player);
            }
        }
    }
}
