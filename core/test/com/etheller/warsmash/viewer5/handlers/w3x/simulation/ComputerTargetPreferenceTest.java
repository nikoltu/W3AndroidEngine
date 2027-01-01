package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/** What a computer player's unit minds between equal enemies. */
class ComputerTargetPreferenceTest {
	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CUnit chooser;
	private CUnit near;
	private CUnit far;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.chooser = footman(CUnitTargetChoiceTest.OWN, 0);
		this.near = footman(CUnitTargetChoiceTest.ENEMY, 100);
		this.far = footman(CUnitTargetChoiceTest.ENEMY, 300);
	}

	private CUnit footman(final int owner, final float distance) {
		return this.world.unitAt(owner, 2000 + distance, owner == CUnitTargetChoiceTest.OWN ? 2000 : 2001,
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(90, java.util.EnumSet.of(
						com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND)),
				true);
	}

	private void computer() {
		this.world.game.getPlayer(CUnitTargetChoiceTest.OWN).setController(CMapControl.COMPUTER);
	}

	private CUnit taken() {
		assertTrue(this.chooser.autoAcquireAttackTargets(this.world.game, false));
		return this.chooser.getCurrentBehavior().visit(BehaviorTargetUnitVisitor.INSTANCE);
	}

	private void ensnare(final CUnit unit) {
		unit.getAbilities().add(TestObjects.allocate(CBuffEnsnare.class));
	}

	private void poisonous(final CUnit unit) {
		final CAbility poison = TestObjects.allocate(CAbilityAttack.class);
		TestObjects.set(poison, "code", War3ID.fromString("Aspo"));
		unit.getAbilities().add(poison);
	}

	private void poison(final CUnit unit) {
		final CAbility source = TestObjects.allocate(CAbilityAttack.class);
		TestObjects.set(source, "code", War3ID.fromString("Aspo"));
		unit.getAbilities().add(new CBuffStun(9000, War3ID.fromString("Bpoi"), 10) {
			@Override
			public CAbility getSourceAbility() {
				return source;
			}
		});
	}

	@Test
	void aComputersUnitTakesTheOneNotEnsnaredThoughFarther() {
		computer();
		ensnare(this.near);
		assertSame(this.far, taken());
	}

	@Test
	void aPersonsUnitTakesTheNearerOneEnsnaredOrNot() {
		ensnare(this.near);
		assertSame(this.near, taken());
	}

	@Test
	void aComputersPoisonerTakesTheOneNotYetPoisoned() {
		computer();
		poisonous(this.chooser);
		poison(this.near);
		assertSame(this.far, taken());
	}

	@Test
	void aComputersUnitWithoutPoisonTakesTheNearerPoisonedOne() {
		computer();
		poison(this.near);
		assertSame(this.near, taken());
	}

	private enum Kind {
		FOOTMAN(420, 270), PRIEST(290, 270), PALADIN(650, 270), SORCERESS(325, 270), ELEMENTAL(525, 220), KODO(1000, 220),
		FARM(500, 0), TOWER(500, 0);

		private final int life;
		private final int speed;

		Kind(final int life, final int speed) {
			this.life = life;
			this.speed = speed;
		}
	}

	/** Where the two targets stand from the looker, on either axis. */
	private boolean across;
	private boolean pausedTargets = true;

	private CUnit target(final Kind kind, final float distance, final float life, final float speed) {
		final boolean building = kind.speed == 0;
		final java.util.EnumSet<com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType> ground = java.util.EnumSet
				.of(com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND);
		final CUnit unit = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, 2000 + (this.across ? 0 : distance),
				2000 + (this.across ? distance : 0),
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.GROUND,
				kind == Kind.FARM ? null : CUnitTargetChoiceTest.weapon(kind == Kind.TOWER ? 700 : 90, ground), !building);
		if (building) {
			unit.setStructure(true);
		}
		unit.setMaximumLife(kind.life);
		unit.setLife(this.world.game, life == 0 ? kind.life : life);
		if (!building) {
			unit.setSpeed(speed == 0 ? kind.speed : speed);
		}
		if (this.pausedTargets) {
			unit.setPaused(true, this.world.game);
		}
		return unit;
	}

	private void takes(final boolean far, final boolean computer, final float lookerSpeed, final Kind near,
			final float nearLife, final Kind other, final float farLife, final float farSpeed) throws IOException {
		for (int axis = 0; axis < 2; axis++) {
			this.across = axis == 1;
			this.world.setUp();
			this.chooser = footman(CUnitTargetChoiceTest.OWN, 0);
			this.chooser.setSpeed(lookerSpeed);
			if (computer) {
				computer();
			}
			final CUnit first = target(near, 210, nearLife, 0);
			final CUnit second = target(other, 310, farLife, farSpeed);
			assertSame(far ? second : first, taken(), near + " or " + other + " on axis " + axis);
		}
	}

	private void computerTakes(final boolean far, final Kind near, final float nearLife, final Kind other,
			final float farLife, final float farSpeed) throws IOException {
		takes(far, true, 270, near, nearLife, other, farLife, farSpeed);
	}

	@Test
	void aComputersUnitTakesTheOneWithLittleLifeLeft() throws IOException {
		computerTakes(true, Kind.FOOTMAN, 0, Kind.FOOTMAN, 60, 0);
		computerTakes(true, Kind.FOOTMAN, 0, Kind.FOOTMAN, 290, 0);
		computerTakes(false, Kind.FOOTMAN, 0, Kind.FOOTMAN, 310, 0);
		computerTakes(true, Kind.FOOTMAN, 150, Kind.FOOTMAN, 60, 0);
		computerTakes(true, Kind.FOOTMAN, 250, Kind.FOOTMAN, 150, 0);
		computerTakes(false, Kind.FOOTMAN, 250, Kind.PRIEST, 0, 0);
		computerTakes(true, Kind.FOOTMAN, 0, Kind.PRIEST, 0, 0);
		computerTakes(false, Kind.FOOTMAN, 0, Kind.SORCERESS, 0, 0);
		computerTakes(true, Kind.FOOTMAN, 0, Kind.FARM, 60, 0);
		computerTakes(false, Kind.FOOTMAN, 0, Kind.PALADIN, 0, 0);
		computerTakes(false, Kind.PALADIN, 0, Kind.FOOTMAN, 0, 0);
	}

	@Test
	void aComputersUnitTakesTheSlowerOne() throws IOException {
		computerTakes(true, Kind.FOOTMAN, 0, Kind.FOOTMAN, 0, 200);
		computerTakes(false, Kind.FOOTMAN, 0, Kind.FOOTMAN, 0, 300);
		computerTakes(true, Kind.FOOTMAN, 0, Kind.ELEMENTAL, 0, 0);
		takes(false, true, 200, Kind.FOOTMAN, 0, Kind.ELEMENTAL, 0, 0);
		computerTakes(false, Kind.FOOTMAN, 250, Kind.KODO, 0, 0);
		this.pausedTargets = false;
		computerTakes(true, Kind.FOOTMAN, 0, Kind.FOOTMAN, 0, 200);
	}

	@Test
	void aFighterComesBeforeAHurtUnitThatIsPaused() throws IOException {
		for (int axis = 0; axis < 2; axis++) {
			this.across = axis == 1;
			this.world.setUp();
			this.chooser = footman(CUnitTargetChoiceTest.OWN, 0);
			computer();
			this.pausedTargets = false;
			final CUnit fighter = target(Kind.FOOTMAN, 210, 0, 0);
			this.pausedTargets = true;
			target(Kind.FOOTMAN, 310, 60, 0);
			assertSame(fighter, taken());
		}
	}

	@Test
	void aPausedTowerComesBeforeABuildingWithoutAWeapon() throws IOException {
		computerTakes(true, Kind.FARM, 0, Kind.TOWER, 0, 0);
		takes(true, false, 270, Kind.FARM, 0, Kind.TOWER, 0, 0);
	}

	@Test
	void aPersonsUnitMindsNeitherLifeNorSpeed() throws IOException {
		takes(false, false, 270, Kind.FOOTMAN, 0, Kind.FOOTMAN, 60, 0);
		takes(false, false, 270, Kind.FOOTMAN, 0, Kind.PRIEST, 0, 0);
		takes(false, false, 270, Kind.FOOTMAN, 0, Kind.FOOTMAN, 0, 200);
		takes(false, false, 270, Kind.FOOTMAN, 0, Kind.PALADIN, 0, 0);
	}
}
