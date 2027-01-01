package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;

class SplatShownAgainTest {
	private static final float ABOVE_GROUND = 5;

	private GL30 before;

	@BeforeEach
	public void noDrawing() {
		this.before = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? (Object) 1 : null);
	}

	@AfterEach
	public void restore() {
		Gdx.gl30 = this.before;
	}

	@Test
	public void aSplatHiddenAndShownKeepsItsHeightAboveTheGround() throws Exception {
		final float[] centerOffset = { 0, 0 };
		final SplatModel.SplatMover[] made = new SplatModel.SplatMover[1];
		final List<float[]> places = new ArrayList<>();
		places.add(new float[] { 100, 100, 172, 172, ABOVE_GROUND });
		final List<Consumer<SplatModel.SplatMover>> users = new ArrayList<>();
		users.add(mover -> made[0] = mover);
		new SplatModel(Gdx.gl30, null, places, centerOffset, users, true, false, true, false);
		made[0].hide();
		made[0].show(centerOffset);
		final Field batch = SplatModel.SplatMover.class.getDeclaredField("batch");
		batch.setAccessible(true);
		final Field corners = batch.getType().getDeclaredField("corners");
		corners.setAccessible(true);
		// the places of the only mark, before the texture coordinates and heights
		final float[] numbers = (float[]) corners.get(batch.get(made[0]));
		assertEquals(6 * 9, numbers.length);
		final float[] positions = Arrays.copyOf(numbers, 3 * 9);
		assertEquals(3 * 9, positions.length);
		for (int i = 2; i < positions.length; i += 3) {
			assertEquals(ABOVE_GROUND, positions[i]);
		}
	}
}
