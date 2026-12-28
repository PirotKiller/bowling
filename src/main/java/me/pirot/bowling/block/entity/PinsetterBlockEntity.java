package me.pirot.bowling.block.entity;

import me.pirot.bowling.block.LaneDecalBlock;
import me.pirot.bowling.block.PinsetterBlock;
import me.pirot.bowling.registry.ModBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import me.pirot.bowling.entity.BowlingBallEntity;
import me.pirot.bowling.lane.BowlingGame;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneOil;
import me.pirot.bowling.lane.LaneRegistry;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.lane.PinPhysics;
import me.pirot.bowling.network.ModNetwork;
import me.pirot.bowling.network.PinSyncPacket;
import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.UUID;

public class PinsetterBlockEntity extends BlockEntity {
    /** Machine cycle. Durations in ticks; 0 = waits for an event. */
    public enum Phase {
        READY(0), BALL(0), SETTLE(0), GUARD_DOWN(10), PICKUP(16), LIFT(16), SWEEP_BACK(18), SWEEP_FWD(18),
        RESPOT(16), NEW_RACK(16), TABLE_UP(16), GUARD_UP(10);

        public final int duration;

        Phase(int duration) {
            this.duration = duration;
        }
    }

    private static final double SUB_DT = 0.05 / BowlingBallEntity.SUBSTEPS;
    public static final float SWEEP_UP = 12f, SWEEP_BACK_Z = -17f, TABLE_UP_Y = 13f;

    private LaneGeometry geo;
    private PinPhysics sim;
    private final LaneOil oil = new LaneOil();
    private final BowlingGame game = new BowlingGame();
    private int oilPattern;
    private boolean oilInitialised;

    private Phase phase = Phase.READY;
    private long phaseStart;
    private boolean respotCycle;
    private int respotMask;
    private int lastStanding = 0x3FF;

    // the roll in progress
    private UUID rollBowler, activeBall;
    private String rollName = "";
    private boolean rollFoul, rollHitPins;
    private int standingBefore = 0x3FF;
    private long ballDoneTime = -1, ballReleaseTime;
    private double rollSpeed;
    private String lastResult = "";

    private long lastSimTick = -1;
    private boolean registered;
    private int measureCooldown;
    private String laneSource = "regulation";
    private boolean pinsMoved, oilDirty, needsSync;
    private int oilSyncCooldown;

    // client interpolation
    public final Vector3f[] prevPos = new Vector3f[PinPhysics.PINS], curPos = new Vector3f[PinPhysics.PINS];
    public final Quaternionf[] prevRot = new Quaternionf[PinPhysics.PINS], curRot = new Quaternionf[PinPhysics.PINS];
    public final int[] clientState = new int[PinPhysics.PINS];
    private boolean packetThisTick;

    public PinsetterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PINSETTER.get(), pos, state);
        for (int i = 0; i < PinPhysics.PINS; i++) {
            prevPos[i] = new Vector3f();
            curPos[i] = new Vector3f();
            prevRot[i] = new Quaternionf();
            curRot[i] = new Quaternionf();
        }
        geometry();
        snapClientPins();
    }

    public LaneGeometry geometry() {
        if (geo == null) {
            geo = new LaneGeometry(worldPosition, getBlockState().getValue(PinsetterBlock.FACING));
            sim = new PinPhysics(geo);
        }
        return geo;
    }

    public PinPhysics sim() {
        geometry();
        return sim;
    }

    public LaneOil oil() {
        return oil;
    }

    public BowlingGame game() {
        return game;
    }

    public Phase phase() {
        return phase;
    }

    public long phaseStart() {
        return phaseStart;
    }

    public int oilPattern() {
        return oilPattern;
    }

    public int lastStanding() {
        return lastStanding;
    }

    public String lastResult() {
        return lastResult;
    }

    /** How the foul line was found: "foul line", "approach" or "regulation". */
    public String laneSource() {
        return laneSource;
    }

    private void ensureRegistered() {
        if (!registered && level != null) {
            LaneRegistry.add(level, worldPosition);
            registered = true;
        }
    }

    /**
     * Find the foul line: walk back from the pin deck toward the bowler looking for a Foul
     * Line marking or the first Approach block. Without either, it's a regulation 60 ft lane.
     */
    private void measureLane() {
        if (level == null) {
            return;
        }
        Direction facing = geometry().facing;
        Direction back = facing.getOpposite();
        double length = LaneGeometry.FOUL_TO_HEAD_PIN;
        String source = "regulation";
        Block foulLine = ModBlocks.DECALS.get("foul_line").get();
        for (int i = 3; i <= 40; i++) {
            BlockPos p = worldPosition.relative(back, i);
            if (!level.isLoaded(p)) {
                break;
            }
            BlockState above = level.getBlockState(p);
            if (above.is(foulLine)) {
                // the painted line sits 0.188 of a block in from the marking's pin-side edge
                double inside = above.getValue(LaneDecalBlock.FACING) == facing ? 0.188 : 0.812;
                length = i - 0.5 + inside - 0.4;
                source = "foul line";
                break;
            }
            if (level.getBlockState(p.below()).is(ModBlocks.APPROACH.get())) {
                length = i - 0.9;
                source = "approach";
                break;
            }
        }
        if (Math.abs(length - geo.headS) > 1e-6 || !source.equals(laneSource)) {
            geo.setLength(length);
            laneSource = source;
            needsSync = true;
        }
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null) {
            registered = false;
            ensureRegistered();
            if (!level.isClientSide) {
                measureLane();
                if (!oilInitialised) {
                    oil.applyAll(OilPattern.get(0).units());
                    oilInitialised = true;
                    setChanged();
                }
                if (phase == Phase.BALL || phase == Phase.SETTLE) {
                    // saved mid-roll: just give the lane a fresh rack
                    phase = Phase.READY;
                    sim().rackAll();
                    lastStanding = 0x3FF;
                }
            }
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) {
            LaneRegistry.remove(level, worldPosition);
        }
        registered = false;
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null) {
            LaneRegistry.remove(level, worldPosition);
        }
        registered = false;
    }

    @Override
    public AABB getRenderBoundingBox() {
        return geometry().renderBox();
    }

    // ----------------------------------------------------------- ball hooks

    /** Pins can only be hit while they're standing on the deck (not mid-cycle). */
    public boolean pinsLive() {
        return phase == Phase.READY || phase == Phase.BALL || phase == Phase.SETTLE;
    }

    /** Down-lane position of the sweep bar when it's lowered in front of the pins, else NaN. */
    public double sweepBarS() {
        float[] a = anim(phase, progress(0));
        if (a[0] > 6) {
            return Double.NaN;
        }
        return geometry().headS + 0.4 - (16 + a[1] - 8) / 16.0 - 0.0625;
    }

    public void onBallReleased(BowlingBallEntity ball, UUID bowler, String name, boolean foul, double speed) {
        if (phase != Phase.READY) {
            return; // dead ball: machine is cycling
        }
        rollBowler = bowler;
        rollName = name;
        rollFoul = foul;
        rollHitPins = false;
        rollSpeed = speed;
        activeBall = ball.getUUID();
        standingBefore = sim().standingMask();
        ballDoneTime = -1;
        ballReleaseTime = level.getGameTime();
        game.current = bowler;
        setPhase(Phase.BALL);
    }

    public void onBallFinished(BowlingBallEntity ball, boolean hitPins) {
        if (phase == Phase.BALL && ball.getUUID().equals(activeBall)) {
            rollHitPins = hitPins;
            ballDoneTime = level.getGameTime();
            setPhase(Phase.SETTLE);
        }
    }

    public void stepPinsWithBall(PinPhysics.Ball ball, double dt, long gameTime) {
        lastSimTick = gameTime;
        sim().step(dt, ball);
        pinsMoved = true;
    }

    public void markOilDirty() {
        oilDirty = true;
    }

    // ------------------------------------------------------------------ tick

    public static void serverTick(Level level, BlockPos pos, BlockState state, PinsetterBlockEntity be) {
        be.tickServer();
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, PinsetterBlockEntity be) {
        be.ensureRegistered();
        if (!be.packetThisTick) {
            for (int i = 0; i < PinPhysics.PINS; i++) {
                be.prevPos[i].set(be.curPos[i]);
                be.prevRot[i].set(be.curRot[i]);
            }
        }
        be.packetThisTick = false;
    }

    private void tickServer() {
        ensureRegistered();
        if (--measureCooldown <= 0 && (phase == Phase.READY || phase == Phase.GUARD_UP)) {
            measureCooldown = 40;
            measureLane();
        }
        long now = level.getGameTime();
        PinPhysics s = sim();
        if (lastSimTick != now && s.anyAwake()) {
            for (int i = 0; i < BowlingBallEntity.SUBSTEPS; i++) {
                s.step(SUB_DT, null);
            }
            pinsMoved = true;
        }
        lastSimTick = -1;

        if (phase == Phase.SWEEP_BACK) {
            pushDeadwood();
        }
        playImpactSounds();

        switch (phase) {
            case BALL -> {
                if (now - ballReleaseTime > 20 * 20) {   // ball vanished
                    ballDoneTime = now;
                    setPhase(Phase.SETTLE);
                }
            }
            case SETTLE -> {
                long since = now - ballDoneTime;
                if ((!s.anyAwake() && since > 25) || since > 110) {
                    finishRoll();
                }
            }
            default -> {
                if (phase.duration > 0 && now - phaseStart >= phase.duration) {
                    endPhase();
                }
            }
        }

        if (pinsMoved) {
            pinsMoved = false;
            ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(worldPosition)),
                    PinSyncPacket.of(this));
        }
        if (oilDirty && --oilSyncCooldown <= 0) {
            oilDirty = false;
            oilSyncCooldown = 20;
            needsSync = true;
        }
        if (needsSync) {
            needsSync = false;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    private void playImpactSounds() {
        PinPhysics s = sim();
        Level lvl = level;
        double hx = geo.worldX(geo.headS + 0.3, 0), hz = geo.worldZ(geo.headS + 0.3, 0);
        if (s.ballPinImpulse > 1.0) {
            float vol = (float) Math.min(1.6, s.ballPinImpulse / 8.0);
            lvl.playSound(null, hx, geo.laneY + 0.3, hz, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, vol * 0.55f, 1.55f);
            lvl.playSound(null, hx, geo.laneY + 0.3, hz, SoundEvents.BAMBOO_WOOD_BREAK, SoundSource.BLOCKS, vol, 0.8f);
        }
        if (s.pinPinImpulse > 0.4) {
            float vol = (float) Math.min(1.0, s.pinPinImpulse / 4.0);
            lvl.playSound(null, hx, geo.laneY + 0.3, hz, SoundEvents.BAMBOO_WOOD_HIT, SoundSource.BLOCKS, vol, 0.9f + lvl.random.nextFloat() * 0.4f);
        }
        if (s.pinWallImpulse > 1.5) {
            lvl.playSound(null, hx, geo.laneY + 0.3, hz, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.5f, 0.7f);
        }
        s.clearImpulses();
    }

    // ---------------------------------------------------------------- cycle

    private void setPhase(Phase p) {
        phase = p;
        phaseStart = level.getGameTime();
        needsSync = true;
        if (p == Phase.GUARD_DOWN || p == Phase.SWEEP_BACK || p == Phase.NEW_RACK || p == Phase.RESPOT) {
            level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.25f, 0.6f);
        }
    }

    private void finishRoll() {
        PinPhysics s = sim();
        int after = s.standingMask();
        int down = Integer.bitCount(standingBefore & ~after);
        BowlingGame.Bowler b = game.bowler(rollBowler == null ? new UUID(0, 0) : rollBowler, rollName);
        if (BowlingGame.isComplete(b.rolls)) {
            b.lastGame = BowlingGame.total(b.rolls);
            b.rolls.clear();
        }
        boolean firstBall = BowlingGame.nextBallFreshRack(b.rolls);
        b.rolls.add(rollFoul ? -1 : down);
        boolean fresh = BowlingGame.nextBallFreshRack(b.rolls);
        lastStanding = rollFoul ? standingBefore : after;
        announce(b, down, firstBall, after);

        respotCycle = !fresh;
        respotMask = rollFoul ? standingBefore : after;
        setPhase(Phase.GUARD_DOWN);
    }

    private void announce(BowlingGame.Bowler b, int down, boolean firstBall, int after) {
        String msg;
        ChatFormatting col = ChatFormatting.WHITE;
        if (rollFoul) {
            msg = "FOUL";
            col = ChatFormatting.RED;
        } else if (firstBall && down == 10) {
            msg = "STRIKE!";
            col = ChatFormatting.GOLD;
        } else if (!firstBall && after == 0 && down > 0) {
            msg = "SPARE!";
            col = ChatFormatting.GREEN;
        } else if (down == 0) {
            msg = rollHitPins ? "0 pins" : "Gutter ball";
            col = ChatFormatting.GRAY;
        } else {
            msg = down + (down == 1 ? " pin" : " pins");
            if (firstBall && isSplit(after)) {
                msg += " - split!";
                col = ChatFormatting.RED;
            }
        }
        lastResult = msg;
        Player p = rollBowler == null ? null : level.getPlayerByUUID(rollBowler);
        if (p != null) {
            p.displayClientMessage(Component.literal(msg).withStyle(col, ChatFormatting.BOLD)
                    .append(Component.literal(String.format("   %.1f mph   score %d", rollSpeed * 2.23694,
                            BowlingGame.total(b.rolls))).withStyle(ChatFormatting.GRAY)), true);
        }
        if (firstBall && down == 10) {
            level.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6f, 1.3f);
        }
    }

    /** Head pin down and two or more non-adjacent groups of pins standing. */
    public static boolean isSplit(int standing) {
        if ((standing & 1) != 0 || Integer.bitCount(standing) < 2) {
            return false;
        }
        int[][] adj = {{}, {0, 2, 3, 4}, {0, 1, 4, 5}, {1, 4, 6, 7}, {1, 2, 3, 5, 7, 8}, {2, 4, 8, 9},
                {3}, {3, 4}, {4, 5}, {5}};
        int start = Integer.numberOfTrailingZeros(standing);
        int seen = 1 << start, stack = 1 << start;
        while (stack != 0) {
            int i = Integer.numberOfTrailingZeros(stack);
            stack &= ~(1 << i);
            for (int j : adj[i]) {
                if ((standing & (1 << j)) != 0 && (seen & (1 << j)) == 0) {
                    seen |= 1 << j;
                    stack |= 1 << j;
                }
            }
            // adjacency is symmetric: also look for pins that list i as a neighbour
            for (int j = 0; j < 10; j++) {
                for (int n : adj[j]) {
                    if (n == i && (standing & (1 << j)) != 0 && (seen & (1 << j)) == 0) {
                        seen |= 1 << j;
                        stack |= 1 << j;
                    }
                }
            }
        }
        return seen != standing;
    }

    private void endPhase() {
        PinPhysics s = sim();
        switch (phase) {
            case GUARD_DOWN -> setPhase(respotCycle ? Phase.PICKUP : Phase.SWEEP_BACK);
            case PICKUP -> {
                for (int i = 0; i < PinPhysics.PINS; i++) {
                    if ((respotMask & (1 << i)) != 0) {
                        s.placeOnSpot(i);
                        s.pins[i].state = PinPhysics.TABLE;
                    }
                }
                pinsMoved = true;
                setPhase(Phase.LIFT);
            }
            case LIFT -> setPhase(Phase.SWEEP_BACK);
            case SWEEP_BACK -> {
                for (PinPhysics.Pin p : s.pins) {
                    if (p.state == PinPhysics.DECK) {
                        p.state = PinPhysics.GONE;
                    }
                }
                pinsMoved = true;
                setPhase(Phase.SWEEP_FWD);
            }
            case SWEEP_FWD -> setPhase(respotCycle ? Phase.RESPOT : Phase.NEW_RACK);
            case RESPOT, NEW_RACK -> {
                for (int i = 0; i < PinPhysics.PINS; i++) {
                    if (phase == Phase.NEW_RACK || s.pins[i].state == PinPhysics.TABLE) {
                        s.placeOnSpot(i);
                    }
                }
                lastStanding = s.standingMask();
                pinsMoved = true;
                setPhase(Phase.TABLE_UP);
            }
            case TABLE_UP -> setPhase(Phase.GUARD_UP);
            case GUARD_UP -> setPhase(Phase.READY);
            default -> {
            }
        }
    }

    /** The sweep rakes fallen pins off the back of the deck into the pit. */
    private void pushDeadwood() {
        float[] a = anim(phase, progress(0));
        double barS = geometry().headS + 0.4 - (16 + a[1] - 8) / 16.0 - 0.0625;
        for (PinPhysics.Pin p : sim().pins) {
            if (p.state != PinPhysics.DECK) {
                continue;
            }
            double s = geo.s(p.pos.x, p.pos.z);
            if (s < barS + 0.12) {
                double push = barS + 0.12 - s;
                p.pos.x += geo.fx * push;
                p.pos.z += geo.fz * push;
                p.vel.x = geo.fx * 1.4;
                p.vel.z = geo.fz * 1.4;
                p.awake = true;
                pinsMoved = true;
            }
        }
    }

    // ------------------------------------------------------------- animation

    /** 0..1 progress through the current timed phase (client passes the partial tick). */
    public float progress(float partial) {
        if (level == null || phase.duration <= 0) {
            return 0;
        }
        float t = (level.getGameTime() - phaseStart + partial) / phase.duration;
        return Math.max(0, Math.min(1, t));
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    /** {sweep raise (px), sweep travel along the deck (px, negative = back), table raise (px)}. */
    public static float[] anim(Phase phase, float t) {
        float e = ease(t);
        float sweepY = SWEEP_UP, sweepZ = 0, tableY = TABLE_UP_Y;
        switch (phase) {
            case GUARD_DOWN -> sweepY = SWEEP_UP * (1 - e);
            case PICKUP -> {
                sweepY = 0;
                tableY = TABLE_UP_Y * (1 - e);
            }
            case LIFT -> {
                sweepY = 0;
                tableY = TABLE_UP_Y * e;
            }
            case SWEEP_BACK -> {
                sweepY = 0;
                sweepZ = SWEEP_BACK_Z * e;
            }
            case SWEEP_FWD -> {
                sweepY = 0;
                sweepZ = SWEEP_BACK_Z * (1 - e);
            }
            case RESPOT, NEW_RACK -> {
                sweepY = 0;
                tableY = TABLE_UP_Y * (1 - e);
            }
            case TABLE_UP -> {
                sweepY = 0;
                tableY = TABLE_UP_Y * e;
            }
            case GUARD_UP -> sweepY = SWEEP_UP * e;
            default -> {
            }
        }
        return new float[]{sweepY, sweepZ, tableY};
    }

    // ---------------------------------------------------------------- actions

    public void resetPins() {
        if (phase == Phase.READY || phase == Phase.BALL || phase == Phase.SETTLE) {
            respotCycle = false;
            setPhase(Phase.GUARD_DOWN);
        }
    }

    public void newGame() {
        game.clear();
        lastResult = "";
        needsSync = true;
        resetPins();
    }

    public void applyOil(float[][] units, int pattern) {
        oil.applyAll(units);
        oilPattern = pattern;
        oilInitialised = true;
        needsSync = true;
    }

    public void setOilPattern(int pattern) {
        oilPattern = pattern;
        needsSync = true;
    }

    // ------------------------------------------------------------------- sync

    /** Client: new pin poses from the server; interpolation runs from the last shown pose. */
    public void readPinPacket(PinSyncPacket pkt) {
        for (int i = 0; i < PinPhysics.PINS; i++) {
            boolean snap = clientState[i] != pkt.state[i];
            clientState[i] = pkt.state[i];
            prevPos[i].set(curPos[i]);
            prevRot[i].set(curRot[i]);
            curPos[i].set(pkt.pos3[i * 3], pkt.pos3[i * 3 + 1], pkt.pos3[i * 3 + 2]);
            curRot[i].set(pkt.rot[i * 4], pkt.rot[i * 4 + 1], pkt.rot[i * 4 + 2], pkt.rot[i * 4 + 3]);
            if (snap) {
                prevPos[i].set(curPos[i]);
                prevRot[i].set(curRot[i]);
            }
        }
        packetThisTick = true;
    }

    private void snapClientPins() {
        PinPhysics s = sim();
        for (int i = 0; i < PinPhysics.PINS; i++) {
            PinPhysics.Pin p = s.pins[i];
            curPos[i].set((float) (p.pos.x - worldPosition.getX()), (float) (p.pos.y - worldPosition.getY()),
                    (float) (p.pos.z - worldPosition.getZ()));
            curRot[i].set((float) p.rot.x, (float) p.rot.y, (float) p.rot.z, (float) p.rot.w);
            prevPos[i].set(curPos[i]);
            prevRot[i].set(curRot[i]);
            clientState[i] = p.state;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        writeShared(tag);
        tag.putBoolean("OilInit", oilInitialised);
        tag.putBoolean("Respot", respotCycle);
        tag.putInt("RespotMask", respotMask);
    }

    private void writeShared(CompoundTag tag) {
        tag.putString("Phase", phase.name());
        tag.putLong("PhaseStart", phaseStart);
        tag.put("Game", game.save());
        tag.putByteArray("Oil", oil.toBytes());
        tag.putInt("OilPattern", oilPattern);
        tag.putInt("Standing", lastStanding);
        tag.putString("Result", lastResult);
        tag.putDouble("LaneLength", geometry().headS);
        tag.putString("LaneSource", laneSource);
        PinPhysics s = sim();
        int[] states = new int[PinPhysics.PINS];
        long[] data = new long[PinPhysics.PINS * 7];
        for (int i = 0; i < PinPhysics.PINS; i++) {
            PinPhysics.Pin p = s.pins[i];
            states[i] = p.state;
            double[] v = {p.pos.x - worldPosition.getX(), p.pos.y - worldPosition.getY(), p.pos.z - worldPosition.getZ(),
                    p.rot.x, p.rot.y, p.rot.z, p.rot.w};
            for (int k = 0; k < 7; k++) {
                data[i * 7 + k] = Double.doubleToRawLongBits(v[k]);
            }
        }
        tag.putIntArray("PinState", states);
        tag.putLongArray("PinData", data);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        try {
            phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.READY;
        }
        phaseStart = tag.getLong("PhaseStart");
        game.load(tag.getCompound("Game"));
        if (tag.contains("Oil")) {
            oil.fromBytes(tag.getByteArray("Oil"));
        }
        oilPattern = tag.getInt("OilPattern");
        lastStanding = tag.contains("Standing") ? tag.getInt("Standing") : 0x3FF;
        lastResult = tag.getString("Result");
        if (tag.contains("LaneLength")) {
            geometry().setLength(tag.getDouble("LaneLength"));
            laneSource = tag.getString("LaneSource");
        }
        if (tag.contains("OilInit")) {
            oilInitialised = tag.getBoolean("OilInit");
            respotCycle = tag.getBoolean("Respot");
            respotMask = tag.getInt("RespotMask");
        }
        int[] states = tag.getIntArray("PinState");
        long[] data = tag.getLongArray("PinData");
        if (states.length == PinPhysics.PINS && data.length == PinPhysics.PINS * 7) {
            PinPhysics s = sim();
            for (int i = 0; i < PinPhysics.PINS; i++) {
                PinPhysics.Pin p = s.pins[i];
                double[] v = new double[7];
                for (int k = 0; k < 7; k++) {
                    v[k] = Double.longBitsToDouble(data[i * 7 + k]);
                }
                p.state = states[i];
                p.pos.set(v[0] + worldPosition.getX(), v[1] + worldPosition.getY(), v[2] + worldPosition.getZ());
                p.rot.set(v[3], v[4], v[5], v[6]).normalize();
                p.vel.zero();
                p.angVel.zero();
                p.awake = p.state == PinPhysics.DECK && p.tilt() > Math.toRadians(3) && p.tilt() < Math.toRadians(55);
            }
            snapClientPins();
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        writeShared(tag);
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
