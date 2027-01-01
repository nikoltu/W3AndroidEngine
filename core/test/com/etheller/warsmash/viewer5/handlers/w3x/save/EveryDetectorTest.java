package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** Each way to be invisible before each kind of detector: who sees the unit, and that nobody does any more without it. */
class EveryDetectorTest {
	private static final int OWN = 0;
	private static final int ENEMY = 1;
	private static final int THIRD = 2;
	private static final int ALLY = 3;
	private static final int SITE = 1000;
	private static final String[] DETECTORS = { "none", "invisible", "burrowed", "both", "dust", "allDust", "fire" };

	enum Unseen {
		PERMANENT("Apiv", 0), GHOST("Agho", 0), SPELL("Aivs", OrderIds.invisibility), POTION("AIvi", OrderIds.invisibility),
		WIND_WALK("AOwk", OrderIds.windwalk), SHADOWMELD("Ashm", OrderIds.ambush), BURROWED("Abur", OrderIds.burrow);

		private final String ability;
		private final int order;

		Unseen(final String ability, final int order) {
			this.ability = ability;
			this.order = order;
		}
	}

	private static final class World extends ContinuedGame.Story {
		private static final String PEACEFUL = OldSaveWorld.FIGHTER + "\nacquire=0\nsight=400\nnsight=400\nweapsOn=0\nmanaN=900\n"
				+ "mana0=900\n";
		private final Unseen unseen;

		World(final Unseen unseen) {
			this.unseen = unseen;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return "[x0un]\n" + PEACEFUL + "abilList=" + this.unseen.ability + "\n[x0bu]\n" + PEACEFUL + "abilList=Abur\n[x0on]\n"
					+ PEACEFUL + "[x0d1]\n" + PEACEFUL + "abilList=Ad01\n[x0d2]\n" + PEACEFUL + "abilList=Ad02\n[x0d3]\n" + PEACEFUL
					+ "abilList=Ad03\n[x0ca]\n" + PEACEFUL + "abilList=AI01,AI03,Afae\n";
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,enemy,friend,self,mechanical,player\n";
			final String lasting = "levels=1\nDur1=8\nHeroDur1=8\nRng1=400\nArea1=400\n" + targets;
			return "[Ad01]\ncode=Adet\nDataA1=1\n" + lasting + "[Ad02]\ncode=Adet\nDataA1=2\n" + lasting
					+ "[Ad03]\ncode=Adet\nDataA1=3\n" + lasting + "[AI01]\ncode=AItb\nBuffID1=BItb\nDataA1=1\n" + lasting
					+ "[AI03]\ncode=AItb\nBuffID1=BItb\nDataA1=3\n" + lasting + "[Afae]\ncode=Afae\nBuffID1=Bfae\nDataA1=4\n"
					+ lasting + "[Apiv]\ncode=Apiv\nlevels=1\nDur1=0.5\nHeroDur1=0.5\n[Agho]\ncode=Agho\nlevels=1\nDataA1=1\n"
					+ "[Ashm]\ncode=Ashm\nlevels=1\nDataA1=0.5\nDataB1=1\nDataC1=1\n"
					+ "[Abur]\ncode=Abur\nlevels=1\nDataA1=x0un\nUnitID1=x0bu\nDur1=0.5\nHeroDur1=0\n"
					+ "[Aivs]\ncode=Aivs\nBuffID1=Binv\nDataA1=0.5\nlevels=1\nDur1=90\nHeroDur1=90\nRng1=400\n" + targets
					+ "[AIvi]\ncode=AIvi\nBuffID1=Binv\nDataA1=0.5\nlevels=1\nDur1=90\nHeroDur1=90\n" + targets
					+ "[AOwk]\ncode=AOwk\nBuffID1=BOwk\nDataA1=0.5\nDataB1=0.1\nlevels=1\nDur1=90\nHeroDur1=90\n" + targets;
		}
	}

	private static float x(final int site) {
		return 500 + ((site % 4) * SITE);
	}

	private static float y(final int site) {
		return 500 + ((site / 4) * SITE);
	}

	private static void order(final ContinuedGame game, final CUnit unit, final String ability, final int order,
			final CUnit target) {
		final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(game.game, unit.getPlayerIndex());
		final int with = ContinuedGame.ability(unit, ability);
		if (target == null) {
			player.issueImmediateOrder(unit.getHandleId(), with, order, false);
		}
		else {
			player.issueTargetOrder(unit.getHandleId(), with, order, target.getHandleId(), false);
		}
	}

	private static String seenBy(final ContinuedGame game, final CUnit unit) {
		String seen = "";
		for (int player = 0; player < 4; player++) {
			seen += (player != ENEMY) && unit.isVisible(game.game, player) ? player : "";
		}
		return seen;
	}

	@ParameterizedTest
	@EnumSource(Unseen.class)
	void isSeenByThePlayerWhoseDetectorShowsItsKind(final Unseen unseen) throws IOException {
		final ContinuedGame game = new ContinuedGame(new World(unseen));
		game.playTo(1);
		game.game.setGameTimeOfDay(0);
		game.game.getPlayer(OWN).setAlliance(ALLY, CAllianceType.SHARED_VISION, true);
		final CUnit[] units = new CUnit[DETECTORS.length];
		for (int site = 0; site < units.length; site++) {
			units[site] = game.place("x0un", ENEMY, x(site), y(site));
			game.place("x0on", OWN, x(site) - 150, y(site));
			game.place("x0on", THIRD, x(site), y(site) + 150);
		}
		game.playTo(20);
		for (final CUnit unit : units) {
			if (unseen.order != 0) {
				order(game, unit, unseen.ability, unseen.order, unseen == Unseen.SPELL ? unit : null);
			}
		}
		game.playTo(160);
		for (int site = 0; site < units.length; site++) {
			assertTrue(units[site].getInvisLevels() != 0, DETECTORS[site]);
			assertEquals("", seenBy(game, units[site]), DETECTORS[site]);
			if ((site > 0) && (site < 4)) {
				game.place("x0d" + site, OWN, x(site) - 150, y(site) - 150);
			}
			else if (site >= 4) {
				game.place("x0ca", OWN, x(site) - 150, y(site) - 150);
				if (site == 6) {
					// what casts it has to see the unit once
					game.place("x0d3", OWN, x(site), y(site) - 150);
				}
			}
		}
		game.playTo(180);
		for (int i = 0; i < 3; i++) {
			final CUnit caster = game.unit("x0ca", OWN, i);
			if (i < 2) {
				order(game, caster, i == 0 ? "AI01" : "AI03", OrderIds.itemdustofappearance, null);
			}
			else {
				order(game, caster, "Afae", OrderIds.faeriefire, units[6]);
			}
		}
		game.playTo(210);
		for (final CUnit unit : List.copyOf(game.game.getUnits())) {
			if (unit.getTypeId().toString().equals("x0d3") && (unit.getX() == x(6))) {
				game.game.removeUnit(unit);
			}
		}
		game.playTo(225);
		final Map<String, String> seen = new TreeMap<>();
		for (int site = 0; site < units.length; site++) {
			seen.put(DETECTORS[site], seenBy(game, units[site]));
		}
		final boolean burrowed = unseen == Unseen.BURROWED;
		assertEquals(new TreeMap<>(Map.of("none", "", "invisible", burrowed ? "" : "03", "burrowed", burrowed ? "03" : "",
				"both", "03", "dust", burrowed ? "" : "0", "allDust", "0", "fire", "0")), seen);
		game.playTo(420);
		for (final CUnit unit : List.copyOf(game.game.getUnits())) {
			if (unit.getTypeId().toString().startsWith("x0d")) {
				game.game.removeUnit(unit);
			}
		}
		game.playTo(435);
		for (int site = 0; site < units.length; site++) {
			assertEquals("", seenBy(game, units[site]), DETECTORS[site]);
		}
		game.close();
	}
}
