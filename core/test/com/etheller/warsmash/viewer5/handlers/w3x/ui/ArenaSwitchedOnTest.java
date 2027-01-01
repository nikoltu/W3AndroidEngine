package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The mark of a skill that is switched on, on its round Hero Arena button and its square one. */
class ArenaSwitchedOnTest {
	@TempDir
	Path saves;

	private int version;

	private static CommandButtonModel button(final CommandCardModel card, final int slot, final int order) {
		final CommandButtonModel button = card.nextButton();
		button.slot = slot;
		button.id = order;
		button.kind = CommandButtonModel.KIND_ABILITY;
		button.abilityHandleId = 100 + slot;
		button.enabled = true;
		button.iconTexture = TestObjects.allocate(Texture.class);
		TestObjects.set(button.iconTexture, "data", InterfaceStage.nothing(TextureData.class));
		button.charges = -1;
		button.tooltip.title = "Shield";
		button.tooltip.body = "Protects.";
		return button;
	}

	/** The first two round buttons: a switch in this state and a skill whose autocast is on. */
	private HeroArenaHud.Slot[] shown(final GameFingers fingers, final boolean on) {
		final MeleeUI ui = fingers.ui;
		for (final CommandCardIcon[] row : ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				icon.clear();
			}
		}
		final CommandCardModel card = new CommandCardModel();
		button(card, 8, on ? OrderIds.manashieldoff : OrderIds.manashieldon).switchedOn = on;
		final CommandButtonModel web = button(card, 9, OrderIds.web);
		web.autoCastOrderId = OrderIds.weboff;
		web.autocastOn = true;
		ui.commands.showCommandCard(card, new UnitDetailsModel());
		final HeroArenaHud console = (HeroArenaHud) TestObjects.get(ui, "arenaHud");
		final ArenaHudModel hero = new ArenaHudModel();
		hero.unit = 1;
		hero.hero = true;
		hero.owned = true;
		TestObjects.set(console, "cardVersion", ++this.version);
		TestObjects.call(console, "build", new Class<?>[] { ArenaHudModel.class, long.class }, hero, 0L);
		return (HeroArenaHud.Slot[]) TestObjects.get(console, "slots");
	}

	@Test
	void onlyASwitchThatIsOnHasTheMark() throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		try (GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.HERO_ARENA)) {
			for (final CommandCardIcon[] row : fingers.ui.commandCard) {
				for (final CommandCardIcon icon : row) {
					TestObjects.set(icon, "autocastFrame", null);
				}
			}
			for (final boolean on : new boolean[] { false, true, false }) {
				final HeroArenaHud.Slot[] slots = shown(fingers, on);
				final CommandCardIcon square = fingers.ui.commandCard[2][0];
				assertEquals(108, slots[0].abilityHandleId);
				assertEquals(on, slots[0].toggledOn);
				assertEquals(on, square.isToggledOn());
				assertEquals(on ? OrderIds.manashieldoff : OrderIds.manashieldon, slots[0].orderId);
				assertFalse(square.isActive(), "the usual card is as it was");
				assertFalse(slots[0].autoCast);
				assertEquals(109, slots[1].abilityHandleId);
				assertFalse(slots[1].toggledOn, "an autocast has its gold ring only");
				assertFalse(fingers.ui.commandCard[2][1].isToggledOn());
			}
			final HeroArenaHud.Slot slot = shown(fingers, true)[0];
			final HeroArenaHud.Slot copy = new HeroArenaHud.Slot();
			copy.copyFrom(slot);
			assertTrue(copy.toggledOn);
			copy.clear();
			assertFalse(copy.toggledOn);
			fingers.ui.commandCard[2][0].clear();
			assertFalse(fingers.ui.commandCard[2][0].isToggledOn());
		}
	}

	/** The card shows only Cancel while another skill is aimed. */
	@Test
	void aSkillThatIsSwitchedWhileAnotherIsAimedShowsIt() throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		try (GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.HERO_ARENA)) {
			final HeroArenaHud.Slot[] slots = shown(fingers, true);
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(fingers.ui, "arenaHud");
			fingers.aimCommand();
			final ArenaHudModel hero = new ArenaHudModel();
			hero.unit = 1;
			hero.hero = true;
			hero.owned = true;
			hero.abilityCount = 2;
			hero.abilityHandle[0] = 108;
			hero.abilityHandle[1] = 109;
			for (final int on : new int[] { 0, ArenaHudModel.ON_EVERY_ORDER, OrderIds.manashieldon,
					OrderIds.manashieldoff }) {
				hero.abilitySwitchedOn[0] = on;
				TestObjects.set(console, "cardVersion", ++this.version);
				TestObjects.call(console, "build", new Class<?>[] { ArenaHudModel.class, long.class }, hero, 0L);
				assertEquals(108, slots[0].abilityHandleId);
				assertEquals((on == ArenaHudModel.ON_EVERY_ORDER) || (on == OrderIds.manashieldoff), slots[0].toggledOn);
				assertFalse(slots[1].toggledOn);
			}
		}
	}

	@Test
	void theMarkPulsesSlowly() {
		assertEquals(1f, HeroArenaHud.switchedOnPulse(375), 1e-4f);
		assertEquals(0.6f, HeroArenaHud.switchedOnPulse(1125), 1e-4f);
		assertEquals(HeroArenaHud.switchedOnPulse(200), HeroArenaHud.switchedOnPulse(200 + 1_500_000_000_000L), 1e-6f);
	}
}
