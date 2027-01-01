package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** Whose kill it is when what lies on a unit takes the last of its life, whatever has become of who put it there. */
class KillsOverTimeTest extends LifeWorld {
	private enum Turn {
		NONE, CASTER_DIES, CASTER_IS_REMOVED, CASTER_CHANGES_OWNER, ASLEEP, INVULNERABLE, BECOMES_ALLY
	}

	private static final List<String> IDS = List.of("ACbf", "AEer", "AEsh", "AHbz", "AHfs", "ANab", "ANdo", "ANpa", "ANrf", "ANso", "Abof", "Aliq", "Apoi", "Apxf",
			"Aspo", "Auhf", "Aven");

	private static final class Kills extends World {
		Kills(final List<String> ids) {
			super(with(ids, "AUsl"), 8);
		}

		private static List<String> with(final List<String> ids, final String more) {
			final List<String> all = new ArrayList<>(ids);
			all.add(more);
			return all;
		}

		@Override
		String units() {
			return super.units().replace("[x002]\n", "[x002]\nbountyplus=10\n");
		}

		/** Poison takes the last of the life only with this bit. */
		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			if (List.of("Apoi", "Aspo", "Aven", "ANpa").contains(code)) {
				text.append("DataD1=8\nDataD2=8\n");
			}
		}

		@Override
		String misc() {
			return new AttackInItsEventsTest.Fight().misc();
		}
	}

	private String play(final Kills told, final String id, final Turn turn) throws IOException {
		newWorld(told);
		final CUnit caster = this.world.place("Xh01", 0, 600, 600);
		final CUnit other = this.world.place("Xh01", 0, 600, 1000);
		final CUnit victim = this.world.place("x002", 1, 750, 600);
		this.world.game.getPlayer(1).setPlayerState(this.world.game, CPlayerState.GIVES_BOUNTY, 1);
		final CAbility ability = add(caster, War3ID.fromString(id));
		if (!cast(caster, ability, victim)) {
			caster.order(this.world.game, OrderIds.attack, victim);
		}
		for (int i = 0; (i < 40) && buffs(victim).isEmpty(); i++) {
			steps(1);
		}
		caster.order(this.world.game, OrderIds.stop, null);
		caster.pauseByScript(true, this.world.game);
		other.pauseByScript(true, this.world.game);
		steps(20);
		steps(3);
		if (buffs(victim).isEmpty()) {
			clear("");
			return "no buff";
		}
		float life = victim.getLife();
		int ticks = 0;
		boolean slept = false;
		final int[] gold = { this.world.game.getPlayer(0).getGold(), this.world.game.getPlayer(2).getGold() };
		final int xp = other.getHeroData().getXp();
		final int casterXp = caster.getHeroData().getXp();
		switch (turn) {
		case CASTER_DIES:
			caster.kill(this.world.game);
			break;
		case CASTER_IS_REMOVED:
			this.world.game.removeUnit(caster);
			break;
		case CASTER_CHANGES_OWNER:
			caster.setPlayerIndex(this.world.game, 2, true);
			break;
		case ASLEEP:
			final CUnit sleeper = this.world.place("Xh01", 0, 900, 900);
			cast(sleeper, add(sleeper, War3ID.fromString("AUsl")), victim);
			for (int i = 0; (i < 30) && !victim.isUnitType(CUnitTypeJass.SLEEPING); i++) {
				victim.setLife(this.world.game, 6000);
				steps(1);
			}
			slept = victim.isUnitType(CUnitTypeJass.SLEEPING);
			break;
		case INVULNERABLE:
			victim.setInvulnerable(this.world.game, true);
			break;
		case BECOMES_ALLY:
			this.world.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
			this.world.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
			break;
		default:
			break;
		}
		final StringBuilder text = new StringBuilder();
		victim.setLife(this.world.game, 100);
		life = 100;
		for (int i = 0; (i < 140) && !victim.isDead(); i++) {
			steps(1);
			if (victim.getLife() < life) {
				ticks++;
				if (slept) {
					text.append(victim.isUnitType(CUnitTypeJass.SLEEPING) ? "sleeps on " : "wakes ");
					slept = false;
				}
				if (ticks == 1) {
					victim.setLife(this.world.game, Math.min(victim.getLife(), 0.5f));
				}
			}
			life = victim.getLife();
		}
		text.append("ticks ").append(ticks).append(victim.isDead() ? " dead gold " : " lives ").append(this.world.game.getPlayer(0).getGold() - gold[0]).append('/')
				.append(this.world.game.getPlayer(2).getGold() - gold[1]).append(" xp ").append(caster.getHeroData().getXp() - casterXp).append('+')
				.append(other.getHeroData().getXp() - xp);
		this.world.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, false);
		this.world.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, false);
		clear("");
		steps(20);
		return text.toString();
	}

	private static String expected(final Turn turn) {
		switch (turn) {
		case CASTER_DIES:
		case CASTER_IS_REMOVED:
			return "ticks 2 dead gold 10/0 xp 0+40";
		case CASTER_CHANGES_OWNER:
			return "ticks 2 dead gold 0/10 xp 40+0";
		case ASLEEP:
			// the one that put it to sleep has its share
			return "wakes ticks 2 dead gold 10/0 xp 13+13";
		case INVULNERABLE:
			return "ticks 0 lives 0/0 xp 0+0";
		case BECOMES_ALLY:
			return "ticks 2 dead gold 0/0 xp 0+0";
		default:
			return "ticks 2 dead gold 10/0 xp 20+20";
		}
	}

	@Test
	void theOwnerOfTheCasterHasTheKillWhateverHasBecomeOfTheCaster() throws IOException {
		final Kills told = new Kills(IDS);
		final StringBuilder text = new StringBuilder();
		for (final String id : IDS) {
			for (final Turn turn : Turn.values()) {
				final String is = play(told, id, turn);
				if (!is.equals(expected(turn))) {
					text.append(id).append(' ').append(turn).append(": ").append(is).append('\n');
				}
			}
		}
		assertEquals("", text.toString());
	}
}
