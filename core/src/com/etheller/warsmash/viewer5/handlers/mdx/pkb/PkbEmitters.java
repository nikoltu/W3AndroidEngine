package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.OrientedParticleEmitter;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

/** Shows an analysed effect with the engine's own billboard particles. */
public final class PkbEmitters {
	/** Sorted by depth, unshaded and unfogged, which a popcorn emitter and a particle emitter have in common. */
	private static final int KEPT_FLAGS = 0x10000 | 0x8000 | 0x40000;
	/** The particles stay with the model as it moves. */
	private static final int MODEL_SPACE = 0x80000;
	private static final String PACKAGE_END = ".w3mod/";
	/** Bursts nearer to each other than so many milliseconds are one. */
	private static final long LEAST_BURST_GAP = 200;
	/** Milliseconds a burst among streams takes; more than a frame. */
	private static final long BURST_LENGTH = 100;
	private static final float LEAST_RATE = 1e-3f;

	private PkbEmitters() {
	}

	/**
	 * Adds an emitter to the model for each of the renderers, in the order in which they are drawn.
	 *
	 * @param popcorn the node of the model that plays the effect
	 * @return how many were added; a renderer is left out when its texture is missing
	 */
	public static int add(final MdlxModel model, final MdlxParticleEmitterPopcorn popcorn, final List<PkbDrawn> renderers,
			final DataSource dataSource) {
		final List<PkbDrawn> all = new ArrayList<>(renderers);
		all.sort(Comparator.comparingInt(drawn -> drawn.drawOrder));
		int count = 0;
		for (final PkbDrawn drawn : all) {
			// the times of bursts are told as keys of the sequences
			final boolean bursts = isBurst(drawn) && (drawn.afterStop || !(model.sequences.isEmpty() && (drawn.rate > 0)));
			final Predicate<MdlxSequence> shown = drawn.afterStop ? sequence -> isStopOf(popcorn, model, sequence)
					: sequence -> isShownIn(popcorn, sequence);
			final MdlxParticleEmitter2 emitter = bursts && (drawn.afterStop ? model.sequences.stream().noneMatch(shown)
					: model.sequences.isEmpty()) ? null : emitter(drawn, popcorn);
			final String texture = emitter == null ? null : findTexture(drawn.texture, dataSource);
			if (texture == null) {
				continue;
			}
			emitter.name = popcorn.name + " (effect " + count + ")";
			emitter.textureId = textureId(model, texture);
			place(model, popcorn, emitter);
			hide(model, shown, emitter);
			if (bursts) {
				burst(model, popcorn, shown, drawn.bursts, emitter);
			}
			else if (drawn.endlessDelay > 0) {
				delay(model, shown, drawn.endlessDelay, emitter);
			}
			model.particleEmitters2.add(emitter);
			count++;
		}
		return count;
	}

	private static MdlxParticleEmitter2.FilterMode filterMode(final int blend) {
		switch (blend) {
		case PkbRenderer.BLEND_ADD:
		case PkbRenderer.BLEND_NO_ALPHA_ADD:
		case PkbRenderer.BLEND_BLEND_ADD:
			return MdlxParticleEmitter2.FilterMode.ADDITIVE;
		case PkbRenderer.BLEND_BLEND:
			return MdlxParticleEmitter2.FilterMode.BLEND;
		case PkbRenderer.BLEND_ALPHA_KEY:
			return MdlxParticleEmitter2.FilterMode.ALPHAKEY;
		default:
			throw new IllegalArgumentException("Blend " + blend);
		}
	}

	private static MdlxParticleEmitter2 emitter(final PkbDrawn drawn, final MdlxParticleEmitterPopcorn popcorn) {
		final boolean addsAndCovers = drawn.blend == PkbRenderer.BLEND_BLEND_ADD;
		final boolean plain = (drawn.shape == null) && drawn.plain && (drawn.strands == null) && !addsAndCovers;
		// the alpha of the node does not dim such a color by itself
		final float shown = addsAndCovers ? popcorn.alpha : 1;
		final MdlxParticleEmitter2 emitter = plain && (drawn.ways == null) ? new MdlxParticleEmitter2()
				: new OrientedParticleEmitter(plain ? null : drawn.shape != null ? drawn.shape : HeadShape.turned(null),
						plain ? null : drawn.look,
						new float[] { popcorn.color[0] * shown, popcorn.color[1] * shown, popcorn.color[2] * shown,
								popcorn.alpha }, drawn.strands,
						drawn.ways == null ? null : drawn.ways.withSpeed(popcorn.speed));
		if (addsAndCovers) {
			((OrientedParticleEmitter) emitter).addsAndCovers = true;
		}
		emitter.flags |= (popcorn.flags & KEPT_FLAGS);
		emitter.ofEffect = true;
		emitter.filterMode = filterMode(drawn.blend);
		emitter.lifeSpan = drawn.lifetime;
		emitter.emissionRate = drawn.rate * popcorn.emissionRate;
		if (drawn.alongWay) {
			emitter.flags |= ParticleEmitter2Object.ALONG_WAY;
		}
		if (drawn.followsModel) {
			emitter.flags |= MODEL_SPACE;
		}
		if (drawn.isEndless()) {
			emitter.flags |= ParticleEmitter2Object.STANDING | MODEL_SPACE;
			emitter.lifeSpan = ParticleEmitter2Object.STANDING_SECONDS;
			emitter.emissionRate = drawn.endlessCount * popcorn.emissionRate;
		}
		emitter.columns = drawn.columns;
		emitter.rows = drawn.rows;
		emitter.priorityPlane = drawn.drawOrder;
		emitter.softness = drawn.softness;
		emitter.headIntervals = new long[][] { { 0, 0, 1 }, { 0, 0, 1 } };
		emitter.tailIntervals = new long[][] { { 0, 0, 1 }, { 0, 0, 1 } };
		final float[] velocity = drawn.velocity;
		if (velocity != null) {
			final double speed = Math.sqrt((velocity[0] * velocity[0]) + (velocity[1] * velocity[1])
					+ (velocity[2] * velocity[2]));
			emitter.speed = (float) speed * popcorn.speed;
			emitter.latitude = speed > 0
					? (float) Math.toDegrees(Math.acos(Math.min(Math.max(velocity[2] / speed, -1), 1)))
					: 0;
		}
		final float[] acceleration = drawn.acceleration;
		if (acceleration != null) {
			// the engine takes gravity off the upward speed
			emitter.gravity = -acceleration[2];
		}
		setCurves(emitter, drawn, popcorn);
		return emitter;
	}

	private static void setCurves(final MdlxParticleEmitter2 emitter, final PkbDrawn drawn,
			final MdlxParticleEmitterPopcorn popcorn) {
		emitter.timeMiddle = drawn.middle;
		for (int i = 0; i < 3; i++) {
			final float[] color = drawn.colors[i];
			for (int lane = 0; lane < 3; lane++) {
				emitter.segmentColors[i][lane] = color[lane] * popcorn.color[lane];
			}
			emitter.segmentAlphas[i] = (short) Math.round(Math.min(Math.max(color[3] * popcorn.alpha, 0), 1) * 255);
			emitter.segmentScaling[i] = drawn.sizes[i];
		}
	}

	/** The path of a texture in the game's data, as an effect file names it. */
	static String texturePath(final String written) {
		final String path = written.replace('\\', '/');
		final int packageEnd = path.toLowerCase(Locale.ROOT).lastIndexOf(PACKAGE_END);
		final String inPackage = packageEnd == -1 ? path : path.substring(packageEnd + PACKAGE_END.length());
		final String lower = inPackage.toLowerCase(Locale.ROOT);
		return lower.endsWith(".tif") || lower.endsWith(".tga") ? inPackage.substring(0, inPackage.length() - 4) + ".dds"
				: inPackage;
	}

	private static String findTexture(final String written, final DataSource dataSource) {
		if ((written == null) || written.isEmpty()) {
			return null;
		}
		final String path = texturePath(written);
		return dataSource.findFirst(path, path.replace('/', '\\'));
	}

	private static int textureId(final MdlxModel model, final String path) {
		for (int i = 0; i < model.textures.size(); i++) {
			final MdlxTexture texture = model.textures.get(i);
			if ((texture.replaceableId == 0) && (texture.wrapMode == MdlxTexture.WrapMode.REPEAT_BOTH)
					&& texture.path.equals(path)) {
				return i;
			}
		}
		final MdlxTexture texture = new MdlxTexture();
		texture.path = path;
		model.textures.add(texture);
		return model.textures.size() - 1;
	}

	private static void place(final MdlxModel model, final MdlxParticleEmitterPopcorn popcorn,
			final MdlxParticleEmitter2 emitter) {
		emitter.objectId = nextObjectId(model);
		emitter.parentId = popcorn.parentId;
		final float[] pivot = (popcorn.objectId >= 0) && (popcorn.objectId < model.pivotPoints.size())
				? model.pivotPoints.get(popcorn.objectId).clone()
				: new float[3];
		while (model.pivotPoints.size() <= emitter.objectId) {
			model.pivotPoints.add(new float[3]);
		}
		model.pivotPoints.set(emitter.objectId, pivot);
	}

	private static int nextObjectId(final MdlxModel model) {
		final List<MdlxGenericObject> nodes = new ArrayList<>();
		nodes.addAll(model.bones);
		nodes.addAll(model.lights);
		nodes.addAll(model.helpers);
		nodes.addAll(model.attachments);
		nodes.addAll(model.particleEmitters);
		nodes.addAll(model.particleEmitters2);
		nodes.addAll(model.particleEmittersPopcorn);
		nodes.addAll(model.ribbonEmitters);
		nodes.addAll(model.eventObjects);
		nodes.addAll(model.collisionShapes);
		int nextId = model.pivotPoints.size();
		for (final MdlxGenericObject node : nodes) {
			nextId = Math.max(nextId, node.objectId + 1);
		}
		return nextId;
	}

	private static boolean isBurst(final PkbDrawn drawn) {
		return (drawn.bursts != null) && !drawn.isEndless();
	}

	/**
	 * Gives the emitter its bursts in the sequences that show it. A squirt goes off when its rate rises above zero, so
	 * each keeps its rate for some time, that no frame misses it, and falls back before the next one. With streams
	 * among them it is no squirt, and the bursts are short streams.
	 */
	private static void burst(final MdlxModel model, final MdlxParticleEmitterPopcorn popcorn,
			final Predicate<MdlxSequence> shown,
			final List<PkbBurst> bursts, final MdlxParticleEmitter2 emitter) {
		boolean streams = false;
		for (final PkbBurst burst : bursts) {
			streams |= burst.isStream();
		}
		final TreeMap<Long, Float> keys = new TreeMap<>();
		for (final MdlxSequence sequence : model.sequences) {
			// a squirt goes off while its visibility track hides the emitter too
			keys.putIfAbsent(sequence.interval[0], 0f);
			if (shown.test(sequence)) {
				if (streams) {
					addStreams(keys, sequence.interval[0], sequence.interval[1], bursts, popcorn.emissionRate);
				}
				else {
					addBursts(keys, sequence.interval[0], sequence.interval[1], bursts, popcorn.emissionRate);
				}
			}
		}
		setRates(emitter, keys);
		emitter.squirt = streams ? 0 : 1;
		emitter.emissionRate = 0;
	}

	private static void setRates(final MdlxParticleEmitter2 emitter, final TreeMap<Long, Float> keys) {
		final MdlxFloatTimeline timeline = new MdlxFloatTimeline();
		timeline.name = AnimationMap.KP2E.getWar3id();
		timeline.interpolationType = InterpolationType.DONT_INTERP;
		timeline.frames = new long[keys.size()];
		timeline.values = new float[keys.size()][];
		int next = 0;
		for (final Map.Entry<Long, Float> key : keys.entrySet()) {
			timeline.frames[next] = key.getKey();
			timeline.values[next++] = new float[] { key.getValue() };
		}
		emitter.timelines.add(timeline);
	}

	/** Has particles that stay come some time after the beginning of a sequence that shows them. */
	private static void delay(final MdlxModel model, final Predicate<MdlxSequence> shown, final float seconds,
			final MdlxParticleEmitter2 emitter) {
		final TreeMap<Long, Float> keys = new TreeMap<>();
		for (final MdlxSequence sequence : model.sequences) {
			keys.putIfAbsent(sequence.interval[0], 0f);
			final long frame = sequence.interval[0] + Math.round(seconds * 1000.0);
			if (shown.test(sequence) && (frame < sequence.interval[1])) {
				keys.put(frame, emitter.emissionRate);
			}
		}
		if (!keys.isEmpty()) {
			setRates(emitter, keys);
		}
	}

	private static void addBursts(final TreeMap<Long, Float> keys, final long start, final long end,
			final List<PkbBurst> bursts, final float factor) {
		int i = 0;
		while (i < bursts.size()) {
			final long frame = start + Math.round(bursts.get(i).time * 1000.0);
			if (frame >= end) {
				return;
			}
			float count = 0;
			long next = end;
			for (; i < bursts.size(); i++) {
				next = Math.min(start + Math.round(bursts.get(i).time * 1000.0), end);
				if ((next - frame) >= LEAST_BURST_GAP) {
					break;
				}
				count += bursts.get(i).amount;
				next = end;
			}
			keys.put(frame, count * factor);
			if ((next - frame) > 1) {
				keys.put((frame + next) / 2, 0f);
			}
		}
	}

	/** Writes the sum of all rates at each moment one starts or ends. */
	private static void addStreams(final TreeMap<Long, Float> keys, final long start, final long end,
			final List<PkbBurst> bursts, final float factor) {
		final TreeMap<Long, Float> changes = new TreeMap<>();
		for (final PkbBurst burst : bursts) {
			final long from = start + Math.round(burst.time * 1000.0);
			final long length = burst.isStream() ? Math.max(Math.round(burst.duration * 1000.0), 1) : BURST_LENGTH;
			final float rate = burst.isStream() ? burst.amount : (burst.amount * 1000) / BURST_LENGTH;
			changes.merge(from, rate, Float::sum);
			if (length < (end - from)) {
				changes.merge(from + length, -rate, Float::sum);
			}
		}
		float rate = 0;
		for (final Map.Entry<Long, Float> change : changes.headMap(end).entrySet()) {
			rate += change.getValue();
			// what is left of numbers that should be the same
			keys.put(change.getKey(), rate < LEAST_RATE ? 0 : rate * factor);
		}
	}

	private static boolean isShownIn(final MdlxParticleEmitterPopcorn popcorn, final MdlxSequence sequence) {
		return shownByGuide(popcorn.animationVisiblityGuide, sequence.name) && shownByTrack(popcorn, sequence);
	}

	/** Whether the effect, which other sequences show, has stopped when a sequence begins: the model dies then. */
	private static boolean isStopOf(final MdlxParticleEmitterPopcorn popcorn, final MdlxModel model,
			final MdlxSequence sequence) {
		return sequence.name.trim().toLowerCase(Locale.ROOT).startsWith("death") && !isShownIn(popcorn, sequence)
				&& model.sequences.stream().anyMatch(other -> isShownIn(popcorn, other));
	}

	/** Puts the emitter out in the sequences that do not show it. */
	private static void hide(final MdlxModel model, final Predicate<MdlxSequence> shown,
			final MdlxParticleEmitter2 emitter) {
		final List<MdlxSequence> off = new ArrayList<>();
		for (final MdlxSequence sequence : model.sequences) {
			if (!shown.test(sequence)) {
				off.add(sequence);
			}
		}
		if (off.isEmpty()) {
			return;
		}
		off.sort(Comparator.comparingLong(sequence -> sequence.interval[0]));
		final MdlxFloatTimeline timeline = new MdlxFloatTimeline();
		timeline.name = AnimationMap.KP2V.getWar3id();
		timeline.interpolationType = InterpolationType.DONT_INTERP;
		timeline.frames = new long[off.size()];
		timeline.values = new float[off.size()][];
		for (int i = 0; i < off.size(); i++) {
			// one key holds its value for the whole sequence
			timeline.frames[i] = off.get(i).interval[0];
			timeline.values[i] = new float[] { 0 };
		}
		emitter.timelines.add(timeline);
	}

	/** Whether the "Always=On,Death=Off" text of a popcorn emitter shows it in a sequence; the later entry counts. */
	public static boolean shownByGuide(final String guide, final String sequenceName) {
		final String name = sequenceName.trim().toLowerCase(Locale.ROOT);
		boolean shown = true;
		for (final String entry : guide.toLowerCase(Locale.ROOT).split(",")) {
			final int equals = entry.indexOf('=');
			if (equals == -1) {
				continue;
			}
			final String key = entry.substring(0, equals).trim();
			if (key.equals("always") || name.equals(key) || name.startsWith(key + " ")) {
				shown = entry.substring(equals + 1).trim().equals("on");
			}
		}
		return shown;
	}

	/** Whether the visibility track shows the effect anywhere in the sequence; without a key there it does. */
	private static boolean shownByTrack(final MdlxParticleEmitterPopcorn popcorn, final MdlxSequence sequence) {
		final War3ID name = AnimationMap.KPPV.getWar3id();
		for (final MdlxTimeline<?> timeline : popcorn.timelines) {
			if (!name.equals(timeline.name) || (timeline.globalSequenceId >= 0)) {
				continue;
			}
			boolean any = false;
			for (int i = 0; i < timeline.frames.length; i++) {
				if ((timeline.frames[i] >= sequence.interval[0]) && (timeline.frames[i] <= sequence.interval[1])) {
					any = true;
					if (((float[]) timeline.values[i])[0] > 0) {
						return true;
					}
				}
			}
			return !any;
		}
		return true;
	}
}
