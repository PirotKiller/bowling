package me.pirot.bowling.network;

import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.menu.BallStationMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** "Drill" button on the ball station: applies cover, weight, hook and length to the ball. */
public class BallStationPacket {
    private final int skin, weight;
    private final float hook, length;

    public BallStationPacket(int skin, int weight, float hook, float length) {
        this.skin = skin;
        this.weight = weight;
        this.hook = hook;
        this.length = length;
    }

    public BallStationPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(skin);
        buf.writeVarInt(weight);
        buf.writeFloat(hook);
        buf.writeFloat(length);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (player != null && player.containerMenu instanceof BallStationMenu menu && menu.stillValid(player)) {
            ItemStack ball = menu.slots.get(0).getItem();
            if (!ball.isEmpty()) {
                ItemStack drilled = ball.copy();
                BallSkins.apply(drilled, skin, weight, hook, length);
                menu.slots.get(0).set(drilled);
                player.level().playSound(null, menu.pos(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7f, 1.3f);
            }
        }
    }
}
