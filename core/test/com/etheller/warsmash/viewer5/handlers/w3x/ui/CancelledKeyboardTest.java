package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GestureEndTest.World;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

/** The player puts the on-screen keyboard away without Enter: what was typed stays, and a tap on it goes on with it. */
class CancelledKeyboardTest {
	@TempDir
	Path saves;
	private World world;
	private MeleeUI ui;
	private final List<String> sent = new ArrayList<>();
	private boolean asked;

	@BeforeEach
	void open() throws IOException {
		this.world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART);
		this.ui = this.world.ui;
		final Input input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("setOnscreenKeyboardVisible")) {
						this.asked = (boolean) arguments[0];
						if (!this.asked) {
							OnscreenKeyboard.setCoveredHeightPixels(0);
						}
						return null;
					}
					return method.invoke(input, arguments);
				});
		final CPlayer[] players = new CPlayer[this.world.viewer.getGameData().getMaxPlayers()];
		for (int i = 0; i < players.length; i++) {
			players[i] = i < 2 ? this.world.viewer.simulation.getPlayer(i) : TestObjects.allocate(CPlayer.class);
			TestObjects.set(players[i], "id", i);
			TestObjects.set(players[i], "name", "Player " + (i + 1));
		}
		TestObjects.set(this.world.viewer.simulation, "players", List.of(players));
		TestObjects.set(this.ui, "chat", new MeleeChat(this.ui.rootFrame, this.ui.uiViewport, this.world.viewer.simulation,
				players[0], 0.013f, host()));
	}

	@AfterEach
	void close() {
		this.world.close();
		OnscreenKeyboard.setTextFieldFocused(false);
	}

	/** Gives the line the focus as the game does. */
	private MeleeChat.Host host() {
		return (MeleeChat.Host) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { MeleeChat.Host.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("focusOn")) {
						TestObjects.call(this.ui.menus, "setChatFocus", new Class<?>[] { FocusableFrame.class }, arguments);
					}
					else if (method.getName().equals("sendChatMessage")) {
						this.sent.add((String) arguments[2]);
					}
					return method.getReturnType() == boolean.class ? (Object) true : null;
				});
	}

	private void type(final String text) {
		for (final char letter : text.toCharArray()) {
			this.ui.keyTyped(letter);
		}
	}

	/** The keyboard the box asked for comes up, or goes away without a word to the game. */
	private void keyboard(final boolean shown) {
		OnscreenKeyboard.setCoveredHeightPixels(shown ? Gdx.graphics.getHeight() / 2 : 0);
		this.ui.chat.followKeyboard();
	}

	private Rectangle line() {
		return this.ui.chat.getEntryBox().getRenderBounds();
	}

	private void tapLine() {
		final float[] at = this.world.fingers.pixels(line().x + (line().width / 2), line().y + (line().height / 2));
		this.world.fingers.down(0, at);
		this.world.fingers.up(0, at);
		this.world.fingers.pass(600);
	}

	@Test
	void theChatLineIsWrittenOnAfterATapAndSent() {
		final EditBoxFrame box = this.ui.chat.getEntryBox();
		this.ui.chat.openEntry(null);
		assertTrue(this.asked);
		final float low = line().y;
		keyboard(true);
		assertTrue(line().y > low);
		type("hel");
		this.asked = false;
		keyboard(false);
		assertEquals(low, line().y, 0.01f);
		assertTrue(this.ui.chat.isEntryOpen());
		assertEquals("hel", box.getText());
		for (int i = 0; i < 2; i++) {
			this.asked = false;
			tapLine();
			assertTrue(this.asked);
			assertNull(this.ui.scriptFocus);
			keyboard(true);
			keyboard(false);
		}
		this.ui.keyDown(Input.Keys.END);
		type("lo");
		assertEquals("hello", box.getText());
		// as the on-screen keyboard tells of its Enter
		type("\n");
		assertEquals(List.of("hello"), this.sent);
		assertFalse(this.ui.chat.isEntryOpen());
		assertFalse(OnscreenKeyboard.isTextFieldFocused());
	}

	@Test
	void theNameOfASavedGameIsWrittenOnAfterATap() throws IOException {
		final Input input = Gdx.input;
		try (GameFingers fingers = GameFingers.ofAWholeGame(new int[] { 2400, 1080 }, 100, HudStage.Data.WIDE, 2,
				this.saves.resolve("menu"), () -> {
				})) {
			final Input own = Gdx.input;
			Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
					(proxy, method, arguments) -> {
						if (method.getName().equals("setOnscreenKeyboardVisible")) {
							this.asked = (boolean) arguments[0];
							return null;
						}
						return method.invoke(own, arguments);
					});
			fingers.windows.openMenu();
			fingers.windows.press("SaveGameButton");
			final EditBoxFrame name = (EditBoxFrame) fingers.ui.rootFrame.getFrameByName("SaveGameFileEditBox", 0);
			String text = name.getText() == null ? "" : name.getText();
			for (final char letter : new char[] { 'a', 'b', 'c' }) {
				this.asked = false;
				final Rectangle at = name.getRenderBounds();
				final float[] middle = fingers.pixels(at.x + (at.width / 2), at.y + (at.height / 2));
				fingers.down(0, middle);
				fingers.up(0, middle);
				fingers.pass(600);
				assertTrue(this.asked);
				fingers.windows.keyboard(0.5f);
				fingers.ui.keyDown(Input.Keys.END);
				fingers.ui.keyTyped(letter);
				text += letter;
				fingers.windows.keyboard(0);
				assertEquals(text, name.getText());
			}
		}
		Gdx.input = input;
	}

	@Test
	void backClosesTheLineAfterwards() {
		this.ui.chat.openEntry(null);
		keyboard(true);
		type("no");
		keyboard(false);
		tapLine();
		keyboard(true);
		keyboard(false);
		this.ui.keyDown(Input.Keys.ESCAPE);
		assertFalse(this.ui.chat.isEntryOpen());
		assertFalse(OnscreenKeyboard.isTextFieldFocused());
		assertFalse(this.asked);
		assertEquals(List.of(), this.sent);
	}

	private static final class ShapesOfNothing extends ShapeRenderer {
		@Override
		public void dispose() {
		}
	}

	/** The phone ends the graphics or the activity while a line is written: the next game asks for no keyboard. */
	@Test
	void aLineLeftOpenGoesWithItsGame() {
		this.ui.chat.openEntry(null);
		keyboard(true);
		type("no");
		TestObjects.set(this.ui, "shapeRenderer", TestObjects.allocate(ShapesOfNothing.class));
		this.ui.dispose();
		assertFalse(OnscreenKeyboard.isTextFieldFocused());
		assertFalse(this.asked);
	}
}
