package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Which bodies a necromancer raises: of every kind of unit, of one that was another kind before, and at places nobody can stand. */
class BodiesOfEveryKindTest {
	private static final int DIES = 20;
	private static final int BURIED = 40;
	private static final int RAISED = 110;
	private static final int END = 700;

	private enum Body {
		SOLDIER("ysol", true), FLYER("yfly", true), MACHINE("ymac", false), NO_BODY("ynob", false), HERO("Xh01", false), BUILDING("y0bu", false),
		SOLDIER_THAT_WAS_A_MACHINE("ymac", true), MACHINE_THAT_WAS_A_SOLDIER("ysol", false), SOLDIER_THAT_IS_A_MACHINE_NOW("ysol", false),
		KILLED_BY_A_BLAST("ysol", false), RAISED_BEFORE("ysol", true), UNDER_A_BUILDING("ysol", true), FLYER_OVER_A_BUILDING("yfly", true),
		HIDDEN("ysol", false), HIDDEN_AND_SHOWN("ysol", true), OF_AN_ENEMY("ysol", true), GIVEN_AWAY_DEAD("ysol", true), REMOVED("ysol", false);

		private final String type;
		private final boolean raised;

		Body(final String type, final boolean raised) {
			this.type = type;
			this.raised = raised;
		}
	}

	private static final class Scene extends ContinuedGame.Story {
		private final Body body;

		private Scene(final Body body) {
			this.body = body;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nregenHP=0\n";
			return "[ysol]\n" + unit + "type=\n[yfly]\n" + unit + "type=\nmovetp=fly\nmoveHeight=200\ntargType=air\n[ymac]\n" + unit
					+ "deathType=2\n[ynob]\n" + unit + "type=\ndeathType=0\n[y0bu]\n" + unit
					+ "isbldg=1\ndeathType=2\nfused=0\nmovetp=\nspd=0\ntargType=structure\npathTex=own4\ncollision=72\n[Xh01]\n" + unit
					+ "type=\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n[ynec]\n" + unit
					+ "type=\nmanaN=300\nmana0=300\nabilList=Aspl\n[yske]\n" + unit + "type=\ndeathType=0\n";
		}

		@Override
		String abilities() {
			return "[Aspl]\ncode=Arai\nlevels=1\nCost1=10\nCool1=1\nRng1=600\nArea1=900\nDur1=10\nHeroDur1=10\nDataA1=1\nDataB1=1\nDataC1=yske\nDataD1=yske\n"
					+ "BuffID1=Bsum\ntargs1=ground,air,dead,friend,enemy,neutral,self,organic,mechanical\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nDecayTime=8\nBoneDecayTime=8\nDissipateTime=3\n";
		}

		private CUnit body(final ContinuedGame game) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((Math.abs(unit.getX() - 1000) < 200) && !unit.getTypeId().toString().equals("ynec")
						&& (!unit.getTypeId().toString().equals("y0bu") || (this.body == Body.BUILDING))) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				if (this.body == Body.FLYER_OVER_A_BUILDING) {
					game.place("y0bu", 0, 1024, 1024);
				}
				game.place(this.body.type, this.body == Body.OF_AN_ENEMY ? 1 : 0, 1024, 1024);
				game.place("ynec", 0, 1400, 1024);
				return;
			}
			if ((step != DIES) && (step != (DIES - 5)) && (step != BURIED) && (step != RAISED)) {
				return;
			}
			final CUnit unit = body(game);
			if (step == RAISED) {
				if (unit != null) {
					game.order(game.unit("ynec", 0, 0), "Aspl", OrderIds.raisedead, unit.getHandleId(), false);
				}
			}
			else if (step == DIES) {
				unit.setExplodesOnDeath(this.body == Body.KILLED_BY_A_BLAST);
				unit.kill(game.game);
			}
			else if (step == BURIED) {
				buried(game, unit);
			}
			else if (this.body == Body.SOLDIER_THAT_WAS_A_MACHINE) {
				unit.setTypeId(game.game, War3ID.fromString("ysol"), true);
			}
			else if (this.body == Body.MACHINE_THAT_WAS_A_SOLDIER) {
				unit.setTypeId(game.game, War3ID.fromString("ymac"), true);
			}
		}

		private void buried(final ContinuedGame game, final CUnit unit) {
			switch (this.body) {
			case UNDER_A_BUILDING:
				game.place("y0bu", 0, 1024, 1024);
				break;
			case HIDDEN:
				unit.setHidden(true);
				break;
			case HIDDEN_AND_SHOWN:
				unit.setHidden(true);
				unit.setHidden(false);
				break;
			case SOLDIER_THAT_IS_A_MACHINE_NOW:
				unit.setTypeId(game.game, War3ID.fromString("ymac"), true);
				break;
			case RAISED_BEFORE:
				unit.resurrect(game.game);
				unit.kill(game.game);
				break;
			case GIVEN_AWAY_DEAD:
				unit.changeOwner(game.game, 1, true);
				break;
			case REMOVED:
				game.game.removeUnit(unit);
				break;
			default:
				break;
			}
		}
	}

	/** Skeletons, those of them that stand where the body lay, the bodies seen and the food used. */
	private static String look(final ContinuedGame game) {
		int skeletons = 0;
		int inside = 0;
		int bodies = 0;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			final String type = unit.getTypeId().toString();
			if (type.equals("yske") && !unit.isDead()) {
				skeletons++;
				inside += (Math.abs(unit.getX() - 1024) < 64) && (Math.abs(unit.getY() - 1024) < 64) ? 1 : 0;
			}
			else if (unit.isDead() && !unit.isRemovedFromGame() && !unit.isHidden() && !type.equals("yske")) {
				bodies++;
			}
		}
		return skeletons + " in " + inside + " bodies " + bodies + " food " + game.game.getPlayer(0).getFoodUsed();
	}

	@Test
	void onlyFleshIsRaised() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		for (final Body body : Body.values()) {
			final ContinuedGame game = new ContinuedGame(new Scene(body));
			game.playTo(RAISED + 40);
			// Two skeletons for a body with flesh, beside a building that covers it; the bodies of the others lie on.
			final boolean lies = !body.raised && (body != Body.NO_BODY) && (body != Body.KILLED_BY_A_BLAST) && (body != Body.HIDDEN)
					&& (body != Body.REMOVED);
			final boolean covered = (body == Body.UNDER_A_BUILDING) || (body == Body.FLYER_OVER_A_BUILDING);
			expected.append(body).append(body.raised ? " 2 in " + (covered ? 0 : 2) : " 0 in 0").append(" bodies ").append(lies ? 1 : 0)
					.append(" food 0\nthen 0 in 0 bodies 0 food 0\n");
			found.append(body).append(' ').append(look(game)).append('\n');
			game.playTo(END);
			found.append("then ").append(look(game)).append('\n');
			game.close();
		}
		assertEquals(expected.toString(), found.toString());
	}

	@Test
	void aSaveChangesNothing() throws IOException {
		for (final Body body : Body.values()) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Scene(body), END, DIES + 1, BURIED + 1, RAISED + 5, RAISED + 40, 400), body.toString());
		}
	}
}
