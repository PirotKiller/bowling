package me.pirot.bowling.client;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.client.render.BallHolderRenderer;
import me.pirot.bowling.client.render.BallStationRenderer;
import me.pirot.bowling.client.render.BowlingBallRenderer;
import me.pirot.bowling.client.render.OilMachineRenderer;
import me.pirot.bowling.client.render.PinsetterRenderer;
import me.pirot.bowling.client.render.ScoringMonitorRenderer;
import me.pirot.bowling.client.screen.BallStationScreen;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.item.OilPatternCardItem;
import me.pirot.bowling.registry.ModBlockEntities;
import me.pirot.bowling.registry.ModEntities;
import me.pirot.bowling.registry.ModItems;
import me.pirot.bowling.registry.ModMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = BowlingMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    public static final ResourceLocation SWEEP_MODEL = BowlingMod.id("block/pinsetter/sweep");
    public static final ResourceLocation TABLE_MODEL = BowlingMod.id("block/pinsetter/table");

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // item properties are clamped to 0..1, so indices are encoded as (i + 0.5) / 100
            ItemProperties.register(ModItems.BOWLING_BALL.get(), BowlingMod.id("skin"),
                    (stack, level, entity, seed) -> (BallSkins.skin(stack) + 0.5f) / 100f);
            ItemProperties.register(ModItems.OIL_PATTERN_CARD.get(), BowlingMod.id("pattern"),
                    (stack, level, entity, seed) -> (OilPatternCardItem.pattern(stack) + 0.5f) / 100f);
            MenuScreens.register(ModMenus.BALL_STATION.get(), BallStationScreen::new);
        });
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.BOWLING_BALL.get(), BowlingBallRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PINSETTER.get(), PinsetterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.OIL_MACHINE.get(), OilMachineRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BALL_RETURN.get(), BallHolderRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BALL_RACK.get(), BallHolderRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BALL_STATION.get(), BallStationRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SCORING_MONITOR.get(), ScoringMonitorRenderer::new);
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(SWEEP_MODEL);
        event.register(TABLE_MODEL);
    }

    @SubscribeEvent
    public static void registerOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("scoresheet", ScoreHud::render);
    }
}
