package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.item.BowlingBallItem;
import me.pirot.bowling.item.OilPatternCardItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BowlingMod.MODID);

    public static final RegistryObject<Item> BOWLING_BALL = ITEMS.register("bowling_ball",
            () -> new BowlingBallItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> BOWLING_PIN = ITEMS.register("bowling_pin",
            () -> new Item(new Item.Properties().stacksTo(10)));
    public static final RegistryObject<Item> OIL_PATTERN_CARD = ITEMS.register("oil_pattern_card",
            () -> new OilPatternCardItem(new Item.Properties().stacksTo(1)));

    public static final List<RegistryObject<Item>> BLOCK_ITEMS = new ArrayList<>();

    static {
        for (RegistryObject<Block> block : ModBlocks.BLOCKS.getEntries()) {
            BLOCK_ITEMS.add(ITEMS.register(block.getId().getPath(),
                    () -> new BlockItem(block.get(), new Item.Properties())));
        }
    }

    private ModItems() {
    }
}
