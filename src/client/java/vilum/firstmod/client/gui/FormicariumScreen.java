package vilum.firstmod.client.gui;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import vilum.firstmod.Mymod;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.menu.FormicariumMenu;
import vilum.firstmod.network.FormicariumActionPayload;

import java.util.List;
import java.util.function.BooleanSupplier;

public class FormicariumScreen extends AbstractContainerScreen<FormicariumMenu> {
	private static final ResourceLocation GUI_TEXTURE =
			ResourceLocation.fromNamespaceAndPath(Mymod.MOD_ID, "textures/gui/formicarium.png");

	public FormicariumScreen(FormicariumMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title);
		this.imageWidth = 176;
		this.imageHeight = 214;
		this.inventoryLabelY = 121;
	}

	@Override
	protected void init() {
		super.init();
		int x = this.leftPos;
		int y = this.topPos;

		// Toggle Gather Squad (Workers only — click again to recall workers)
		this.addRenderableWidget(new FormicariumButton(
				x + 7, y + 100, 71, 18,
				Component.translatable("gui.insects.btn_gather"),
				btn -> ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_DISPATCH_GATHER)),
				ButtonTheme.GATHER,
				() -> this.menu.hasColony() && this.menu.isGatherActive(),
				Component.translatable("gui.insects.tip_gather")));

		// Toggle Combat Squad (Soldiers only — click again to recall soldiers)
		this.addRenderableWidget(new FormicariumButton(
				x + 80, y + 100, 71, 18,
				Component.translatable("gui.insects.btn_combat"),
				btn -> ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_DISPATCH_COMBAT)),
				ButtonTheme.COMBAT,
				() -> this.menu.hasColony() && this.menu.isCombatActive(),
				Component.translatable("gui.insects.tip_combat")));

		// Clear Work Zone button
		this.addRenderableWidget(new FormicariumButton(
				x + 153, y + 100, 16, 18,
				Component.literal("✕"),
				btn -> ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_CLEAR_ZONE)),
				ButtonTheme.DANGER,
				() -> false,
				Component.translatable("gui.insects.tip_clear_zone")));
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		int x = this.leftPos;
		int y = this.topPos;

		// Main themed vanilla 1.21.1 Formicarium background
		graphics.blit(GUI_TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, 256, 256);

		// Embossed slot hint silhouettes when empty
		if (this.menu.isFoodSlotEmpty()) {
			graphics.blit(GUI_TEXTURE, x + 122, y + 36, 176, 36, 16, 16, 256, 256);
		}
		if (this.menu.isFilterSlotEmpty()) {
			graphics.blit(GUI_TEXTURE, x + 145, y + 36, 194, 36, 16, 16, 256, 256);
		}

		// Progress bar icons (always shown inside observation chamber)
		graphics.blit(GUI_TEXTURE, x + 11, y + 47, 176, 24, 9, 9, 256, 256); // Food leaf icon
		graphics.blit(GUI_TEXTURE, x + 11, y + 58, 186, 24, 9, 9, 256, 256); // Antibiotic bottle icon

		// Progress bar fills
		if (this.menu.hasColony()) {
			int foodW = Math.min(86, (this.menu.getFoodStored() * 86) / 1000);
			if (foodW > 0) {
				graphics.blit(GUI_TEXTURE, x + 23, y + 49, 176, 0, foodW, 6, 256, 256);
			}

			int anti = this.menu.getAntibioticCharge();
			int antiW = Math.min(86, (anti * 86) / 100);
			if (antiW > 0) {
				int barV = anti >= 25 ? 8 : 16;
				graphics.blit(GUI_TEXTURE, x + 23, y + 60, 176, barV, antiW, 6, 256, 256);
			}
		}

		// Status strip icons (Chest & Work Zone)
		int chestU = this.menu.hasStorageChest() ? 196 : 206;
		graphics.blit(GUI_TEXTURE, x + 10, y + 85, chestU, 24, 9, 9, 256, 256);

		int zoneU = this.menu.hasWorkZone() ? 216 : 226;
		graphics.blit(GUI_TEXTURE, x + 92, y + 85, zoneU, 24, 9, 9, 256, 256);
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		// Header title
		graphics.drawString(this.font, this.title, 10, 8, 0xFFF4ECE0, false);
		// Player inventory label
		graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);

		// Right side bay compact centered labels above Food (center x=130) & Filter (center x=153) slots
		drawScaledCentered(graphics, Component.translatable("gui.insects.slot_food"), 130, 27, 0.75f, 0xFF3A3028);
		drawScaledCentered(graphics, Component.translatable("gui.insects.slot_filter"), 153, 27, 0.75f, 0xFF3A3028);

		if (!this.menu.hasColony()) {
			graphics.drawString(this.font, Component.translatable("gui.insects.empty_line1"), 12, 26, 0xFFFFCC80, false);
			graphics.drawString(this.font, Component.translatable("gui.insects.empty_line2"), 12, 36, 0xFFD0C4B8, false);
		} else {
			AntSpecies sp = this.menu.getSpecies();
			// Species name
			graphics.drawString(this.font, Component.translatable(sp.translationKey()), 12, 26, 0xFFFFE082, false);
			// Population: Q / W / S
			String pop = "Q:" + this.menu.getQueenCount() + "  W:" + this.menu.getWorkerCount() + "  S:" + this.menu.getSoldierCount();
			graphics.drawString(this.font, pop, 12, 37, 0xFFEAE2D8, false);
			// Brood summary below bars
			Component brood = Component.translatable("gui.insects.brood_short",
					this.menu.getEggs(), this.menu.getLarvae(), this.menu.getPupae());
			graphics.drawString(this.font, brood, 12, 68, 0xFFCDBBA6, false);

			// Antibiotic % inside right gypsum bay below the 2 slots
			int anti = this.menu.getAntibioticCharge();
			int antiCol = anti >= 25 ? 0xFF15658A : 0xFF5C544B;
			Component antiTxt = Component.translatable("gui.insects.anti_short", anti + "%");
			int aw = this.font.width(antiTxt);
			graphics.drawString(this.font, antiTxt, 142 - aw / 2, 63, antiCol, false);

			// Active squad badge in header right (supports simultaneous Gather + Combat!)
			boolean gatherOn = this.menu.isGatherActive();
			boolean combatOn = this.menu.isCombatActive();
			Component modeTxt;
			int modeCol;
			if (gatherOn && combatOn) {
				modeTxt = Component.translatable("gui.insects.mode_both");
				modeCol = 0xFFFFE082;
			} else if (gatherOn) {
				modeTxt = Component.translatable(SquadMode.GATHER.translationKey());
				modeCol = 0xFFA5E887;
			} else if (combatOn) {
				modeTxt = Component.translatable(SquadMode.COMBAT.translationKey());
				modeCol = 0xFFFFAB91;
			} else {
				modeTxt = Component.translatable(SquadMode.IDLE.translationKey());
				modeCol = 0xFFC8D6E0;
			}
			int mw = this.font.width(modeTxt);
			graphics.drawString(this.font, modeTxt, 167 - mw, 8, modeCol, false);
		}

		// Status strip: Linked Chest (left) & Work Zone (right)
		if (this.menu.hasStorageChest()) {
			graphics.drawString(this.font,
					Component.translatable("gui.insects.chest_linked", this.menu.getStorageChestDist()),
					22, 86, 0xFFA5E887, false);
		} else {
			graphics.drawString(this.font,
					Component.translatable("gui.insects.chest_none"),
					22, 86, 0xFFFFCC80, false);
		}

		if (this.menu.hasWorkZone()) {
			graphics.drawString(this.font,
					Component.translatable("gui.insects.zone_active", this.menu.getWorkZoneSizeX(), this.menu.getWorkZoneSizeZ()),
					104, 86, 0xFFA5E887, false);
		} else {
			graphics.drawString(this.font,
					Component.translatable("gui.insects.zone_default"),
					104, 86, 0xFFAEB8C2, false);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		this.renderTooltip(graphics, mouseX, mouseY);

		int rx = mouseX - this.leftPos;
		int ry = mouseY - this.topPos;

		// Hover tooltips for bars & status strip
		if (rx >= 10 && rx <= 110 && ry >= 47 && ry <= 56) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_food", this.menu.getFoodStored(), 1000)),
					mouseX, mouseY);
		} else if ((rx >= 10 && rx <= 110 && ry >= 58 && ry <= 67)
				|| (rx >= 118 && rx <= 165 && ry >= 58 && ry <= 75)) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_anti", this.menu.getAntibioticCharge())),
					mouseX, mouseY);
		} else if (rx >= 8 && rx <= 87 && ry >= 82 && ry <= 97) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_chest")),
					mouseX, mouseY);
		} else if (rx >= 90 && rx <= 168 && ry >= 82 && ry <= 97) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_zone")),
					mouseX, mouseY);
		} else if (rx >= 121 && rx <= 139 && ry >= 35 && ry <= 53 && this.menu.isFoodSlotEmpty()) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_slot_food")),
					mouseX, mouseY);
		} else if (rx >= 144 && rx <= 162 && ry >= 35 && ry <= 53 && this.menu.isFilterSlotEmpty()) {
			graphics.renderComponentTooltip(this.font,
					List.of(Component.translatable("gui.insects.tip_slot_filter")),
					mouseX, mouseY);
		}
	}

	private void drawScaledCentered(GuiGraphics graphics, Component text, int centerX, int y, float scale, int color) {
		int w = this.font.width(text);
		graphics.pose().pushPose();
		graphics.pose().translate(centerX - (w * scale) / 2.0f, y, 0);
		graphics.pose().scale(scale, scale, 1.0f);
		graphics.drawString(this.font, text, 0, 0, color, false);
		graphics.pose().popPose();
	}

	private enum ButtonTheme {
		GATHER(0xFF4CA64C, 0xFF3A6E3E, 0xFF5FA360, 0xFF284D2B),
		COMBAT(0xFFD46A55, 0xFF7D3B32, 0xFFB85E50, 0xFF54251F),
		RECALL(0xFF68A8C9, 0xFF3E6178, 0xFF628FAD, 0xFF2A4252),
		DANGER(0xFFC96857, 0xFF7D3A34, 0xFFB55D55, 0xFF542420);

		final int accentColor;
		final int activeFill;
		final int activeLight;
		final int activeShadow;

		ButtonTheme(int accentColor, int activeFill, int activeLight, int activeShadow) {
			this.accentColor = accentColor;
			this.activeFill = activeFill;
			this.activeLight = activeLight;
			this.activeShadow = activeShadow;
		}
	}

	private class FormicariumButton extends Button {
		private final ButtonTheme theme;
		private final BooleanSupplier activeSupplier;

		FormicariumButton(int x, int y, int width, int height, Component message, OnPress onPress,
						  ButtonTheme theme, BooleanSupplier activeSupplier, Component tooltip) {
			super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
			this.theme = theme;
			this.activeSupplier = activeSupplier;
			this.setTooltip(Tooltip.create(tooltip));
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
			int bx = this.getX();
			int by = this.getY();
			int bw = this.width;
			int bh = this.height;
			boolean hovered = this.isHoveredOrFocused();
			boolean isModeActive = this.activeSupplier.getAsBoolean();

			int border;
			int fill;
			int light;
			int shadow;
			int textColor;

			if (isModeActive) {
				border = hovered ? 0xFFF2E6D0 : 0xFF2B333A;
				fill = this.theme.activeFill;
				light = this.theme.activeLight;
				shadow = this.theme.activeShadow;
				textColor = 0xFFFFF8EB;
			} else if (hovered) {
				border = 0xFFE6DAC6;
				if (this.theme == ButtonTheme.DANGER) {
					fill = 0xFF823F38;
					light = 0xFFB5665E;
					shadow = 0xFF572722;
				} else {
					fill = 0xFF556E80;
					light = 0xFF7D9CB2;
					shadow = 0xFF394B59;
				}
				textColor = 0xFFFFFFFF;
			} else {
				// Cohesive acrylic slate-blue button matching the Formicarium frame (no #000000!)
				border = 0xFF2D3842;
				fill = 0xFF425666;
				light = 0xFF607B90;
				shadow = 0xFF2E3D49;
				textColor = 0xFFEBE4D8;
			}

			// 1px notched-corner rounded border
			graphics.fill(bx + 1, by, bx + bw - 1, by + 1, border);
			graphics.fill(bx + 1, by + bh - 1, bx + bw - 1, by + bh, border);
			graphics.fill(bx, by + 1, bx + 1, by + bh - 1, border);
			graphics.fill(bx + bw - 1, by + 1, bx + bw, by + bh - 1, border);

			// Main interior fill
			graphics.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, fill);

			// Crisp vanilla-style 1px top/left highlight & bottom/right shadow bevel
			graphics.fill(bx + 1, by + 1, bx + bw - 2, by + 2, light);
			graphics.fill(bx + 1, by + 1, bx + 2, by + bh - 2, light);
			graphics.fill(bx + 2, by + bh - 2, bx + bw - 1, by + bh - 1, shadow);
			graphics.fill(bx + bw - 2, by + 2, bx + bw - 1, by + bh - 1, shadow);

			// Thematic 2px colored accent bar on bottom-inner edge for quick visual identity
			if (this.theme != ButtonTheme.DANGER && !isModeActive) {
				graphics.fill(bx + 3, by + bh - 3, bx + bw - 3, by + bh - 2, this.theme.accentColor);
			}

			// Centered label with subtle shadow
			int tw = FormicariumScreen.this.font.width(this.getMessage());
			int tx = bx + (bw - tw) / 2;
			int ty = by + (bh - 8) / 2;
			graphics.drawString(FormicariumScreen.this.font, this.getMessage(), tx, ty, textColor, true);
		}
	}
}
