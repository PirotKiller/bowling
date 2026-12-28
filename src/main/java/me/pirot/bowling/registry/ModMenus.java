package me.pirot.bowling.registry;

import me.pirot.bowling.BowlingMod;
import me.pirot.bowling.menu.BallStationMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, BowlingMod.MODID);

    public static final RegistryObject<MenuType<BallStationMenu>> BALL_STATION = MENUS.register("ball_station",
            () -> IForgeMenuType.create(BallStationMenu::new));

    private ModMenus() {
    }
}
