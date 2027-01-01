package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A script hears the order to use an item before the spell of the item, whose events all come at once. */
class ItemUseOrderEventsTest {
	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CHANNEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CAST,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT, JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST, JassGameEventsWar3.EVENT_PLAYER_UNIT_USE_ITEM };
	private static final List<String> SPELL = List.of("ISSUED_ORDER", "SPELL_CHANNEL", "SPELL_CAST", "SPELL_EFFECT",
			"SPELL_FINISH", "SPELL_ENDCAST", "USE_ITEM");

	private static final class Potions extends ContinuedGame.Story {
		private final List<String> heard = new ArrayList<>();
		private Runnable onOrder = () -> { };

		@Override
		String units() {
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\n"
					+ "Propernames=First\nnameCount=1\nabilList=AInv\n";
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (final String ability : new String[] { "AIhe", "AIma", "AIre", "AIpv", "AIgo", "AIlu", "AIem", "AIrv", "AIda" }) {
				items.append('[').append(ability.toLowerCase())
						.append("]\nHP=75\nLevel=1\nusable=1\nuses=2\nperishable=1\nclass=Charged\nabilList=").append(ability)
						.append('\n');
			}
			return items.toString();
		}

		@Override
		String abilities() {
			final StringBuilder abilities = new StringBuilder(
					"[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n");
			for (final String ability : new String[] { "AIhe", "AIma", "AIre", "AIpv", "AIgo", "AIlu", "AIem", "AIrv", "AIda" }) {
				abilities.append('[').append(ability).append("]\ncode=").append(ability)
						.append("\nlevels=1\nDataA1=50\nDataB1=50\nDur1=5\nHeroDur1=5\nCool1=1\nArea1=300\n")
						.append("targs1=ground,friend,self\nBuffID1=B001\n");
			}
			return abilities.toString();
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder("native UnitAddItem takes unit u, item i returns boolean\n"
					+ "native UnitUseItem takes unit u, item i returns boolean\nnative RemoveItem takes item i returns nothing\n"
					+ "native UnitDropItemSlot takes unit u, item i, integer slot returns boolean\n");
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
				if (what.endsWith("ISSUED_ORDER")) {
					this.onOrder.run();
				}
			}
		}
	}

	private final Potions story = new Potions();
	private ContinuedGame game;
	private CUnit hero;
	private CItem item;

	private void give(final String ability) throws IOException {
		this.game = new ContinuedGame(this.story);
		this.game.playTo(2);
		this.hero = this.game.place("Xh01", 0, 1000, 1000);
		this.game.playTo(4);
		this.hero.setLife(this.game.game, 40);
		this.hero.setMana(10);
		this.item = this.game.game.createItem(War3ID.fromString(ability.toLowerCase()), 1000, 1000);
		this.game.call("UnitAddItem", this.hero, this.item);
		this.story.heard.clear();
	}

	@ParameterizedTest
	@ValueSource(strings = { "AIhe", "AIma", "AIre", "AIpv", "AIgo", "AIlu", "AIem", "AIrv", "AIda" })
	void theOrderIsHeardFirst(final String ability) throws IOException {
		give(ability);
		assertTrue(ItemsInTheirEventsTest.flag(this.game.call("UnitUseItem", this.hero, this.item)));
		this.game.playTo(20);
		assertEquals(SPELL, this.story.heard);
		assertEquals(1, this.item.getCharges());
		this.game.close();
	}

	@Test
	void anItemTakenAwayInTheOrderEventIsNotUsed() throws IOException {
		give("AIhe");
		this.story.onOrder = () -> this.game.call("RemoveItem", this.item);
		final float life = this.hero.getLife();
		this.game.call("UnitUseItem", this.hero, this.item);
		assertEquals(List.of("ISSUED_ORDER"), this.story.heard);
		assertEquals(life, this.hero.getLife());
		this.game.close();
	}

	/** The item that lies in the slot of the order after the event is not the one that was ordered. */
	@ParameterizedTest
	@ValueSource(strings = { "AIhe", "AIrv", "AIda" })
	void anItemMovedInTheOrderEventIsNotUsedNorIsTheOneInItsPlace(final String ability) throws IOException {
		give(ability);
		final CItem other = this.game.game.createItem(War3ID.fromString("aima"), 1000, 1000);
		this.game.call("UnitAddItem", this.hero, other);
		this.story.heard.clear();
		this.story.onOrder = () -> this.game.call("UnitDropItemSlot", this.hero, this.item, 1);
		final float mana = this.hero.getMana();
		final float life = this.hero.getLife();
		this.game.call("UnitUseItem", this.hero, this.item);
		assertEquals(1, this.hero.getInventoryData().getSlot(this.item));
		assertEquals(0, this.hero.getInventoryData().getSlot(other));
		assertEquals(List.of("ISSUED_ORDER"), this.story.heard);
		assertEquals(2, this.item.getCharges());
		assertEquals(2, other.getCharges());
		assertEquals(mana, this.hero.getMana());
		assertEquals(life, this.hero.getLife());
		this.story.onOrder = () -> { };
		this.story.heard.clear();
		this.game.call("UnitUseItem", this.hero, this.item);
		assertEquals(SPELL, this.story.heard, "neither cooldown nor charge was spent");
		this.game.close();
	}
}
