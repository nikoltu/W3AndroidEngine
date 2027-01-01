package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;

/** The lists and long texts in the windows of a game, moved by a finger that drags them and by the keys. */
final class WindowLists {
	private final MeleeUI ui;
	private final MeleeUIInput input;
	/** The list found last: how many of its rows are shown, and how high one is. */
	private int shown;
	private float rowHeight;
	private boolean held;
	private boolean dragged;
	private float heldX;
	private float heldY;
	private int movedRows;

	WindowLists(final MeleeUI ui, final MeleeUIInput input) {
		this.ui = ui;
		this.input = input;
	}

	/** Whether the list of this window is the one under the point, not one of a window that covers it. */
	boolean isInFront(final UIFrame window, final float uiX, final float uiY) {
		return window.isVisible() && !this.ui.isUnderWindow(window, this.ui.windowAt(uiX, uiY));
	}

	private boolean find(final float uiX, final float uiY) {
		if (this.ui.scoreScreen.isVisible()) {
			return found(this.ui.scoreScreen.getScrolledRows(), this.ui.scoreScreen.getRowsHeight());
		}
		final MeleeAllianceDialog allies = this.ui.allianceDialog;
		if (isInFront(allies.getFrame(), uiX, uiY) && allies.contains(uiX, uiY)) {
			return found(allies.getScrolledRows(), allies.getRowsHeight());
		}
		final MeleeQuestDialog quests = this.ui.questDialog;
		if (isInFront(quests.getFrame(), uiX, uiY)) {
			final int rows = quests.scrolledRowsAt(uiX, uiY);
			if (rows > 0) {
				return found(rows, quests.rowsHeightAt(uiX, uiY));
			}
		}
		final UIFrame frame = this.input.scrolledFrameAt(uiX, uiY);
		if (frame instanceof TextAreaFrame) {
			final TextAreaFrame area = (TextAreaFrame) frame;
			return found(area.getScrolledLines(), area.getRenderBounds().height);
		}
		if (frame instanceof ListBoxFrame) {
			final ListBoxFrame list = (ListBoxFrame) frame;
			return found(list.getScrolledItems(), list.getRenderBounds().height);
		}
		return false;
	}

	private boolean found(final int rows, final float height) {
		this.shown = rows;
		this.rowHeight = rows == 0 ? 0 : height / rows;
		return this.rowHeight > 0;
	}

	/** A finger was put there. A list box follows the finger itself, and so does the slider of a bar. */
	void press(final float uiX, final float uiY) {
		this.dragged = false;
		this.held = TouchInputRouter.isActive()
				&& !ScrollBarFrame.isSliderPart(this.ui.rootFrame.getFrameChildUnderMouse(uiX, uiY))
				&& !(this.input.scrolledFrameAt(uiX, uiY) instanceof ListBoxFrame) && find(uiX, uiY);
		this.heldX = uiX;
		this.heldY = uiY;
		this.movedRows = 0;
	}

	/** @return whether the finger moves a list, and so nothing else */
	boolean drag(final float uiY) {
		if (!this.held) {
			return false;
		}
		final int rows = Math.round((uiY - this.heldY) / this.rowHeight);
		if (!this.dragged && (rows != 0)) {
			this.dragged = true;
			// what the finger was put on is not meant
			this.input.letGo();
		}
		if (rows != this.movedRows) {
			this.input.scrollRows(this.heldX, this.heldY, rows - this.movedRows);
			this.movedRows = rows;
		}
		return this.dragged;
	}

	/** @return whether the finger moved a list */
	boolean release() {
		final boolean moved = this.dragged;
		this.held = false;
		this.dragged = false;
		return moved;
	}

	static boolean isScrollKey(final int keycode) {
		return (keycode == Input.Keys.PAGE_UP) || (keycode == Input.Keys.PAGE_DOWN) || (keycode == Input.Keys.HOME)
				|| (keycode == Input.Keys.END);
	}

	/** Page Up, Page Down, Home and End move the list under the pointer, else the first one of the uppermost window. */
	boolean keyDown(final int keycode, final float uiX, final float uiY) {
		if (!isScrollKey(keycode)) {
			return false;
		}
		if (this.ui.scoreScreen.isVisible()) {
			return find(uiX, uiY) && move(keycode, uiX, uiY);
		}
		if ((this.ui.windowAt(uiX, uiY) >= 0) && find(uiX, uiY)) {
			return move(keycode, uiX, uiY);
		}
		final UIFrame[] windows = this.ui.modalFrames;
		for (int i = windows.length - 1; i >= 0; i--) {
			if (windows[i].isVisible()) {
				return moveFirst(windows[i], keycode);
			}
		}
		return false;
	}

	private boolean move(final int keycode, final float uiX, final float uiY) {
		final int rows = (keycode == Input.Keys.HOME) || (keycode == Input.Keys.END) ? Short.MAX_VALUE
				: Math.max(1, this.shown - 1);
		return this.input.scrollRows(uiX, uiY,
				(keycode == Input.Keys.HOME) || (keycode == Input.Keys.PAGE_UP) ? -rows : rows);
	}

	/** The first list of the frame that has more than it shows, found by the middle of what is in the frame. */
	private boolean moveFirst(final UIFrame frame, final int keycode) {
		if (!frame.isVisible()) {
			return false;
		}
		final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
		final float x = at.x + (at.width / 2);
		final float y = at.y + (at.height / 2);
		if (find(x, y)) {
			return move(keycode, x, y);
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				if (moveFirst(child, keycode)) {
					return true;
				}
			}
		}
		return false;
	}
}
