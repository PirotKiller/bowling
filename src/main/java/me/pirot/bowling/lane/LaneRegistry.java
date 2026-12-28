package me.pirot.bowling.lane;

import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Every loaded pinsetter, per level, so balls / machines / HUDs can find the lane they're on. */
public final class LaneRegistry {
    private static final Map<Level, Set<BlockPos>> LANES = new WeakHashMap<>();

    private LaneRegistry() {
    }

    public static synchronized void add(Level level, BlockPos pos) {
        LANES.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
    }

    public static synchronized void remove(Level level, BlockPos pos) {
        Set<BlockPos> set = LANES.get(level);
        if (set != null) {
            set.remove(pos);
        }
    }

    public static synchronized List<BlockPos> all(Level level) {
        Set<BlockPos> set = LANES.get(level);
        return set == null ? List.of() : new ArrayList<>(set);
    }

    public static PinsetterBlockEntity find(Level level, double x, double y, double z) {
        PinsetterBlockEntity best = null;
        double bestLat = Double.MAX_VALUE;
        for (BlockPos pos : all(level)) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof PinsetterBlockEntity ps) {
                LaneGeometry g = ps.geometry();
                if (g.contains(x, z, y)) {
                    double lat = Math.abs(g.lat(x, z));
                    if (lat < bestLat) {
                        bestLat = lat;
                        best = ps;
                    }
                }
            } else if (be == null && level.isLoaded(pos)) {
                remove(level, pos);
            }
        }
        return best;
    }

    public static List<PinsetterBlockEntity> near(Level level, double x, double y, double z, double radius) {
        List<PinsetterBlockEntity> out = new ArrayList<>();
        for (BlockPos pos : all(level)) {
            if (level.getBlockEntity(pos) instanceof PinsetterBlockEntity ps) {
                LaneGeometry g = ps.geometry();
                double dx = g.foulX - x, dz = g.foulZ - z;
                if (dx * dx + dz * dz < radius * radius && Math.abs(g.laneY - y) < 8) {
                    out.add(ps);
                }
            }
        }
        return out;
    }
}
