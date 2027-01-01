package com.etheller.warsmash.desktop;

import com.badlogic.gdx.InputProcessor;

/**
 * Tells how far the wheel was turned. libGDX gives a whole step for each message of the mouse, though a fine wheel or a
 * touchpad sends many small parts of one, and one message can stand for several steps.
 */
public final class WheelSteps implements InputProcessor {
	/** What Windows counts for one notch, and LWJGL on every system. */
	private static final float NOTCH = 120;

	private InputProcessor target;
	private Runnable onFirst;
	private int turned;

	/**
	 * @param turned  what the wheel was turned by since the last time, in LWJGL's units: positive is away from the hand
	 * @param onFirst runs before the first event is passed on
	 */
	public void begin(final InputProcessor target, final int turned, final Runnable onFirst) {
		this.target = target;
		this.turned = turned;
		this.onFirst = onFirst;
	}

	private InputProcessor target() {
		final Runnable first = this.onFirst;
		if (first != null) {
			this.onFirst = null;
			first.run();
		}
		return this.target;
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		// the first message of the wheel stands for all of them
		final int all = this.turned;
		this.turned = 0;
		return (all != 0) && target().scrolled(amountX, -all / NOTCH);
	}

	@Override
	public boolean keyDown(final int keycode) {
		return target().keyDown(keycode);
	}

	@Override
	public boolean keyUp(final int keycode) {
		return target().keyUp(keycode);
	}

	@Override
	public boolean keyTyped(final char character) {
		return target().keyTyped(character);
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		return target().touchDown(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		return target().touchUp(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		return target().touchCancelled(screenX, screenY, pointer, button);
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		return target().touchDragged(screenX, screenY, pointer);
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		return target().mouseMoved(screenX, screenY);
	}
}
