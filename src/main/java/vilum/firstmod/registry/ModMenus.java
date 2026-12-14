package vilum.firstmod.registry;

import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.MenuType;
import vilum.firstmod.Mymod;
import vilum.firstmod.menu.FormicariumMenu;

public class ModMenus {
	public static final MenuType<FormicariumMenu> FORMICARIUM = Registry.register(
			BuiltInRegistries.MENU,
			Mymod.id("formicarium"),
			new ExtendedScreenHandlerType<>(FormicariumMenu::new, BlockPos.STREAM_CODEC)
	);

	public static void register() {
		// Triggers static class initialization
	}
}
