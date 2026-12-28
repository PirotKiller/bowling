package me.pirot.bowling.client;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.client.screen.OilMachineScreen;
import me.pirot.bowling.client.screen.PinsetterScreen;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.network.PinSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Client-only entry points, always reached through DistExecutor so servers never load them. */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void openPinsetter(BlockPos pos) {
        Minecraft.getInstance().setScreen(new PinsetterScreen(pos));
    }

    public static void openOilMachine(BlockPos pos) {
        Minecraft.getInstance().setScreen(new OilMachineScreen(pos));
    }

    public static void playRollSound(BowlingBallEntity ball) {
        Minecraft.getInstance().getSoundManager().play(new BallRollSound(ball));
    }

    public static void handlePinSync(PinSyncPacket pkt) {
        Level level = Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(pkt.pos) instanceof PinsetterBlockEntity ps) {
            ps.readPinPacket(pkt);
        }
    }
}
