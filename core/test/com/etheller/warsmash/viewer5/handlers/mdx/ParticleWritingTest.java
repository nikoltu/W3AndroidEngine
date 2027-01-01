package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** The particles of an emitter that are written together are each as it would be by itself. */
class ParticleWritingTest {
	private static final int PARTICLES = 200;

	private final Random random = new Random(5);
	private final NoDrawing gl = new NoDrawing();
	private final Runnable restoreDriver = this.gl.install();
	private final ClientBuffer buffer = new ClientBuffer(this.gl);
	private final WorldScene scene = TestObjects.allocate(WorldScene.class);

	ParticleWritingTest() {
		final Camera camera = new Camera();
		camera.location.set(100, -1500, 1500);
		camera.billboardedVectors[4].set(0.8f, 0.6f, 0);
		camera.billboardedVectors[5].set(-0.36f, 0.48f, 0.8f);
		TestObjects.set(this.scene, "camera", camera);
	}

	@AfterEach
	void end() {
		this.restoreDriver.run();
	}

	private float[][] rows(final int count, final int lanes) {
		final float[][] rows = new float[count][lanes];
		for (final float[] row : rows) {
			for (int i = 0; i < lanes; i++) {
				row[i] = (this.random.nextFloat() * 2) - 0.5f;
			}
		}
		return rows;
	}

	private ParticleLook.Course course(final int count, final int lanes, final boolean keyed) {
		if (!keyed) {
			return new ParticleLook.Course(rows(count, lanes), 0.5f, 1.5f);
		}
		final float[] times = new float[count];
		for (int i = 0; i < count; i++) {
			final float even = i / (float) (count - 1);
			times[i] = even * even;
		}
		return new ParticleLook.Course(times, rows(count, lanes), 0.5f, 1.5f);
	}

	private List<HeadShape> shapes() {
		final List<HeadShape> shapes = new ArrayList<>();
		final HeadTurn resting = new HeadTurn(-3, 3, 0, 0, 0);
		final HeadTurn turning = new HeadTurn(-3, 3, -1, 2, 0, 0.5f, 0.3f);
		shapes.add(HeadShape.turned(null));
		shapes.add(HeadShape.turned(resting));
		shapes.add(HeadShape.turned(turning));
		for (final HeadShape.Kind kind : HeadShape.Kind.values()) {
			if (kind == HeadShape.Kind.SCREEN) {
				continue;
			}
			final boolean two = (kind == HeadShape.Kind.PLANE) || (kind == HeadShape.Kind.HALF_AXES);
			for (final int count : new int[] { 1, 8 }) {
				shapes.add(HeadShape.of(kind, rows(count, 3), two ? rows(count, 3) : null, two ? resting : null));
				if (two) {
					shapes.add(HeadShape.of(kind, rows(count, 3), rows(count, 3), turning));
					shapes.add(HeadShape.chosen(kind, new float[][][] { rows(count, 3), rows(count, 3) },
							new float[][][] { rows(count, 3), rows(count, 3) }, turning));
				}
			}
			if (!two) {
				shapes.add(HeadShape.alongWay(kind, new float[] { 20, 40, 10 }));
				shapes.add(HeadShape.scattered(kind, new AxisSpread(rows(20, 3), course(4, 1, false))));
			}
		}
		return shapes;
	}

	private List<ParticleLook> looks() {
		final List<ParticleLook> looks = new ArrayList<>();
		for (final boolean keyed : new boolean[] { false, true }) {
			for (final int count : new int[] { 2, 9 }) {
				looks.add(new ParticleLook(course(count, 2, keyed), course(count, 3, keyed), course(count, 1, keyed)));
			}
		}
		looks.add(new ParticleLook(course(1, 2, false), course(1, 3, false), course(5, 1, true), true, true));
		looks.add(new ParticleLook(course(6, 2, false), course(1, 3, false), course(5, 1, true), false, false, 0, 0,
				new ParticleLook.Course[] { course(3, 3, true), course(4, 3, false) },
				new ParticleLook.Course[] { course(3, 1, true), course(4, 1, false) }));
		return looks;
	}

	private ParticleEmitter2 emitter(final HeadShape shape, final ParticleLook look, final int modelSpace) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.scene = this.scene;
		final Quaternion turn = new Quaternion(this.random.nextFloat(), this.random.nextFloat(), this.random.nextFloat(),
				this.random.nextFloat()).nor();
		final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
		final float[] extra = new float[SkeletalNode.EXTRA_STRIDE];
		final MdxNode node = new MdxNode(matrix, 0, extra, 0);
		System.arraycopy(new Matrix4().set(new Vector3(30, 40, 50), turn, new Vector3(1.5f, 1.5f, 1.5f)).val, 0, matrix, 0,
				16);
		System.arraycopy(new float[] { turn.x, turn.y, turn.z, turn.w, 1.5f, 1.5f, 1.5f }, 0, extra, 0, 7);
		node.pivot = new Vector3();
		instance.nodes = new MdxNode[] { node };
		final ParticleEmitter2Object object = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(object, "modelSpace", modelSpace);
		object.lifeSpan = 2;
		object.headOrTail = HeadOrTail.HEAD;
		object.headShape = shape;
		object.look = look;
		object.tint = new float[] { 1, 0.9f, 0.8f, 0.7f };
		object.blendSrc = GL20.GL_SRC_ALPHA;
		final ParticleEmitter2 emitter = new ParticleEmitter2(instance, object);
		emitter.objects = new ArrayList<>();
		for (int i = 0; i < PARTICLES; i++) {
			final Particle2 particle = new Particle2(emitter);
			particle.health = object.lifeSpan * this.random.nextFloat();
			particle.restedSeconds = object.lifeSpan - particle.health;
			particle.chance = this.random.nextFloat();
			particle.otherChance = this.random.nextFloat();
			particle.axisChance = this.random.nextFloat();
			particle.axisTurnChance = this.random.nextFloat();
			particle.axisLengthChance = this.random.nextFloat();
			particle.location.set(this.random.nextFloat() * 500, this.random.nextFloat() * 500, this.random.nextFloat() * 90);
			particle.velocity.set(this.random.nextFloat() - 0.5f, this.random.nextFloat() - 0.5f, this.random.nextFloat());
			particle.tail = HeadOrTail.HEAD.ordinal();
			emitter.objects.add(particle);
		}
		emitter.alive = PARTICLES;
		return emitter;
	}

	private List<ParticleEmitter2> all() {
		final List<ParticleEmitter2> all = new ArrayList<>();
		final List<ParticleLook> looks = looks();
		for (final HeadShape shape : shapes()) {
			for (int modelSpace = 0; modelSpace < 2; modelSpace++) {
				all.add(emitter(shape, looks.get(all.size() % looks.size()), modelSpace));
			}
		}
		return all;
	}

	private void write(final ParticleEmitter2 emitter) {
		this.buffer.reserve(emitter.alive * 3 * GeometryEmitterFuncs.BYTES_PER_OBJECT);
		GeometryEmitterFuncs.bindParticleEmitter2Buffer(emitter, this.buffer, 0);
	}

	@Test
	void eachIsAsItWouldBeByItself() {
		int kind = 0;
		for (final ParticleEmitter2 emitter : all()) {
			write(emitter);
			final ParticleEmitter2Object object = emitter.emitterObject;
			final int pieces = GeometryEmitterFuncs.drawCount(emitter) / emitter.alive;
			final Camera camera = this.scene.camera;
			final float[] expected = new float[9];
			for (int i = 0; i < emitter.alive; i++) {
				final int at = i * pieces * GeometryEmitterFuncs.FLOATS_PER_OBJECT;
				final float[] staged = this.buffer.staging;
				final Particle2 particle = emitter.objects.get(i);
				final HeadShape.Pose pose = new HeadShape.Pose();
				emitter.node.getWorldRotation(pose.spaceRotation);
				pose.velocityInSpace = object.modelSpace != 0;
				pose.velocity.set(particle.velocity);
				pose.chance = particle.chance;
				pose.otherChance = particle.otherChance;
				pose.axisChance = particle.axisChance;
				pose.axisTurnChance = particle.axisTurnChance;
				pose.axisLengthChance = particle.axisLengthChance;
				pose.right.set(camera.billboardedVectors[4]);
				pose.up.set(camera.billboardedVectors[5]);
				final Vector3 place = new Vector3(particle.location);
				if (object.modelSpace != 0) {
					place.prj(emitter.node.getWorldMatrix(new Matrix4()));
				}
				pose.view.set(place).sub(camera.location);
				final float age = Math.min(Math.max(1 - (particle.health / object.lifeSpan), 0), 1);
				final float seconds = object.lifeSpan - particle.health;
				final float factor = object.look.sizeFactor(particle.chance, seconds);
				object.headShape.write(pose, age, object.look.getSize().at(age, 0) * factor,
						object.look.getSize().at(age, 1) * factor, expected, 0);
				final int alpha = Math.round(
						object.look.writeColor(age, seconds, particle.otherChance, object.tint, expected, 6) * 255);
				final String where = "emitter " + kind + " particle " + i;
				assertEquals(alpha, Float.floatToRawIntBits(staged[at + GeometryEmitterFuncs.FLOAT_OFFSET_COLOR]), where);
				for (int j = pieces > 1 ? 6 : 0; j < 9; j++) {
					final float value = (alpha == 0) && (j < 6) ? 0 : expected[j];
					assertEquals(value, staged[at + GeometryEmitterFuncs.FLOAT_OFFSET_P1 + j],
							1e-5f * Math.max(1, Math.abs(value)), where + " value " + j);
				}
				assertEquals(particle.health, staged[at + GeometryEmitterFuncs.FLOAT_OFFSET_HEALTH]);
				if (pieces == 1) {
					assertEquals(place.x, staged[at + GeometryEmitterFuncs.FLOAT_OFFSET_P0]);
					assertEquals(place.z, staged[at + GeometryEmitterFuncs.FLOAT_OFFSET_P0 + 2]);
				}
			}
			kind++;
		}
	}

	@Test
	void writingAllocatesNothing() {
		final List<ParticleEmitter2> all = all();
		final Runnable frame = () -> {
			for (int i = 0; i < all.size(); i++) {
				write(all.get(i));
			}
		};
		for (int i = 0; i < 100; i++) {
			frame.run();
		}
		assertEquals(0, AllocatedBytes.perRun(frame));
	}

	//BENCH
}
