package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** A trigger that listens to a frame of the script gets its events beside what the frame does by itself, after it. */
class FrameHookTest {
	private static final int CLICK = 1;
	private static final int MOUSE_UP = 4;
	private static final int MOUSE_DOWN = 5;
	private static final int CHECKED = 7;
	private static final int WHEEL = 6;
	private static final int TEXT_CHANGED = 9;
	private static final int ITEM_CHANGED = 10;
	private static final int VALUE_CHANGED = 13;
	private static final int ENTER = 16;

	/** What happened, in order: the frame's own part or the event sent. */
	private final List<String> log = new ArrayList<>();
	private final FrameNatives natives = TestObjects.allocate(FrameNatives.class);
	private final FrameKeep keep = new FrameKeep();

	@BeforeEach
	void connect() {
		final CPlayerUnitOrderListener orders = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("frameEvent")) {
						this.log.add("event " + arguments[1] + " " + Math.round((Float) arguments[2])
								+ (((String) arguments[3]).isEmpty() ? "" : " " + arguments[3]));
					}
					return null;
				});
		TestObjects.set(this.natives, "ui", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class },
				(proxy, method, arguments) -> method.getName().equals("getUnitOrderListener") ? orders : null));
		TestObjects.set(this.natives, "keep", this.keep);
		TestObjects.set(this.natives, "viewer", TestObjects.allocate(War3MapViewer.class));
	}

	/** As registering an event of the script's frame does, for each of its events. */
	private void listen(final UIFrame frame) {
		this.keep.scriptFrames.add(frame);
		for (int event = 0; event < 2; event++) {
			TestObjects.call(this.natives, "hook", new Class<?>[] { UIFrame.class, int.class }, frame,
					this.keep.idOf(frame));
		}
	}

	private List<String> taken() {
		final List<String> taken = new ArrayList<>(this.log);
		this.log.clear();
		return taken;
	}

	private ScrollBarFrame bar(final GlueButtonFrame inc, final GlueButtonFrame dec, final GlueButtonFrame thumb) {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", null, true);
		bar.setIncButtonFrame(inc);
		bar.setDecButtonFrame(dec);
		bar.setThumbButtonFrame(thumb);
		bar.setChangeListener((gameUI, viewport, value) -> this.log.add("bar " + value));
		return bar;
	}

	private static GlueButtonFrame button(final String name) {
		return new GlueButtonFrame(name, null);
	}

	@Test
	void arrowsScrollAndTellTheTrigger() {
		final GlueButtonFrame inc = button("Inc");
		final GlueButtonFrame dec = button("Dec");
		final ScrollBarFrame bar = bar(inc, dec, button("Thumb"));
		listen(inc);
		listen(dec);
		inc.mouseDown(null, null);
		inc.mouseUp(null, null);
		inc.onClick(0);
		assertEquals(Arrays.asList("event " + MOUSE_DOWN + " 0", "bar 60", "event " + MOUSE_UP + " 0",
				"event " + CLICK + " 0"), taken());
		dec.mouseUp(null, null);
		assertEquals(50, bar.getValue());
		assertEquals(Arrays.asList("bar 50", "event " + MOUSE_UP + " 0"), taken());
	}

	@Test
	void thumbDragsAndTellsTheTrigger() {
		final GlueButtonFrame thumb = button("Thumb");
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), thumb);
		bar.getRenderBounds().set(0, 0, 10, 100);
		listen(thumb);
		thumb.mouseDown(null, null);
		thumb.mouseDragged(null, null, 5, 80);
		assertEquals(80, bar.getValue());
		assertEquals(Arrays.asList("event " + MOUSE_DOWN + " 0", "bar 80"), taken());
	}

	@Test
	void barTellsItsListFirstAndThenTheTrigger() {
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), button("Thumb"));
		listen(bar);
		bar.setValue(null, null, 70);
		assertEquals(Arrays.asList("bar 70", "event " + VALUE_CHANGED + " 70"), taken());
	}

	@Test
	void barKeepsItsTriggerWhenItGetsAnOwnerLater() {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", null, true);
		listen(bar);
		bar.setChangeListener((gameUI, viewport, value) -> this.log.add("bar " + value));
		bar.setValue(null, null, 70);
		assertEquals(Arrays.asList("bar 70", "event " + VALUE_CHANGED + " 70"), taken());
	}

	@Test
	void listBoxStillFollowsItsBar() {
		final ListBoxFrame box = TestObjects.allocate(ListBoxFrame.class);
		TestObjects.set(box, "scriptChildren", new ArrayList<UIFrame>());
		final ScrollBarFrame bar = bar(button("Inc"), button("Dec"), button("Thumb"));
		box.setScrollBarFrame(bar);
		listen(bar);
		assertEquals(box, TestObjects.get(bar, "changeListener"));
	}

	@Test
	void itemOfAMenuIsStillChosen() {
		final MenuFrame menu = new MenuFrame("Menu", null);
		menu.setOnClick((button, index) -> this.log.add("item " + index));
		menu.setItems(null, Arrays.asList(new MenuItem("a", 0), new MenuItem("b", 1)));
		final GlueButtonFrame item = (GlueButtonFrame) menu.getChildFrames().get(1);
		listen(item);
		item.onClick(0);
		assertEquals(Arrays.asList("item 1", "event " + CLICK + " 0"), taken());
	}

	@Test
	void checkBoxTellsTheClickAndTheCheck() {
		final CheckBoxFrame box = new CheckBoxFrame("Box", null);
		box.setOnClick(() -> this.log.add("own"));
		listen(box);
		box.onClick(0);
		assertEquals(Arrays.asList("own", "event " + CLICK + " 0", "event " + CHECKED + " 0"), taken());
	}

	private static EditBoxFrame editBox() {
		final BitmapFont.BitmapFontData letters = new BitmapFont.BitmapFontData();
		for (char letter = ' '; letter < 127; letter++) {
			letters.setGlyph(letter, new BitmapFont.Glyph());
		}
		final BitmapFont font = TestObjects.allocate(BitmapFont.class);
		TestObjects.set(font, "data", letters);
		final StringFrame line = TestObjects.allocate(Line.class);
		TestObjects.set(line, "frameFont", font);
		final EditBoxFrame box = new EditBoxFrame("Box", null, 0, Color.WHITE);
		box.setEditTextFrame(line);
		return box;
	}

	/** A line of text that is only kept, not laid out. */
	private static final class Line extends StringFrame {
		private String line;

		private Line() {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public String getText() {
			return this.line == null ? "" : this.line;
		}

		@Override
		public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
			this.line = text;
		}
	}

	@Test
	void whatIsTypedIsToldWithTheWholeText() {
		final EditBoxFrame box = editBox();
		listen(box);
		box.keyTyped('a');
		box.keyTyped('?');
		box.keyTyped('\b');
		assertEquals(Arrays.asList("event " + TEXT_CHANGED + " 0 a", "event " + TEXT_CHANGED + " 0 a?"), taken());
		box.keyDown(Input.Keys.BACKSPACE);
		box.keyDown(Input.Keys.ENTER);
		box.keyTyped('\n');
		assertEquals(Arrays.asList("event " + TEXT_CHANGED + " 0 a", "event " + ENTER + " 0 a"), taken());
	}

	/** The on-screen keyboard has no Enter key, only its line break; a keyboard plugged in gives both. */
	@Test
	void enterOfTheOnScreenKeyboardIsToldOnce() {
		final TouchInputRouter before = TouchInputRouter.installedRouter();
		TouchInputRouter.install(new TouchInputRouter(TouchSettings.fromIni(null, 1, ControlScheme.TOUCH), () -> 0,
				false));
		final Input input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> null);
		try {
			final EditBoxFrame box = editBox();
			listen(box);
			box.keyTyped('a');
			box.keyTyped('\n');
			assertEquals(Arrays.asList("event " + TEXT_CHANGED + " 0 a", "event " + ENTER + " 0 a"), taken());
			box.keyDown(Input.Keys.ENTER);
			box.keyTyped('\n');
			assertEquals(Arrays.asList("event " + ENTER + " 0 a"), taken());
			box.keyTyped('\r');
			assertEquals(Arrays.asList("event " + ENTER + " 0 a"), taken());
		}
		finally {
			Gdx.input = input;
			TouchInputRouter.install(before);
		}
	}

	@Test
	void aSliderTellsItsValue() {
		final ScrollBarFrame slider = new ScrollBarFrame("Slider", null, true);
		listen(slider);
		slider.setValue(null, null, 30);
		assertEquals(Arrays.asList("event " + VALUE_CHANGED + " 30"), taken());
		slider.setValue(null, null, 30);
		assertEquals(Arrays.asList(), taken());
	}

	@Test
	void aPopupTellsItsItem() {
		final PopupMenuFrame popup = new PopupMenuFrame("Popup", null);
		final MenuFrame menu = new MenuFrame("Menu", popup);
		popup.setPopupMenuFrame(menu);
		menu.setItems(null, Arrays.asList(new MenuItem("a", 0), new MenuItem("b", 1)));
		listen(popup);
		popup.onClickItem(0, 1);
		assertEquals(Arrays.asList("event " + ITEM_CHANGED + " 1"), taken());
	}

	@Test
	void theWheelIsToldOnlyForAFrameWithATrigger() {
		final UIFrame frame = button("Frame");
		listen(frame);
		this.natives.mouseWheel(frame, 1);
		assertEquals(Arrays.asList(), taken());
		this.keep.registrations.put(this.keep.idOf(frame), new java.util.concurrent.CopyOnWriteArrayList<>());
		this.natives.mouseWheel(frame, 1);
		this.natives.mouseWheel(frame, -1);
		assertEquals(Arrays.asList("event " + WHEEL + " 1", "event " + WHEEL + " -1"), taken());
	}

	@Test
	void aDialogTellsThatItWasAcceptedOrCancelled() {
		final Map<String, String> files = new HashMap<>();
		files.put("own.toc", "own.fdf\r\n");
		files.put("own.fdf", "Frame \"DIALOG\" \"OwnDialog\" { Width 0.2, Height 0.1, DialogOkButton \"OwnOk\","
				+ " DialogCancelButton \"OwnCancel\", Frame \"FRAME\" \"OwnRow\" { Frame \"BUTTON\" \"OwnOk\" { }"
				+ " Frame \"BUTTON\" \"OwnCancel\" { } Frame \"BUTTON\" \"OwnOther\" { } } }\n");
		final GameUI gameUI = new ScreenlessGameUI(files).gameUI;
		try {
			gameUI.loadTOCFile("own.toc");
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		final UIFrame dialog = gameUI.createFrame("OwnDialog", gameUI, 0, 0);
		final UIFrame ok = gameUI.getFrameByName("OwnOk", 0);
		final UIFrame cancel = gameUI.getFrameByName("OwnCancel", 0);
		this.keep.scriptFrames.addAll(Arrays.asList(dialog, ok, cancel));
		this.natives.click(ok);
		assertEquals(Arrays.asList(), taken(), "no trigger listens");
		this.keep.registrations.put(this.keep.idOf(dialog), new ArrayList<>());
		this.natives.click(ok);
		assertEquals(Arrays.asList("event 15 0"), taken());
		this.natives.click(cancel);
		assertEquals(Arrays.asList("event 14 0"), taken());
		this.natives.click(gameUI.getFrameByName("OwnOther", 0));
		assertEquals(Arrays.asList(), taken());
	}
}
