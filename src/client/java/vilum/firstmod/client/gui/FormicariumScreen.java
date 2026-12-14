package vilum.firstmod.client.gui;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import vilum.firstmod.colony.AntSpecies;
import vilum.firstmod.colony.SquadMode;
import vilum.firstmod.menu.FormicariumMenu;
import vilum.firstmod.network.FormicariumActionPayload;

public class FormicariumScreen extends AbstractContainerScreen<FormicariumMenu> {

	public FormicariumScreen(FormicariumMenu menu, Inventory playerInventory, Component title) {
		super(menu, playerInventory, title);
		this.imageWidth = 176;
		this.imageHeight = 208;
		this.inventoryLabelY = 114;
	}

	@Override
	protected void init() {
		super.init();
		int x = this.leftPos;
		int y = this.topPos;

		// Dispatch Gather Squad button
		this.addRenderableWidget(Button.builder(Component.translatable("gui.mymod.btn_gather"), btn ->
						ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_DISPATCH_GATHER)))
				.bounds(x + 8, y + 92, 52, 18)
				.build());

		// Dispatch Combat Squad button
		this.addRenderableWidget(Button.builder(Component.translatable("gui.mymod.btn_combat"), btn ->
						ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_DISPATCH_COMBAT)))
				.bounds(x + 62, y + 92, 52, 18)
				.build());

		// Recall Squad button
		this.addRenderableWidget(Button.builder(Component.translatable("gui.mymod.btn_recall"), btn ->
						ClientPlayNetworking.send(new FormicariumActionPayload(this.menu.getBlockPos(), FormicariumActionPayload.ACTION_RECALL)))
				.bounds(x + 116, y + 92, 52, 18)
				.build());
	}

	@Override
	protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		int x = this.leftPos;
		int y = this.topPos;

		// Main clean framed panel
		graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFFC6C6C6);
		graphics.renderOutline(x, y, this.imageWidth, this.imageHeight, 0xFF373737);
		graphics.fill(x + 2, y + 2, x + this.imageWidth - 2, y + 18, 0xFF4A3728);

		// Left colony info & meters panel
		graphics.fill(x + 8, y + 20, x + 106, y + 88, 0xFF2B221B);
		graphics.renderOutline(x + 8, y + 20, 98, 68, 0xFF5A4636);

		// Draw slot boxes (Food, Filter, 3x3 Storage, Player Inv)
		drawSlotBox(graphics, x + 11, y + 65);
		drawSlotBox(graphics, x + 45, y + 65);
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 3; col++) {
				drawSlotBox(graphics, x + 113 + col * 18, y + 21 + row * 18);
			}
		}
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				drawSlotBox(graphics, x + 7 + col * 18, y + 125 + row * 18);
			}
		}
		for (int col = 0; col < 9; col++) {
			drawSlotBox(graphics, x + 7 + col * 18, y + 183);
		}

		// Food bar & Antibiotic charge bar inside info panel
		if (this.menu.hasColony()) {
			int foodWidth = Math.min(88, (this.menu.getFoodStored() * 88) / 1000);
			graphics.fill(x + 12, y + 42, x + 100, y + 48, 0xFF1A1410);
			graphics.fill(x + 12, y + 42, x + 12 + foodWidth, y + 48, 0xFF66BB6A);

			int antiWidth = Math.min(88, (this.menu.getAntibioticCharge() * 88) / 100);
			graphics.fill(x + 12, y + 52, x + 100, y + 58, 0xFF1A1410);
			int antiColor = this.menu.getAntibioticCharge() >= 25 ? 0xFF29B6F6 : 0xFF4F6D7A;
			graphics.fill(x + 12, y + 52, x + 12 + antiWidth, y + 58, antiColor);
		}
	}

	private void drawSlotBox(GuiGraphics graphics, int x, int y) {
		graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
		graphics.fill(x, y, x + 17, y + 1, 0xFF373737);
		graphics.fill(x, y, x + 1, y + 17, 0xFF373737);
		graphics.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
		graphics.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
	}

	@Override
	protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(this.font, this.title, 8, 6, 0xFFF5E6CA, false);
		graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF404040, false);

		if (!this.menu.hasColony()) {
			graphics.drawString(this.font, Component.translatable("gui.mymod.empty_line1"), 12, 24, 0xFFFFCC80, false);
			graphics.drawString(this.font, Component.translatable("gui.mymod.empty_line2"), 12, 34, 0xFFCCCCCC, false);
		} else {
			AntSpecies sp = this.menu.getSpecies();
			graphics.drawString(this.font, Component.translatable(sp.translationKey()), 12, 23, 0xFFFFE082, false);
			String pop = "Q:" + this.menu.getQueenCount() + " W:" + this.menu.getWorkerCount() + " S:" + this.menu.getSoldierCount();
			graphics.drawString(this.font, pop, 12, 32, 0xFFE0E0E0, false);

			// Compact slot captions
			graphics.drawString(this.font, Component.translatable("gui.mymod.slot_food"), 31, 69, 0xFF81C784, false);
			graphics.drawString(this.font, Component.translatable("gui.mymod.slot_filter"), 66, 69, 0xFF90CAF9, false);

			SquadMode mode = this.menu.getSquadMode();
			String antiPct = this.menu.getAntibioticCharge() + "%";
			graphics.drawString(this.font, Component.translatable("gui.mymod.anti_short", antiPct), 114, 79, 0xFF0277BD, false);
			graphics.drawString(this.font, Component.translatable(mode.translationKey()), 114, 10, 0xFFFFF59D, false);
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		this.renderTooltip(graphics, mouseX, mouseY);
	}
}
