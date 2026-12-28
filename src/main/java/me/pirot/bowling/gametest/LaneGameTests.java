package me.pirot.bowling.gametest;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.MachineBlock;
import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.lane.BowlingGame;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * In-world integration tests (run with gradlew runGameTestServer). They build a real
 * spruce-plank lane, throw balls and check the pinsetter cycle and the score sheet.
 */
@GameTestHolder(BowlingMod.MODID)
@PrefixGameTestTemplate(false)
public final class LaneGameTests {
    private static final BlockPos PINSETTER = new BlockPos(2, 2, 1);

    private LaneGameTests() {
    }

    private static PinsetterBlockEntity buildLane(GameTestHelper h) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 27; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.SPRUCE_PLANKS);
            }
        }
        h.setBlock(PINSETTER, ModBlocks.PINSETTER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        return (PinsetterBlockEntity) h.getBlockEntity(PINSETTER);
    }

    private static BowlingBallEntity bowl(GameTestHelper h, PinsetterBlockEntity lane, Player p, double board, double aimDeg, int skin) {
        return bowl(h, lane, p, board, aimDeg, skin, 17);
    }

    private static BowlingBallEntity bowl(GameTestHelper h, PinsetterBlockEntity lane, Player p, double board, double aimDeg,
                                          int skin, double mph) {
        LaneGeometry g = lane.geometry();
        double lat = 0.5 - (board - 0.5) / 39.0;
        double a = Math.toRadians(aimDeg);
        double dx = g.fx * Math.cos(a) - g.rx * Math.sin(a), dz = g.fz * Math.cos(a) - g.rz * Math.sin(a);
        BowlingBallEntity ball = new BowlingBallEntity(h.getLevel(), BallSkins.create(skin), p);
        ball.setPos(g.worldX(-0.2, lat), g.laneY, g.worldZ(-0.2, lat));
        ball.launch(dx, dz, mph / 2.23694, 340, 45, 1, false);
        h.getLevel().addFreshEntity(ball);
        return ball;
    }

    @GameTest(template = "lane", timeoutTicks = 700)
    public static void pocketShotScoresAndResets(GameTestHelper h) {
        PinsetterBlockEntity lane = buildLane(h);
        Player p = h.makeMockPlayer();
        h.runAfterDelay(5, () -> bowl(h, lane, p, 20, -2.8, 8));
        h.succeedWhen(() -> {
            BowlingGame.Bowler b = lane.game().find(p.getUUID());
            h.assertTrue(b != null && b.rolls.size() == 1, "roll not recorded yet");
            h.assertTrue(lane.phase() == PinsetterBlockEntity.Phase.READY, "pinsetter still cycling: " + lane.phase());
            int standing = Integer.bitCount(lane.sim().standingMask());
            int pins = b.rolls.get(0);
            h.assertTrue(pins >= 7, "pocket shot only knocked down " + pins);
            h.assertTrue(pins == 10 ? standing == 10 : standing == 10 - pins,
                    "deck after cycle has " + standing + " pins for a roll of " + pins);
            BowlingMod.LOGGER.info("[gametest] pocket shot: {} pins ({}), deck now {} standing", pins, lane.lastResult(), standing);
        });
    }

    @GameTest(template = "lane", timeoutTicks = 700)
    public static void gutterBallScoresZero(GameTestHelper h) {
        PinsetterBlockEntity lane = buildLane(h);
        Player p = h.makeMockPlayer();
        h.runAfterDelay(5, () -> bowl(h, lane, p, 3, -1.5, 12));
        h.succeedWhen(() -> {
            BowlingGame.Bowler b = lane.game().find(p.getUUID());
            h.assertTrue(b != null && b.rolls.size() == 1, "roll not recorded yet");
            h.assertTrue(lane.phase() == PinsetterBlockEntity.Phase.READY, "still cycling");
            h.assertTrue(b.rolls.get(0) == 0, "gutter ball scored " + b.rolls.get(0));
            h.assertTrue(Integer.bitCount(lane.sim().standingMask()) == 10, "pins disturbed by a gutter ball");
            BowlingMod.LOGGER.info("[gametest] gutter ball: {}", lane.lastResult());
        });
    }

    /** A short "basement" lane: approach blocks 9 blocks from the deck set the foul line. */
    @GameTest(template = "lane", timeoutTicks = 700)
    public static void shortLaneUsesApproachAsFoulLine(GameTestHelper h) {
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 15; z++) {
                h.setBlock(new BlockPos(x, 1, z), z >= 10 && x == 2 ? ModBlocks.APPROACH.get() : Blocks.SPRUCE_PLANKS);
            }
        }
        h.setBlock(PINSETTER, ModBlocks.PINSETTER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PinsetterBlockEntity lane = (PinsetterBlockEntity) h.getBlockEntity(PINSETTER);
        // a monitor placed above the approach should turn its screen toward the bowler
        BlockPos monitorPos = new BlockPos(3, 4, 12);
        Player p = h.makeMockPlayer();
        h.runAfterDelay(45, () -> {
            h.assertTrue(Math.abs(lane.geometry().headS - 8.1) < 0.01,
                    "lane length " + lane.geometry().headS + " (" + lane.laneSource() + ")");
            BlockPos abs = h.absolutePos(monitorPos);
            var ctx = new net.minecraft.world.item.context.BlockPlaceContext(h.getLevel(), p,
                    net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(ModBlocks.SCORING_MONITOR.get()),
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs), Direction.UP, abs, false));
            var state = ModBlocks.SCORING_MONITOR.get().getStateForPlacement(ctx);
            h.assertTrue(state != null && state.getValue(MachineBlock.FACING) == lane.geometry().facing,
                    "monitor faced " + (state == null ? null : state.getValue(MachineBlock.FACING)));
            bowl(h, lane, p, 12, -1.88, 8, 15);
        });
        h.succeedWhen(() -> {
            BowlingGame.Bowler b = lane.game().find(p.getUUID());
            h.assertTrue(b != null && b.rolls.size() == 1, "roll not recorded on the short lane");
            h.assertTrue(lane.phase() == PinsetterBlockEntity.Phase.READY, "still cycling");
            BowlingMod.LOGGER.info("[gametest] short lane {} ft ({}): {}", String.format("%.1f", lane.geometry().lengthFeet()),
                    lane.laneSource(), lane.lastResult());
        });
    }

    @GameTest(template = "lane")
    public static void recipesLoad(GameTestHelper h) {
        long ours = h.getLevel().getRecipeManager().getRecipeIds()
                .filter(id -> id.getNamespace().equals(BowlingMod.MODID)).count();
        BowlingMod.LOGGER.info("[gametest] bowling recipes loaded: {}", ours);
        h.assertTrue(ours == 24, "expected 24 bowling recipes, found " + ours);
        h.succeed();
    }

    @GameTest(template = "lane", timeoutTicks = 900)
    public static void oilMachineLaysPattern(GameTestHelper h) {
        PinsetterBlockEntity lane = buildLane(h);
        LaneGeometry g = lane.geometry();
        BlockPos machinePos = BlockPos.containing(g.worldX(0.3, 0), g.laneY, g.worldZ(0.3, 0));
        h.getLevel().setBlockAndUpdate(machinePos, ModBlocks.OIL_MACHINE.get().defaultBlockState()
                .setValue(MachineBlock.FACING, Direction.NORTH));
        Player p = h.makeMockPlayer();
        h.runAfterDelay(5, () -> {
            OilMachineBlockEntity m = (OilMachineBlockEntity) h.getLevel().getBlockEntity(machinePos);
            m.setPattern(5); // Shark
            m.start(p);
            h.assertTrue(m.running(), "machine did not start - lane not found");
        });
        h.succeedWhen(() -> {
            OilMachineBlockEntity m = (OilMachineBlockEntity) h.getLevel().getBlockEntity(machinePos);
            h.assertTrue(m != null && !m.running(), "still running");
            h.assertTrue(lane.oilPattern() == 5, "lane pattern is " + lane.oilPattern());
            double oil45 = lane.oil().sample(45 * LaneGeometry.FT, 0);
            h.assertTrue(oil45 > 0.05, "no oil at 45 ft on a 48 ft pattern: " + oil45);
            BowlingMod.LOGGER.info("[gametest] oil machine laid Shark: centre oil at 45 ft = {}", oil45);
        });
    }
}
