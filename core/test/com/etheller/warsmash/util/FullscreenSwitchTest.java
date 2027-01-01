package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.etheller.warsmash.input.FullscreenSwitch;

/** Alt and Enter in a game and in its menus. */
class FullscreenSwitchTest {
	@Test
	void theProgramThatKeepsThePlaceOfItsWindowSwitchesItself() {
		final Application appBefore = Gdx.app;
		final Graphics graphicsBefore = Gdx.graphics;
		final StringBuilder asked = new StringBuilder();
		try {
			Gdx.app = (Application) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { Application.class, FullscreenSwitch.class }, (proxy, method, arguments) -> {
						asked.append(method.getName());
						return null;
					});
			Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { Graphics.class }, (proxy, method, arguments) -> {
						asked.append(method.getName());
						return method.getReturnType() == boolean.class ? false
								: method.getReturnType() == int.class ? (Object) 0 : null;
					});
			WarsmashUtils.toggleFullScreen();
			assertTrue(asked.toString().endsWith("toggleFullscreen"), asked.toString());
			assertFalse(asked.toString().contains("setFullscreenMode"), asked.toString());
		}
		finally {
			Gdx.app = appBefore;
			Gdx.graphics = graphicsBefore;
		}
	}
}
