package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** An ethereal unit cannot attack: neither the order it was on nor a fight of its own goes on. */
class BanishedFighterTest extends LifeWorld {
	private static final class Banish extends World {
		Banish() {
			super(List.of("AHbn"), 4);
		}

		@Override
		String units() {
			return super.units().replace("acquire=0", "acquire=500");
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			text.append("DataA1=0\nDataB1=0\n");
		}
	}

	@Test
	void aFighterDoesNotStrikeWhileItIsBanished() throws IOException {
		for (final boolean ordered : new boolean[] { true, false }) {
			newWorld(new Banish());
			final CUnit fighter = this.world.place("x001", 0, 500, 500);
			final CUnit enemy = this.world.place("x001", 1, 560, 500);
			final CUnit caster = this.world.place("Xh01", 1, 400, 700);
			final CAbility banish = add(caster, War3ID.fromString("AHbn"));
			if (ordered) {
				fighter.order(this.world.game, new COrderTargetWidget(0, fighter.getFirstAbilityOfType(CAbilityAttack.class).getHandleId(),
						OrderIds.attack, enemy.getHandleId(), false), false);
			}
			steps(30);
			assertTrue(enemy.getLife() < enemy.getMaximumLife(), "fights");
			cast(caster, banish, fighter);
			int banished = 0;
			int struck = 0;
			int after = 0;
			for (int step = 0; step < 200; step++) {
				final float life = enemy.getLife();
				steps(1);
				final boolean hit = enemy.getLife() < (life - 2);
				if (fighter.isUnitType(CUnitTypeJass.ETHEREAL)) {
					banished++;
					struck += hit ? 1 : 0;
				}
				else if (banished > 0) {
					after += hit ? 1 : 0;
				}
			}
			assertTrue(banished > 40, "banished for " + banished);
			assertEquals(0, struck, "strikes while banished, ordered " + ordered);
			assertTrue(after > 1, "takes up a fight again, ordered " + ordered);
		}
	}
}
