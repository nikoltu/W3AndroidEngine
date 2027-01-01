package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;

/** Several Channel abilities on one unit, each with its own options, as custom maps build their spells. */
class ChannelOptionsTest {
	private static final int SECOND = ScriptedGame.SECOND;
	private static final int LEVELS = 30;
	private static final String NO_TARGET = "x0c0";
	private static final String AT_UNIT = "x0c1";
	private static final String AT_POINT = "x0c2";
	private static final String AT_EITHER = "x0c3";
	private static final String SAME_ORDER = "x0c4";
	private static final String LOCKING = "x0c5";
	private static final String[] ALL = { NO_TARGET, AT_UNIT, AT_POINT, AT_EITHER, SAME_ORDER, LOCKING };

	private ScriptedGame game;
	private CUnit caster;
	private CUnit foe;

	private static void channel(final List<String> lines, final String id, final int target, final int options,
			final boolean disables, final String order) {
		lines.addAll(List.of("[" + id + "]", "code=ANcl", "levels=" + LEVELS, "checkDep=0"));
		for (int level = 1; level <= LEVELS; level++) {
			lines.addAll(List.of("DataA" + level + "=" + (disables ? 2 : 0), "DataB" + level + "=" + target,
					"DataC" + level + "=" + options, "DataD" + level + "=0", "DataE" + level + "=" + (disables ? 1 : 0),
					"DataF" + level + "=" + order, "Cost" + level + "=" + level, "Cool" + level + "=0",
					"Rng" + level + "=900", "targs" + level + "=ground,enemy"));
		}
	}

	private void start() throws IOException {
		final List<String> abilities = new ArrayList<>();
		channel(abilities, NO_TARGET, 0, 1, false, "channel");
		channel(abilities, AT_UNIT, 1, 1, false, "acidbomb");
		channel(abilities, AT_POINT, 2, 1, false, "blizzard");
		channel(abilities, AT_EITHER, 3, 1, false, "ward");
		channel(abilities, SAME_ORDER, 0, 1, false, "channel");
		channel(abilities, LOCKING, 0, 1, true, "berserk");
		this.game = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", //
						"[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "castpt=0", "castbsw=0", "manaN=1000",
						"mana0=1000", "abilList=" + String.join(",", ALL)) //
				.abilities(abilities.toArray(new String[0])) //
				.script("native SetUnitAbilityLevel takes unit u, integer a, integer l returns integer",
						"native GetUnitAbilityLevel takes unit u, integer a returns integer",
						"native UnitAddAbility takes unit u, integer a returns boolean",
						"native UnitRemoveAbility takes unit u, integer a returns boolean",
						"native IssueImmediateOrder takes unit u, string order returns boolean"));
		this.game.playTo(1);
		this.caster = this.game.unit("x002", 0, 1000, 1000);
		this.foe = this.game.unit("x001", 1, 1200, 1000);
		this.game.step(2);
	}

	private CAbility ability(final String id) {
		return this.caster.getAbilityByRawcode(War3ID.fromString(id));
	}

	private int setLevel(final String id, final int level) {
		return this.game.call("SetUnitAbilityLevel", this.caster, War3ID.fromString(id).getValue(), level)
				.visit(IntegerJassValueVisitor.getInstance());
	}

	/** The mana a click on the button takes: it tells which ability was cast and at which level. */
	private float click(final String id, final String order, final Object target) {
		final float before = this.caster.getMana();
		final int handle = ability(id).getHandleId();
		final int orderId = OrderIdUtils.getOrderId(order);
		this.caster.order(this.game.simulation, target == null ? new COrderNoTarget(0, handle, orderId, false)
				: target instanceof CUnit
						? new COrderTargetWidget(0, handle, orderId, ((CUnit) target).getHandleId(), false)
						: new COrderTargetPoint(0, handle, orderId, (AbilityPointTarget) target, false),
				false);
		this.game.step(3);
		return Math.round(before - this.caster.getMana());
	}

	private boolean order(final String order) {
		return this.game.call("IssueImmediateOrder", this.caster, StringJassValue.of(order))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void eachIsCastAtItsOwnKindOfTargetAndLevel() throws IOException {
		start();
		try {
			final AbilityPointTarget point = new AbilityPointTarget(1100, 1100);
			for (final int level : new int[] { 1, 4, 17, LEVELS }) {
				for (int i = 0; i < ALL.length; i++) {
					assertEquals(level, setLevel(ALL[i], level));
				}
				assertEquals(level, click(NO_TARGET, "channel", null));
				assertEquals(level, click(AT_UNIT, "acidbomb", this.foe));
				assertEquals(0, click(AT_UNIT, "acidbomb", point));
				assertEquals(level, click(AT_POINT, "blizzard", point));
				assertEquals(level, click(AT_EITHER, "ward", point));
				assertEquals(level, click(AT_EITHER, "ward", this.foe));
			}
			assertEquals(LEVELS, setLevel(NO_TARGET, LEVELS + 5), "past the last level");
			assertEquals(LEVELS, click(NO_TARGET, "channel", null));
		}
		finally {
			this.game.close();
		}
	}

	@Test
	void ofTwoWithOneOrderTheButtonCastsItsOwnAndAScriptOnlyOne() throws IOException {
		start();
		try {
			setLevel(NO_TARGET, 2);
			setLevel(SAME_ORDER, 7);
			assertEquals(2, click(NO_TARGET, "channel", null));
			assertEquals(7, click(SAME_ORDER, "channel", null));
			final float before = this.caster.getMana();
			assertTrue(order("channel"));
			this.game.step(3);
			final int cost = Math.round(before - this.caster.getMana());
			assertTrue((cost == 2) || (cost == 7), "cost " + cost);
			this.game.call("UnitRemoveAbility", this.caster, War3ID.fromString(NO_TARGET).getValue());
			assertEquals(7, click(SAME_ORDER, "channel", null));
		}
		finally {
			this.game.close();
		}
	}

	@Test
	void whatIsAddedOrRaisedWhileTheOthersAreLockedWorksAfterwards() throws IOException {
		start();
		try {
			this.game.call("UnitRemoveAbility", this.caster, War3ID.fromString(SAME_ORDER).getValue());
			click(LOCKING, "berserk", null);
			assertTrue(ability(NO_TARGET).isDisabled());
			assertFalse(order("channel"));
			setLevel(NO_TARGET, 9);
			setLevel(LOCKING, 9);
			assertTrue(ability(NO_TARGET).isDisabled(), "a new level does not unlock it");
			this.game.call("UnitAddAbility", this.caster, War3ID.fromString(SAME_ORDER).getValue());
			this.game.step(3 * SECOND);
			assertEquals(9, click(NO_TARGET, "channel", null));
			assertEquals(1, click(SAME_ORDER, "channel", null));
			assertEquals(9, click(LOCKING, "berserk", null));
			this.game.step(3 * SECOND);
			assertFalse(ability(NO_TARGET).isDisabled());
		}
		finally {
			this.game.close();
		}
	}
}
