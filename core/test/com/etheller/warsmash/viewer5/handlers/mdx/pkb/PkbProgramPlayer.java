package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.EffectPlayer;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;

/** Runs the programs of an effect step by step, each particle with its own state, as the file has them. */
final class PkbProgramPlayer {
	/** One particle, with what it was drawn with after each step of its life so far, as {@link EffectPlayer} tells it. */
	static final class Part {
		private final PkbLayer layer;
		private final PkbFunctions functions;
		private final PkbPayload received;
		private final Map<String, PkbValue> state = new HashMap<>();
		private float life;
		private int steps;
		/** Whether it only has others of its layer come, and is none itself. */
		private boolean source;
		private float toCome;
		/** Where the effect was at the birth, for one whose program tells no place. */
		private float wayAtBirth;
		final List<float[]> drawn = new ArrayList<>();

		private Part(final PkbLayer layer, final int number, final int index, final PkbPayload received) {
			this.layer = layer;
			this.functions = layer.newFunctions();
			this.functions.setIndex(index);
			TestObjects.set(this.functions, "randomStart", (number + 1) * 0x9E3779B1);
			this.functions.setParent(received, true);
			this.received = received;
		}

		float seconds(final float step) {
			return this.steps * step;
		}

		float[] last() {
			return this.drawn.get(this.drawn.size() - 1);
		}
	}

	private final PkbMachine machine = new PkbMachine();
	private final List<PkbLayer> layers;
	private final float step;
	private final List<Part> living = new ArrayList<>();
	private int frames;
	private int numbers;
	private float way;
	private float speed;
	/** As {@link PkbFunctions#setTurned} has it. */
	private int turnedAbout = -1;

	PkbProgramPlayer(final List<PkbLayer> layers, final float step) {
		this.layers = layers;
		this.step = step;
		this.machine.setGoesOn();
		for (final PkbLayer layer : layers) {
			if (layer.getParent() == null) {
				final Part first = bear(layer, 0, null);
				first.source = !layer.getRenderers().isEmpty() && (layer.getRate() > 0) && !layer.isEndless();
				first.life = first.source ? Float.POSITIVE_INFINITY : first.life;
			}
		}
	}

	/** Lets a particle live its whole life on its own. */
	static Part live(final PkbLayer layer, final float step, final int number, final float mostSeconds) {
		final PkbProgramPlayer player = new PkbProgramPlayer(Collections.emptyList(), step);
		player.numbers = number;
		final Part part = player.bear(layer, 0, layer.received);
		while ((part.seconds(step) < (part.life - (step / 2))) && (part.seconds(step) < mostSeconds)) {
			player.frames++;
			player.go(part);
		}
		return part;
	}

	private Part bear(final PkbLayer layer, final int index, final PkbPayload received) {
		final Part part = new Part(layer, this.numbers++, index, received);
		part.wayAtBirth = this.way;
		part.functions.setMoved(this.way, this.speed);
		part.functions.setTurned(this.turnedAbout);
		run(layer.initProgram, part, 0);
		final PkbValue inverse = part.state.get("self.invLife");
		part.life = inverse == null ? Float.POSITIVE_INFINITY : 1 / inverse.getFloat(0);
		send(part);
		run(layer.varyingProgram, part, 0);
		part.drawn.add(look(part));
		if (part.life > 0) {
			this.living.add(part);
		}
		return part;
	}

	private void run(final PkbProgram program, final Part part, final float dt) {
		if ((program == null) || (program.codeLength == 0)) {
			return;
		}
		final float age = part.seconds(this.step);
		this.machine.setSceneTime(this.frames * this.step);
		// a fixed step asks for what comes in the time that it covers
		final float effectAge = program == part.layer.fixedStepProgram ? (this.frames - 1) * this.step
				: this.frames * this.step;
		if (!this.machine.run(program, part.functions, dt, effectAge, Math.min(age / part.life, 1),
				part.state)) {
			throw new AssertionError(this.machine.getUnsupportedCall());
		}
	}

	/** Has the children come that the last run started. */
	private void send(final Part part) {
		for (final PkbLayer child : this.layers) {
			final PkbPayload sent = child.getParent() == part.layer ? part.functions.getSent(child.getParentEvent()) : null;
			for (int i = 0; (sent != null) && (i < sent.getCount()); i++) {
				bear(child, i, sent);
			}
		}
	}

	/** Has the effect stop. */
	void stop() {
		this.living.forEach(part -> part.functions.setRunning(false));
	}

	/** Has the effect be so far along the first axis, and move so fast. */
	void move(final float way, final float speed) {
		this.way = way;
		this.speed = speed;
		this.living.forEach(part -> part.functions.setMoved(way, speed));
	}

	void turn(final int about) {
		this.turnedAbout = about;
		this.living.forEach(part -> part.functions.setTurned(about));
	}

	/** Goes on by a step. */
	void frame() {
		this.frames++;
		for (final Part part : new ArrayList<>(this.living)) {
			if (part.source) {
				part.steps++;
				run(part.layer.fixedStepProgram, part, this.step);
				for (final PkbEmission emission : part.functions.getEmissions()) {
					part.toCome += emission.rate * this.step;
				}
				for (; part.toCome >= 1; part.toCome--) {
					bear(part.layer, 0, null);
				}
			}
			else {
				go(part);
				if (part.seconds(this.step) > (part.life - (this.step / 2))) {
					this.living.remove(part);
				}
			}
		}
	}

	/** Those of the layers that draw. */
	List<Part> getDrawn() {
		final List<Part> drawn = new ArrayList<>();
		for (final Part part : this.living) {
			if (!part.source && !part.layer.getRenderers().isEmpty()) {
				drawn.add(part);
			}
		}
		return drawn;
	}

	private void go(final Part part) {
		part.steps++;
		for (final PkbProgram program : new PkbProgram[] { part.layer.fixedStepProgram, part.layer.physicsProgram,
				part.layer.varyingProgram }) {
			run(program, part, this.step);
			if (program != null) {
				send(part);
			}
		}
		part.drawn.add(look(part));
	}

	private float[] look(final Part part) {
		final float[] out = new float[EffectPlayer.VALUES];
		if (part.layer.getRenderers().isEmpty()) {
			return out;
		}
		out[EffectPlayer.PLACE] = part.wayAtBirth;
		if ((part.received != null) && (part.received.get("Position") != null)) {
			System.arraycopy(floats(part.received.get("Position"), 3), 0, out, EffectPlayer.PLACE, 3);
		}
		final float age = Math.min(part.seconds(this.step) / part.life, 1);
		for (final Map.Entry<String, PkbValue> entry : part.state.entrySet()) {
			if (PkbAnalysis.isPosition(entry.getKey())) {
				System.arraycopy(floats(entry.getValue(), 3), 0, out, EffectPlayer.PLACE, 3);
			}
		}
		final PkbValue size = input(part, PkbLookProgram.Input.SIZE, part.layer.getSize(), age, PkbValue.FLOAT);
		final PkbValue color = input(part, PkbLookProgram.Input.COLOR, part.layer.getColor(), age, PkbValue.FLOAT4);
		for (int i = 0; i < 4; i++) {
			out[EffectPlayer.COLOR + i] = color == null ? 1 : i < color.getLaneCount() ? color.getFloat(i) : 1;
		}
		out[EffectPlayer.ALPHA] = Math.min(Math.max(out[EffectPlayer.ALPHA], 0), 1);
		final float width = size == null ? 1 : size.getFloat(0);
		final float height = (size == null) || (size.getLaneCount() < 2) ? width : size.getFloat(1);
		if (part.layer.hasRibbon()) {
			out[EffectPlayer.WIDTH] = width;
			final PkbValue texture = part.state.get("n30__TextureU");
			out[EffectPlayer.TEXTURE] = texture == null ? 0 : texture.getFloat(0);
		}
		else {
			final PkbValue turn = input(part, PkbLookProgram.Input.ROTATION, null, age, PkbValue.FLOAT);
			EffectPlayer.writeHead(kind(part.layer.getRenderers().get(0)), axis(part, PkbLookProgram.Input.AXIS),
					axis(part, PkbLookProgram.Input.NORMAL_AXIS), turn == null ? 0 : turn.getFloat(0), width, height, out);
		}
		out[EffectPlayer.SECONDS] = part.seconds(this.step);
		return out;
	}

	private static HeadShape.Kind kind(final PkbRenderer renderer) {
		switch (renderer.billboardMode) {
		case PkbRenderer.AXIAL:
			return HeadShape.Kind.AXIAL;
		case PkbRenderer.AXIAL_SPHEROID:
			return HeadShape.Kind.SPHEROID;
		case PkbRenderer.AXIAL_CAPSULE:
			return HeadShape.Kind.CAPSULE;
		case PkbRenderer.PLANE:
			return HeadShape.Kind.PLANE;
		default:
			return HeadShape.Kind.SCREEN;
		}
	}

	private static PkbValue input(final Part part, final PkbLookProgram.Input input, final PkbCurve curve,
			final float age, final int bank) {
		final String name = part.layer.getLookProgram().getName(input);
		if (part.state.containsKey(name)) {
			return part.state.get(name);
		}
		if (curve == null) {
			return null;
		}
		final PkbValue value = new PkbValue().reset(bank);
		curve.sample(age, value);
		return value;
	}

	private static float[] axis(final Part part, final PkbLookProgram.Input input) {
		final PkbValue axis = input(part, input, null, 0, PkbValue.FLOAT3);
		return axis == null ? new float[3] : floats(axis, 3);
	}

	private static float[] floats(final PkbValue value, final int count) {
		final float[] floats = new float[count];
		for (int i = 0; i < count; i++) {
			floats[i] = value.getFloat(i);
		}
		return floats;
	}
}
