package me.pirot.bowling.network;

import me.pirot.bowling.BowlingMod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(BowlingMod.id("main"),
            () -> VERSION, VERSION::equals, VERSION::equals);
    private static boolean registered;

    private ModNetwork() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;
        CHANNEL.messageBuilder(PinSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PinSyncPacket::encode).decoder(PinSyncPacket::new)
                .consumerMainThread(PinSyncPacket::handle).add();
        CHANNEL.messageBuilder(LaneActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(LaneActionPacket::encode).decoder(LaneActionPacket::new)
                .consumerMainThread(LaneActionPacket::handle).add();
        CHANNEL.messageBuilder(BallStationPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BallStationPacket::encode).decoder(BallStationPacket::new)
                .consumerMainThread(BallStationPacket::handle).add();
    }
}
