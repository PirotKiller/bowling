package me.pirot.bowling.block.entity;

import me.pirot.bowling.block.OilMachineBlock;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneOil;
import me.pirot.bowling.lane.LaneRegistry;
import me.pirot.bowling.lane.OilPattern;
import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/**
 * Lane conditioning machine. Place it on the approach/foul line of a lane, pick a pattern
 * and start it: it strips the old oil and lays the new pattern foot by foot as it walks to
 * the pin deck, then drives back to where it started.
 */
public class OilMachineBlockEntity extends BlockEntity {
    public static final double FORWARD_SPEED = 2.2;  // m/s
    public static final double RETURN_SPEED = 3.5;

    private int pattern;
    private boolean running;
    private long runStart;
    private BlockPos lanePos;
    private double startS, travel;
    private int rowsApplied;
    private Direction travelDir = Direction.NORTH;
    private float[][] units;

    public OilMachineBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.OIL_MACHINE.get(), pos, state);
    }

    public int pattern() {
        return pattern;
    }

    public boolean running() {
        return running;
    }

    public Direction travelDir() {
        return travelDir;
    }

    public void setPattern(int p) {
        pattern = Math.floorMod(p, OilPattern.ALL.size());
        sync();
    }

    /** Offset along the lane (blocks) at the given time, for rendering. */
    public double offsetAt(float partial) {
        if (!running || level == null) {
            return 0;
        }
        double t = (level.getGameTime() - runStart + partial) / 20.0;
        double fwd = travel / FORWARD_SPEED;
        if (t < fwd) {
            return FORWARD_SPEED * t;
        }
        return Math.max(0, travel - RETURN_SPEED * (t - fwd));
    }

    /** 0..1 progress of the whole run. */
    public float runProgress() {
        if (!running || level == null || travel <= 0) {
            return 0;
        }
        double total = travel / FORWARD_SPEED + travel / RETURN_SPEED;
        return (float) Math.min(1, (level.getGameTime() - runStart) / 20.0 / total);
    }

    public PinsetterBlockEntity findLane() {
        if (level == null) {
            return null;
        }
        double x = worldPosition.getX() + 0.5, z = worldPosition.getZ() + 0.5;
        PinsetterBlockEntity best = null;
        for (BlockPos p : LaneRegistry.all(level)) {
            if (level.getBlockEntity(p) instanceof PinsetterBlockEntity ps) {
                LaneGeometry g = ps.geometry();
                double s = g.s(x, z), lat = g.lat(x, z);
                if (Math.abs(lat) < 0.6 && s > -6 && s < 6 && Math.abs(g.laneY - worldPosition.getY()) < 1.5) {
                    best = ps;
                }
            }
        }
        return best;
    }

    public void start(Player player) {
        if (running || level == null) {
            return;
        }
        PinsetterBlockEntity lane = findLane();
        if (lane == null) {
            player.displayClientMessage(Component.literal("No lane found. Put the machine on the lane near the foul line, in line with a pinsetter.")
                    .withStyle(ChatFormatting.RED), false);
            return;
        }
        LaneGeometry g = lane.geometry();
        lanePos = lane.getBlockPos();
        startS = g.s(worldPosition.getX() + 0.5, worldPosition.getZ() + 0.5);
        travel = Math.max(1, g.headS + 0.2 - startS);
        travelDir = g.facing;
        rowsApplied = 0;
        runStart = level.getGameTime();
        running = true;
        units = OilPattern.get(pattern).units();
        level.setBlock(worldPosition, getBlockState().setValue(OilMachineBlock.RUNNING, true), 3);
        level.playSound(null, worldPosition, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.4f, 1.4f);
        player.displayClientMessage(Component.literal("Conditioning lane: " + OilPattern.get(pattern).name())
                .withStyle(ChatFormatting.AQUA), true);
        sync();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, OilMachineBlockEntity be) {
        if (!be.running) {
            return;
        }
        if (!(be.lanePos != null && level.getBlockEntity(be.lanePos) instanceof PinsetterBlockEntity lane)) {
            be.stop();
            return;
        }
        if (be.units == null) {
            be.units = OilPattern.get(be.pattern).units();
        }
        double t = (level.getGameTime() - be.runStart) / 20.0;
        double fwdTime = be.travel / FORWARD_SPEED;
        double machineS = be.startS + (t < fwdTime ? FORWARD_SPEED * t : be.travel);
        boolean changed = false;
        double oilS = lane.geometry().oilS(machineS);
        while (be.rowsApplied < LaneOil.ROWS && (be.rowsApplied + 0.5) * LaneGeometry.FT <= oilS) {
            lane.oil().applyRow(be.units, be.rowsApplied++);
            changed = true;
        }
        if (t >= fwdTime && be.rowsApplied < LaneOil.ROWS) {
            while (be.rowsApplied < LaneOil.ROWS) {
                lane.oil().applyRow(be.units, be.rowsApplied++);
            }
            changed = true;
        }
        if (changed) {
            lane.markOilDirty();
        }
        if (level.getGameTime() % 30 == 0) {
            level.playSound(null, pos, SoundEvents.MINECART_INSIDE, SoundSource.BLOCKS, 0.12f, 1.6f);
        }
        if (t >= fwdTime + be.travel / RETURN_SPEED) {
            lane.setOilPattern(be.pattern);
            be.stop();
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6f, 1.2f);
        }
    }

    private void stop() {
        running = false;
        if (level != null && getBlockState().getValue(OilMachineBlock.RUNNING)) {
            level.setBlock(worldPosition, getBlockState().setValue(OilMachineBlock.RUNNING, false), 3);
        }
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(22, 2, 22);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        write(tag);
    }

    private void write(CompoundTag tag) {
        tag.putInt("Pattern", pattern);
        tag.putBoolean("Running", running);
        tag.putLong("RunStart", runStart);
        tag.putDouble("StartS", startS);
        tag.putDouble("Travel", travel);
        tag.putInt("Rows", rowsApplied);
        tag.putString("Dir", travelDir.getName());
        if (lanePos != null) {
            tag.putLong("Lane", lanePos.asLong());
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        pattern = tag.getInt("Pattern");
        running = tag.getBoolean("Running");
        runStart = tag.getLong("RunStart");
        startS = tag.getDouble("StartS");
        travel = tag.getDouble("Travel");
        rowsApplied = tag.getInt("Rows");
        Direction d = Direction.byName(tag.getString("Dir"));
        travelDir = d == null ? Direction.NORTH : d;
        lanePos = tag.contains("Lane") ? BlockPos.of(tag.getLong("Lane")) : null;
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        write(tag);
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
