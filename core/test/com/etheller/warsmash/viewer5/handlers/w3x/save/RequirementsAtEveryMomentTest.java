package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/**
 * What a player may train and which spells its unit has, by the buildings, the upgrades and the heroes it has at each
 * moment, in the game that ran on and in one saved at that moment.
 */
class RequirementsAtEveryMomentTest {
	/** What each of the types u1 to u9 and of the spells of the same number asks for, and how many of it. */
	private static final String[][] ASKED = { { "x0h1", "1" }, { "x0h2", "1" }, { "TWN2", "1" }, { "Rx01", "2" }, { "Xh01", "1" },
			{ "HERO", "1" }, { "HERO", "2" }, { "x0h1,x0a1", "1,1" }, { "x0h1", "2" } };
	private static final String HERO = "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n";

	/** What happens at each step, and the numbers that are met two steps later. */
	private static final String[][] MOMENTS = { { "nothing", "" }, { "a hall", "1" }, { "its upgrade begins", "1" },
			{ "it is cancelled", "1" }, { "its upgrade begins again", "1" }, { "it is a keep", "123" }, { "it is given away", "" },
			{ "it is given back", "123" }, { "a hall is begun", "123" }, { "it is finished", "1239" }, { "an altar", "12389" },
			{ "it dies", "1239" }, { "the keep is removed", "1" }, { "the hall dies", "" }, { "level 1", "" }, { "level 2", "4" },
			{ "level 1 again", "" }, { "a hero", "56" }, { "its illusion", "56" }, { "another hero", "567" }, { "the first dies", "6" },
			{ "it is back", "567" }, { "it is hidden", "567" }, { "it is given away", "6" }, { "an ally has all", "6" },
			{ "the hero is removed", "" }, { "the other is given back", "56" } };

	private static final class Told extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String building = OldSaveWorld.FIGHTER + "\nweapsOn=0\nisbldg=1\nbldtm=100\n";
			final StringBuilder units = new StringBuilder();
			final StringBuilder trained = new StringBuilder();
			final StringBuilder spells = new StringBuilder();
			for (int i = 0; i < ASKED.length; i++) {
				units.append("[u00").append(i + 1).append("]\n").append(OldSaveWorld.FIGHTER).append("\nfused=0\ngoldcost=0\nRequires=")
						.append(ASKED[i][0]).append("\nRequiresamount=").append(ASKED[i][1]).append('\n');
				trained.append(i == 0 ? "" : ",").append("u00").append(i + 1);
				spells.append(i == 0 ? "" : ",").append("Q00").append(i + 1);
			}
			return units + "[x0h1]\n" + building + "Upgrade=x0h2\n[x0h2]\n" + building + "[x0a1]\n" + building
					+ "[x0b1]\n" + building + "Trains=" + trained + "\n[x001]\n" + OldSaveWorld.FIGHTER + "\nabilList=" + spells
					+ "\n[Xh01]\n" + OldSaveWorld.FIGHTER + "\n" + HERO + "[Xh02]\n" + OldSaveWorld.FIGHTER + "\n" + HERO;
		}

		@Override
		String abilities() {
			final StringBuilder abilities = new StringBuilder("[BIil]\ncode=BIil\n");
			for (int i = 0; i < ASKED.length; i++) {
				abilities.append("[Q00").append(i + 1).append("]\ncode=Ablo\nlevels=1\ncheckDep=1\nRequires=").append(ASKED[i][0])
						.append("\nRequiresamount=").append(ASKED[i][1]).append('\n');
			}
			return abilities.toString();
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\nrace=human\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.getUnitData().setTechEquivalents(Map.of(War3ID.fromString("TWN2"), List.of(War3ID.fromString("x0h2"))));
		}

		static CUnit unit(final ContinuedGame game, final String type, final int player) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getTypeId().toString().equals(type) && (unit.getPlayerIndex() == player) && !unit.isRemovedFromGame()
						&& !unit.isIllusion()) {
					return unit;
				}
			}
			throw new IllegalStateException(type);
		}

		private static CUnit put(final ContinuedGame game, final String type, final int player) {
			final CUnit unit = game.place(type, player, 500 + (game.game.getUnits().size() * 220), 1500);
			game.game.getPlayer(player).addTechtreeUnlocked(game.game, unit.getTypeId());
			return unit;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0b1", 0, 300, 300);
				game.place("x001", 0, 700, 300);
				game.game.getPlayer(0).setGold(1000);
				game.game.getPlayer(0).setLumber(1000);
			}
			if ((step % 10 != 0) || (step / 10 >= MOMENTS.length)) {
				return;
			}
			final War3ID keep = War3ID.fromString("x0h2");
			final War3ID upgrade = War3ID.fromString("Rx01");
			switch (step / 10) {
			case 1:
				put(game, "x0h1", 0);
				break;
			case 2:
			case 4:
				unit(game, "x0h1", 0).order(game.game, keep.getValue(), null);
				break;
			case 3:
				unit(game, "x0h1", 0).order(game.game, OrderIds.cancel, null);
				break;
			case 5:
				TestObjects.set(TestObjects.get(unit(game, "x0h1", 0), "production"), "constructionProgress", 100f);
				break;
			case 6:
				unit(game, "x0h2", 0).changeOwner(game.game, 1, true);
				break;
			case 7:
				unit(game, "x0h2", 1).changeOwner(game.game, 0, true);
				break;
			case 8:
				final CUnit begun = game.place("x0h1", 0, 1500, 500);
				begun.setConstructing(true);
				game.game.getPlayer(0).addTechtreeInProgress(game.game, begun.getTypeId());
				break;
			case 9:
				TestObjects.set(TestObjects.get(unit(game, "x0h1", 0), "production"), "constructionProgress", 100f);
				break;
			case 10:
				put(game, "x0a1", 0);
				break;
			case 11:
				unit(game, "x0a1", 0).kill(game.game);
				break;
			case 12:
				game.game.removeUnit(unit(game, "x0h2", 0));
				break;
			case 13:
				unit(game, "x0h1", 0).kill(game.game);
				break;
			case 14:
			case 15:
			case 16:
				game.game.getPlayer(0).setTechResearchedByScript(game.game, upgrade, step == 150 ? 2 : 1);
				break;
			case 17:
				put(game, "Xh01", 0);
				break;
			case 18:
				CIllusions.create(game.game, unit(game, "Xh01", 0), 0, 2500, 2500, 270, 0, 1, 1000, War3ID.fromString("BIil"));
				break;
			case 19:
				put(game, "Xh02", 0);
				break;
			case 20:
				unit(game, "Xh01", 0).kill(game.game);
				break;
			case 21:
				unit(game, "Xh01", 0).reviveHeroAtPoint(game.game, 1500, 1500, false);
				break;
			case 22:
				unit(game, "Xh01", 0).setHidden(true);
				break;
			case 23:
				unit(game, "Xh01", 0).changeOwner(game.game, 1, true);
				break;
			case 24:
				for (final String type : new String[] { "x0h1", "x0h2", "x0a1" }) {
					put(game, type, 1);
				}
				game.game.getPlayer(1).setTechResearchedByScript(game.game, upgrade, 3);
				for (int player = 0; player < 2; player++) {
					for (final CAllianceType type : CAllianceType.VALUES) {
						game.game.getPlayer(player).setAlliance(1 - player, type, true);
					}
				}
				break;
			case 25:
				game.game.removeUnit(unit(game, "Xh02", 0));
				break;
			case 26:
				unit(game, "Xh01", 1).changeOwner(game.game, 0, true);
				break;
			default:
				break;
			}
		}
	}

	private static String found(final ContinuedGame game) {
		final CUnit barracks = Told.unit(game, "x0b1", 0);
		final StringBuilder trained = new StringBuilder();
		final StringBuilder spells = new StringBuilder();
		for (int i = 1; i <= ASKED.length; i++) {
			for (final CAbility ability : barracks.getAbilities()) {
				if (ability instanceof CAbilityQueue) {
					final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE.reset();
					ability.checkCanUse(game.game, barracks, 0, War3ID.fromString("u00" + i).getValue(), false, receiver);
					trained.append(receiver.isOk() ? i + "" : "");
				}
			}
			for (final CAbility ability : Told.unit(game, "x001", 0).getAbilities()) {
				if (ability.getAlias().toString().equals("Q00" + i) && !ability.isDisabled()) {
					spells.append(i);
				}
			}
		}
		return trained + " and the spells " + spells;
	}

	@Test
	void whatIsAskedForIsMetByWhatIsThere() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		final ContinuedGame game = new ContinuedGame(new Told());
		for (int i = 0; i < MOMENTS.length; i++) {
			final String text = MOMENTS[i][1] + " and the spells " + MOMENTS[i][1] + "\n";
			expected.append(MOMENTS[i][0]).append(": ").append(text).append("loaded: ").append(text);
			game.playTo(Math.max(1, i * 10));
			final ContinuedGame loaded = game.savedAndLoaded();
			game.playTo((i * 10) + 2);
			loaded.playTo((i * 10) + 2);
			found.append(MOMENTS[i][0]).append(": ").append(found(game)).append("\nloaded: ").append(found(loaded)).append('\n');
			loaded.close();
		}
		game.close();
		assertEquals(expected.toString(), found.toString());
	}
}
