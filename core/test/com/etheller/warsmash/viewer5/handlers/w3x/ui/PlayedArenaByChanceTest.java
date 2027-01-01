package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * The console of the Hero Arena scheme under a finger that taps, rests, drags and lets go anywhere, beside one on the
 * stick, while the heroes, the courier and the enemies die, rise, are stunned, silenced, turned to sheep, hidden,
 * boarded and given away. Who is ordered and at whom always fits the game as it is, and nothing stays held.
 */
class PlayedArenaByChanceTest {
	private static final int SEEDS = 300;
	private static final int WATCHED_SEEDS = 100;
	private static final int ACTS = 150;
	private static final StateModBuffType[] STATES = { StateModBuffType.STUN, StateModBuffType.DISABLE_SPELLS,
			StateModBuffType.POLYMORPHED, StateModBuffType.INVISIBLE, StateModBuffType.UNSELECTABLE,
			StateModBuffType.SLEEPING, StateModBuffType.INVULNERABLE };

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private static Object replayCommands() {
		try {
			return TestObjects.allocate(
					Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayViewerCommands"));
		}
		catch (final ClassNotFoundException exc) {
			throw new AssertionError(exc);
		}
	}

	private enum Kind {
		PLAYED, LOADED, REPLAY, OBSERVER
	}

	private static PickupWorld world(final Random random) throws IOException {
		final PickupWorld world = PlayedCard.world();
		PlayedTouchTest.ready(world, world.unit("Xh02", 0, 700, 700));
		PlayedTouchTest.ready(world, world.unit("Xh02", 0, 900, 900));
		PlayedTouchTest.ready(world, world.unit("Xh02", 1, 1100, 900));
		PlayedTouchTest.give(world, world.unit("xc01", 0, 800, 600), "xi02");
		world.unit("xf04", 0, 900, 700);
		world.unit("xs02", 0, 1000, 600);
		world.unit("xt01", 0, 700, 850);
		world.unit("Xh01", 2, 1000, 750);
		world.unit("xf04", 2, 1200, 700);
		world.unit("xf04", 2, 600, 600);
		for (final CUnit unit : new ArrayList<>(world.game().getUnits())) {
			final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
			if ((move != null) && random.nextBoolean()) {
				new CPlayerUnitOrderExecutor(world.game(), unit.getPlayerIndex()).issuePointOrder(unit.getHandleId(),
						move.getHandleId(), OrderIds.move, 600 + random.nextInt(800), 450 + random.nextInt(400), false);
			}
		}
		world.steps(5);
		return world;
	}

	private final class Play {
		private final Kind kind;
		private final PlayedCard card;
		private final MeleeUI ui;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private final List<String> wrong = new ArrayList<>();
		private final Map<Integer, Boolean> walkedByStick = new HashMap<>();
		private final float[][] down = new float[2][];
		private boolean changed;
		private boolean stickCalls;

		private Play(final PlayedCard card, final int seed, final Kind kind) {
			this.kind = kind;
			this.card = card;
			this.ui = card.ui;
			this.random = new Random(seed);
			card.jumpPlaces();
			this.game = card.world.game();
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			TestObjects.set(card.stage.viewer, "units", this.units);
			TestObjects.set(this.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			for (final CUnit unit : new ArrayList<>(this.game.getUnits())) {
				final RenderUnit shown = card.shown(unit);
				card.stage.viewer.things.put(shown, new Vector2(unit.getX(), unit.getY()));
				this.units.add(shown);
			}
			if (kind == Kind.REPLAY) {
				TestObjects.set(card.stage.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
			}
			else if (kind == Kind.OBSERVER) {
				TestObjects.set(this.game.getPlayer(0), "observer", true);
				for (final RenderUnit unit : this.units) {
					if (unit.getSimulationUnit().getPlayerIndex() == 0) {
						unit.getSimulationUnit().changeOwner(this.game, 1, true);
					}
				}
			}
			final Object takesOrders = kind == Kind.REPLAY ? replayCommands() : card.orders;
			PlayedTouchTest.watchOrders(card, (CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
						given(method.getName(), arguments);
						return method.invoke(takesOrders, arguments);
					}));
			card.grid();
			this.ui.input.selectUnits(new ArrayList<>(List.of(this.units.get(0))));
			TestObjects.set(this.ui, "userUIEnabled", true);
		}

		private void given(final String how, final Object[] arguments) {
			if (!how.startsWith("issue") || (arguments.length < 3)) {
				return;
			}
			if (this.kind == Kind.REPLAY) {
				// The commands of a replay drop it.
				return;
			}
			if (this.kind == Kind.OBSERVER) {
				this.wrong.add(how + " by one who watches");
			}
			final int[] units = arguments[0] instanceof int[] ? (int[]) arguments[0] : new int[] { (int) arguments[0] };
			final int order = (int) arguments[2];
			for (int i = 0; i < units.length; i++) {
				final CUnit unit = this.game.getUnit(units[i]);
				if (unit == null) {
					this.wrong.add("order " + order + " to nobody");
					continue;
				}
				this.walkedByStick.put(units[i], this.stickCalls && (order == OrderIds.move));
				PlayedArenaByChanceTest.this.reached.add("order " + order + (this.stickCalls ? " of the stick" : ""));
				if (this.changed) {
					continue;
				}
				final int ability = arguments[1] instanceof int[] ? ((int[]) arguments[1])[i] : (int) arguments[1];
				// The stick stops what it walked, which by then may be dead or another's; the game takes no such order.
				// So does a unit whose sharing ended among several that are selected.
				if ((order != OrderIds.stop) && ((order != OrderIds.smart) || (this.ui.selectedUnits.size() == 1)) && (unit.isDead() || !mine(unit))) {
					this.wrong.add("order " + order + " to a dead or foreign " + unit.getTypeId());
				}
				if ((ability != 0) && !unit.getAbilities().contains(this.game.getAbility(ability))) {
					this.wrong.add("order " + order + " with an ability " + unit.getTypeId() + " has not");
				}
				if (how.equals("issueTargetOrder") && (order == OrderIds.attack)) {
					final CUnit target = this.game.getUnit((int) arguments[3]);
					if ((target == null) || target.isDead() || target.isHidden() || (target == unit)) {
						this.wrong.add("attack on " + (target == null ? "nothing" : target.getTypeId() + " that is gone"));
					}
				}
			}
		}

		private boolean watches() {
			return (this.kind == Kind.REPLAY) || (this.kind == Kind.OBSERVER);
		}

		private boolean mine(final CUnit unit) {
			return (unit.getPlayerIndex() == 0)
					|| this.game.getPlayer(unit.getPlayerIndex()).hasAlliance(0, CAllianceType.SHARED_CONTROL);
		}

		private void frame() {
			this.ui.commands.frames().inputsChanged();
			this.ui.infoPanel.updateBuildTimeIndicators();
			this.ui.selectLostArenaHero(0.03f);
			TestObjects.call(this.ui, "reselectRevivedArenaHero", new Class<?>[0]);
			this.card.frame();
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.card.steps(1);
				this.changed = false;
				frame();
			}
		}

		private float[] place() {
			if (this.random.nextInt(3) == 0) {
				final RenderUnit unit = this.units.get(this.random.nextInt(this.units.size()));
				return this.card.pixel(unit.getX(), unit.getY());
			}
			final List<float[]> places = new ArrayList<>();
			for (final HudStage.Part part : this.card.stage.fingers.windows.hud.parts()) {
				if (part.name.startsWith("arena") && !part.name.equals("arena stick")) {
					places.add(this.card.stage.fingers.middle(part.at));
				}
			}
			final float[] at = new float[2];
			if (this.ui.arenaHud.partScreenPoint("courier", 0, at)) {
				places.add(at);
				places.add(at);
			}
			return places.get(this.random.nextInt(places.size()));
		}

		private String finger() {
			final GameFingers fingers = this.card.stage.fingers;
			final float[] at = place();
			final String where = "@" + Math.round(at[0]) + "," + Math.round(at[1]);
			if (this.down[0] == null) {
				fingers.down(0, at);
				if (this.random.nextInt(3) > 0) {
					fingers.up(0, at);
					PlayedArenaByChanceTest.this.reached.add("tap");
					return "tap" + where;
				}
				this.down[0] = at;
				return "down" + where;
			}
			if (this.random.nextInt(3) == 0) {
				final float[] end = this.random.nextBoolean() ? at
						: new float[] { this.down[0][0] + this.random.nextInt(160) - 80, this.down[0][1] + this.random.nextInt(160) - 80 };
				fingers.glide(0, this.down[0], end);
				this.down[0] = end;
				return "glide@" + Math.round(end[0]) + "," + Math.round(end[1]);
			}
			if (this.random.nextInt(6) == 0) {
				fingers.cancel(0);
				this.down[0] = null;
				return "cancel";
			}
			fingers.up(0, this.down[0]);
			this.down[0] = null;
			return "up";
		}

		private String stick() {
			final GameFingers fingers = this.card.stage.fingers;
			final float[] middle = fingers.middle(fingers.windows.hud.part("arena stick").at);
			this.stickCalls = true;
			try {
				if (this.down[1] == null) {
					fingers.down(1, middle);
					this.down[1] = middle;
				}
				if (this.random.nextInt(3) == 0) {
					fingers.up(1, this.down[1]);
					this.down[1] = null;
					return "stick off";
				}
				final double way = this.random.nextDouble() * 2 * Math.PI;
				final float[] to = { middle[0] + (float) (100 * Math.cos(way)), middle[1] + (float) (100 * Math.sin(way)) };
				fingers.glide(1, this.down[1], to);
				this.down[1] = to;
				fingers.pass(this.random.nextInt(300));
				return "stick";
			}
			finally {
				this.stickCalls = false;
			}
		}

		private String befall() {
			final RenderUnit shown = this.random.nextBoolean() || (this.ui.selectedUnit == null)
					? this.units.get(this.random.nextInt(this.units.size())) : this.ui.selectedUnit;
			final CUnit unit = shown.getSimulationUnit();
			final String who = " " + unit.getTypeId() + " of " + unit.getPlayerIndex();
			this.changed = true;
			if (unit.isDead()) {
				if (unit.isHero()) {
					unit.reviveHeroAtPoint(this.game, 800, 800, false);
					PlayedArenaByChanceTest.this.reached.add("revived");
					return "revive" + who;
				}
				return "nothing";
			}
			switch (this.random.nextInt(9)) {
			case 0:
			case 1:
				unit.kill(this.game);
				return "kill" + who;
			case 2:
				unit.changeOwner(this.game, this.kind == Kind.OBSERVER ? 1 : this.random.nextInt(3), true);
				return "give" + who + " to " + unit.getPlayerIndex();
			case 3:
				unit.setHidden(!unit.isHidden());
				return "hide" + who;
			case 4:
				if (this.kind == Kind.OBSERVER) {
					return "nothing";
				}
				final boolean shared = this.game.getPlayer(1).hasAlliance(0, CAllianceType.SHARED_CONTROL);
				for (final CAllianceType type : new CAllianceType[] { CAllianceType.SHARED_CONTROL, CAllianceType.PASSIVE }) {
					this.game.getPlayer(1).setAlliance(0, type, !shared);
				}
				return "share " + !shared;
			case 5:
				if (unit.getHeroData() != null) {
					unit.getHeroData().setSkillPoints(this.random.nextInt(3));
				}
				return "points" + who;
			case 6:
				final CUnit carrier = this.units.get(6).getSimulationUnit();
				if ((unit != carrier) && !unit.isHidden() && !carrier.isDead()) {
					for (final CAbility ability : carrier.getAbilities()) {
						if (ability.getAlias().toString().equals("Aloa")) {
							this.card.world.orders().issueTargetOrder(carrier.getHandleId(), ability.getHandleId(), OrderIds.load, unit.getHandleId(), false);
							return "board" + who;
						}
					}
				}
				return "nothing";
			default:
				final StateModBuffType state = STATES[this.random.nextInt(STATES.length)];
				final StateModBuff buff = new StateModBuff(state, 1);
				unit.addStateModBuff(buff);
				unit.computeUnitState(this.game, state);
				PlayedArenaByChanceTest.this.reached.add(state.toString());
				return state + who;
			}
		}

		/** What a touch of a player would change. */
		private String state() {
			if (!watches()) {
				return "";
			}
			final StringBuilder state = new StringBuilder();
			for (final RenderUnit shown : this.units) {
				final CUnit unit = shown.getSimulationUnit();
				state.append(unit.getCurrentOrderId()).append(' ').append(unit.getOrderQueue().size()).append(' ');
				if (unit.getHeroData() != null) {
					state.append(unit.getHeroData().getSkillPoints()).append(' ');
				}
			}
			return state.toString();
		}

		private String recover() {
			this.changed = true;
			for (final RenderUnit shown : this.units) {
				for (final StateModBuffType state : STATES) {
					shown.getSimulationUnit().removeAllStateModBuffs(state);
					shown.getSimulationUnit().computeUnitState(this.game, state);
				}
				shown.getSimulationUnit().setMana(100);
			}
			return "recover";
		}

		private String act() {
			final int chance = this.random.nextInt(100);
			if (chance < 67) {
				final String before = state();
				final String what = chance < 55 ? finger() : stick();
				this.card.orders.publishDelayedActions();
				if (watches() && !before.equals(state())) {
					this.wrong.add("a game that is only watched was changed");
				}
				return what;
			}
			if (chance < 75) {
				this.card.stage.fingers.pass(this.random.nextInt(700));
				return "wait";
			}
			if (chance < 88) {
				step(1 + this.random.nextInt(5));
				return "step";
			}
			return chance < 97 ? befall() : recover();
		}

		private String fault() {
			if (!this.wrong.isEmpty()) {
				return this.wrong.get(0);
			}
			PlayedTouchTest.held(this.card, PlayedArenaByChanceTest.this.reached);
			if ((this.ui.activeCommand != null) && !this.ui.selectedUnits.contains(this.ui.activeCommandUnit)) {
				return "a command of a unit that is not selected";
			}
			if (this.changed || watches()) {
				return "";
			}
			final CUnit hero = this.ui.arenaHudBuyer();
			if (hero != null) {
				if (hero.getPlayerIndex() != 0) {
					return "the hero is another player's";
				}
			}
			for (final RenderUnit unit : this.ui.selectedUnits) {
				if (unit.getSimulationUnit().isDead()) {
					return "a dead unit is selected";
				}
				if (unit.getSimulationUnit().getInventoryData() != null && !unit.getSimulationUnit().isHero()) {
					PlayedArenaByChanceTest.this.reached.add("courier");
				}
			}
			return "";
		}

		private String run() {
			step(1);
			try {
				for (int i = 0; i < ACTS; i++) {
					this.done.add(act());
					final String fault = fault();
					if (!fault.isEmpty()) {
						return fault + told();
					}
				}
				final GameFingers fingers = this.card.stage.fingers;
				if (this.down[0] != null) {
					fingers.up(0, this.down[0]);
				}
				this.stickCalls = true;
				if (this.down[1] != null) {
					fingers.up(1, this.down[1]);
				}
				fingers.pass(1500);
				this.stickCalls = false;
				step(3);
				fingers.pass(100);
				final List<String> left = PlayedTouchTest.left(this.card);
				if (!left.isEmpty()) {
					return "left " + left + told();
				}
				for (final RenderUnit unit : this.units) {
					final CUnit walks = unit.getSimulationUnit();
					if (!walks.isDead() && mine(walks) && this.walkedByStick.getOrDefault(walks.getHandleId(), false)
							&& (walks.getCurrentOrderId() == OrderIds.move)) {
						return walks.getTypeId() + " walks on" + told();
					}
				}
				return "";
			}
			catch (final RuntimeException | AssertionError exc) {
				final StringBuilder at = new StringBuilder(exc.toString());
				for (int j = 0; (j < 9) && (j < exc.getStackTrace().length); j++) {
					at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
							.append(exc.getStackTrace()[j].getLineNumber());
				}
				return at + told();
			}
		}

		private String told() {
			return " after " + this.done.subList(Math.max(0, this.done.size() - 16), this.done.size());
		}
	}

	@Test
	void whateverIsPressedInTheArenaFitsTheGame() throws IOException {
		play(Kind.PLAYED, SEEDS);
		assertTrue(this.reached.containsAll(List.of("tap", "wheel", "stick", "attackHeld", "carrying", "courier",
				"revived", "order " + OrderIds.attack, "order " + OrderIds.thunderbolt)), this.reached.toString());
	}

	@Test
	void alsoInALoadedGame() throws IOException {
		play(Kind.LOADED, WATCHED_SEEDS);
		assertTrue(this.reached.containsAll(List.of("tap", "wheel", "stick", "order " + OrderIds.attack,
				"order " + OrderIds.thunderbolt)), this.reached.toString());
	}

	@Test
	void whoWatchesAReplayOrdersNobody() throws IOException {
		play(Kind.REPLAY, WATCHED_SEEDS);
		assertTrue(this.reached.contains("tap"), this.reached.toString());
	}

	@Test
	void whoObservesAGameOrdersNobody() throws IOException {
		play(Kind.OBSERVER, WATCHED_SEEDS);
		assertTrue(this.reached.contains("tap"), this.reached.toString());
	}

	private void play(final Kind kind, final int seeds) throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < seeds; seed++) {
			PickupWorld world = world(new Random(seed));
			if (kind == Kind.LOADED) {
				world = world.savedAndLoaded();
			}
			try (PlayedCard card = new PlayedCard(this.saves, TouchLayout.HERO_ARENA, world)) {
				final String fault = new Play(card, seed, kind).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		System.out.println("REACHED " + kind + " " + this.reached);
		assertEquals("", String.join("\n", faults));
	}
}
