package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One object of a baked particle effect. Its values stay in the file's buffer and are read when asked for. A field the
 * file leaves out has the default the caller gives; a name or type the class does not have is an error of the caller.
 */
public final class PkbObject {
	private final PkbFile file;
	private final PkbSchema schema;
	private final int id;
	/** Where each field's value starts in the file, 0 for a field that is left out. */
	private final int[] offsets;

	PkbObject(final PkbFile file, final PkbSchema schema, final int id, final int[] offsets) {
		this.file = file;
		this.schema = schema;
		this.id = id;
		this.offsets = offsets;
	}

	public String className() {
		return this.schema.className();
	}

	/** The number by which links name this object. */
	public int id() {
		return this.id;
	}

	public boolean has(final String field) {
		return this.offsets[this.schema.id(field)] != 0;
	}

	public boolean getBool(final String field, final boolean defaultValue) {
		final int offset = single(field, PkbSchema.Kind.BOOL, 1);
		return offset == 0 ? defaultValue : this.file.buffer().get(offset) != 0;
	}

	/** An int, or the bits of a uint. */
	public int getInt(final String field, final int defaultValue) {
		final int offset = single(field, PkbSchema.Kind.INT, 4);
		return offset == 0 ? defaultValue : this.file.buffer().getInt(offset);
	}

	public float getFloat(final String field, final float defaultValue) {
		final int offset = single(field, PkbSchema.Kind.FLOAT, 4);
		return offset == 0 ? defaultValue : this.file.buffer().getFloat(offset);
	}

	/** The default also for a string the file marks as null. */
	public String getString(final String field, final String defaultValue) {
		final int offset = single(field, PkbSchema.Kind.STRING, 4);
		final String value = offset == 0 ? null : this.file.string(this.file.buffer().getInt(offset));
		return value == null ? defaultValue : value;
	}

	/** Null when the link is left out, is null or leads to an object of a class that is not read. */
	public PkbObject getLink(final String field) {
		final int offset = single(field, PkbSchema.Kind.LINK, 4);
		return offset == 0 ? null : this.file.byId(this.file.buffer().getInt(offset));
	}

	/** The objects of a list of links, at their places in it: null where {@link #getLink} would give null. */
	public List<PkbObject> getLinks(final String field) {
		final int fieldId = this.schema.id(field);
		if (!this.schema.isArray(fieldId)) {
			throw wrongType(field);
		}
		final int offset = checked(field, fieldId, PkbSchema.Kind.LINK);
		if (offset == 0) {
			return Collections.emptyList();
		}
		final int count = this.file.buffer().getInt(offset);
		final List<PkbObject> links = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			links.add(this.file.byId(this.file.buffer().getInt(offset + 4 + (i * 4))));
		}
		return links;
	}

	/** The numbers of a vector or of an array; those of an array of vectors one vector after the other. */
	public int[] getInts(final String field, final int[] defaultValue) {
		final int fieldId = this.schema.id(field);
		final int offset = checked(field, fieldId, PkbSchema.Kind.INT);
		if (offset == 0) {
			return defaultValue;
		}
		final int start = valuesStart(fieldId, offset);
		final int[] values = new int[byteLength(fieldId, offset) / 4];
		for (int i = 0; i < values.length; i++) {
			values[i] = this.file.buffer().getInt(start + (i * 4));
		}
		return values;
	}

	/** As {@link #getInts}. */
	public float[] getFloats(final String field, final float[] defaultValue) {
		final int fieldId = this.schema.id(field);
		final int offset = checked(field, fieldId, PkbSchema.Kind.FLOAT);
		if (offset == 0) {
			return defaultValue;
		}
		final int start = valuesStart(fieldId, offset);
		final float[] values = new float[byteLength(fieldId, offset) / 4];
		for (int i = 0; i < values.length; i++) {
			values[i] = this.file.buffer().getFloat(start + (i * 4));
		}
		return values;
	}

	/** A little endian, read only view of the bytes in the file, without a copy; null when left out. */
	public ByteBuffer getBlob(final String field) {
		final int fieldId = this.schema.id(field);
		final int offset = checked(field, fieldId, PkbSchema.Kind.RAW);
		if (offset == 0) {
			return null;
		}
		final int start = valuesStart(fieldId, offset);
		final ByteBuffer view = this.file.buffer().asReadOnlyBuffer();
		// as Buffer: older Android versions lack these methods with ByteBuffer as the result
		((Buffer) view).limit(start + byteLength(fieldId, offset));
		((Buffer) view).position(start);
		return view.slice().order(ByteOrder.LITTLE_ENDIAN);
	}

	private int valuesStart(final int fieldId, final int offset) {
		return this.schema.isArray(fieldId) ? offset + 4 : offset;
	}

	private int byteLength(final int fieldId, final int offset) {
		final int size = this.schema.size(fieldId);
		return this.schema.isArray(fieldId) ? this.file.buffer().getInt(offset) * size : size;
	}

	private int single(final String field, final PkbSchema.Kind kind, final int size) {
		final int fieldId = this.schema.id(field);
		if (this.schema.isArray(fieldId) || (this.schema.size(fieldId) != size)) {
			throw wrongType(field);
		}
		return checked(field, fieldId, kind);
	}

	private int checked(final String field, final int fieldId, final PkbSchema.Kind kind) {
		if (this.schema.kind(fieldId) != kind) {
			throw wrongType(field);
		}
		return this.offsets[fieldId];
	}

	private IllegalArgumentException wrongType(final String field) {
		return new IllegalArgumentException(className() + "." + field + " has another type");
	}
}
