package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleWays;

/** What was found out about a renderer of an effect that the engine's particles show: all that its emitter needs. */
public final class PkbDrawn {
	private static final int COLOR_LANES = 4;
	private static final int KEYS = 3;

	/** Null when the renderer has none. */
	final String texture;
	final int blend;
	final int columns;
	final int rows;
	final int drawOrder;
	/** The distance to what is behind it within which it fades, or 0. */
	final float softness;
	/** Null for heads that simply face the screen. */
	final HeadShape shape;
	/** The same for all renderers of a layer. */
	final ParticleLook look;
	/** Whether the three keys tell the whole look. */
	final boolean plain;
	/** Seconds, infinite for particles that live as long as the effect. */
	final float lifetime;
	final float rate;
	final int endlessCount;
	/** Seconds. */
	final float endlessDelay;
	/** In place of the rate, or null. */
	final List<PkbBurst> bursts;
	/** Whether the bursts count from the stop of the effect. */
	final boolean afterStop;
	/** Whether the rate and the bursts are for each unit of the way that the effect covers, not for each second. */
	final boolean alongWay;
	/** Of ribbons, whose rate and bursts are those of their parents; null for billboards. */
	final PkbStrands strands;
	/** Three numbers each, or null when they are not known. */
	final float[] velocity;
	final float[] acceleration;
	/** In place of both, or null; the same for all renderers of a layer. */
	final ParticleWays ways;
	/** Whether the particles go with the model when it moves on. */
	final boolean followsModel;
	/** The keys are at birth, at this share of the life, and at death. */
	final float middle;
	final float[][] colors;
	final float[] sizes;

	private PkbDrawn(final PkbLayer layer, final PkbRenderer renderer) {
		this.texture = renderer.texture;
		this.blend = renderer.blend;
		this.columns = Math.max(1, renderer.atlasColumns);
		this.rows = Math.max(1, renderer.atlasRows);
		this.drawOrder = renderer.drawOrder;
		this.softness = renderer.softnessDistance;
		this.shape = layer.getShape(renderer);
		this.look = layer.getLook().drawn;
		this.plain = layer.getLook().isPlain();
		this.lifetime = layer.getLifetime();
		this.endlessCount = layer.getEndlessCount();
		this.endlessDelay = layer.getEndlessDelay();
		if (renderer.rendererClass == PkbRenderer.RIBBON) {
			this.strands = new PkbStrands(layer.strands, renderer);
			float count = 0;
			for (final PkbBurst births : layer.parentBirths) {
				count += births.amount;
			}
			final boolean steady = this.strands.isOfEndlessParents() || ((layer.parentBirths.size() == 1)
					&& Float.isInfinite(layer.parentBirths.get(0).duration) && !layer.parentsAfterStop);
			this.rate = steady ? count : 0;
			this.bursts = steady ? null : layer.parentBirths;
			this.afterStop = layer.parentsAfterStop;
			this.alongWay = layer.parentsAlongWay;
		}
		else {
			this.strands = null;
			this.rate = layer.getRate();
			this.bursts = layer.bursts;
			this.afterStop = layer.bornAfterStop;
			this.alongWay = layer.bornAlongWay;
		}
		this.velocity = layer.getVelocity();
		this.acceleration = layer.getAcceleration();
		this.ways = this.strands != null ? null : layer.ways;
		this.followsModel = (this.strands == null) && layer.followsModel;
		this.middle = layer.getLook().keys.middle;
		this.colors = new float[KEYS][COLOR_LANES];
		this.sizes = new float[KEYS];
		for (int i = 0; i < KEYS; i++) {
			// one that never ages stays at the start of its curves
			final float time = (i == 0) || layer.isEndless() ? 0 : i == 1 ? this.middle : 1;
			layer.readColor(time, this.colors[i]);
			this.sizes[i] = layer.readSize(time);
		}
	}

	/** The renderers of the layers that are shown and seen, in the order of the file. */
	public static List<PkbDrawn> of(final List<PkbLayer> layers) {
		final List<PkbDrawn> drawn = new ArrayList<>();
		for (final PkbLayer layer : layers) {
			for (final PkbRenderer renderer : layer.getRenderers()) {
				if (layer.isStarted && layer.isShown(renderer) && (layer.whyNothing() == null)
						&& !layer.isWithoutHeight(renderer)) {
					drawn.add(new PkbDrawn(layer, renderer));
				}
			}
		}
		return drawn;
	}

	boolean isEndless() {
		return this.lifetime == Float.POSITIVE_INFINITY;
	}

	static void write(final List<PkbDrawn> all, final DataOutputStream out) throws IOException {
		final Map<ParticleLook, Integer> looks = new IdentityHashMap<>();
		final Map<ParticleWays, Integer> ways = new IdentityHashMap<>();
		out.writeInt(all.size());
		for (final PkbDrawn drawn : all) {
			final Integer known = looks.putIfAbsent(drawn.look, looks.size());
			out.writeInt(known == null ? -1 : known);
			if (known == null) {
				drawn.look.write(out);
			}
			drawn.write(out);
			final Integer knownWays = drawn.ways == null ? null : ways.putIfAbsent(drawn.ways, ways.size());
			out.writeInt(drawn.ways == null ? -2 : knownWays == null ? -1 : knownWays);
			if ((drawn.ways != null) && (knownWays == null)) {
				drawn.ways.write(out);
			}
		}
	}

	static List<PkbDrawn> read(final DataInputStream in) throws IOException {
		final List<ParticleLook> looks = new ArrayList<>();
		final List<ParticleWays> ways = new ArrayList<>();
		final List<PkbDrawn> all = new ArrayList<>();
		for (int count = in.readInt(); count > 0; count--) {
			final int look = in.readInt();
			if (look < 0) {
				looks.add(ParticleLook.read(in));
			}
			all.add(new PkbDrawn(in, looks.get(look < 0 ? looks.size() - 1 : look), ways));
		}
		return all;
	}

	private void write(final DataOutputStream out) throws IOException {
		out.writeBoolean(this.texture != null);
		if (this.texture != null) {
			out.writeUTF(this.texture);
		}
		out.writeInt(this.blend);
		out.writeInt(this.columns);
		out.writeInt(this.rows);
		out.writeInt(this.drawOrder);
		out.writeFloat(this.softness);
		out.writeBoolean(this.shape != null);
		if (this.shape != null) {
			this.shape.write(out);
		}
		out.writeBoolean(this.plain);
		out.writeFloat(this.lifetime);
		out.writeFloat(this.rate);
		out.writeInt(this.endlessCount);
		out.writeFloat(this.endlessDelay);
		out.writeInt(this.bursts == null ? -1 : this.bursts.size());
		if (this.bursts != null) {
			for (final PkbBurst burst : this.bursts) {
				out.writeFloat(burst.time);
				out.writeFloat(burst.duration);
				out.writeFloat(burst.amount);
			}
		}
		out.writeBoolean(this.afterStop);
		out.writeBoolean(this.alongWay);
		out.writeBoolean(this.strands != null);
		if (this.strands != null) {
			this.strands.write(out);
		}
		ParticleLook.writeFloats(this.velocity, out);
		ParticleLook.writeFloats(this.acceleration, out);
		out.writeFloat(this.middle);
		ParticleLook.writeRows(this.colors, out);
		ParticleLook.writeFloats(this.sizes, out);
		out.writeBoolean(this.followsModel);
	}

	private PkbDrawn(final DataInputStream in, final ParticleLook look, final List<ParticleWays> allWays) throws IOException {
		this.look = look;
		this.texture = in.readBoolean() ? in.readUTF() : null;
		this.blend = in.readInt();
		this.columns = in.readInt();
		this.rows = in.readInt();
		this.drawOrder = in.readInt();
		this.softness = in.readFloat();
		this.shape = in.readBoolean() ? HeadShape.read(in) : null;
		this.plain = in.readBoolean();
		this.lifetime = in.readFloat();
		this.rate = in.readFloat();
		this.endlessCount = in.readInt();
		this.endlessDelay = in.readFloat();
		final int burstCount = in.readInt();
		this.bursts = burstCount < 0 ? null : new ArrayList<>();
		for (int i = 0; i < burstCount; i++) {
			this.bursts.add(new PkbBurst(in.readFloat(), in.readFloat(), in.readFloat()));
		}
		this.afterStop = in.readBoolean();
		this.alongWay = in.readBoolean();
		this.strands = in.readBoolean() ? new PkbStrands(in) : null;
		this.velocity = ParticleLook.readFloats(in);
		this.acceleration = ParticleLook.readFloats(in);
		this.middle = in.readFloat();
		this.colors = ParticleLook.readRows(in);
		this.sizes = ParticleLook.readFloats(in);
		this.followsModel = in.readBoolean();
		final int known = in.readInt();
		if (known == -1) {
			allWays.add(ParticleWays.read(in));
		}
		this.ways = known == -2 ? null : allWays.get(known == -1 ? allWays.size() - 1 : known);
	}
}
