package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Talent Retraining, an item that gives a hero its talents back. */
class TalentRetrainingTest extends HeroSystemsWorld {
	private int bare;

	@BeforeEach
	void begin() throws IOException {
		start(new Story() {
			@Override
			String abilities() {
				return super.abilities().replace("[AHwe]\ncode=AHad", "[AHwe]\ncode=AHtb")
						+ "\n[ATar]\ncode=ATar\nlevels=1\n[Aret]\ncode=Aret\nlevels=1\n";
			}

			@Override
			String items() {
				final String tome = "\nHP=75\ndroppable=1\nperishable=1\nuses=2\nusable=1\nclass=Charged\nabilList=";
				return super.items() + "[xt03]" + tome + "ATar\n[xt04]" + tome + "Aret\n";
			}
		});
		this.bare = agility();
	}

	private void use(final CUnit unit, final int order) {
		command(player -> player.issueImmediateOrder(unit.getHandleId(), unit.getInventoryData().getHandleId(), order,
				false));
	}

	private void chooseTwoTalents() {
		both(played -> {
			final CUnit unit = played.unit(HERO, 0, 0);
			final CAbilityTalents talents = CAbilityTalents.of(unit);
			talents.addPoints(unit, 3);
			talents.choose(played.game, unit, 0, 1);
			talents.choose(played.game, unit, 1, 0);
		});
		steps(1);
		assertEquals(this.bare + 110, agility());
	}

	private void learnASkill() {
		both(played -> {
			final CUnit unit = played.unit(HERO, 0, 0);
			unit.getHeroData().selectHeroSkill(played.game, unit, War3ID.fromString("AHwe"));
		});
	}

	private boolean hasSkill() {
		return this.hero.getAbilityByRawcode(War3ID.fromString("AHwe")) != null;
	}

	private void assertTalents(final int points, final int first, final int second) {
		final CAbilityTalents talents = CAbilityTalents.of(this.hero);
		assertEquals(points, talents.getPoints());
		assertEquals(first, talents.getChoice(0));
		assertEquals(second, talents.getChoice(1));
	}

	@Test
	void theHeroGetsAllItsTalentPointsBackAndKeepsItsSkills() throws IOException {
		learnASkill();
		chooseTwoTalents();
		final CItem tome = carried("xt03");
		both(played -> ((CItem) played.game.getWidget(tome.getHandleId())).setCharges(2));
		saveAndLoad();
		assertTalents(1, 1, 0);
		use(this.hero, OrderIds.itemuse00);
		assertTalents(3, -1, -1);
		assertEquals(this.bare, agility());
		assertNotNull(this.hero.getInventoryData().getItemInSlot(0));
		assertEquals(1, this.hero.getInventoryData().getItemInSlot(0).getCharges());
		assertTrue(hasSkill());
	}

	@Test
	void theTomeOfRetrainingLeavesTheTalents() {
		learnASkill();
		chooseTwoTalents();
		carried("xt03");
		carried("xt04");
		use(this.hero, OrderIds.itemuse01);
		assertTalents(1, 1, 0);
		assertFalse(hasSkill());
	}

	@Test
	void aUnitWithoutTalentsKeepsTheCharge() {
		both(played -> played.place("Xh01", 0, X, Y + 300));
		final CUnit unit = this.game.unit("Xh01", 0, 0);
		final CItem tome = item("xt03");
		both(played -> played.call("UnitAddItem", played.unit("Xh01", 0, 0), played.game.getWidget(tome.getHandleId())));
		final int charges = tome.getCharges();
		use(unit, OrderIds.itemuse00);
		assertEquals(tome, unit.getInventoryData().getItemInSlot(0));
		assertEquals(charges, tome.getCharges());
	}
}
