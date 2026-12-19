package vilum.firstmod.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Split-source-safe Shift tooltip helper.
 * Client initializer wires {@link #setShiftCheck(BooleanSupplier)} to {@code Screen::hasShiftDown}.
 */
public final class TooltipHelper {
	private static BooleanSupplier shiftCheck = () -> false;

	private TooltipHelper() {
	}

	public static void setShiftCheck(BooleanSupplier check) {
		shiftCheck = check;
	}

	public static boolean isShiftDown() {
		return shiftCheck.getAsBoolean();
	}

	public static void addShiftDescription(List<Component> tooltip, String translationKey) {
		if (isShiftDown()) {
			tooltip.add(Component.translatable(translationKey).withStyle(ChatFormatting.GRAY));
		} else {
			tooltip.add(Component.translatable("tooltip.insects.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
		}
	}
}
