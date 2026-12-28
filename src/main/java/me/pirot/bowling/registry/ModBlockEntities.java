package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.entity.BallRackBlockEntity;
import me.pirot.bowling.block.entity.BallReturnBlockEntity;
import me.pirot.bowling.block.entity.BallStationBlockEntity;
import me.pirot.bowling.block.entity.OilMachineBlockEntity;
import me.pirot.bowling.block.entity.PinsetterBlockEntity;
import me.pirot.bowling.block.entity.ScoringMonitorBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BowlingMod.MODID);

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<PinsetterBlockEntity>> PINSETTER = BLOCK_ENTITIES.register("pinsetter",
            () -> BlockEntityType.Builder.of(PinsetterBlockEntity::new, ModBlocks.PINSETTER.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<OilMachineBlockEntity>> OIL_MACHINE = BLOCK_ENTITIES.register("oil_machine",
            () -> BlockEntityType.Builder.of(OilMachineBlockEntity::new, ModBlocks.OIL_MACHINE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<BallReturnBlockEntity>> BALL_RETURN = BLOCK_ENTITIES.register("ball_return",
            () -> BlockEntityType.Builder.of(BallReturnBlockEntity::new, ModBlocks.BALL_RETURN.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<BallRackBlockEntity>> BALL_RACK = BLOCK_ENTITIES.register("ball_rack",
            () -> BlockEntityType.Builder.of(BallRackBlockEntity::new, ModBlocks.BALL_RACK.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<BallStationBlockEntity>> BALL_STATION = BLOCK_ENTITIES.register("ball_station",
            () -> BlockEntityType.Builder.of(BallStationBlockEntity::new, ModBlocks.BALL_STATION.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<ScoringMonitorBlockEntity>> SCORING_MONITOR = BLOCK_ENTITIES.register("scoring_monitor",
            () -> BlockEntityType.Builder.of(ScoringMonitorBlockEntity::new, ModBlocks.SCORING_MONITOR.get()).build(null));

    private ModBlockEntities() {
    }
}
