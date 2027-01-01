package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** The order is refused wherever the cast would drop the target. */
class MindRotTargetsTest {
	@Test
	void theOrderIsTakenWhereTheCastWorks() throws IOException {
		assertEquals("plain: taken, cast; immune: refused; friend: taken, cast", play(""));
		assertEquals("plain: taken, cast; immune: refused; friend: refused", play("targs1=ground,enemy"));
	}

	private static String play(final String targets) throws IOException {
		final SpellStage stage = new SpellStage("Amim");
		stage.ability("ANmr", "ANmr", "Rng1=600", "Cost1=10", "Cool1=0", "DataA1=2", "BuffID1=BNmr", targets);
		stage.unitType("t0ca", "regenHP=0", "weapsOn=0", "castpt=0", "castbsw=0", "propWin=180", "abilList=ANmr");
		stage.unitType("t0im", "regenHP=0", "weapsOn=0", "abilList=Amim");
		stage.unitType("t0no", "regenHP=0", "weapsOn=0");
		stage.start();
		try {
			final String[] names = { "plain", "immune", "friend" };
			final CUnit[] casters = new CUnit[names.length];
			final CUnit[] targetUnits = { stage.place("t0no", 1, 1300, 1000), stage.place("t0im", 1, 1300, 2000),
					stage.place("t0no", 0, 1300, 3000) };
			final boolean[] taken = new boolean[names.length];
			for (int i = 0; i < names.length; i++) {
				casters[i] = stage.place("t0ca", 0, 1000, 1000 + (i * 1000));
			}
			stage.play(2);
			for (int i = 0; i < names.length; i++) {
				final BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver
						.getInstance();
				BehaviorSpells.ability(casters[i], "ANmr").checkCanTarget(stage.game.game, casters[i], 0, OrderIds.mindrot,
						false, targetUnits[i], receiver.reset());
				taken[i] = receiver.isTargetable();
				stage.order(casters[i], "ANmr", OrderIds.mindrot, targetUnits[i]);
			}
			stage.play(20);
			final StringBuilder told = new StringBuilder();
			for (int i = 0; i < names.length; i++) {
				told.append(i == 0 ? "" : "; ").append(names[i]).append(taken[i] ? ": taken" : ": refused");
				if (stage.steps(casters[i], SpellStage.EFFECT).size() == 1) {
					told.append(", cast");
				}
			}
			return told.toString();
		}
		finally {
			stage.game.close();
		}
	}
}
