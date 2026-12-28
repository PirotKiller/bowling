package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.entity.BowlingBallEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, BowlingMod.MODID);

    public static final RegistryObject<EntityType<BowlingBallEntity>> BOWLING_BALL = ENTITIES.register("bowling_ball",
            () -> EntityType.Builder.<BowlingBallEntity>of(BowlingBallEntity::new, MobCategory.MISC)
                    .sized(0.22f, 0.22f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("bowling_ball"));

    private ModEntities() {
    }
}
