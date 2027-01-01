package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** Summoned units and what they are for others: replaced by new ones, upgraded, given away, changed, killed and dispelled. */
class SummonedUnitsTest {
	private static final String[][] SPELLS = { { "AHwe", "DataA1=2", "" + OrderIds.waterelemental }, { "AOsf", "DataB1=2", "" + OrderIds.spiritwolf },
			{ "ANsg", "DataA1=2", "" + OrderIds.summongrizzly }, { "ANsw", "DataA1=2", "" + OrderIds.summonwareagle },
			{ "AHpx", "DataA1=2", "" + OrderIds.summonphoenix } };
	private static final int CAST = 20;
	private static final int ACT = 60;
	private static final int END = 500;

	private enum Act {
		NOTHING, CAST_AGAIN, GIVEN_AND_CAST_AGAIN, CASTER_GIVEN_AND_CAST_AGAIN, CASTER_KILLED, CASTER_REMOVED, UPGRADED, PLAIN_TYPE, SUMMONED_TYPE,
		KILLED, KILLED_AS_PLAIN_TYPE, DISPELLED
	}

	/**
	 * The made units one and a half seconds after the act: type, owner, life, s for a summoned one, then the bounty and the
	 * experience of the enemy. They use no food.
	 */
	private static String expected(final Act act, final boolean replacesOldOnes) {
		final String old = replacesOldOnes ? "dead" : "300";
		switch (act) {
		case CAST_AGAIN:
			return " ysum0 " + old + "s, ysum0 " + old + "s, ysum0 300s, ysum0 300s, gold 0 xp 0 counts " + (replacesOldOnes ? "2/0" : "4/0");
		case GIVEN_AND_CAST_AGAIN:
			return " ysum2 " + old + "s, ysum0 " + old + "s, ysum0 300s, ysum0 300s, gold 0 xp 0 counts " + (replacesOldOnes ? "2/0" : "3/1");
		case CASTER_GIVEN_AND_CAST_AGAIN:
			return " ysum0 " + old + "s, ysum0 " + old + "s, ysum2 300s, ysum2 300s, gold 0 xp 0 counts " + (replacesOldOnes ? "0/2" : "2/2");
		case UPGRADED:
			return " ysum0 400s, ysum0 400s, gold 0 xp 0 counts 2/0";
		case PLAIN_TYPE:
			return " ypla0 500s, ysum0 300s, gold 0 xp 0 counts 1/0";
		case SUMMONED_TYPE:
			// One that was of a summoned type is none afterwards.
			return " ysty0 700s, ypla0 500, gold 0 xp 0 counts 0/0";
		case KILLED:
			return " ysum0 deads, ysum0 300s, gold 7 xp 15 counts 1/0";
		case KILLED_AS_PLAIN_TYPE:
			return " ypla0 deads, ysum0 300s, gold 11 xp 15 counts 1/0";
		case DISPELLED:
			return " ysum0 deads, ysum0 deads, gold 14 xp 30 counts 0/0";
		default:
			return " ysum0 300s, ysum0 300s, gold 0 xp 0 counts 2/0";
		}
	}

	private static final class Scene extends ContinuedGame.Story {
		private final String[] spell;
		private final Act act;

		private Scene(final String[] spell, final Act act) {
			this.spell = spell;
			this.act = act;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nregenHP=0\ntype=\nbountydice=0\nbountysides=0\n";
			final String hero = unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nmanaN=900\n";
			return "[ysum]\n" + unit + "HP=300\nupgrades=Rx01\nbountyplus=7\n[ypla]\n" + unit + "HP=500\nbountyplus=11\n[ysty]\n" + unit
					+ "type=summoned\nbountyplus=13\nHP=700\n[Xh01]\n" + hero + "abilList=Aspl\n[Xh02]\n" + hero + "abilList=Adis\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=1\nrace=human\neffect1=rhpx\nbase1=100\nmod1=0\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nGrantNormalXPFormulaA=0\nGrantNormalXPFormulaB=0\nGrantNormalXPFormulaC=30\nSummonedKillFactor=0.5\n";
		}

		@Override
		String abilities() {
			return "[Aspl]\ncode=" + this.spell[0] + "\nlevels=1\nCost1=10\nCool1=1\nArea1=100\nDur1=15\nHeroDur1=15\nUnitID1=ysum\nBuffID1=Bsum\n"
					+ this.spell[1] + "\n[Adis]\ncode=Adis\nlevels=1\nRng1=2000\nArea1=600\nDataA1=50\nDataB1=5000\ntargs1=ground,air,organic,ward,enemy,friend,neutral\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 1000, 1000);
				game.place("Xh02", 1, 1500, 1000);
				game.game.getPlayer(0).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
				game.game.getPlayer(2).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
			}
			else if (step == CAST) {
				cast(game);
			}
			else if (step == ACT) {
				act(game);
			}
		}

		private void cast(final ContinuedGame game) {
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getTypeId().toString().equals("Xh01")) {
					game.command(unit.getPlayerIndex(),
							player -> player.issueImmediateOrder(unit.getHandleId(), ContinuedGame.ability(unit, "Aspl"), Integer.parseInt(this.spell[2]), false));
				}
			}
		}

		private void act(final ContinuedGame game) {
			final CUnit caster = game.unit("Xh01", 0, 0);
			final CUnit enemy = game.unit("Xh02", 1, 0);
			final List<CUnit> made = made(game);
			switch (this.act) {
			case CAST_AGAIN:
				cast(game);
				break;
			case GIVEN_AND_CAST_AGAIN:
				made.get(0).changeOwner(game.game, 2, true);
				cast(game);
				break;
			case CASTER_GIVEN_AND_CAST_AGAIN:
				caster.changeOwner(game.game, 2, true);
				cast(game);
				break;
			case CASTER_KILLED:
				caster.kill(game.game);
				break;
			case CASTER_REMOVED:
				game.game.removeUnit(caster);
				break;
			case UPGRADED:
				game.game.getPlayer(0).setTechResearchedByScript(game.game, War3ID.fromString("Rx01"), 1);
				break;
			case PLAIN_TYPE:
				made.get(0).setTypeId(game.game, War3ID.fromString("ypla"), true);
				break;
			case SUMMONED_TYPE:
				made.get(0).setTypeId(game.game, War3ID.fromString("ysty"), true);
				made.get(1).setTypeId(game.game, War3ID.fromString("ysty"), true);
				made.get(1).setTypeId(game.game, War3ID.fromString("ypla"), true);
				break;
			case KILLED_AS_PLAIN_TYPE:
				made.get(0).setTypeId(game.game, War3ID.fromString("ypla"), true);
				kill(game, enemy, made.get(0));
				break;
			case KILLED:
				kill(game, enemy, made.get(0));
				break;
			case DISPELLED:
				game.order(enemy, "Adis", OrderIds.dispel, made.get(0).getX(), made.get(0).getY(), false);
				break;
			default:
				break;
			}
		}

		private static void kill(final ContinuedGame game, final CUnit killer, final CUnit victim) {
			victim.setLife(game.game, 1);
			victim.damage(game.game, killer, new CGenericDamageFlags(true, false), CAttackType.CHAOS,
					CDamageType.UNIVERSAL, null, 1000);
		}
	}

	private static List<CUnit> made(final ContinuedGame game) {
		final List<CUnit> made = new ArrayList<>();
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().toString().startsWith("y") && !unit.isRemovedFromGame()) {
				made.add(unit);
			}
		}
		return made;
	}

	private static String look(final ContinuedGame game) {
		final StringBuilder text = new StringBuilder();
		for (final CUnit unit : made(game)) {
			text.append(' ').append(unit.getTypeId()).append(unit.getPlayerIndex()).append(unit.isDead() ? " dead" : " " + (int) unit.getLife())
					.append(unit.isUnitType(CUnitTypeJass.SUMMONED) ? "s" : "").append(',');
		}
		final CUnit enemy = game.unit("Xh02", 1, 0);
		return text + " gold "
				+ game.game.getPlayer(1).getGold() + " xp " + enemy.getHeroData().getXp() + " counts "
				+ game.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("ysum")) + "/" + game.game.getPlayer(2).getTechtreeUnlocked(War3ID.fromString("ysum"));
	}

	@Test
	void eachComesToItsEnd() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		for (final String[] spell : SPELLS) {
			for (final Act act : Act.values()) {
				final String name = spell[0] + ' ' + act;
				final ContinuedGame game = new ContinuedGame(new Scene(spell, act));
				game.playTo(ACT + 30);
				final String soon = expected(act, spell[0].equals("AOsf"));
				expected.append(name).append(soon).append('\n');
				found.append(name).append(look(game)).append('\n');
				game.playTo(END);
				if (!spell[0].equals("AHpx")) {
					// Its phoenix has no time to live here, and eats.
					assertEquals(0, game.game.getPlayer(0).getFoodUsed() + game.game.getPlayer(2).getFoodUsed(), name);
					expected.append(soon.replaceAll(" [0-9]+(s?),", " dead$1,").replaceAll("counts .*", "counts 0/0")).append('\n');
					found.append(look(game)).append('\n');
				}
				game.close();
			}
		}
		assertEquals(expected.toString(), found.toString());
	}

	@Test
	void aSaveChangesNothing() throws IOException {
		for (final String[] spell : SPELLS) {
			for (final Act act : Act.values()) {
				assertEquals("", ContinuedGame.differencesSavedAt(new Scene(spell, act), END, CAST + 3, ACT - 1, ACT + 1, ACT + 8, 330), spell[0] + " " + act);
			}
		}
	}
}
