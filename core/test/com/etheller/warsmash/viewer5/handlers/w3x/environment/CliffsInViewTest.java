package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.MarkView;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;

/** Of the cliffs of a large map only those about the picture are drawn, and every one in it is. */
class CliffsInViewTest {
	private static final int SIZE = 256;
	private static final int MESHES = 40;
	private static final int TRIANGLES = 150;

	private static final class NoProgram extends ShaderProgram {
		private NoProgram() {
			super("", "");
		}

		@Override
		public int getAttributeLocation(final String name) {
			return 0;
		}
	}

	private GL30 before;
	private int buffer;
	private final Map<Integer, float[]> sent = new HashMap<>();
	private int first;
	private final Set<Integer> drawn = new HashSet<>();
	private int triangles;

	@BeforeEach
	void countTheTriangles() {
		this.before = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "glBindBuffer":
						this.buffer = (Integer) args[1];
						break;
					case "glBufferData":
						final FloatBuffer cliffs = (FloatBuffer) args[2];
						final float[] places = new float[cliffs.remaining()];
						cliffs.duplicate().get(places);
						this.sent.put(this.buffer, places);
						break;
					case "glVertexAttribPointer":
						if ((Integer) args[1] == 4) {
							this.first = (Integer) args[5] / 16;
						}
						break;
					case "glDrawElementsInstanced":
						final int count = (Integer) args[4];
						this.triangles += ((Integer) args[1] / 3) * count;
						for (int i = this.first; i < (this.first + count); i++) {
							final float[] cliff = this.sent.get(this.buffer);
							this.drawn.add(((int) cliff[(i * 4) + 1] * SIZE) + (int) cliff[i * 4]);
						}
						break;
					default:
						break;
					}
					return method.getReturnType() == int.class ? (Object) 0 : null;
				});
	}

	@AfterEach
	void restore() {
		Gdx.gl30 = this.before;
	}

	private static List<CliffMesh> meshes() {
		final List<CliffMesh> meshes = new ArrayList<>();
		for (int i = 0; i < MESHES; i++) {
			final CliffMesh mesh = new CliffMesh("", null, Gdx.gl30);
			mesh.instanceBuffer = i + 1;
			mesh.indices = TRIANGLES * 3;
			meshes.add(mesh);
		}
		return meshes;
	}

	@Test
	void onlyTheCliffsAboutThePictureAreDrawn() throws Exception {
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		final Corner[][] corners = new Corner[SIZE + 1][SIZE + 1];
		for (final Corner[] column : corners) {
			java.util.Arrays.setAll(column, i -> new Corner());
		}
		terrain.corners = new RenderCorners(corners);
		// a plateau on every sixteenth tile: its edge is a cliff
		final List<IVec3> cliffs = new ArrayList<>();
		for (int x = 0; x < SIZE; x++) {
			for (int y = 0; y < SIZE; y++) {
				if (((x % 16) == 0) || ((y % 16) == 0)) {
					cliffs.add(new IVec3(x, y, ((x * 7) + (y * 3)) % MESHES));
				}
			}
		}
		TestObjects.set(terrain, "cliffs", cliffs);
		final List<CliffMesh> meshes = meshes();
		TestObjects.set(terrain, "cliffMeshes", meshes);
		final java.lang.reflect.Method queue = Terrain.class.getDeclaredMethod("queueCliffs");
		queue.setAccessible(true);
		queue.invoke(terrain);

		final float origin = -SIZE * 64;
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		final ShaderProgram shader = TestObjects.allocate(NoProgram.class);
		final int all = cliffs.size() * TRIANGLES;
		for (final float[] middle : new float[][] { { 0, 0 }, { -9000, 7000 }, { origin, origin }, { 15000, -3000 } }) {
			camera.ortho(middle[0] - 1400, middle[0] + 1400, middle[1] - 1000, middle[1] + 1000, -5000, 5000);
			camera.update();
			final MarkView view = new MarkView().set(camera.planes, 0, 256);
			this.drawn.clear();
			this.triangles = 0;
			for (final CliffMesh mesh : meshes) {
				this.first = 0;
				this.buffer = mesh.instanceBuffer;
				TestObjects.set(mesh, "placed", null);
				mesh.renderInView(shader, view, origin, origin);
			}
			assertTrue(this.triangles < (all / 6), this.triangles + " of " + all);
			for (final IVec3 cliff : cliffs) {
				final float x = origin + (cliff.x * 128);
				final float y = origin + (cliff.y * 128);
				if (((x + 128) >= (middle[0] - 1400)) && (x <= (middle[0] + 1400)) && ((y + 128) >= (middle[1] - 1000))
						&& (y <= (middle[1] + 1000))) {
					assertTrue(this.drawn.contains((cliff.y * SIZE) + cliff.x));
				}
			}
		}
		// all of it in the picture: nothing is left out
		camera.ortho(-20000, 20000, -20000, 20000, -5000, 5000);
		camera.update();
		this.drawn.clear();
		for (final CliffMesh mesh : meshes) {
			this.buffer = mesh.instanceBuffer;
			mesh.renderInView(shader, new MarkView().set(camera.planes, 0, 256), origin, origin);
		}
		assertEquals(cliffs.size(), this.drawn.size());
	}
}
