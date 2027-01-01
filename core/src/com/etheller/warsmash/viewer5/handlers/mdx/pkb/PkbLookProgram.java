package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Map;
import java.util.Set;

/** The part of a layer's varying program that tells what the renderers draw with. */
final class PkbLookProgram {
	/** What a renderer may draw with. */
	enum Input {
		SIZE("Size"), COLOR("Color"), AXIS("Axis"), NORMAL_AXIS("NormalAxis"), ROTATION("Rotation"),
		/** Of the points of a ribbon. */
		POSITION("Position"), TEXTURE_U("TextureU"), TEXTURE_ID("TextureID");

		final String word;

		Input(final String word) {
			this.word = word;
		}
	}

	/** Null when the layer has no varying program. */
	final PkbProgram program;
	/** By input its external, or null, and which of the program that is, or -1. */
	private final String[] names;
	private final int[] slots;

	/**
	 * @param kept   the externals the layer has besides
	 * @param inputs those that are looked for
	 */
	PkbLookProgram(final PkbProgram varying, final Set<String> kept, final Input... inputs) {
		this.names = new String[Input.values().length];
		this.slots = new int[this.names.length];
		for (final Input input : inputs) {
			String name = null;
			for (final String external : kept) {
				name = better(name, external, input.word);
			}
			for (int i = 0; (varying != null) && (i < varying.externals.length); i++) {
				name = better(name, varying.externals[i].name, input.word);
			}
			this.names[input.ordinal()] = name;
		}
		this.program = varying == null ? null : varying.only(this::isDrawnWith, false);
		for (int i = 0; i < this.names.length; i++) {
			this.slots[i] = -1;
			for (int slot = 0; (varying != null) && (slot < varying.externals.length); slot++) {
				if (this.program.isUsed(slot) && varying.externals[slot].name.equals(this.names[i])) {
					this.slots[i] = slot;
				}
			}
		}
	}

	/** The first by name of those a renderer has, or else the setting of the effect. */
	private static String better(final String found, final String external, final String word) {
		if (!PkbInput.isNamed(external, word) || ((found != null) && external.equals(word))) {
			return found;
		}
		return (found == null) || found.equals(word) || (external.compareTo(found) < 0) ? external : found;
	}

	/** Whether an external is the size or the color. */
	boolean isSizeOrColor(final String external) {
		return external.equals(this.names[Input.SIZE.ordinal()]) || external.equals(this.names[Input.COLOR.ordinal()]);
	}

	/** What an input has in a state of the layer's particle; null when there is none. */
	PkbValue read(final Input input, final Map<String, PkbValue> state, final PkbLayer layer) {
		final String name = this.names[input.ordinal()];
		return name != null ? state.get(name) : layer.received == null ? null : layer.received.get(input.word);
	}

	private boolean isDrawnWith(final String external) {
		for (final String name : this.names) {
			if (external.equals(name)) {
				return true;
			}
		}
		return false;
	}

	/** The external of an input; the word for it when the layer has none, so that its parent may send it. */
	String getName(final Input input) {
		final String name = this.names[input.ordinal()];
		return name == null ? input.word : name;
	}

	/**
	 * What an input had at the end of the last run of the program, valid until the next one; null when there is none.
	 *
	 * @param succeeded whether the run came to its end; if not, what it had yet to store is unknown
	 */
	PkbValue read(final Input input, final PkbMachine machine, final boolean succeeded, final PkbLayer layer) {
		return read(input, machine, succeeded, layer.state, layer.received);
	}

	/**
	 * @param state    what the particle keeps
	 * @param received what its parent sent, or null
	 */
	PkbValue read(final Input input, final PkbMachine machine, final boolean succeeded,
			final Map<String, PkbValue> state, final PkbPayload received) {
		final String name = this.names[input.ordinal()];
		if (name == null) {
			return received == null ? null : received.get(input.word);
		}
		final int slot = this.slots[input.ordinal()];
		final PkbValue value = slot < 0 ? state.get(name) : machine.getExternal(slot);
		if (value == null) {
			return new PkbValue();
		}
		if (!succeeded && (slot >= 0) && !isStored(machine, name)) {
			value.setUnknown(true);
		}
		return value;
	}

	private static boolean isStored(final PkbMachine machine, final String name) {
		for (int i = 0; i < machine.getStoredCount(); i++) {
			if (machine.getStoredName(i).equals(name)) {
				return true;
			}
		}
		return false;
	}
}
