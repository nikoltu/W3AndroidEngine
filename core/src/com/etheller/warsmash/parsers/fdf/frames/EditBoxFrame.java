package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.util.SteadyClock;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;

public class EditBoxFrame extends AbstractRenderableFrame implements FocusableFrame {
	/** Seconds a key is held before it repeats, and between two repeats, as Windows sets them. */
	private static final float REPEAT_DELAY = 0.5f;
	private static final float REPEAT_PERIOD = 0.033f;

	private UIFrame controlBackdrop;
	private final float editBorderSize;
	private final Color editCursorColor;
	private StringFrame editTextFrame;
	private boolean focused = false;
	private boolean enabled = true;
	private int cursorIndex;
	/** The first letter that is shown: a text wider than the box is shown as far as it fits around the cursor. */
	private int shownFrom;
	// what the shown part was last found for
	private String fittedText;
	private String fittedPart;
	private int fittedCursor;
	private float fittedWidth;
	private BitmapFont fittedFont;
	/** The frames the definition gives it, in the order of the definition, as scripts count them. */
	private final List<UIFrame> scriptChildren = new ArrayList<>();

	// TODO design in such a way that references to these are not held !! very bad
	// code design here
	private GameUI gameUI;
	private Viewport viewport;
	private GlyphLayout glyphLayout;
	private Runnable onChange;
	private Runnable scriptOnChange;
	private Runnable onEnter;
	private Runnable scriptOnEnter;
	private CharacterFilter filter = CharacterFilter.DEFAULT;
	/** The most characters that can be typed, 0 for no end. */
	/** A whole book in the clipboard would stand still in a box without a limit. */
	private static final int PASTED_MOST = 4096;
	private int maxLength;
	/** The key held down that moves or deletes, 0 for none, and the seconds until it does so again. */
	private int heldKey;
	private float repeatIn;
	private boolean drawnElsewhere;
	/** The Enter key was told, and the line break it types is still to come. */
	private boolean enterTold;

	public EditBoxFrame(final String name, final UIFrame parent, final float editBorderSize,
			final Color editCursorColor) {
		super(name, parent);
		this.editBorderSize = editBorderSize;
		this.editCursorColor = editCursorColor;
	}

	private void scriptChild(final UIFrame replaced, final UIFrame child) {
		GlueButtonFrame.keepScriptChild(this.scriptChildren, replaced, child);
		notifyWatcher();
	}

	/** The children of the box as BlzFrameGetChild counts them: the frames of its definition, in its order. */
	public List<UIFrame> getScriptChildren() {
		return Collections.unmodifiableList(this.scriptChildren);
	}

	public void setControlBackdrop(final UIFrame controlBackdrop) {
		scriptChild(this.controlBackdrop, controlBackdrop);
		this.controlBackdrop = controlBackdrop;
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		this.gameUI = gameUI;
		this.viewport = viewport;
		if (this.controlBackdrop != null) {
			this.controlBackdrop.positionBounds(gameUI, viewport);
		}
		if (this.editTextFrame != null) {
			this.editTextFrame.positionBounds(gameUI, viewport);
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		this.glyphLayout = glyphLayout;
		if (this.drawnElsewhere) {
			return;
		}
		if (this.controlBackdrop != null) {
			this.controlBackdrop.render(batch, baseFont, glyphLayout);
		}
		if (this.editTextFrame == null) {
			return;
		}
		showPart(glyphLayout);
		this.editTextFrame.render(batch, baseFont, glyphLayout);
		if (this.focused) {
			final long time = SteadyClock.millis();
			if ((time % 500) > 250) {
				final BitmapFont frameFont = this.editTextFrame.getFrameFont();
				frameFont.setColor(this.editCursorColor);
				final int cursorRenderPosition = Math.min(this.cursorIndex - this.shownFrom,
						this.editTextFrame.getDisplayText().length());
				glyphLayout.setText(frameFont, this.editTextFrame.getDisplayText().substring(0, cursorRenderPosition));
				final float cursorXOffset = glyphLayout.width;
				glyphLayout.setText(frameFont, "|");
				frameFont.draw(batch, "|",
						(this.editTextFrame.getFramePointX(FramePoint.LEFT) + cursorXOffset) - (glyphLayout.width / 2),
						this.editTextFrame.getFramePointY(FramePoint.LEFT) + ((frameFont.getCapHeight()) / 2));
			}
		}
	}

	/** Shows as much of the text as the box has room for, with the cursor in it while the box is written in. */
	private void showPart(final GlyphLayout glyphLayout) {
		final StringFrame shown = this.editTextFrame;
		final String text = shown.getText();
		this.cursorIndex = Math.min(this.cursorIndex, text.length());
		final int cursor = this.focused ? this.cursorIndex : 0;
		final float width = shown.getRenderBounds().width;
		final BitmapFont font = shown.getFrameFont();
		if (text.equals(this.fittedText) && (cursor == this.fittedCursor) && (width == this.fittedWidth)
				&& (font == this.fittedFont) && ((this.fittedPart == null) || this.fittedPart.equals(shown.getDisplayText()))) {
			return;
		}
		if (this.fittedPart != null) {
			shown.setText(text, this.gameUI, this.viewport);
			this.fittedPart = null;
		}
		this.fittedText = text;
		this.fittedCursor = cursor;
		this.fittedWidth = width;
		this.fittedFont = font;
		// the stars of a password have their own width
		final String full = shown.getDisplayText().length() == text.length() ? shown.getDisplayText() : text;
		if ((this.gameUI == null) || (width <= 0) || !isWider(glyphLayout, font, full, 0, full.length(), width)) {
			this.shownFrom = 0;
			return;
		}
		int from = Math.min(this.shownFrom, cursor);
		while (isWider(glyphLayout, font, full, from, cursor, width)) {
			from++;
		}
		// what is deleted at the end lets the letters before it in again
		while ((from > 0) && !isWider(glyphLayout, font, full, from - 1, full.length(), width)) {
			from--;
		}
		int to = cursor;
		while ((to < full.length()) && !isWider(glyphLayout, font, full, from, to + 1, width)) {
			to++;
		}
		this.shownFrom = from;
		this.fittedPart = full.substring(from, to);
		shown.setDisplayText(this.fittedPart);
		shown.positionBounds(this.gameUI, this.viewport);
	}

	private static boolean isWider(final GlyphLayout glyphLayout, final BitmapFont font, final String text,
			final int from, final int to, final float width) {
		if (from >= to) {
			return false;
		}
		glyphLayout.setText(font, text.substring(from, to));
		return glyphLayout.width > width;
	}

	/** While the box is shown at another place of the screen than its own, which stays empty. */
	public void setDrawnElsewhere(final boolean drawnElsewhere) {
		this.drawnElsewhere = drawnElsewhere;
	}

	public boolean hasControlBackdrop() {
		return this.controlBackdrop != null;
	}

	public boolean hasEditTextFrame() {
		return this.editTextFrame != null;
	}

	public void setEditTextFrame(final StringFrame editTextFrame) {
		scriptChild(this.editTextFrame, editTextFrame);
		this.editTextFrame = editTextFrame;
	}

	@Override
	public boolean isFocusable() {
		return this.enabled;
	}

	/** A disabled box takes no focus, so nothing is typed into it. */
	public void setEnabled(final boolean enabled) {
		this.enabled = enabled;
		notifyValues();
	}

	public boolean isEnabled() {
		return this.enabled;
	}

	@Override
	public void onFocusGained() {
		this.focused = true;
		OnscreenKeyboard.setTextFieldFocused(true);
		// A touch device has no keyboard of its own; its on-screen one types into the box like keys would.
		if (TouchInputRouter.isActive() && !OnscreenKeyboard.isPhysicalKeyboard()) {
			Gdx.input.setOnscreenKeyboardVisible(true);
		}
	}

	@Override
	public void onFocusLost() {
		this.focused = false;
		this.heldKey = 0;
		OnscreenKeyboard.setTextFieldFocused(false);
		// Also with a mouse scheme on a touch device: a keyboard the system opened for the box closes with it.
		Gdx.input.setOnscreenKeyboardVisible(false);
	}

	@Override
	public boolean keyDown(final int keycode) {
		if (this.editTextFrame == null) {
			return false;
		}
		final boolean repeats = (keycode == Input.Keys.LEFT) || (keycode == Input.Keys.RIGHT)
				|| (keycode == Input.Keys.BACKSPACE) || (keycode == Input.Keys.FORWARD_DEL);
		this.heldKey = repeats ? keycode : 0;
		this.enterTold = keycode == Input.Keys.ENTER;
		this.repeatIn = REPEAT_DELAY;
		switch (keycode) {
		case Input.Keys.LEFT: {
			this.cursorIndex = Math.max(0, this.cursorIndex - 1);
			break;
		}
		case Input.Keys.RIGHT: {
			final String text = this.editTextFrame.getText();
			this.cursorIndex = Math.min(text.length(), this.cursorIndex + 1);
			break;
		}
		case Input.Keys.BACKSPACE: {
			final String prevText = this.editTextFrame.getText();
			final int prevTextLength = prevText.length();
			final int cursorIndex = Math.min(this.cursorIndex, prevTextLength);
			if (cursorIndex >= 1) {
				this.cursorIndex = cursorIndex - 1;
				changeText(prevText.substring(0, cursorIndex - 1) + prevText.substring(cursorIndex, prevTextLength));
			}
			break;
		}
		case Input.Keys.FORWARD_DEL: {
			final String prevText = this.editTextFrame.getText();
			if (this.cursorIndex < prevText.length()) {
				changeText(prevText.substring(0, this.cursorIndex) + prevText.substring(this.cursorIndex + 1));
			}
			break;
		}
		case Input.Keys.HOME: {
			this.cursorIndex = 0;
			break;
		}
		case Input.Keys.END: {
			this.cursorIndex = this.editTextFrame.getText().length();
			break;
		}
		case Input.Keys.ENTER: {
			if (TouchInputRouter.isActive()) {
				Gdx.input.setOnscreenKeyboardVisible(false);
			}
			if (this.onEnter != null) {
				this.onEnter.run();
			}
			if (this.scriptOnEnter != null) {
				this.scriptOnEnter.run();
			}
			break;
		}
		case Input.Keys.V: {
			if (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT)) {
				final String contents = Gdx.app.getClipboard().getContents();
				if (contents != null) {
					paste(contents);
				}
			}
			break;
		}
		}
		return false;
	}

	/** At once: a long text would be broken into lines, drawn and told to the script again for each of its letters. */
	private void paste(final String contents) {
		final String prevText = this.editTextFrame.getText();
		final int room = (this.maxLength > 0 ? this.maxLength : Integer.MAX_VALUE) - prevText.length();
		final StringBuilder allowed = new StringBuilder();
		for (int i = 0; (i < Math.min(contents.length(), PASTED_MOST)) && (allowed.length() < room); i++) {
			final char character = contents.charAt(i);
			if (this.filter.allow(character)) {
				allowed.append(character);
			}
		}
		if (allowed.length() > 0) {
			final int cursorIndex = Math.min(this.cursorIndex, prevText.length());
			this.cursorIndex = cursorIndex + allowed.length();
			changeText(prevText.substring(0, cursorIndex) + allowed + prevText.substring(cursorIndex));
		}
	}

	private void changeText(final String newText) {
		this.editTextFrame.setText(newText, this.gameUI, this.viewport);
		if (this.onChange != null) {
			this.onChange.run();
		}
		if (this.scriptOnChange != null) {
			this.scriptOnChange.run();
		}
	}

	/** libGDX tells of no repeated press: a desktop only types the letter again, and Android nothing at all. */
	@Override
	public boolean isKeyRepeating(final float deltaTime) {
		if (this.heldKey == 0) {
			return false;
		}
		if (!Gdx.input.isKeyPressed(this.heldKey)) {
			this.heldKey = 0;
			return false;
		}
		this.repeatIn -= deltaTime;
		return this.repeatIn <= 0;
	}

	@Override
	public void repeatKey() {
		final float next = Math.max(0, this.repeatIn + REPEAT_PERIOD);
		keyDown(this.heldKey);
		this.repeatIn = next;
	}

	@Override
	public boolean keyUp(final int keycode) {
		return false;
	}

	@Override
	public boolean keyTyped(final char character) {
		if (this.editTextFrame == null) {
			return false;
		}
		// The on-screen keyboard's Enter arrives as a typed line break rather than as the Enter key.
		if (TouchInputRouter.isActive() && ((character == '\n') || (character == '\r'))) {
			Gdx.input.setOnscreenKeyboardVisible(false);
			if (!this.enterTold && (this.scriptOnEnter != null)) {
				this.scriptOnEnter.run();
			}
			this.enterTold = false;
			return false;
		}
		if (this.filter.allow(character) && !isFull()) {
			final String prevText = this.editTextFrame.getText();
			final int prevTextLength = prevText.length();
			final int cursorIndex = Math.min(this.cursorIndex, prevTextLength);
			final String newText = prevText.substring(0, cursorIndex) + character
					+ prevText.substring(cursorIndex, prevTextLength);
			this.cursorIndex = cursorIndex + 1;
			changeText(newText);
		}
		return false;
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if ((this.editTextFrame == null) || (this.glyphLayout == null)) {
				return this;
			}
			final String text = this.fittedPart != null ? this.fittedPart : this.editTextFrame.getText();
			int indexFound = -1;
			final float fpXOfEditText = this.editTextFrame.getFramePointX(FramePoint.LEFT);
			float lastX = 0;
			for (int i = 0; i < text.length(); i++) {
				final BitmapFont frameFont = this.editTextFrame.getFrameFont();
				this.glyphLayout.setText(frameFont, text.substring(0, i));
				final float x = fpXOfEditText + this.glyphLayout.width;
				if (((x + lastX) / 2) > screenX) {
					indexFound = i - 1;
					break;
				}
				lastX = x;
			}
			if (indexFound == -1) {
				indexFound = text.length();
			}
			this.cursorIndex = this.shownFrom + indexFound;

			return this;
		}
		return super.touchDown(screenX, screenY, button);
	}

	private boolean isFull() {
		return (this.maxLength > 0) && (this.editTextFrame.getText().length() >= this.maxLength);
	}

	public void setMaxLength(final int maxLength) {
		this.maxLength = maxLength;
	}

	/** The frame that holds the text, null while the box has none. */
	public StringFrame getEditTextFrame() {
		return this.editTextFrame;
	}

	public String getText() {
		if (this.editTextFrame == null) {
			return "";
		}
		return this.editTextFrame.getText();
	}

	public void setText(final String text, final GameUI gameUI, final Viewport uiViewport) {
		if (this.editTextFrame != null) {
			this.editTextFrame.setText(text, gameUI, uiViewport);
		}
		this.cursorIndex = text == null ? 0 : text.length();
	}

	public void setOnChange(final Runnable onChange) {
		this.onChange = onChange;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptOnChange(final Runnable scriptOnChange) {
		this.scriptOnChange = scriptOnChange;
	}

	public void setOnEnter(final Runnable onEnter) {
		this.onEnter = onEnter;
	}

	/** What a trigger of a map script hears, after the frame's own listener, which it does not replace. */
	public void setScriptOnEnter(final Runnable scriptOnEnter) {
		this.scriptOnEnter = scriptOnEnter;
	}

	public void setFilter(final CharacterFilter filter) {
		this.filter = filter;
	}

	public void setFilterAllowAny() {
		this.filter = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return (EditBoxFrame.this.editTextFrame != null) && EditBoxFrame.this.editTextFrame.getFrameFont().getData().hasGlyph(character)
						&& (character >= 32);
			}
		};
	}

	public static interface CharacterFilter {
		boolean allow(char character);

		CharacterFilter DEFAULT = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return Character.isAlphabetic(character) || Character.isDigit(character) || (character == ' ');
			}
		};

		CharacterFilter ACCOUNT = new CharacterFilter() {
			@Override
			public boolean allow(final char character) {
				return Character.isAlphabetic(character) || Character.isDigit(character);
			}
		};
	}
}
