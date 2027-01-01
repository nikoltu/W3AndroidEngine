package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectTest.links;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** An effect put together by chance, of layers that start each other, live, fly and are drawn in all kinds of ways. */
final class PkbChanceEffect {
	private static final int NONE = PkbProgram.Call.NO_SLOT;
	private static final int INIT = 0;
	private static final int FIXED_STEP = 4;
	private static final int VARYING = 5;
	private static final int NOWHERE = -1;
	/** 1 for those that never die. */
	private static final float[] LIVES = { 0, 0, 0, 0.05f, 0.1f, 0.3f, 0.5f, 1, 2, 7, 30, 1000, Float.POSITIVE_INFINITY, -1, Float.NaN };
	private static final float[] RATES = { 0.2f, 1, 7, 20, 60, 300, 5000 };

	private final Random random;
	private final PkbEffectTest file = new PkbEffectTest();
	private int events;

	private PkbChanceEffect(final long seed) {
		this.random = new Random(seed);
	}

	/** The same one for the same number. */
	static PkbEffectTest of(final long seed) {
		final PkbChanceEffect effect = new PkbChanceEffect(seed);
		effect.putTogether();
		return effect.file;
	}

	private boolean chance(final int of) {
		return this.random.nextInt(of) == 0;
	}

	private float number(final float most) {
		return chance(8) ? 0 : ((this.random.nextFloat() * 2) - 1) * most;
	}

	private static int load(final PkbProgramWriter writer, final int register, final String name, final String type) {
		writer.u8(0x43).u32(register).u16(writer.external(name, type));
		return register;
	}

	private int life(final PkbProgramWriter init, final boolean parent) {
		if (chance(4)) {
			// each one its own
			final int number = register(PkbValue.FLOAT, 9);
			init.call("rand", NONE, number, init.floats(chance(3) ? 0 : 0.02f), init.floats(this.random.nextFloat() * 4))
					.store(number, "self.invLife");
		}
		else if (!chance(50)) {
			init.store(init.floats(LIVES[this.random.nextInt(parent ? LIVES.length : LIVES.length - 1)]), "self.invLife");
		}
		return this.file.program(INIT, init);
	}

	private int shape(final String name) {
		return this.file.sampler(name, this.file.object(PkbShape.CLASS_NAME, field(9, 1 + this.random.nextInt(3)),
				field(13, number(20), number(20), number(20)), field(14, number(180), number(180), number(180)),
				field(15, this.random.nextInt(7)), field(16, number(20), number(20), number(20)), field(17, number(20)),
				field(18, number(10)), field(20, number(30)), field(21, chance(3))));
	}

	/** Writes a place, a direction or whatever has three numbers; those that a layer has not are unknown or zero. */
	private int vector(final PkbProgramWriter writer, final int register) {
		switch (this.random.nextInt(11)) {
		case 0:
			writer.u8(0x71).u32(register, writer.floats(number(50), number(50), number(50)), writer.floats(0, 0, 0));
			break;
		case 1:
			writer.call("vrand", NONE, register, writer.floats(number(9)), writer.floats(number(90)));
			break;
		case 2:
			writer.call("rand", NONE, register, writer.floats(-9, 0, number(9)), writer.floats(9, number(9), 20));
			break;
		case 3:
			load(writer, register, chance(2) ? "place" : "way", "float3");
			break;
		case 4:
			writer.call("samplePosition", writer.external("shape", "sampler"), register);
			break;
		case 5:
			writer.call("extractPayloadElementF3", NONE, register, writer.ints(chance(9) ? 1 : 0));
			break;
		case 6:
			writer.call(chance(2) ? "xform_l2w_f_masked" : "xform_l2w_d_masked", NONE, register,
					writer.floats(number(20), number(20), number(20)), writer.ints(16 + this.random.nextInt(4)));
			break;
		case 7: {
			// round, once or more often in the time it is followed
			final int side = register(PkbValue.FLOAT2, 30);
			final int angle = register(PkbValue.FLOAT, 31);
			load(writer, angle, chance(3) ? "scene.time" : "self.lifeRatio", "float");
			writer.u8(0x73).u32(angle, angle, writer.floats(this.random.nextFloat() * 20)).u8(0x4F, 7).u32(side, angle);
			writer.u8(0x4C, 1).u32(register, side, writer.floats(0)).u8(0x73).u32(register, register,
					writer.floats(20, 20, 20));
			break;
		}
		case 8: {
			final int time = register(PkbValue.FLOAT, 32);
			load(writer, time, chance(2) ? "scene.time" : "scene.dt", "float");
			writer.u8(0x6F).u32(register, time).u8(0x73).u32(register, register, writer.floats(number(9), number(9), 9));
			break;
		}
		case 9:
			writer.call("projectPCoords", writer.external("shape", "sampler"), register,
					writer.floats(number(50), number(50), number(50)));
			break;
		default:
			writer.call(chance(4) ? "nothingKnown" : "effect.position", NONE, register);
			break;
		}
		return register;
	}

	/** One that goes on from where it was, by its own time. */
	private void walk(final PkbProgramWriter writer) {
		final int dt = register(PkbValue.FLOAT, 20);
		final int steps = register(PkbValue.FLOAT3, 21);
		final int place = register(PkbValue.FLOAT3, 22);
		final int time = register(PkbValue.FLOAT, 23);
		load(writer, dt, "scene.dt", "float");
		load(writer, place, "place", "float3");
		if (chance(2)) {
			// at even steps round
			load(writer, time, "time", "float");
			writer.u8(0x71).u32(time, time, dt).store(time, "time");
			final int side = register(PkbValue.FLOAT2, 24);
			writer.u8(0x73).u32(time, time, writer.floats(this.random.nextFloat() * 8)).u8(0x4F, 7).u32(side, time);
			writer.u8(0x4C, 1).u32(place, side, writer.floats(0)).u8(0x73).u32(place, place, writer.floats(20, 20, 20));
		}
		else {
			final int way = register(PkbValue.FLOAT3, 25);
			if (chance(2)) {
				vector(writer, way);
			}
			else {
				// slowed down by what it covers
				final int lost = register(PkbValue.FLOAT3, 27);
				load(writer, way, "way", "float3");
				writer.u8(0x6F).u32(lost, dt).u8(0x73).u32(lost, lost, writer.floats(-2, -2, -2));
				writer.u8(0x73).u32(lost, lost, way).u8(0x71).u32(way, way, lost).store(way, "way");
			}
			writer.u8(0x6F).u32(steps, dt).u8(0x73).u32(steps, steps, way);
			writer.u8(0x71).u32(place, place, steps);
		}
		writer.store(place, "place");
		if (chance(4)) {
			final int effect = register(PkbValue.FLOAT3, 26);
			writer.call("effect.position", NONE, effect).u8(0x71).u32(place, place, effect);
		}
		writer.store(place, "n30__Position");
	}

	private void sends(final PkbProgramWriter writer, final String event, final int started) {
		final int slot = writer.external(event, "event");
		final int element = register(PkbValue.INT, 40);
		if (!chance(4)) {
			final int place = vector(writer, register(PkbValue.FLOAT3, 41));
			writer.call("buildPayloadElement", slot, element, VOID, place, place, writer.ints(0));
			writer.call("appendPayload", slot, VOID, VOID, writer.ints(0), element);
		}
		writer.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
	}

	private int steps(final int number) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		for (int event = 0; event < 2; event++) {
			final int started = register(PkbValue.INT3, 10 + event);
			if (chance(4)) {
				writer.call("trigger", NONE, started, writer.ints(this.random.nextInt(9)));
				sends(writer, "event" + number + event, started);
				continue;
			}
			final int dt = load(writer, register(PkbValue.FLOAT, 12), "scene.dt", "float");
			final int rest = load(writer, register(PkbValue.FLOAT, 13), "rest" + event, "float");
			writer.call("generate", NONE, started, rest, dt, writer.floats(1 / RATES[this.random.nextInt(RATES.length)]))
					.store(started, "rest" + event);
			sends(writer, "event" + number + event, started);
		}
		if (chance(12)) {
			writer.call("effect.kill", NONE, VOID, writer.ints(1));
		}
		return this.file.program(FIXED_STEP, writer);
	}

	private int look(final int mode) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		if (chance(2)) {
			walk(writer);
		}
		else if (!chance(4)) {
			writer.store(vector(writer, register(PkbValue.FLOAT3, 1)), "n30__Position");
		}
		if ((mode > 0) || chance(5)) {
			writer.store(vector(writer, register(PkbValue.FLOAT3, 2)), "n30__Axis");
		}
		if (chance(3)) {
			writer.store(vector(writer, register(PkbValue.FLOAT3, 3)), "n30__NormalAxis");
		}
		final int ratio = load(writer, register(PkbValue.FLOAT, 4), "self.lifeRatio", "float");
		writer.store(chance(3) ? ratio : writer.floats(4), "n30__Size");
		if (chance(2)) {
			writer.store(ratio, "n30__TextureU");
		}
		return this.file.program(VARYING, writer);
	}

	private void layer(final int number, final int parentEvent) {
		final PkbProgramWriter init = new PkbProgramWriter();
		if (chance(2)) {
			init.store(vector(init, register(PkbValue.FLOAT3, 0)), "place");
		}
		if (chance(2)) {
			init.store(vector(init, register(PkbValue.FLOAT3, 0)), "way");
		}
		final List<byte[]> fields = new ArrayList<>();
		final String[] sent = chance(2) ? new String[] { "Position" } : new String[] { "place", "way" };
		fields.add(links(5, this.file.event("event" + number + "0", sent), this.file.event("event" + number + "1", sent)));
		fields.add(field(12, this.file.event("root", sent)));
		fields.add(links(7, shape("shape")));
		int mode = 0;
		if ((number > 0) || !chance(3)) {
			final boolean ribbon = chance(4);
			mode = ribbon ? this.random.nextInt(2) : chance(3) ? this.random.nextInt(6) : 0;
			fields.add(links(8, this.file.renderer(ribbon ? PkbRenderer.RIBBON : PkbRenderer.BILLBOARD,
					chance(9) ? PkbRenderer.BLEND_BLEND_ADD : this.random.nextInt(3), mode)));
		}
		fields.add(links(10, life(init, true), steps(number)));
		fields.add(field(9, look(mode)));
		this.file.layer(parentEvent, fields.toArray(new byte[0][]));
	}

	private void putTogether() {
		final int count = 1 + this.random.nextInt(4);
		for (int i = 0; i < count; i++) {
			// mostly of one before it, now and then of itself or of a later one
			final int parent = i == 0 ? (chance(10) ? this.random.nextInt(count) : NOWHERE)
					: chance(12) ? this.random.nextInt(count) : this.random.nextInt(i + 1) - 1;
			if (parent != NOWHERE) {
				this.file.eventSlot("event" + parent + this.random.nextInt(2), parent);
			}
			layer(i, parent == NOWHERE ? NOWHERE : this.events++);
		}
	}
}
