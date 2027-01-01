package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The infernal of an Inferno Stone is there for scripts at once, and strikes and acts when the delay is over. */
class InfernalStoneTest {
	private final List<Integer> summoned = new ArrayList<>();
	private SpellStage stage;
	private CUnit hero;
	private CUnit foe;

	private void start(final int life) throws Exception {
		this.stage = new SpellStage("AUin") {
			@Override
			String items() {
				return "[infs]\nHP=75\nLevel=1\ndroppable=1\nusable=1\nabilList=AIin\nuses=1\nperishable=1\nclass=Charged\n";
			}

			@Override
			String script() {
				return super.script() + "native UnitAddItem takes unit u, item i returns boolean\n"
						+ "native UnitUseItemPoint takes unit u, item i, real x, real y returns boolean\n"
						+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n";
			}

			@Override
			void whileSaid(final String what, final ContinuedGame game) {
				if (what.startsWith("event " + SpellStage.SUMMON + " ")) {
					InfernalStoneTest.this.summoned.add(Integer.parseInt(what.split(" ")[3]));
				}
			}
		}.ability("AInv", "AInv", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1")
				.ability("AIin", "AUin", "DataA1=50", "DataB1=" + life, "DataC1=1", "UnitID1=uinf", "Area1=250", "Rng1=900",
						"Dur1=2", "HeroDur1=2", "BuffID1=BNin", "targs1=ground,enemy")
				.unitType("uinf", "acquire=600").unitType("Hx03", "STR=22", "AGI=13", "INT=17", "Primary=STR",
						"Propernames=First", "nameCount=1", "castpt=0.5", "abilList=AInv")
				.start();
		this.hero = this.stage.place("Hx03", 0, 1000, 1000);
		// Within the angle a caster need not turn for; one that turns first uses the stone when it is done.
		this.hero.setFacing(0);
		this.foe = this.stage.place("x001", 1, 1300, 1050);
		this.foe.setPaused(true, this.stage.game.game);
		final CItem stone = this.stage.game.game.createItem(War3ID.fromString("infs"), 1000, 1000);
		this.stage.game.call("UnitAddItem", this.hero, stone);
		this.stage.play(3);
		this.stage.game.call("UnitUseItemPoint", this.hero, stone, 1300f, 1000f);
	}

	private CUnit infernal() {
		assertEquals(1, this.summoned.size());
		return (CUnit) this.stage.game.told(this.summoned.get(0));
	}

	@Test
	void theInfernalIsToldOfInsideTheUseAndComesAfterTheDelay() throws Exception {
		start(0);
		final CUnit infernal = infernal();
		assertEquals("uinf", infernal.getTypeId().toString());
		assertEquals(0, infernal.getPlayerIndex());
		assertTrue(infernal.getClassifications().contains(CUnitClassification.SUMMONED));
		assertTrue(infernal.isHidden());
		final List<CUnit> sources = new ArrayList<>();
		this.foe.addDamageTakenListener((game, attacker, target, flags, type, damage, bonus, trueDamage) -> sources.add(attacker));
		this.stage.game.call("IssuePointOrderById", infernal, OrderIds.move, 2000f, 2000f);
		final float life = this.foe.getLife();
		this.stage.play(10);
		assertEquals(life, this.foe.getLife());
		this.stage.play(8);
		assertEquals(life, this.foe.getLife());
		assertTrue(infernal.isHidden());
		assertEquals(0, infernal.getCurrentOrderId());
		assertEquals(1300, infernal.getX(), 0);
		this.stage.play(3);
		assertSame(infernal, sources.get(0));
		assertFalse(infernal.isHidden());
		assertFalse(infernal.isPaused());
		assertEquals(1, this.summoned.size());
		this.stage.play(60);
		assertTrue(sources.size() > 1, "it fights");
		this.stage.game.close();
	}

	@Test
	void itsLifeIsCountedFromTheImpact() throws Exception {
		start(3);
		final CUnit infernal = infernal();
		this.stage.play(20 + 57);
		assertFalse(infernal.isDead());
		this.stage.play(6);
		assertTrue(infernal.isDead());
		this.stage.game.close();
	}

	@Test
	void oneThatIsRemovedBeforeTheImpactStaysAway() throws Exception {
		start(3);
		final CUnit infernal = infernal();
		this.stage.game.call("RemoveUnit", infernal);
		final float life = this.foe.getLife();
		this.stage.play(30);
		assertTrue(this.foe.getLife() < life);
		assertTrue(infernal.isRemovedFromGame());
		for (final CUnit unit : this.stage.game.game.getUnits()) {
			assertFalse(unit.getTypeId().toString().equals("uinf"));
		}
		this.stage.game.close();
	}
}
