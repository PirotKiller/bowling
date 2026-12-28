package me.pirot.bowling.block.entity;

import me.pirot.bowling.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Overhead monitor; its renderer shows the scores of the two nearest lanes. */
public class ScoringMonitorBlockEntity extends BlockEntity {
    public ScoringMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SCORING_MONITOR.get(), pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(1.5);
    }
}
