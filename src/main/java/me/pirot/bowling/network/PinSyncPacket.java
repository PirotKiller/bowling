package me.pirot.bowling.network;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.client.ClientHooks;
import me.pirot.bowling.lane.PinPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pin poses for one lane, sent every tick while pins are moving. */
public class PinSyncPacket {
    public final BlockPos pos;
    public final int[] state = new int[PinPhysics.PINS];
    public final float[] pos3 = new float[PinPhysics.PINS * 3];
    public final float[] rot = new float[PinPhysics.PINS * 4];

    private PinSyncPacket(BlockPos pos) {
        this.pos = pos;
    }

    public static PinSyncPacket of(PinsetterBlockEntity be) {
        PinSyncPacket p = new PinSyncPacket(be.getBlockPos());
        BlockPos o = be.getBlockPos();
        PinPhysics.Pin[] pins = be.sim().pins;
        for (int i = 0; i < PinPhysics.PINS; i++) {
            PinPhysics.Pin pin = pins[i];
            p.state[i] = pin.state;
            p.pos3[i * 3] = (float) (pin.pos.x - o.getX());
            p.pos3[i * 3 + 1] = (float) (pin.pos.y - o.getY());
            p.pos3[i * 3 + 2] = (float) (pin.pos.z - o.getZ());
            p.rot[i * 4] = (float) pin.rot.x;
            p.rot[i * 4 + 1] = (float) pin.rot.y;
            p.rot[i * 4 + 2] = (float) pin.rot.z;
            p.rot[i * 4 + 3] = (float) pin.rot.w;
        }
        return p;
    }

    public PinSyncPacket(FriendlyByteBuf buf) {
        this(buf.readBlockPos());
        for (int i = 0; i < PinPhysics.PINS; i++) {
            state[i] = buf.readByte();
            for (int k = 0; k < 3; k++) {
                pos3[i * 3 + k] = buf.readFloat();
            }
            for (int k = 0; k < 4; k++) {
                rot[i * 4 + k] = buf.readFloat();
            }
        }
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        for (int i = 0; i < PinPhysics.PINS; i++) {
            buf.writeByte(state[i]);
            for (int k = 0; k < 3; k++) {
                buf.writeFloat(pos3[i * 3 + k]);
            }
            for (int k = 0; k < 4; k++) {
                buf.writeFloat(rot[i * 4 + k]);
            }
        }
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.handlePinSync(this));
        ctx.get().setPacketHandled(true);
    }
}
