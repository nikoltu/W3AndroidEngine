package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.WorldScene;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;

/** Plays the particle emitters and ribbons of a model file without drawing, and tells what would be drawn. */
public final class EffectPlayer {
	private static final float[] WHITE = { 1, 1, 1, 1 };
	/** Of a point in a band. */
	private static final int POINT_VALUES = 13;

	/** Of a drawn particle: the place, half the width, half the height, red, green, blue, alpha and the seconds it lived. */
	public static final int PLACE = 0;
	public static final int WIDTH = 3;
	public static final int HEIGHT = 6;
	public static final int COLOR = 9;
	public static final int ALPHA = 12;
	public static final int SECONDS = 13;
	/** Of a point of a ribbon only, in place of the half width; those of one band share the number. */
	public static final int TEXTURE = 6;
	public static final int BAND = 14;
	public static final int VALUES = 15;

	private final float[] extras = new float[SkeletalNode.EXTRA_STRIDE];
	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
	private final List<ParticleEmitter2> emitters = new ArrayList<>();
	private int frames;

	public EffectPlayer(final MdlxModel file) {
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "textures", new ArrayList<>(Arrays.asList(new Object[file.textures.size() + 1])));
		TestObjects.set(model, "pivotPoints", new ArrayList<>());
		TestObjects.set(model, "globalSequences", new ArrayList<>());
		TestObjects.set(model, "noVariants", new byte[0]);
		model.sequences = new ArrayList<>();
		file.sequences.forEach(sequence -> model.sequences.add(new Sequence(sequence)));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "emitterObjectUpdater", this.updater);
		TestObjects.set(this.instance, "model", model);
		this.instance.scene = scene;
		this.instance.sequence = 0;
		this.instance.allowParticleSpawn = true;
		final MdxNode node = new MdxNode(this.matrix, 0, this.extras, 0);
		node.pivot = new Vector3();
		this.instance.nodes = new MdxNode[] { node };
		for (final MdlxParticleEmitter2 emitter : file.particleEmitters2) {
			final ParticleEmitter2Object object = new ParticleEmitter2Object(model, emitter, 0);
			this.emitters.add(object.strands != null ? new RibbonStrandEmitter(this.instance, object)
					: new ParticleEmitter2(this.instance, object));
		}
	}

	/** Has the model be turned and be so many times its size. */
	public void turn(final Quaternion rotation, final float scale) {
		System.arraycopy(new Matrix4().set(new Vector3(), rotation, new Vector3(scale, scale, scale)).val, 0, this.matrix,
				0, 16);
		final float[] extra = { rotation.x, rotation.y, rotation.z, rotation.w, scale, scale, scale };
		System.arraycopy(extra, 0, this.extras, 0, extra.length);
	}

	/** Goes on by a frame, at the end of which the model is so far along the first axis. */
	public void frame(final float seconds, final float x) {
		this.instance.frame = Math.round(++this.frames * seconds * 1000);
		this.matrix[Matrix4.M03] = x;
		for (int i = 0; i < this.emitters.size(); i++) {
			this.emitters.get(i).update(seconds, true);
		}
		this.updater.update(seconds);
		for (int i = 0; i < this.emitters.size(); i++) {
			if (this.emitters.get(i) instanceof RibbonStrandEmitter) {
				((RibbonStrandEmitter) this.emitters.get(i)).fillBands();
			}
		}
	}

	/** The factors for the color of the particles of the first emitter, and for that behind them. */
	public int[] blend() {
		final ParticleEmitter2Object object = this.emitters.get(0).emitterObject;
		return new int[] { object.blendSrc, object.blendDst };
	}

	/** Has the sequence be over that shows the effect. */
	public void stop() {
		this.instance.allowParticleSpawn = false;
	}

	/** What is drawn now, {@link #VALUES} each, seen from the front with the screen along the first two axes. */
	public List<float[]> drawn() {
		final List<float[]> drawn = new ArrayList<>();
		for (final ParticleEmitter2 emitter : this.emitters) {
			if (!(emitter instanceof RibbonStrandEmitter)) {
				for (int i = 0; i < emitter.alive; i++) {
					drawn.add(emitter.emitterObject.look == null ? plain(emitter.emitterObject, emitter.objects.get(i))
							: oriented(emitter.emitterObject, emitter.objects.get(i)));
				}
			}
		}
		addBands(drawn);
		return drawn;
	}

	@SuppressWarnings("unchecked")
	private void addBands(final List<float[]> drawn) {
		final List<RibbonBand> bands = (List<RibbonBand>) TestObjects.get(this.instance, "bands");
		for (int i = 0; (bands != null) && (i < bands.size()); i++) {
			final float[] points = (float[]) TestObjects.get(bands.get(i), "points");
			for (int j = 0; j < bands.get(i).size(); j++) {
				final int from = j * POINT_VALUES;
				final float[] values = new float[VALUES];
				System.arraycopy(points, from, values, PLACE, 3);
				values[WIDTH] = points[from + 3] / 2;
				System.arraycopy(points, from + 4, values, COLOR, 4);
				values[TEXTURE] = points[from + 8];
				values[BAND] = i;
				drawn.add(values);
			}
		}
	}

	private static float[] start(final ParticleEmitter2Object object, final Particle2 particle) {
		final float[] values = new float[VALUES];
		final Vector3 place = new Vector3(particle.location);
		if (object.modelSpace != 0) {
			place.prj(particle.emitter.node.getWorldMatrix(new Matrix4()));
		}
		values[PLACE] = place.x;
		values[PLACE + 1] = place.y;
		values[PLACE + 2] = place.z;
		values[SECONDS] = object.standing ? particle.restedSeconds : object.lifeSpan - particle.health;
		return values;
	}

	/** As the shader of the particles does it. */
	private static float[] plain(final ParticleEmitter2Object object, final Particle2 particle) {
		final float[] values = start(object, particle);
		final float age = object.standing ? 0 : Math.min(values[SECONDS] / object.lifeSpan, 1);
		final int segment = age < object.timeMiddle ? 0 : 1;
		final float share = segment == 0 ? age / object.timeMiddle : (age - object.timeMiddle) / (1 - object.timeMiddle);
		final float size = object.scaling[segment] + ((object.scaling[segment + 1] - object.scaling[segment]) * share);
		values[WIDTH] = size;
		values[HEIGHT + 1] = size;
		for (int i = 0; i < 4; i++) {
			values[COLOR + i] = object.colors[segment][i]
					+ ((object.colors[segment + 1][i] - object.colors[segment][i]) * share);
		}
		return values;
	}

	private static float[] oriented(final ParticleEmitter2Object object, final Particle2 particle) {
		final float[] values = start(object, particle);
		final ParticleLook look = object.look;
		final float seconds = object.standing ? 0 : values[SECONDS];
		final float age = object.standing && look.isOfEffect() ? look.ageOfEffect(values[SECONDS],
				particle.leaving ? look.getStopSeconds() - particle.health : -1)
				: object.standing ? 0 : Math.min(values[SECONDS] / object.lifeSpan, 1);
		final HeadShape.Pose pose = pose();
		particle.emitter.node.getWorldRotation(pose.spaceRotation);
		pose.velocityInSpace = object.modelSpace != 0;
		pose.velocity.set(particle.velocity);
		pose.chance = particle.chance;
		pose.otherChance = particle.otherChance;
		pose.axisChance = particle.axisChance;
		pose.axisTurnChance = particle.axisTurnChance;
		pose.axisLengthChance = particle.axisLengthChance;
		final float factor = look.sizeFactor(particle.chance, seconds);
		object.headShape.write(pose, age, look.getSize().at(age, 0) * factor, look.getSize().at(age, 1) * factor, values,
				WIDTH);
		values[ALPHA] = look.writeColor(age, seconds, particle.otherChance, WHITE, values, COLOR);
		return values;
	}

	private static HeadShape.Pose pose() {
		final HeadShape.Pose pose = new HeadShape.Pose();
		pose.right.set(1, 0, 0);
		pose.up.set(0, 1, 0);
		pose.view.set(0, 0, -1);
		return pose;
	}

	/** Writes the half width and height of a head that has these axes and this angle at the moment. */
	public static void writeHead(final HeadShape.Kind kind, final float[] axis0, final float[] axis1, final float angle,
			final float size, final float sizeUp, final float[] out) {
		HeadShape.of(kind, new float[][] { axis0 }, new float[][] { axis1 }, new HeadTurn(angle, angle, 0, 0, 0))
				.write(pose(), 0, size, sizeUp, out, WIDTH);
	}

	/** Red, green, blue and alpha at an age of particles whose chances lie evenly apart. */
	public static float[][] colors(final ParticleLook look, final float age, final int count) {
		final float[][] colors = new float[count][4];
		for (int i = 0; i < count; i++) {
			colors[i][3] = look.writeColor(age, 0, (i + 0.5f) / count, WHITE, colors[i], 0);
		}
		return colors;
	}
}
