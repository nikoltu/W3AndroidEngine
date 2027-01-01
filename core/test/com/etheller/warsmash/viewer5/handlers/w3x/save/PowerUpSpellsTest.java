package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A rune does its spell as it is picked up: the hero casts nothing and goes on with what it does. */
class PowerUpSpellsTest {
	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_POINT_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CHANNEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CAST,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST, JassGameEventsWar3.EVENT_PLAYER_UNIT_PICKUP_ITEM,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_USE_ITEM, JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM };

	private static final class Runes extends ContinuedGame.Story {
		private final List<String> heard = new ArrayList<>();
		private String other = "AHtb";

		@Override
		String units() {
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\n"
					+ "Propernames=First\nnameCount=1\nabilList=AInv,AEsf\n[x001]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nweapsOn=0\n[x002]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\ntype=summoned\nregenHP=0\n";
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (final String ability : new String[] { "Aspl", "AIrv", "ANse", "Aeye", "AIdi", "AIhe" }) {
				items.append('[').append(ability.toLowerCase()).append("]\nHP=75\nLevel=1\npowerup=1\nusable=1\nclass=PowerUp\nabilList=")
						.append(ability).append('\n');
			}
			return items.append("[othr]\nHP=75\nLevel=1\npowerup=1\nusable=1\nclass=PowerUp\nabilList=Xoth\n").toString();
		}

		@Override
		String abilities() {
			final String spell = "\nlevels=1\nRng1=500\nArea1=600\nCost1=0\nCool1=0\nDur1=30\nHeroDur1=30\n";
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n" //
					+ "[Aspl]\ncode=Aspl" + spell + "DataA1=0.5\nDataB1=4\ntargs1=air,ground,friend,self\nBuffID1=Bspl\n" //
					+ "[AIrv]\ncode=AIrv" + spell //
					+ "[ANse]\ncode=ANse" + spell + "DataA1=1\ntargs1=air,ground,friend,self\nBuffID1=BNse\n" //
					+ "[Aeye]\ncode=Aeye" + spell + "UnitID1=x001\nBuffID1=Beye\n" //
					+ "[AIdi]\ncode=AIdi" + spell + "DataB1=200\ntargs1=air,ground,enemies\n" //
					+ "[AEsf]\ncode=AEsf" + spell + "DataA1=1\nDataB1=1\ntargs1=air,ground,enemies\nBuffID1=AEsd,AEsf\n" //
					+ "[Xoth]\ncode=" + this.other + spell + "DataA1=1\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\nUnitID1=x001\n" //
					+ "targs1=air,ground,friend,self,enemies\nBuffID1=BNse\nEfctID1=XNse\n" //
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=150\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder("native UnitAddItem takes unit u, item i returns boolean\n");
			final StringBuilder main = new StringBuilder("function main takes nothing returns nothing\nlocal trigger t\n");
			for (final JassGameEventsWar3 event : EVENTS) {
				final String name = event.name().substring("EVENT_PLAYER_UNIT_".length());
				script.append("function On").append(name).append(" takes nothing returns nothing\ncall Say(\"heard ").append(name)
						.append("\")\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(name)
						.append(")\ncall TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(")
						.append(event.getEventId()).append("), null)\n");
			}
			return script.append(main).append("set t = null\nendfunction\n").toString();
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.startsWith("heard ")) {
				this.heard.add(what.substring(6));
			}
		}
	}

	/** The hit of these stuns the hero they are cast on, which is told as an order of the game. */
	private static final Set<String> STUNS_THE_HERO = Set.of("ACtb", "AHtb", "ANfb", "Aens");
	private static final Set<String> HOLDS_OR_ENDS_THE_HERO = Set.of("AEer", "Acyc", "Adec", "Auco");
	/** The numbers window of a unit, the well of a building and the corpses of a wagon: an order without a cast. */
	private static final Set<String> NO_SPELL = Set.of("ASde", "Ambt", "Amed");

	/** The spell itself stuns, hides or ends the hero; the last two are the well of a building and the corpses of a wagon. */
	private static final Set<String> WORKS_ON_THE_HERO = Set.of("AEer", "AUsl", "Acyc", "Adec", "Adtn", "Ambt", "Amed");

	/** They make the hero ethereal, which ends its attack. */
	private static final Set<String> MAKES_THE_HERO_ETHEREAL = Set.of("AHbn", "Acpf");
	/** They bind the hero itself for a moment, and a stun breaks a channel for good. */
	private static final Set<String> BINDS_THE_HERO = Set.of("Amls", "Apos", "Aps2");

	private final Runes story = new Runes();
	private ContinuedGame game;
	private CUnit hero;

	private void start() throws IOException {
		this.game = new ContinuedGame(this.story);
		this.game.playTo(2);
		this.hero = this.game.place("Xh01", 0, 1000, 1000);
		this.game.playTo(10);
	}

	private void take(final String ability) {
		this.hero.setLife(this.game.game, 100);
		final CItem item = this.game.game.createItem(War3ID.fromString(ability.toLowerCase()), 1000, 1000);
		assertTrue(ItemsInTheirEventsTest.flag(this.game.call("UnitAddItem", this.hero, item)));
		assertTrue(item.isDead());
	}

	@ParameterizedTest
	@ValueSource(strings = { "Aspl", "AIrv", "ANse", "Aeye", "AIdi", "AIhe" })
	void onlyItemEventsAreHeard(final String ability) throws IOException {
		start();
		take(ability);
		this.game.playTo(60);
		assertEquals(List.of("PICKUP_ITEM", "DROP_ITEM"), this.story.heard);
		this.game.close();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Aspl", "AIrv", "ANse", "Aeye", "AIdi", "AIhe" })
	void aWalkingHeroGoesOnWalking(final String ability) throws IOException {
		start();
		assertTrue(this.hero.order(this.game.game, OrderIds.move, new AbilityPointTarget(2000, 1000)));
		this.game.playTo(20);
		this.story.heard.clear();
		take(ability);
		this.game.playTo(150);
		assertEquals(2000, this.hero.getX(), 20);
		this.game.close();
	}

	@ParameterizedTest
	@ValueSource(strings = { "Aspl", "AIrv", "ANse", "Aeye", "AIdi" })
	void aChannelingHeroGoesOnWithItsSpell(final String ability) throws IOException {
		start();
		assertTrue(this.hero.order(this.game.game, OrderIds.starfall, null));
		this.game.playTo(40);
		assertTrue(this.hero.getCurrentBehavior().isChanneling());
		take(ability);
		this.game.playTo(60);
		assertTrue(this.hero.getCurrentBehavior().isChanneling());
		this.game.close();
	}

	private int units(final String type) {
		// A unit made in a step is among the others from its end.
		this.game.playTo(this.game.game.getGameTurnTick() + 1);
		int count = 0;
		for (final CUnit unit : this.game.game.getUnits()) {
			count += unit.getTypeId().toString().equals(type) ? 1 : 0;
		}
		return count;
	}

	@Test
	void theSpellsWorkAtTheTouch() throws IOException {
		start();
		take("Aeye");
		assertEquals(1, units("x001"));
		final CUnit summoned = this.game.place("x002", 1, 1100, 1000);
		this.game.playTo(this.game.game.getGameTurnTick() + 2);
		final float before = summoned.getLife();
		take("AIdi");
		assertTrue(summoned.getLife() < before, "the summoned unit is hurt");
		final int abilities = this.hero.getAbilities().size();
		take("Aspl");
		assertTrue(this.hero.getAbilities().size() > abilities, "the hero is linked");
		assertFalse(this.hero.isDead());
		this.game.close();
	}

	/** Every spell written in code, whose item is a power up of a map: none is told to scripts or holds the hero. */
	@Test
	@SuppressWarnings("unchecked")
	void everySpellOfAMapsOwnRunesActsAtTheTouch() throws IOException {
		final List<String> wrong = new ArrayList<>();
		start();
		final Map<War3ID, CAbilityTypeDefinition> definitions = (Map<War3ID, CAbilityTypeDefinition>) TestObjects.get(this.game.game.getAbilityData(),
				"codeToAbilityTypeDefinition");
		final List<String> codes = new ArrayList<>();
		for (final Map.Entry<War3ID, CAbilityTypeDefinition> entry : definitions.entrySet()) {
			if (entry.getValue() instanceof CAbilityTypeDefinitionSpellBase) {
				codes.add(entry.getKey().asStringValue());
			}
		}
		this.game.close();
		Collections.sort(codes);
		assertTrue(codes.size() > 100, "few spells: " + codes);
		for (final String ability : codes) {
			this.story.other = ability;
			this.story.heard.clear();
			start();
			assertTrue(this.hero.order(this.game.game, OrderIds.move, new AbilityPointTarget(2000, 1000)));
			this.game.playTo(20);
			this.story.heard.clear();
			this.hero.setMana(100);
			final CItem item = this.game.game.createItem(War3ID.fromString("othr"), 1000, 1000);
			this.game.call("UnitAddItem", this.hero, item);
			final float x = this.hero.getX();
			this.game.playTo(40);
			if (STUNS_THE_HERO.contains(ability)) {
				this.story.heard.remove("ISSUED_TARGET_ORDER");
			}
			// A rune that finds nothing to work on is not used up, and a glyph is not told as picked up.
			this.story.heard.removeAll(List.of("PICKUP_ITEM", "DROP_ITEM"));
			if (!this.story.heard.isEmpty()) {
				wrong.add(ability + " " + this.story.heard);
			}
			if ((this.hero.getX() <= x) && !HOLDS_OR_ENDS_THE_HERO.contains(ability) && !NO_SPELL.contains(ability)) {
				wrong.add(ability + " holds the hero " + this.hero.getCurrentBehavior());
			}
			this.game.close();
		}
		assertEquals(List.of(), wrong);
	}

	private enum Busy {
		WALKS, ATTACKS, CASTS, CHANNELS, HOLDS
	}

	private void busy(final Busy busy) {
		if (busy == Busy.WALKS) {
			assertTrue(this.hero.order(this.game.game, OrderIds.move, new AbilityPointTarget(2000, 1000)));
		}
		else if (busy == Busy.ATTACKS) {
			final CUnit enemy = this.game.place("x001", 1, 1100, 1000);
			enemy.setMaximumLife(100000);
			enemy.setLife(this.game.game, 100000);
			this.game.playTo(12);
			assertTrue(this.hero.order(this.game.game, OrderIds.attack, enemy));
		}
		else if (busy == Busy.HOLDS) {
			assertTrue(this.hero.order(this.game.game, OrderIds.holdposition, null));
		}
		else {
			assertTrue(this.hero.order(this.game.game, OrderIds.starfall, null));
		}
	}

	/** Whatever the hero does, and whether the spell of the rune finds something to work on or not. */
	@ParameterizedTest
	@EnumSource(Busy.class)
	void everyRuneLeavesTheHeroAtWhatItDoes(final Busy busy) throws IOException {
		final List<String> wrong = new ArrayList<>();
		final Set<String> spells = new TreeSet<>(BehaviorSpells.active());
		start();
		@SuppressWarnings("unchecked")
		final Map<War3ID, CAbilityTypeDefinition> definitions = (Map<War3ID, CAbilityTypeDefinition>) TestObjects
				.get(this.game.game.getAbilityData(), "codeToAbilityTypeDefinition");
		for (final Map.Entry<War3ID, CAbilityTypeDefinition> entry : definitions.entrySet()) {
			if (entry.getValue() instanceof CAbilityTypeDefinitionSpellBase) {
				spells.add(entry.getKey().asStringValue());
			}
		}
		this.game.close();
		for (final String ability : spells) {
			this.story.other = ability;
			start();
			busy(busy);
			this.game.playTo(busy == Busy.CASTS ? 13 : 30);
			final CBehavior before = this.hero.getCurrentBehavior();
			final CItem item = this.game.game.createItem(War3ID.fromString("othr"), 1000, 1000);
			this.game.call("UnitAddItem", this.hero, item);
			final CBehavior after = this.hero.getCurrentBehavior();
			// a hero that is silenced by its own rune cannot attack
			if ((after != before) && !WORKS_ON_THE_HERO.contains(ability)
					&& !((busy == Busy.ATTACKS) && (ability.equals("ANsi") || MAKES_THE_HERO_ETHEREAL.contains(ability)))
					&& !((busy == Busy.CHANNELS) && BINDS_THE_HERO.contains(ability))) {
				wrong.add(ability + " " + before.getClass().getSimpleName() + " > " + (after == null ? "none" : after.getClass().getSimpleName()));
			}
			this.game.close();
		}
		assertEquals(List.of(), wrong);
	}
}
