package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Whatever a unit went through while its player's upgrade went up and down, it has what a new one of its type has, in the
 * game that ran on and in the loaded one.
 */
class UpgradesOfEveryUnitTest {
	private static final War3ID UPGRADE = War3ID.fromString("Rx01");
	private static final String[] EFFECTS = { "ratd 1 1", "ratx 2 3", "ratr 50 25", "rats 0.25 0.1", "rarm 0 0", "rhpx 100 50",
			"rhpo 0.2 0.1", "rmnx 50 25", "rman 0.2 0.1", "rmnr 0.5 0.25", "rhpr 1 0.5", "rmvx 20 10", "rmov 0.1 0.05", "rart 1 0",
			"renw 3 0", "rmin 5 5", "rlum 10 10", "rasd 50 25", "rasr 50 25", "ratc 1 1", "rspp 0.1 0.1", "rauv 0 0" };
	private static final String[] WHO = { "stands", "hidden", "taken", "given and back", "form before", "form and back",
			"form kept", "illusion", "raised", "other form", "damaged", "aboard", "in a mine", "in training" };
	private static final int ABOARD = 11;
	private static final int IN_A_MINE = 12;
	private static final int IN_TRAINING = 13;
	/** The level a script sets every forty steps; the upgrade has two. */
	private static final int[] LEVELS = { 1, 2, 0, 7, 1, 0, 2 };
	private static final int PERIOD = 40;

	private static final class Told extends ContinuedGame.Story {
		private final String effect;
		private final int[] handles = new int[WHO.length];
		/** The transport, the mine and the building that trains. */
		private final int[] helpers = new int[3];

		Told(final String effect) {
			this.effect = effect;
		}

		private static String type(final String id, final String... more) {
			return "[" + id + "]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nmanaN=100\nmana0=100\nregenMana=1\ndefUp=2\n"
					+ "weapsOn=1\natkType2=pierce\nweapTp2=missile\ncool2=1\ndmgplus2=5\ndice2=1\nsides2=2\nrangeN2=300\n"
					+ "targs2=air\nabilList=Ahar\nupgrades=Rx01\n" + String.join("\n", more) + "\n";
		}

		private static String building(final String id, final String... more) {
			return "[" + id + "]\n" + OldSaveWorld.FIGHTER + "\nweapsOn=0\nisbldg=1\nacquire=0\ntargType=structure\n" + String.join("\n", more) + "\n";
		}

		@Override
		String units() {
			final String weapon = this.effect.startsWith("ratc") ? "weapTp1=mbounce\ntargCount1=2"
					: this.effect.startsWith("ras") ? "weapTp1=mline\nspillDist1=100\nspillRadius1=50" : "";
			return type("u001", weapon, "bldtm=1", "fused=0", "goldcost=0", "cargoSize=1") + type("u002", weapon, "HP=900", "spd=300", "def=5", "defUp=3", "manaN=300", "mana0=300")
					+ type("u003", weapon, "upgrades=") + type("u004", "abilList=Acar,Aloa,Adro", "upgrades=")
					+ building("u005", "abilList=Agld", "race=other") + building("u006", "Trains=u001");
		}

		@Override
		String abilities() {
			return "[Agld]\ncode=Agld\nlevels=1\nDataA1=99999\nDataB1=1\nDataC1=5\n[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=150\n"
					+ "targs1=ground,friend,player\n[Aloa]\ncode=Aloa\nlevels=1\nRng1=500\ntargs1=ground,friend,player\n"
					+ "[Adro]\ncode=Adro\nlevels=1\nRng1=500\n[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=10\nCool1=1\nRng1=116\ntargs1=ground,structure,tree,neutral\n[BIil]\ncode=BIil\n";
		}

		@Override
		String upgrades() {
			final String[] parts = this.effect.split(" ");
			return "[Rx01]\nclass=melee\nmaxlevel=2\nrace=human\neffect1=" + parts[0] + "\nbase1=" + parts[1] + "\nmod1=" + parts[2]
					+ "\n";
		}

		/** The level changes while one is in the transport, one in the mine and one in training. */
		private void goInside(final ContinuedGame game) {
			game.order(game.game.getUnit(this.helpers[0]), "Aloa", OrderIds.load, this.handles[ABOARD], false);
			// Without the gold of the time before, which it would have to carry home first.
			unit(game, IN_A_MINE).getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(ResourceType.GOLD, 0);
			game.order(unit(game, IN_A_MINE), "Ahar", OrderIds.harvest, this.helpers[1], false);
			game.game.getUnit(this.helpers[2]).order(game.game, War3ID.fromString("u001").getValue(), null);
		}

		private void comeOut(final ContinuedGame game) {
			final CUnit transport = game.game.getUnit(this.helpers[0]);
			transport.getCargoData().dropUnitByIndex(game.game, transport, 0);
		}

		/** The unit that has been trained last. */
		private void find(final ContinuedGame game) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getTypeId().toString().equals("u001") && (unit.getHandleId() > this.handles[7])) {
					this.handles[IN_TRAINING] = unit.getHandleId();
				}
			}
		}

		CUnit unit(final ContinuedGame game, final int who) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getHandleId() == this.handles[who]) {
					return unit;
				}
			}
			throw new IllegalStateException(WHO[who]);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < WHO.length; i++) {
					if (i != 7) {
						this.handles[i] = game.place("u001", i == 2 ? 1 : 0, 300 + ((i % 4) * 900), 300 + ((i / 4) * 900)).getHandleId();
					}
				}
				this.helpers[0] = game.place("u004", 0, unit(game, ABOARD).getX() + 120, unit(game, ABOARD).getY()).getHandleId();
				this.helpers[1] = game.place("u005", 15, unit(game, IN_A_MINE).getX() + 110, unit(game, IN_A_MINE).getY()).getHandleId();
				this.helpers[2] = game.place("u006", 0, 2600, 300).getHandleId();
				game.game.getPlayer(0).setGold(100000);
			}
			if (step == 2) {
				game.game.getPlayer(1).setTechResearchedByScript(game.game, UPGRADE, 2);
			}
			if (step == 5) {
				this.handles[7] = CIllusions.create(game.game, unit(game, 0), 0, 3000, 2100, 270, 0, 1, 10000, War3ID.fromString("BIil"))
						.getHandleId();
				unit(game, 4).setTypeId(game.game, War3ID.fromString("u002"), true);
			}
			if ((step == 10) || (step == 50)) {
				unit(game, 1).setHidden(step == 10);
			}
			if (step == 10) {
				unit(game, 8).kill(game.game);
			}
			if (step == 60) {
				unit(game, 2).changeOwner(game.game, 0, true);
			}
			if ((step % PERIOD) == 31) {
				goInside(game);
			}
			final int period = step / PERIOD;
			if ((period < 1) || (period > LEVELS.length)) {
				return;
			}
			switch (step % PERIOD) {
			case 4:
				comeOut(game);
				break;
			case 0:
				if (!unit(game, ABOARD).isHidden() || !unit(game, IN_A_MINE).isHidden()
						|| !game.game.getUnit(this.helpers[2]).isBuildQueueActive()) {
					throw new IllegalStateException("not inside " + unit(game, ABOARD).isHidden() + unit(game, IN_A_MINE).isHidden());
				}
				game.game.getPlayer(0).setTechResearchedByScript(game.game, UPGRADE, LEVELS[period - 1]);
				break;
			case 5:
				unit(game, 3).changeOwner(game.game, 1, true);
				unit(game, 5).setTypeId(game.game, War3ID.fromString("u002"), true);
				unit(game, 6).setTypeId(game.game, War3ID.fromString("u002"), false);
				unit(game, 9).setTypeId(game.game, War3ID.fromString("u003"), true);
				break;
			case 6:
			case 7:
				game.game.getPlayer(1).setTechResearchedByScript(game.game, UPGRADE, (step % PERIOD) - 5);
				break;
			case 8:
				unit(game, IN_A_MINE).order(game.game, OrderIds.stop, null);
				unit(game, 3).changeOwner(game.game, 0, true);
				unit(game, 5).setTypeId(game.game, War3ID.fromString("u001"), true);
				unit(game, 6).setTypeId(game.game, War3ID.fromString("u001"), false);
				break;
			case 12:
				if (unit(game, 8).isDead()) {
					unit(game, 8).resurrect(game.game);
				}
				break;
			case 25:
				find(game);
				break;
			case 14:
				unit(game, 9).setTypeId(game.game, War3ID.fromString("u001"), true);
				break;
			default:
				break;
			}
		}
	}

	private static Map<String, String> state(final CUnit unit) {
		final Map<String, String> state = BehaviorSpells.state(unit);
		state.keySet().removeIf(name -> name.matches("slot|creationOrder|playerIndex|fakePlayerIndex|.*[cC]olor.*|handleId|scriptHandleId|removedFromGame"
				+ "|visibility.*|placement.*|orders.*|.*[tT]ick.*|.*Listeners|x|y|spawn.*|animation.*|food.*|formAnnounced|lastTargetedBy.*"
				+ "|death.*|triggerTypeId|.*Time|corpse.*|acquisition.*|timesLostToMissiles"));
		for (int i = 0; i < unit.getUnitSpecificAttacks().size(); i++) {
			BehaviorSpells.values(unit.getUnitSpecificAttacks().get(i), "attack" + i + ".", state);
		}
		// a list nothing was ever put in may not be there yet
		state.replaceAll((name, value) -> "size 0".equals(value) ? "null" : value);
		state.put("speed", unit.getSpeed() + "");
		state.put("maximum", unit.getMaximumLife() + " " + unit.getMaximumMana());
		state.put("life", unit.getLife() + " " + unit.getMana());
		state.put("current", unit.getCurrentAttacks().size() + "");
		return state;
	}

	private static void compare(final Told told, final ContinuedGame game, final String at, final Map<String, List<String>> wrong) {
		final CUnit[] fresh = new CUnit[] { game.place("u001", 0, 3000, 3000), game.place("u002", 0, 3400, 3000) };
		game.playTo(game.game.getGameTurnTick() + 1);
		for (int who = 0; who < WHO.length; who++) {
			final CUnit unit = told.unit(game, who);
			if (unit.isDead() || unit.isHidden() || unit.getPlayerIndex() != 0 || who == 7) {
				continue;
			}
			final Map<String, String> usual = state(fresh[who == 4 ? 1 : 0]);
			final Map<String, String> found = state(unit);
			final TreeSet<String> keys = new TreeSet<>(usual.keySet());
			keys.addAll(found.keySet());
			for (final String key : keys) {
				if (!String.valueOf(usual.get(key)).equals(String.valueOf(found.get(key))) && !((who == 8) && key.matches("life|.*mana"))) {
					wrong.computeIfAbsent(WHO[who] + ": " + key + " " + usual.get(key) + " -> " + found.get(key), k -> new ArrayList<>())
							.add(at);
				}
			}
		}
		game.game.removeUnit(fresh[0]);
		game.game.removeUnit(fresh[1]);
	}

	@Test
	void everyUnitHasWhatANewOneHas() throws IOException {
		final Map<String, List<String>> wrong = new TreeMap<>();
		for (final String effect : EFFECTS) {
			final Told told = new Told(effect);
			ContinuedGame game = new ContinuedGame(told);
			ContinuedGame loaded = null;
			for (int look = 1; look <= LEVELS.length; look++) {
				if (loaded != null) {
					loaded.playTo((look * PERIOD) + 6);
				}
				game.playTo((look * PERIOD) + 6);
				for (int step = (look * PERIOD) + 7; step <= ((look * PERIOD) + 30); step++) {
					game.playTo(step);
					if (loaded != null) {
						loaded.playTo(step);
					}
				}
				final String at = effect + " " + look;
				compare(told, game, at, wrong);
				if (loaded != null) {
					compare(told, loaded, at + " loaded", wrong);
					if (loaded.checksum() != game.checksum()) {
						wrong.computeIfAbsent("the loaded game goes another way", k -> new ArrayList<>()).add(at);
					}
					loaded.close();
				}
				loaded = game.savedAndLoaded();
			}
			game.close();
			loaded.close();
		}
		final StringBuilder text = new StringBuilder();
		wrong.forEach((what, where) -> text.append(what).append(" <= ").append(where).append('\n'));
		assertEquals("", text.toString());
	}
}
