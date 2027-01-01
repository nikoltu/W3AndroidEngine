package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

class GlueBackdropDataGoneTest {
	private final Graphics graphicsBefore = Gdx.graphics;
	private final GL20 glBefore = Gdx.gl;
	private final GL20 gl20Before = Gdx.gl20;
	private final GL30 gl30Before = Gdx.gl30;

	@AfterEach
	void putBack() {
		Gdx.graphics = this.graphicsBefore;
		Gdx.gl = this.glBefore;
		Gdx.gl20 = this.gl20Before;
		Gdx.gl30 = this.gl30Before;
	}

	private static <T> T nothing(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> method.getReturnType() == int.class ? (Object) 0
						: method.getReturnType() == boolean.class ? (Object) false : null));
	}

	/** The files are known from before, and the drive they are on is pulled out when the scene is first drawn. */
	@Test
	void aSceneWhoseDataIsGoneFailsAndLeavesTheLauncherRunning() {
		GdxNativesLoader.load();
		final GL30 gl = nothing(GL30.class);
		Gdx.graphics = nothing(Graphics.class);
		Gdx.gl = gl;
		Gdx.gl20 = gl;
		Gdx.gl30 = gl;
		final DataSource gone = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> method.getName().equals("has") ? (Object) true : null);
		final List<Long> failed = new ArrayList<>();
		final GlueBackdropRenderer renderer = new GlueBackdropRenderer(new DataTable(StringBundle.EMPTY),
				new GlueBackdropRenderer.Listener() {
					@Override
					public void shown(final int layer, final long request) {
					}

					@Override
					public void failed(final int layer, final long request) {
						failed.add(request);
					}
				}, gone);
		TestObjects.set(renderer, "dataRequested", true);
		TestObjects.set(renderer, "dataSource", gone);
		renderer.show(0, new GlueBackdropRenderer.Request(7, "GlueSpriteLayerBackground", null, null, 0, false,
				new Rectangle(0, 0, 10, 10), null));
		renderer.render();
		renderer.render();
		renderer.render();
		assertEquals(List.of(7L), failed);
	}
}
