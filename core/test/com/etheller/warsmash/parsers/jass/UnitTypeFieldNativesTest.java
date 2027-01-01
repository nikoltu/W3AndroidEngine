package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The fields of a unit's type a script gives to one unit. */
class UnitTypeFieldNativesTest {
	private final NativeTestWorld world = new NativeTestWorld();
	private final CUnit unit = unit();
	private final CUnit other = unit();

	UnitTypeFieldNativesTest() throws Exception {
	}

	private CUnit unit() {
		return this.world.game.createUnit(War3ID.fromString("x001"), 0, 500, 500, 0);
	}

	private JassValue call(final String name, final CUnit unit, final String field, final JassValue... value) {
		final JassValue[] arguments = new JassValue[2 + value.length];
		arguments[0] = new HandleJassValue(null, unit);
		arguments[1] = new HandleJassValue(null, new ConvertedConstant("unitfield", War3ID.fromString(field).getValue()));
		System.arraycopy(value, 0, arguments, 2, value.length);
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.world.program.getGlobalScope(), null);
	}

	private int integer(final CUnit unit, final String field) {
		return call("BlzGetUnitIntegerField", unit, field).visit(IntegerJassValueVisitor.getInstance());
	}

	private boolean set(final String field, final int value) {
		return call("BlzSetUnitIntegerField", this.unit, field, IntegerJassValue.of(value))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void wholeNumbersAreReadBackAndBelongToTheOneUnit() {
		for (final String field : new String[] { "ubba", "ubdi", "ubsi", "ulba", "ulbd", "ulbs" }) {
			for (final int value : new int[] { 7, 0, -3, Integer.MAX_VALUE }) {
				final int before = integer(this.other, field);
				assertEquals(true, set(field, value), field);
				assertEquals(value, integer(this.unit, field), field);
				assertEquals(before, integer(this.other, field), field);
			}
		}
		assertEquals(Integer.MAX_VALUE, this.unit.getGoldBountyAwardedBase());
		assertEquals(Integer.MAX_VALUE, this.unit.getLumberBountyAwardedSides());
	}

	@Test
	void regenerationAndArmorAreTheValuesOfCommonJ() {
		assertEquals(1, integer(this.unit, "uhrt"));
		set("uhrt", 4);
		assertEquals(CRegenType.NIGHT, this.unit.getLifeRegenType());
		set("uarm", 5);
		assertEquals("Stone", this.unit.getArmorType());
		assertEquals(5, integer(this.unit, "uarm"));
		for (final int unknown : new int[] { -1, 6, 1000 }) {
			assertEquals(false, set("uhrt", unknown));
			assertEquals(false, set("uarm", unknown));
		}
		assertEquals(CRegenType.NIGHT, this.unit.getLifeRegenType());
		assertEquals("Stone", this.unit.getArmorType());
	}

	@Test
	void realsAreReadBack() {
		for (final String field : new String[] { "udtm", "uamn", "ucpt", "ucbs" }) {
			assertEquals(true, call("BlzSetUnitRealField", this.unit, field, RealJassValue.of(2.5f))
					.visit(BooleanJassValueVisitor.getInstance()));
			assertEquals(2.5f, call("BlzGetUnitRealField", this.unit, field)
					.visit(RealJassValueVisitor.getInstance()).floatValue());
		}
		assertEquals(2.5f, this.unit.getDeathTime());
		assertEquals(2.5f, this.unit.getMinimumAttackRange());
	}

	private void walk() {
		final float x = this.unit.getX();
		this.unit.order(this.world.game, OrderIds.move, new AbilityPointTarget(x + 200, this.unit.getY()));
		for (int i = 0; i < 10; i++) {
			this.world.game.update();
		}
		assertTrue(this.unit.getX() > x);
	}

	@Test
	void theMovementTypeChangesHowTheOneUnitMoves() {
		assertEquals(1, integer(this.unit, "umvt"));
		assertEquals(true, set("umvt", 2));
		walk();
		assertEquals(MovementType.FLY, this.unit.getMovementType());
		assertEquals(MovementType.FOOT, this.other.getMovementType());
		assertEquals(true, set("umvt", 3));
		walk();
		assertEquals(3, integer(this.unit, "umvt"));
		assertEquals(MovementType.FLY, this.unit.getMovementType());
	}

	@Test
	void theTargetsOfAWeaponKeepWhatHasNoFlag() {
		final CUnitAttack weapon = this.unit.getUnitSpecificAttacks().get(0);
		final EnumSet<CTargetType> before = EnumSet.of(CTargetType.GROUND, CTargetType.TREE, CTargetType.ENEMIES,
				CTargetType.NONSAPPER);
		weapon.setTargetsAllowed(before);
		assertEquals(true, call("BlzSetUnitWeaponIntegerField", this.unit, "ua1g", IntegerJassValue.of(0),
				IntegerJassValue.of(1 + 4 + 128 + 512 + 1024)).visit(BooleanJassValueVisitor.getInstance()));
		assertEquals(EnumSet.of(CTargetType.NONE, CTargetType.AIR, CTargetType.WALL, CTargetType.DECORATION,
				CTargetType.BRIDGE, CTargetType.ENEMIES, CTargetType.NONSAPPER), weapon.getTargetsAllowed());
		assertEquals(EnumSet.of(CTargetType.GROUND, CTargetType.TREE, CTargetType.ENEMIES, CTargetType.NONSAPPER),
				before);
	}

	private static final EnumSet<CTargetType> NEAR = EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE,
			CTargetType.ENEMIES);

	private static CUnitAttack[] attacksThatHurtMore() {
		final EnumSet<CTargetType> allowed = EnumSet.of(CTargetType.GROUND);
		final EnumSet<SecondaryTag> tags = EnumSet.noneOf(SecondaryTag.class);
		final CUnitAttackMissileLine line = new CUnitAttackMissileLine(0, 0, CAttackType.NORMAL, 1, 1, 1, 1, 0, 100, 0,
				true, allowed, "", CWeaponType.MLINE, tags, 0, "", false, 900, 100, 50, false);
		line.setSpill(0, NEAR);
		return new CUnitAttack[] {
				new CUnitAttackMissileSplash(0, 0, CAttackType.NORMAL, 1, 1, 1, 1, 0, 100, 0, true, allowed, "",
						CWeaponType.MSPLASH, tags, 0, "", false, 900, 10, 20, 30, NEAR, 0.5f, 0.25f, false),
				new CUnitAttackMissileBounce(0, 0, CAttackType.NORMAL, 1, 1, 1, 1, 0, 100, 0, true, allowed, "",
						CWeaponType.MBOUNCE, tags, 0, "", false, 900, 0.5f, 3, 100, NEAR),
				line };
	}

	@Test
	void theTargetsAroundTheHitOneAreFlagsAndAreSet() {
		for (final CUnitAttack attack : attacksThatHurtMore()) {
			this.unit.getUnitSpecificAttacks().set(0, attack);
			for (final String field : new String[] { "ua1p", "ua2p" }) {
				attack.setAreaOfEffectTargets(NEAR);
				assertEquals(2 + 8, call("BlzGetUnitWeaponIntegerField", this.unit, field, IntegerJassValue.of(0))
						.visit(IntegerJassValueVisitor.getInstance()), field);
				assertEquals(true, call("BlzSetUnitWeaponIntegerField", this.unit, field, IntegerJassValue.of(0),
						IntegerJassValue.of(4)).visit(BooleanJassValueVisitor.getInstance()), field);
				assertEquals(EnumSet.of(CTargetType.AIR, CTargetType.ENEMIES), attack.getAreaOfEffectTargets());
				assertEquals(EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE, CTargetType.ENEMIES), NEAR);
			}
		}
		assertEquals(false, call("BlzSetUnitWeaponIntegerField", this.other, "ua1p", IntegerJassValue.of(0),
				IntegerJassValue.of(4)).visit(BooleanJassValueVisitor.getInstance()));
	}

	/** Whether a unit that stands beside an enemy of this kind hurts it when told to. */
	private boolean hurts(final CTargetType kind) {
		final CUnit attacker = this.world.game.createUnit(War3ID.fromString("x001"), 0, 1500, 1500, 0);
		final CUnit enemy = this.world.game.createUnit(War3ID.fromString("x001"), 1, 1560, 1500, 0);
		enemy.getTargetedAs().clear();
		enemy.getTargetedAs().add(kind);
		call("BlzSetUnitWeaponIntegerField", attacker, "ua1g", IntegerJassValue.of(0), IntegerJassValue.of(4));
		attacker.order(this.world.game, OrderIds.attack, enemy);
		for (int i = 0; i < 60; i++) {
			this.world.game.update();
		}
		return enemy.getLife() < enemy.getMaximumLife();
	}

	@Test
	void aWeaponMadeForTheAirHurtsWhatFlies() {
		assertEquals(true, hurts(CTargetType.AIR));
	}

	@Test
	void aWeaponMadeForTheAirDoesNotHurtWhatStandsOnTheGround() {
		assertEquals(false, hurts(CTargetType.GROUND));
	}

	private static final String[] KEPT_INTEGERS = { "upra", "uori", "utar", "utyp", "ufor", "uept", "ucar", "upar",
			"upap", "ulfi", "ulfo" };
	private static final String[] KEPT_REALS = { "usir", "upri", "ussc", "uslz", "ushx", "ushy", "ushw", "ushh", "umxp",
			"umxr", "uerd", "ufrd", "uble", "uocc", "uimz", "uisz", "ulpx", "ulpy", "ulpz", "ulsz", "ustp", "uagp",
			"uinp" };
	private static final String[] KEPT_BOOLEANS = { "usew", "uscb", "ushr", "ubdg", "ulos", "unbm" };

	private float real(final CUnit unit, final String field) {
		return call("BlzGetUnitRealField", unit, field).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private boolean bool(final CUnit unit, final String field) {
		return call("BlzGetUnitBooleanField", unit, field).visit(BooleanJassValueVisitor.getInstance());
	}

	private String text(final CUnit unit, final String field) {
		return call("BlzGetUnitStringField", unit, field).visit(StringJassValueVisitor.getInstance());
	}

	@Test
	void whatNothingElseReadsIsKeptForItsGetter() {
		for (final String field : KEPT_INTEGERS) {
			final int before = integer(this.other, field);
			assertEquals(true, set(field, 2), field);
			assertEquals(2, integer(this.unit, field), field);
			assertEquals(before, integer(this.other, field), field);
		}
		for (final String field : KEPT_REALS) {
			final float before = real(this.other, field);
			for (final float value : new float[] { 7.5f, 0, -300, 1e30f }) {
				assertEquals(true, call("BlzSetUnitRealField", this.unit, field, RealJassValue.of(value))
						.visit(BooleanJassValueVisitor.getInstance()), field);
				assertEquals(value, real(this.unit, field), field);
			}
			assertEquals(before, real(this.other, field), field);
		}
		for (final String field : KEPT_BOOLEANS) {
			final boolean before = bool(this.other, field);
			for (final boolean value : new boolean[] { true, false, !before }) {
				call("BlzSetUnitBooleanField", this.unit, field, BooleanJassValue.of(value));
				assertEquals(value, bool(this.unit, field), field);
			}
			assertEquals(before, bool(this.other, field), field);
		}
		for (final String field : new String[] { "ushu", "uubs" }) {
			for (final String value : new String[] { "ShadowFlyer", "", "_" }) {
				call("BlzSetUnitStringField", this.unit, field, new StringJassValue(value));
				assertEquals(value, text(this.unit, field), field);
			}
		}
		this.world.game.update();
	}

	@Test
	void aFieldNoScriptSetHasTheValueOfTheType() {
		final CUnitType type = this.unit.getUnitType();
		assertEquals(type.getImpactZ(), real(this.unit, "uimz"));
		assertEquals(this.unit.getCurrentSightRadius(this.world.game), real(this.unit, "usir"));
		this.unit.getTargetedAs().clear();
		this.unit.getTargetedAs().addAll(EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE, CTargetType.BRIDGE));
		assertEquals(2 + 8 + 1024, integer(this.unit, "utar"));
		this.unit.getClassifications().clear();
		assertEquals(0, integer(this.unit, "utyp"));
		this.unit.getClassifications().addAll(EnumSet.of(CUnitClassification.GIANT, CUnitClassification.TOWNHALL,
				CUnitClassification.TAUREN));
		assertEquals(1 + 64 + 2048, integer(this.unit, "utyp"));
	}

	@Test
	void whatIsNoAttributeAndNoFlagsIsRefused() {
		for (final int value : new int[] { -1, 0, 4 }) {
			assertEquals(false, set("upra", value));
		}
		assertEquals(false, set("utar", -1));
		assertEquals(false, set("utyp", -1));
	}
}
