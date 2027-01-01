package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A baked particle effect (<code>.pkb</code>, PopcornFX 2) as a tree of objects. The objects read their values from the
 * given buffer, which must not change afterwards.
 */
public final class PkbFile {
	private static final int MAGIC = 0xCA000B11;
	private static final int VERSION_MAJOR = 2;
	private static final int HEADER_SIZE = 0x1C;
	private static final int TYPE_SIZE = 8;
	/** Flags, type index and field count. */
	private static final int BODY_HEADER_SIZE = 7;
	private static final int NULL_INDEX = 0xFFFFFFFF;

	private final ByteBuffer buffer;
	private String[] strings;
	/** By id - 1; null for an object of a class that is not read. */
	private PkbObject[] objects;
	private final Map<String, List<PkbObject>> objectsByClass = new HashMap<>();

	private PkbFile(final ByteBuffer buffer) {
		this.buffer = buffer;
	}

	/** Reads from the buffer's position to its limit, without moving them. Null when the file is damaged. */
	public static PkbFile read(final ByteBuffer source) {
		final ByteBuffer buffer = source.slice().order(ByteOrder.LITTLE_ENDIAN);
		if ((buffer.limit() < HEADER_SIZE) || (buffer.getInt(0) != MAGIC) || (buffer.get(4) != VERSION_MAJOR)) {
			return null;
		}
		final PkbFile file = new PkbFile(buffer);
		final long objectCount = unsignedInt(buffer, 0x0C);
		final long typeCount = unsignedInt(buffer, 0x10);
		final long stringTable = unsignedInt(buffer, 0x14);
		final long objectsStart = HEADER_SIZE + (typeCount * TYPE_SIZE);
		if ((stringTable > (buffer.limit() - 4)) || (objectsStart > stringTable)
				|| (objectCount > ((stringTable - objectsStart) / (4 + BODY_HEADER_SIZE)))) {
			return null;
		}
		if (!file.readStrings((int) stringTable)) {
			return null;
		}
		final PkbSchema[] schemas = file.readTypes((int) typeCount);
		if ((schemas == null)
				|| !file.readObjects(schemas, (int) objectsStart, (int) objectCount, (int) stringTable)) {
			return null;
		}
		return file;
	}

	/** The objects of a class in the order of the file. */
	public List<PkbObject> objects(final String className) {
		final List<PkbObject> found = this.objectsByClass.get(className);
		return found == null ? Collections.emptyList() : Collections.unmodifiableList(found);
	}

	/** Null for an id the file does not have and for an object of a class that is not read. */
	public PkbObject byId(final int id) {
		return (id < 1) || (id > this.objects.length) ? null : this.objects[id - 1];
	}

	ByteBuffer buffer() {
		return this.buffer;
	}

	String string(final int index) {
		return (index < 0) || (index >= this.strings.length) ? null : this.strings[index];
	}

	private boolean readStrings(final int start) {
		final int end = this.buffer.limit();
		final long count = unsignedInt(this.buffer, start);
		int position = start + 4;
		if (count > (end - position)) {
			return false;
		}
		this.strings = new String[(int) count];
		char[] characters = new char[128];
		for (int i = 0; i < this.strings.length; i++) {
			if (position >= end) {
				return false;
			}
			int length = this.buffer.get(position++) & 0xFF;
			if ((length & 0x80) != 0) {
				if (position >= end) {
					return false;
				}
				length = ((length & 0x7F) << 8) + (this.buffer.get(position++) & 0xFF);
			}
			if (length > (end - position)) {
				return false;
			}
			if (length > characters.length) {
				characters = new char[length];
			}
			for (int j = 0; j < length; j++) {
				characters[j] = (char) (this.buffer.get(position + j) & 0xFF);
			}
			this.strings[i] = new String(characters, 0, length);
			position += length;
		}
		return true;
	}

	/** One entry per type, null for a class that is not read; null when a name is not in the string table. */
	private PkbSchema[] readTypes(final int count) {
		final PkbSchema[] schemas = new PkbSchema[count];
		for (int i = 0; i < count; i++) {
			final int nameIndex = this.buffer.getInt(HEADER_SIZE + (i * TYPE_SIZE));
			if (nameIndex == NULL_INDEX) {
				continue;
			}
			final String name = string(nameIndex);
			if (name == null) {
				return null;
			}
			schemas[i] = PkbSchema.of(name);
		}
		return schemas;
	}

	private boolean readObjects(final PkbSchema[] schemas, final int start, final int count, final int end) {
		this.objects = new PkbObject[count];
		int position = start;
		for (int i = 0; i < count; i++) {
			if ((end - position) < 4) {
				return false;
			}
			final long bodySize = unsignedInt(this.buffer, position);
			position += 4;
			if ((bodySize < BODY_HEADER_SIZE) || (bodySize > (end - position))) {
				return false;
			}
			final int bodyEnd = position + (int) bodySize;
			final int type = this.buffer.getInt(position + 1);
			if ((type < 0) || (type >= schemas.length)) {
				return false;
			}
			final PkbSchema schema = schemas[type];
			if (schema != null) {
				final int[] offsets = readFields(schema, position + 5, bodyEnd);
				if (offsets == null) {
					return false;
				}
				final PkbObject object = new PkbObject(this, schema, i + 1, offsets);
				this.objects[i] = object;
				this.objectsByClass.computeIfAbsent(schema.className(), name -> new ArrayList<>()).add(object);
			}
			position = bodyEnd;
		}
		return position == end;
	}

	/** Where each field's value starts, or null when the fields do not fill the body exactly. */
	private int[] readFields(final PkbSchema schema, final int start, final int end) {
		final int[] offsets = new int[schema.fieldCount()];
		final int fieldCount = this.buffer.getShort(start) & 0xFFFF;
		int position = start + 2;
		for (int i = 0; i < fieldCount; i++) {
			if ((end - position) < 2) {
				return null;
			}
			final int id = this.buffer.getShort(position) & 0xFFFF;
			position += 2;
			if (id >= offsets.length) {
				return null;
			}
			offsets[id] = position;
			long size = schema.size(id);
			final boolean localized = schema.kind(id) == PkbSchema.Kind.LOCALIZED;
			if (localized || schema.isArray(id)) {
				if ((end - position) < 4) {
					return null;
				}
				size = 4 + (unsignedInt(this.buffer, position) * (localized ? 8 : size));
			}
			if (size > (end - position)) {
				return null;
			}
			position += (int) size;
		}
		return position == end ? offsets : null;
	}

	private static long unsignedInt(final ByteBuffer buffer, final int offset) {
		return buffer.getInt(offset) & 0xFFFFFFFFL;
	}
}
