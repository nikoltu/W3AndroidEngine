package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;

/**
 * Upgrades, scripts, handicaps and other types that leave a unit next to nothing of its maximum life or mana, or nothing
 * at all: both stay between 0 and the maximum, and only who has no maximum left dies.
 */
class LifeAndManaLimitsTest {
	/** Life, less life, mana, less mana; two levels each. */
	private static final String[] EFFECTS = { "rhpx 150 100", "rhpx -150 0", "rmnx 100 100", "rmnx -50 -50" };

	private final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
		@Override
		String units() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < EFFECTS.length; i++) {
				text.append(type("u00" + i, "upgrades=Rx0" + i));
			}
			return text + type("u010", "manaN=0", "mana0=0", "upgrades=Rx02") + type("u011", "manaN=30", "mana0=30", "upgrades=Rx03")
					+ type("u012", "manaN=0", "mana0=100") + type("u013", "HP=120", "upgrades=Rx00,Rx01") + type("u014", "HP=20")
					+ type("u015", "HP=100", "manaN=30", "mana0=30", "upgrades=Rx01,Rx03");
		}

		@Override
		String upgrades() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < EFFECTS.length; i++) {
				final String[] parts = EFFECTS[i].split(" ");
				text.append("[Rx0" + i + "]\nclass=melee\nmaxlevel=2\nrace=human\neffect1=" + parts[0] + "\nbase1=" + parts[1] + "\nmod1="
						+ parts[2] + "\n");
			}
			return text.toString();
		}

		@Override
		String abilities() {
			return "[BIil]\ncode=BIil\n";
		}

		@Override
		String script() {
			return String.join("\n", "native BlzSetUnitMaxHP takes unit u, integer n returns nothing",
					"native BlzSetUnitMaxMana takes unit u, integer n returns nothing",
					"native SetPlayerHandicap takes player p, real v returns nothing", "function main takes nothing returns nothing",
					"call HearAllUnits()", "endfunction", "");
		}
	});

	LifeAndManaLimitsTest() throws IOException {
	}

	private static String type(final String id, final String... more) {
		return "[" + id + "]\n" + OldSaveWorld.FIGHTER.replace("HP=600", "HP=500").replace("regenHP=0.25", "regenHP=0")
				+ "\nacquire=0\nweapsOn=0\nmanaN=200\nmana0=200\nregenMana=0\n" + String.join("\n", more) + "\n";
	}

	@AfterEach
	void close() {
		this.game.close();
	}

	private CUnit place(final String type) {
		this.game.playTo(2);
		final CUnit unit = this.game.place(type, 0, 1000, 1000);
		this.game.playTo(4);
		return unit;
	}

	private void research(final int upgrade, final int level) {
		this.game.game.getPlayer(0).setTechResearchedByScript(this.game.game, War3ID.fromString("Rx0" + upgrade), level);
	}

	private static String look(final CUnit unit) {
		return Math.round(unit.getLife()) + "/" + unit.getMaximumLife() + " " + Math.round(unit.getMana()) + "/" + unit.getMaximumMana();
	}

	@Test
	void aUnitThatOwesItsLifeToAnUpgradeLivesThroughItsNextLevel() {
		research(0, 1);
		final CUnit unit = place("u000");
		this.game.call("BlzSetUnitMaxHP", unit, 50);
		research(0, 2);
		assertEquals("150/150 200/200", look(unit));
		assertFalse(unit.hasEverDied());
	}

	@Test
	void theManaAnUpgradeGivesStaysWithItsNextLevel() {
		research(2, 1);
		final CUnit unit = place("u010");
		unit.setMana(40);
		research(2, 2);
		assertEquals("500/500 80/200", look(unit));
	}

	@Test
	void anUpgradeTakesNoMoreManaThanThereIs() {
		final CUnit unit = place("u011");
		research(3, 1);
		assertEquals("500/500 0/0", look(unit));
		research(3, 0);
		assertEquals("500/500 0/30", look(unit));
	}

	@Test
	void aUnitOfTwoUpgradesKeepsWhatTheyLeaveWhateverComesFirst() {
		research(0, 1);
		research(1, 1);
		final CUnit unit = place("u013");
		unit.setLife(this.game.game, 60);
		final CUnit other = place("u014");
		for (final boolean there : new boolean[] { false, true }) {
			unit.setTypeId(this.game.game, War3ID.fromString(there ? "u013" : "u014"), true);
			assertFalse(unit.hasEverDied());
		}
		unit.changeOwner(this.game.game, 1, true);
		unit.changeOwner(this.game.game, 0, true);
		assertEquals("60/120 200/200", look(unit));
		assertFalse(unit.hasEverDied());
		this.game.playTo(6);
		assertEquals("20/20 200/200", look(other));
	}

	@Test
	void aUnitWithoutAnyMaximumLeftDies() {
		final CUnit unit = place("u000");
		this.game.call("BlzSetUnitMaxHP", unit, 0);
		assertTrue(unit.isDead() && unit.hasEverDied());
		final CUnit changed = place("u000");
		this.game.call("BlzSetUnitMaxHP", changed, 300);
		changed.setTypeId(this.game.game, War3ID.fromString("u014"), false);
		assertTrue(changed.isDead() && changed.hasEverDied());
		this.game.call("BlzSetUnitMaxMana", changed, -5);
		assertEquals("0/0 0/0", look(changed));
	}

	@Test
	void anotherTypeStartsWithNoMoreManaThanItCanHave() {
		final CUnit unit = place("u010");
		unit.setTypeId(this.game.game, War3ID.fromString("u012"), true);
		assertEquals("500/500 0/0", look(unit));
	}

	@Test
	void aHandicapDoesNotKillAWoundedUnit() {
		final CUnit unit = place("u002");
		unit.setLife(this.game.game, 2);
		unit.setHandicap(0.1f);
		assertEquals(1, unit.getLife());
		unit.setLife(this.game.game, unit.getLife());
		assertEquals(false, unit.isDead());
	}

	@Test
	void aHandicapLeavesAPointOfLife() {
		final CUnit unit = place("u014");
		this.game.call("SetPlayerHandicap", this.game.game.getPlayer(0), 0.01f);
		assertEquals("1/1 200/200", look(unit));
	}

	@Test
	void anIllusionHasTheLifeOfAUnitItsOwnerWouldLeaveNone() {
		research(1, 1);
		research(3, 1);
		final CUnit original = this.game.place("u015", 1, 1000, 1000);
		this.game.playTo(4);
		this.game.call("BlzSetUnitMaxHP", original, 90);
		final CUnit image = CIllusions.create(this.game.game, original, 0, 1300, 1000, 270, 1, 1, 60, War3ID.fromString("BIil"));
		assertEquals("90/90 30/30", look(image));
	}
}
