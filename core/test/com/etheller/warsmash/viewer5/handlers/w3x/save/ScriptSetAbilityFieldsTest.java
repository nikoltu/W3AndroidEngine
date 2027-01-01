package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Collection;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldValues;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script sets on the ability of one unit: how long it stays, whom it reaches and what it leaves alone. */
class ScriptSetAbilityFieldsTest {
	private static final War3ID GATE = War3ID.fromString("Awrp");
	private static final War3ID AURA = War3ID.fromString("AHas");
	private static final War3ID MELEE_AURA = War3ID.fromString("AOac");
	private static final War3ID ARMOR = War3ID.fromString("AUts");
	private static final War3ID BOLT = War3ID.fromString("Abol");
	private static final War3ID SLOW = War3ID.fromString("Aslo");
	private static final War3ID BOOTS = War3ID.fromString("AIms");
	private static final War3ID REPAIR = War3ID.fromString("Arep");

	private OldSaveWorld world = newWorld();

	private static OldSaveWorld newWorld() {
		try {
			return new OldSaveWorld(
					"[ygat]" + OldSaveWorld.FIGHTER + "acquire=0\nweapsOn=0\nabilList=Awrp,AUts\n[yaur]"
							+ OldSaveWorld.FIGHTER + "acquire=0\nweapsOn=0\nabilList=AHas,AOac\n[ycas]"
							+ OldSaveWorld.FIGHTER
							+ "acquire=0\nweapsOn=0\ntype=\nmanaN=900\nmana0=900\nabilList=Abol,Aslo\n[yliv]"
							+ OldSaveWorld.FIGHTER + "acquire=0\nweapsOn=0\ntype=\nHP=3000\nregenHP=0\n",
					"[AIms]\ncode=AIms\nlevels=1\nDataA1=50\nBuffID1=Bone\n"
							+ "[Awrp]\ncode=Awrp\nlevels=2\nDataA1=100\nDataB1=100\nDataA2=150\nDataB2=100\n"
							+ "[AUts]\ncode=AUts\nlevels=2\nDataA1=0.1\nDataB1=0.9\nDataC1=3\nDataA2=0.2\nDataB2=0.8\nDataC2=6\nBuffID1=BUts\nBuffID2=BUts\n"
							+ "[AHas]\ncode=AHas\nlevels=1\nArea1=600\nDataB1=50\ntargs1=ground,friend,self\nBuffID1=Bone\n"
							+ "[AOac]\ncode=AOac\nlevels=1\nArea1=600\nDataA1=0.5\nDataB1=1\nDataC1=0\ntargs1=ground,friend,self\nBuffID1=Bfou\n"
							+ "[Abol]\ncode=AHtb\nlevels=1\nRng1=1000\nCost1=10\nCool1=20\nDataA1=10\nDur1=8\nHeroDur1=8\n"
							+ "Missilespeed=2000\nMissileHoming=1\nBuffID1=BPSE\ntargs1=ground,enemy,friend,self,organic\n");
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private CUnit unit(final String type, final float x) {
		return this.world.game.createUnit(War3ID.fromString(type), 0, x, 2000, 0);
	}

	/** What the natives that set a field do with it. */
	private void set(final CUnit unit, final War3ID ability, final String column, final String value) {
		final AbstractCAbility changed = (AbstractCAbility) unit.getAbilityByRawcode(ability);
		changed.setScriptField(column, value);
		ScriptFieldValues.refill(this.world.game, changed);
	}

	private void level(final CUnit unit, final War3ID ability, final int level) {
		this.world.game.getAbilityData().getAbilityType(ability).setLevel(this.world.game, unit,
				(CLevelingAbility) unit.getAbilityByRawcode(ability), level);
	}

	private static float gateWidth(final CUnit unit) {
		return ((Number) TestObjects.get(unit.getAbilityByRawcode(GATE), "teleportAreaWidth")).floatValue();
	}

	private static float armor(final CUnit unit) {
		return unit.getTotalTemporaryDefenseBonus();
	}

	private static float healing(final CUnit unit) {
		return ((Number) TestObjects.get(unit, "healingReceivedFactor")).floatValue();
	}

	private static boolean has(final CUnit unit, final String buff) {
		return unit.getAbilities().stream()
				.anyMatch(ability -> (ability instanceof CBuff) && ability.getAlias().toString().equals(buff));
	}

	@Test
	void aValueStaysWithItsUnitAndItsLevelAlsoInASavedGame() throws IOException {
		final CUnit changed = unit("ygat", 1500);
		final CUnit other = unit("ygat", 2500);
		this.world.step(2);
		assertEquals(100f, gateWidth(changed));
		assertEquals(3f, armor(changed));
		set(changed, GATE, "DataA1#0", "777");
		set(changed, GATE, "DataA2#0", "888");
		set(changed, ARMOR, "DataC1#0", "7");
		set(changed, ARMOR, "DataC2#0", "8");
		check(changed, other);
		final byte[] save = this.world.save();
		this.world = newWorld();
		this.world.load(save, CReplay.FORMAT_VERSION);
		check(this.world.game.getUnit(changed.getHandleId()), this.world.game.getUnit(other.getHandleId()));
	}

	private void check(final CUnit changed, final CUnit other) {
		assertEquals(777f, gateWidth(changed));
		assertEquals(7f, armor(changed));
		for (final CUnit unit : new CUnit[] { changed, other }) {
			level(unit, GATE, 2);
			level(unit, ARMOR, 2);
		}
		assertEquals(888f, gateWidth(changed));
		assertEquals(8f, armor(changed));
		assertEquals(150f, gateWidth(other));
		assertEquals(6f, armor(other));
		for (final CUnit unit : new CUnit[] { changed, other }) {
			level(unit, GATE, 1);
			level(unit, ARMOR, 1);
		}
		assertEquals(777f, gateWidth(changed));
		assertEquals(7f, armor(changed));
		assertEquals(100f, gateWidth(other));
		assertEquals(3f, armor(other));
	}

	@Test
	void anAuraGivesTheUnitsItAlreadyHasItsNewNumbersAndItsNewBuff() {
		final CUnit carrier = unit("yaur", 1500);
		final CUnit friend = unit("x001", 1700);
		this.world.step(60);
		assertTrue(has(friend, "Bone"));
		assertEquals(1.5f, healing(friend), 0.001f);
		set(carrier, AURA, "DataB1#0", "100");
		this.world.step(60);
		assertEquals(2f, healing(friend), 0.001f);
		set(carrier, AURA, "BuffID1#0", "Btwo");
		for (int i = 0; i < 60; i++) {
			this.world.step(1);
			assertEquals(2f, healing(friend), 0.001f);
		}
		for (final CUnit unit : new CUnit[] { carrier, friend }) {
			assertTrue(has(unit, "Btwo"));
			assertTrue(!has(unit, "Bone"));
			assertEquals(2f, healing(unit), 0.001f);
		}
	}

	@Test
	void anAttackAuraLetsGoOfThoseItNoLongerHelps() {
		final CUnit carrier = unit("yaur", 1500);
		final CUnit friend = unit("x001", 1700);
		this.world.step(60);
		assertEquals(1, displayBuffs(friend, "Bfou"));
		set(carrier, MELEE_AURA, "BuffID1#0", "Bfiv");
		assertEquals(0, displayBuffs(friend, "Bfou"));
		assertEquals(1, displayBuffs(friend, "Bfiv"));
		set(carrier, MELEE_AURA, "DataB1#0", "0");
		assertEquals(0, displayBuffs(friend, "Bfiv"));
	}

	private static int displayBuffs(final CUnit unit, final String key) {
		final Collection<?> buffs = (Collection<?>) ((Map<?, ?>) TestObjects.get(unit,
				"nonStackingDisplayBuffs")).get(key);
		return buffs == null ? 0 : buffs.size();
	}

	@Test
	void aRunningCooldownAndABuffAlreadyGivenKeepTheirTimes() {
		final CUnit caster = unit("ycas", 1500);
		final CUnit target = this.world.game.createUnit(War3ID.fromString("yliv"), 1, 1900, 2000, 0);
		this.world.step(2);
		caster.order(this.world.game, new COrderTargetWidget(0, caster.getAbilityByRawcode(BOLT).getHandleId(),
				OrderIds.thunderbolt, target.getHandleId(), false), false);
		this.world.step(40);
		final int cooling = caster.getCooldownRemainingTicks(this.world.game, BOLT);
		assertTrue(cooling > 300);
		final CBuff stun = (CBuff) target.getAbilityByRawcode(War3ID.fromString("BPSE"));
		assertNotNull(stun);
		final float left = stun.getDurationRemaining(this.world.game, target);
		set(caster, BOLT, "Cool1#0", "1");
		set(caster, BOLT, "Dur1#0", "1");
		set(caster, BOLT, "HeroDur1#0", "1");
		assertEquals(cooling, caster.getCooldownRemainingTicks(this.world.game, BOLT));
		assertEquals(left, stun.getDurationRemaining(this.world.game, target));
	}

	@Test
	void aSlowedUnitStaysAsSlowAsItWasMadeAndTheNextIsSlowedByTheNewValue() {
		final CUnit caster = unit("ycas", 1500);
		final CUnit first = this.world.game.createUnit(War3ID.fromString("yliv"), 1, 1900, 2000, 0);
		final CUnit second = this.world.game.createUnit(War3ID.fromString("yliv"), 1, 1900, 2200, 0);
		this.world.step(2);
		final float whole = first.getSpeed();
		caster.order(this.world.game, OrderIds.slow, first);
		this.world.step(40);
		final float slowed = first.getSpeed();
		assertEquals(whole * 0.4f, slowed, 1f);
		set(caster, SLOW, "DataA1#0", "0.2");
		assertEquals(slowed, first.getSpeed());
		caster.order(this.world.game, OrderIds.slow, second);
		this.world.step(40);
		assertEquals(whole * 0.8f, second.getSpeed(), 1f);
		assertEquals(slowed, first.getSpeed());
	}

	@Test
	void aPassiveThatIsSwitchedOffGivesNothingForASet() {
		final CUnit unit = unit("ygat", 1500);
		unit.add(this.world.game, this.world.game.getAbilityData().createAbility(BOOTS,
				this.world.game.getHandleIdAllocator().createId()));
		this.world.step(2);
		final float whole = unit.getSpeed();
		this.world.game.getPlayer(0).setAbilityEnabled(this.world.game, BOOTS, false);
		this.world.step(2);
		final float off = unit.getSpeed();
		assertTrue(off < whole);
		set(unit, BOOTS, "DataA1#0", "90");
		set(unit, BOOTS, "BuffID1#0", "Btwo");
		assertEquals(off, unit.getSpeed());
		this.world.game.getPlayer(0).setAbilityEnabled(this.world.game, BOOTS, true);
		this.world.step(2);
		assertEquals(off + 90, unit.getSpeed());
	}

	@Test
	void aRepairAbilityLeavesAFrozenBuildingAloneAlsoAfterASet() {
		for (final boolean frozen : new boolean[] { false, true }) {
			final CUnit worker = unit("x002", 1500);
			final CUnit tower = this.world.game.createUnit(OldSaveWorld.TOWER, 0, 1700, 2000, 0);
			this.world.step(2);
			tower.setLife(this.world.game, 200);
			this.world.game.getPlayer(0).setGold(1000);
			this.world.game.getPlayer(0).setLumber(1000);
			TestObjects.set(TestObjects.get(tower, "blocked"), "repairBlocked", frozen);
			set(worker, REPAIR, "Rng1#0", "300");
			worker.order(this.world.game, OrderIds.repair, tower);
			this.world.step(200);
			assertEquals(!frozen, tower.getLife() > 210, "life " + tower.getLife());
			tower.kill(this.world.game);
			worker.kill(this.world.game);
		}
	}
}
