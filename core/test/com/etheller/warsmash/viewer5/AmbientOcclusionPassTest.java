package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;

/** The math of the shaders of {@link AmbientOcclusionPass}, written out in Java with its constants. */
class AmbientOcclusionPassTest {
	private static final int WIDTH = 800;
	private static final int HEIGHT = 600;

	/** How much a sample so far from the place hides of it. */
	private static float contribution(final Vector3 normal, final Vector3 v) {
		final float far = Math.max(v.len(), 0.0001f);
		return Math.max(0f, (normal.dot(v) / far) - AmbientOcclusionPass.BIAS)
				* Math.max(0f, Math.min(1f, 1f - (far / AmbientOcclusionPass.RADIUS)));
	}

	private static float light(final float sum) {
		return Math.max(0f, Math.min(1f, 1f - ((AmbientOcclusionPass.STRENGTH * sum) / AmbientOcclusionPass.SAMPLES)));
	}

	private static Camera camera(final float below) {
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, WIDTH, HEIGHT), below);
		camera.perspective(0.9f, camera.getAspect(), 16f, 5000f);
		camera.update();
		return camera;
	}

	/** The place a pixel with this depth shows, in camera space. */
	private static Vector3 positionAt(final Camera camera, final float x, final float y, final float depth) {
		final float[] projection = camera.projection().val;
		final float linear = (1f + projection[Matrix4.M22]) / projection[Matrix4.M23];
		final float away = 1f / (linear + ((2f / projection[Matrix4.M23]) * (depth - 1f)));
		final float seenX = ((x / WIDTH) * 2f) - 1f;
		final float seenY = ((y / HEIGHT) * 2f) - 1f;
		return new Vector3((seenX + projection[Matrix4.M02]) * (1f / projection[Matrix4.M00]) * away,
				(seenY + projection[Matrix4.M12]) * (1f / projection[Matrix4.M11]) * away, -away);
	}

	/** A plane of the camera space: normal.p = offset; the depth the pixel's ray meets it at, through the projection. */
	private static Vector3 seenOnPlane(final Camera camera, final Vector3 normal, final float offset, final float x,
			final float y) {
		final Vector3 ray = positionAt(camera, x, y, 1f);
		final Vector3 hit = ray.scl(offset / normal.dot(ray));
		final Vector3 seen = hit.cpy().prj(camera.projection());
		return positionAt(camera, x, y, (seen.z * 0.5f) + 0.5f);
	}

	@Test
	void aPlaceIsFoundAgainFromItsPixelAndDepth() {
		for (final float below : new float[] { 0f, 120f }) {
			final Camera camera = camera(below);
			final Vector3 place = new Vector3(210, -90, -1650);
			final Vector3 seen = place.cpy().prj(camera.projection());
			final Vector3 found = positionAt(camera, (seen.x + 1) * 0.5f * WIDTH, (seen.y + 1) * 0.5f * HEIGHT,
					(seen.z * 0.5f) + 0.5f);
			assertEquals(0f, place.dst(found), 0.5f);
		}
	}

	@Test
	void aFlatPlaneHidesNothing() {
		final Camera camera = camera(0);
		final Vector3 normal = new Vector3(0.1f, 0.8f, 0.55f).nor();
		final Vector3 centre = seenOnPlane(camera, normal, -1200f, 400.5f, 200.5f);
		final Vector3 right = seenOnPlane(camera, normal, -1200f, 401.5f, 200.5f).sub(centre);
		final Vector3 up = seenOnPlane(camera, normal, -1200f, 400.5f, 201.5f).sub(centre);
		final Vector3 found = right.crs(up).nor();
		assertTrue(found.dot(normal) > 0.999f, found.toString());
		float sum = 0;
		for (int i = 0; i < AmbientOcclusionPass.SAMPLES; i++) {
			final double angle = i * 2.39996;
			final float out = (30f * (i + 0.5f)) / AmbientOcclusionPass.SAMPLES;
			final Vector3 sample = seenOnPlane(camera, normal, -1200f, 400.5f + Math.round(out * Math.cos(angle)),
					200.5f + Math.round(out * Math.sin(angle)));
			sum += contribution(found, sample.sub(centre));
		}
		assertEquals(0f, sum);
		assertEquals(1f, light(sum));
	}

	@Test
	void whatStandsStraightAboveHidesTheMostTheNearerItIs() {
		assertEquals((1 - 0.05f) * 0.5f, contribution(new Vector3(0, 0, 1), new Vector3(0, 0, 48)), 1e-6f);
		assertEquals(0f, contribution(new Vector3(0, 0, 1), new Vector3(0, 0, 97)));
		assertEquals(0f, contribution(new Vector3(0, 0, 1), new Vector3(0, 0, -48)));
		assertEquals(0f, contribution(new Vector3(0, 0, 1), new Vector3()));
	}

	@Test
	void theLightNeverFallsBelowNothing() {
		assertEquals(1f - (1.2f * 0.5f), light(6f), 1e-6f);
		assertEquals(0f, light(12f));
	}
}
