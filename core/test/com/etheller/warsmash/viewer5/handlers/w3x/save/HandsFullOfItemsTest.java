package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/** Everything that can be done with an item, by everyone that can hold one, in every state the holder can be in. */
class HandsFullOfItemsTest {
	private static final int PASSIVE = 15;
	private static final int HELD = 40;
	private static final int ORDERED = 60;
	private static final int END = 220;

	private enum Holder {
		HERO, UNIT, ILLUSION, SUMMONED, ALLY
	}

	private enum State {
		FREE, FULL, STUNNED, ASLEEP, HEXED, CYCLONED, PAUSED, LOADED, DEAD, SWINGING, CASTING
	}

	private enum Act {
		GET, GET_A_STACK, GET_A_RUNE, USE, DROP, GIVE, SWAP, PAWN, BUY
	}

	private static final class Scene extends ContinuedGameTest.Scripted {
		private final Holder who;
		private final State state;
		private final Act act;

		Scene(final Holder who, final State state, final Act act) {
			super("native PauseUnit takes unit u, boolean b returns nothing", "function main takes nothing returns nothing", "call HearAllUnits()", "endfunction");
			this.who = who;
			this.state = state;
			this.act = act;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "EnableItemStacking=1\nItemStacking=1\nPawnItemRate=0.5\nPawnItemRange=300\nItemSaleAggroRange=0\n"
					+ "UnitSaleAggroRange=0\nNeutralBuildingPollPeriod=0.5\n";
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\nregenHP=0\nHP=1000\nmanaN=100\nmana0=100\nregenMana=0\n";
			final String hero = unit + "STR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1.5\nINTplus=1.7\nPrimary=STR"
					+ "\nPropernames=First\nnameCount=1\nabilList=AInv,AHtb\n";
			return "[Xh01]" + hero + "[x0u1]" + unit + "abilList=Aiun,AHtb\n[x0u2]" + unit
					+ "type=summoned\nabilList=AInv,AHtb\n[x0c1]" + unit + "weapsOn=0\nmanaN=900\nmana0=900\nabilList=AHtb,AUsl,Aply,Acyc\n"
					+ "[x006]" + unit + "weapsOn=0\n[x0t1]" + unit + "weapsOn=0\n[x0z1]" + unit.replace("foot", "fly")
					+ "weapsOn=0\nabilList=Acar,Aloa,Adro\n[x0s1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4"
					+ "\nHP=1500\nabilList=Aneu,Apit\nSellitems=xs05\n";
		}

		@Override
		String items() {
			final String item = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\nstockMax=3\nstockRegen=2\n";
			return "[xs01]" + item + "abilList=AIde\nclass=Permanent\n[xs02]" + item
					+ "abilList=AIhe\nusable=1\nuses=2\nstackMax=5\nperishable=1\nclass=Charged\n[xs03]" + item
					+ "abilList=AIhe\nusable=1\npowerup=1\nuses=1\nperishable=1\nclass=PowerUp\n[xs05]" + item
					+ "abilList=AIde\nclass=Permanent\n";
		}

		@Override
		String abilities() {
			final String bag = "\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=";
			final StringBuilder text = new StringBuilder("[AInv]\ncode=AInv" + bag + "1\nDataD1=1\nDataE1=1\n[Aiun]\ncode=AInv"
					+ bag + "0\nDataD1=1\nDataE1=1\n[AIhe]\ncode=AIhe\nlevels=1\nDataA1=150\nCool1=20\n[AIde]\ncode=AIde\nlevels=1"
					+ "\nDataA1=4\n[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n[Apit]\ncode=Apit\nlevels=1\n");
			for (final String id : new String[] { "AHtb", "Aply", "AUsl", "Acyc", "Acar", "Aloa", "Adro" }) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nCost1=0\nCool1=0\nRng1=900\nDur1=3\nHeroDur1=3\n"
						+ "targs1=ground,air,friend,enemies,self,player,organic,mechanical,vuln,invu\nBuffID1=B" + id.substring(1)
						+ "\n" + (id.equals("Aply") ? "DataA1=9\nDataB1=x006\nDataC1=x006\nDataD1=x006\nDataE1=x006\n"
								: "DataA1=" + (id.equals("Acar") ? 8 : 0) + "\n"));
			}
			return text.append("[AHtb]\nMissilespeed=9000\n[Acar]\nDur1=0.1\n[Aloa]\nDur1=0.1\n[Adro]\nDur1=0.1\n").toString();
		}

		private int holder;

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(1000);
					// The heroes of a computer player drink their potions by themselves.
					game.game.getPlayer(player).setController(CMapControl.USER);
					for (final CAllianceType type : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.SHARED_CONTROL,
							CAllianceType.SHARED_VISION }) {
						game.game.getPlayer(player).setAlliance(1 - player, type, true);
					}
				}
				final int owner = this.who == Holder.ALLY ? 1 : 0;
				final CUnit unit = game.place(
						this.who == Holder.UNIT ? "x0u1" : this.who == Holder.SUMMONED ? "x0u2" : "Xh01", owner, 1500, 1500);
				this.holder = unit.getHandleId();
				game.place("Xh01", 1 - owner, 1500, 1650);
				game.place("x0c1", 2, 1900, 1500);
				game.place("x0t1", 2, 1580, 1500);
				game.place("x0z1", owner, 1400, 1450);
				game.place("x0s1", PASSIVE, 1500, 1250);
			}
			final CUnit unit = game.game.getUnit(this.holder);
			if (step == 5) {
				final CAbilityInventory bag = unit.getInventoryData();
				unit.setLife(game.game, 800);
				bag.giveItem(game.game, unit, game.game.createItem(War3ID.fromString("xs02"), 1500, 1500), 0, false);
				for (int i = 1; i < (this.state == State.FULL ? 6 : 2); i++) {
					bag.giveItem(game.game, unit, game.game.createItem(War3ID.fromString("xs01"), 1500, 1500), i, false);
				}
				game.game.createItem(War3ID.fromString(
						this.act == Act.GET_A_RUNE ? "xs03" : this.act == Act.GET_A_STACK ? "xs02" : "xs05"), 1440, 1560);
				if (this.who == Holder.ILLUSION) {
					unit.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
				}
			}
			if (step == HELD) {
				hold(game, unit);
			}
			if (step == (ORDERED - 4)) {
				if (this.state == State.SWINGING) {
					game.order(unit, "CAbilityAttack", OrderIds.attack, game.unit("x0t1", 2, 0).getHandleId(), false);
				}
				if (this.state == State.CASTING) {
					game.order(unit, "AHtb", OrderIds.thunderbolt, game.unit("x0t1", 2, 0).getHandleId(), false);
				}
			}
			if ((step == (HELD + 60)) && (this.state == State.PAUSED)) {
				pause(game, false);
			}
			if (step == ORDERED) {
				act(game, unit);
			}
			if ((step == 120) && (this.state == State.LOADED)) {
				game.order(game.unit("x0z1", unit.getPlayerIndex(), 0), "Adro", OrderIds.unloadall, 1400, 1500, false);
			}
		}

		private void pause(final ContinuedGame game, final boolean paused) {
			game.call("PauseUnit", game.game.getUnit(this.holder), paused);
		}

		private void hold(final ContinuedGame game, final CUnit unit) {
			final CUnit caster = game.unit("x0c1", 2, 0);
			switch (this.state) {
			case STUNNED:
				game.order(caster, "AHtb", OrderIds.thunderbolt, this.holder, false);
				break;
			case ASLEEP:
				game.order(caster, "AUsl", OrderIds.sleep, this.holder, false);
				break;
			case HEXED:
				game.order(caster, "Aply", OrderIds.polymorph, this.holder, false);
				break;
			case CYCLONED:
				game.order(caster, "Acyc", OrderIds.cyclone, this.holder, false);
				break;
			case PAUSED:
				pause(game, true);
				break;
			case LOADED:
				game.order(game.unit("x0z1", unit.getPlayerIndex(), 0), "Aloa", OrderIds.load, this.holder, false);
				break;
			case DEAD:
				unit.kill(game.game);
				break;
			default:
				break;
			}
		}

		private void act(final ContinuedGame game, final CUnit unit) {
			CAbilityInventory found = null;
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilityInventory) {
					found = (CAbilityInventory) ability;
				}
			}
			if (found == null) {
				return;
			}
			final int bag = found.getHandleId();
			final CItem first = found.getItemInSlot(0);
			final int held = first == null ? 0 : first.getHandleId();
			final CUnit shop = game.unit("x0s1", PASSIVE, 0);
			switch (this.act) {
			case GET:
			case GET_A_STACK:
			case GET_A_RUNE:
				for (final CItem item : game.game.getItems()) {
					if (!item.isHidden()) {
						game.command(0, to -> to.issueTargetOrder(this.holder, bag, OrderIds.getitem, item.getHandleId(), false));
						break;
					}
				}
				break;
			case USE:
				game.command(0, to -> to.issueImmediateOrder(this.holder, bag, OrderIds.itemuse00, false));
				break;
			case DROP:
				game.command(0, to -> to.issueDropItemAtPointOrder(this.holder, bag, OrderIds.dropitem, held, 1400, 1600, false));
				break;
			case GIVE:
				final int friend = game.unit("Xh01", 1 - unit.getPlayerIndex(), 0).getHandleId();
				game.command(0, to -> to.issueDropItemAtTargetOrder(this.holder, bag, OrderIds.dropitem, held, friend, false));
				break;
			case SWAP:
				game.command(0, to -> to.issueTargetOrder(this.holder, bag, 852002 + 3, held, false));
				break;
			case PAWN:
				game.command(0,
						to -> to.issueDropItemAtTargetOrder(this.holder, bag, OrderIds.dropitem, held, shop.getHandleId(), false));
				break;
			default:
				game.command(0, to -> to.issueImmediateOrder(shop.getHandleId(), ContinuedGame.ability(shop, "CAbilitySellItems"),
						War3ID.fromString("xs05").getValue(), false));
				break;
			}
		}

		private String look(final ContinuedGame game) {
			final StringBuilder look = new StringBuilder();
			final CUnit holder = game.game.getUnit(this.holder);
			for (final CUnit unit : new CUnit[] { holder, game.unit("Xh01", this.who == Holder.ALLY ? 0 : 1, 0) }) {
				look.append(unit == holder ? "has " : " friend ");
				final CAbilityInventory bag = unit == null ? null : unit.getInventoryData();
				for (int slot = 0; slot < 6; slot++) {
					final CItem item = bag == null ? null : bag.getItemInSlot(slot);
					look.append(item == null ? "-" : name(item));
				}
			}
			look.append(" ground ");
			for (final CItem item : game.game.getItems()) {
				if (!item.isHidden() && !item.isDead()) {
					look.append(name(item));
				}
			}
			return look.toString();
		}

		private static String name(final CItem item) {
			return item.getTypeId().toString().substring(3) + (item.getCharges() > 0 ? "x" + item.getCharges() : "") + " ";
		}
	}

	/** What the order comes to for a holder that nothing keeps from it, "" for what it cannot do in its state. */
	private static String done(final Holder who, final State state, final Act act) {
		final String rest = state == State.FULL ? "1 1 1 1 1 " : "1 ----";
		switch (act) {
		case GET:
			return state == State.FULL ? "" : "has 2x2 1 5 --- friend ------ ground ";
		case GET_A_STACK:
			return "has 2x4 " + rest + " friend ------ ground ";
		case GET_A_RUNE:
			// A unit that cannot use items carries the rune like any other item.
			return who != Holder.UNIT ? "has 2x2 " + rest + " friend ------ ground "
					: state == State.FULL ? "" : "has 2x2 1 3x1 --- friend ------ ground ";
		case USE:
			return (who == Holder.UNIT) || (state == State.HEXED) ? "" : "has 2x1 " + rest + " friend ------ ground 5 ";
		case DROP:
			return "has -" + rest + " friend ------ ground 2x2 5 ";
		case GIVE:
			return "has -" + rest + " friend 2x2 ----- ground 5 ";
		case SWAP:
			return state == State.FULL ? "has 1 1 1 2x2 1 1  friend ------ ground 5 " : "has -1 -2x2 -- friend ------ ground 5 ";
		case PAWN:
			return "has -" + rest + " friend ------ ground 5 ";
		default:
			if (who == Holder.ALLY) {
				return "has 2x2 " + rest + " friend 5 ----- ground 5 ";
			}
			return (state == State.FULL) || (state == State.LOADED) ? "" : "has 2x2 1 5 --- friend ------ ground 5 ";
		}
	}

	private static boolean isKeptFrom(final Holder who, final State state, final Act act) {
		if ((act == Act.BUY) && (who == Holder.ALLY)) {
			return false;
		}
		// Measured on 1.29: a unit that a script paused takes no order, and the order is not kept for later.
		return (state == State.DEAD) || ((who == Holder.ILLUSION) && (act != Act.SWAP)) || ((state == State.PAUSED) && (act != Act.USE) && (act != Act.BUY));
	}

	private static List<Act> acts(final Holder who) {
		final List<Act> acts = new ArrayList<>(List.of(Act.values()));
		if (who == Holder.ILLUSION) {
			// Whether a shop sells to an illusion is not measured.
			acts.remove(Act.BUY);
		}
		return acts;
	}

	@ParameterizedTest
	@EnumSource(Holder.class)
	void theOrderIsCarriedOutOrNothingChanges(final Holder who) throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final Act act : acts(who)) {
			for (final State state : State.values()) {
				if ((who == Holder.ILLUSION) && (state == State.DEAD)) {
					continue;
				}
				final Scene scene = new Scene(who, state, act);
				final ContinuedGame game = new ContinuedGame(scene);
				game.playTo(ORDERED);
				final String before = scene.look(game);
				game.playTo(END);
				final String done = isKeptFrom(who, state, act) ? "" : done(who, state, act);
				final String expected = done.isEmpty() ? before : done;
				if (!scene.look(game).equals(expected)) {
					faults.add(act + " " + state + ": " + scene.look(game) + ", not " + expected);
				}
				final int gold = ((act == Act.BUY) && !done.isEmpty() ? 1900 : 2000)
						+ ((act == Act.PAWN) && !done.isEmpty() ? 50 : 0);
				if (gold != (game.game.getPlayer(0).getGold() + game.game.getPlayer(1).getGold())) {
					faults.add(act + " " + state + ": the gold is not " + gold);
				}
				game.close();
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@ParameterizedTest
	@EnumSource(Holder.class)
	void goesOnTheSameAfterALoad(final Holder who) throws IOException {
		for (final Act act : acts(who)) {
			for (final State state : State.values()) {
				assertEquals("", ContinuedGame.differencesSavedAt(new Scene(who, state, act), END, ORDERED - 2, ORDERED + 2,
						ORDERED + 20), act + " " + state);
			}
		}
	}
}
