package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.block.BallRackBlock;
import me.pirot.bowling.block.BallReturnBlock;
import me.pirot.bowling.block.BallStationBlock;
import me.pirot.bowling.block.GutterBlock;
import me.pirot.bowling.block.GutterEdgeBlock;
import me.pirot.bowling.block.LaneDecalBlock;
import me.pirot.bowling.block.LaneSurfaceBlock;
import me.pirot.bowling.block.MaskingUnitBlock;
import me.pirot.bowling.block.OilMachineBlock;
import me.pirot.bowling.block.PinsetterBlock;
import me.pirot.bowling.block.ScoringMonitorBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BowlingMod.MODID);

    private static BlockBehaviour.Properties wood(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0f, 3.0f)
                .sound(SoundType.WOOD).instrument(NoteBlockInstrument.BASS);
    }

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 6.0f)
                .sound(SoundType.METAL).noOcclusion();
    }

    // lane surfaces (any wood works as a lane too - these are just nicer looking)
    public static final RegistryObject<Block> MAPLE_LANE = BLOCKS.register("maple_lane", () -> new LaneSurfaceBlock(wood(MapColor.SAND)));
    public static final RegistryObject<Block> PINE_LANE = BLOCKS.register("pine_lane", () -> new LaneSurfaceBlock(wood(MapColor.WOOD)));
    public static final RegistryObject<Block> SYNTHETIC_LANE = BLOCKS.register("synthetic_lane", () -> new LaneSurfaceBlock(wood(MapColor.SAND)));
    public static final RegistryObject<Block> APPROACH = BLOCKS.register("approach", () -> new LaneSurfaceBlock(wood(MapColor.WOOD)));
    public static final RegistryObject<Block> PIN_DECK = BLOCKS.register("pin_deck", () -> new LaneSurfaceBlock(wood(MapColor.QUARTZ)));

    public static final RegistryObject<Block> GUTTER = BLOCKS.register("gutter",
            () -> new GutterBlock(wood(MapColor.COLOR_BLACK).noOcclusion()));
    public static final RegistryObject<Block> GUTTER_EDGE = BLOCKS.register("gutter_edge",
            () -> new GutterEdgeBlock(wood(MapColor.COLOR_BLACK).noOcclusion()));

    public static final Map<String, RegistryObject<Block>> DECALS = new LinkedHashMap<>();

    static {
        for (String name : new String[]{"foul_line", "approach_dots", "lane_dots", "lane_arrows",
                "range_finders", "pin_spots", "lane_boards"}) {
            DECALS.put(name, BLOCKS.register(name, () -> new LaneDecalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).strength(0.1f).sound(SoundType.WOOL).noCollission().noOcclusion())));
        }
    }

    public static final RegistryObject<Block> PINSETTER = BLOCKS.register("pinsetter",
            () -> new PinsetterBlock(machine().noCollission().lightLevel(s -> 12)));
    public static final RegistryObject<Block> MASKING_UNIT = BLOCKS.register("masking_unit",
            () -> new MaskingUnitBlock(machine().noCollission()));
    public static final RegistryObject<Block> OIL_MACHINE = BLOCKS.register("oil_machine",
            () -> new OilMachineBlock(machine()));
    public static final RegistryObject<Block> BALL_RETURN = BLOCKS.register("ball_return",
            () -> new BallReturnBlock(machine()));
    public static final RegistryObject<Block> SCORING_MONITOR = BLOCKS.register("scoring_monitor",
            () -> new ScoringMonitorBlock(machine().noCollission().lightLevel(s -> 7)));
    public static final RegistryObject<Block> BALL_RACK = BLOCKS.register("ball_rack",
            () -> new BallRackBlock(machine()));
    public static final RegistryObject<Block> BALL_STATION = BLOCKS.register("ball_station",
            () -> new BallStationBlock(machine()));

    private ModBlocks() {
    }
}
