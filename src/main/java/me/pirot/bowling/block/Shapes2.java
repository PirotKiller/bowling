package me.pirot.bowling.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Builds per-facing VoxelShapes from boxes authored for a north-facing model (pixel units). */
public final class Shapes2 {
    private Shapes2() {
    }

    public static Map<Direction, VoxelShape> horizontal(double[]... boxes) {
        Map<Direction, VoxelShape> out = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape shape = Shapes.empty();
            for (double[] b : boxes) {
                shape = Shapes.joinUnoptimized(shape, rotated(d, b), BooleanOp.OR);
            }
            out.put(d, shape.optimize());
        }
        return out;
    }

    private static VoxelShape rotated(Direction d, double[] b) {
        double x1 = clamp(b[0]), y1 = clamp(b[1]), z1 = clamp(b[2]);
        double x2 = clamp(b[3]), y2 = clamp(b[4]), z2 = clamp(b[5]);
        double[] p = switch (d) {
            case EAST -> new double[]{16 - z2, x1, 16 - z1, x2};
            case SOUTH -> new double[]{16 - x2, 16 - z2, 16 - x1, 16 - z1};
            case WEST -> new double[]{z1, 16 - x2, z2, 16 - x1};
            default -> new double[]{x1, z1, x2, z2};
        };
        // p = {minX, minZ, maxX, maxZ}
        return Block.box(Math.min(p[0], p[2]), y1, Math.min(p[1], p[3]), Math.max(p[0], p[2]), y2, Math.max(p[1], p[3]));
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(16, v));
    }
}
