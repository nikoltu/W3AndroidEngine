package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.SkeletalNode;

/** What latitude and gravity of an emitter mean for its particles: emitters made from effect files rest on it. */
class ParticleDirectionTest {
	private static final class PlainEmitter extends ParticleEmitter2 {
		PlainEmitter(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
			super(instance, emitterObject);
		}
	}

	private static Particle2 particle(final float latitude, final float gravity) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.sequence = -1;
		instance.nodes = new MdxNode[] { new MdxNode(new float[SkeletalNode.MATRIX_STRIDE], 0, new float[SkeletalNode.EXTRA_STRIDE], 0) };
		final ParticleEmitter2Object emitterObject = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(emitterObject, "modelSpace", 1);
		emitterObject.lifeSpan = 10;
		emitterObject.speed = 100;
		emitterObject.latitude = latitude;
		emitterObject.gravity = gravity;
		final Particle2 particle = new Particle2(new PlainEmitter(instance, emitterObject));
		particle.bind(0);
		return particle;
	}

	@Test
	void latitudeIsTheWidestAngleToTheUpAxisInDegrees() {
		final Vector3 up = particle(0, 0).velocity;
		assertEquals(100, up.z, 1e-3f);
		assertEquals(0, up.x, 1e-3f);
		assertEquals(0, up.y, 1e-3f);
		double widest = 0;
		for (int i = 0; i < 300; i++) {
			final Vector3 velocity = particle(30, 0).velocity;
			assertEquals(100, velocity.len(), 1e-2f);
			widest = Math.max(widest, Math.toDegrees(Math.acos(velocity.z / velocity.len())));
		}
		assertTrue((widest <= 30.01) && (widest > 25), "widest " + widest);
	}

	@Test
	void gravityPullsDown() {
		final Particle2 particle = particle(0, 50);
		particle.update(0.5f);
		assertEquals(75, particle.velocity.z, 1e-3f);
		particle.update(0.5f);
		assertEquals(50, particle.velocity.z, 1e-3f);
	}
}
