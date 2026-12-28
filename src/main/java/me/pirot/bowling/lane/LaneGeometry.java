package me.pirot.bowling.lane;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Real-scale lane coordinate system built from a pinsetter's position and facing.
 * <p>
 * {@code s}   = distance down the lane from the foul line (metres = blocks), toward the pins.<br>
 * {@code lat} = lateral offset from the lane centre, positive to the bowler's right.<br>
 * The lane is 1 block wide (39 boards), gutters are 0.25 wide, the head pin is 60 ft from the foul line.
 */
public final class LaneGeometry {
    public static final double FOUL_TO_HEAD_PIN = 18.288;    // 60 ft
    public static final double HALF_WIDTH = 0.5;
    public static final double GUTTER_WIDTH = 0.25;
    public static final double KICKBACK = HALF_WIDTH + GUTTER_WIDTH;
    public static final double GUTTER_DEPTH = 0.12;
    public static final double FT = 0.3048;
    public static final int BOARDS = 39;

    /** Pin spots in model pixels inside the pinsetter block (model facing north), pins 1..10. */
    public static final double[][] PIN_SPOTS_PX = new double[10][2];

    static {
        double[][] rows = {{0}, {-6, 6}, {-12, 0, 12}, {-18, -6, 6, 18}};
        int i = 0;
        for (int r = 0; r < rows.length; r++) {
            for (double dx : rows[r]) {
                PIN_SPOTS_PX[i][0] = 8 + dx * 16 / 41.5;
                PIN_SPOTS_PX[i][1] = 14.4 - r * 10.392 * 16 / 39.37;
                i++;
            }
        }
    }

    public final BlockPos pos;
    public final Direction facing;
    public final double fx, fz;   // forward (toward the pins)
    public final double rx, rz;   // bowler's right
    public final double cx, cz;   // centre of the pinsetter block
    public final double laneY;
    public double foulX, foulZ;
    public double headS, deckEndS, curtainS;
    public static final double MIN_LENGTH = 3.0;

    public LaneGeometry(BlockPos pos, Direction facing) {
        this(pos, facing, FOUL_TO_HEAD_PIN);
    }

    public LaneGeometry(BlockPos pos, Direction facing, double foulToHead) {
        this.pos = pos;
        this.facing = facing;
        this.fx = facing.getStepX();
        this.fz = facing.getStepZ();
        this.rx = -fz;
        this.rz = fx;
        this.cx = pos.getX() + 0.5;
        this.cz = pos.getZ() + 0.5;
        this.laneY = pos.getY();
        setLength(foulToHead);
    }

    /**
     * Distance from the foul line to the head pin. Regulation is 60 ft, but lanes can be
     * built shorter (e.g. in a house); everything near the pins stays put, only the foul
     * line moves.
     */
    public void setLength(double foulToHead) {
        foulToHead = Math.max(MIN_LENGTH, foulToHead);
        // head pin sits 6.4 px toward the bowler from the block centre
        double hx = cx - fx * 0.4, hz = cz - fz * 0.4;
        this.foulX = hx - fx * foulToHead;
        this.foulZ = hz - fz * foulToHead;
        this.headS = foulToHead;
        this.deckEndS = headS + 0.9;     // pin-side edge of the pinsetter block
        this.curtainS = headS + 1.74;    // pit curtain
    }

    /** Oil patterns are defined over 60 ft; shorter lanes get the pattern scaled to fit. */
    public double oilScale() {
        return FOUL_TO_HEAD_PIN / headS;
    }

    /** Position on the 60 ft oil grid for a real distance down this lane. */
    public double oilS(double s) {
        return s * oilScale();
    }

    /**
     * Shorter lanes give the ball less distance to hook, so the coverstock grips harder in
     * proportion to keep the classic skid / hook / roll shape (capped for very short lanes).
     */
    public double frictionScale() {
        return Math.max(1.0, Math.min(2.5, oilScale()));
    }

    public double lengthFeet() {
        return headS / FT;
    }

    public double s(double x, double z) {
        return (x - foulX) * fx + (z - foulZ) * fz;
    }

    public double lat(double x, double z) {
        return (x - cx) * rx + (z - cz) * rz;
    }

    public double worldX(double s, double lat) {
        return foulX + fx * s + rx * lat;
    }

    public double worldZ(double s, double lat) {
        return foulZ + fz * s + rz * lat;
    }

    /** Board number 1..39, board 1 on the right edge. */
    public static int board(double lat) {
        int b = (int) Math.floor((HALF_WIDTH - lat) * BOARDS) + 1;
        return Math.max(1, Math.min(BOARDS, b));
    }

    /** Lateral offset (block coordinates relative to pinsetter block centre) of pin spot i. */
    public static double spotLat(int i) {
        return (PIN_SPOTS_PX[i][0] - 8) / 16.0;
    }

    /** Distance down-lane (s) of pin spot i. */
    public double spotS(int i) {
        return headS + (14.4 - PIN_SPOTS_PX[i][1]) / 16.0;
    }

    public Vec3 spotWorld(int i) {
        double s = spotS(i), lat = spotLat(i);
        return new Vec3(worldX(s, lat), laneY, worldZ(s, lat));
    }

    /** True if (x,z) is anywhere on this lane, from behind the approach to the pit. */
    public boolean contains(double x, double z, double y) {
        double s = s(x, z);
        // 1.05 so the shared approach between two lanes (where the ball return sits) still counts
        return s > -6.5 && s < curtainS + 0.5 && Math.abs(lat(x, z)) < 1.05 && Math.abs(y - laneY) < 2.5;
    }

    public AABB renderBox() {
        double ax = worldX(-1, -1.2), az = worldZ(-1, -1.2);
        double bx = worldX(curtainS + 1, 1.2), bz = worldZ(curtainS + 1, 1.2);
        return new AABB(Math.min(ax, bx), laneY - 1.5, Math.min(az, bz), Math.max(ax, bx), laneY + 3, Math.max(az, bz));
    }

    /** Blockstate-style Y rotation (north=0, east=90...) for rendering models authored facing north. */
    public static int modelYRot(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }
}
