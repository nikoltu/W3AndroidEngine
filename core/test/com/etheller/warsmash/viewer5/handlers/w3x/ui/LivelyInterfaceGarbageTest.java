package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.DrawnPicture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;

/**
 * The console with everything on it in use, drawn: a card of buttons that all cool down, buffs, hero buttons, a
 * leaderboard, a multiboard and timer windows; and the Hero Arena layout with its own console, twelve units selected,
 * minions, and the bar of the teams' heroes with a finger resting on it. A frame in which no text changes makes nothing.
 */
class LivelyInterfaceGarbageTest {
	private static final int SELECTED = 12;
	private static final int FIRST_UNIT = 200;
	private static final int FIRST_ABILITY = 300;
	private static final int BUTTONS = MeleeUI.COMMAND_CARD_HEIGHT * MeleeUI.COMMAND_CARD_WIDTH;
	private static final int SKILLS = 4;
	private static final int MINION_TYPES = 3;
	private static final int DEAD = 3;
	private static final War3ID TYPE = War3ID.fromString("hfoo");

	@TempDir
	Path saves;

	private final NoBatch batch = TestObjects.allocate(NoBatch.class);
	private final GlyphLayout glyphLayout = new GlyphLayout();

	/** Draws nothing, but counts. */
	private static final class NoBatch extends SpriteBatch {
		private int drawn;
		private int bound;
		private Texture last;
		/** What is drawn and where, in order, when it is kept. */
		private List<String> places;
		private DrawnPicture picture;

		private void drawn(final Texture texture, final float x, final float y) {
			this.drawn++;
			if (texture != this.last) {
				this.bound++;
				this.last = texture;
			}
			if (this.places != null) {
				this.places.add(System.identityHashCode(texture) + " at " + x + " " + y);
			}
		}

		@Override
		public void setTransformMatrix(final Matrix4 transform) {
			getTransformMatrix().set(transform);
		}

		@Override
		public void setBlendFunction(final int source, final int destination) {
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
			if (this.picture != null) {
				this.picture.quads(texture, vertices, offset, count);
			}
			drawn(texture, vertices[offset], vertices[offset + 1]);
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			draw(texture, x, y, width, height, 0, 1, 1, 0);
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
			if (this.picture != null) {
				this.picture.rectangle(texture, x, y, width, height, getPackedColor(), u, v, u2, v2);
			}
			drawn(texture, x, y);
		}

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width, final float height) {
			draw(region.getTexture(), x, y, width, height, region.getU(), region.getV2(), region.getU2(), region.getV());
		}
	}

	@Test
	void theConsoleInFullUse() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			final BitmapFont font = ui.rootFrame.generateFont(0.011f);
			nothingMade("the console", () -> {
				fingers.windows.hud.stage.frame();
				ui.rootFrame.render(this.batch, font, this.glyphLayout);
			});
		}
	}

	/** The card draws what it drew button by button, but binds the pictures all its buttons share only once. */
	@Test
	void theButtonsOfTheCardShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			final BitmapFont font = ui.rootFrame.generateFont(0.011f);
			this.batch.places = new ArrayList<>();
			ui.smashCommandButtons.render(this.batch, font, this.glyphLayout);
			final List<String> together = this.batch.places;
			final int bound = this.batch.bound;

			this.batch.places = new ArrayList<>();
			for (final CommandCardIcon[] row : ui.commandCard) {
				for (final CommandCardIcon icon : row) {
					icon.render(this.batch, font, this.glyphLayout);
				}
			}
			final List<String> single = this.batch.places;
			assertTrue((this.batch.bound - bound) >= (3 * BUTTONS), "one by one " + (this.batch.bound - bound));
			assertTrue(bound <= (BUTTONS + 2), "together " + bound);
			assertNotEquals(single, together);

			// a button a script puts over another one covers all of it
			final Rectangle over = ui.commandCard[0][1].getRenderBounds();
			final float x = over.x;
			over.x = ui.commandCard[0][0].getRenderBounds().x + 1;
			this.batch.places = new ArrayList<>();
			ui.smashCommandButtons.render(this.batch, font, this.glyphLayout);
			assertEquals(single, this.batch.places);
			over.x = x;

			Collections.sort(single);
			Collections.sort(together);
			assertEquals(single, together);
		}
	}

	@Test
	void theHeroesOfTheBarShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			fingers.windows.hud.setHeroes(TouchHudGeometry.HERO_BAR_SIZE);
			final HeroBarIcon[] icons = (HeroBarIcon[]) TestObjects.get(ui.groups, "heroBarIcons");
			dress(icons);
			final Texture box = picture();
			for (final HeroBarIcon icon : icons) {
				assertTrue(icon.isVisible());
				((TextureFrame) icon.getPointsOverlay()).setTexture(box);
				icon.setSkillPoints(2, true);
			}
			ui.rootFrame.positionBounds(ui.rootFrame, ui.uiViewport);
			// the picture of each, and once the borders, both fills, the box and the font
			sharesPictures(ui, (SimpleFrame) ui.heroBar, icons.length + 5);

			// a button a script puts over the next one
			icons[0].getRenderBounds().set(icons[1].getRenderBounds());
			assertEquals(boundIn(ui, (SimpleFrame) ui.heroBar, false), boundIn(ui, (SimpleFrame) ui.heroBar, true));
		}
	}

	@Test
	void theUnitsOfAGroupShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			final GameUI root = ui.rootFrame;
			final SimpleFrame panel = ui.smashSimpleInfoPanel;
			final float size = panel.getAssignedWidth() / 8;
			final MultiSelectionIcon[] icons = new MultiSelectionIcon[SELECTED];
			for (int i = 0; i < icons.length; i++) {
				final MultiSelectionIcon icon = new MultiSelectionIcon("Unit" + i, panel, null, i);
				final TextureFrame picture = new TextureFrame("picture", icon, false, null);
				final SimpleStatusBarFrame life = new SimpleStatusBarFrame("life", panel, true, true, 3);
				final SimpleStatusBarFrame mana = new SimpleStatusBarFrame("mana", panel, true, true, 3);
				icon.setWidth(size);
				icon.setHeight(size);
				icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, panel, FramePoint.TOPLEFT, size * 1.1f * (i % 6),
						-size * 1.5f * (i / 6)));
				picture.addSetPoint(new SetPoint(FramePoint.CENTER, icon, FramePoint.CENTER, 0, 0));
				life.addSetPoint(new SetPoint(FramePoint.TOP, picture, FramePoint.BOTTOM, 0, -1));
				mana.addSetPoint(new SetPoint(FramePoint.TOP, life, FramePoint.BOTTOM, 0, -1));
				icon.set(picture, life, mana);
				panel.add(icon);
				icons[i] = icon;
			}
			dress(icons);
			for (int i = 0; i < icons.length; i++) {
				if (i < 4) {
					icons[i].showFocused(root, ui.uiViewport);
				}
				else {
					icons[i].showUnFocused(root, ui.uiViewport);
				}
				icons[i].setManaBarVisible((i % 3) > 0);
			}
			root.positionBounds(root, ui.uiViewport);
			sharesPictures(ui, panel, icons.length + 3);

			// a frame without layers between them is drawn in its place
			final TextureFrame between = new TextureFrame("between", panel, false, null);
			between.setTexture(picture());
			between.setSetAllPoints(true);
			panel.add(panel.getChildFrames().indexOf(icons[6]), between);
			root.positionBounds(root, ui.uiViewport);
			sharesPictures(ui, panel, icons.length + 7);
		}
	}

	@Test
	void theButtonsOfTheTopBarShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			final GameUI root = ui.rootFrame;
			final Texture stone = picture();
			final Texture light = picture();
			SimpleButtonFrame last = null;
			for (final String name : new String[] { "TopQuests", "TopMenu", "TopAllies", "TopChat" }) {
				final SimpleButtonFrame button = (SimpleButtonFrame) root.getFrameByName(name, 0);
				final StringFrame text = root.createStringFrame(name + "Text", button, Color.WHITE, TextJustify.CENTER,
						TextJustify.MIDDLE, 0.011f);
				root.remove(text);
				text.addSetPoint(new SetPoint(FramePoint.CENTER, button, FramePoint.CENTER, 0, 0));
				root.setText(text, "Name");
				button.setButtonText(text);
				button.setHighlightText(text);
				button.setControlBackdrop(all(button, stone));
				button.setControlMouseOverHighlight(all(button, light));
				button.setEnabled(true);
				last = button;
			}
			root.positionBounds(root, ui.uiViewport);
			final SimpleFrame bar = (SimpleFrame) ui.upperButtonBar;
			sharesPictures(ui, bar, 2);
			last.mouseEnter(root, ui.uiViewport);
			sharesPictures(ui, bar, 3);
		}
	}

	private static TextureFrame all(final UIFrame parent, final Texture texture) {
		final TextureFrame frame = new TextureFrame("all", parent, false, null);
		frame.setTexture(texture);
		frame.setSetAllPoints(true);
		return frame;
	}

	/** A picture for each unit, and the same border and fills for all of them, as in the game. */
	private static void dress(final MultiSelectionIcon[] icons) {
		final Texture border = picture();
		final Texture life = picture();
		final Texture mana = picture();
		for (int i = 0; i < icons.length; i++) {
			icons[i].setVisible(true);
			icons[i].setTexture(picture());
			icons[i].getHpBarFrame().getBorderFrame().setTexture(border);
			icons[i].getManaBarFrame().getBorderFrame().setTexture(border);
			icons[i].getHpBarFrame().getBarFrame().setTexture(life);
			icons[i].getManaBarFrame().getBarFrame().setTexture(mana);
			icons[i].setLifeRatioRemaining((i + 1f) / icons.length);
			icons[i].setManaRatioRemaining(0.5f);
		}
	}

	private int boundIn(final MeleeUI ui, final SimpleFrame frame, final boolean layers) {
		frame.setChildrenInLayers(layers);
		return drawn(() -> frame.render(this.batch, ui.rootFrame.generateFont(0.011f), this.glyphLayout));
	}

	private int drawn(final Runnable frame) {
		this.batch.picture = new DrawnPicture();
		this.batch.bound = 0;
		this.batch.last = null;
		this.batch.setColor(Color.WHITE);
		frame.run();
		return this.batch.bound;
	}

	private void sharesPictures(final MeleeUI ui, final SimpleFrame frame, final int most) {
		final int single = boundIn(ui, frame, false);
		final DrawnPicture before = this.batch.picture;
		final int together = boundIn(ui, frame, true);
		assertNull(before.difference(this.batch.picture));
		assertTrue(before.size() > 0);
		assertTrue((together <= most) && (together < single), "together " + together + ", one by one " + single);
	}

	@Test
	void theCellsOfABoardShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(false)) {
			final MeleeUI ui = fingers.ui;
			final BitmapFont font = ui.rootFrame.generateFont(0.011f);
			final Runnable frame = () -> ui.rootFrame.render(this.batch, font, this.glyphLayout);
			final int together = drawn(frame);
			final DrawnPicture picture = this.batch.picture;
			arrangeIcons(ui.multiboard, false);
			final int single = drawn(frame);
			assertNull(picture.difference(this.batch.picture));
			assertTrue((single - together) >= 25, "together " + together + ", one by one " + single);

			// a text of several lines reaches into the rows under it, and keeps its place among the icons
			arrangeIcons(ui.multiboard, true);
			assertEquals(together, drawn(frame));
			final CMultiboard board = fingers.windows.hud.stage.simulation.getShownMultiboard();
			board.getRows().get(0).get(0).value = "one|ntwo";
			board.setTitle("Another title");
			fingers.windows.boardsFrame();
			assertEquals(single, drawn(frame));
			final CMultiboard next = new CMultiboard();
			next.setRowCount(2);
			next.setColumnCount(2);
			next.setItemsWidth(0.05f);
			next.setItemsValue("text");
			next.setDisplayed(true);
			fingers.windows.hud.stage.simulation.setShownMultiboard(next);
			fingers.windows.boardsFrame();
			assertEquals(true, TestObjects.get(ui.multiboard, "iconsUnder"));
		}
	}

	private static void arrangeIcons(final MeleeUIMultiboard board, final boolean under) {
		TestObjects.call(board, "arrangeIcons", new Class<?>[] { boolean.class }, under);
	}

	/** The heroes of both teams, the squares of a group and the buffs bind what they share once. */
	@Test
	void thePartsOfTheHeroArenaShareWhatTheyAreDrawnWith() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(true)) {
			final MeleeUI ui = fingers.ui;
			arena(fingers);
			final HeroArenaHud console = fingers.windows.hud.arenaHud();
			console.layout();
			console.update(1000);
			console.render(this.batch, ui.commands.frameState(false).arena, 1000);
			TestObjects.set(ui, "arenaHeldSlot", -1);
			final Class<?>[] types = { SpriteBatch.class };
			// the rims, one picture, the plain areas and the font
			assertEquals(4, drawn(() -> TestObjects.call(console, "renderRow", types, this.batch)));
			final int buffs = (int) Arrays.stream(ui.buffBarIcons).filter(icon -> icon.getTexture() != null).count();
			assertEquals(buffs + 1, drawn(() -> TestObjects.call(console, "renderBuffs", types, this.batch)));
			// one picture of a hero in this stage, the plain areas and the font
			assertEquals(3, drawn(() -> TestObjects.call(ui, "renderArena", types, this.batch)));
		}
	}

	@Test
	void theHeroArenaLayoutInFullUse() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(true)) {
			final MeleeUI ui = fingers.ui;
			final BitmapFont font = ui.rootFrame.generateFont(0.011f);
			arena(fingers);
			final HeroArenaHud console = fingers.windows.hud.arenaHud();
			final ArenaHudModel hero = ui.commands.frameState(false).arena;
			final int[] frames = new int[1];
			nothingMade("the windows of the arena", () -> {
				fingers.windows.hud.stage.frame();
				ui.rootFrame.render(this.batch, font, this.glyphLayout);
			});
			nothingMade("the arena's console", () -> {
				final long now = 1000 + (16 * frames[0]++);
				hero.xpRatio = (frames[0] % 100) / 100f;
				hero.selectedShare[frames[0] % SELECTED] = hero.xpRatio;
				console.layout();
				console.update(now);
				console.renderLower(this.batch, hero, null);
				console.render(this.batch, hero, now);
			});
			assertEquals("+7", TestObjects.get(console, "moreUnitsText"));

			final Method render = MeleeUI.class.getDeclaredMethod("renderArena", SpriteBatch.class);
			render.setAccessible(true);
			final Object[] arguments = { this.batch };
			for (final int held : new int[] { 1, DEAD, HeroArenaBar.SIDE_STRIDE + DEAD }) {
				TestObjects.set(ui, "arenaHeldSlot", held);
				nothingMade("the bar of the heroes, " + held + " held", () -> {
					try {
						render.invoke(ui, arguments);
					}
					catch (final ReflectiveOperationException exc) {
						throw new IllegalStateException(exc);
					}
				});
			}
		}
	}

	/** The tip of the bar follows the hero it tells of, though its texts are kept. */
	@Test
	void theTipOfTheHeroBarTellsOfTheHeroAsItIs() throws ReflectiveOperationException, IOException {
		try (GameFingers fingers = stage(true)) {
			arena(fingers);
			final Object bar = TestObjects.get(fingers.ui, "arenaBar");
			final HeroArenaRoster roster = (HeroArenaRoster) TestObjects.get(fingers.ui, "arenaRoster");
			final HeroArenaRoster.Slot slot = roster.ally(0);
			assertEquals("Hero 0 - Player, level 3", tip(bar, "tipLine", slot));
			assertEquals("Hero 1 - Player, level 4", tip(bar, "tipLine", roster.ally(1)));
			slot.level = 9;
			assertEquals("Hero 0 - Player, level 9", tip(bar, "tipLine", slot));
			slot.playerName = null;
			assertEquals("Hero 0", tip(bar, "tipLine", slot));
			slot.known = false;
			assertEquals("Not seen", tip(bar, "tipLine", slot));
			slot.reviveSeconds = 20;
			assertEquals("Back in 0:20", tip(bar, "tipFallen", slot));
			slot.reviveSeconds = 19;
			assertEquals("Back in 0:19", tip(bar, "tipFallen", slot));
			slot.approximate = true;
			assertEquals("Back in ~0:19", tip(bar, "tipFallen", slot));
			slot.reviveSeconds = HeroArenaRoster.NO_TIME;
			assertEquals("Dead", tip(bar, "tipFallen", slot));
		}
	}

	private static Object tip(final Object bar, final String text, final HeroArenaRoster.Slot slot) {
		return TestObjects.call(bar, text, new Class<?>[] { HeroArenaRoster.Slot.class }, slot);
	}

	private void nothingMade(final String what, final Runnable frame) {
		this.batch.drawn = 0;
		final long bytes = AllocatedBytes.perRun(frame);
		assertTrue(this.batch.drawn > 0, what + " is drawn");
		assertEquals(0, bytes, "bytes in a frame of " + what);
	}

	private GameFingers stage(final boolean arena) throws ReflectiveOperationException, IOException {
		TestObjects.set(this.batch, "color", new Color());
		TestObjects.set(this.batch, "transformMatrix", new Matrix4());
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], arena, 3, WindowFrames.all(0.4f));
		final GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves),
				arena ? TouchLayout.HERO_ARENA : TouchLayout.SMART);
		final MeleeUI ui = fingers.ui;
		Gdx.graphics = answeringOnce(Gdx.graphics);
		TestObjects.set(ui.rootFrame, "framePointToAssignment", new EnumMap<>(FramePoint.class));
		TestObjects.set(ui.rootFrame, "renderScale", 1f);
		TestObjects.set(ui.rootFrame, "renderAlpha", 1f);
		ui.rootFrame.setRenderedChildren(0, Integer.MAX_VALUE);
		if (arena) {
			// the stage finds it by reflection
			TestObjects.set(TestObjects.get(ui, "arenaBar"), "topBarBottom", (DoubleSupplier) () -> 700);
		}
		hud.portrait();
		hud.setHeroes(3);
		fingers.windows.boards();
		for (final BuffBarIcon icon : ui.buffBarIcons) {
			TestObjects.set(icon, "visible", true);
			TestObjects.set(icon, "texture", picture());
		}
		final CommandCardModel card = new CommandCardModel();
		for (int i = 0; i < BUTTONS; i++) {
			final CommandButtonModel button = card.nextButton();
			button.slot = i;
			button.id = 852000 + i;
			button.kind = CommandButtonModel.KIND_ABILITY;
			button.abilityHandleId = FIRST_ABILITY + i;
			button.enabled = true;
			button.iconTexture = picture();
			button.charges = i % 3;
			button.tooltip.title = "Skill";
			button.tooltip.body = "Does something.";
			// so long that the second it shows is the same for the whole test
			button.cooldownRemaining = 100_000;
			button.cooldownTotal = 200_000;
		}
		for (final CommandCardIcon[] row : ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				TestObjects.set(icon, "autocastFrame", null);
			}
		}
		ui.commands.showCommandCard(card, new UnitDetailsModel());
		for (final CommandCardIcon[] row : ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				assertTrue(icon.hasCooldown());
				TestObjects.set(TestObjects.get(icon, "cooldownFrame"), "instance", model());
			}
		}
		return fingers;
	}

	/** The Hero Arena layout's own parts, whose pictures and texts the stage leaves out. */
	private static void arena(final GameFingers fingers) throws ReflectiveOperationException {
		final MeleeUI ui = fingers.ui;
		final Object viewer = fingers.windows.hud.stage.viewer;
		TestObjects.set(viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(viewer, "timeScale", 1f);
		final IconTexture icon = new IconTexture(ui.rootFrame, InterfaceStage.ICON);
		final Map<War3ID, Object> unitIcons = new HashMap<>();
		unitIcons.put(TYPE, new UnitIconUI(icon, icon, 0, 0, "Unit", "", 'q', "", ""));
		final AbilityDataUI data = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(data, "rawcodeToUnitUI", unitIcons);

		final HeroArenaHud console = fingers.windows.hud.arenaHud();
		pictures(console);
		final ArenaHudModel hero = ui.commands.frameState(false).arena;
		hero.written = true;
		hero.unit = HudStage.FIRST_HERO;
		hero.owned = true;
		hero.hero = true;
		hero.heroLevel = 5;
		hero.skillPoints = 1;
		hero.life = 100;
		hero.maxLife = 500;
		hero.mana = 100;
		hero.maxMana = 200;
		hero.itemCapacity = 6;
		final Map<War3ID, Object> abilities = new ConcurrentHashMap<>();
		for (int i = 0; i < SKILLS; i++) {
			final AbilityUI ability = TestObjects.allocate(AbilityUI.class);
			final IconUI skillIcon = new IconUI(icon, icon, 0, 0, "Skill", "Does something.", 'q');
			TestObjects.set(ability, "learnIconUI", skillIcon);
			TestObjects.set(ability, "onIconUIs", Collections.singletonList(skillIcon));
			hero.skill[i] = War3ID.fromString("AHb" + i);
			hero.skillLevel[i] = 1;
			hero.skillMaxLevel[i] = 3;
			hero.skillAbility[i] = FIRST_ABILITY + i;
			hero.skillLearnable[i] = i == 1;
			abilities.put(hero.skill[i], ability);
		}
		hero.skillCount = SKILLS;
		TestObjects.set(data, "rawcodeToUI", abilities);
		TestObjects.set(viewer, "abilityDataUI", data);
		hero.typeGroupCount = MINION_TYPES;
		for (int i = 0; i < MINION_TYPES; i++) {
			hero.typeGroupType[i] = TYPE;
			hero.typeGroupName[i] = "Minion";
			hero.typeGroupCountOf[i] = 4;
			hero.typeGroupLife[i] = 0.4f;
		}
		hero.selectedCount = SELECTED;
		ui.selectedUnits = new ArrayList<>();
		for (int i = 0; i < SELECTED; i++) {
			hero.selectedUnit[i] = FIRST_UNIT + i;
			hero.selectedType[i] = TYPE;
			final CUnit unit = TestObjects.allocate(CUnit.class);
			TestObjects.set(unit, "handleId", FIRST_UNIT + i);
			final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(peer, "simulationUnit", unit);
			ui.selectedUnits.add(peer);
		}
		console.commandCardChanged();
		TestObjects.set(ui, "ringFingerPoint", new float[2]);
		TestObjects.set(ui, "heroDirection", new float[2]);
		heroBar(ui);
	}

	private static void heroBar(final MeleeUI ui) throws ReflectiveOperationException {
		final Object bar = TestObjects.get(ui, "arenaBar");
		pictures(bar);
		TestObjects.set(bar, "font", ui.rootFrame.generateFont(0.011f));
		TestObjects.set(bar, "glyphLayout", new GlyphLayout());
		TestObjects.set(bar, "color", new Color());
		TestObjects.set(bar, "timeTexts", new String[3600]);
		TestObjects.set(bar, "approximateTexts", new String[3600]);
		TestObjects.set(bar, "pointTexts", new String[HeroArenaRoster.MAX_LEVEL + 1]);
		TestObjects.set(bar, "levelTexts", new String[HeroArenaRoster.MAX_LEVEL + 1]);
		TestObjects.set(bar, "allyScoreText", "0");
		TestObjects.set(bar, "enemyScoreText", "0");
		TestObjects.set(bar, "texts", new HeroArenaBar.Texts() {
			@Override
			public String backIn(final String time) {
				return "Back in " + time;
			}

			@Override
			public String dead() {
				return "Dead";
			}

			@Override
			public String unknownHero() {
				return "Not seen";
			}

			@Override
			public String levelOf(final int level) {
				return "level " + level;
			}
		});
		final HeroArenaRoster roster = (HeroArenaRoster) TestObjects.get(ui, "arenaRoster");
		TestObjects.set(roster, "allyKills", 3);
		for (int i = 0; i < roster.allyCount(); i++) {
			for (final HeroArenaRoster.Slot slot : new HeroArenaRoster.Slot[] { roster.ally(i), roster.enemy(i) }) {
				slot.type = TYPE;
				slot.known = true;
				slot.visibleNow = true;
				slot.level = 3 + i;
				slot.life = 0.6f;
				slot.enemy = slot == roster.enemy(i);
				slot.dead = i == DEAD;
				slot.reviveSeconds = slot.dead ? 20 : HeroArenaRoster.NO_TIME;
				slot.heroName = "Hero " + i;
				slot.playerName = "Player";
			}
		}
	}

	private static Texture picture() {
		final Texture picture = TestObjects.allocate(Texture.class);
		TestObjects.set(picture, "data", InterfaceStage.nothing(TextureData.class));
		return picture;
	}

	private static void pictures(final Object owner) throws ReflectiveOperationException {
		for (final Field field : owner.getClass().getDeclaredFields()) {
			if ((field.getType() == Texture.class) && !Modifier.isStatic(field.getModifiers())) {
				field.setAccessible(true);
				field.set(owner, picture());
			}
		}
	}

	/** A model without its file, with the vectors its place is set in. */
	private static MdxComplexInstance model() throws ReflectiveOperationException {
		final MdxComplexInstance model = TestObjects.allocate(MdxComplexInstance.class);
		for (Class<?> type = model.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				field.setAccessible(true);
				if (field.get(model) == null) {
					if (field.getType().getPackage() == Matrix4.class.getPackage()) {
						field.set(model, field.getType().getDeclaredConstructor().newInstance());
					}
					else if (field.getType() == List.class) {
						field.set(model, new ArrayList<>());
					}
				}
			}
		}
		return model;
	}

	/** The stand-in for the screen makes an object of each number it tells; so it tells each kept one again. */
	private static Graphics answeringOnce(final Graphics screen) {
		final Map<Method, Object> answers = new HashMap<>();
		return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, arguments) -> {
					if (arguments != null) {
						return method.invoke(screen, arguments);
					}
					Object answer = answers.get(method);
					if (answer == null) {
						answer = method.invoke(screen);
						answers.put(method, answer);
					}
					return answer;
				});
	}
}
