package me.pirot.bowling.entity;

import me.pirot.bowling.block.entity.BallReturnBlockEntity;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.client.ClientHooks;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.lane.BallPhysics;
import me.pirot.bowling.lane.LaneGeometry;
import me.pirot.bowling.lane.LaneRegistry;
import me.pirot.bowling.lane.PinPhysics;
import me.pirot.bowling.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Quaternionf;

import java.util.UUID;

public class BowlingBallEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(BowlingBallEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Float> SPIN_X = SynchedEntityData.defineId(BowlingBallEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPIN_Z = SynchedEntityData.defineId(BowlingBallEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(BowlingBallEntity.class, EntityDataSerializers.FLOAT);

    public static final int SUBSTEPS = 40;
    private static final double DT = 0.05 / SUBSTEPS;

    public final BallPhysics phys = new BallPhysics();
    private final PinPhysics.Ball pinProxy = new PinPhysics.Ball();
    private UUID owner;
    private String ownerName = "";
    private BlockPos lanePos;
    private boolean registered, foul, hitPins;
    private double releaseSpeed;
    private int slowTicks, age;

    // client-side visual rotation
    public final Quaternionf rot = new Quaternionf(), prevRot = new Quaternionf();
    private boolean soundStarted;

    public BowlingBallEntity(EntityType<? extends BowlingBallEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public BowlingBallEntity(Level level, ItemStack stack, Player thrower) {
        this(ModEntities.BOWLING_BALL.get(), level);
        setItem(stack);
        this.owner = thrower.getUUID();
        this.ownerName = thrower.getGameProfile().getName();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(ITEM, ItemStack.EMPTY);
        entityData.define(SPIN_X, 0f);
        entityData.define(SPIN_Z, 0f);
        entityData.define(SPEED, 0f);
    }

    public ItemStack getItem() {
        return entityData.get(ITEM);
    }

    public void setItem(ItemStack stack) {
        entityData.set(ITEM, stack);
        phys.hook = BallSkins.hook(stack);
        phys.length = BallSkins.length(stack);
        phys.massKg = BallSkins.weight(stack) * 0.4536;
    }

    public void launch(double dx, double dz, double speed, double revs, double axisDeg, int side, boolean foul) {
        phys.pos.set(getX(), getY() + BallPhysics.RADIUS, getZ());
        phys.release(dx, dz, speed, revs, axisDeg, side);
        this.releaseSpeed = speed;
        this.foul = foul;
    }

    public UUID getOwnerId() {
        return owner;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public double getReleaseSpeed() {
        return releaseSpeed;
    }

    // ------------------------------------------------------------------- tick

    @Override
    public void tick() {
        super.tick();
        age++;
        if (level().isClientSide) {
            clientTick();
            return;
        }
        if (getItem().isEmpty()) {
            discard();
            return;
        }
        PinsetterBlockEntity lane = currentLane();
        if (!registered) {
            registered = true;
            if (lane != null && lane.geometry().s(phys.pos.x, phys.pos.z) < 2.0) {
                lane.onBallReleased(this, owner, ownerName, foul, releaseSpeed);
            }
        }
        if (lane != null) {
            laneTick(lane);
        } else {
            worldTick();
        }
        setPos(phys.pos.x, phys.pos.y - BallPhysics.RADIUS, phys.pos.z);
        entityData.set(SPIN_X, (float) phys.spin.x);
        entityData.set(SPIN_Z, (float) phys.spin.z);
        entityData.set(SPEED, (float) phys.speed());
        setDeltaMovement(phys.vel.x, phys.vel.y, phys.vel.z);
        if (age > 20 * 60) {
            finish(lane);
        }
    }

    private PinsetterBlockEntity currentLane() {
        if (lanePos != null && level().getBlockEntity(lanePos) instanceof PinsetterBlockEntity ps
                && ps.geometry().contains(phys.pos.x, phys.pos.z, phys.pos.y)) {
            return ps;
        }
        PinsetterBlockEntity found = LaneRegistry.find(level(), phys.pos.x, phys.pos.y, phys.pos.z);
        lanePos = found == null ? null : found.getBlockPos();
        return found;
    }

    private void laneTick(PinsetterBlockEntity lane) {
        LaneGeometry g = lane.geometry();
        long now = level().getGameTime();
        boolean oilChanged = false;
        for (int i = 0; i < SUBSTEPS; i++) {
            oilChanged |= phys.stepLane(DT, g, lane.oil(), lane.sweepBarS());
            if (phys.mode == BallPhysics.DONE) {
                break;
            }
            double s = g.s(phys.pos.x, phys.pos.z);
            if (s > g.headS - 0.5 && lane.pinsLive()) {
                pinProxy.pos.set(phys.pos);
                pinProxy.vel.set(phys.vel);
                pinProxy.radius = BallPhysics.RADIUS;
                pinProxy.invMass = 1.0 / phys.massKg;
                pinProxy.maxImpulse = 0;
                lane.stepPinsWithBall(pinProxy, DT, now);
                if (pinProxy.maxImpulse > 0) {
                    hitPins = true;
                    phys.vel.x = pinProxy.vel.x;
                    phys.vel.z = pinProxy.vel.z;
                }
            }
        }
        if (oilChanged) {
            lane.markOilDirty();
        }
        if (phys.mode == BallPhysics.DONE) {
            finish(lane);
            return;
        }
        if (phys.speed() < 0.08) {
            if (++slowTicks > 50) {
                finish(lane);
            }
        } else {
            slowTicks = 0;
        }
    }

    /** Rolling around off a lane: simple block-aware physics so you can still roll it anywhere. */
    private void worldTick() {
        for (int i = 0; i < 10; i++) {
            double dt = 0.005;
            double floor = floorBelow(phys.pos.x, phys.pos.y, phys.pos.z);
            boolean grounded = phys.pos.y - BallPhysics.RADIUS <= floor + 0.01 && phys.vel.y <= 0.01;
            if (grounded) {
                phys.pos.y = floor + BallPhysics.RADIUS;
                phys.vel.y = 0;
                phys.frictionStep(dt, 0);
            } else {
                phys.vel.y -= BallPhysics.G * dt;
            }
            double nx = phys.pos.x + phys.vel.x * dt, nz = phys.pos.z + phys.vel.z * dt;
            if (solidAt(nx, phys.pos.y, phys.pos.z, phys.vel.x)) {
                phys.vel.x *= -0.35;
                phys.spin.x *= -0.35;
                nx = phys.pos.x;
            }
            if (solidAt(phys.pos.x, phys.pos.y, nz, phys.vel.z, true)) {
                phys.vel.z *= -0.35;
                phys.spin.z *= -0.35;
                nz = phys.pos.z;
            }
            phys.pos.x = nx;
            phys.pos.z = nz;
            phys.pos.y += phys.vel.y * dt;
            double f2 = floorBelow(phys.pos.x, phys.pos.y, phys.pos.z);
            if (phys.pos.y - BallPhysics.RADIUS < f2) {
                phys.pos.y = f2 + BallPhysics.RADIUS;
                phys.vel.y = Math.max(0, phys.vel.y);
            }
        }
        if (phys.pos.y < level().getMinBuildHeight() - 5) {
            discard();
            return;
        }
        if (phys.speed() < 0.05 && Math.abs(phys.vel.y) < 0.05) {
            if (++slowTicks > 40) {
                dropAsItem();
            }
        } else {
            slowTicks = 0;
        }
    }

    private double floorBelow(double x, double y, double z) {
        BlockPos base = BlockPos.containing(x, y - BallPhysics.RADIUS + 0.05, z);
        for (int dy = 0; dy >= -2; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            BlockState st = level().getBlockState(p);
            VoxelShape shape = st.getCollisionShape(level(), p);
            if (!shape.isEmpty()) {
                double top = p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top <= y - BallPhysics.RADIUS + 0.3) {
                    return top;
                }
            }
        }
        return -1e9;
    }

    private boolean solidAt(double x, double y, double z, double v) {
        return solidAt(x, y, z, v, false);
    }

    private boolean solidAt(double x, double y, double z, double v, boolean zAxis) {
        double off = Math.signum(v) * BallPhysics.RADIUS;
        double cx = zAxis ? x : x + off, cz = zAxis ? z + off : z;
        BlockPos p = BlockPos.containing(cx, y + 0.02, cz);
        VoxelShape shape = level().getBlockState(p).getCollisionShape(level(), p);
        return !shape.isEmpty() && p.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) > y - BallPhysics.RADIUS + 0.1;
    }

    private void finish(PinsetterBlockEntity lane) {
        if (isRemoved()) {
            return;
        }
        if (lane != null) {
            lane.onBallFinished(this, hitPins);
            BallReturnBlockEntity ret = BallReturnBlockEntity.findFor(level(), lane.geometry());
            if (ret != null && ret.queueBall(getItem().copy(), 60)) {
                discard();
                return;
            }
            Player p = owner == null ? null : level().getPlayerByUUID(owner);
            if (p != null && p.distanceToSqr(this) < 64 * 64 && p.getInventory().add(getItem().copy())) {
                discard();
                return;
            }
            LaneGeometry g = lane.geometry();
            ItemEntity item = new ItemEntity(level(), g.worldX(-1.5, 0), g.laneY + 0.3, g.worldZ(-1.5, 0), getItem().copy());
            level().addFreshEntity(item);
            discard();
            return;
        }
        dropAsItem();
    }

    private void dropAsItem() {
        if (!isRemoved()) {
            ItemEntity item = new ItemEntity(level(), getX(), getY() + 0.1, getZ(), getItem().copy());
            item.setDefaultPickUpDelay();
            level().addFreshEntity(item);
            discard();
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide && !isRemoved()) {
            if (lanePos != null && level().getBlockEntity(lanePos) instanceof PinsetterBlockEntity ps) {
                ps.onBallFinished(this, hitPins);
            }
            if (!player.getInventory().add(getItem().copy())) {
                player.drop(getItem().copy(), false);
            }
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double dist) {
        return dist < 128 * 128;
    }

    // ----------------------------------------------------------------- client

    public float clientSpeed() {
        return entityData.get(SPEED);
    }

    private void clientTick() {
        prevRot.set(rot);
        float sx = entityData.get(SPIN_X), sz = entityData.get(SPIN_Z);
        // contact-point velocity S = w x (0,-R,0)  ->  wz = Sx/R, wx = -Sz/R
        double wx = -sz / BallPhysics.RADIUS, wz = sx / BallPhysics.RADIUS;
        double w = Math.hypot(wx, wz);
        if (w > 1e-4) {
            Quaternionf dq = new Quaternionf().fromAxisAngleRad((float) (wx / w), 0, (float) (wz / w), (float) (w * 0.05));
            rot.premul(dq).normalize();
        }
        if (!soundStarted) {
            soundStarted = true;
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHooks.playRollSound(this));
        }
    }

    // -------------------------------------------------------------------- NBT

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        setItem(ItemStack.of(tag.getCompound("Item")));
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        ownerName = tag.getString("OwnerName");
        phys.pos.set(getX(), getY() + BallPhysics.RADIUS, getZ());
        phys.vel.set(tag.getDouble("VX"), tag.getDouble("VY"), tag.getDouble("VZ"));
        phys.spin.set(tag.getDouble("SX"), 0, tag.getDouble("SZ"));
        phys.mode = tag.getInt("Mode");
        registered = true;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Item", getItem().save(new CompoundTag()));
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putString("OwnerName", ownerName);
        tag.putDouble("VX", phys.vel.x);
        tag.putDouble("VY", phys.vel.y);
        tag.putDouble("VZ", phys.vel.z);
        tag.putDouble("SX", phys.spin.x);
        tag.putDouble("SZ", phys.spin.z);
        tag.putInt("Mode", phys.mode);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    public boolean isServerLevel() {
        return level() instanceof ServerLevel;
    }
}
