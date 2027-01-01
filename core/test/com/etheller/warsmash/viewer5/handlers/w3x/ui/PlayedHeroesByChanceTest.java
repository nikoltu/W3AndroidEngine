package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Up to nine heroes of the player and of an ally that may share its units, workers and healers are chosen by the hero
 * buttons, the function keys and the idle workers' key, learn, aim and switch their autocasts at random, while they die,
 * rise, change sides or type, leave the bar, hide and get points. The bar, the idle workers and who is ordered are always
 * those of the game as it is.
 */
class PlayedHeroesByChanceTest {
	private static final int SEEDS = 300;
	private static final int ACTS = 120;
	private static final String[] TYPES = { "Xh02", "Xh01", "Xh02", "Xh01", "Xh02", "xw02", "xw02", "xs02", "xs02", "xb03" };
	private static final int[] KEYS = { Input.Keys.ESCAPE, Input.Keys.TAB, Input.Keys.TAB, Input.Keys.O, Input.Keys.S, Input.Keys.SPACE };

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();
	private int most;

	private final class Play {
		private final PlayedCard card;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private final List<String> wrong = new ArrayList<>();
		private boolean changed;
		private Boolean toggled;

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.random = new Random(seed);
			this.game = card.world.game();
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			TestObjects.set(card.stage.viewer, "units", this.units);
			for (int player = 0; player < 2; player++) {
				this.game.getPlayer(player).setGold(3000);
				this.game.getPlayer(player).setLumber(3000);
				this.game.getPlayer(player).setFoodCap(90);
			}
			bar();
			for (int i = 0; i < 16; i++) {
				final String type = TYPES[i % TYPES.length];
				final RenderUnit unit = card.seen(type, i < TYPES.length ? 0 : 1,
						500 + ((i % 8) * 220), 700 + ((i / 8) * 500));
				if (unit.getSimulationUnit().getHeroData() != null) {
					unit.getSimulationUnit().getHeroData().setSkillPoints(2);
				}
				if (type.equals("xw02")) {
					unit.getSimulationUnit().getClassifications().add(CUnitClassification.PEON);
				}
				this.units.add(unit);
			}
			try {
				final Constructor<?> made = Class
						.forName("com.etheller.warsmash.viewer5.handlers.w3x.camera.QuickPositions").getDeclaredConstructor();
				made.setAccessible(true);
				TestObjects.set(card.ui.getCameraManager(), "quickPositions", made.newInstance());
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
			final QueueIcon[] queue = new QueueIcon[7];
			for (int i = 0; i < queue.length; i++) {
				queue[i] = new QueueIcon("Queue" + i, null, null, i);
				queue[i].set(TestObjects.allocate(TextureFrame.class));
			}
			TestObjects.set(card.ui, "queueIconFrames", queue);
			// The ping of an attack on the player needs the graphics.
			TestObjects.set(card.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			TestObjects.set(card.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
						if ((arguments.length > 2) && (arguments[1] instanceof Integer) && (arguments[2] instanceof Integer)
								&& (arguments[0] instanceof Integer) && method.getName().startsWith("issue")) {
							given(method.getName(), (int) arguments[0], (int) arguments[1], (int) arguments[2]);
						}
						return method.invoke(card.orders, arguments);
					}));
		}

		private void bar() {
			final MeleeUI ui = this.card.ui;
			final HeroBarIcon[] icons = (HeroBarIcon[]) TestObjects.get(ui.groups, "heroBarIcons");
			for (int i = 0; i < icons.length; i++) {
				icons[i] = icon(i);
			}
			TestObjects.set(ui, "heroBar", new SimpleFrame("heroBar", null));
			TestObjects.set(ui, "idleWorkerIcon", icon(icons.length));
		}

		private HeroBarIcon icon(final int index) {
			final GameUI root = this.card.ui.rootFrame;
			final HeroBarIcon icon = new HeroBarIcon("hero" + index, root, null, index);
			icon.set(new TextureFrame("icon" + index, icon, false, null),
					new SimpleStatusBarFrame("life" + index, icon, true, true, 3),
					new SimpleStatusBarFrame("mana" + index, icon, true, true, 3));
			icon.setSkillPointFrames(new TextureFrame("points" + index, icon, false, null),
					new SingleStringFrame("number" + index, icon, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, null),
					null);
			return icon;
		}

		/** The heroes whose buttons the player should see, in their order. */
		private List<CUnit> heroes() {
			final List<CUnit> heroes = new ArrayList<>();
			int places = 0;
			for (int player = 0; player < 2; player++) {
				if (player == 1) {
					// the first three places are the player's own
					places = Math.max(0, 3 - heroes.size());
				}
				for (final CUnit unit : this.game.getPlayer(player).getHeroes()) {
					if (!unit.isHideHeroBar() && mine(unit) && ((heroes.size() + places) < 7)) {
						heroes.add(unit);
					}
				}
			}
			return heroes;
		}

		private String key(final int index) {
			final MeleeUI ui = this.card.ui;
			final int handle = ((int[]) TestObjects.get(ui.groups, "heroBarHandles"))[index];
			final boolean aims = ui.activeCommand != null;
			final List<RenderUnit> before = new ArrayList<>(ui.selectedUnits);
			if (index < 3) {
				ui.keyDown(Input.Keys.F1 + index);
				ui.keyUp(Input.Keys.F1 + index);
			}
			else {
				ui.groups.heroHotkeyPressed(index);
			}
			final CUnit hero = handle == 0 ? null : this.game.getUnit(handle);
			final String done = "F" + (index + 1);
			if ((hero == null) || hero.isDead()) {
				if (!this.changed && !before.equals(ui.selectedUnits)) {
					this.wrong.add(done + " of no living hero selects");
				}
				return done + " none";
			}
			PlayedHeroesByChanceTest.this.reached.add((aims ? "aimed at " : "chose ") + (hero.getPlayerIndex() == 0 ? "own" : "allied"));
			if (!this.changed && !aims && ((ui.selectedUnits.size() != 1) || (ui.selectedUnit.getSimulationUnit() != hero))
					&& !hero.isHidden()) {
				this.wrong.add(done + " does not select its hero");
			}
			return done + (aims ? " aims" : " selects");
		}

		private String idle() {
			final MeleeUI ui = this.card.ui;
			if (ui.idleWorkers.isEmpty()) {
				return "nobody idle";
			}
			this.card.control = this.random.nextInt(4) == 0;
			ui.keyDown(Input.Keys.F8);
			ui.keyUp(Input.Keys.F8);
			this.card.control = false;
			PlayedHeroesByChanceTest.this.reached.add("idle");
			return "F8";
		}

		/** The autocast of the units of the shown one's kind goes where the shown one's goes. */
		private String toggle() {
			final MeleeUI ui = this.card.ui;
			for (final CommandCardIcon[] row : ui.commandCard) {
				for (final CommandCardIcon icon : row) {
					if (icon.isVisible() && icon.isAutoCastCapable()) {
						this.toggled = !icon.isAutoCastActive();
						ui.input.press(icon);
						ui.input.release(icon, icon, Input.Buttons.RIGHT);
						PlayedHeroesByChanceTest.this.reached.add("toggle");
						this.card.steps(1);
						int differ = 0;
						for (final RenderUnit unit : ui.selectedUnits) {
							for (final CAbility ability : unit.getSimulationUnit().getAbilities()) {
								if (mine(unit.getSimulationUnit()) && !unit.getSimulationUnit().isPaused() && !unit.getSimulationUnit().isDead()
										&& unit.groupsWith(ui.selectedUnit) && (ability instanceof CAutocastAbility)
										&& (((CAutocastAbility) ability).isAutoCastOn() != this.toggled)) {
									differ++;
								}
							}
						}
						if (!this.changed && (differ > 0)) {
							this.wrong.add(differ + " of " + ui.selectedUnits.size() + " are not switched to " + this.toggled);
						}
						return "toggle to " + this.toggled;
					}
				}
			}
			return "no autocast";
		}

		private String frame() {
			final MeleeUI ui = this.card.ui;
			ui.groups.updateHeroBar();
			this.changed = false;
			ui.groups.updateIdleWorkers();
			final List<Integer> shown = new ArrayList<>();
			final int[] handles = (int[]) TestObjects.get(ui.groups, "heroBarHandles");
			for (int i = 0; i < 7; i++) {
				if (handles[i] != 0) {
					shown.add(handles[i]);
				}
			}
			final List<Integer> heroes = new ArrayList<>();
			for (final CUnit hero : heroes()) {
				heroes.add(hero.getHandleId());
			}
			PlayedHeroesByChanceTest.this.most = Math.max(PlayedHeroesByChanceTest.this.most, shown.size());
			if (!heroes.equals(shown)) {
				return "the bar has " + shown + " and not " + heroes;
			}
			for (final CUnit hero : this.game.getUnits()) {
				if (hero.isHero() && (hero.getHeroData() != null) && !hero.isIllusion() && !hero.isHideHeroBar() && mine(hero)
						&& !heroes.contains(hero.getHandleId()) && (heroes.size() < 4)) {
					return "a hero " + hero.getTypeId() + " of " + hero.getPlayerIndex() + " has no button";
				}
			}
			for (final CUnit worker : ui.idleWorkers) {
				if ((worker.getPlayerIndex() != 0) || worker.isDead() || worker.isHidden() || worker.isRemovedFromGame()) {
					return "an idle worker that is none";
				}
			}
			return "";
		}

		private void given(final String how, final int handle, final int ability, final int order) {
			final CUnit unit = this.game.getUnit(handle);
			PlayedHeroesByChanceTest.this.reached.add(how);
			if (!this.changed && (ability != 0) && (unit != null) && !mine(unit)) {
				this.wrong.add("order " + order + " to a foreign " + unit.getTypeId());
			}
			if ((unit != null) && !unit.isDead() && (ability != 0) && !unit.getAbilities().contains(this.game.getAbility(ability))) {
				this.wrong.add("order " + order + " with an ability " + unit.getTypeId() + " has not");
			}
		}

		private boolean mine(final CUnit unit) {
			return (unit.getPlayerIndex() == 0)
					|| this.game.getPlayer(unit.getPlayerIndex()).hasAlliance(0, CAllianceType.SHARED_CONTROL);
		}

		private boolean isThere(final RenderUnit unit) {
			final CUnit there = unit.getSimulationUnit();
			return !there.isDead() && !there.isRemovedFromGame() && !there.isHidden();
		}

		private RenderUnit any() {
			for (final CUnit unit : this.game.getUnits()) {
				if (this.units.stream().noneMatch(shown -> shown.getSimulationUnit() == unit)) {
					this.units.add(this.card.shown(unit));
					PlayedHeroesByChanceTest.this.reached.add(unit.isConstructing() ? "begun" : "made");
				}
			}
			final List<RenderUnit> there = new ArrayList<>(this.units);
			there.removeIf(unit -> !isThere(unit));
			return there.isEmpty() ? null : there.get(this.random.nextInt(there.size()));
		}

		private String act() {
			final MeleeUI ui = this.card.ui;
			this.card.shift = this.random.nextInt(4) == 0;
			final int chance = this.random.nextInt(100);
			final RenderUnit unit = any();
			if (unit == null) {
				return "nothing";
			}
			if (chance < 7) {
				return key(this.random.nextInt(7));
			}
			if (chance < 9) {
				return idle();
			}
			if (chance < 13) {
				return toggle();
			}
			if (chance < 24) {
				final List<RenderUnit> chosen = new ArrayList<>();
				chosen.add(unit);
				if (mine(unit.getSimulationUnit()) && !unit.getSimulationUnit().isBuilding()) {
					for (int i = this.random.nextInt(4); i > 0; i--) {
						final RenderUnit other = any();
						if (!chosen.contains(other) && mine(other.getSimulationUnit())
								&& !other.getSimulationUnit().isBuilding()) {
							chosen.add(other);
						}
					}
				}
				ui.input.selectUnits(chosen);
				return "select " + chosen.size() + " " + ui.selectedUnits.size();
			}
			if (chance < 55) {
				final List<CommandCardIcon> buttons = new ArrayList<>();
				for (final CommandCardIcon[] row : ui.commandCard) {
					for (final CommandCardIcon icon : row) {
						if (icon.isVisible() && icon.answers()) {
							buttons.add(icon);
						}
					}
				}
				if (buttons.isEmpty()) {
					return "no button";
				}
				final CommandCardIcon button = buttons.get(this.random.nextInt(buttons.size()));
				final int command = (int) TestObjects.get(button, "command");
				this.card.press(button);
				return "press " + (command > 0x20000000 ? new War3ID(command).toString() : command);
			}
			if (chance < 72) {
				if (ui.activeCommand == null) {
					return "no aim";
				}
				if (this.random.nextBoolean()) {
					ui.input.useActiveCommandOnGround(this.card.shift, 500 + (this.random.nextInt(8) * 200),
							600 + (this.random.nextInt(6) * 200));
					return "ground";
				}
				ui.commands.useActiveCommandOnUnit(this.card.shift, unit);
				return "on " + unit.getSimulationUnit().getTypeId();
			}
			if (chance < 80) {
				final int key = KEYS[this.random.nextInt(KEYS.length)];
				ui.keyDown(key);
				ui.keyUp(key);
				return "key " + Input.Keys.toString(key);
			}
			return befall((this.random.nextInt(3) == 0) || (ui.selectedUnit == null) ? unit : ui.selectedUnit);
		}

		private String befall(final RenderUnit shown) {
			final CUnit unit = shown.getSimulationUnit();
			final String who = " " + unit.getTypeId();
			this.changed = true;
			switch (this.random.nextInt(14)) {
			case 0:
				unit.kill(this.game);
				this.card.world.steps(1);
				return "kill" + who;
			case 11:
				unit.setHideHeroBar(!unit.isHideHeroBar());
				return "bar" + who;
			case 12:
			case 13:
				for (final CUnit hero : this.game.getPlayer(this.random.nextInt(2)).getHeroes()) {
					if (hero.isDead() && !hero.isRemovedFromGame()) {
						hero.reviveHeroAtPoint(this.game, 900, 900, false);
						return "revive" + hero.getTypeId();
					}
				}
				return "nobody dead";
			case 1:
				this.game.removeUnit(unit);
				this.units.remove(shown);
				this.card.world.steps(1);
				this.card.ui.removedUnit(unit);
				return "remove" + who;
			case 2:
				unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
				return "give" + who;
			case 3:
				unit.setPaused(!unit.isPaused(), this.game);
				return "pause" + who;
			case 4:
				unit.setHidden(!unit.isHidden());
				return "hide" + who;
			case 5:
			case 6:
				final boolean shared = this.game.getPlayer(1).hasAlliance(0, CAllianceType.SHARED_CONTROL);
				this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, !shared);
				this.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, !shared);
				PlayedHeroesByChanceTest.this.reached.add("shared");
				return "share " + !shared;
			case 7:
				if (unit.isBuilding()) {
					return "nothing";
				}
				unit.setTypeId(this.game, War3ID.fromString(unit.isHero() ? this.random.nextBoolean() ? "Xh02" : "Xh01" : this.random.nextBoolean() ? "xw02" : "xs02"), true);
				return "change" + who;
			case 8:
				if (unit.getHeroData() != null) {
					unit.getHeroData().setSkillPoints(this.random.nextInt(4));
				}
				return "points" + who;
			case 9:
				if (unit.getAbilities().isEmpty() || unit.isHero()) {
					return "nothing";
				}
				final CAbility lost = unit.getAbilities().get(this.random.nextInt(unit.getAbilities().size()));
				unit.remove(this.game, lost);
				return "without " + lost.getAlias() + who;
			default:
				this.game.getPlayer(0).setGold(this.random.nextInt(2) * 3000);
				return "money";
			}
		}

		private String fault() {
			final MeleeUI ui = this.card.ui;
			if (!this.wrong.isEmpty()) {
				return this.wrong.get(0);
			}
			final List<String> shown = this.card.card();
			final List<Integer> menus = new ArrayList<>(ui.subMenuOrderIdStack);
			this.card.draw();
			final List<String> now = this.card.card();
			if (!shown.equals(now)) {
				return "the card shows " + shown + " and not " + now;
			}
			if (ui.selectedUnit == null) {
				return now.isEmpty() ? "" : "a card of nobody " + now;
			}
			final CUnit unit = ui.selectedUnit.getSimulationUnit();
			PlayedHeroesByChanceTest.this.reached.add((mine(unit) ? unit.getPlayerIndex() == 0 ? "own" : "allied" : "foreign")
					+ (unit.isConstructing() ? " begun" : ""));
			if (unit.isIllusion()) {
				PlayedHeroesByChanceTest.this.reached.add("illusion");
			}
			if (unit.isUprooted()) {
				PlayedHeroesByChanceTest.this.reached.add("uprooted");
				if (unit.isBuildQueueActive()) {
					return "an uprooted building trains";
				}
			}
			if (unit.isDead() || unit.isRemovedFromGame()) {
				return "a unit that is gone is shown";
			}
			if (!mine(unit) && !now.isEmpty()) {
				return "a foreign " + unit.getTypeId() + " has " + now;
			}
			if (!menus.isEmpty()) {
				PlayedHeroesByChanceTest.this.reached.add("menu");
			}
			if (!mine(unit) && (!menus.isEmpty() || (ui.activeCommand != null))) {
				return "a menu or command of a foreign " + unit.getTypeId();
			}
			if ((ui.activeCommand != null) && !ui.selectedUnits.contains(ui.activeCommandUnit)) {
				return "a command of a unit that is not selected";
			}
			return "";
		}

		private String run() {
			this.card.draw();
			this.card.world.steps(1);
			for (int i = 0; i < ACTS; i++) {
				String did;
				try {
					did = act();
					this.done.add(did);
					if (this.random.nextBoolean()) {
						for (int steps = this.random.nextInt(4); steps >= 0; steps--) {
							this.card.orders.publishDelayedActions();
							this.card.world.steps(1);
							this.card.ui.runSimulationCalls();
						}
						this.done.add("step");
						this.card.ui.infoPanel.updateBuildTimeIndicators();
						final String bar = frame();
						final String fault = bar.isEmpty() ? fault() : bar;
						if (!fault.isEmpty()) {
							return fault + told();
						}
					}
				}
				catch (final RuntimeException | AssertionError exc) {
					final StringBuilder at = new StringBuilder(exc.toString());
					for (int j = 0; (j < 8) && (j < exc.getStackTrace().length); j++) {
						at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
								.append(exc.getStackTrace()[j].getLineNumber());
					}
					return at + told();
				}
			}
			return "";
		}

		private String told() {
			return " after " + this.done.subList(Math.max(0, this.done.size() - 14), this.done.size());
		}
	}

	@Test
	void heroesWorkersAndTheirButtonsAreAlwaysThoseOfTheGame() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves)) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		this.reached.remove("made");
		assertEquals("[aimed at allied, aimed at own, allied, begun, chose allied, chose own, foreign, idle, issueImmediateOrder, issuePointOrder, issueTargetOrder, menu, own, shared, toggle]",
				this.reached.toString());
		assertEquals(7, this.most);
	}
}
