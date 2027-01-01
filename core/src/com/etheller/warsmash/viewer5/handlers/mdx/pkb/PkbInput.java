package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;

import com.etheller.warsmash.viewer5.handlers.mdx.AxisSpread;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadTurn;

/** A value of the particles that a renderer draws with, at some moments of their life. */
final class PkbInput {
	private static final float ALLOWED_ERROR = 1e-3f;
	/** Radians, too little to be seen. */
	private static final float ALLOWED_TURN = 0.02f;
	/** Of the whole turn, for one that still counts as even. */
	private static final float ALLOWED_BEND = 0.05f;

	/** Between directions that count as the same, some six degrees apart. */
	private static final float LEAST_COSINE = 0.995f;

	/** The name of the external; null when the file gives no such value. */
	private String name;
	private boolean unknown;
	private boolean random;
	private final List<float[]> samples = new ArrayList<>();
	private final List<PkbValue> moments = new ArrayList<>();
	/** Where in the life the moments are; null when they are even. */
	private float[] times;
	/** What the first particle has at each of the even steps of {@link PkbTable#STEPS} it was looked at. */
	private final TreeMap<Integer, PkbValue> looked = new TreeMap<>();
	/** Whether the programs draw it anew at each step. */
	private boolean flickers;
	/** The same value of other particles. */
	private final List<PkbInput> others = new ArrayList<>();

	/** Whether an external is the renderer's input of a name, before which stands the node of the renderer. */
	static boolean isNamed(final String external, final String input) {
		return external.equals(input) || external.endsWith("__" + input) || external.startsWith(input + "_");
	}

	/** Takes the value that the particle has at the next moment, by the name of its external; null when it has none. */
	void sample(final String external, final PkbValue value) {
		if (value != null) {
			addMoment(read(external, value));
		}
	}

	/** Takes the value that the first particle has after so many steps; the moments are chosen later. */
	void look(final String external, final PkbValue value, final int step) {
		if (value != null) {
			this.looked.put(step, read(external, value));
		}
	}

	/** Whether lines between even moments are too far from the values, so that all steps have to be looked at. */
	boolean bends() {
		return !this.unknown && (this.looked.size() > 1) && (findMoments() != null);
	}

	/** Chooses the moments among what was looked at. */
	void settle() {
		if (this.looked.isEmpty()) {
			return;
		}
		this.times = this.unknown ? null : findMoments();
		if (this.times == null) {
			for (int i = 0; i < PkbTable.MOMENTS; i++) {
				addMoment(this.looked.get((i * PkbTable.STEPS) / (PkbTable.MOMENTS - 1)));
			}
			return;
		}
		for (final float time : this.times) {
			addMoment(this.looked.get(Math.round(time * PkbTable.STEPS)));
		}
	}

	private float[] findMoments() {
		final int laneCount = Math.max(this.looked.get(0).getLaneCount(), 1);
		return PkbTable.findMoments(getLookedTimes(), getLooked(0, laneCount));
	}

	/** Has the moments of the input of the first particle. */
	void takeTimes(final PkbInput first) {
		this.times = first.times;
	}

	float[] getTimes() {
		return this.times;
	}

	float[] getLookedTimes() {
		final float[] lookedTimes = new float[this.looked.size()];
		int count = 0;
		for (final int step : this.looked.keySet()) {
			lookedTimes[count++] = step / (float) PkbTable.STEPS;
		}
		return lookedTimes;
	}

	float[][] getLooked(final int firstLane, final int laneCount) {
		return lanes(new ArrayList<>(this.looked.values()), firstLane, laneCount);
	}

	void setFlickers(final boolean flickers) {
		this.flickers = flickers;
	}

	boolean flickers() {
		return this.flickers;
	}

	private PkbValue read(final String external, final PkbValue value) {
		this.name = external;
		this.unknown |= value.isUnknown();
		for (int lane = 0; lane < 3; lane++) {
			this.unknown |= Float.isNaN(value.getFloat(lane)) || Float.isInfinite(value.getFloat(lane));
		}
		return new PkbValue().set(value);
	}

	private void addMoment(final PkbValue value) {
		this.moments.add(value);
		this.samples.add(new float[] { value.getFloat(0), value.getFloat(1), value.getFloat(2) });
	}

	/** Compares with the value of another particle. */
	void compare(final PkbInput other) {
		this.others.add(other);
		this.unknown |= other.unknown || (other.samples.size() != this.samples.size());
		for (int i = 0; !this.unknown && (i < this.samples.size()); i++) {
			this.random |= !isNear(this.samples.get(i), other.samples.get(i));
		}
	}

	private static boolean isNear(final float[] a, final float[] b) {
		return length(new float[] { a[0] - b[0], a[1] - b[1], a[2] - b[2] }) <= (ALLOWED_ERROR
				* Math.max(length(a), length(b)));
	}

	static float length(final float[] vector) {
		return (float) Math.sqrt((vector[0] * vector[0]) + (vector[1] * vector[1]) + (vector[2] * vector[2]));
	}

	/** Whether the renderer has it, and not only the effect a setting of that name. */
	boolean isOfRenderer(final String input) {
		return isGiven() && !this.name.equals(input);
	}

	float[][][] getMoments(final int firstLane, final int laneCount) {
		final float[][][] lanes = new float[this.others.size() + 1][][];
		lanes[0] = lanes(this.moments, firstLane, laneCount);
		for (int i = 1; i < lanes.length; i++) {
			lanes[i] = lanes(this.others.get(i - 1).moments, firstLane, laneCount);
		}
		return lanes;
	}

	private static float[][] lanes(final List<PkbValue> values, final int firstLane, final int laneCount) {
		final float[][] lanes = new float[values.size()][];
		for (int i = 0; i < lanes.length; i++) {
			lanes[i] = PkbTable.lanes(values.get(i), firstLane, laneCount);
		}
		return lanes;
	}

	/** The name of its external. */
	String getName() {
		return this.name;
	}

	boolean isGiven() {
		return this.name != null;
	}

	boolean isUnknown() {
		return this.unknown;
	}

	boolean isOfSeveral() {
		return !this.others.isEmpty();
	}

	/** Whether it is another one for each particle. */
	boolean isRandom() {
		return this.random;
	}

	boolean isZero() {
		for (final float[] sample : this.samples) {
			if (length(sample) != 0) {
				return false;
			}
		}
		return true;
	}

	/** Whether it points along a direction, or against it, when the particle is born. */
	boolean isParallel(final float[] direction) {
		final float[] first = this.samples.get(0);
		final float[] across = { (first[1] * direction[2]) - (first[2] * direction[1]),
				(first[2] * direction[0]) - (first[0] * direction[2]),
				(first[0] * direction[1]) - (first[1] * direction[0]) };
		final float lengths = length(first) * length(direction);
		return (lengths > 0) && (length(across) <= (0.01f * lengths));
	}

	/** The lengths of the vector, negative when it points against the direction at birth. */
	float[] lengths(final float[] direction) {
		final float[] first = this.samples.get(0);
		final float along = (first[0] * direction[0]) + (first[1] * direction[1]) + (first[2] * direction[2]);
		final float[] lengths = new float[this.samples.size()];
		for (int i = 0; i < lengths.length; i++) {
			lengths[i] = Math.copySign(length(this.samples.get(i)), along);
		}
		return lengths;
	}

	/** One without a length when it is not given. */
	float[][] vectors() {
		return this.samples.isEmpty() ? new float[1][3] : this.samples.toArray(new float[0][]);
	}

	/** The vectors over life for each particle that was looked at. */
	private float[][][] vectorsOfAll() {
		final List<PkbInput> particles = particles();
		final float[][][] vectors = new float[particles.size()][][];
		for (int i = 0; i < vectors.length; i++) {
			vectors[i] = particles.get(i).vectors();
		}
		return vectors;
	}

	/** The same number of vectors as the other axis has, also when that differs by particle and this does not. */
	float[][][] vectorsWith(final PkbInput other) {
		final float[][][] vectors = new float[other.others.size() + 1][][];
		Arrays.fill(vectors, vectors());
		return vectors.length == (this.others.size() + 1) ? vectorsOfAll() : vectors;
	}

	/** Unit vectors across these, for each particle that was looked at; they turn with them over life. */
	float[][][] vectorsAcross() {
		final float[][][] across = vectorsOfAll();
		for (final float[][] vectors : across) {
			// the coordinate that is least of it when the particle is born, so that it does not change with the age
			final float[] first = vectors[0].clone();
			int least = 0;
			for (int i = 1; i < 3; i++) {
				if (Math.abs(first[i]) < Math.abs(first[least])) {
					least = i;
				}
			}
			for (int i = 0; i < vectors.length; i++) {
				final float[] vector = vectors[i];
				final float[] unit = new float[3];
				unit[least] = 1;
				vectors[i] = new float[] { (vector[1] * unit[2]) - (vector[2] * unit[1]),
						(vector[2] * unit[0]) - (vector[0] * unit[2]), (vector[0] * unit[1]) - (vector[1] * unit[0]) };
				final float length = length(vectors[i]);
				for (int lane = 0; (length > 0) && (lane < 3); lane++) {
					vectors[i][lane] /= length;
				}
			}
		}
		return across;
	}

	/** Between which directions and lengths the vectors of the particles lie. */
	AxisSpread toSpread() {
		final float[][][] all = vectorsOfAll();
		final float[][] atBirth = new float[all.length][];
		final float[][][] lengths = new float[all.length][this.samples.size()][1];
		for (int i = 0; i < all.length; i++) {
			atBirth[i] = all[i][firstWithLength(all[i])];
			for (int j = 0; j < lengths[i].length; j++) {
				lengths[i][j][0] = length(all[i][j]);
			}
		}
		return new AxisSpread(atBirth, PkbTable.of(lengths).course);
	}

	private static int firstWithLength(final float[][] vectors) {
		for (int i = 0; i < vectors.length; i++) {
			if (length(vectors[i]) > 0) {
				return i;
			}
		}
		return 0;
	}

	/** Whether the vector of a particle keeps its direction over life. */
	boolean isSteady() {
		for (final PkbInput particle : particles()) {
			final float[][] vectors = particle.vectors();
			final float[] first = vectors[firstWithLength(vectors)];
			for (final float[] vector : vectors) {
				final float along = (first[0] * vector[0]) + (first[1] * vector[1]) + (first[2] * vector[2]);
				if (along < (LEAST_COSINE * length(first) * length(vector))) {
					return false;
				}
			}
		}
		return true;
	}

	/** The angle as a turn of heads; null when nothing turns or it is not known. */
	HeadTurn toTurn() {
		if (!isGiven() || this.unknown || (isZero() && !this.random)) {
			return null;
		}
		float lowestStart = Float.POSITIVE_INFINITY;
		float highestStart = Float.NEGATIVE_INFINITY;
		float lowestSpeed = Float.POSITIVE_INFINITY;
		float highestSpeed = Float.NEGATIVE_INFINITY;
		for (final PkbInput particle : particles()) {
			lowestStart = Math.min(lowestStart, particle.samples.get(0)[0]);
			highestStart = Math.max(highestStart, particle.samples.get(0)[0]);
			lowestSpeed = Math.min(lowestSpeed, particle.turned(this.samples.size() - 1));
			highestSpeed = Math.max(highestSpeed, particle.turned(this.samples.size() - 1));
		}
		if (!turnsAlike()) {
			return turnsEvenly() ? new HeadTurn(lowestStart, highestStart, lowestSpeed, highestSpeed, 0)
					: new HeadTurn(lowestStart, highestStart, 0, 0, 0);
		}
		final float[] course = new float[this.samples.size()];
		for (int i = 0; i < course.length; i++) {
			course[i] = turned(i);
		}
		return new HeadTurn(lowestStart, highestStart, 0, 0, course);
	}

	/** Whether the angle changes over life in the same way for all, or evenly for each. */
	boolean isRegularTurn() {
		return turnsAlike() || turnsEvenly();
	}

	private boolean turnsAlike() {
		for (final PkbInput other : this.others) {
			for (int i = 0; i < this.samples.size(); i++) {
				if (Math.abs(other.turned(i) - turned(i)) > ALLOWED_TURN) {
					return false;
				}
			}
		}
		return true;
	}

	private boolean turnsEvenly() {
		for (final PkbInput particle : particles()) {
			final int last = this.samples.size() - 1;
			final float whole = particle.turned(last);
			for (int i = 1; i < last; i++) {
				if (Math.abs(particle.turned(i) - ((whole * i) / last)) > Math.max(ALLOWED_TURN,
						ALLOWED_BEND * Math.abs(whole))) {
					return false;
				}
			}
		}
		return true;
	}

	/** How far the angle has changed since birth. */
	private float turned(final int sample) {
		return this.samples.get(sample)[0] - this.samples.get(0)[0];
	}

	private List<PkbInput> particles() {
		final List<PkbInput> particles = new ArrayList<>(this.others);
		particles.add(this);
		return particles;
	}
}
