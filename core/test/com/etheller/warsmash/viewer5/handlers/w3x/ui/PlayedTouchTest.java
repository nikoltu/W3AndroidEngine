package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.VirtualModifiers;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** Fingers, the mouse and the keys on a game that goes on. */
class PlayedTouchTest {
	private static final TouchLayout[] LAYOUTS = { TouchLayout.CLASSIC, TouchLayout.DOUBLE_TAP, TouchLayout.SMART,
			TouchLayout.HERO_ARENA };
	private static final int LEFT = 1;
	private static final int RIGHT = 2;
	private static final int[] KEYS = { Input.Keys.ESCAPE, Input.Keys.F8, Input.Keys.TAB, Input.Keys.F1, Input.Keys.NUM_1,
			Input.Keys.T, Input.Keys.B, Input.Keys.O, Input.Keys.M, Input.Keys.A, Input.Keys.S, Input.Keys.NUMPAD_7 };

	@TempDir
	Path saves;

	private PlayedCard open(final TouchLayout layout) throws IOException {
		final PlayedCard card = new PlayedCard(this.saves, layout);
		card.stage.viewer.things.clear();
		TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
				new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
		TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
		return card;
	}

	static void give(final PlayedCard card, final RenderUnit hero, final String item) {
		give(card.world, hero.getSimulationUnit(), item);
	}

	static void give(final PickupWorld world, final CUnit unit, final String item) {
		unit.getInventoryData().giveItem(world.game(), unit, world.item(item, unit.getX(), unit.getY()), false);
	}

	/** The hero has both its skills, two items and the button of its attack. */
	static void ready(final PlayedCard card, final RenderUnit hero) {
		ready(card.world, hero.getSimulationUnit());
	}

	static void ready(final PickupWorld world, final CUnit unit) {
		give(world, unit, "xi02");
		give(world, unit, "xi03");
		unit.getHeroData().setSkillPoints(3);
		for (final String skill : new String[] { "AHtb", "AHhb" }) {
			unit.getHeroData().selectHeroSkill(world.game(), unit, War3ID.fromString(skill));
		}
		unit.getCurrentAttacks().forEach(attack -> TestObjects.set(attack, "showUI", true));
	}

	/** What a finger or the mouse holds just now. */
	static void held(final PlayedCard card, final Set<String> held) {
		if (card.ui.mouseDownUIFrame != null) {
			held.add("button");
		}
		if (card.ui.activeCommand != null) {
			held.add(card.ui.draggingItem != null ? "item" : "aim");
		}
		if (!card.ui.dragSelectPreviewUnits.isEmpty()) {
			held.add("box");
		}
		if (VirtualModifiers.isShiftDown()) {
			held.add("shift");
		}
		if (card.ui.arenaHud != null) {
			if (card.ui.arenaHud.aimsCast()) {
				held.add("wheel");
			}
			for (final String field : new String[] { "minionAim", "tipShown", "attackHeld", "carrying" }) {
				if ((boolean) TestObjects.get(card.ui.arenaHud, field)) {
					held.add(field);
				}
			}
			if ((boolean) TestObjects.get(card.ui, "stickDriving")) {
				held.add("stick");
			}
		}
	}

	/** What is still held, lit or carried though nothing touches the game any more. */
	static List<String> left(final PlayedCard card) {
		final List<String> left = new ArrayList<>();
		if (!card.stage.fingers.pressed.isEmpty() || (card.ui.mouseDownUIFrame != null)) {
			left.add("a pressed button");
		}
		if (card.ui.allowDrag) {
			left.add("a drag");
		}
		if (VirtualModifiers.isShiftDown()) {
			left.add("shift");
		}
		if (!card.ui.dragSelectPreviewUnits.isEmpty()) {
			left.add("a box");
		}
		final List<Object> lit = new ArrayList<>(card.stage.viewer.lit);
		lit.remove(card.ui.mouseOverUnit);
		if (!lit.isEmpty()) {
			left.add("circles");
		}
		if ((card.ui.draggingItem != null) && (card.ui.activeCommand == null)) {
			left.add("an item without its command");
		}
		if ((card.ui.activeCommand != null) && !card.ui.selectedUnits.contains(card.ui.activeCommandUnit)) {
			left.add("a command of a unit that is not selected");
		}
		if (card.ui.arenaHud != null) {
			for (final String field : new String[] { "minionAim", "chainOn", "tipShown", "attackHeld", "attackPress",
					"carrying" }) {
				if ((boolean) TestObjects.get(card.ui.arenaHud, field)) {
					left.add(field);
				}
			}
			if (card.ui.arenaHud.holdsFinger() || card.ui.arenaHud.aimsCast()) {
				left.add("the console");
			}
			for (final String mark : new String[] { "ring", "areaMark", "lit" }) {
				if (TestObjects.get(TestObjects.get(card.ui.arenaHud, "cast"), mark) != null) {
					left.add(mark);
				}
			}
		}
		return left;
	}

	@Test
	void whateverIsDoneAtOnceNothingStaysHeld() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final TouchLayout layout : LAYOUTS) {
			final Set<String> reached = new TreeSet<>();
			for (int seed = 0; seed < 400; seed++) {
				try (PlayedCard card = open(layout)) {
					final List<String> done = play(card, new Random(seed), reached);
					for (final String fault : left(card)) {
						faults.add(layout + " " + seed + ": " + fault + " after " + done);
					}
				}
			}
			assertTrue(reached.containsAll(layout == TouchLayout.HERO_ARENA
					? List.of("aim", "attackHeld", "box", "carrying", "item", "stick", "wheel")
					: List.of("aim", "box", "button", "item")), layout + " " + reached);
		}
		assertEquals("", String.join("\n", faults));
	}

	private static List<String> play(final PlayedCard card, final Random random,
			final Set<String> reached) {
		final GameFingers fingers = card.stage.fingers;
		final RenderUnit hero = card.seen("Xh02", 0, 700, 700);
		ready(card, hero);
		card.seen("xw02", 0, 900, 700);
		card.seen("xf04", 0, 1100, 700);
		final RenderUnit enemy = card.seen("xf04", 1, 1300, 700);
		card.ui.input.selectUnits(new ArrayList<>(List.of(hero)));
		step(card);
		final List<float[]> places = new ArrayList<>();
		for (final RenderUnit unit : List.of(hero, enemy)) {
			places.add(card.pixel(unit.getX(), unit.getY()));
		}
		places.add(card.pixel(900, 700));
		places.add(card.pixel(1100, 700));
		places.add(card.pixel(500, 850));
		places.add(card.pixel(1400, 600));
		for (final HudStage.Part part : fingers.windows.hud.parts()) {
			if (part.name.startsWith("command") || part.name.startsWith("item") || part.name.equals("minimap")
					|| part.name.startsWith("arena")) {
				places.add(fingers.middle(part.at));
			}
		}
		final List<String> done = new ArrayList<>();
		final float[][] down = new float[3][];
		int buttons = 0;
		boolean ended = false;
		for (int i = 0; i < 60; i++) {
			// the units and the ground more often than all the buttons together
			final float[] at = places.get(random.nextInt(random.nextBoolean() ? 6 : places.size()));
			final int finger = random.nextInt(3);
			final int what = random.nextInt(23);
			String told = "";
			if (what < 9) {
				if (down[finger] == null) {
					fingers.down(finger, at);
					down[finger] = at;
					told = "down " + finger;
				}
				else if (random.nextInt(3) == 0) {
					fingers.glide(finger, down[finger], at);
					down[finger] = at;
					told = "move " + finger;
				}
				else {
					fingers.up(finger, down[finger]);
					down[finger] = null;
					told = "up " + finger;
				}
			}
			else if (what == 9) {
				told = "cancel";
				cancel(fingers, down);
			}
			else if (what < 14) {
				buttons = random.nextInt(4);
				fingers.mouse(at, buttons);
				told = "mouse " + buttons;
			}
			else if (what < 17) {
				final int key = KEYS[random.nextInt(KEYS.length)];
				card.ui.keyDown(key);
				card.ui.keyUp(key);
				told = "key " + Input.Keys.toString(key);
			}
			else if (what == 17) {
				fingers.pass(random.nextInt(900));
				told = "wait";
			}
			else if (what == 18) {
				step(card);
				told = "step";
			}
			else if (what == 19) {
				card.ui.enableUserControl(false);
				fingers.pass(random.nextInt(100));
				if (random.nextBoolean() && (down[finger] != null)) {
					fingers.up(finger, down[finger]);
					down[finger] = null;
				}
				card.ui.enableUserControl(true);
				told = "cinematic";
			}
			else if (what == 20) {
				fingers.mouseTaken();
				buttons = 0;
				told = "mouse taken";
			}
			else if ((what == 21) && (i > 30)) {
				final CUnit unit = hero.getSimulationUnit();
				final CAbility spell = unit.getAbilities().get(random.nextInt(unit.getAbilities().size()));
				if (spell instanceof CAbilitySpellBase) {
					unit.remove(card.world.game(), spell);
					step(card);
					told = "without " + spell.getAlias();
				}
			}
			else if (!ended && (i > 40)) {
				ended = true;
				hero.getSimulationUnit().kill(card.world.game());
				step(card);
				told = "death";
			}
			held(card, reached);
			if (hero.getSimulationUnit().getCurrentOrderId() != 0) {
				reached.add("order " + hero.getSimulationUnit().getCurrentOrderId());
			}
			if (!told.isEmpty()) {
				done.add(told + (what < 14 ? "@" + Math.round(at[0]) + "," + Math.round(at[1]) : ""));
			}
		}
		if (random.nextBoolean()) {
			cancel(fingers, down);
			done.add("cancel");
		}
		for (int finger = 0; finger < down.length; finger++) {
			if (down[finger] != null) {
				fingers.up(finger, down[finger]);
			}
		}
		fingers.mouse(places.get(4), 0);
		fingers.pass(1000);
		step(card);
		return done;
	}

	private static float[] at(final PlayedCard card, final String part) {
		return card.stage.fingers.middle(card.stage.fingers.windows.hud.part(part).at);
	}

	private static void drag(final PlayedCard card, final int finger, final float[] from, final float[] to) {
		card.stage.fingers.down(finger, from);
		card.stage.fingers.glide(finger, from, to);
	}

	private static float[] beside(final float[] at, final float right, final float down) {
		return new float[] { at[0] + right, at[1] + down };
	}

	private RenderUnit selectedHero(final PlayedCard card) {
		final RenderUnit hero = card.seen("Xh02", 0, 700, 700);
		ready(card, hero);
		card.ui.input.selectUnits(new ArrayList<>(List.of(hero)));
		step(card);
		if (card.ui.arenaHud != null) {
			card.frame();
		}
		return hero;
	}

	@Test
	void aSkillAimedInTheArenaIsCastWhereItIsLetGo() throws IOException {
		try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
			final CUnit hero = selectedHero(card).getSimulationUnit();
			final CUnit enemy = card.seen("xf04", 1, 900, 700).getSimulationUnit();
			step(card);
			final float[] skill = at(card, "arena spell 0");
			drag(card, 0, skill, beside(skill, 50, 0));
			assertTrue(card.ui.arenaHud.aimsCast());
			card.stage.fingers.up(0, beside(skill, 50, 0));
			step(card);
			assertEquals(OrderIds.thunderbolt, hero.getCurrentOrderId());
			assertNull(card.ui.activeCommand);
			card.steps(40);
			assertTrue(enemy.getLife() < enemy.getMaxLife());
		}
	}

	/** Whatever takes the finger or the hero away, nothing is cast and nothing waits. */
	@Test
	void aSkillAimedInTheArenaIsCalledOff() throws IOException {
		for (final String how : new String[] { "cancel", "death", "lost", "cinematic", "other hero", "menu" }) {
			try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
				final RenderUnit hero = selectedHero(card);
				card.seen("xf04", 1, 900, 700);
				final RenderUnit other = card.seen("Xh02", 0, 700, 900);
				step(card);
				final float[] skill = at(card, "arena spell 0");
				final float[] end = beside(skill, 50, 0);
				drag(card, 0, skill, end);
				assertTrue(card.ui.arenaHud.aimsCast(), how);
				switch (how) {
				case "cancel":
					card.stage.fingers.cancel(0);
					break;
				case "death":
					hero.getSimulationUnit().kill(card.world.game());
					break;
				case "lost":
					hero.getSimulationUnit().getAbilities().stream()
							.filter(ability -> ability.getAlias().toString().equals("AHtb")).findFirst()
							.ifPresent(ability -> hero.getSimulationUnit().remove(card.world.game(), ability));
					break;
				case "cinematic":
					card.ui.enableUserControl(false);
					break;
				case "other hero":
					card.ui.input.selectUnits(new ArrayList<>(List.of(other)));
					break;
				default:
					card.ui.smashEscMenu.setVisible(true);
					break;
				}
				step(card);
				card.stage.fingers.pass(50);
				card.stage.fingers.up(0, end);
				card.ui.enableUserControl(true);
				card.ui.smashEscMenu.setVisible(false);
				step(card);
				card.stage.fingers.pass(50);
				assertEquals(0, hero.getSimulationUnit().getCurrentOrderId(), how);
				assertEquals(0, other.getSimulationUnit().getCurrentOrderId(), how);
				assertNull(card.ui.activeCommand, how);
				assertEquals(List.of(), left(card), how);
			}
		}
	}

	/** The unit is still busy with its spell in the frame, as the move waits for the next step. */
	@Test
	void aShortPushOfTheStickDuringASpellDoesNotLeaveTheHeroWalking() throws IOException {
		for (final boolean spellAfter : new boolean[] { false, true }) {
			try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
				final RenderUnit hero = selectedHero(card);
				final CUnit unit = hero.getSimulationUnit();
				watchOrders(card, card.orders);
				final RenderUnit enemy = card.seen("xf04", 1, 1400, 700);
				step(card);
				final float[] stick = at(card, "arena stick");
				if (!spellAfter) {
					cast(card, enemy);
					card.steps(2);
					card.frame();
					assertEquals(OrderIds.thunderbolt, unit.getCurrentOrderId());
				}
				drag(card, 0, stick, beside(stick, 100, 0));
				card.stage.fingers.pass(20);
				if (spellAfter) {
					cast(card, enemy);
					card.steps(2);
					card.stage.fingers.pass(20);
				}
				card.stage.fingers.up(0, beside(stick, 100, 0));
				card.stage.fingers.pass(20);
				card.steps(3);
				assertEquals(spellAfter ? OrderIds.thunderbolt : 0, unit.getCurrentOrderId());
			}
		}
	}

	/** The finger on the stick goes before the order has come to the game. */
	@Test
	void aSpellIsCastAlsoWhenTheStickIsLetGoRightAfterItsOrder() throws IOException {
		for (final boolean refused : new boolean[] { false, true }) {
			try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
				final CUnit unit = selectedHero(card).getSimulationUnit();
				watchOrders(card, card.orders);
				final RenderUnit enemy = card.seen("xf04", 1, 1400, 700);
				step(card);
				final float[] stick = at(card, "arena stick");
				drag(card, 0, stick, beside(stick, 100, 0));
				card.stage.fingers.pass(20);
				card.steps(2);
				assertEquals(OrderIds.move, unit.getCurrentOrderId());
				cast(card, enemy);
				if (refused) {
					unit.setMana(0);
				}
				card.stage.fingers.up(0, beside(stick, 100, 0));
				card.stage.fingers.pass(20);
				card.steps(3);
				card.stage.fingers.pass(20);
				card.frame();
				if (!refused) {
					assertEquals(OrderIds.thunderbolt, unit.getCurrentOrderId());
				}
				card.stage.fingers.pass(800);
				card.frame();
				card.steps(2);
				assertEquals(refused ? 0 : OrderIds.thunderbolt, unit.getCurrentOrderId());
			}
		}
	}

	private static void cast(final PlayedCard card, final RenderUnit enemy) {
		card.draw();
		card.press(card.button(OrderIds.thunderbolt));
		card.ui.commands.useActiveCommandOnUnit(false, enemy);
	}

	/** The orders tell the scheme of themselves, as in the game. */
	static void watchOrders(final PlayedCard card, final CPlayerUnitOrderListener orders) {
		TestObjects.set(card.ui, "unitOrderListener", new ArenaOrderWatch(orders,
				unit -> tell(card, "arenaUnitActed", unit), new ArenaOrderWatch.Orders() {
					@Override
					public void targetOrder(final int unit, final int ability, final int order, final int target) {
						tell(card, "arenaSpellOrdered", unit, order);
						tell(card, "arenaTargetOrdered", unit, ability, order, target);
					}

					@Override
					public void otherOrder(final int unit, final int ability, final int order) {
						tell(card, "arenaSpellOrdered", unit, order);
						tell(card, "arenaOtherOrdered", unit, order);
					}
				}, () -> {
				}));
	}

	private static void tell(final PlayedCard card, final String method, final Object... arguments) {
		final Class<?>[] types = new Class<?>[arguments.length];
		Arrays.fill(types, int.class);
		TestObjects.call(card.ui, method, types, arguments);
	}

	@Test
	void theStickHeldWhenTheHeroDiesIsLetGo() throws IOException {
		try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
			final RenderUnit hero = selectedHero(card);
			final CUnit unit = hero.getSimulationUnit();
			final float[] stick = at(card, "arena stick");
			drag(card, 0, stick, beside(stick, 100, 0));
			card.stage.fingers.pass(100);
			step(card);
			assertEquals(OrderIds.move, unit.getCurrentOrderId());
			unit.kill(card.world.game());
			step(card);
			card.stage.fingers.pass(500);
			step(card);
			card.stage.fingers.up(0, beside(stick, 100, 0));
			card.stage.fingers.pass(100);
			step(card);
			assertEquals(List.of(), left(card));
		}
	}

	@Test
	void anItemDraggedByAFingerGoesWhereItIsLetGo() throws IOException {
		for (final TouchLayout layout : LAYOUTS) {
			final boolean arena = layout == TouchLayout.HERO_ARENA;
			for (final String end : new String[] { "ground", "slot", "friend", "shop", "cancel", "portrait" }) {
				final String what = layout + " " + end;
				try (PlayedCard card = open(layout)) {
					final CUnit hero = selectedHero(card).getSimulationUnit();
					final CUnit friend = card.seen("Xh02", 0, 800, 700).getSimulationUnit();
					card.seen("xb04", 0, 1000, 800);
					step(card);
					final CItem item = hero.getInventoryData().getItemInSlot(0);
					final float[] from = at(card, arena ? "arena item 0" : "item 00");
					final float[] to = end.equals("ground") || end.equals("cancel") ? card.pixel(760, 800)
							: end.equals("friend") ? card.pixel(800, 700) : end.equals("shop") ? card.pixel(1000, 800)
									: end.equals("slot") ? at(card, arena ? "arena item 3" : "item 11")
											: at(card, arena ? "arena portrait" : "portrait");
					drag(card, 0, from, to);
					assertNotNull(card.ui.draggingItem, what);
					if (end.equals("cancel")) {
						card.stage.fingers.cancel(0);
					}
					else {
						card.stage.fingers.up(0, to);
					}
					card.steps(100);
					card.ui.reloadSelectedUnitUI();
					assertEquals(List.of(), left(card), what);
					assertNull(card.ui.activeCommand, what);
					assertEquals(end.equals("slot") ? 3 : end.equals("cancel") || end.equals("portrait") ? 0 : -1,
							hero.getInventoryData().getSlot(item), what);
					assertEquals(end.equals("friend"), friend.getInventoryData().getSlot(item) >= 0, what);
					assertEquals(end.equals("shop"), item.isDead(), what);
				}
			}
		}
	}

	private static void tap(final PlayedCard card, final float[] at) {
		card.stage.fingers.down(0, at);
		card.stage.fingers.up(0, at);
	}

	/** A signal waits for its place: the next touch is that and nothing else. */
	@Test
	void aSignalIsSentByTheTouchThatShowsItsPlace() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final TouchLayout layout : LAYOUTS) {
			for (final String place : new String[] { "ground", "minimap", "enemy", "own" }) {
				for (final String how : new String[] { "tap", "mouse" }) {
					try (PlayedCard card = open(layout)) {
						final RenderUnit hero = selectedHero(card);
						card.seen("xf04", 1, 900, 700);
						card.seen("xf04", 0, 1100, 700);
						step(card);
						final Scene pings = TestObjects.allocate(SimpleScene.class);
						TestObjects.set(pings, "camera", new Camera());
						TestObjects.set(card.ui.minimapPanel, "pingScene", pings);
						card.ui.minimapPanel.beginMinimapSignal();
						final float[] at = place.equals("minimap")
								? at(card, layout == TouchLayout.HERO_ARENA ? "arena minimap" : "minimap")
								: card.pixel(place.equals("ground") ? 500 : place.equals("own") ? 1100 : 900,
										place.equals("ground") ? 850 : 700);
						final int sounds = card.sounds.size();
						if (how.equals("mouse")) {
							card.stage.fingers.mouse(at, 0);
							card.stage.fingers.mouse(at, LEFT);
							card.stage.fingers.mouse(at, 0);
						}
						else {
							tap(card, at);
						}
						final String what = layout + ", " + place + ", " + how + ": ";
						card.stage.fingers.pass(600);
						if (card.ui.minimapSignalTargeting) {
							faults.add(what + "still waits");
						}
						if (!card.sounds.subList(sounds, card.sounds.size()).contains("MapPing")) {
							faults.add(what + "no signal");
						}
						card.steps(1);
						if (!card.ui.selectedUnits.equals(List.of(hero))) {
							faults.add(what + "another selection");
						}
						if (hero.getSimulationUnit().getCurrentOrderId() != 0) {
							faults.add(what + "an order");
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** A command waits: a touch on the minimap gives it there and leaves the camera where it is. */
	@Test
	void aWaitingCommandIsGivenOnTheMinimap() throws IOException {
		for (final TouchLayout layout : LAYOUTS) {
			for (final boolean mouse : new boolean[] { false, true }) {
				try (PlayedCard card = open(layout)) {
					final CUnit hero = selectedHero(card).getSimulationUnit();
					card.ui.commands.onClick(hero.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move,
							false);
					final String what = layout + (mouse ? " mouse" : " finger");
					assertNotNull(card.ui.activeCommand, what);
					final float[] at = at(card, layout == TouchLayout.HERO_ARENA ? "arena minimap" : "minimap");
					if (mouse) {
						card.stage.fingers.mouse(at, 0);
						card.stage.fingers.mouse(at, LEFT);
						card.stage.fingers.mouse(at, 0);
					}
					else {
						tap(card, at);
					}
					card.steps(1);
					assertEquals(OrderIds.move, hero.getCurrentOrderId(), what);
					assertNull(card.ui.activeCommand, what);
					assertEquals(new Vector3(), card.ui.cameraManager.target, what);
				}
			}
		}
	}

	/** Two fingers for the camera leave the aim, the selection and the units as they are. */
	@Test
	void twoFingersMoveTheCameraWhileASpellIsAimed() throws IOException {
		for (final TouchLayout layout : LAYOUTS) {
			try (PlayedCard card = open(layout)) {
				final RenderUnit hero = selectedHero(card);
				card.seen("xf04", 1, 900, 700);
				step(card);
				card.ui.commands.onClick(hero.getSimulationUnit().getFirstAbilityOfType(CAbilityMove.class).getHandleId(),
						OrderIds.move, false);
				final float[] first = card.pixel(600, 850);
				final float[] second = card.pixel(1000, 850);
				card.stage.fingers.down(0, first);
				card.stage.fingers.down(1, second);
				for (int i = 1; i < 6; i++) {
					card.stage.fingers.move(0, beside(first, -20 * i, 30 * i));
					card.stage.fingers.move(1, beside(second, 20 * i, 30 * i));
				}
				card.stage.fingers.up(1, beside(second, 100, 150));
				card.stage.fingers.pass(100);
				card.stage.fingers.up(0, beside(first, -100, 150));
				card.stage.fingers.pass(600);
				card.steps(1);
				assertEquals(0, hero.getSimulationUnit().getCurrentOrderId(), layout.toString());
				assertNotNull(card.ui.activeCommand, layout.toString());
				assertEquals(List.of(hero), card.ui.selectedUnits, layout.toString());
				tap(card, card.pixel(500, 850));
				card.stage.fingers.pass(600);
				card.steps(1);
				assertEquals(OrderIds.move, hero.getSimulationUnit().getCurrentOrderId(), layout.toString());
			}
		}
	}

	@Test
	void theAttackButtonAttacksStopsAndIsCalledOff() throws IOException {
		for (final String how : new String[] { "tap", "aimed", "cancel", "death", "twice" }) {
			try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
				final RenderUnit hero = selectedHero(card);
				card.seen("xf04", 1, 800, 700);
				final CUnit far = card.seen("xf04", 1, 1100, 700).getSimulationUnit();
				step(card);
				final CUnit unit = hero.getSimulationUnit();
				final float[] attack = at(card, "arena attack");
				card.stage.fingers.down(0, attack);
				if (how.equals("aimed")) {
					card.stage.fingers.glide(0, attack, card.pixel(1100, 700));
				}
				if (how.equals("death")) {
					unit.kill(card.world.game());
					step(card);
				}
				if (how.equals("cancel")) {
					card.stage.fingers.cancel(0);
				}
				else if (how.equals("aimed")) {
					final HeroArenaHud hud = card.ui.arenaHud;
					final float lift = (float) TestObjects.call(hud, "aimLift", new Class<?>[0]);
					card.stage.fingers.move(0, beside(card.pixel(1100, 700), 0, lift));
					card.stage.fingers.up(0, beside(card.pixel(1100, 700), 0, lift));
				}
				else {
					card.stage.fingers.up(0, attack);
				}
				if (how.equals("twice")) {
					step(card);
					assertEquals(OrderIds.attack, unit.getCurrentOrderId(), how);
					tap(card, attack);
				}
				step(card);
				assertEquals(how.equals("tap") || how.equals("aimed") ? OrderIds.attack : 0, unit.getCurrentOrderId(), how);
				if (how.equals("aimed")) {
					card.steps(100);
					assertTrue(far.getLife() < far.getMaxLife());
				}
				assertEquals(List.of(), left(card), how);
			}
		}
	}

	/** Neither the finger that rests nor the two that tap give an order while a signal waits. */
	@Test
	void aSignalIsCalledOffByATapOfTwoFingers() throws IOException {
		for (final TouchLayout layout : LAYOUTS) {
			try (PlayedCard card = open(layout)) {
				final CUnit hero = selectedHero(card).getSimulationUnit();
				card.ui.minimapPanel.beginMinimapSignal();
				final float[] first = card.pixel(600, 850);
				final float[] second = card.pixel(800, 850);
				card.stage.fingers.down(0, first);
				card.stage.fingers.down(1, second);
				card.stage.fingers.up(1, second);
				card.stage.fingers.up(0, first);
				card.stage.fingers.pass(600);
				card.steps(1);
				assertEquals(false, card.ui.minimapSignalTargeting, layout.toString());
				assertEquals(0, hero.getCurrentOrderId(), layout.toString());
			}
		}
	}

	/** The game takes the mouse away while it holds the Shift button of the group bar. */
	@Test
	void theShiftButtonIsLetGoWithAPressThatIsCalledOff() throws IOException {
		try (PlayedCard card = open(TouchLayout.CLASSIC)) {
			selectedHero(card);
			final float[] shift = shiftButton(card);
			card.stage.fingers.mouse(shift, 0);
			card.stage.fingers.mouse(shift, LEFT);
			assertTrue(VirtualModifiers.isShiftDown());
			card.ui.cancelPointerDrag();
			assertEquals(false, VirtualModifiers.isShiftDown());
			card.stage.fingers.mouse(shift, 0);
		}
	}

	private static float[] shiftButton(final PlayedCard card) {
		for (int y = 0; y < Gdx.graphics.getHeight(); y += 6) {
			for (int x = 0; x < Gdx.graphics.getWidth(); x += 6) {
				if (card.ui.groups.touchOverlaySlotAt(x, y) == ControlGroupBar.SHIFT_SLOT) {
					return new float[] { x, y };
				}
			}
		}
		throw new AssertionError("no Shift button");
	}

	private static void step(final PlayedCard card) {
		card.steps(1);
		card.ui.reloadSelectedUnitUI();
	}

	private static void cancel(final GameFingers fingers, final float[][] down) {
		for (int finger = 0; finger < down.length; finger++) {
			if (down[finger] != null) {
				fingers.cancel(finger);
				down[finger] = null;
			}
		}
	}

	/** All the fingers do from the start of the zoom on comes to the camera as the ratio of their distances. */
	@Test
	void twoFingersZoomByTheirDistanceAndLetTheZoomGlideWhenOneLifts() throws IOException {
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.CLASSIC, TouchLayout.DOUBLE_TAP,
				TouchLayout.SMART }) {
			try (PlayedCard card = new PlayedCard(this.saves, layout)) {
				final GameCameraManager camera = card.ui.cameraManager;
				final CameraPreset[] presets = new CameraPreset[14];
				for (int i = 0; i < presets.length; i++) {
					presets[i] = new CameraPreset(304, 70, 90, 135, 45, 2000 - (i * 100), 5000, 100, 0, 0, 0);
				}
				final GameCameraManager real = new GameCameraManager(presets, new CameraRates(1, 1, 1, 1, 1, 1));
				for (final String field : new String[] { "presetCameras", "presets", "blendedSetup" }) {
					TestObjects.set(camera, field, TestObjects.get(real, field));
				}
				TestObjects.set(camera, "fieldBlockedFromInput", TestObjects.get(real, "fieldBlockedFromInput"));
				TestObjects.set(camera, "projectionHeightScale", 1f);
				camera.camera.viewport(new Rectangle(0, 0, 1600, 900));
				camera.setSmoothZoom(true);
				final GameFingers fingers = card.stage.fingers;
				final float[] left = card.pixel(900, 800);
				final float[] right = { left[0] + 100, left[1] };
				fingers.down(0, left);
				fingers.down(1, right);
				fingers.move(1, new float[] { left[0] + 140, left[1] });
				fingers.pass(50);
				TestObjects.set(camera, "spreadWay", 0f);
				fingers.move(1, new float[] { left[0] + 210, left[1] });
				fingers.pass(50);
				assertEquals(Math.log(1.5), (Float) TestObjects.get(camera, "spreadWay"), 1e-3, layout.toString());
				assertEquals(true, TestObjects.get(camera, "spreadHeld"));
				fingers.up(1, new float[] { left[0] + 210, left[1] });
				fingers.pass(50);
				assertEquals(false, TestObjects.get(camera, "spreadHeld"));
				fingers.up(0, left);
				fingers.pass(50);
			}
		}
	}

	/** A script hides the interface while the thumb leans on the stick or aims a skill: both end, and come back whole. */
	@Test
	void theStickAndTheSkillsOfTheArenaGoWithAHiddenInterface() throws IOException {
		try (PlayedCard card = open(TouchLayout.HERO_ARENA)) {
			final CUnit hero = selectedHero(card).getSimulationUnit();
			card.seen("xf04", 1, 900, 700);
			step(card);
			final MeleeUI ui = card.ui;
			final float[] box = new float[3];
			assertTrue(ui.touchRing(box));
			final float[] skill = at(card, "arena spell 0");
			drag(card, 0, skill, beside(skill, 50, 0));
			assertTrue(ui.arenaHud.aimsCast());

			ui.originFramesHidden();
			ui.war3MapViewer.scriptUiState.setOriginFramesHidden(true);
			card.frame();
			assertFalse(ui.touchRing(box), "the stick");
			assertFalse(ui.itemPickupPossible());
			assertNull(ui.activeCommand);
			card.stage.fingers.up(0, beside(skill, 50, 0));
			assertFalse(ui.arenaHud.holdsFinger());
			assertFalse(ui.arenaHud.aimsCast());
			step(card);
			assertEquals(0, hero.getCurrentOrderId());

			ui.war3MapViewer.scriptUiState.setOriginFramesHidden(false);
			card.frame();
			assertTrue(ui.touchRing(box));
			drag(card, 0, skill, beside(skill, 50, 0));
			card.stage.fingers.up(0, beside(skill, 50, 0));
			step(card);
			assertEquals(OrderIds.thunderbolt, hero.getCurrentOrderId());
		}
	}

	@Test
	void theMinimapMovesTheCameraWhileABuildingIsPlaced() throws IOException {
		for (final TouchLayout layout : LAYOUTS) {
			for (final boolean mouse : new boolean[] { false, true }) {
				try (PlayedCard card = open(layout)) {
					final CUnit hero = selectedHero(card).getSimulationUnit();
					card.ui.commands.onClick(hero.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move,
							false);
					card.ui.cursorModelInstance = TestObjects.allocate(MdxComplexInstance.class);
					final String what = layout + (mouse ? " mouse" : " finger");
					assertTrue(card.ui.isPlacingBuilding(), what);
					final float[] at = beside(
							at(card, layout == TouchLayout.HERO_ARENA ? "arena minimap" : "minimap"), 20, 15);
					if (mouse) {
						card.stage.fingers.mouse(at, LEFT);
						card.stage.fingers.mouse(at, 0);
					}
					else {
						card.stage.fingers.down(0, at);
						card.stage.fingers.up(0, at);
					}
					assertTrue(card.ui.isPlacingBuilding(), "still in hand: " + what);
					assertEquals(0, hero.getCurrentOrderId(), what);
					assertTrue(card.ui.cameraManager.target.len() > 1, what);
					card.ui.cursorModelInstance = null;
				}
			}
		}
	}
}
