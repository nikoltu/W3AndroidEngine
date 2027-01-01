package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * Two players hurt a unit of a third in the same step. The one whose hit takes the last of its life has killed it: that
 * player alone gets the kill, the gold and the experience, there is one death event, and it is hurt no more after it.
 */
class KillInTheSameStepTest {
	private static final int TOGETHER = 82;
	private static final int END = 150;
	private static final int EXPERIENCE = 40;
	private static final float SPARE = 50000;

	/** What hurts, with the ability of the one that does it. */
	enum Source {
		BLOW("Aatk"), SPLASH("Aatk"), SPELL("ANfd"), AREA("AUfn"), CHAIN("ANfl"), ACID("ANab"), POISON("AEsh"), IMMOLATION("Apig"),
		SHIELD("Alsh"), DRAIN("ANdr"), BLIZZARD("AHbz"), THORNS("AUts"), SCRIPT("AInv");

		private final String ability;

		Source(final String ability) {
			this.ability = ability;
		}
	}

	/** What a script does to the unit in the events of a hit. */
	enum Act {
		OTHER_KILLS, OTHER_HURTS, KILLED, NO_LIFE, HEALED, REMOVED
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED, JassGameEventsWar3.EVENT_UNIT_STATE_LIMIT,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH };

	private static final class Hit {
		final int by;
		final float amount;

		Hit(final int by, final float amount) {
			this.by = by;
			this.amount = amount;
		}
	}

	private static final class Scene extends AttackInItsEventsTest.Fight {
		private final Source[] sources;
		private final int[] begins;
		private final boolean hero;
		private final float life;
		private final CUnit[] by = new CUnit[2];
		private final CUnit[] heroes = new CUnit[2];
		private CUnit victim;
		final List<Hit> hits = new ArrayList<>();
		final List<Integer> hitSteps = new ArrayList<>();
		/** The players of the killers, or -1 for nobody. */
		final List<Integer> killers = new ArrayList<>();
		int hurtAfterDeath;
		private JassGameEventsWar3 event;
		private Act act;
		private boolean acted;

		Scene(final Source first, final int firstBegins, final Source second, final int secondBegins, final boolean hero,
				final float life) {
			this.sources = new Source[] { first, second };
			this.begins = new int[] { firstBegins, secondBegins };
			this.hero = hero;
			this.life = life;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			final String man = OldSaveWorld.FIGHTER + "\nbountyplus=" + AttackInItsEventsTest.BOUNTY
					+ "\nregenHP=0\nacquire=0\nmanaN=4000\nmana0=4000\nHP=60000\ncool1=20\n";
			for (final Source source : Source.values()) {
				text.append("[x0s" + (char) ('a' + source.ordinal()) + "]\n" + man
						+ (source == Source.SPLASH ? "rangeN1=700\nMissilespeed=700\nweapTp1=msplash\nMissileHoming=1\nFarea1=250\nHarea1=250\nQarea1=250\nsplashTargs1=ground\n"
								: source == Source.BLOW ? "" : "weapsOn=0\n")
						+ "abilList=" + (source.ability.equals("Aatk") ? "AInv" : source.ability) + "\n");
			}
			return text + "[x0v1]\n" + man.replace("cool1=20", "cool1=1") + "abilList=AInv\n[x0v2]\n" + man + "weapsOn=0\nabilList=AInv\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities().replaceFirst("(?s)\\[ANab\\].*", ""));
			spell(text, "ANfd", "DataA1=0", "DataB1=1", "DataC1=50");
			spell(text, "AUfn", "Area1=100", "DataA1=40", "DataB1=20");
			spell(text, "ANfl", "Area1=300", "DataA1=70", "DataB1=3", "DataC1=500", "DataD1=300");
			spell(text, "ANab", "DataD1=12", "DataE1=5", "DataF1=0.5", "Area1=100");
			spell(text, "AEsh", "DataA1=10", "DataB1=0.5", "DataC1=0", "DataD1=0", "DataE1=60");
			spell(text, "Apig", "Dur1=1", "HeroDur1=1", "Area1=300", "DataA1=9");
			spell(text, "Alsh", "Area1=300", "DataA1=30");
			spell(text, "ANdr", "Area1=900", "DataA1=15", "DataB1=0", "DataC1=0.5", "DataD1=0", "DataE1=0");
			spell(text, "AHbz", "Area1=150", "DataA1=3", "DataB1=30", "DataC1=6", "DataD1=0", "DataE1=0", "DataF1=1000");
			spell(text, "AUts", "DataA1=0.5", "DataB1=1", "DataC1=0");
			return text.toString();
		}

		private static void spell(final StringBuilder text, final String code, final String... data) {
			text.append("\n[").append(code).append("]\ncode=").append(code).append("\nlevels=1\nRng1=1000\nCast1=0\n"
					+ (String.join("", data).contains("Dur1") ? "" : "Dur1=20\nHeroDur1=20\n")
					+ "Cost1=0\nCool1=60\nMissilespeed=700\nMissileHoming=1\ntargs1=ground,structure,enemy,friend,self,neutral\n"
					+ "BuffID1=B" + code.substring(1) + ",C" + code.substring(1) + "\nEfctID1=Xx01\n")
					.append(String.join("\n", data));
		}

		@Override
		String script() {
			return "type unitstate extends handle\ntype limitop extends eventid\nnative GetEventDamage takes nothing returns real\n"
					+ "native TriggerRegisterUnitStateEvent takes trigger t, unit u, unitstate s, limitop o, real r returns event\n"
				 + super.script().replace(
					"call Say(\"event", "if GetHandleId(GetTriggerEventId()) == " + JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED.getHandleId()
							+ " then\ncall Say(\"hurt \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(other)) + \" \" + R2S(GetEventDamage()))\nendif\ncall Say(\"event");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.victim = ShopsInTheirEventsTest.put(game, this.hero ? "Xh01" : "x0v" + (has(Source.THORNS) ? 1 : 2), 1, 1200, 1200);
				this.victim.setMaximumLife((int) SPARE);
				this.victim.setLife(game.game, SPARE);
				for (int i = 0; i < 2; i++) {
					final int player = i * 2;
					game.game.getPlayer(1).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
					this.heroes[i] = ShopsInTheirEventsTest.put(game, "Xh01", player, 700, 600 + (i * 1200));
					if (this.sources[i] == null) {
						this.by[1] = ShopsInTheirEventsTest.put(game, "x0s" + (char) ('a' + Source.SCRIPT.ordinal()), 2, 1200, 900);
						game.call("TriggerRegisterUnitStateEvent", handle(game, "trigger", game.global("heard")), this.victim,
								handle(game, "unitstate", CUnitState.LIFE), handle(game, "limitop", CLimitOp.LESS_THAN), 1f);
					}
					if (this.sources[i] != null) {
						this.by[i] = ShopsInTheirEventsTest.put(game, "x0s" + (char) ('a' + this.sources[i].ordinal()), player, 1200,
								1200 + (i == 0 ? 90 : -90));
					}
				}
			}
			for (int i = 0; i < 2; i++) {
				if ((this.sources[i] != null) && (step == this.begins[i])) {
					begin(game, this.sources[i], this.by[i]);
				}
			}
			if ((step == (TOGETHER - 1)) && (this.life > 0)) {
				this.victim.setLife(game.game, this.life);
			}
		}

		private static HandleJassValue handle(final ContinuedGame game, final String type, final Object value) {
			return new HandleJassValue((HandleJassType) game.game.getGlobalScope().parseType(type), value);
		}

		private boolean has(final Source source) {
			return (this.sources[0] == source) || (this.sources[1] == source);
		}

		private void begin(final ContinuedGame game, final Source source, final CUnit by) {
			final int target = this.victim.getHandleId();
			switch (source) {
			case BLOW:
			case SPLASH:
				game.order(by, "CAbilityAttack", OrderIds.attack, target, false);
				break;
			case THORNS:
				game.order(this.victim, "CAbilityAttack", OrderIds.attack, by.getHandleId(), false);
				break;
			case SPELL:
				game.order(by, "ANfd", OrderIds.fingerofdeath, target, false);
				break;
			case AREA:
				game.order(by, "AUfn", OrderIds.frostnova, target, false);
				break;
			case CHAIN:
				game.order(by, "ANfl", OrderIds.forkedlightning, target, false);
				break;
			case ACID:
				game.order(by, "ANab", OrderIds.acidbomb, target, false);
				break;
			case POISON:
				game.order(by, "AEsh", OrderIds.shadowstrike, target, false);
				break;
			case SHIELD:
				// It hurts those beside the one that has it.
				game.order(by, "Alsh", OrderIds.lightningshield, by.getHandleId(), false);
				break;
			case DRAIN:
				game.order(by, "ANdr", OrderIds.drain, target, false);
				break;
			case BLIZZARD:
				game.order(by, "AHbz", OrderIds.blizzard, this.victim.getX(), this.victim.getY(), false);
				break;
			case SCRIPT:
				this.victim.damage(game.game, by, new CGenericDamageFlags(false, false), CAttackType.CHAOS, CDamageType.UNIVERSAL,
						"WHOKNOWS", 25);
				break;
			default:
				break;
			}
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if ((this.victim == null) || (said.length < 3)) {
				return;
			}
			final boolean hurt = said[0].equals("hurt");
			final int unit = Integer.parseInt(said[hurt ? 1 : 2]);
			if (unit != this.victim.getScriptHandleId()) {
				return;
			}
			if (!hurt && (this.act != null) && !this.acted && (game.game.getGameTurnTick() >= TOGETHER)
					&& (Integer.parseInt(said[1]) == this.event.getHandleId())) {
				this.acted = true;
				act(game);
			}
			if (hurt) {
				if (Float.parseFloat(said[3]) > 0) {
					this.hits.add(new Hit(playerOf(game, Integer.parseInt(said[2])), Float.parseFloat(said[3])));
					this.hitSteps.add(game.game.getGameTurnTick());
					if (!this.killers.isEmpty()) {
						this.hurtAfterDeath++;
					}
				}
			}
			else if (Integer.parseInt(said[1]) == JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH.getHandleId()) {
				this.killers.add(playerOf(game, Integer.parseInt(said[3])));
			}
		}

		private void act(final ContinuedGame game) {
			switch (this.act) {
			case OTHER_KILLS:
			case OTHER_HURTS:
				this.victim.damage(game.game, this.by[1], new CGenericDamageFlags(false, false), CAttackType.CHAOS, CDamageType.UNIVERSAL,
						"WHOKNOWS", this.act == Act.OTHER_KILLS ? 1000 : 1);
				break;
			case KILLED:
				game.call("KillUnit", this.victim);
				break;
			case NO_LIFE:
				game.call("SetWidgetLife", this.victim, 0f);
				break;
			case HEALED:
				game.call("SetWidgetLife", this.victim, 20000f);
				break;
			default:
				game.game.removeUnit(this.victim);
				break;
			}
		}

		private static int playerOf(final ContinuedGame game, final int id) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getScriptHandleId() == id) {
					return unit.getPlayerIndex();
				}
			}
			return -1;
		}

		List<Hit> hitsTogether() {
			final List<Hit> together = new ArrayList<>();
			for (int i = 0; i < this.hits.size(); i++) {
				if (this.hitSteps.get(i) == TOGETHER) {
					together.add(this.hits.get(i));
				}
			}
			return together;
		}

		/** The first step not before that one in which the player's hits hurt, or -1. */
		int firstHit(final int player, final int from) {
			for (int i = 0; i < this.hits.size(); i++) {
				if ((this.hits.get(i).by == player) && (this.hitSteps.get(i) >= (this.sources[player / 2] == Source.IMMOLATION ? TOGETHER : from))) {
					return this.hitSteps.get(i);
				}
			}
			return -1;
		}

		String wrong(final ContinuedGame game, final int killer) {
			final StringBuilder wrong = new StringBuilder();
			if (!this.killers.equals(killer == -2 ? List.of() : List.of(killer))) {
				wrong.append(" killed by ").append(this.killers).append(" instead of ").append(killer);
			}
			if ((killer != -2) && !this.victim.isDead()) {
				wrong.append(" alive");
			}
			// One killed as it is told that a hit is coming still hears that it took it.
			if ((this.hurtAfterDeath > 0) && (this.event != JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING)) {
				wrong.append(" hurt after death");
			}
			for (int i = 0; i < 2; i++) {
				final int player = i * 2;
				final int due = killer == player ? 1 : 0;
				final int kills = game.game.getPlayer(player).getScore(CPlayerScore.UNITS_KILLED);
				final int gold = game.game.getPlayer(player).getGold();
				final int experience = this.heroes[i].getHeroData().getXp();
				if ((kills != due) || (gold != (due * AttackInItsEventsTest.BOUNTY)) || (experience != (due * EXPERIENCE))) {
					wrong.append(" player ").append(player).append(" has ").append(kills).append(" kills, ").append(gold)
							.append(" gold, ").append(experience).append(" experience");
				}
			}
			return wrong.toString();
		}
	}

	private static void play(final Scene scene, final int end, final List<String> wrong, final String name, final Integer killer)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(scene);
		try {
			game.playTo(end);
			if (killer != null) {
				final String fault = scene.wrong(game, killer);
				if (!fault.isEmpty()) {
					wrong.add(name + ":" + fault);
				}
			}
		}
		finally {
			game.close();
		}
	}

	/** Lets both begin so that they hurt in the same step, or gives null if they cannot. */
	private static Scene timed(final Source first, final Source second, final boolean hero) throws IOException {
		final int[] begins = { 40, 40 };
		for (int attempt = 0; attempt < 6; attempt++) {
			final Scene measured = new Scene(first, begins[0], second, begins[1], hero, 0);
			play(measured, TOGETHER + 25, null, "", null);
			boolean together = true;
			for (int i = 0; i < (second == null ? 1 : 2); i++) {
				final int step = measured.firstHit(i * 2, begins[i]);
				if ((step < 0) || (step > (TOGETHER + 25))) {
					return null;
				}
				if (measured.sources[i] != Source.IMMOLATION) {
					begins[i] += TOGETHER - step;
					together &= step == TOGETHER;
				}
			}
			if (together) {
				return measured;
			}
		}
		return null;
	}

	@Test
	void whoTakesTheLastOfTheLifeHasKilled() throws IOException {
		final List<String> wrong = new ArrayList<>();
		final List<String> apart = new ArrayList<>();
		int scenes = 0;
		for (final boolean hero : new boolean[] { false, true }) {
			for (final Source first : Source.values()) {
				for (final Source second : Source.values()) {
					if (hero && ((first == Source.THORNS) || (second == Source.THORNS))) {
						continue;
					}
					final String name = first + "+" + second + (hero ? " HERO" : "");
					final Scene measured = timed(first, second, hero);
					if (measured == null) {
						apart.add(name);
						continue;
					}
					float before = 0;
					final List<Hit> hits = measured.hitsTogether();
					for (final Hit hit : hits) {
						// Life that this one's hit takes the last of.
						play(new Scene(first, measured.begins[0], second, measured.begins[1], hero, before + (hit.amount * 0.6f)), END,
								wrong, name + " by hit " + (hits.indexOf(hit) + 1) + " of " + hits.size(), hit.by);
						before += hit.amount;
						scenes++;
					}
				}
			}
		}
		// A second blow, buff or burn of the same kind takes the place of the first or keeps another time.
		assertTrue(scenes > 600, scenes + " scenes, apart " + apart);
		assertEquals("", String.join("\n", wrong));
	}

	/** The player who has killed, -1 for nobody and -2 if the unit does not die. */
	private static int killer(final JassGameEventsWar3 event, final Act act) {
		if ((event != JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING) && (event != JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED)) {
			// It has no life any more.
			return 0;
		}
		switch (act) {
		case OTHER_KILLS:
			return 2;
		case OTHER_HURTS:
			return 0;
		case KILLED:
		case NO_LIFE:
			return -1;
		default:
			return -2;
		}
	}

	@Test
	void whoKillsInTheEventsOfAHitHasKilled() throws IOException {
		final List<String> wrong = new ArrayList<>();
		for (final boolean hero : new boolean[] { false, true }) {
			for (final Source source : Source.values()) {
				if (hero && (source == Source.THORNS)) {
					continue;
				}
				final Scene measured = timed(source, null, hero);
				for (final JassGameEventsWar3 event : EVENTS) {
					for (final Act act : Act.values()) {
						final String name = source + (hero ? " HERO " : " ") + event + " " + act;
						final Scene scene = new Scene(source, measured.begins[0], null, 0, hero, 5);
						scene.event = event;
						scene.act = act;
						play(scene, END, wrong, name, killer(event, act));
						if (!scene.acted) {
							wrong.add(name + ": nothing was done");
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
	}
}
