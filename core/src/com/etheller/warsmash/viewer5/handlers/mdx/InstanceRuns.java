package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.gl.DrawState;

/**
 * Puts the instances of a pass that are drawn with the same state together into runs, each of which is one draw for
 * every part of the model. What differs within a run is where the bones of an instance lie and one number more; both
 * are read from a buffer that is filled once for the whole pass.
 */
final class InstanceRuns {
	/** Whether two instances of one model are drawn with the same state. */
	interface Look {
		boolean same(MdxComplexInstance first, MdxComplexInstance second);
	}

	/** The bytes of one instance in the buffer: where its bones start, and the number of its own. */
	static final int STRIDE = 8;
	/** An instance is compared with no more runs of its model than this. */
	private static final int MOST_LOOKS = 16;
	private static final int NONE = -1;

	/** Whether the runs are drawn in the order they began, not those of a model one after the other. */
	private final boolean keepsOrder;
	private int count;
	private MdxComplexInstance[] instances = new MdxComplexInstance[64];
	private float[] numbers = new float[64];
	/** The next instance of the same run. */
	private int[] next = new int[64];

	private int runs;
	private int[] heads = new int[64];
	private int[] tails = new int[64];
	private int[] sizes = new int[64];
	private int[] variants = new int[64];
	private int[] firsts = new int[64];
	/** The next run of the same model, and at the first run of a model the last one of it. */
	private int[] nextOfModel = new int[64];
	private int[] lastOfModel = new int[64];
	/** The runs in the order they are drawn. */
	private int[] order = new int[64];
	private int ordered;
	private int segmentStart;
	private int stamp;

	private ByteBuffer bytes = ByteBuffer.allocateDirect(64 * STRIDE).order(ByteOrder.nativeOrder());
	private FloatBuffer floats = this.bytes.asFloatBuffer();
	private int buffer;

	InstanceRuns(final boolean keepsOrder) {
		this.keepsOrder = keepsOrder;
	}

	void begin() {
		Arrays.fill(this.instances, 0, this.count, null);
		this.count = 0;
		this.runs = 0;
		this.ordered = 0;
		this.segmentStart = 0;
		this.stamp++;
	}

	/** What is added after this is drawn after all that was added before it. */
	void separate() {
		if (this.keepsOrder) {
			while (this.ordered < this.runs) {
				this.order[this.ordered] = this.ordered++;
			}
			this.segmentStart = this.runs;
			this.stamp++;
			return;
		}
		// the models in the order they came, each with all of its runs
		for (int run = this.segmentStart; run < this.runs; run++) {
			if (this.lastOfModel[run] == NONE) {
				continue;
			}
			for (int i = run; i != NONE; i = this.nextOfModel[i]) {
				this.order[this.ordered++] = i;
			}
		}
		this.segmentStart = this.runs;
		this.stamp++;
	}

	/**
	 * @param number  a number of its own that the shader reads
	 * @param variant those of different ones are never drawn together
	 * @param from    the first run it may be put into
	 * @return the run it is in
	 */
	int add(final MdxComplexInstance instance, final float number, final int variant, final Look look,
			final int from) {
		if (this.count == this.instances.length) {
			final int size = this.count * 2;
			this.instances = Arrays.copyOf(this.instances, size);
			this.numbers = Arrays.copyOf(this.numbers, size);
			this.next = Arrays.copyOf(this.next, size);
			this.heads = Arrays.copyOf(this.heads, size);
			this.tails = Arrays.copyOf(this.tails, size);
			this.sizes = Arrays.copyOf(this.sizes, size);
			this.variants = Arrays.copyOf(this.variants, size);
			this.firsts = Arrays.copyOf(this.firsts, size);
			this.nextOfModel = Arrays.copyOf(this.nextOfModel, size);
			this.lastOfModel = Arrays.copyOf(this.lastOfModel, size);
			this.order = Arrays.copyOf(this.order, size);
		}
		final int index = this.count++;
		this.instances[index] = instance;
		this.numbers[index] = number;
		this.next[index] = NONE;
		final MdxModel model = (MdxModel) instance.model;
		final boolean known = (model.runsOf == this) && (model.runsStamp == this.stamp);
		if (known) {
			int looks = 0;
			for (int run = model.firstRun; (run != NONE) && (looks < MOST_LOOKS); run = this.nextOfModel[run]) {
				if ((run >= from) && (this.variants[run] == variant) && look.same(this.instances[this.heads[run]], instance)) {
					this.next[this.tails[run]] = index;
					this.tails[run] = index;
					this.sizes[run]++;
					return run;
				}
				if (run >= from) {
					looks++;
				}
			}
		}
		final int run = this.runs++;
		this.heads[run] = index;
		this.tails[run] = index;
		this.sizes[run] = 1;
		this.variants[run] = variant;
		this.nextOfModel[run] = NONE;
		if (known) {
			this.nextOfModel[this.lastOfModel[model.firstRun]] = run;
			this.lastOfModel[model.firstRun] = run;
			this.lastOfModel[run] = NONE;
		}
		else {
			model.runsOf = this;
			model.runsStamp = this.stamp;
			model.firstRun = run;
			this.lastOfModel[run] = run;
		}
		return run;
	}

	/** The run that the last look of the model began since the last {@link #separate}, -1 for none. */
	int lastRunOf(final MdxModel model) {
		return (model.runsOf == this) && (model.runsStamp == this.stamp) ? this.lastOfModel[model.firstRun] : NONE;
	}

	/** All of the pass is added. */
	void end() {
		separate();
	}

	/** Whether any run is of more than one instance. */
	boolean anyShared() {
		return this.runs < this.count;
	}

	/** Sends what the shaders read of each instance, in the order of the runs. */
	void upload(final ModelViewer viewer) {
		final int size = this.count * STRIDE;
		if (this.bytes.capacity() < size) {
			this.bytes = ByteBuffer.allocateDirect(size * 2).order(ByteOrder.nativeOrder());
			this.floats = this.bytes.asFloatBuffer();
		}
		int at = 0;
		for (int i = 0; i < this.ordered; i++) {
			final int run = this.order[i];
			this.firsts[run] = at;
			for (int index = this.heads[run]; index != NONE; index = this.next[index]) {
				final MdxComplexInstance instance = this.instances[index];
				this.floats.put(at * 2, instance.packedBoneTexture() == null ? 0 : instance.packedBoneBase());
				this.floats.put((at * 2) + 1, this.numbers[index]);
				at++;
			}
		}
		this.buffer = viewer.emitterStream.write(this.bytes, size, viewer.frame);
	}

	boolean hasAdded() {
		return this.count > 0;
	}

	/** How many runs there are. */
	int size() {
		return this.ordered;
	}

	/** The instance whose state the run, by its place in the order, is drawn with. */
	MdxComplexInstance head(final int place) {
		return this.instances[this.heads[this.order[place]]];
	}

	int instances(final int place) {
		return this.sizes[this.order[place]];
	}

	int variant(final int place) {
		return this.variants[this.order[place]];
	}

	/** Points the attribute, of the vertex array object that is bound, at the numbers of the run. */
	void point(final GL20 gl, final int place, final int location, final int numbers) {
		DrawState.bindArrayBuffer(gl, this.buffer);
		gl.glVertexAttribPointer(location, numbers, GL20.GL_FLOAT, false, STRIDE, this.firsts[this.order[place]] * STRIDE);
	}

	/** Nothing of the pass is held any more. */
	void clear() {
		begin();
	}
}
