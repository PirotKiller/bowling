package me.pirot.bowling.client;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.MachineBlock;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Developer tool, inert unless the JVM is started with -Dbowling.capture=true
 * (gradlew runClient -Pcapture). Bowls a few balls on the lanes near the player and saves
 * screenshots of the lane, pins, HUD and scoring monitor to run-capture/screenshots.
 */
@Mod.EventBusSubscriber(modid = BowlingMod.MODID, value = Dist.CLIENT)
public final class DebugCapture {
    private static final boolean ENABLED = Boolean.getBoolean("bowling.capture");
    private static int ticks;
    private static BlockPos laneA, laneB;

    private DebugCapture() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null || mc.screen != null) {
            return;
        }
        ticks++;
        switch (ticks) {
            case 40 -> server.execute(() -> setup(server));
            case 100 -> view(server, "approach");
            case 140 -> shot(mc, "1_lane_open");
            case 150 -> server.execute(() -> bowl(server, laneA, 12, -1.9));
            case 158 -> shot(mc, "2_ball_rolling");
            case 175 -> view(server, "deck");
            case 176 -> shot(mc, "3_pin_action");
            case 300 -> view(server, "approach");
            case 330 -> shot(mc, "4_after_first_ball");
            case 340 -> server.execute(() -> {
                bowl(server, laneA, 14, -1.0);
                bowl(server, laneB, 12, -1.9);
            });
            case 520 -> shot(mc, "5_after_more_balls");
            case 530 -> view(server, "monitor");
            case 560 -> shot(mc, "6_monitor_closeup");
            case 580 -> mc.stop();
            default -> {
            }
        }
    }

    private static void setup(MinecraftServer server) {
        ServerPlayer p = server.getPlayerList().getPlayers().get(0);
        ServerLevel level = p.serverLevel();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "weather clear");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule doDaylightCycle false");
        List<BlockPos> lanes = LaneRegistry.all(level);
        lanes.sort((a, b) -> Integer.compare(a.getZ(), b.getZ()));
        laneA = lanes.get(0);
        laneB = lanes.size() > 1 ? lanes.get(1) : laneA;
        // point every monitor in range at its lanes (same logic as placing a new one)
        PinsetterBlockEntity ps = (PinsetterBlockEntity) level.getBlockEntity(laneA);
        LaneGeometry g = ps.geometry();
        for (BlockPos q : BlockPos.betweenClosed(laneA.offset(-30, -3, -30), laneA.offset(30, 6, 30))) {
            BlockState st = level.getBlockState(q);
            if (st.getBlock() instanceof me.pirot.bowling.block.ScoringMonitorBlock) {
                level.setBlockAndUpdate(q, st.setValue(MachineBlock.FACING, g.facing));
                BowlingMod.LOGGER.info("[capture] monitor at {} now faces {}", q, g.facing);
            }
        }
        BowlingMod.LOGGER.info("[capture] lanes {} / {}  length {} ft ({})", laneA, laneB,
                String.format("%.1f", g.lengthFeet()), ps.laneSource());
    }

    private static void view(MinecraftServer server, String which) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().get(0);
            PinsetterBlockEntity ps = (PinsetterBlockEntity) p.serverLevel().getBlockEntity(laneA);
            LaneGeometry g = ps.geometry();
            double latMid = 0.5 * ((laneB.getX() - laneA.getX()) * g.rx + (laneB.getZ() - laneA.getZ()) * g.rz);
            double s, lat = latMid, eye = 1.62;
            double lookS, lookLat = latMid, lookY;
            switch (which) {
                case "deck" -> {
                    s = g.headS - 3.2;
                    lat = 0.6;
                    lookS = g.headS + 0.4;
                    lookLat = 0;
                    lookY = g.laneY + 0.2;
                }
                case "monitor" -> {
                    double ms = g.s(nearestMonitorX(p, g), nearestMonitorZ(p, g));
                    s = ms - 2.2;
                    lookS = ms;
                    lookY = monitor != null && p.serverLevel().getBlockState(monitor).getValue(
                            me.pirot.bowling.block.ScoringMonitorBlock.HANGING) ? monitor.getY() + 0.4 : g.laneY + 0.7;
                }
                default -> {
                    s = -4.5;
                    lat = 0;
                    lookS = g.headS;
                    lookLat = 0;
                    lookY = g.laneY + 0.3;
                }
            }
            double x = g.worldX(s, lat), z = g.worldZ(s, lat), y = g.laneY;
            double tx = g.worldX(lookS, lookLat), tz = g.worldZ(lookS, lookLat);
            double dx = tx - x, dz = tz - z, dy = lookY - (y + eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
            p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch);
        });
    }

    private static BlockPos monitor;

    private static double nearestMonitorX(ServerPlayer p, LaneGeometry g) {
        findMonitor(p);
        return monitor == null ? g.foulX : monitor.getX() + 0.5;
    }

    private static double nearestMonitorZ(ServerPlayer p, LaneGeometry g) {
        findMonitor(p);
        return monitor == null ? g.foulZ : monitor.getZ() + 0.5;
    }

    private static void findMonitor(ServerPlayer p) {
        if (monitor != null) {
            return;
        }
        for (BlockPos q : BlockPos.betweenClosed(laneA.offset(-30, -3, -30), laneA.offset(30, 6, 30))) {
            if (p.serverLevel().getBlockState(q).getBlock() instanceof me.pirot.bowling.block.ScoringMonitorBlock) {
                monitor = q.immutable();
                return;
            }
        }
    }

    private static void bowl(MinecraftServer server, BlockPos lanePos, double board, double aimDeg) {
        ServerPlayer p = server.getPlayerList().getPlayers().get(0);
        PinsetterBlockEntity ps = (PinsetterBlockEntity) p.serverLevel().getBlockEntity(lanePos);
        LaneGeometry g = ps.geometry();
        double lat = 0.5 - (board - 0.5) / 39.0;
        double a = Math.toRadians(aimDeg);
        double dx = g.fx * Math.cos(a) - g.rx * Math.sin(a), dz = g.fz * Math.cos(a) - g.rz * Math.sin(a);
        BowlingBallEntity ball = new BowlingBallEntity(p.serverLevel(), BallSkins.create(8), p);
        ball.setPos(g.worldX(-0.2, lat), g.laneY, g.worldZ(-0.2, lat));
        ball.launch(dx, dz, 15 / 2.23694, 340, 45, 1, false);
        p.serverLevel().addFreshEntity(ball);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bowling_" + name + ".png", mc.getMainRenderTarget(),
                msg -> BowlingMod.LOGGER.info("[capture] {}", msg.getString()));
    }
}
