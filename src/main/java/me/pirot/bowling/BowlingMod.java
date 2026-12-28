package me.pirot.bowling;

import com.mojang.logging.LogUtils;
import me.pirot.bowling.network.ModNetwork;
import me.pirot.bowling.registry.ModBlockEntities;
import me.pirot.bowling.registry.ModBlocks;
import me.pirot.bowling.registry.ModCreativeTabs;
import me.pirot.bowling.registry.ModEntities;
import me.pirot.bowling.registry.ModItems;
import me.pirot.bowling.registry.ModMenus;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(BowlingMod.MODID)
public class BowlingMod {
    public static final String MODID = "bowling";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BowlingMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModBlocks.BLOCKS.register(bus);
        ModItems.ITEMS.register(bus);
        ModBlockEntities.BLOCK_ENTITIES.register(bus);
        ModEntities.ENTITIES.register(bus);
        ModMenus.MENUS.register(bus);
        ModCreativeTabs.TABS.register(bus);
        bus.addListener(this::commonSetup);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }
}
