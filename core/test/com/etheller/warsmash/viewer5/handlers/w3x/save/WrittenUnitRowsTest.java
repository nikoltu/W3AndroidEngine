package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.FullUnitRows;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Every column of every unit in the frames of a lively game is what reading all of it anew each time gives. */
class WrittenUnitRowsTest {
	private static final int STEPS = 400;
	private static final int PASSIVE = 15;
	private static final String BUILDING = String.join("\n", "isbldg=1", "HP=1500", "defType=fort", "collision=72",
			"sight=900", "nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human");

	/** Units that fight, mine, are trained, go aboard, are hidden, change their type and owner, die and leave the game. */
	private static final class Lively extends ContinuedGame.Story {
		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "cargoSize=1", "bldtm=2", "[x002]",
					OldSaveWorld.FIGHTER, "acquire=0", "abilList=Ahar", "cargoSize=1", "[Xh01]", OldSaveWorld.FIGHTER,
					"STR=22", "AGI=13", "INT=17", "Primary=STR", "manaN=100", "Propernames=First", "nameCount=1",
					"[x0z1]", OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"), "acquire=0", "moveHeight=200",
					"abilList=Acar,Aloa,Adro", "[x0h1]", BUILDING, "abilList=Artn,Alar", "Trains=x001", "fmade=50",
					"Upgrade=x0h2", "[x0h2]", BUILDING, "HP=2000", "bldtm=5", "fmade=50", "[x0m1]", BUILDING,
					"abilList=Agld", "[x0b9]", BUILDING);
		}

		@Override
		String abilities() {
			final String own = "\nlevels=1\nRng1=600\nArea1=400\nDataA1=8\nDur1=0.4\n"
					+ "targs1=ground,friend,player,vuln,invu,nonhero,hero\n";
			return String.join("\n", "[Acar]\ncode=Acar" + own + "[Aloa]\ncode=Aloa" + own + "[Adro]\ncode=Adro" + own,
					"[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116", "Dur1=0.5",
					"targs1=ground,tree,structure", "[Artn]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1", "[Agld]",
					"code=Agld", "levels=1", "DataA1=1500", "DataB1=0.6", "DataC1=1", "[Alar]", "code=Alar", "levels=1");
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nDecayTime=2\nBoneDecayTime=4";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			switch (step) {
			case 1:
				game.game.getPlayer(0).setGold(3000);
				for (int i = 0; i < 6; i++) {
					game.place("x001", 0, 1000, 1000 + (i * 80));
					game.place("x001", 1, 1500, 1000 + (i * 80));
				}
				game.place("Xh01", 0, 900, 1300);
				game.place("Xh01", 1, 1700, 1300);
				game.place("x0z1", 0, 700, 1900);
				game.place("x0h1", 0, 1100, 2400);
				game.place("x0m1", PASSIVE, 600, 2400);
				game.place("x0b9", 0, 1700, 2400);
				for (int i = 0; i < 4; i++) {
					game.place("x002", 0, 900 + (i * 50), 2100);
				}
				// where the first player sees nothing
				for (int i = 0; i < 3; i++) {
					game.place("x001", 1, 2900, 2700 + (i * 80));
				}
				break;
			case 5:
				for (int i = 0; i < 3; i++) {
					game.order(game.unit("x002", 0, i), "Ahar", OrderIds.harvest,
							game.unit("x0m1", PASSIVE, 0).getHandleId(), false);
				}
				game.unit("x0h1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x001"));
				game.unit("x0h1", 0, 0).queueTrainingUnit(game.game, War3ID.fromString("x001"));
				break;
			case 10:
				game.unit("x0z1", 0, 0).order(game.game, OrderIds.load, game.unit("x002", 0, 3));
				break;
			case 40:
				game.unit("Xh01", 1, 0).setHidden(true);
				break;
			case 60:
				game.unit("Xh01", 1, 0).setHidden(false);
				type(game, "x002", 2, "Xh01");
				break;
			case 80:
				// with the abilities of a mine, and without them again
				type(game, "x0b9", 0, "x0m1");
				game.unit("x001", 1, 6).changeOwner(game.game, 0, true);
				break;
			case 100:
				type(game, "x0m1", 0, "x0b9");
				game.unit("x0h1", 0, 0).setInvulnerable(game.game, true);
				game.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
				game.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
				break;
			case 120:
				game.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, false);
				game.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
				game.unit("Xh01", 0, 1).kill(game.game);
				break;
			case 140:
				game.unit("Xh01", 1, 0).getHeroData().setHeroLevel(game.game, game.unit("Xh01", 1, 0), 4, false);
				game.unit("x0h1", 0, 0).beginUpgrade(game.game, War3ID.fromString("x0h2"));
				break;
			case 160:
				game.unit("x0z1", 0, 0).kill(game.game);
				break;
			case 170:
				// loses an ability and gets none for it
				final CUnit mine = game.unit("x0m1", PASSIVE, 0);
				mine.remove(game.game, mine.getAbilityByRawcode(War3ID.fromString("Agld")));
				break;
			case 180:
				game.game.removeUnit(game.unit("x001", 1, 0));
				break;
			default:
				break;
			}
		}

		private static void type(final ContinuedGame game, final String from, final int index, final String to) {
			game.unit(from, 0, index).setTypeId(game.game, War3ID.fromString(to), true);
		}
	}

	/** What was seen in the frames, for the test to be about something. */
	private final Set<String> seen = new TreeSet<>();

	private void compare(final ContinuedGame game, final SimFrameWriter writer, final SimFrame frame,
			final boolean fogShown) throws IllegalAccessException {
		frame.units.clear();
		frame.projectiles.clear();
		frame.items.clear();
		writer.write(game.game, frame);
		final UnitFrameState expected = new FullUnitRows(0, fogShown).read(game.game);
		final String when = " in step " + game.game.getGameTurnTick() + (fogShown ? " in the fog" : "");
		assertEquals(expected.count, frame.units.count, "units" + when);
		for (int row = 0; row < expected.count; row++) {
			final boolean unseen = !expected.has(row, UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.BUILDING);
			for (final Field column : UnitFrameState.class.getFields()) {
				if (!column.getType().isArray()) {
					continue;
				}
				final String name = column.getName();
				// Of a unit in the fog a frame holds what UnseenUnitRowsTest names.
				if (unseen && !Set.of("handle", "serial", "typeId", "owner", "x", "y", "z", "facing", "life").contains(name)) {
					continue;
				}
				final boolean path = "path".equals(name);
				final int width = path ? UnitFrameState.PATH_POINTS * 2 : 1;
				for (int i = 0; i < (path ? expected.pathCount[row] * 2 : 1); i++) {
					final Object value = Array.get(column.get(expected), (row * width) + i);
					assertEquals(value, Array.get(column.get(frame.units), (row * width) + i),
							name + " of " + new War3ID(expected.typeId[row]) + when);
					if (((Number) value).doubleValue() != 0) {
						this.seen.add(name);
					}
				}
			}
			for (int bit = 0; bit < 32; bit++) {
				if (expected.has(row, 1 << bit)) {
					this.seen.add("flag " + bit);
				}
			}
		}
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getLoadedIn() != null) {
				this.seen.add("aboard");
			}
		}
	}

	private void play(final ContinuedGame game, final int end) throws IllegalAccessException {
		final SimFrameWriter whole = new SimFrameWriter(null, 0);
		whole.setVision(0, false);
		final SimFrameWriter fogged = new SimFrameWriter(null, 0);
		final SimFrame[] frames = { new SimFrame(), new SimFrame(), new SimFrame(), new SimFrame() };
		compare(game, whole, frames[0], false);
		compare(game, fogged, frames[2], true);
		for (int step = game.game.getGameTurnTick() + 1; step <= end; step++) {
			game.playTo(step);
			compare(game, whole, frames[step & 1], false);
			compare(game, fogged, frames[2 + (step & 1)], true);
		}
	}

	@Test
	void aFrameSaysOfEveryUnitWhatReadingAllOfItSays() throws IOException, IllegalAccessException {
		final ContinuedGame game = new ContinuedGame(new Lively());
		play(game, STEPS);
		for (final String expected : new String[] { "aboard", "mineWorkers", "landmark", "heroLevel", "constructRatio",
				"decayTime", "queueFirstType", "pathCount", "orderId", "speed", "flag 0", "flag 1", "flag 4", "flag 5",
				"flag 8", "flag 9", "flag 13", "flag 18", "flag 20", "flag 22", "flag 30" }) {
			assertTrue(this.seen.contains(expected), "never " + expected + ": " + this.seen);
		}
		game.close();
	}

	@Test
	void theFramesOfALoadedGameSayTheSame() throws IOException, IllegalAccessException {
		for (final int saved : new int[] { 30, 90, 150 }) {
			final ContinuedGame game = new ContinuedGame(new Lively());
			play(game, saved);
			final ContinuedGame loaded = game.savedAndLoaded();
			game.close();
			play(loaded, saved + 60);
			loaded.close();
		}
	}
}
