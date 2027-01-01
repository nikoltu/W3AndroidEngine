package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** When units turn invisible and are seen again, as the natives tell it to a script. */
class InvisibilityTimingTest {
	private static final int VIEWER = 0;
	private static final int OWNER = 1;
	private static final int OTHER = 2;
	private static final int SECOND = ScriptedGame.SECOND;
	private static final int FADE = 2 * SECOND;
	private static final String PLAIN = "x001";
	private static final String GHOST = "x002";
	private static final String HIDER = "x003";
	private static final String WARD = "x004";
	private static final int PERMANENT_INVISIBILITY = War3ID.fromString("Apiv").getValue();
	/** More steps than two fog updates are apart. */
	private static final int UPDATED = 10;
	private static final float X = 1500;
	private static final float Y = 1500;

	private ScriptedGame scripted;
	private CSimulation game;

	@BeforeEach
	void begin() throws IOException {
		final String peaceful = String.join("\n", ScriptedGame.FIGHTER, "acquire=0", "HP=9000", "sight=1400", "nsight=1400");
		this.scripted = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", peaceful, "[x002]", peaceful, "abilList=Agho", "[x003]", peaceful, "weapsOn=0", "abilList=Ashm",
						"[x004]", peaceful, "weapsOn=0", "spd=0", "abilList=Adet")
				.abilities("[Apiv]", "code=Apiv", "levels=1", "Dur1=2", "HeroDur1=2", "BuffID1=Bpiv", //
						"[Agho]", "code=Agho", "levels=1", "BuffID1=Bgho", //
						"[Ashm]", "code=Ashm", "levels=1", "DataA1=1.5", "DataB1=1.5", "DataC1=0", "DataD1=1", "BuffID1=Bshm", //
						"[Adet]", "code=Adet", "levels=1", "Rng1=900", "DataA1=3")
				.script("native UnitAddAbility takes unit u, integer a returns boolean",
						"native UnitRemoveAbility takes unit u, integer a returns boolean",
						"native IsUnitInvisible takes unit u, player p returns boolean",
						"native IsUnitDetected takes unit u, player p returns boolean",
						"native IsUnitVisible takes unit u, player p returns boolean"));
		this.game = this.scripted.simulation;
		this.scripted.playTo(1);
		this.scripted.unit(PLAIN, VIEWER, X, Y + 300);
		this.scripted.step(UPDATED);
	}

	@AfterEach
	void end() {
		this.scripted.close();
	}

	private boolean is(final String nativeName, final CUnit unit, final int player) {
		return this.scripted.call(nativeName, unit, this.game.getPlayer(player)).visit(BooleanJassValueVisitor.getInstance());
	}

	/** Visible, invisible and detected, each by its letter. */
	private String seen(final CUnit unit, final int player) {
		return (is("IsUnitVisible", unit, player) ? "V" : "") + (is("IsUnitInvisible", unit, player) ? "I" : "")
				+ (is("IsUnitDetected", unit, player) ? "D" : "");
	}

	private int stepsUntilHidden(final CUnit unit) {
		for (int step = 0; step <= (10 * SECOND); step++) {
			if (!seen(unit, VIEWER).equals("V")) {
				assertEquals("I", seen(unit, VIEWER));
				return step;
			}
			this.scripted.step(1);
		}
		throw new AssertionError("still seen");
	}

	private void makeInvisible(final CUnit unit) {
		assertTrue(this.scripted.call("UnitAddAbility", unit, PERMANENT_INVISIBILITY).visit(BooleanJassValueVisitor.getInstance()));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, SECOND })
	void aUnitGivenPermanentInvisibilityFadesInTwoSeconds(final int age) {
		final CUnit unit = this.scripted.unit(PLAIN, OWNER, X, Y);
		this.scripted.step(age);
		makeInvisible(unit);
		assertEquals(FADE, stepsUntilHidden(unit), 1);
	}

	@Test
	void aWalkingUnitFadesInTheSameTime() {
		final CUnit unit = this.scripted.unit(PLAIN, OWNER, X, Y);
		this.scripted.step(1);
		makeInvisible(unit);
		assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(X + 900, Y)));
		assertEquals(FADE, stepsUntilHidden(unit), 1);
		assertSame(unit.getMoveBehavior(), unit.getCurrentBehavior());
		assertTrue(unit.getX() > (X + 300), "it walked all the time");
		this.scripted.step(5);
		assertEquals("I", seen(unit, VIEWER));
	}

	@Test
	void aUnitThatLosesPermanentInvisibilityIsSeenAtOnce() {
		final CUnit unit = this.scripted.unit(PLAIN, OWNER, X, Y);
		makeInvisible(unit);
		this.scripted.step(3 * SECOND);
		assertEquals("I", seen(unit, VIEWER));
		this.scripted.call("UnitRemoveAbility", unit, PERMANENT_INVISIBILITY);
		assertEquals("V", seen(unit, VIEWER));
		this.scripted.step(FADE + SECOND);
		assertEquals("V", seen(unit, VIEWER));
	}

	@Test
	void aGhostIsNeverSeen() {
		final CUnit unit = this.scripted.unit(GHOST, OWNER, X, Y);
		for (int step = 0; step < (3 * SECOND); step++) {
			assertEquals("I", seen(unit, VIEWER), "step " + step);
			this.scripted.step(1);
		}
	}

	/** Its enemy strikes back. */
	@Test
	void aFightingUnitIsSeenUntilTheFightIsOver() {
		final CUnit unit = this.scripted.unit(PLAIN, OWNER, X, Y);
		final CUnit enemy = this.scripted.unit(PLAIN, OTHER, X + 100, Y);
		makeInvisible(unit);
		this.scripted.step(FADE + 1);
		assertEquals("I", seen(unit, VIEWER));
		assertTrue(unit.order(this.game, OrderIds.attack, enemy));
		this.scripted.step(1);
		for (int step = 0; step < (10 * SECOND); step++) {
			assertEquals("V", seen(unit, VIEWER), "step " + step);
			this.scripted.step(1);
		}
		assertTrue(enemy.getLife() < 8950, "it strikes");
		assertTrue(unit.getLife() < 8950, "it is struck");
		enemy.kill(this.game);
		assertTrue(stepsUntilHidden(unit) <= FADE);
	}

	@Test
	void aWardShowsAMeldedEnemyToItsOwnerWhileItStands() {
		this.scripted.unit(PLAIN, OTHER, X, Y - 300);
		final CUnit hidden = this.scripted.unit(HIDER, OWNER, X, Y);
		this.scripted.step(3 * SECOND);
		for (int time = 0; time < 2; time++) {
			assertEquals("I", seen(hidden, VIEWER), "before ward " + time);
			final CUnit ward = this.scripted.unit(WARD, VIEWER, X + 100, Y + 100);
			this.scripted.step(UPDATED);
			assertEquals("VD", seen(hidden, VIEWER), "ward " + time);
			assertEquals("I", seen(hidden, OTHER), "ward " + time);
			this.game.removeUnit(ward);
			this.scripted.step(UPDATED);
			assertEquals("I", seen(hidden, VIEWER), "after ward " + time);
		}
	}
}
