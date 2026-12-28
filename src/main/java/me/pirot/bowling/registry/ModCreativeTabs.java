package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.item.BallSkins;
import me.pirot.bowling.item.OilPatternCardItem;
import me.pirot.bowling.lane.OilPattern;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, BowlingMod.MODID);

    public static final RegistryObject<CreativeModeTab> BOWLING = TABS.register("bowling", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.bowling"))
            .icon(() -> BallSkins.create(8))
            .displayItems((params, out) -> {
                for (int i = 0; i < BallSkins.SKINS.size(); i++) {
                    out.accept(BallSkins.create(i));
                }
                out.accept(new ItemStack(ModItems.BOWLING_PIN.get()));
                for (int i = 0; i < OilPattern.ALL.size(); i++) {
                    out.accept(OilPatternCardItem.create(i));
                }
                for (RegistryObject<Item> item : ModItems.BLOCK_ITEMS) {
                    out.accept(item.get());
                }
            })
            .build());

    private ModCreativeTabs() {
    }
}
