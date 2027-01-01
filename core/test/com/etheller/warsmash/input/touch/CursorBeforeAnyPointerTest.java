package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/** A tablet set to mouse and keyboard draws no cursor in the corner of its screen before a mouse has moved. */
class CursorBeforeAnyPointerTest {
	private Application app;
	private Input input;
	private Application.ApplicationType type = Application.ApplicationType.Android;
	private int mouseX;

	@BeforeEach
	void setUp() {
		this.app = Gdx.app;
		this.input = Gdx.input;
		Gdx.app = stub(Application.class, "getType", () -> this.type);
		Gdx.input = stub(Input.class, "getX", () -> this.mouseX);
		TouchInputRouter.install(null);
		VirtualCursor.setFingerInput(false);
		VirtualCursor.setTouchDevice(false);
		VirtualCursor.useSystemCursor();
		VirtualCursor.mouseGone();
	}

	@AfterEach
	void tearDown() {
		VirtualCursor.useSystemCursor();
		VirtualCursor.mouseGone();
		Gdx.app = this.app;
		Gdx.input = this.input;
	}

	@Test
	void hiddenUntilAPointerIsSeen() {
		assertTrue(VirtualCursor.isCursorHidden());
		this.mouseX = 40;
		assertFalse(VirtualCursor.isCursorHidden());
	}

	@Test
	void aMouseInTheVeryCornerIsDrawn() {
		VirtualCursor.mouseAt(0, 0);
		assertFalse(VirtualCursor.isCursorHidden());
	}

	@Test
	void theDesktopAlwaysHasItsMouse() {
		this.type = Application.ApplicationType.Desktop;
		assertFalse(VirtualCursor.isCursorHidden());
	}

	private interface Answer {
		Object get();
	}

	private static <T> T stub(final Class<T> type, final String name, final Answer answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> method.getName().equals(name) ? answer.get()
						: method.getReturnType() == int.class ? (Object) 0
								: method.getReturnType() == boolean.class ? (Object) false : null));
	}
}