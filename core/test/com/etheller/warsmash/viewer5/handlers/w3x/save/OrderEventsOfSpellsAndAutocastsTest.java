package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Which order events spells ordered at a unit give, those of autocasts, and what a script reads in them. */
class OrderEventsOfSpellsAndAutocastsTest {
	private static final int ORDER = 38;
	private static final int POINT_ORDER = 39;
	private static final int TARGET_ORDER = 40;
	private static final int CREEPS = 12;
	private static final String SHAMAN = "u001";
	private static final String PRIEST = "u002";
	private static final String NECROMANCER = "u003";
	private static final String CURSER = "u004";
	private static final String TEMPLE = "u005";
	/** Falls for three seconds before it decays. */
	private static final String FALLING = "u006";

	private static class Scene extends BehaviorSpells {
		private final List<String> read = new ArrayList<>();

		Scene() {
			super("Ablo", "Anhe", "Arai", "Acrs", "AOsh", "AUcs", "AUim", "ANsi");
		}

		@Override
		String units() {
			String units = super.units() + type(SHAMAN, "abilList=xblo", "auto=Ablo") + type(PRIEST, "abilList=Anhe", "auto=Anhe", "bldtm=1")
					+ type(NECROMANCER, "acquire=600", "abilList=Arai", "auto=Arai", "weapsOn=0")
					+ type(CURSER, "acquire=600", "abilList=Acrs", "auto=Acrs", "weapsOn=0")
					+ type(FALLING, "death=3")
					+ "[" + TEMPLE + "]\nisbldg=1\nHP=900\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure\n"
					+ "pathTex=own4\nrace=human\ntype=mechanical\nfmade=20\nTrains=" + PRIEST + "\n";
			for (final String wave : new String[] { "xosh", "xucs", "xuim", "xmtp", "xhbz" }) {
				units += type("u" + wave.substring(1), "abilList=" + wave);
			}
			return units;
		}

		@Override
		String abilities() {
			final String text = super.abilities();
			final String data = "\nlevels=1\nRng1=600\nDur1=2\nHeroDur1=2\nArea1=200\nCool1=1\nBuffID1=B001\nMissilespeed=900\n"
					+ "targs1=ground,structure,enemy,friend,organic,mechanical\nDataA1=1\nDataB1=1\nDataC1=1\nDataD1=1\n";
			return text + variant(text, "Ablo", "xblo") + "checkDep=1\nRequires=x0b1\n" + variant(text, "AOsh", "xosh")
					+ variant(text, "AUcs", "xucs") + variant(text, "AUim", "xuim") + "[xmtp]\ncode=AHmt" + data
					+ "[xhbz]\ncode=AHbz" + data;
		}

		private static String variant(final String text, final String code, final String alias) {
			final int from = text.indexOf("[" + code + "]");
			final int end = text.indexOf("\n[", from);
			return text.substring(from, end < 0 ? text.length() : end).replace("[" + code + "]", "[" + alias + "]") + "\n";
		}

		@Override
		String script() {
			return "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "native IssueImmediateOrderById takes unit u, integer o returns boolean\n"
					+ "native CreateUnit takes player p, integer id, real x, real y, real f returns unit\n"
					+ "native PauseUnit takes unit u, boolean b returns nothing\n";
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if (said[0].equals("event") && (Integer.parseInt(said[1]) == ORDER)) {
				final CUnit unit = (CUnit) game.told(Integer.parseInt(said[3]));
				if (unit != null) {
					this.read.add(said[5] + " " + unit.getFoodUsed() + " " + game.game.getPlayer(0).getFoodUsed());
				}
			}
		}
	}

	private final Scene scene = new Scene();
	private final ContinuedGame game;

	OrderEventsOfSpellsAndAutocastsTest() throws IOException {
		this.game = new ContinuedGame(this.scene);
		this.game.playTo(2);
	}

	@AfterEach
	void close() {
		this.game.close();
	}

	private void live(final int steps) {
		this.game.playTo(this.game.game.getGameTurnTick() + steps);
	}

	/** The numbers of the order events of the unit since the last time. */
	private List<Integer> orders(final CUnit unit) {
		final List<Integer> events = new ArrayList<>();
		for (final String line : this.game.said) {
			final String[] words = line.split(" ");
			if (words[1].equals("event") && words[4].equals(String.valueOf(unit.getScriptHandleId()))) {
				final int event = Integer.parseInt(words[2]);
				if ((event >= ORDER) && (event <= TARGET_ORDER)) {
					events.add(event);
				}
			}
		}
		this.game.said.clear();
		return events;
	}

	private List<Integer> ordered(final String type, final int order) {
		final CUnit caster = this.game.place(type, 0, 1000, 1000);
		final CUnit victim = this.game.place(BehaviorSpells.PLAIN, 1, 1300, 1000);
		live(4);
		orders(caster);
		assertTrue(((BooleanJassValue) this.game.call("IssueTargetOrderById", caster, order, victim)).getValue(), type);
		live(1);
		final List<Integer> heard = orders(caster);
		live(60);
		caster.kill(this.game.game);
		victim.kill(this.game.game);
		return heard;
	}

	@Test
	void aWaveOrderedAtAUnitIsATargetOrder() {
		for (final String[] wave : new String[][] { { BehaviorSpells.caster("AOsh"), "uosh" },
				{ BehaviorSpells.caster("AUcs"), "uucs" }, { BehaviorSpells.caster("AUim"), "uuim" } }) {
			final int order = wave[1].equals("uosh") ? OrderIds.shockwave
					: wave[1].equals("uucs") ? OrderIds.carrionswarm : OrderIds.impale;
			for (final String type : wave) {
				assertEquals(List.of(TARGET_ORDER), ordered(type, order), type);
			}
		}
	}

	@Test
	void otherGroundSpellsAndMassTeleportOrderedAtAUnitArePointOrders() {
		assertEquals(List.of(POINT_ORDER), ordered(BehaviorSpells.caster("ANsi"), OrderIds.silence));
		assertEquals(List.of(POINT_ORDER), ordered("uhbz", OrderIds.blizzard));
		assertEquals(List.of(POINT_ORDER), ordered("umtp", OrderIds.massteleport));
	}

	@Test
	void aNewCasterTellsOfItsAutocastOnlyWithTheResearch() {
		assertEquals(List.of(), orders(this.game.place(SHAMAN, 0, 1000, 1000)));
		this.game.game.createUnitByScript(War3ID.fromString(BehaviorSpells.BUILDING), 0, 2000, 2000, 270);
		live(4);
		assertEquals(List.of(ORDER), orders(this.game.place(SHAMAN, 0, 1000, 1200)));
	}

	@Test
	void theFoodOfANewCasterIsReadInTheEventOfItsAutocast() {
		final int before = this.game.game.getPlayer(0).getFoodUsed();
		this.scene.read.clear();
		this.game.game.createUnitByScript(War3ID.fromString(PRIEST), 0, 1000, 1000, 0);
		assertEquals(List.of(OrderIds.creephealon + " 2 " + (before + 2)), this.scene.read);
		live(4);
		assertEquals(before + 2, this.game.game.getPlayer(0).getFoodUsed());
	}

	@Test
	void theFoodOfATrainedCasterIsReadInTheEventOfItsAutocast() {
		this.game.game.getPlayer(0).setGold(1000);
		this.game.game.getPlayer(0).setLumber(1000);
		final CUnit temple = this.game.game.createUnitByScript(War3ID.fromString(TEMPLE), 0, 2000, 2000, 270);
		live(4);
		final int before = this.game.game.getPlayer(0).getFoodUsed();
		assertTrue(((BooleanJassValue) this.game.call("IssueImmediateOrderById", temple, War3ID.fromString(PRIEST).getValue()))
				.getValue());
		this.scene.read.clear();
		live(60);
		assertEquals(List.of(OrderIds.creephealon + " 2 " + (before + 2)), this.scene.read);
		assertEquals(before + 2, this.game.game.getPlayer(0).getFoodUsed());
	}

	private static boolean isCursed(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(ability -> (ability instanceof CBuff)
				&& ability.getAlias().equals(War3ID.fromString("Bcrs")));
	}

	@Test
	void aPausedUnitIsNotCursedUnasked() {
		final CUnit curser = this.game.place(CURSER, CREEPS, 1000, 1000);
		final CUnit first = this.game.place(BehaviorSpells.PLAIN, 0, 1250, 1000);
		final CUnit second = this.game.place(BehaviorSpells.PLAIN, 0, 1250, 1150);
		this.game.call("PauseUnit", first, true);
		this.game.call("PauseUnit", second, true);
		live(4);
		this.game.call("IssueTargetOrderById", curser, OrderIds.curse, first);
		boolean cursed = false;
		for (int i = 0; i < 200; i++) {
			live(1);
			cursed |= isCursed(first);
			assertEquals(false, isCursed(second), "step " + i);
		}
		assertTrue(cursed);
	}

	@Test
	void raiseDeadIsOrderedOnceWhenTheBodyDecays() {
		final CUnit necromancer = this.game.place(NECROMANCER, 0, 1000, 1000);
		final CUnit foe = this.game.place(FALLING, 1, 1200, 1000);
		live(4);
		orders(necromancer);
		foe.kill(this.game.game);
		int raised = 0;
		for (int i = 0; (i < 300) && !foe.isRemovedFromGame(); i++) {
			final boolean decays = foe.isCorpse();
			live(1);
			final int orders = orders(necromancer).size();
			assertTrue((orders == 0) || decays || foe.isCorpse(), "step " + i);
			raised += orders;
		}
		assertTrue(foe.isRemovedFromGame());
		assertEquals(1, raised);
	}
}
